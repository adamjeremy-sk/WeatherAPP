// Holds the periodic terms of the Moon's phase times: Jean Meeus, Astronomical Algorithms, 2nd ed., ch. 49.
// The numbers come from the transcription in the astronomia package (https://github.com/commenthol/astronomia,
// src/moonphase.js; copyright 2013 Sonia Keys, 2016 commenthol; MIT licence). The rows are generated from
// docs/sources/r2-reference/astronomia-tests/moonphase.src.js (nfc with nc and fc, flc, a with ac); never edit them by hand.
// One number differs from that file: the constant of the first additional term is 299.77 as in the book, not 299.7.
package com.weatherapp.libre.lunar

internal object MoonPhaseTerms {

    /**
     * One periodic term: the multiples of M', M, F and Omega in the argument of the sine, the power of E that
     * multiplies it, and the coefficient in days.
     */
    class PhaseTerm(val mDash: Int, val m: Int, val f: Int, val omega: Int, val ePower: Int, val days: Double)

    /** One additional term: the constant (degrees) and the rate (degrees per lunation) of its argument, and the coefficient in days. */
    class AdditionalTerm(val constantDeg: Double, val degPerLunation: Double, val days: Double)

    val NEW_MOON: List<PhaseTerm> = listOf(
        PhaseTerm(1, 0, 0, 0, 0, -0.4072),
        PhaseTerm(0, 1, 0, 0, 1, 0.17241),
        PhaseTerm(2, 0, 0, 0, 0, 0.01608),
        PhaseTerm(0, 0, 2, 0, 0, 0.01039),
        PhaseTerm(1, -1, 0, 0, 1, 0.00739),
        PhaseTerm(1, 1, 0, 0, 1, -0.00514),
        PhaseTerm(0, 2, 0, 0, 2, 0.00208),
        PhaseTerm(1, 0, -2, 0, 0, -0.00111),
        PhaseTerm(1, 0, 2, 0, 0, -0.00057),
        PhaseTerm(2, 1, 0, 0, 1, 0.00056),
        PhaseTerm(3, 0, 0, 0, 0, -0.00042),
        PhaseTerm(0, 1, 2, 0, 1, 0.00042),
        PhaseTerm(0, 1, -2, 0, 1, 0.00038),
        PhaseTerm(2, -1, 0, 0, 1, -0.00024),
        PhaseTerm(0, 0, 0, 1, 0, -0.00017),
        PhaseTerm(1, 2, 0, 0, 0, -0.00007),
        PhaseTerm(2, 0, -2, 0, 0, 0.00004),
        PhaseTerm(0, 3, 0, 0, 0, 0.00004),
        PhaseTerm(1, 1, -2, 0, 0, 0.00003),
        PhaseTerm(2, 0, 2, 0, 0, 0.00003),
        PhaseTerm(1, 1, 2, 0, 0, -0.00003),
        PhaseTerm(1, -1, 2, 0, 0, 0.00003),
        PhaseTerm(1, -1, -2, 0, 0, -0.00002),
        PhaseTerm(3, 1, 0, 0, 0, -0.00002),
        PhaseTerm(4, 0, 0, 0, 0, 0.00002)
    )

