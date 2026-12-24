// Tests that the main screen of the settings tests sends nothing, also through a shared client that an earlier test made (N-61).
package com.weatherapp.libre.settings

import android.view.View
import com.weatherapp.libre.idleMainLooperUntil
import com.weatherapp.libre.net.sharedHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.ServerSocket
import java.net.SocketAddress
import java.net.URI
import java.util.Collections
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
// The package named here does not exist: naming it gives this class its own Robolectric sandbox, so no earlier test has
// made the shared client here.
@Config(sdk = [34], instrumentedPackages = ["com.weatherapp.libre.ownsandbox.mainscreennetwork"])
class MainScreenNetworkTest : MainScreenSettingsTestBase() {

    /** A proxy on this machine that notes the first line of every request and drops it. */
    private object CountingProxy : ProxySelector() {
        val requests: MutableList<String> = Collections.synchronizedList(mutableListOf<String>())

        private val server by lazy {
            ServerSocket(0, 50, InetAddress.getLoopbackAddress()).also { socket ->
                thread(isDaemon = true) {
                    while (true) socket.accept().use { requests.add(it.getInputStream().bufferedReader().readLine().orEmpty()) }
                }
            }
        }

        override fun select(uri: URI?): List<Proxy> =
            listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress(server.inetAddress, server.localPort)))

        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {}
    }

    /** Makes the shared client before the main screen opens, as an earlier test would: it keeps the selector of that moment. */
    @get:Rule
    val anEarlierTestMadeTheClient = object : ExternalResource() {
        override fun before() {
            val previous = ProxySelector.getDefault()
            ProxySelector.setDefault(CountingProxy)
            try {
                // With any other selector a request could leave the machine, so the main screen must not open then.
                assertSame(CountingProxy, sharedHttpClient.proxySelector)
            } finally {
                ProxySelector.setDefault(previous)
            }
        }
    }

    @Test
    fun theMainScreenSendsNothingThroughAClientThatWasMadeBefore() {
        idleMainLooperUntil { main.binding.layoutError.visibility == View.VISIBLE }

        assertEquals(emptyList<String>(), CountingProxy.requests.toList())
        assertTrue("The forecast was asked of the dead network: ${network.hosts}", network.forecastRequests > 0)
    }
}
