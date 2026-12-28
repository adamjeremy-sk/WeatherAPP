// Keeps the one map of the app, read when the first globe asks for it.
package com.weatherapp.libre.globe

import android.content.res.AssetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class GlobeMapStore {
    private val lock = Mutex()
    private var map: GlobeMap? = null

    /** The lock is taken and given back off the caller's thread: a screen that ends meanwhile would else never give it back. */
    suspend fun map(assets: AssetManager): GlobeMap = withContext(Dispatchers.IO) {
        lock.withLock { map ?: GlobeMap.read(assets).also { map = it } }
    }

    companion object {
        val OF_THE_APP = GlobeMapStore()
    }
}
