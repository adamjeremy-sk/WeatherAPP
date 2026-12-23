// Keeps the downloaded forecasts as files in the cache folder, one file per cache key.
package com.weatherapp.libre

import android.content.Context
import android.util.Log
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale

/**
 * Keeps at most [MAX_ENTRIES] forecasts, the oldest go first. A file holds the time, the cache key and the JSON of one
 * forecast, and their lengths, so that a cut-off file is recognised and reads as no forecast. A read never throws; a
 * forecast that cannot be written is logged and not kept. Thread-safe, also between several stores of the process.
 *
 * Versions up to 0.9.0 kept the forecasts in the settings file `weather_location_prefs`; the first use of a store moves
 * them to files. Cache keys hold coordinates: never log one.
 */
class ForecastCacheStore(private val context: Context) {

    /** One stored forecast: its JSON and the time it was fetched, 0 when that is not known. */
    class Forecast(val cacheKey: String, val json: String, val timeMillis: Long)

    /** An open file whose time and cache key have been read; its JSON is read only when it is asked for. */
    private class OpenForecast(val cacheKey: String, val timeMillis: Long, private val input: DataInputStream, private val jsonSize: Int) {
        fun readJson(): String = ByteArray(jsonSize).also { input.readFully(it) }.decodeToString()
    }

    @Volatile
    private var isMigrated = false

    fun json(cacheKey: String): String? {
        migrateOnce()
        return readStored(cacheKey) { it.readJson() }
    }

    /** The time the forecast was fetched, or 0 when there is none. */
    fun timeMillis(cacheKey: String): Long {
        migrateOnce()
        return readStored(cacheKey) { it.timeMillis } ?: 0L
    }

    fun save(cacheKey: String, json: String, timeMillis: Long) {
        migrateOnce()
        synchronized(LOCK) {
            write(Forecast(cacheKey, json, timeMillis))
            enforceCap()
        }
    }

    /** All stored forecasts, in the order of their cache keys. */
    fun forecasts(): List<Forecast> {
        migrateOnce()
        return forecastFiles()
            .mapNotNull { file -> read(file) { Forecast(it.cacheKey, it.readJson(), it.timeMillis) } }
            .sortedBy { it.cacheKey }
    }

    /** Removes all forecasts, those that are still in the settings file included. */
    fun clear() {
        synchronized(LOCK) {
            if (folder()?.deleteRecursively() == false) Log.w(TAG, "Not all forecasts could be deleted")
            removeSettingsKeys { it.startsWith(OLD_PREFIX) }
        }
    }

    // The settings file

