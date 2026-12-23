// Reads and writes the kept listing of each country, one JSON file each in the folder "meteogate" of the cache.
package com.weatherapp.libre.alerts.providers.meteoalarm

import android.util.Log
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** With a null [cacheDirectory] nothing is kept. The files are safe to lose: the next sync lists the country again. */
class MeteoGateListingStore(private val cacheDirectory: File?) {

    /** The kept listing of [country], or null when there is none that can be used. */
    suspend fun read(country: String): MeteoGateListing? = withContext(Dispatchers.IO) {
        try {
            val file = fileOf(country)
            if (file == null || !file.isFile) null
            else gson.fromJson(file.readText(), MeteoGateListing::class.java)?.takeIf(::isWhole)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Unreadable warning list ignored (${e.javaClass.simpleName})")
            null
        }
    }

    /** Keeps [listing]: written beside the old file and then renamed, so a stop in the middle leaves the old one. */
    suspend fun write(country: String, listing: MeteoGateListing): Unit = withContext(Dispatchers.IO) {
        try {
            val file = fileOf(country) ?: return@withContext
            file.parentFile?.mkdirs()
            val unfinished = File(file.path + ".tmp")
            unfinished.writeText(gson.toJson(listing))
            if (!unfinished.renameTo(file)) throw IOException("Rename failed")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Warning list not kept (${e.javaClass.simpleName})")
        }
    }

    private fun fileOf(country: String): File? = cacheDirectory?.let { File(File(it, FOLDER), "$country.json") }

    /** Gson ignores Kotlin's null-safety, so everything that the rest of the code relies on is checked here. */
    @Suppress("USELESS_CAST", "SENSELESS_COMPARISON")
    private fun isWhole(listing: MeteoGateListing): Boolean =
        listing.version == MeteoGateListing.VERSION &&
            (listing.recheckedMillis as List<Long?>?)?.all { it != null } == true &&
            (listing.recheckAgainMillis as List<Long?>?)?.all { it != null } == true &&
            (listing.areas as List<MeteoGateArea?>?)?.all { it != null && isWhole(it) } == true &&
            (listing.shapes as Map<String, MeteoGateGeometry?>?)?.values?.all { it != null } == true &&
            (listing.messages as Map<String, MeteoGateDetailedCap?>?)?.values?.all { it != null } == true &&
            (listing.successors as Map<String, String?>?)?.values?.all { it != null } == true

    @Suppress("USELESS_CAST", "SENSELESS_COMPARISON")
    private fun isWhole(area: MeteoGateArea): Boolean =
        (area.alertId as String?) != null && (area.indexInfos as List<Int?>?)?.all { it != null } == true

    companion object {
        private const val TAG = "MeteoGateListingStore"
        private const val FOLDER = "meteogate"
        private val gson = Gson()

        /**
         * The app's cache folder. Android sets the property to `Context.getCacheDir()` when it starts the app's
         * process, and nothing that has a context calls the provider with it.
         */
        fun appCacheDirectory(): File? = System.getProperty("java.io.tmpdir")?.takeIf { it.isNotBlank() }?.let(::File)
    }
}
