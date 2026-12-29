// Measures how many requests a view makes and how long its last value takes when every answer comes after one second, and holds what the first red run showed.
package com.weatherapp.libre.charts

import com.weatherapp.libre.ForecastModel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LoadingPathTest {

    private val app = RuntimeEnvironment.getApplication()
    private val model = ForecastModel.GEM

    /** The number of requests and the seconds until the last of [ask] has all it can have. */
    private fun path(ask: List<suspend (ChartsRepository) -> Unit>): Pair<Int, Long> {
        app.cacheDir.deleteRecursively()
        val services = FakeServices()
        services.takes = { 1000 }
        val charts = services.repository(app)
        services.run { ask.map { launch { it(charts) } }.forEach { it.join() } }
        return services.asked.size to services.time.elapsedMillis / 1000
    }

    /** In Regina the fifth is for the midnight that Environment Canada lacks; it goes out when all is drawn. Before this gate, measured with the same recordings: 7 requests and 5 s, 6 and 4, 5 and 3; for the forecasts 11 and 11, 9 and 9, 9 and 9. */
    @Test
    fun aViewWaitsForItsOpenMeteoRequestsAlone() {
        fun hours(place: ChartPlace) = path(listOf({ it.model(place, model).end() }, { it.pastHours(place).end() }, { it.forecastBefore(place, model).end() }))
        fun forecasts(place: ChartPlace) = path(listOf({ it.scores(place).end() }))
        assertEquals("Regina, hours", 5 to 2L, hours(regina))
        assertEquals("Bismarck, hours", 5 to 2L, hours(bismarck))
        assertEquals("Berlin, hours", 5 to 2L, hours(berlin))
        assertEquals("Regina, forecasts", 6 to 4L, forecasts(regina))
        assertEquals("Bismarck, forecasts", 9 to 4L, forecasts(bismarck))
        assertEquals("Berlin, forecasts", 9 to 4L, forecasts(berlin))
    }

    /** A2: Environment Canada first, and when all goes well the airport service is asked for a missing midnight alone, once for all views. */
    @Test
    fun aCanadianPlaceAsksTheAirportServiceForAGapAlone() {
        val services = FakeServices()
        val charts = services.repository(app)
        services.run {
            charts.happened(regina, model, services.now).value()
            charts.scores(regina).value()
            charts.month(regina, java.time.YearMonth.of(2026, 12), model).value()
        }
        assertEquals(1, services.askedFor("aviationweather"))
    }

    /** A3: the pieces of three days go out together. */
    @Test
    fun thePiecesOfTheAirportGoOutTogether() {
        val services = FakeServices()
        services.takes = { 1000 }
        services.run { services.repository(app).pastHours(berlin).value() }
        assertEquals(listOf(0L, 0L, 0L), services.sentAt)
    }
}
