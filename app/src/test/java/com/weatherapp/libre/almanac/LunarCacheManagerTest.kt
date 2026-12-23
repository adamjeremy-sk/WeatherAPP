// Tests that the stored three-year lunar calendar is read back only when the current version of the app's formulas wrote it.
package com.weatherapp.libre.almanac

import android.content.ContextWrapper
import com.weatherapp.libre.LocationItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset

class LunarCacheManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context = object : ContextWrapper(null) {
        override fun getCacheDir(): File = tempFolder.root
    }

    private val ottawa = LocationItem(
        id = 1L,
        name = "Ottawa",
        admin1 = "Ontario",
        country = "Canada",
        latitude = 45.4215,
        longitude = -75.6972,
        elevationMeters = 70.0,
    )

    /** One day with a phase: the full moon of 2026-01-03. */
    private val days = MoonAlmanacManager.getMoonAlmanac(LocalDate.of(2026, 1, 3), 1, ottawa, ZoneOffset.UTC)

    private fun writeCacheFile(version: Int) {
        val wrapper = Lunar3YearCacheWrapper(
            version = version, data = days,
            latitude = ottawa.latitude, longitude = ottawa.longitude, zoneId = ZoneOffset.UTC.id
        )
        val json = LunarCacheManager.gson.toJson(wrapper)
        File(tempFolder.root, "lunar_events_3yr_cache.json").writeText(json)
    }

    @Test
    fun cacheWrittenWithVersion1_isNotReturned() {
        writeCacheFile(version = 1)

        assertNull(LunarCacheManager.getCached3YearMap(context, ottawa, ZoneOffset.UTC))
    }

    /** Version 2 holds moonrise and moonset from before gate R2.4, with the wrong horizon. */
    @Test
    fun cacheWrittenWithVersion2_isNotReturned() {
        writeCacheFile(version = 2)

        assertNull(LunarCacheManager.getCached3YearMap(context, ottawa, ZoneOffset.UTC))
    }

    /** Version 3 holds eclipse times from before gate R2.6, with a larger shadow. */
    @Test
    fun cacheWrittenWithVersion3_isNotReturned() {
        writeCacheFile(version = 3)

        assertNull(LunarCacheManager.getCached3YearMap(context, ottawa, ZoneOffset.UTC))
    }

    @Test
    fun cacheWrittenWithTheCurrentVersion_isReturned() {
        writeCacheFile(version = LunarCacheManager.CACHE_SCHEMA_VERSION)

        assertEquals(days.map { it.date }, LunarCacheManager.getCached3YearMap(context, ottawa, ZoneOffset.UTC)?.map { it.date })
    }
}

/** On Robolectric, whose log can be read. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LunarCacheManagerDamagedFileTest {

    @Test
    fun aDamagedFileIsReportedByItsClassAndReadAsNone() {
        val context = RuntimeEnvironment.getApplication()
        File(context.cacheDir, "lunar_events_3yr_cache.json").writeText("{broken")
        ShadowLog.clear()

        assertNull(LunarCacheManager.getCached3YearMap(context, LocationItem(name = "Ottawa", latitude = 45.4215, longitude = -75.6972), ZoneOffset.UTC))

        val line = ShadowLog.getLogsForTag("LunarCacheManager").single()
        assertEquals("Stored 3-year lunar map not readable (JsonSyntaxException)" to null, line.msg to line.throwable)
    }
}
