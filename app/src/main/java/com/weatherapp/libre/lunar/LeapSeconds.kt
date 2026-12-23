// Gives TT minus UTC, exact since 1972-01-01, from the IERS leap-second table.
// Source of the table: https://hpiers.obspm.fr/iers/bul/bulc/ntp/leap-seconds.list, retrieved 2026-12-21 and saved in
// docs/sources/r2-reference/leap-seconds.list; copied from there by a shell pipeline. Checked by TimeScaleGoldenTest.
package com.weatherapp.libre.lunar

object LeapSeconds {

    /** TT is defined as TAI + 32.184 s. */
    private const val TT_MINUS_TAI_SECONDS = 32.184
    private const val SECONDS_PER_DAY = 86400.0

    /** 1970-01-01T00:00:00Z in NTP seconds, which count from 1900-01-01, and as a Julian Date. */
    private const val UNIX_EPOCH_NTP_SECONDS = 2208988800L
    private const val UNIX_EPOCH_JD = 2440587.5

    /** The start of each step in NTP seconds, and TAI minus UTC in seconds from then on. */
    internal val TABLE: List<Pair<Long, Int>> = listOf(
        2272060800L to 10, // 1 Jan 1972
        2287785600L to 11, // 1 Jul 1972
        2303683200L to 12, // 1 Jan 1973
        2335219200L to 13, // 1 Jan 1974
        2366755200L to 14, // 1 Jan 1975
        2398291200L to 15, // 1 Jan 1976
        2429913600L to 16, // 1 Jan 1977
        2461449600L to 17, // 1 Jan 1978
        2492985600L to 18, // 1 Jan 1979
        2524521600L to 19, // 1 Jan 1980
        2571782400L to 20, // 1 Jul 1981
        2603318400L to 21, // 1 Jul 1982
        2634854400L to 22, // 1 Jul 1983
        2698012800L to 23, // 1 Jul 1985
        2776982400L to 24, // 1 Jan 1988
        2840140800L to 25, // 1 Jan 1990
        2871676800L to 26, // 1 Jan 1991
        2918937600L to 27, // 1 Jul 1992
        2950473600L to 28, // 1 Jul 1993
        2982009600L to 29, // 1 Jul 1994
        3029443200L to 30, // 1 Jan 1996
        3076704000L to 31, // 1 Jul 1997
        3124137600L to 32, // 1 Jan 1999
        3345062400L to 33, // 1 Jan 2006
        3439756800L to 34, // 1 Jan 2009
        3550089600L to 35, // 1 Jul 2012
        3644697600L to 36, // 1 Jul 2015
        3692217600L to 37, // 1 Jan 2017
    )

    private class Step(val startJdUtc: Double, val ttMinusUtcSeconds: Double)

    private val STEPS_LATEST_FIRST = TABLE.map { (ntpSeconds, taiMinusUtcSeconds) ->
        Step(
            startJdUtc = UNIX_EPOCH_JD + (ntpSeconds - UNIX_EPOCH_NTP_SECONDS) / SECONDS_PER_DAY,
            ttMinusUtcSeconds = TT_MINUS_TAI_SECONDS + taiMinusUtcSeconds
        )
    }.reversed()

    /**
     * TT minus UTC in seconds at a Julian Date in UTC, or null before 1972-01-01. After the last step its value stays:
     * UTC is defined by this table, not by the Earth's rotation, and no further leap second is announced.
     */
    fun ttMinusUtcSecondsAtUtc(jdUtc: Double): Double? =
        STEPS_LATEST_FIRST.firstOrNull { jdUtc >= it.startJdUtc }?.ttMinusUtcSeconds

    /** The same at a Julian Ephemeris Day in TT. A time inside a leap second has the value before the step. */
    fun ttMinusUtcSecondsAtTT(jdeTT: Double): Double? =
        STEPS_LATEST_FIRST.firstOrNull { jdeTT - it.ttMinusUtcSeconds / SECONDS_PER_DAY >= it.startJdUtc }
            ?.ttMinusUtcSeconds
}
