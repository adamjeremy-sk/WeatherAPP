// The files of the charts, in the cache folder: one folder, each file named after its place and what it holds.
package com.weatherapp.libre.charts

import android.content.Context
import android.util.Log
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale

/** A read never throws, and a file that cannot be written is logged and not kept. File names hold no coordinates. */
class ChartStore(private val context: Context) {

    private fun folder() = File(context.cacheDir, FOLDER_NAME)

    fun files(): List<File> = folder().listFiles().orEmpty().filter { it.isFile }.sortedBy { it.name }

    fun read(name: String): String? = try {
        File(folder(), name).takeIf { it.isFile }?.readText()
    } catch (e: IOException) {
        Log.w(TAG, "A chart file could not be read (${e.javaClass.simpleName})")
        null
    }

    /** Writes beside the file and renames, so that a reader never finds a part. */
    fun write(name: String, text: String) {
        try {
            val folder = folder().apply { mkdirs() }
            val unfinished = File.createTempFile("unfinished", null, folder)
            unfinished.writeText(text)
            Files.move(unfinished.toPath(), File(folder, name).toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (e: IOException) {
            Log.w(TAG, "A chart file could not be stored (${e.javaClass.simpleName})")
        }
    }

    fun delete(name: String) {
        File(folder(), name).delete()
    }

    fun nameFor(latitude: Double, longitude: Double, what: String): String = "${placeKey(latitude, longitude)}.$what"

    /** Removes the files of every place but [places], given as latitude and longitude. */
    fun keepOnly(places: List<Pair<Double, Double>>) {
        val kept = places.map { placeKey(it.first, it.second) }.toSet()
        files().filter { '.' in it.name && it.name.substringBefore('.') !in kept }.forEach { it.delete() }
    }

    private fun placeKey(latitude: Double, longitude: Double): String {
        val text = String.format(Locale.US, "%.4f_%.4f", latitude, longitude)
        return MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).take(8)
            .joinToString("") { "%02x".format(Locale.US, it) }
    }

    companion object {
        private const val TAG = "ChartStore"
        const val FOLDER_NAME = "charts"
    }
}
