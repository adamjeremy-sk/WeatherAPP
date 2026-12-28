// Tests that the map is read once for all globes, and that a globe that is given up while it is read does not keep it from the others.
package com.weatherapp.libre.globe

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GlobeMapStoreTest {

    private val assets get() = RuntimeEnvironment.getApplication().assets

    /** A thread that takes up the first piece of work and none after it, as the main thread of a screen that has ended. */
    private class EndsAfterTheFirst : CoroutineDispatcher() {
        private var count = 0
        val wasAskedAgain = CountDownLatch(1)

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            if (count++ == 0) block.run() else wasAskedAgain.countDown()
        }
    }

    @Test
    fun aGlobeThatIsGivenUpDoesNotKeepTheMapFromTheOthers() {
        val store = GlobeMapStore()
        val ended = EndsAfterTheFirst()
        CoroutineScope(ended).launch { store.map(assets) }
        assertTrue("Sanity: the map was read", ended.wasAskedAgain.await(10, TimeUnit.SECONDS))
        val map = runBlocking { withTimeoutOrNull(5_000) { store.map(assets) } }
        assertTrue("The next globe waits for ever", map != null)
    }

    @Test
    fun allGlobesHaveTheSameMap() = runBlocking {
        val store = GlobeMapStore()
        assertEquals(1, List(5) { async { store.map(assets) } }.awaitAll().distinct().size)
    }
}
