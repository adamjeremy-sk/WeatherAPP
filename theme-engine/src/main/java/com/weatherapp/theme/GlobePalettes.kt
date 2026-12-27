// The globe's colours in each theme: always an Earth, in the tone of the theme around it.
package com.weatherapp.theme

import android.graphics.Color

internal object GlobePalettes {

    /** The colours as hex numbers, in the order of [GlobeColors]. */
    private fun globe(
        sea: String,
        land: String,
        seaNight: String,
        landNight: String,
        dusk: String,
        cityLight: String,
        air: String,
        edge: String,
        sunDay: String,
        sunGolden: String,
        sunBlue: String,
        sunTwilight: String,
        sunNight: String,
        sunCore: String,
        moonLit: String,
        moonDark: String,
        moonEdge: String,
        moonPath: String,
        pin: String,
        name: String,
        shadow: String
    ) = GlobeColors(
        sea = Color.parseColor(sea), land = Color.parseColor(land),
        seaNight = Color.parseColor(seaNight), landNight = Color.parseColor(landNight), dusk = Color.parseColor(dusk),
        cityLight = Color.parseColor(cityLight), air = Color.parseColor(air), edge = Color.parseColor(edge),
        sunDay = Color.parseColor(sunDay), sunGolden = Color.parseColor(sunGolden), sunBlue = Color.parseColor(sunBlue),
        sunTwilight = Color.parseColor(sunTwilight), sunNight = Color.parseColor(sunNight), sunCore = Color.parseColor(sunCore),
        moonLit = Color.parseColor(moonLit), moonDark = Color.parseColor(moonDark), moonEdge = Color.parseColor(moonEdge),
        moonPath = Color.parseColor(moonPath), pin = Color.parseColor(pin), name = Color.parseColor(name), shadow = Color.parseColor(shadow)
    )

    val LIGHT = globe(
        sea = "#2B7FC0", land = "#8FC58B", seaNight = "#14234A", landNight = "#2A4460", dusk = "#7A5AA8",
        cityLight = "#FFD98A", air = "#6DBBF2", edge = "#5B7FA6",
        sunDay = "#C27C00", sunGolden = "#DB4A0C", sunBlue = "#2563EB", sunTwilight = "#5560B0", sunNight = "#8189B6", sunCore = "#FFD43B",
        moonLit = "#F4F6FA", moonDark = "#55627A", moonEdge = "#3F4C63", moonPath = "#7C8AA0",
        pin = "#DC2626", name = "#FFFFFF", shadow = "#0B1B36"
    )

    val DARK = globe(
        sea = "#2470AE", land = "#79B27C", seaNight = "#0A1838", landNight = "#1E3650", dusk = "#6B4FA0",
        cityLight = "#FFD486", air = "#6FC3FF", edge = "#56708F",
        sunDay = "#FBBF24", sunGolden = "#FB8B3C", sunBlue = "#4D8DF7", sunTwilight = "#6F7FD6", sunNight = "#6A74AE", sunCore = "#FFF3C4",
        moonLit = "#F1F5F9", moonDark = "#3A4860", moonEdge = "#94A3B8", moonPath = "#94A3B8",
        pin = "#EF4444", name = "#FFFFFF", shadow = "#050B1A"
    )

    val CREMA = globe(
        sea = "#3E7F95", land = "#B9BC7C", seaNight = "#1F2738", landNight = "#3C4247", dusk = "#A2586B",
        cityLight = "#FFD892", air = "#8FBFC9", edge = "#7D6A5C",
        sunDay = "#BC7600", sunGolden = "#D4460C", sunBlue = "#3656C4", sunTwilight = "#5E5A9C", sunNight = "#8C7C9A", sunCore = "#FFD045",
        moonLit = "#FBF6EC", moonDark = "#6A5B50", moonEdge = "#54463C", moonPath = "#8A786B",
        pin = "#B91C1C", name = "#FFFFFF", shadow = "#1C1712"
    )

    val CHARCOAL = globe(
        sea = "#33698F", land = "#8DB08A", seaNight = "#0D1726", landNight = "#26343C", dusk = "#5E5480",
        cityLight = "#FFD79A", air = "#8CC3EA", edge = "#626B73",
        sunDay = "#FBC02D", sunGolden = "#FF8A50", sunBlue = "#5C9DF5", sunTwilight = "#7F8AC9", sunNight = "#6F7396", sunCore = "#FFF4CC",
        moonLit = "#F2F2F2", moonDark = "#434343", moonEdge = "#9E9E9E", moonPath = "#9A9A9A",
        pin = "#EF5350", name = "#FFFFFF", shadow = "#080A0D"
    )

    val COBALT = globe(
        sea = "#1C6FC4", land = "#6FBF9A", seaNight = "#050E2E", landNight = "#12305A", dusk = "#5A48B0",
        cityLight = "#FFD27A", air = "#57C7FF", edge = "#2F7FA8",
        sunDay = "#FFC107", sunGolden = "#FF8E3C", sunBlue = "#5B9BFF", sunTwilight = "#7C88E6", sunNight = "#6A78BE", sunCore = "#FFF3BF",
        moonLit = "#EEF3FF", moonDark = "#2C4378", moonEdge = "#8FA5D8", moonPath = "#8C9FD0",
        pin = "#FF5A5A", name = "#FFFFFF", shadow = "#030817"
    )

