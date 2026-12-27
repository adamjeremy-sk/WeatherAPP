// The forecast models the user can choose from: their names, where each is asked and what each does not give.
package com.weatherapp.libre

import androidx.annotation.Keep

@Keep
enum class ForecastModel(
    val idKey: String,
    val displayName: String,
    val openMeteoKey: String,
    val baseUrl: String,
    val sourceAttribution: String,
    val description: String,
    val isWestern: Boolean,
    val isEnsemble: Boolean = false,
    /** The model's answers lack the UV index, the visibility or both, so they are asked of best match too. */
    val needsUvAndVisibility: Boolean = false
) {
    GEM(
        "GEM",
        "GEM (Environment Canada)",
        "gem_global",
        "https://api.open-meteo.com/v1/forecast",
        "Source: Environment Canada GEM Model",
        "Official Environment Canada GEM global forecast model",
        true,
        needsUvAndVisibility = true
    ),
    GFS(
        "GFS",
        "GFS (NOAA, USA)",
        "gfs_seamless",
        "https://api.open-meteo.com/v1/forecast",
        "Source: NOAA GFS Model",
        "NOAA Global Forecast System",
        true
    ),
    ECMWF(
        "ECMWF",
        "ECMWF (European Centre)",
        "ecmwf_ifs025",
        "https://api.open-meteo.com/v1/forecast",
        "Source: ECMWF IFS Model",
        "European Centre for Medium-Range Weather Forecasts (25km)",
        true,
        needsUvAndVisibility = true
    ),
    GEFS(
        "GEFS",
        "GEFS Ensemble (NOAA)",
        "gfs_seamless",
        "https://ensemble-api.open-meteo.com/v1/ensemble",
        "Source: NOAA GEFS Model",
        "NOAA Global Ensemble Forecast System (30 member ensemble)",
        true,
        isEnsemble = true
    ),
    CMA_GFS(
        "CMA_GFS",
        "CMA-GFS (China)",
        "cma_grapes_global",
        "https://api.open-meteo.com/v1/forecast",
        "Source: CMA-GFS (GRAPES_GFS) Model",
        "China Meteorological Administration Global Forecast System",
        false,
        needsUvAndVisibility = true
    );

    fun getDisplayName(context: android.content.Context): String = when (this) {
        GEM -> context.getString(R.string.model_gem_title)
        GFS -> context.getString(R.string.model_gfs_short)
        ECMWF -> context.getString(R.string.model_ecmwf_title)
        GEFS -> context.getString(R.string.model_gefs_title)
        CMA_GFS -> context.getString(R.string.model_cma_title)
    }

    fun getSourceAttribution(context: android.content.Context): String = when (this) {
        GEM -> context.getString(R.string.msg_source_gem_model)
        GFS -> context.getString(R.string.model_gfs_title)
        ECMWF -> context.getString(R.string.model_ecmwf_title)
        GEFS -> context.getString(R.string.model_gefs_title)
        CMA_GFS -> context.getString(R.string.model_cma_title)
    }

    fun getDescription(context: android.content.Context): String = when (this) {
        GEM -> context.getString(R.string.model_gem_desc)
        GFS -> context.getString(R.string.model_gfs_title)
        ECMWF -> context.getString(R.string.model_ecmwf_desc)
        GEFS -> context.getString(R.string.model_gefs_desc)
        CMA_GFS -> context.getString(R.string.model_cma_desc)
    }

    companion object {
        fun fromKey(key: String?): ForecastModel {
            return values().find { it.idKey.equals(key, ignoreCase = true) || it.openMeteoKey.equals(key, ignoreCase = true) } ?: GEM
        }
    }
}
