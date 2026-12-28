// What the charts screen asks for, part by part. Nothing here runs in the background or for a widget.
//
// Each request is given up after 90 s; a call that makes several can take that long for each. Requests to Open-Meteo go
// one at a time, so one can also wait for another call's. What is stored comes without a request, as follows.
//
//   model           one request. From the store for an hour.
//   happened        seconds: airport readings, 3 days a request, and in Canada or the U.S. the station's days; where one
//                   station has nothing the next, 3 at most. Settled days from the store, the others for an hour.
//   forecastBefore  one request. Days that have passed are asked once, today again after an hour.
//   scores          the longest of the everyday calls: 30 days of readings, then four requests one after another.
//   normalRange     MINUTES the first time (three requests 70 s apart; a U.S. station: one). Then from the store for good.
//   records         one request, or one a station tried. From the store for 30 days.
//   month           seconds. A finished month is from the store once its last days have settled (48 h); the running one
//                   is asked again after an hour.
package com.weatherapp.libre.charts

import android.content.Context
import android.util.Log
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.net.sharedHttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth
import java.util.concurrent.TimeUnit

private const val PAST_DAYS = 7L
private const val SCORE_DAYS = 30L
private const val DAYS_AHEAD = 15L

private val SCORED = listOf(ForecastModel.GEM, ForecastModel.GFS, ForecastModel.ECMWF, ForecastModel.CMA_GFS)

