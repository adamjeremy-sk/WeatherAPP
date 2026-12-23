// Tests that a MeteoGate answer that could not be had in full is never shown as "no warnings".
package com.weatherapp.libre.alerts

import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.BERLIN
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.httpError
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.square
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.providers.MeteoAlarmProvider
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateDetailMemo
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateLiveLinks
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateFeature
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateFeatureCollection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class MeteoGateFailureTest {

    private val berlinBox = square(13.0, 52.0, 14.0, 53.0)
    private val elsewhere = square(8.0, 47.0, 8.5, 47.5)
    private val service = FakeMeteoGate({ T0 }, pageSize = 2)

    private fun fetch(): AlertFetchResult = runBlocking {
        MeteoAlarmProvider(
            api = service,
            detailMemo = MeteoGateDetailMemo(),
            nowMillis = { T0 },
            liveLinks = MeteoGateLiveLinks(),
            phoneLanguage = { "en" }
        ).fetchAlertsForLocation(BERLIN)
    }

    private fun assertFailure(result: AlertFetchResult): Throwable {
        assertTrue("Expected Failure, got $result", result is AlertFetchResult.Failure)
        return (result as AlertFetchResult.Failure).cause
    }

    private fun assertOnly(id: String, result: AlertFetchResult) {
        assertTrue("Expected Success, got $result", result is AlertFetchResult.Success)
        assertEquals(listOf(id), (result as AlertFetchResult.Success).alerts.map { it.id })
    }

    @Test
    fun failedPageWithNothingFoundIsAFailure() {
        repeat(4) { service.addWarning("other$it", T0 - HOUR, shape = elsewhere) }
        service.listingError = { if (it.page == 2) httpError(500) else null }

        assertEquals(500, (assertFailure(fetch()) as HttpException).code())
    }

    @Test
    fun failedPageWithAnAlertFoundIsASuccess() {
        service.addWarning("berlin", T0 - HOUR)
        repeat(4) { service.addWarning("other$it", T0 - HOUR, shape = elsewhere) }
        service.listingError = { if (it.page == 2) httpError(500) else null }

        assertOnly("cap.berlin", fetch())
    }

    @Test
    fun failedWindowDoesNotHideAWarningOfAnotherOne() {
        service.addWarning("berlin", T0 - 30 * HOUR)
        service.listingError = { if (it.sentTo.toEpochMilli() > T0) httpError(500) else null }

        assertOnly("cap.berlin", fetch())
    }

    @Test
    fun failedShapeIsAFailureUnlessAnotherAlertIsFound() {
        service.addWarning("broken", T0 - HOUR, box = berlinBox)
        service.fileErrors["broken-0.geojson"] = IOException("timeout")

        assertEquals("timeout", assertFailure(fetch()).message)

        service.addWarning("berlin", T0 - HOUR, box = berlinBox)
        assertOnly("cap.berlin", fetch())
    }

    @Test
    fun failedMessageIsAFailureUnlessAnotherAlertIsFound() {
        service.addWarning("broken", T0 - HOUR)
        service.fileErrors["broken.json"] = httpError(404)

        assertEquals(404, (assertFailure(fetch()) as HttpException).code())

        service.addWarning("berlin", T0 - HOUR)
        assertOnly("cap.berlin", fetch())
    }

    @Test
    fun unreadableShapeIsAFailure() {
        service.addWarning("odd", T0 - HOUR, shape = "[13.4,52.5]", shapeType = "Point", box = berlinBox)

        assertFailure(fetch())
    }

    private fun error(code: Int): Response<MeteoGateFeatureCollection> = Response.error(code, "".toResponseBody(null))

    @Test
    fun httpErrorOfAPageIsAFailure() {
        repeat(6) { service.addWarning("other$it", T0 - HOUR, shape = elsewhere) }
        for (page in 1..3) {
            service.answer = { request, normal -> if (request.page == page) error(503) else normal }
            assertEquals("page $page", 503, (assertFailure(fetch()) as HttpException).code())
        }

        service.answer = { _, _ -> error(429) }
        service.forgetRequests()
        assertEquals(429, (assertFailure(fetch()) as HttpException).code())
        assertEquals(1, service.listRequests.size)
    }

    @Test
    fun emptyLaterPageIsAFailure() {
        repeat(6) { service.addWarning("other$it", T0 - HOUR, shape = elsewhere) }
        service.answer = { request, normal ->
            if (request.page == 2) Response.success(204, null as MeteoGateFeatureCollection?) else normal
        }
        assertFailure(fetch())
    }

    @Test
    fun fullPageWithoutAPageCountIsAFailure() {
        repeat(100) { service.addWarning("other$it", T0 - HOUR, shape = elsewhere) }
        val features = FakeMeteoGate({ T0 }).apply { repeat(100) { addWarning("other$it", T0 - HOUR, shape = elsewhere) } }
        service.answer = { request, _ ->
            val page = runBlocking { features.getWarningsForCountry(request.country, request.datetime, request.active, null, null, 1) }
            if (page.body() == null) page else Response.success(page.body()!!.copy(metadata = null))
        }
        assertFailure(fetch())
    }

    // Between two pages a warning went and another came: the total changed, or one feature is seen twice and another never.
    @Test
    fun listingThatShiftsWhileItIsReadIsAFailure() {
        repeat(6) { service.addWarning("other$it", T0 - HOUR, shape = elsewhere) }
        service.answer = { request, normal ->
            if (request.page != 2) normal
            else normal.body()!!.let { Response.success(it.copy(metadata = it.metadata!!.copy(totalCount = it.metadata!!.totalCount!! + 1))) }
        }
        assertFailure(fetch())

        var first: List<MeteoGateFeature>? = null
        service.answer = { request, normal ->
            if (request.page == 1) first = normal.body()?.features
            if (request.page != 2) normal else Response.success(normal.body()!!.copy(features = first))
        }
        assertFailure(fetch())

        service.addWarning("berlin", T0 - 30 * HOUR)
        assertOnly("cap.berlin", fetch())
    }

    // A malformed link makes Retrofit throw with the link in the message, and the sync logs the cause.
    @Test
    fun causeNeverNamesTheLink() {
        service.addWarning("broken", T0 - HOUR)
        service.fileErrors["broken.json"] = IllegalArgumentException("Malformed URL. Relative: https://files.test/warnings/broken.json?Signature=x")

        val cause = assertFailure(fetch())

        assertFalse(cause.stackTraceToString(), cause.stackTraceToString().contains("files.test"))
    }

    @Test
    fun tooManyRequestsIsAFailureAndStopsTheListing() {
        service.listingError = { httpError(429) }

        assertEquals(429, (assertFailure(fetch()) as HttpException).code())
        assertEquals(1, service.listRequests.size)
    }

    @Test
    fun cancellationIsRethrownFromEveryRequest() {
        service.addWarning("berlin", T0 - HOUR, box = berlinBox)
        val stopped = CancellationException("Worker stopped")

        service.listingError = { stopped }
        assertEquals("Worker stopped", assertThrows(CancellationException::class.java) { fetch() }.message)

        service.listingError = { null }
        service.fileErrors["berlin-0.geojson"] = stopped
        assertEquals("Worker stopped", assertThrows(CancellationException::class.java) { fetch() }.message)

        service.fileErrors.clear()
        service.fileErrors["berlin.json"] = stopped
        assertEquals("Worker stopped", assertThrows(CancellationException::class.java) { fetch() }.message)
    }

    private companion object {
        // A fixed clock (AGENTS.md rule 20): 2026-12-15T00:00:00Z.
        const val T0 = 1_797_292_800_000L
        const val HOUR = 3_600_000L
    }
}