    val FULL_MOON: List<PhaseTerm> = listOf(
        PhaseTerm(1, 0, 0, 0, 0, -0.40614),
        PhaseTerm(0, 1, 0, 0, 1, 0.17302),
        PhaseTerm(2, 0, 0, 0, 0, 0.01614),
        PhaseTerm(0, 0, 2, 0, 0, 0.01043),
        PhaseTerm(1, -1, 0, 0, 1, 0.00734),
        PhaseTerm(1, 1, 0, 0, 1, -0.00515),
        PhaseTerm(0, 2, 0, 0, 2, 0.00209),
        PhaseTerm(1, 0, -2, 0, 0, -0.00111),
        PhaseTerm(1, 0, 2, 0, 0, -0.00057),
        PhaseTerm(2, 1, 0, 0, 1, 0.00056),
        PhaseTerm(3, 0, 0, 0, 0, -0.00042),
        PhaseTerm(0, 1, 2, 0, 1, 0.00042),
        PhaseTerm(0, 1, -2, 0, 1, 0.00038),
        PhaseTerm(2, -1, 0, 0, 1, -0.00024),
        PhaseTerm(0, 0, 0, 1, 0, -0.00017),
        PhaseTerm(1, 2, 0, 0, 0, -0.00007),
        PhaseTerm(2, 0, -2, 0, 0, 0.00004),
        PhaseTerm(0, 3, 0, 0, 0, 0.00004),
        PhaseTerm(1, 1, -2, 0, 0, 0.00003),
        PhaseTerm(2, 0, 2, 0, 0, 0.00003),
        PhaseTerm(1, 1, 2, 0, 0, -0.00003),
        PhaseTerm(1, -1, 2, 0, 0, 0.00003),
        PhaseTerm(1, -1, -2, 0, 0, -0.00002),
        PhaseTerm(3, 1, 0, 0, 0, -0.00002),
        PhaseTerm(4, 0, 0, 0, 0, 0.00002)
    )

    /** First and last quarter, before the correction W. */
    val QUARTER: List<PhaseTerm> = listOf(
        PhaseTerm(1, 0, 0, 0, 0, -0.62801),
        PhaseTerm(0, 1, 0, 0, 1, 0.17172),
        PhaseTerm(1, 1, 0, 0, 1, -0.01183),
        PhaseTerm(2, 0, 0, 0, 0, 0.00862),
        PhaseTerm(0, 0, 2, 0, 0, 0.00804),
        PhaseTerm(1, -1, 0, 0, 1, 0.00454),
        PhaseTerm(0, 2, 0, 0, 2, 0.00204),
        PhaseTerm(1, 0, -2, 0, 0, -0.0018),
        PhaseTerm(1, 0, 2, 0, 0, -0.0007),
        PhaseTerm(3, 0, 0, 0, 0, -0.0004),
        PhaseTerm(2, -1, 0, 0, 1, -0.00034),
        PhaseTerm(0, 1, 2, 0, 1, 0.00032),
        PhaseTerm(0, 1, -2, 0, 1, 0.00032),
        PhaseTerm(1, 2, 0, 0, 2, -0.00028),
        PhaseTerm(2, 1, 0, 0, 1, 0.00027),
        PhaseTerm(0, 0, 0, 1, 0, -0.00017),
        PhaseTerm(1, -1, -2, 0, 0, -0.00005),
        PhaseTerm(2, 0, 2, 0, 0, 0.00004),
        PhaseTerm(1, 1, 2, 0, 0, -0.00004),
        PhaseTerm(1, -2, 0, 0, 0, 0.00004),
        PhaseTerm(1, 1, -2, 0, 0, 0.00003),
        PhaseTerm(0, 3, 0, 0, 0, 0.00003),
        PhaseTerm(2, 0, -2, 0, 0, 0.00002),
        PhaseTerm(1, -1, 2, 0, 0, 0.00002),
        PhaseTerm(3, 1, 0, 0, 0, -0.00002)
    )

    /** All phases. The argument of the first term also has a term in T squared. */
    val ADDITIONAL: List<AdditionalTerm> = listOf(
        AdditionalTerm(299.77, 0.107408, 0.000325),
        AdditionalTerm(251.88, 0.016321, 0.000165),
        AdditionalTerm(251.83, 26.651886, 0.000164),
        AdditionalTerm(349.42, 36.412478, 0.000126),
        AdditionalTerm(84.66, 18.206239, 0.00011),
        AdditionalTerm(141.74, 53.303771, 0.000062),
        AdditionalTerm(207.17, 2.453732, 0.00006),
        AdditionalTerm(154.84, 7.30686, 0.000056),
        AdditionalTerm(34.52, 27.261239, 0.000047),
        AdditionalTerm(207.19, 0.121824, 0.000042),
        AdditionalTerm(291.34, 1.844379, 0.00004),
        AdditionalTerm(161.72, 24.198154, 0.000037),
        AdditionalTerm(239.56, 25.513099, 0.000035),
        AdditionalTerm(331.55, 3.592518, 0.000023)
    )
}
