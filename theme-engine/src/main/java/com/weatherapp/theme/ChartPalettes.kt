// The charts' colours in each theme: night, twilight, golden hour and day in the tone of the theme, and lines that stand out from all four.
package com.weatherapp.theme

import android.graphics.Color

internal object ChartPalettes {

    private fun chart(
        night: String,
        twilight: String,
        golden: String,
        day: String,
        happened: String,
        before: String,
        rain: String,
        label: String,
        value: String,
        high: String,
        low: String,
        normal: String,
        even: String,
        warm: String,
        cold: String
    ) = ChartColors(
        night = Color.parseColor(night), twilight = Color.parseColor(twilight), golden = Color.parseColor(golden), day = Color.parseColor(day),
        happened = Color.parseColor(happened), before = Color.parseColor(before), rain = Color.parseColor(rain),
        label = Color.parseColor(label), value = Color.parseColor(value),
        high = Color.parseColor(high), low = Color.parseColor(low), normal = Color.parseColor(normal),
        even = Color.parseColor(even), warm = Color.parseColor(warm), cold = Color.parseColor(cold)
    )

    val LIGHT = chart(
        night = "#B6BED0", twilight = "#D4CCEF", golden = "#FBE2BD", day = "#D5EAFA",
        happened = "#8A3B00", before = "#2B3A55", rain = "#07478F", label = "#232D40", value = "#0F172A",
        high = "#A83A00", low = "#0A5296", normal = "#CDD1D6", even = "#DEE1E5", warm = "#F2A067", cold = "#8FC0EC"
    )

    val DARK = chart(
        night = "#0A0F1B", twilight = "#27214E", golden = "#412E1F", day = "#1E3C5D",
        happened = "#FBBF24", before = "#CBD5E1", rain = "#5CC2FF", label = "#E0E6ED", value = "#FFFFFF",
        high = "#F0914A", low = "#58ACEE", normal = "#3D4555", even = "#303849", warm = "#96400F", cold = "#1B5C9E"
    )

    val CREMA = chart(
        night = "#B3B5C0", twilight = "#D1C2DD", golden = "#F7D9AC", day = "#D2DFE7",
        happened = "#8A3B00", before = "#2B3A55", rain = "#07478F", label = "#32261F", value = "#1C120C",
        high = "#A83A00", low = "#0A5296", normal = "#CCC4BA", even = "#DCD3CA", warm = "#F2A067", cold = "#8FC0EC"
    )

    val CHARCOAL = chart(
        night = "#0C0C0C", twilight = "#281F43", golden = "#432B13", day = "#203A53",
        happened = "#FBBF24", before = "#CBD5E1", rain = "#5CC2FF", label = "#E0E0E0", value = "#FFFFFF",
        high = "#F0914A", low = "#58ACEE", normal = "#3F3F3F", even = "#333333", warm = "#96400F", cold = "#1B5C9E"
    )

    val COBALT = chart(
        night = "#060B1A", twilight = "#251F4D", golden = "#3F2B1E", day = "#1C395D",
        happened = "#FBBF24", before = "#CBD5E1", rain = "#5CC2FF", label = "#D4D9EC", value = "#FFFFFF",
        high = "#F0914A", low = "#58ACEE", normal = "#363D53", even = "#2A3147", warm = "#96400F", cold = "#1B5C9E"
    )

    val JADE = chart(
        night = "#07130F", twilight = "#252445", golden = "#3F3116", day = "#1D3E55",
        happened = "#FBBF24", before = "#CBD5E1", rain = "#5CC2FF", label = "#CAF8E3", value = "#FFFFFF",
        high = "#F0914A", low = "#58ACEE", normal = "#354D44", even = "#2A4038", warm = "#96400F", cold = "#1B5C9E"
    )

    val AURORA = chart(
        night = "#08090E", twilight = "#261D44", golden = "#402915", day = "#1D3854",
        happened = "#FBBF24", before = "#CBD5E1", rain = "#5CC2FF", label = "#E0E6ED", value = "#FFFFFF",
        high = "#F0914A", low = "#58ACEE", normal = "#3B3E45", even = "#2F3138", warm = "#96400F", cold = "#1B5C9E"
    )

    val TERRACOTTA = chart(
        night = "#AEACB8", twilight = "#CBB8D4", golden = "#F2CFA3", day = "#CBD4DD",
        happened = "#8A3B00", before = "#2B3A55", rain = "#07478F", label = "#342019", value = "#1F110B",
        high = "#A83A00", low = "#0A5296", normal = "#C6B6AE", even = "#D4C5BD", warm = "#F2A067", cold = "#8FC0EC"
    )

    val FROST = chart(
        night = "#B1BDD2", twilight = "#CFCBF1", golden = "#F5E2BF", day = "#D0E9FC",
        happened = "#8A3B00", before = "#2B3A55", rain = "#07478F", label = "#0C285B", value = "#031B2E",
        high = "#A83A00", low = "#0A5296", normal = "#C2CFDE", even = "#D5E0EB", warm = "#F2A067", cold = "#8FC0EC"
    )

    val ORANGE_GROVE = chart(
        night = "#B0BAC3", twilight = "#CDC8E1", golden = "#F4DEAF", day = "#CEE5EA",
        happened = "#8A3B00", before = "#2B3A55", rain = "#07478F", label = "#1A3112", value = "#0F240A",
        high = "#A83A00", low = "#0A5296", normal = "#C4CDBC", even = "#D5DDCD", warm = "#F2A067", cold = "#8FC0EC"
    )

    val FRUTIGER_AERO = chart(
        night = "#B2BCCF", twilight = "#D0CAEE", golden = "#F7E0BC", day = "#D1E8F9",
        happened = "#8A3B00", before = "#2B3A55", rain = "#07478F", label = "#203B52", value = "#0A2540",
        high = "#A83A00", low = "#0A5296", normal = "#C8D1D8", even = "#D9E0E6", warm = "#F2A067", cold = "#8FC0EC"
    )

    val HARDY_HERON = chart(
        night = "#1B110A", twilight = "#342342", golden = "#4E2F12", day = "#2A3D52",
        happened = "#FBBF24", before = "#CBD5E1", rain = "#5CC2FF", label = "#C6B09E", value = "#F2E8DC",
        high = "#F0914A", low = "#58ACEE", normal = "#4C3B2F", even = "#433227", warm = "#96400F", cold = "#1B5C9E"
    )
}
