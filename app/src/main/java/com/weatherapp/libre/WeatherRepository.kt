package com.weatherapp.libre

import android.util.Log
import com.google.gson.Gson
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.net.OpenMeteoTraffic
import com.weatherapp.libre.net.await
import com.weatherapp.libre.net.sharedHttpClient
import com.weatherapp.libre.solar.SolarLightingEngine
import kotlin.math.round
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

data class CachedWeatherEntry(
    val response: WeatherResponse,
    val timestampMillis: Long
)

/** How long a forecast that is here waits for its UV index and visibility. */
private const val UV_WAIT_MILLIS = 4_000L

class WeatherRepository(
    client: OkHttpClient = sharedHttpClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build(),
    /** Where the wait for UV index and visibility is timed; a test puts its own clock here. */
    private val waitContext: CoroutineContext = EmptyCoroutineContext
) {

    private val gson = Gson()
    private val client = client

    private val forecastCache = ConcurrentHashMap<String, CachedWeatherEntry>()

    private val repositoryScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val inFlightRequests = ConcurrentHashMap<String, Deferred<String>>()

    fun hasValidCache(
        latitude: Double,
        longitude: Double,
        model: ForecastModel,
        ttlMinutes: Int,
        locationPreferences: LocationPreferences?
    ): Boolean {
        val cached = cachedEntry(latitude, longitude, model, locationPreferences) ?: return false
        return System.currentTimeMillis() - cached.timestampMillis < ttlMinutes.toLong() * 60 * 1000L
    }

    private fun cacheKeyOf(latitude: Double, longitude: Double, model: ForecastModel): String =
        String.format(Locale.US, "cache_v2_%.4f_%.4f_%s", latitude, longitude, model.openMeteoKey)

    /**
     * The newer of the forecast in memory and the stored one, which a widget sync may have written since. GFS and GEFS
     * share a key, so one that names another model counts as none.
     */
    private fun cachedEntry(latitude: Double, longitude: Double, model: ForecastModel, preferences: LocationPreferences?): CachedWeatherEntry? {
        val cacheKey = cacheKeyOf(latitude, longitude, model)
        val inMemory = forecastCache[cacheKey]
        val newest = preferences
            ?.takeIf { inMemory == null || it.getPersistentCacheTime(cacheKey) > inMemory.timestampMillis }
            ?.let { readStored(cacheKey, it) }
            ?.also { forecastCache[cacheKey] = it }
            ?: inMemory
        return newest?.takeIf { it.response.sourceModelName.isNullOrEmpty() || it.response.sourceModelName == model.idKey }
    }

    private fun readStored(cacheKey: String, preferences: LocationPreferences): CachedWeatherEntry? {
        val json = preferences.getPersistentCacheJson(cacheKey)
        if (json.isNullOrEmpty()) return null
        return try {
            val timeMillis = preferences.getPersistentCacheTime(cacheKey)
            gson.fromJson(json, WeatherResponse::class.java)?.let { response ->
                if (response.fetchedAtEpochMillis == 0L) response.fetchedAtEpochMillis = timeMillis
                CachedWeatherEntry(response, timeMillis)
            }
        } catch (e: Exception) {
            Log.w("WeatherRepository", "A stored forecast could not be parsed (${e.javaClass.simpleName})")
            null
        }
    }

    private suspend fun executeCancellableRequest(request: Request): String {
        val url = request.url.toString()
        val deferred = inFlightRequests.computeIfAbsent(url) {
            repositoryScope.async {
                try {
                    // This scope is never cancelled: the shared call finishes even if a caller cancels.
                    OpenMeteoTraffic.counted {
                        client.newCall(request).await { response ->
                            if (!response.isSuccessful) throw IOException("HTTP Error: ${response.code}")
                            response.body?.string() ?: ""
                        }
                    }
                } finally {
                    inFlightRequests.remove(url)
                }
            }
        }
        return deferred.await()
    }

    /**
     * Cache-only read method that NEVER touches the network and ignores TTL.
     */
    fun getCachedForecast(
        lat: Double,
        lon: Double,
        model: ForecastModel,
        prefs: LocationPreferences
    ): WeatherResponse? = cachedEntry(lat, lon, model, prefs)?.response

    /** The last forecast of [place], however old: that of [model] if there is one, else the newest of another model. */
    fun getLastForecast(place: LocationItem, model: ForecastModel, prefs: LocationPreferences): WeatherResponse? =
        getCachedForecast(place.latitude, place.longitude, model, prefs)
            ?: (ForecastModel.entries - model)
                .mapNotNull { getCachedForecast(place.latitude, place.longitude, it, prefs) }
                .maxByOrNull { it.fetchedAtEpochMillis }

    /**
     * Fetches weather forecast from Open-Meteo API.
     * Serves from memory or persistent disk cache if enabled and fetched less than ttlMinutes ago.
     */
    suspend fun getWeatherForecast(
        latitude: Double,
        longitude: Double,
        model: ForecastModel = ForecastModel.GEM,
        forceRefresh: Boolean = false,
        isCacheEnabled: Boolean = true,
        ttlMinutes: Int = 60,
        locationPreferences: LocationPreferences? = null
    ): Result<WeatherResponse> = withContext(Dispatchers.IO) {
        val cacheKey = cacheKeyOf(latitude, longitude, model)
        val now = System.currentTimeMillis()

        if (!forceRefresh && isCacheEnabled && hasValidCache(latitude, longitude, model, ttlMinutes, locationPreferences)) {
            cachedEntry(latitude, longitude, model, locationPreferences)?.let { return@withContext Result.success(it.response) }
        }

        try {
            coroutineScope {
                coroutineContext.ensureActive()
                val forecastDeferred = async { fetchForecastData(latitude, longitude, model) }
                val aqiDeferred = async { fetchAirQualityData(latitude, longitude) }
                val uvDeferred = if (model.needsUvAndVisibility) {
                    async { fetchBestMatch(uvAndVisibilityUrl(latitude, longitude)) }
                } else {
                    null
                }

                val forecastResult = forecastDeferred.await()
                coroutineContext.ensureActive()

                if (forecastResult.isFailure) {
                    uvDeferred?.cancel()
                    return@coroutineScope forecastResult
                }

                val weatherResponse = forecastResult.getOrThrow()

                val needsAll = isBestMatchNeeded(weatherResponse)
                val extraResponse = if (needsAll) {
                    fetchBestMatchMetrics(latitude, longitude).getOrNull()
                } else null
                // The full answer has these two values as well; else they are waited for, but not long
                val uvResponse: WeatherResponse? = if (needsAll) {
                    extraResponse
                } else {
                    uvDeferred?.let { withContext(waitContext) { withTimeoutOrNull(UV_WAIT_MILLIS) { it.await() } } }?.getOrNull()
                }
                uvDeferred?.cancel()

                val aqiResult = aqiDeferred.await().getOrNull()
                coroutineContext.ensureActive()

                weatherResponse.fetchedAtEpochMillis = now
                weatherResponse.sourceModelName = model.idKey
                if (aqiResult != null) weatherResponse.current?.airQualityIndex = aqiResult

                if (weatherResponse.current != null && extraResponse?.current != null) {
                    val curr = weatherResponse.current
                    val extraCurr = extraResponse.current

                    if (curr.temperature == null) curr.temperature = extraCurr.temperature
                    if (curr.relativeHumidity == null) curr.relativeHumidity = extraCurr.relativeHumidity
                    if (curr.apparentTemperature == null) curr.apparentTemperature = extraCurr.apparentTemperature
                    if (curr.weatherCode == null) curr.weatherCode = extraCurr.weatherCode
                    if (curr.windSpeed == null) curr.windSpeed = extraCurr.windSpeed
                    if (curr.windDirection == null) curr.windDirection = extraCurr.windDirection
                    if (curr.windGusts == null) curr.windGusts = extraCurr.windGusts
                    if (curr.cloudCoverPct == null) curr.cloudCoverPct = extraCurr.cloudCoverPct
                }

                if (weatherResponse.daily != null && extraResponse?.daily != null) {
                    val d = weatherResponse.daily
                    val exD = extraResponse.daily

                    val maxCount = (exD.time?.size ?: 8).coerceAtLeast(d.time?.size ?: 0)
                    val mergedTimes = MutableList<String>(maxCount) { i -> d.time?.getOrNull(i) ?: exD.time?.getOrNull(i) ?: "" }
                    val mergedCodes = MutableList<Int?>(maxCount) { i -> d.weatherCode?.getOrNull(i) ?: exD.weatherCode?.getOrNull(i) }
                    val mergedMax = MutableList<Double?>(maxCount) { i -> d.temperatureMax?.getOrNull(i) ?: exD.temperatureMax?.getOrNull(i) }
                    val mergedMin = MutableList<Double?>(maxCount) { i -> d.temperatureMin?.getOrNull(i) ?: exD.temperatureMin?.getOrNull(i) }
                    val mergedUv = MutableList<Double?>(maxCount) { i -> d.uvIndexMax?.getOrNull(i) }
                    val mergedWind = MutableList<Double?>(maxCount) { i -> d.windSpeedMax?.getOrNull(i) ?: exD.windSpeedMax?.getOrNull(i) }
                    val mergedGusts = MutableList<Double?>(maxCount) { i -> d.windGustsMax?.getOrNull(i) ?: exD.windGustsMax?.getOrNull(i) }
                    val mergedWindDirs = MutableList<Double?>(maxCount) { i -> d.windDirectionDominant?.getOrNull(i) ?: exD.windDirectionDominant?.getOrNull(i) }
                    val mergedSunrise = MutableList<String>(maxCount) { i -> d.sunrise?.getOrNull(i) ?: exD.sunrise?.getOrNull(i) ?: "" }
                    val mergedSunset = MutableList<String>(maxCount) { i -> d.sunset?.getOrNull(i) ?: exD.sunset?.getOrNull(i) ?: "" }
                    val mergedPrecipSum = MutableList<Double?>(maxCount) { i -> d.precipitationSum?.getOrNull(i) ?: exD.precipitationSum?.getOrNull(i) }
                    val mergedRainSum = MutableList<Double?>(maxCount) { i -> d.rainSum?.getOrNull(i) ?: exD.rainSum?.getOrNull(i) }
                    val mergedSnowfallSum = MutableList<Double?>(maxCount) { i -> d.snowfallSum?.getOrNull(i) ?: exD.snowfallSum?.getOrNull(i) }
                    val mergedPrecipProb = MutableList<Int?>(maxCount) { i -> d.precipitationProbabilityMax?.getOrNull(i) ?: exD.precipitationProbabilityMax?.getOrNull(i) }

                    d.time = mergedTimes
                    d.weatherCode = mergedCodes
                    d.temperatureMax = mergedMax
                    d.temperatureMin = mergedMin
                    d.uvIndexMax = mergedUv
                    d.windSpeedMax = mergedWind
                    d.windGustsMax = mergedGusts
                    d.windDirectionDominant = mergedWindDirs
                    d.sunrise = mergedSunrise
                    d.sunset = mergedSunset
                    d.precipitationSum = mergedPrecipSum
                    d.rainSum = mergedRainSum
                    d.snowfallSum = mergedSnowfallSum
                    d.precipitationProbabilityMax = mergedPrecipProb
                }

                uvResponse?.let { weatherResponse.fillUvAndVisibility(it) }

                if (weatherResponse.hourly == null && extraResponse?.hourly != null) {
                    weatherResponse.hourly = extraResponse.hourly
                    weatherResponse.noteFilled(
                        uv = extraResponse.hourly?.uvIndex?.any { it != null } == true,
                        visibility = extraResponse.hourly?.visibility?.any { it != null } == true
                    )
                }

                forecastCache[cacheKey] = CachedWeatherEntry(weatherResponse, now)
                if (locationPreferences != null) {
                    try {
                        val json = gson.toJson(weatherResponse)
                        locationPreferences.savePersistentCache(cacheKey, json, now)
                    } catch (e: Exception) {
                        Log.w("WeatherRepository", "Failed to write persistent cache JSON for model ${model.openMeteoKey}", e)
                    }
                }

                Result.success(weatherResponse)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }

    private suspend fun fetchForecastData(latitude: Double, longitude: Double, model: ForecastModel): Result<WeatherResponse> {
        return try {
            val baseUrl = model.baseUrl
            val modelApiString = model.openMeteoKey

            val url = "$baseUrl?" +
                "latitude=$latitude" +
                "&longitude=$longitude" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,is_day,wind_speed_10m,wind_direction_10m,wind_gusts_10m,visibility,uv_index,cloud_cover" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,wind_speed_10m_max,wind_gusts_10m_max,wind_direction_10m_dominant,precipitation_sum,rain_sum,snowfall_sum,precipitation_probability_max" +
                "&hourly=temperature_2m,apparent_temperature,precipitation_probability,precipitation,weather_code,wind_speed_10m,wind_gusts_10m,wind_direction_10m,relative_humidity_2m,dew_point_2m,cloud_cover,visibility,uv_index" +
                "&forecast_days=8" +
                "&models=$modelApiString" +
                "&timeformat=iso8601" +
                "&timezone=auto"

            android.util.Log.d("WeatherAPI_Routing", "Requesting Model: $modelApiString | Endpoint: ${java.net.URI(baseUrl).host}")

            val request = Request.Builder().url(url).get().build()
            val bodyString = executeCancellableRequest(request)

            val weatherResponse = gson.fromJson(bodyString, WeatherResponse::class.java)
            Result.success(weatherResponse)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }

    private fun isBestMatchNeeded(response: WeatherResponse): Boolean {
        val daily = response.daily ?: return true
        if (daily.time.isNullOrEmpty() ||
            daily.weatherCode.isNullOrEmpty() ||
            daily.temperatureMax.isNullOrEmpty() ||
            daily.temperatureMin.isNullOrEmpty()
        ) {
            return true
        }
        if (response.hourly == null) {
            return true
        }
        val current = response.current
        if (current == null || current.temperature == null || current.weatherCode == null) {
            return true
        }
        return false
    }

    private suspend fun fetchBestMatchMetrics(latitude: Double, longitude: Double): Result<WeatherResponse> = fetchBestMatch(
        "https://api.open-meteo.com/v1/forecast?" +
            "latitude=$latitude" +
            "&longitude=$longitude" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,is_day,wind_speed_10m,wind_direction_10m,wind_gusts_10m,visibility,uv_index,cloud_cover" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,wind_speed_10m_max,wind_gusts_10m_max,wind_direction_10m_dominant,precipitation_sum,rain_sum,snowfall_sum,precipitation_probability_max" +
            "&hourly=temperature_2m,apparent_temperature,precipitation_probability,precipitation,weather_code,wind_speed_10m,wind_gusts_10m,wind_direction_10m,relative_humidity_2m,dew_point_2m,cloud_cover,visibility,uv_index" +
            "&forecast_days=8" +
            "&timeformat=iso8601" +
            "&timezone=auto"
    )

    private suspend fun fetchBestMatch(url: String): Result<WeatherResponse> {
        return try {
            val request = Request.Builder().url(url).get().build()
            val bodyString = executeCancellableRequest(request)
            val weatherResponse = gson.fromJson(bodyString, WeatherResponse::class.java)
            Result.success(weatherResponse)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }

    private suspend fun fetchAirQualityData(latitude: Double, longitude: Double): Result<Int?> {
        return try {
            val url = "https://air-quality-api.open-meteo.com/v1/air-quality?" +
                "latitude=$latitude&longitude=$longitude&current=us_aqi"

            val request = Request.Builder().url(url).get().build()
            val bodyString = executeCancellableRequest(request)
            val aqiResponse = gson.fromJson(bodyString, AirQualityResponse::class.java)
            Result.success(aqiResponse.current?.usAqi)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }

    /**
     * Searches location using Open-Meteo Geocoding API, in the app's language, in which the names come back too.
     */
    suspend fun searchLocations(query: String): Result<List<LocationItem>> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext Result.success(emptyList())

        try {
            val encodedQuery = java.net.URLEncoder.encode(query.trim(), "UTF-8")
            val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encodedQuery&count=10&language=${placeSearchLanguage()}&format=json"

            val request = Request.Builder().url(url).get().build()

            val bodyString = executeCancellableRequest(request)
            if (bodyString.isEmpty()) {
                return@withContext Result.failure(IOException("Empty response body"))
            }

            val geocodingResponse = gson.fromJson(bodyString, GeocodingResponse::class.java)
            val results = geocodingResponse.results?.mapNotNull {
                // Without usable coordinates a result is no place (NaN is in neither range)
                val latitude = it.latitude?.takeIf { degrees -> degrees in -90.0..90.0 } ?: return@mapNotNull null
                val longitude = it.longitude?.takeIf { degrees -> degrees in -180.0..180.0 } ?: return@mapNotNull null
                LocationItem(
                    id = it.id,
                    name = it.name,
                    admin1 = regionToStore(it),
                    country = it.country,
                    countryCode = countryCodeToStore(it),
                    latitude = latitude,
                    longitude = longitude,
                    elevationMeters = it.elevation ?: 0.0
                )
            } ?: emptyList()

            Result.success(results)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }

    fun calculateSolarSummary(
        latitude: Double,
        longitude: Double,
        elevationMeters: Double,
        date: LocalDate,
        timezoneStr: String?
    ): SolarDaySummary {
        val zoneId = zoneNamed(timezoneStr) ?: ZoneId.systemDefault()

        val observer = Observer(
            latitudeDegrees = latitude,
            longitudeDegrees = longitude,
            elevationMeters = elevationMeters
        )

        val lighting = SolarLightingEngine.calculateSolarLightingPhases(date, zoneId, observer)

        val srInstant = lighting.sunriseBeforeNoon?.instantUtc
        val ssInstant = lighting.sunsetAfterNoon?.instantUtc
        val srAz = lighting.sunriseBeforeNoon?.azimuthDegrees?.let { round(it).toInt() }
        val ssAz = lighting.sunsetAfterNoon?.azimuthDegrees?.let { round(it).toInt() }

        // One of the two alone is the first or last day of the midnight sun: its daylight has no end or no beginning
        val isSunUpAtNoon = (lighting.solarNoon?.apparentAltitudeDegrees ?: 0.0) > 0.0
        val durationMins = when {
            srInstant != null && ssInstant != null -> ChronoUnit.MINUTES.between(srInstant, ssInstant)
            srInstant != null || ssInstant != null -> null
            else -> if (isSunUpAtNoon) 24 * 60L else 0L
        }

        return SolarDaySummary(
            sunrise = srInstant,
            sunset = ssInstant,
            sunriseAzimuthDegrees = srAz,
            sunsetAzimuthDegrees = ssAz,
            morningGoldenHourStart = lighting.morningGoldenHour?.startInstantUtc,
            morningGoldenHourEnd = lighting.morningGoldenHour?.endInstantUtc,
            eveningGoldenHourStart = lighting.eveningGoldenHour?.startInstantUtc,
            eveningGoldenHourEnd = lighting.eveningGoldenHour?.endInstantUtc,
            morningBlueHourStart = lighting.morningBlueHour?.startInstantUtc,
            morningBlueHourEnd = lighting.morningBlueHour?.endInstantUtc,
            eveningBlueHourStart = lighting.eveningBlueHour?.startInstantUtc,
            eveningBlueHourEnd = lighting.eveningBlueHour?.endInstantUtc,
            solarNoonElevationDegrees = lighting.solarNoon?.apparentAltitudeDegrees?.let { round(it).toInt() },
            daylightDurationMinutes = durationMins
        )
    }
}
