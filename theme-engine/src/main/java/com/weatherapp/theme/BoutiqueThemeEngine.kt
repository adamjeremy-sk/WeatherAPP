package com.weatherapp.theme

import android.graphics.Color

object BoutiqueThemeEngine {

    // The hot day easter egg, the same under every theme.
    const val HEAT_SHIMMER_GLOW = 0x44FFA500 // Warm amber heat glow
    const val HEAT_SHIMMER_HAZE = 0x33FF7700 // Soft hot air haze

    val LIGHT_PALETTE = ColorPalette(
        primary = Color.parseColor("#0284C7"),
        surfaceCard = Color.parseColor("#FFFFFF"),
        surfaceCardSecondary = Color.parseColor("#F1F5F9"),
        backgroundLight = Color.parseColor("#F8FAFC"),
        textPrimary = Color.parseColor("#0F172A"),
        textSecondary = Color.parseColor("#475569"),
        tempHigh = Color.parseColor("#DC2626"),
        tempHighBg = Color.parseColor("#FEE2E2"),
        tempLow = Color.parseColor("#0284C7"),
        tempLowBg = Color.parseColor("#E0F2FE"),
        goldenHourPrimary = Color.parseColor("#D97706"),
        blueHourPrimary = Color.parseColor("#4F46E5"),
        dividerColor = Color.parseColor("#CBD5E1"),
        alertExtreme = Color.parseColor("#DC2626"),
        alertSevere = Color.parseColor("#C2410C"),
        alertModerate = Color.parseColor("#92400E"),
        alertMinor = Color.parseColor("#0369A1"),
        globe = GlobePalettes.LIGHT,
        chart = ChartPalettes.LIGHT
    )

    val DARK_PALETTE = ColorPalette(
        primary = Color.parseColor("#38BDF8"),
        surfaceCard = Color.parseColor("#1E293B"),
        surfaceCardSecondary = Color.parseColor("#334155"),
        backgroundLight = Color.parseColor("#0F172A"),
        textPrimary = Color.parseColor("#FFFFFF"),
        textSecondary = Color.parseColor("#CBD5E1"),
        tempHigh = Color.parseColor("#FF7A59"),
        tempHighBg = Color.parseColor("#3E2723"),
        tempLow = Color.parseColor("#38BDF8"),
        tempLowBg = Color.parseColor("#0D3349"),
        goldenHourPrimary = Color.parseColor("#FBBF24"),
        blueHourPrimary = Color.parseColor("#818CF8"),
        dividerColor = Color.parseColor("#475569"),
        alertExtreme = Color.parseColor("#FF6B6B"),
        alertSevere = Color.parseColor("#FF9900"),
        alertModerate = Color.parseColor("#FFCC00"),
        alertMinor = Color.parseColor("#38BDF8"),
        globe = GlobePalettes.DARK,
        chart = ChartPalettes.DARK
    )

    val CREMA_PALETTE = ColorPalette(
        primary = Color.parseColor("#C05621"),
        surfaceCard = Color.parseColor("#FAF5EF"),
        surfaceCardSecondary = Color.parseColor("#EADFD5"),
        backgroundLight = Color.parseColor("#F3EBE1"),
        textPrimary = Color.parseColor("#1C120C"),
        textSecondary = Color.parseColor("#5A4B43"),
        tempHigh = Color.parseColor("#B91C1C"),
        tempHighBg = Color.parseColor("#FCE8E6"),
        tempLow = Color.parseColor("#15803D"),
        tempLowBg = Color.parseColor("#E8F4F1"),
        goldenHourPrimary = Color.parseColor("#D97706"),
        blueHourPrimary = Color.parseColor("#4338CA"),
        dividerColor = Color.parseColor("#D5C5B8"),
        alertExtreme = Color.parseColor("#B91C1C"),
        alertSevere = Color.parseColor("#C2410C"),
        alertModerate = Color.parseColor("#92400E"),
        alertMinor = Color.parseColor("#0369A1"),
        globe = GlobePalettes.CREMA,
        chart = ChartPalettes.CREMA
    )

