// What the charts screen asks for, part by part. Nothing here runs in the background or for a widget.
//
// Each part is a flow: first what is stored of it, then whatever has come, and last what there is in the end. How long a request
// may take, and when another try or a backup follows, says Waiting.kt. Requests to Open-Meteo go one at a time (OpenMeteoLine). What
// is stored comes without a request, as follows.
//
//   model           one request. From the store for an hour.
//   pastHours       Canada: finished days in one request, the last two in another; elsewhere the airport's readings, 3 days a request.
//                   Where one station has nothing the next, 3 at most. Settled days from the store, the others for an hour.
//   pastDays        the station's book in Canada and the United States, one request.
//   forecastBefore  one request. Days that have passed are asked once, today again after an hour.
//   scores          30 days of readings and four forecasts.
//   normalRange     MINUTES the first time (three requests 70 s apart; a U.S. station: one). Then from the store for good.
//   records         one request, or one a station tried. From the store for 30 days.
//   month           one request. A finished month is from the store once its last days have settled (48 h); the running one
//                   is asked again after an hour.
package com.weatherapp.libre.charts

import android.content.Context
import android.util.Log
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.net.sharedHttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Dispatcher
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

/** All requests of a view are out together, so their clocks run from the beginning: none may wait for another in the client. */
private const val REQUESTS_A_HOST = 32

private val chartsHttpClient: OkHttpClient by lazy {
    sharedHttpClient.newBuilder()
        .dispatcher(Dispatcher().apply { maxRequestsPerHost = REQUESTS_A_HOST })
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
}

