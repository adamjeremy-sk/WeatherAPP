// Reads the event codes (VTEC) of the U.S. National Weather Service: what a message does to its event, and how important that is.
package com.weatherapp.libre.alerts.providers.nws

/**
 * Of a code such as "/O.CON.KDLH.WS.W.0009.000000T0000Z-261224T1800Z/", the [action] is CON and the [significance] W. [hasNoEnd]: the event
 * holds until further notice, which the code says with zeros for its end.
 */
internal data class NwsVtec(val action: String, val significance: Char, val hasNoEnd: Boolean) {

    /**
     * Whether the message says that the event is cancelled or replaced by another one. EXP is no such action: the office may announce the end
     * ten minutes ahead (https://www.weather.gov/vtec/EXP), and until then the event is in force.
     */
    val isOver: Boolean get() = action in OVER

    val isRunningOut: Boolean get() = action == "EXP"

    companion object {
        const val WARNING = 'W'
        const val WATCH = 'A'

        private val OVER = setOf("CAN", "UPG")
        private val CODE = Regex("""^/[A-Z]\.([A-Z]{3})\.[A-Z]{4}\.[A-Z]{2}\.([A-Z])\.""")

        /** Null when [code] is of another form, such as the one for the crest of a river. */
        fun parseOrNull(code: String): NwsVtec? =
            CODE.find(code.trim())?.let { NwsVtec(it.groupValues[1], it.groupValues[2].single(), hasNoEnd = code.trim().endsWith("-000000T0000Z/")) }
    }
}