    val CHARCOAL_PALETTE = ColorPalette(
        primary = Color.parseColor("#64B5F6"),
        surfaceCard = Color.parseColor("#212121"),
        surfaceCardSecondary = Color.parseColor("#333333"),
        backgroundLight = Color.parseColor("#121212"),
        textPrimary = Color.parseColor("#FFFFFF"),
        textSecondary = Color.parseColor("#CCCCCC"),
        tempHigh = Color.parseColor("#FF8A65"),
        tempHighBg = Color.parseColor("#331D1D"),
        tempLow = Color.parseColor("#64B5F6"),
        tempLowBg = Color.parseColor("#162836"),
        goldenHourPrimary = Color.parseColor("#FBBF24"),
        blueHourPrimary = Color.parseColor("#818CF8"),
        dividerColor = Color.parseColor("#424242"),
        alertExtreme = Color.parseColor("#FF6B6B"),
        alertSevere = Color.parseColor("#FF9900"),
        alertModerate = Color.parseColor("#FFCC00"),
        alertMinor = Color.parseColor("#64B5F6"),
        precipitation = Color.parseColor("#4FC3F7"),
        precipitationBg = Color.parseColor("#01579B"),
        globe = GlobePalettes.CHARCOAL,
        chart = ChartPalettes.CHARCOAL
    )

    val COBALT_PALETTE = ColorPalette(
        primary = Color.parseColor("#38BDF8"),
        surfaceCard = Color.parseColor("#001F54"),
        surfaceCardSecondary = Color.parseColor("#034078"),
        backgroundLight = Color.parseColor("#0A1128"),
        textPrimary = Color.parseColor("#FFFFFF"),
        textSecondary = Color.parseColor("#B8C0E0"),
        tempHigh = Color.parseColor("#FF6B6B"),
        tempHighBg = Color.parseColor("#3A0B14"),
        tempLow = Color.parseColor("#38BDF8"),
        tempLowBg = Color.parseColor("#002855"),
        goldenHourPrimary = Color.parseColor("#FFC107"),
        blueHourPrimary = Color.parseColor("#60A5FA"),
        dividerColor = Color.parseColor("#1282A2"),
        alertExtreme = Color.parseColor("#FF6B6B"),
        alertSevere = Color.parseColor("#FF9900"),
        alertModerate = Color.parseColor("#FFCC00"),
        alertMinor = Color.parseColor("#38BDF8"),
        precipitation = Color.parseColor("#4FC3F7"),
        precipitationBg = Color.parseColor("#01579B"),
        globe = GlobePalettes.COBALT,
        chart = ChartPalettes.COBALT
    )

    val JADE_PALETTE = ColorPalette(
        primary = Color.parseColor("#2DD4BF"),
        surfaceCard = Color.parseColor("#132E27"),
        surfaceCardSecondary = Color.parseColor("#1D4435"),
        backgroundLight = Color.parseColor("#0B1D17"),
        textPrimary = Color.parseColor("#FFFFFF"),
        textSecondary = Color.parseColor("#A7F3D0"),
        tempHigh = Color.parseColor("#FF7675"),
        tempHighBg = Color.parseColor("#3B181A"),
        tempLow = Color.parseColor("#2DD4BF"),
        tempLowBg = Color.parseColor("#0F382C"),
        goldenHourPrimary = Color.parseColor("#FBBF24"),
        blueHourPrimary = Color.parseColor("#60A5FA"),
        dividerColor = Color.parseColor("#235245"),
        alertExtreme = Color.parseColor("#FF7675"),
        alertSevere = Color.parseColor("#FF9900"),
        alertModerate = Color.parseColor("#FFCC00"),
        alertMinor = Color.parseColor("#2DD4BF"),
        precipitation = Color.parseColor("#4FC3F7"),
        precipitationBg = Color.parseColor("#01579B"),
        globe = GlobePalettes.JADE,
        chart = ChartPalettes.JADE
    )