class ChartsRepository(
    context: Context,
    calls: Call.Factory = chartsHttpClient,
    private val now: () -> Instant = Instant::now,
    workers: CoroutineDispatcher = Dispatchers.IO,
    pause: suspend (Duration) -> Unit = { delay(it.toMillis()) }
) {
    /** One thing at a time, so that the parts can share what is out; only the long calculations are made beside it. */
    private val desk = workers.limitedParallelism(1)
    private val store = ChartStore(context.applicationContext)
    private val line = OpenMeteoLine()
    private val source = ChartSource(calls, line)
    private val cache = DayCache(store, now)
    private val stations by lazy { Stations.bundled(context.applicationContext) }
    private val hours = PastHoursReader(HourRequests(cache, store, now), HourServices(source, now), { stations }, now)
    private val books = DayBooks(cache, store, source) { stations }
    private val scoreReader = ScoreReader(store, hours, line, now)
    private val normalRanges = NormalRangeLoader(store, source, { stations }, now, pause, workers)
    private val recordBooks = RecordBooks(store, source, { stations }, now)
    private val months = MonthBooks(cache, store, source, { stations }, now)

    /** The coming days of [model] and its own values for the days that have passed. Asked again after an hour. */
    fun model(place: ChartPlace, model: ForecastModel, steps: Steps = NoSteps): Flow<ChartPart<ModelSeries>> =
        oneRequest(steps, isOfOpenMeteo = true) { ChartPart.Loaded(series(place, model)) }

    /** The hours of the last 7 full days and of today so far, of thermometers alone; not available where none fits or has any. */
    fun pastHours(place: ChartPlace, steps: Steps = NoSteps): Flow<ChartPart<PastHours>> =
        channelFlow { hours.read(place, weekOf(place) + today(place), steps).collect { send(it) } }.flowOn(desk)

    /** The last 7 full days in the book of the station; not available elsewhere than in Canada and the United States. */
    fun pastDays(place: ChartPlace, steps: Steps = NoSteps): Flow<ChartPart<PastDays>> = oneRequest(steps) { onLate ->
        books.load(place, weekOf(place), onLate)?.let { ChartPart.Loaded(it) } ?: ChartPart.NotAvailable
    }

    /** What [model] forecast a day ahead for the last 7 days and today. An ensemble has no such record. */
    fun forecastBefore(place: ChartPlace, model: ForecastModel, steps: Steps = NoSteps): Flow<ChartPart<List<HourValues>>> = oneRequest(steps, isOfOpenMeteo = true) {
        if (model.isEnsemble) ChartPart.NotAvailable else ChartPart.Loaded(previous(place, model, weekOf(place) + today(place)))
    }

    /** How far off four models were here in the last 7 and 30 days. */
    fun scores(place: ChartPlace, steps: Steps = NoSteps): Flow<ChartPart<Scores>> = channelFlow {
        val days = fullDays(place, SCORE_DAYS)
        scoreReader.read(place, weekOf(place), days, steps) { model ->
            val ask: suspend () -> ChartPart<List<HourValues>> = { part { ChartPart.Loaded(previous(place, model, days)) } }
            val stored = stored(ask)
            ForecastAsked(model, stored.isDue, stored.part ?: ChartPart.Failed, ask)
        }.collect { send(it) }
    }.flowOn(desk)

    /**
     * Takes minutes the first time, and lets every other request to Open-Meteo go first. Not available for the rest of a day on
     * which the service refused. Cancelled, the next call goes on where this one stopped.
     */
    fun normalRange(place: ChartPlace, steps: Steps = NoSteps): Flow<ChartPart<NormalRange>> = channelFlow {
        send(part {
            normalRanges.load(place, steps) { send(ChartPart.Coming(null, end = it)) }?.let { ChartPart.Loaded(it) } ?: ChartPart.NotAvailable
        })
    }.flowOn(desk)

    /**
     * The finished days of [month], the running month or one of the 12 before. In Canada the climate station's, in the
     * United States the climate centers', else those of [model], which go back 92 days.
     */
    fun month(place: ChartPlace, month: YearMonth, model: ForecastModel, steps: Steps = NoSteps): Flow<ChartPart<MonthValues>> = oneRequest(steps, isOfOpenMeteo = true) { onLate ->
        months.load(place, month, model, onLate)?.let { ChartPart.Loaded(it) } ?: ChartPart.NotAvailable
    }

    /** The past days of [model] in [month] that the phone holds, for as long as a station's book is missing. */
    suspend fun modelDaysOnThePhone(place: ChartPlace, month: YearMonth, model: ForecastModel): List<DayValues> =
        withContext(desk) { months.ofModelOnThePhone(place, month, model) }

    /** The records of [dates]: official ones where they fit, else the extremes of the stored normal range. */
    fun records(place: ChartPlace, dates: List<LocalDate>, steps: Steps = NoSteps): Flow<ChartPart<Records>> = oneRequest(steps) {
        val wanted = dates.map { MonthDay.from(it) }.toSet()
        recordBooks.official(place, wanted)?.let { return@oneRequest ChartPart.Loaded(it) }
        val range = normalRanges.stored(place) ?: return@oneRequest ChartPart.NotAvailable
        val days = range.days.filterKeys { it in wanted }
            .mapValues { (_, n) -> RecordDay(n.warmest, n.warmestYear, n.coldest, n.coldestYear) }
        ChartPart.Loaded(Records(RecordSource.ThirtyYears(range.areExtremesMoved), days))
    }

    private suspend fun series(place: ChartPlace, chosen: ForecastModel): ModelSeries {
        val model = chosen.withDays
        val today = today(place)
        val dates = (-PAST_DAYS..DAYS_AHEAD).map { today.plusDays(it) }
        val name = store.nameFor(place.latitude, place.longitude, "model-${model.idKey}")
        val days = cache.days(name, place.zone, dates, Settling(null)) {
            OpenMeteoCharts.model(source.openMeteo(OpenMeteoCharts.modelUrl(place.latitude, place.longitude, model)), place.zone)
        }
        return ModelSeries(model, days.values.flatMap { it.hours }, days.values.mapNotNull { it.day })
    }

    private suspend fun previous(place: ChartPlace, model: ForecastModel, dates: List<LocalDate>): List<HourValues> {
        val name = store.nameFor(place.latitude, place.longitude, "previous-${model.idKey}")
        return cache.days(name, place.zone, dates, Settling(Duration.ZERO)) { due ->
            val pastDays = today(place).toEpochDay() - due.first().toEpochDay()
            val url = OpenMeteoCharts.previousUrl(place.latitude, place.longitude, model, pastDays)
            OpenMeteoCharts.previous(source.openMeteo(url), place.zone)
        }.values.flatMap { it.hours }
    }

    private fun today(place: ChartPlace): LocalDate = now().atZone(place.zone).toLocalDate()

    private fun fullDays(place: ChartPlace, count: Long): List<LocalDate> = (count downTo 1).map { today(place).minusDays(it) }

    /** The 7 days before today. */
    fun weekOf(place: ChartPlace): List<LocalDate> = fullDays(place, PAST_DAYS)

    // How a part comes

    /** [part]: null when nothing is stored. [isDue]: it takes a request to have all of it. */
    private class StoredPart<T>(val part: ChartPart<T>?, val isDue: Boolean)

    /** What [load] makes of what is stored, however old. */
    private suspend fun <T> stored(load: suspend () -> ChartPart<T>): StoredPart<T> {
        val storedOnly = StoredOnly()
        val part = try {
            withContext(storedOnly) { load() }
        } catch (e: IOException) {
            ChartPart.Failed
        }
        val asOf = storedOnly.asOf
        if (part != ChartPart.Failed && !storedOnly.isDue) return StoredPart(part, isDue = false)
        return StoredPart(if (part is ChartPart.Loaded && asOf != null) ChartPart.Stored(part.value, asOf) else null, isDue = true)
    }

    /**
     * A part that one request makes, whatever further ones that needs. What is stored of it is given first; when the request fails,
     * it stays, with its age.
     */
    private fun <T> oneRequest(steps: Steps, isOfOpenMeteo: Boolean = false, load: suspend (onLate: () -> Unit) -> ChartPart<T>): Flow<ChartPart<T>> =
        channelFlow { if (isOfOpenMeteo) line.expecting { answer(steps, load) } else answer(steps, load) }.flowOn(desk)

    private suspend fun <T> ProducerScope<ChartPart<T>>.answer(steps: Steps, load: suspend (onLate: () -> Unit) -> ChartPart<T>) {
        val stored = stored { load { } }
        if (!stored.isDue) {
            steps.plan(0)
            return send(checkNotNull(stored.part))
        }
        val old = stored.part as? ChartPart.Stored
        if (old != null) send(old.copy(isOnItsWay = true))
        steps.plan(1)
        val fresh = part { load { trySend(ChartPart.Coming(old?.value, isLate = true)) } }
        steps.done()
        send(if (fresh == ChartPart.Failed && old != null) old else fresh)
    }

    /** A part that fails is logged by the kind of the error alone and leaves the others standing. */
    private suspend fun <T> part(load: suspend () -> ChartPart<T>): ChartPart<T> = try {
        load()
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        failed(e)
    } catch (e: RuntimeException) {
        // An answer that is not what the service documents.
        failed(e)
    }

    private fun failed(e: Throwable): ChartPart<Nothing> {
        Log.w("ChartsRepository", "A part of the charts failed (${e.javaClass.simpleName})")
        return ChartPart.Failed
    }
}
