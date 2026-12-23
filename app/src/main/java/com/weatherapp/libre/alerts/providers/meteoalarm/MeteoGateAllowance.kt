// Remembers which of the two MeteoGate request allowances is used up, and until when.
package com.weatherapp.libre.alerts.providers.meteoalarm

/**
 * MeteoGate counts requests without a key per client address, and requests with the key per key, which all users of
 * the app share. So the key is spent only while the free allowance is used up. In memory only: after a restart one
 * request finds out again. Thread-safe.
 */
class MeteoGateAllowance(private var hasKey: Boolean, private val nowMillis: () -> Long) {

    enum class Next { WITHOUT_KEY, WITH_KEY, NOT_NOW }

    private var freeAgainAtMillis = 0L
    private var keyAgainAtMillis = 0L
    private var keyFirstUntilMillis = 0L

    /** How the next request may go: without the key as soon as that is possible, else with it as soon as that is. */
    @Synchronized
    fun next(): Next {
        val canUseKey = hasKey && !isAhead(keyAgainAtMillis)
        return when {
            canUseKey && isAhead(keyFirstUntilMillis) -> Next.WITH_KEY
            !isAhead(freeAgainAtMillis) -> Next.WITHOUT_KEY
            canUseKey -> Next.WITH_KEY
            else -> Next.NOT_NOW
        }
    }

    /** The service wants a key from this address: for an hour the key goes first. */
    @Synchronized
    fun freeIsRefused() {
        keyFirstUntilMillis = nowMillis() + MAX_WAIT_MILLIS
    }

    /** The service does not accept the key: from now on there is none. */
    @Synchronized
    fun keyIsRejected() {
        hasKey = false
    }

    @Synchronized
    fun freeIsUsedUpFor(waitMillis: Long) {
        freeAgainAtMillis = nowMillis() + waitMillis.coerceAtMost(MAX_WAIT_MILLIS)
    }

    @Synchronized
    fun keyIsUsedUpFor(waitMillis: Long) {
        keyAgainAtMillis = nowMillis() + waitMillis.coerceAtMost(MAX_WAIT_MILLIS)
    }

    /** No wait is longer than the longest one, so a time further ahead comes from a clock that was set back. */
    private fun isAhead(timeMillis: Long): Boolean = timeMillis - nowMillis() in 1..MAX_WAIT_MILLIS

    companion object {
        /** The service counts per hour. */
        const val MAX_WAIT_MILLIS: Long = 60 * 60_000L
    }
}