    val AURORA_PALETTE = ColorPalette(
        primary = Color.parseColor("#818CF8"),
        surfaceCard = Color.parseColor("#1B1D28"),
        surfaceCardSecondary = Color.parseColor("#252838"),
        backgroundLight = Color.parseColor("#0D0E15"),
        textPrimary = Color.parseColor("#FFFFFF"),
        textSecondary = Color.parseColor("#CBD5E1"),
        tempHigh = Color.parseColor("#FF75C3"),
        tempHighBg = Color.parseColor("#3B1728"),
        tempLow = Color.parseColor("#38BDF8"),
        tempLowBg = Color.parseColor("#0F2D3A"),
        goldenHourPrimary = Color.parseColor("#FBBF24"),
        blueHourPrimary = Color.parseColor("#A5B4FC"),
        dividerColor = Color.parseColor("#33374C"),
        alertExtreme = Color.parseColor("#FF75C3"),
        alertSevere = Color.parseColor("#FF9900"),
        alertModerate = Color.parseColor("#FFCC00"),
        alertMinor = Color.parseColor("#818CF8"),
        precipitation = Color.parseColor("#4FC3F7"),
        precipitationBg = Color.parseColor("#01579B"),
        globe = GlobePalettes.AURORA,
        chart = ChartPalettes.AURORA
    )

    val TERRACOTTA_PALETTE = ColorPalette(
        primary = Color.parseColor("#9A3412"),
        surfaceCard = Color.parseColor("#FDF8F5"),
        surfaceCardSecondary = Color.parseColor("#F3E2DA"),
        backgroundLight = Color.parseColor("#EADCD3"),
        textPrimary = Color.parseColor("#1F110B"),
        textSecondary = Color.parseColor("#5C3C32"),
        tempHigh = Color.parseColor("#B91C1C"),
        tempHighBg = Color.parseColor("#FADBD8"),
        tempLow = Color.parseColor("#15803D"),
        tempLowBg = Color.parseColor("#E6F4EA"),
        goldenHourPrimary = Color.parseColor("#D97706"),
        blueHourPrimary = Color.parseColor("#4338CA"),
        dividerColor = Color.parseColor("#D9C8BC"),
        alertExtreme = Color.parseColor("#B91C1C"),
        alertSevere = Color.parseColor("#C2410C"),
        alertModerate = Color.parseColor("#92400E"),
        alertMinor = Color.parseColor("#0369A1"),
        globe = GlobePalettes.TERRACOTTA,
        chart = ChartPalettes.TERRACOTTA
    )

    val FROST_PALETTE = ColorPalette(
        primary = Color.parseColor("#0284C7"),
        surfaceCard = Color.parseColor("#E0F2FE"),
        surfaceCardSecondary = Color.parseColor("#BAE6FD"),
        backgroundLight = Color.parseColor("#F0F9FF"),
        textPrimary = Color.parseColor("#031B2E"),
        textSecondary = Color.parseColor("#1E40AF"),
        tempHigh = Color.parseColor("#E11D48"),
        tempHighBg = Color.parseColor("#FFE4E6"),
        tempLow = Color.parseColor("#0284C7"),
        tempLowBg = Color.parseColor("#93C5FD"),
        goldenHourPrimary = Color.parseColor("#D97706"),
        blueHourPrimary = Color.parseColor("#1D4ED8"),
        dividerColor = Color.parseColor("#7DD3FC"),
        alertExtreme = Color.parseColor("#B91C1C"),
        alertSevere = Color.parseColor("#C2410C"),
        alertModerate = Color.parseColor("#92400E"),
        alertMinor = Color.parseColor("#034078"),
        globe = GlobePalettes.FROST,
        chart = ChartPalettes.FROST
    )

    val ORANGE_GROVE_PALETTE = ColorPalette(
        primary = Color.parseColor("#D97706"),
        surfaceCard = Color.parseColor("#FAF7EF"),
        surfaceCardSecondary = Color.parseColor("#D8E6CC"),
        backgroundLight = Color.parseColor("#EEF4E6"),
        textPrimary = Color.parseColor("#0F240A"),
        textSecondary = Color.parseColor("#2D4A21"),
        tempHigh = Color.parseColor("#EA580C"),
        tempHighBg = Color.parseColor("#FFEDD5"),
        tempLow = Color.parseColor("#15803D"),
        tempLowBg = Color.parseColor("#DCFCE7"),
        goldenHourPrimary = Color.parseColor("#D97706"),
        blueHourPrimary = Color.parseColor("#4338CA"),
        dividerColor = Color.parseColor("#C2D4B2"),
        alertExtreme = Color.parseColor("#B91C1C"),
        alertSevere = Color.parseColor("#C2410C"),
        alertModerate = Color.parseColor("#92400E"),
        alertMinor = Color.parseColor("#0369A1"),
        globe = GlobePalettes.ORANGE_GROVE,
        chart = ChartPalettes.ORANGE_GROVE
    )

