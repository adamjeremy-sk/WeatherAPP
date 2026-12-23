// Remembers what was read from the ECCC Datamart, so that syncs and tabs do not ask for the same thing twice.
package com.weatherapp.libre.alerts.providers

import android.util.Log
import androidx.annotation.Keep
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.weatherapp.libre.alerts.errorName
import com.weatherapp.libre.alerts.models.CapAlert
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Duration
import java.time.Instant

/** The links of a folder page: CAP files as written there, and hour folders ("00" to "23"). */
data class EcccFolderListing(val files: List<String> = emptyList(), val hours: List<String> = emptyList())

/**
 * Three memories, each limited so that it does not hide a warning:
 * - the file lists of finished hour folders, which hardly ever change, for [USE_TIME]: in one file in the cache folder;
 * - any folder listing for [SHARE_TIME], so that the tabs of one sync share it: in memory;
 * - CAP files for [CAP_FILE_TIME]; a CAP file never changes under its name: in memory.
 *
 * Whatever was read at a later time than now is not trusted: the phone's clock was wrong then, or is now.
 * Without a cache folder everything stays in memory. Thread-safe.
 */
class EcccFolderMemo(cacheDir: File? = null) {

    private class Timed<T>(val value: T, val readAt: Instant) {
        fun isYoungerThan(limit: Duration, now: Instant): Boolean =
            !readAt.isAfter(now) && Duration.between(readAt, now) < limit
    }

    /** One finished hour folder in the file; times in epoch seconds. Gson may leave [files] or its items null. */
    @Keep
    private class StoredFolder(
        @SerializedName("hourEnd") val hourEnd: Long = 0L,
        @SerializedName("listedAt") val listedAt: Long = 0L,
        @SerializedName("files") val files: List<String?>? = null
    )

    @Keep
    private class Store(
        @SerializedName("version") val version: Int = 0,
        @SerializedName("folders") val folders: Map<String, StoredFolder?>? = null
    )

    private var storeFile: File? = storeFileIn(cacheDir)

    /** The finished hour folders by address, or null while the file has not been read. */
    private var finished: MutableMap<String, StoredFolder>? = null
    private var isUnsaved = false

    private val recent = HashMap<String, Timed<EcccFolderListing>>()

    // Insertion order is age order: putCapFile() removes an existing key first.
    private val capFiles = LinkedHashMap<String, Timed<CapAlert>>()

    /** Keeps the finished hour folders in [cacheDir] from now on. */
    @Synchronized
    fun useCacheDir(cacheDir: File?) {
        val file = storeFileIn(cacheDir)
        if (file == storeFile) return
        storeFile = file
        forgetMemory()
    }

    /** What the folder at [url] is known to list at [now], or null when the server must be asked. */
    @Synchronized
    fun listing(url: String, now: Instant): EcccFolderListing? {
        recent[url]?.takeIf { it.isYoungerThan(SHARE_TIME, now) }?.let { return it.value }
        return finishedFolders(now)[url]?.takeIf { now.epochSecond - it.listedAt < USE_TIME.seconds }
            ?.let { EcccFolderListing(files = it.files.orEmpty().filterNotNull()) }
    }

    /** Forgets every folder that lists a file named [fileName], which the server does not have (any more); see [save]. */
    @Synchronized
    fun forgetFoldersWith(fileName: String, now: Instant) {
        fun lists(files: List<String?>?) = files.orEmpty().any { it?.substringAfterLast("/") == fileName }
        recent.values.removeIf { lists(it.value.files) }
        if (finishedFolders(now).values.removeIf { lists(it.files) }) isUnsaved = true
    }

    /** Shares the [listing] of any folder, asked for at [askedAt], with the other tabs of the sync. */
    @Synchronized
    fun share(url: String, listing: EcccFolderListing, askedAt: Instant) {
        recent.values.removeIf { !it.isYoungerThan(SHARE_TIME, askedAt) }
        recent[url] = Timed(listing, askedAt)
    }

    /**
     * Remembers the [files] of the hour folder at [url], unless it was not finished at [askedAt]; see [save].
     * An hour folder exists only because a file was filed in it, so one without files is asked for again.
     */
    @Synchronized
    fun remember(url: String, files: List<String>, hourEnd: Instant, askedAt: Instant) {
        if (files.isEmpty() || !isFinished(hourEnd, askedAt)) return
        finishedFolders(askedAt)[url] = StoredFolder(hourEnd.epochSecond, askedAt.epochSecond, files)
        isUnsaved = true
    }