    private fun settings() = context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE)

    private fun migrateOnce() {
        if (isMigrated) return
        synchronized(LOCK) {
            if (isMigrated) return
            moveOldForecasts()
            isMigrated = true
        }
    }

    /**
     * Writes the files first and removes the old keys last, in one edit: when the process is stopped in between, the
     * settings file is as it was and the next start does it again. Without old keys nothing is written.
     * A file stays unless the settings hold a newer forecast, as they can after 0.9.0 was installed again for a while.
     */
    private fun moveOldForecasts() {
        val settings = settings().all
        if (settings.keys.none(::isOldKey)) return
        val old = settings.filterKeys { it.startsWith(JSON_KEY_PREFIX) }.mapNotNull { (key, json) ->
            val cacheKey = key.removePrefix(JSON_KEY_PREFIX)
            (json as? String)?.let { Forecast(cacheKey, it, settings[TIME_KEY_PREFIX + cacheKey] as? Long ?: 0L) }
        }
        for (forecast in old.sortedByDescending { it.timeMillis }.take(MAX_ENTRIES)) {
            val storedTime = readStored(forecast.cacheKey) { it.timeMillis }
            if (storedTime == null || storedTime < forecast.timeMillis) write(forecast)
        }
        enforceCap()
        removeSettingsKeys(::isOldKey)
    }

    private fun isOldKey(key: String): Boolean = OLD_KEY_PREFIXES.any { key.startsWith(it) }

    private fun removeSettingsKeys(isRemoved: (String) -> Boolean) {
        val settings = settings()
        val keys = settings.all.keys.filter(isRemoved)
        if (keys.isEmpty()) return
        val editor = settings.edit()
        keys.forEach { editor.remove(it) }
        editor.apply()
    }

    // The files

    private fun folder(): File? = try {
        context.cacheDir?.let { File(it, FOLDER_NAME) }
    } catch (e: Exception) {
        Log.w(TAG, "No cache folder for the forecasts (${e.javaClass.simpleName})")
        null
    }

    /** The file of [cacheKey]: a hash, because a key can hold any character and has any length. */
    internal fun fileFor(cacheKey: String): File? {
        val hash = MessageDigest.getInstance("SHA-256").digest(cacheKey.toByteArray())
        return folder()?.let { File(it, hash.joinToString("") { byte -> "%02x".format(Locale.US, byte) } + FILE_SUFFIX) }
    }

    private fun forecastFiles(): List<File> =
        folder()?.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(FILE_SUFFIX) }

    /** Writes beside the file and renames, so that a reader finds the old forecast or the new one, never a part. */
    private fun write(forecast: Forecast) {
        try {
            val file = fileFor(forecast.cacheKey) ?: return
            file.parentFile?.mkdirs()
            val key = forecast.cacheKey.toByteArray()
            val json = forecast.json.toByteArray()
            val unfinished = File(file.path + UNFINISHED_SUFFIX)
            DataOutputStream(unfinished.outputStream().buffered()).use { output ->
                output.writeInt(FILE_FORMAT)
                output.writeLong(forecast.timeMillis)
                output.writeInt(key.size)
                output.writeInt(json.size)
                output.write(key)
                output.write(json)
            }
            Files.move(unfinished.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (e: Exception) {
            Log.w(TAG, "A forecast could not be stored (${e.javaClass.simpleName})")
        }
    }

    private fun <T : Any> readStored(cacheKey: String, take: (OpenForecast) -> T): T? =
        fileFor(cacheKey)?.let { file -> read(file) { if (it.cacheKey == cacheKey) take(it) else null } }

    /** What [take] makes of [file], or null when there is no such file or it is cut off or damaged. */
    private fun <T : Any> read(file: File, take: (OpenForecast) -> T?): T? {
        if (!file.isFile) return null
        return try {
            file.inputStream().use { stream ->
                // The size of the open file: the name may already belong to a newer one.
                val size = stream.channel.size()
                val input = DataInputStream(stream.buffered())
                if (input.readInt() != FILE_FORMAT) throw IOException("Unknown format")
                val timeMillis = input.readLong()
                val keySize = input.readInt()
                val jsonSize = input.readInt()
                if (keySize < 0 || jsonSize < 0 || size != HEADER_SIZE + keySize + jsonSize) throw IOException("Wrong size")
                val cacheKey = ByteArray(keySize).also { input.readFully(it) }.decodeToString()
                take(OpenForecast(cacheKey, timeMillis, input, jsonSize))
            }
        } catch (e: Exception) {
            Log.w(TAG, "A stored forecast could not be read (${e.javaClass.simpleName})")
            null
        }
    }

    /** Deletes what interrupted writes left, and the oldest forecasts above [MAX_ENTRIES]; damaged files count as oldest. */
    private fun enforceCap() {
        folder()?.listFiles().orEmpty().filter { it.name.endsWith(UNFINISHED_SUFFIX) }.forEach { it.delete() }
        val files = forecastFiles()
        if (files.size <= MAX_ENTRIES) return
        files.map { file -> file to (read(file) { it.timeMillis } ?: Long.MIN_VALUE) }
            .sortedBy { (_, timeMillis) -> timeMillis }
            .take(files.size - MAX_ENTRIES)
            .forEach { (file, _) -> file.delete() }
    }

    companion object {
        private const val TAG = "ForecastCacheStore"

        /** The folder of the files, in the cache folder. */
        const val FOLDER_NAME = "forecasts"

        /** The keys of a forecast in the settings file of older versions; the Cache Inspector still names its rows so. */
        const val JSON_KEY_PREFIX = "disk_cache_json_"
        const val TIME_KEY_PREFIX = "disk_cache_time_"

        private const val OLD_PREFIX = "disk_cache_"

        /** Forecasts, and the website pages that versions up to 0.9.0 kept there too. */
        private val OLD_KEY_PREFIXES = listOf(JSON_KEY_PREFIX, TIME_KEY_PREFIX, "web_page_html_", "web_page_time_")

        private const val MAX_ENTRIES = 50

        private const val FILE_SUFFIX = ".forecast"
        private const val UNFINISHED_SUFFIX = ".tmp"

        /** The first four bytes of a file, "WFC1"; a file of another format reads as no forecast. */
        private const val FILE_FORMAT = 0x57464331

        /** Format, time, size of the key, size of the JSON. */
        private const val HEADER_SIZE = 4L + 8L + 4L + 4L

        /** Guards every write; the settings and the folder are shared by all stores of the process. */
        private val LOCK = Any()
    }
}