    val FRUTIGER_AERO_PALETTE = ColorPalette(
        primary = Color.parseColor("#00C4B0"),
        surfaceCard = Color.parseColor("#FFFFFF"),
        surfaceCardSecondary = Color.parseColor("#E1EFF5"),
        backgroundLight = Color.parseColor("#F2F7FA"),
        textPrimary = Color.parseColor("#0A2540"),
        textSecondary = Color.parseColor("#4A6572"),
        tempHigh = Color.parseColor("#E11D48"),
        tempHighBg = Color.parseColor("#FCE8E6"),
        tempLow = Color.parseColor("#00A896"),
        tempLowBg = Color.parseColor("#D8F3F0"),
        goldenHourPrimary = Color.parseColor("#D97706"),
        blueHourPrimary = Color.parseColor("#0284C7"),
        dividerColor = Color.parseColor("#C2D8E3"),
        alertExtreme = Color.parseColor("#B91C1C"),
        alertSevere = Color.parseColor("#C2410C"),
        alertModerate = Color.parseColor("#92400E"),
        alertMinor = Color.parseColor("#00C4B0"),
        globe = GlobePalettes.FRUTIGER_AERO,
        chart = ChartPalettes.FRUTIGER_AERO
    )

    val HARDY_HERON_PALETTE = ColorPalette(
        primary = Color.parseColor("#E95420"),
        surfaceCard = Color.parseColor("#3D261A"),
        surfaceCardSecondary = Color.parseColor("#523424"),
        backgroundLight = Color.parseColor("#2A1A10"),
        textPrimary = Color.parseColor("#F2E8DC"),
        textSecondary = Color.parseColor("#A88B75"),
        tempHigh = Color.parseColor("#FF6B4A"),
        tempHighBg = Color.parseColor("#4A1E14"),
        tempLow = Color.parseColor("#4EA8DE"),
        tempLowBg = Color.parseColor("#1C2B36"),
        goldenHourPrimary = Color.parseColor("#FBBF24"),
        blueHourPrimary = Color.parseColor("#818CF8"),
        dividerColor = Color.parseColor("#5A3C2C"),
        alertExtreme = Color.parseColor("#FF6B6B"),
        alertSevere = Color.parseColor("#E95420"),
        alertModerate = Color.parseColor("#FFB74D"),
        alertMinor = Color.parseColor("#4EA8DE"),
        precipitation = Color.parseColor("#4FC3F7"),
        precipitationBg = Color.parseColor("#01579B"),
        globe = GlobePalettes.HARDY_HERON,
        chart = ChartPalettes.HARDY_HERON
    )

    fun getPalette(isDarkMode: Boolean): ColorPalette {
        return if (isDarkMode) DARK_PALETTE else LIGHT_PALETTE
    }

    fun getThemePalette(themeMode: Int, context: android.content.Context? = null): ColorPalette {
        val effectiveMode = if (themeMode == ThemeMode.SYSTEM) {
            val sysConfig = android.content.res.Resources.getSystem().configuration
            val nightMode = sysConfig.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
            if (nightMode == android.content.res.Configuration.UI_MODE_NIGHT_YES) ThemeMode.DARK else ThemeMode.LIGHT
        } else {
            themeMode
        }
        return when (effectiveMode) {
            ThemeMode.LIGHT -> LIGHT_PALETTE
            ThemeMode.DARK -> DARK_PALETTE
            ThemeMode.CREMA -> CREMA_PALETTE
            ThemeMode.CHARCOAL -> CHARCOAL_PALETTE
            ThemeMode.COBALT -> COBALT_PALETTE
            ThemeMode.JADE -> JADE_PALETTE
            ThemeMode.AURORA -> AURORA_PALETTE
            ThemeMode.TERRACOTTA -> TERRACOTTA_PALETTE
            ThemeMode.FROST -> FROST_PALETTE
            ThemeMode.ORANGE_GROVE -> ORANGE_GROVE_PALETTE
            ThemeMode.FRUTIGER_AERO -> FRUTIGER_AERO_PALETTE
            ThemeMode.HARDY_HERON -> HARDY_HERON_PALETTE
            else -> DARK_PALETTE
        }
    }
}