    val JADE = globe(
        sea = "#1F7F86", land = "#8CC97F", seaNight = "#071C22", landNight = "#17403A", dusk = "#4F5C98",
        cityLight = "#FFDD94", air = "#6FE3CF", edge = "#3F7A6C",
        sunDay = "#FBBF24", sunGolden = "#FB9040", sunBlue = "#5AA2F8", sunTwilight = "#7C8FD4", sunNight = "#6E80A8", sunCore = "#FFF5CC",
        moonLit = "#F0FAF5", moonDark = "#2F5247", moonEdge = "#8DB8A8", moonPath = "#86B0A2",
        pin = "#FF6B6B", name = "#FFFFFF", shadow = "#04110D"
    )

    val AURORA = globe(
        sea = "#3A5FB8", land = "#6DC3A4", seaNight = "#0F1030", landNight = "#26305A", dusk = "#9A4FA8",
        cityLight = "#FFCF8F", air = "#86E0C8", edge = "#5B5F94",
        sunDay = "#FBBF24", sunGolden = "#FF8A5C", sunBlue = "#6C9BFF", sunTwilight = "#9A86E8", sunNight = "#7468A8", sunCore = "#FFF2C6",
        moonLit = "#F3F2FF", moonDark = "#3E4266", moonEdge = "#9FA3CC", moonPath = "#989CC6",
        pin = "#FF5FA8", name = "#FFFFFF", shadow = "#07071A"
    )

    val TERRACOTTA = globe(
        sea = "#3A7886", land = "#CDAE74", seaNight = "#2A2230", landNight = "#4C3C3C", dusk = "#A84E4E",
        cityLight = "#FFD48A", air = "#93B8BC", edge = "#80604F",
        sunDay = "#AE6C00", sunGolden = "#D4460C", sunBlue = "#3550B8", sunTwilight = "#5C4F92", sunNight = "#80698A", sunCore = "#FFCB3D",
        moonLit = "#FDF6EE", moonDark = "#6E564A", moonEdge = "#56402F", moonPath = "#806A5D",
        pin = "#B91C1C", name = "#FFFFFF", shadow = "#1F120D"
    )

    val FROST = globe(
        sea = "#2E8BCB", land = "#B5DCCB", seaNight = "#0F2A55", landNight = "#2C527E", dusk = "#6E6CC4",
        cityLight = "#FFE2A0", air = "#58BDF5", edge = "#3E7CB0",
        sunDay = "#BC7600", sunGolden = "#DB4A0C", sunBlue = "#1D55DE", sunTwilight = "#4F5FB8", sunNight = "#7480B4", sunCore = "#FFD84D",
        moonLit = "#F7FBFF", moonDark = "#4A6A92", moonEdge = "#2F4F78", moonPath = "#6A86A8",
        pin = "#E11D48", name = "#FFFFFF", shadow = "#06213F"
    )

    val ORANGE_GROVE = globe(
        sea = "#3C8CA0", land = "#A9CC6A", seaNight = "#152C38", landNight = "#2C4C3A", dusk = "#A0607A",
        cityLight = "#FFDA85", air = "#8CCFC8", edge = "#5C7D55",
        sunDay = "#BC7600", sunGolden = "#DB4A0C", sunBlue = "#3760CC", sunTwilight = "#5A5DA6", sunNight = "#7C84A6", sunCore = "#FFCF33",
        moonLit = "#FCFBF2", moonDark = "#56694C", moonEdge = "#3D5033", moonPath = "#748A68",
        pin = "#C2410C", name = "#FFFFFF", shadow = "#0F1F12"
    )

    val FRUTIGER_AERO = globe(
        sea = "#1F93CF", land = "#8ED36B", seaNight = "#0B2C54", landNight = "#1F5560", dusk = "#5C74C8",
        cityLight = "#FFE08A", air = "#4FD0F2", edge = "#3C8FB0",
        sunDay = "#C27C00", sunGolden = "#E04E0C", sunBlue = "#0F6FDB", sunTwilight = "#4F6CBC", sunNight = "#7B88B8", sunCore = "#FFDA3A",
        moonLit = "#F8FCFF", moonDark = "#4F6E80", moonEdge = "#355468", moonPath = "#708C9C",
        pin = "#E11D48", name = "#FFFFFF", shadow = "#06243C"
    )

    val HARDY_HERON = globe(
        sea = "#3F7488", land = "#C09A5E", seaNight = "#1A1518", landNight = "#40302A", dusk = "#8C4638",
        cityLight = "#FFCB7A", air = "#A9C4BE", edge = "#7C5D49",
        sunDay = "#FBBF24", sunGolden = "#F97B3D", sunBlue = "#5FA0EA", sunTwilight = "#8D88D0", sunNight = "#8E7C9C", sunCore = "#FFF0C2",
        moonLit = "#F6EDE2", moonDark = "#5C4536", moonEdge = "#B89B86", moonPath = "#AC917D",
        pin = "#E95420", name = "#FFF9F2", shadow = "#140C07"
    )
}
