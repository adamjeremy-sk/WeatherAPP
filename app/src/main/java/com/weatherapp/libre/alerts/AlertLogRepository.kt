package com.weatherapp.libre.alerts

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The history of the alerts that were announced, newest first, in one JSON list. */
object AlertLogRepository {
    private const val TAG = "AlertLogRepository"
    private const val PREFS_NAME = "alert_log_prefs"
    private const val KEY_ENTRIES = "alert_log_entries_v1"

    /** A damaged list as it was found, so that it can still be looked at; the next version may drop it. */
    private const val KEY_DAMAGED = "alert_log_entries_v1_damaged"
    private const val MAX_ENTRIES = 200
    private val gson = Gson()
    private val logMutex = Mutex()

    suspend fun saveEntry(context: Context, entry: AlertLogEntry) = logMutex.withLock {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_ENTRIES, null)
        val readable = parse(stored)
        val currentEntries = readable.orEmpty().toMutableList()
        currentEntries.add(0, entry)
        if (currentEntries.size > MAX_ENTRIES) {
            currentEntries.subList(MAX_ENTRIES, currentEntries.size).clear()
        }
        val editor = prefs.edit().putString(KEY_ENTRIES, gson.toJson(currentEntries))
        if (readable == null) editor.putString(KEY_DAMAGED, stored)
        editor.apply()
    }

    fun getAllEntries(context: Context): List<AlertLogEntry> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return parse(prefs.getString(KEY_ENTRIES, null)).orEmpty()
    }

    /** The entries in [json], none when there is no list, or null when it is damaged. */
    private fun parse(json: String?): List<AlertLogEntry>? {
        if (json == null) return emptyList()
        return try {
            val type = object : TypeToken<List<AlertLogEntry>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            // The entries name places, so the log gets the class only.
            Log.w(TAG, "Damaged alert log read as empty (${errorName(e)})")
            null
        }
    }

    suspend fun clearAll(context: Context) = logMutex.withLock {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_ENTRIES).remove(KEY_DAMAGED).apply()
    }
}