class ChartsRepository(
    context: Context,
    client: OkHttpClient = sharedHttpClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS)
        .build(),
    private val now: () -> Instant = Instant::now,
    pause: suspend (Duration) -> Unit = { delay(it.toMillis()) }
) {
    private val store = ChartStore(context.applicationContext)
    private val source = ChartSource(client)
    private val cache = DayCache(store, now)
    private val stations by lazy { Stations.bundled(context.applicationContext) }
    private val readings = Readings(cache, store, source, { stations }, now)
    private val normalRanges = NormalRangeLoader(store, source, { stations }, now, pause)
    private val recordBooks = RecordBooks(store, source, { stations }, now)
    private val months = MonthBooks(cache, store, source, { stations }, now)

    /**
     * What is stored of a part, however old, without any request: for the first drawing, while [ask] is on its way. Null
     * where nothing is.
     */
    suspend fun <T> stored(ask: suspend ChartsRepository.() -> ChartPart<T>): ChartPart.Stored<T>? {
        val storedOnly = StoredOnly()
        val part = withContext(storedOnly) { ask() }
        val asOf = storedOnly.asOf ?: return null
        return (part as? ChartPart.Loaded)?.let { ChartPart.Stored(it.value, asOf, isOnItsWay = true) }
    }

    /** The coming days of [model] and its own values for the days that have passed. Asked again after an hour. */
    suspend fun model(place: ChartPlace, model: ForecastModel): ChartPart<ModelSeries> = partOfDays {
        ChartPart.Loaded(series(place, model))
    }

    /**
     * The last 7 full days and today so far: of a thermometer where one fits and has readings, else of the model. Each
     * service answers for itself; the model does not stand in for one that failed.
     */
    suspend fun happened(place: ChartPlace, model: ForecastModel): ChartPart<Happened> = partOfDays {
        val dates = fullDays(place, PAST_DAYS)
        val answers = Answers()
        val observed = readings.observed(place, dates + today(place), answers)
        val book = when {
            place.isCanadian -> observed?.climate?.takeIf { it.days.isNotEmpty() }
            place.isAmerican && (observed != null || answers.hasFailures) -> answers.ask { readings.usDays(place, dates) }
            else -> null
        }
        answers.throwIfNothingCame()
        val source = (observed?.airport ?: observed?.climate ?: book)?.source
        val happened = if (source == null) ofModel(place, model, dates) else ofThermometers(place, model, dates, source, observed, book, answers)
        ChartPart.Loaded(happened, isIncomplete = answers.hasFailures)
    }

    private suspend fun ofModel(place: ChartPlace, model: ForecastModel, dates: List<LocalDate>): Happened {
        val series = series(place, model)
        val wanted = (dates + today(place)).toSet()
        val hours = series.hours.filter { it.time.atZone(place.zone).toLocalDate() in wanted && it.time <= now() }
        val source = PastSource.ModelAnalysis(series.model)
        return Happened(source, hours, series.days.filter { it.date in dates }, source)
    }

    /**
     * Days: in Canada the climate station's, in the United States the climate centers', elsewhere, and where the service of
     * the [book] fails, from the hours. A Canadian or U.S. place that has no such book gets the model's days, which
     * [Happened.daysSource] says.
     */
    private suspend fun ofThermometers(
        place: ChartPlace,
        model: ForecastModel,
        dates: List<LocalDate>,
        source: PastSource.Thermometer,
        observed: Observed?,
        book: StationData?,
        answers: Answers
    ): Happened {
        val happened = Happened(
            source, observed?.hours.orEmpty(), book?.days.orEmpty(), book?.source,
            climate = observed?.climate?.source, climateDates = observed?.climateDates.orEmpty()
        )
        if (book != null) return happened
        val hasBook = place.isCanadian || place.isAmerican
        if (!hasBook || answers.hasFailures) {
            val byDate = happened.hours.groupBy { it.time.atZone(place.zone).toLocalDate() }
            val days = dates.mapNotNull { AirportReadings.fromHours(it, byDate[it].orEmpty()) }
            return happened.copy(days = days, daysSource = source.takeIf { days.isNotEmpty() }, daysFromHours = true)
        }
        val series = answers.ask { series(place, model) } ?: return happened
        return happened.copy(days = series.days.filter { it.date in dates }, daysSource = PastSource.ModelAnalysis(series.model))
    }

    /** What [model] forecast a day ahead for the last 7 days and today. An ensemble has no such record. */
    suspend fun forecastBefore(place: ChartPlace, model: ForecastModel): ChartPart<List<HourValues>> = partOfDays {
        if (model.isEnsemble) return@partOfDays ChartPart.NotAvailable
        val today = today(place)
        ChartPart.Loaded(previous(place, model, fullDays(place, PAST_DAYS) + today))
    }

    /** How far off four models were here. Only against a thermometer: by its own values a model would grade itself. */
    suspend fun scores(place: ChartPlace): ChartPart<Scores> = partOfDays {
        val dates = fullDays(place, SCORE_DAYS)
        val answers = Answers()
        val thermometers = readings.observed(place, dates, answers)
        answers.throwIfNothingCame()
        if (thermometers == null) return@partOfDays ChartPart.NotAvailable
        val observed = thermometers.hours.temperatures()
        // Named after the station of most hours.
        val station = if (thermometers.climateDates.size * 2 > dates.size) thermometers.climate else thermometers.airport
        val forecasts = SCORED.associateWith { previous(place, it, dates).temperatures() }
        fun score(days: Long) = forecastScore(
            observed, forecasts,
            today(place).minusDays(days).atStartOfDay(place.zone).toInstant(),
            today(place).atStartOfDay(place.zone).toInstant(),
            days.toInt()
        )
        val week = score(PAST_DAYS)
        val month = score(SCORE_DAYS)
        // What a failed service has would not change much where both could be worked out all the same
        val isIncomplete = answers.hasFailures && (week == null || month == null)
        if (currentCoroutineContext()[StoredOnly] == null && !answers.hasFailures) ClosestForecast.keep(store, place, today(place), week)
        ChartPart.Loaded(Scores((station ?: thermometers.airport ?: thermometers.climate)!!.source, week, month), isIncomplete)
    }

    /**
     * Takes minutes the first time, and not before the forecast is on the screen. Not available for the rest of a day on
     * which the service refused. Cancelled, the next call goes on where this one stopped.
     */
    suspend fun normalRange(place: ChartPlace): ChartPart<NormalRange> = part {
        normalRanges.load(place)?.let { ChartPart.Loaded(it) } ?: ChartPart.NotAvailable
    }

    /**
     * The finished days of [month], the running month or one of the 12 before. In Canada the climate station's, in the
     * United States the climate centers', else those of [model], which go back 92 days.
     */
    suspend fun month(place: ChartPlace, month: YearMonth, model: ForecastModel): ChartPart<MonthValues> = partOfDays {
        months.load(place, month, model)?.let { ChartPart.Loaded(it) } ?: ChartPart.NotAvailable
    }

    /** The records of [dates]: official ones where they fit, else the extremes of the stored normal range. */
    suspend fun records(place: ChartPlace, dates: List<LocalDate>): ChartPart<Records> = part {
        val wanted = dates.map { MonthDay.from(it) }.toSet()
        recordBooks.official(place, wanted)?.let { return@part ChartPart.Loaded(it) }
        val range = normalRanges.stored(place) ?: return@part ChartPart.NotAvailable
        val days = range.days.filterKeys { it in wanted }
            .mapValues { (_, n) -> RecordDay(n.warmest, n.warmestYear, n.coldest, n.coldestYear) }
        ChartPart.Loaded(Records(RecordSource.ThirtyYears(range.areExtremesMoved), days))
    }

    private suspend fun series(place: ChartPlace, chosen: ForecastModel): ModelSeries {
        // The ensemble has no days of its own to show: GFS, whose name the result then carries.
        val model = if (chosen.isEnsemble) ForecastModel.GFS else chosen
        val today = today(place)
        val dates = (-PAST_DAYS..DAYS_AHEAD).map { today.plusDays(it) }
        val name = store.nameFor(place.latitude, place.longitude, "model-${model.idKey}")
        val days = cache.days(name, place.zone, dates, null) {
            OpenMeteoCharts.model(source.openMeteo(OpenMeteoCharts.modelUrl(place.latitude, place.longitude, model)), place.zone)
        }
        return ModelSeries(model, days.values.flatMap { it.hours }, days.values.mapNotNull { it.day })
    }

    private suspend fun previous(place: ChartPlace, model: ForecastModel, dates: List<LocalDate>): List<HourValues> {
        val name = store.nameFor(place.latitude, place.longitude, "previous-${model.idKey}")
        return cache.days(name, place.zone, dates, Duration.ZERO) { due ->
            val pastDays = today(place).toEpochDay() - due.first().toEpochDay()
            val url = OpenMeteoCharts.previousUrl(place.latitude, place.longitude, model, pastDays)
            OpenMeteoCharts.previous(source.openMeteo(url), place.zone)
        }.values.flatMap { it.hours }
    }

    private fun today(place: ChartPlace): LocalDate = now().atZone(place.zone).toLocalDate()

    private fun fullDays(place: ChartPlace, count: Long): List<LocalDate> = (count downTo 1).map { today(place).minusDays(it) }

    private fun List<HourValues>.temperatures(): Map<Instant, Double> =
        mapNotNull { hour -> hour.temperature?.let { hour.time to it } }.toMap()

    /** A part that fails is logged by the kind of the error alone and leaves the others standing. */
    private suspend fun <T> part(load: suspend () -> ChartPart<T>): ChartPart<T> = withContext(Dispatchers.IO) {
        try {
            load()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            failed(e)
        } catch (e: RuntimeException) {
            // An answer that is not what the service documents.
            failed(e)
        }
    }

    /** A [part] whose days are all kept by [cache]: when it fails, what is stored of it is given, with its age. */
    private suspend fun <T> partOfDays(load: suspend () -> ChartPart<T>): ChartPart<T> {
        val fresh = part(load)
        if (fresh != ChartPart.Failed) return fresh
        val storedOnly = StoredOnly()
        val stored = withContext(storedOnly) { part(load) }
        val asOf = storedOnly.asOf
        return if (stored is ChartPart.Loaded && asOf != null) ChartPart.Stored(stored.value, asOf) else stored
    }

    private fun failed(e: Throwable): ChartPart<Nothing> {
        Log.w("ChartsRepository", "A part of the charts failed (${e.javaClass.simpleName})")
        return ChartPart.Failed
    }
}
