// Remembers which ECCC files concern a place, and the alert that each gave there, for 48 hours.
package com.weatherapp.libre.alerts.providers

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.annotation.Keep
import com.google.gson.Gson
import com.weatherapp.libre.alerts.errorName
import com.weatherapp.libre.alerts.models.UnifiedAlert
import java.util.concurrent.ConcurrentHashMap

interface EcccMemoStore {
    companion object {
        /** Of every key. After it come the language, the office, the place and the file; those of 0.9.0 have no language. */
        const val KEY_PREFIX = "eccc_memo_"
    }

    fun get(key: String): EcccMemoEntry?
    fun put(key: String, entry: EcccMemoEntry)
    fun clear()

    /** The alerts of the matched entries that are still remembered and whose key starts with [keyPrefix]. */
    fun matchedAlerts(keyPrefix: String): List<UnifiedAlert>
}

@Keep
data class EcccMemoEntry(
    val matched: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val alert: UnifiedAlert? = null
)

class InMemoryEcccMemoStore : EcccMemoStore {
    private val memoMap = ConcurrentHashMap<String, EcccMemoEntry>()

    /** One that is too old stays until [putAndPurge] reports it, so that it leaves the disk too. */
    override fun get(key: String): EcccMemoEntry? = memoMap[key]?.takeUnless { isTooOld(it) }

    override fun put(key: String, entry: EcccMemoEntry) {
        putAndPurge(key, entry)
    }

    /** Stores [entry] and returns the keys of those that were removed because they are too old. */
    fun putAndPurge(key: String, entry: EcccMemoEntry): Set<String> {
        val old = memoMap.filterValues { isTooOld(it) }.keys
        memoMap.keys.removeAll(old)
        memoMap[key] = entry
        return old - key
    }

    override fun clear() {
        memoMap.clear()
    }

    override fun matchedAlerts(keyPrefix: String): List<UnifiedAlert> =
        memoMap.keys.filter { it.startsWith(keyPrefix) }.mapNotNull { key -> get(key)?.takeIf { it.matched }?.alert }

    companion object {
        private const val MAX_AGE_MILLIS = 48 * 3600 * 1000L

        fun isTooOld(entry: EcccMemoEntry): Boolean = System.currentTimeMillis() - entry.timestamp > MAX_AGE_MILLIS
    }
}

/**
 * The memo of the app: read from the disk once, when the preferences are first opened, and from then on kept in memory;
 * the disk only follows, so a new file costs one write however much is stored.
 */
object DefaultEcccMemoStore : EcccMemoStore {
    private val memoryStore = InMemoryEcccMemoStore()
    private var prefs: SharedPreferences? = null
    private val gson = Gson()

    fun init(context: Context) {
        synchronized(this) {
            if (prefs == null) {
                try {
                    val appCtx = context.applicationContext ?: context
                    prefs = appCtx.getSharedPreferences("eccc_memo_prefs", Context.MODE_PRIVATE)
                    loadFromPrefs()
                    EcccFolderMemo.shared.useCacheDir(appCtx.cacheDir)
                } catch (e: Exception) {
                    Log.w("EcccProvider", "ECCC memos not set up on disk (${e.javaClass.simpleName})")
                }
            }
        }
    }

    /** What is too old or damaged leaves the disk here: in memory it is not known. */
    private fun loadFromPrefs() {
        val p = prefs ?: return
        val unusable = mutableListOf<String>()
        for ((k, v) in p.all) {
            if (!k.startsWith(EcccMemoStore.KEY_PREFIX)) continue
            val entry = readEntry(v)
            if (entry == null || InMemoryEcccMemoStore.isTooOld(entry)) unusable.add(k) else memoryStore.put(k, entry)
        }
        if (unusable.isNotEmpty()) p.edit().apply { unusable.forEach { remove(it) } }.apply()
    }

    private fun readEntry(stored: Any?): EcccMemoEntry? = try {
        gson.fromJson(stored as String, EcccMemoEntry::class.java)
    } catch (e: Exception) {
        Log.w("EcccProvider", "Corrupted ECCC memo entry left out (${e.javaClass.simpleName})")
        null
    }

    override fun get(key: String): EcccMemoEntry? {
        return memoryStore.get(key)
    }

    override fun put(key: String, entry: EcccMemoEntry) {
        val old = memoryStore.putAndPurge(key, entry)
        val p = prefs ?: return
        try {
            p.edit().putString(key, gson.toJson(entry)).apply { old.forEach { remove(it) } }.apply()
        } catch (e: Exception) {
            Log.w("EcccProvider", "Failed to persist ECCC memo entry (${errorName(e)})")
        }
    }

    override fun clear() {
        memoryStore.clear()
        prefs?.edit()?.clear()?.apply()
    }

    override fun matchedAlerts(keyPrefix: String): List<UnifiedAlert> = memoryStore.matchedAlerts(keyPrefix)
}