    /** Writes the finished hour folders to the file if they changed, without those that no sync lists any more. */
    @Synchronized
    fun save(now: Instant) {
        val file = storeFile ?: return
        if (!isUnsaved) return
        val folders = finishedFolders(now)
        folders.values.removeIf { now.epochSecond - it.hourEnd > KEEP_TIME.seconds }
        try {
            file.parentFile?.mkdirs()
            val beside = File(file.path + ".tmp")
            beside.writeText(Gson().toJson(Store(STORE_VERSION, folders)))
            Files.move(beside.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            isUnsaved = false
        } catch (e: Exception) {
            Log.w(TAG, "The finished ECCC hour folders could not be saved (${errorName(e)})")
        }
    }

    /** The CAP file read from [url] less than [CAP_FILE_TIME] before [now], or null. */
    @Synchronized
    fun capFile(url: String, now: Instant): CapAlert? =
        capFiles[url]?.takeIf { it.isYoungerThan(CAP_FILE_TIME, now) }?.value

    /** Keeps the CAP file at [url], asked for at [askedAt]; the oldest ones beyond [MAX_CAP_FILES] go. */
    @Synchronized
    fun putCapFile(url: String, alert: CapAlert, askedAt: Instant) {
        capFiles.values.removeIf { !it.isYoungerThan(CAP_FILE_TIME, askedAt) }
        capFiles.remove(url)
        capFiles[url] = Timed(alert, askedAt)
        if (capFiles.size > MAX_CAP_FILES) capFiles.remove(capFiles.keys.first())
    }

    /** Forgets everything, in memory and on disk. */
    @Synchronized
    fun clear() {
        forgetMemory()
        val file = storeFile ?: return
        if (file.exists() && !file.delete()) Log.w(TAG, "The finished ECCC hour folders could not be deleted")
    }

    private fun forgetMemory() {
        finished = null
        isUnsaved = false
        recent.clear()
        capFiles.clear()
    }

    /** The finished hour folders, read from the file the first time, without those listed later than [now]. */
    private fun finishedFolders(now: Instant): MutableMap<String, StoredFolder> {
        val folders = finished ?: readStore().also { finished = it }
        // Saved without them too: once the clock has passed that time again, they would look right.
        if (folders.values.removeIf { it.listedAt > now.epochSecond }) isUnsaved = true
        return folders
    }

    /** The usable folders in the file; none when it is missing, unreadable or of another version. */
    private fun readStore(): MutableMap<String, StoredFolder> {
        val folders = mutableMapOf<String, StoredFolder>()
        try {
            val file = storeFile?.takeIf { it.isFile } ?: return folders
            val store: Store? = Gson().fromJson(file.readText(), Store::class.java)
            if (store?.version != STORE_VERSION) return folders
            for ((url, folder) in store.folders.orEmpty()) {
                val files = folder?.files ?: continue
                if (files.isNotEmpty() && null !in files && folder.listedAt - folder.hourEnd >= LATE_FILES.seconds) folders[url] = folder
            }
        } catch (e: Exception) {
            Log.w(TAG, "The finished ECCC hour folders could not be read, they are asked for again (${errorName(e)})")
            folders.clear()
        }
        return folders
    }

    companion object {
        private const val TAG = "EcccFolderMemo"
        private const val STORE_VERSION = 1

        /** The file of the finished hour folders, in the cache folder. */
        const val STORE_PATH = "eccc/hour_folders.json"

        /**
         * How long after its hour a folder may still get files, with a wide margin. Measured on dd.weather.gc.ca on
         * 2026-12-21, in 540 hour folders of 6 offices over 15 days: up to 21 minutes (20261221/CWHX/08).
         */
        private val LATE_FILES = Duration.ofHours(2)

        /** How long a finished folder is used before it is asked for again: a file may come later still after an outage. */
        private val USE_TIME = Duration.ofHours(4)

        /** Longer than the 24 hours a sync looks back. */
        private val KEEP_TIME = Duration.ofHours(26)
        private val SHARE_TIME = Duration.ofSeconds(60)
        private val CAP_FILE_TIME = Duration.ofMinutes(10)
        private const val MAX_CAP_FILES = 1000

        /** The memo of the app: its cache folder is set when the preferences are first opened. */
        val shared = EcccFolderMemo()

        /** Whether the hour that ended at [hourEnd] gets no more files at [at]. */
        fun isFinished(hourEnd: Instant, at: Instant): Boolean = !at.isBefore(hourEnd.plus(LATE_FILES))

        private fun storeFileIn(cacheDir: File?): File? = cacheDir?.let { File(it, STORE_PATH) }
    }
}
