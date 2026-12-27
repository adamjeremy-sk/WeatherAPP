// Keeps the one map of the app, read when the first globe asks for it.
package com.weatherapp.libre.globe

import android.content.res.AssetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal object GlobeMapStore {
    private val lock = Mutex()
    private var map: GlobeMap? = null

    suspend fun map(assets: AssetManager): GlobeMap = lock.withLock {
        map ?: withContext(Dispatchers.IO) { GlobeMap.read(assets) }.also { map = it }
    }
}
