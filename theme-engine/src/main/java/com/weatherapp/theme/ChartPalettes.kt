// The charts' colours in each theme: a quiet ground that is a little darker at night, and lines in the accent of the theme.
package com.weatherapp.theme

import android.graphics.Color

internal object ChartPalettes {

    private fun chart(
        night: String,
        day: String,
        today: String,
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
        night = Color.parseColor(night), day = Color.parseColor(day), today = Color.parseColor(today),
        happened = Color.parseColor(happened), before = Color.parseColor(before), rain = Color.parseColor(rain),
        label = Color.parseColor(label), value = Color.parseColor(value),
        high = Color.parseColor(high), low = Color.parseColor(low), normal = Color.parseColor(normal),
        even = Color.parseColor(even), warm = Color.parseColor(warm), cold = Color.parseColor(cold)
    )

    val LIGHT = chart(
        night = "#E7EAED", day = "#F8FAFC", today = "#D1E7F4",
        happened = "#0284C7", before = "#2B3A55", rain = "#07478F", label = "#232D40", value = "#0F172A",
        high = "#A83A00", low = "#0A5296", normal = "#CDD1D6", even = "#DEE1E5", warm = "#F2A067", cold = "#8FC0EC"
    )

    val DARK = chart(
        night = "#0F172A", day = "#1A2537", today = "#183C57",
        happened = "#38BDF8", before = "#CBD5E1", rain = "#5CC2FF", label = "#E0E6ED", value = "#FFFFFF",
        high = "#F0914A", low = "#58ACEE", normal = "#3D4555", even = "#303849", warm = "#96400F", cold = "#1B5C9E"
    )

    val CREMA = chart(
        night = "#E4DBD1", day = "#F3EBE1", today = "#EBD3C2",
        happened = "#BF5621", before = "#2B3A55", rain = "#07478F", label = "#32261F", value = "#1C120C",
        high = "#A83A00", low = "#0A5296", normal = "#CCC4BA", even = "#DCD3CA", warm = "#F2A067", cold = "#8FC0EC"
    )

    val CHARCOAL = chart(
        night = "#121212", day = "#212121", today = "#243644",
        happened = "#64B5F6", before = "#CBD5E1", rain = "#5CC2FF", label = "#E0E0E0", value = "#FFFFFF",
        high = "#F0914A", low = "#58ACEE", normal = "#3F3F3F", even = "#333333", warm = "#96400F", cold = "#1B5C9E"
    )

    val COBALT = chart(
        night = "#0A1128", day = "#011E4F", today = "#143756",
        happened = "#38BDF8", before = "#CBD5E1", rain = "#5CC2FF", label = "#D4D9EC", value = "#FFFFFF",
        high = "#F0914A", low = "#58ACEE", normal = "#363D53", even = "#2A3147", warm = "#96400F", cold = "#1B5C9E"
    )

    val JADE = chart(
        night = "#0B1D17", day = "#112B24", today = "#12453C",
        happened = "#2DD4BF", before = "#CBD5E1", rain = "#5CC2FF", label = "#CAF8E3", value = "#FFFFFF",
        high = "#F0914A", low = "#58ACEE", normal = "#354D44", even = "#2A4038", warm = "#96400F", cold = "#1B5C9E"
    )

    val AURORA = chart(
        night = "#0D0E15", day = "#1D1E25", today = "#272A47",
        happened = "#818CF8", before = "#CBD5E1", rain = "#5CC2FF", label = "#E0E6ED", value = "#FFFFFF",
        high = "#F0914A", low = "#58ACEE", normal = "#3B3E45", even = "#2F3138", warm = "#96400F", cold = "#1B5C9E"
    )

    val TERRACOTTA = chart(
        night = "#DBCDC4", day = "#EADCD3", today = "#DDC1B4",
        happened = "#9A3412", before = "#2B3A55", rain = "#07478F", label = "#342019", value = "#1F110B",
        high = "#A83A00", low = "#0A5296", normal = "#C6B6AE", even = "#D4C5BD", warm = "#F2A067", cold = "#8FC0EC"
    )

    val FROST = chart(
        night = "#DFE9F3", day = "#F0F9FF", today = "#CAE6F6",
        happened = "#0282C5", before = "#2B3A55", rain = "#07478F", label = "#0C285B", value = "#031B2E",
        high = "#A83A00", low = "#0A5296", normal = "#C2CFDE", even = "#D5E0EB", warm = "#F2A067", cold = "#8FC0EC"
    )

    val ORANGE_GROVE = chart(
        night = "#DDE4D5", day = "#EEF4E6", today = "#EBE0C2",
        happened = "#B66807", before = "#2B3A55", rain = "#07478F", label = "#1A3112", value = "#0F240A",
        high = "#A83A00", low = "#0A5296", normal = "#C4CDBC", even = "#D5DDCD", warm = "#F2A067", cold = "#8FC0EC"
    )

    val FRUTIGER_AERO = chart(
        night = "#E0E7EC", day = "#F2F7FA", today = "#CBEFEE",
        happened = "#038E8A", before = "#2B3A55", rain = "#07478F", label = "#203B52", value = "#0A2540",
        high = "#A83A00", low = "#0A5296", normal = "#C8D1D8", even = "#D9E0E6", warm = "#F2A067", cold = "#8FC0EC"
    )

    val HARDY_HERON = chart(
        night = "#2A1A10", day = "#3A2418", today = "#542714",
        happened = "#E95420", before = "#CBD5E1", rain = "#5CC2FF", label = "#C6B09E", value = "#F2E8DC",
        high = "#F0914A", low = "#58ACEE", normal = "#4C3B2F", even = "#433227", warm = "#96400F", cold = "#1B5C9E"
    )
}
