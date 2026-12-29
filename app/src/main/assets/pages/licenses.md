# Licenses & Sources

Attributions, data sources, and open-source licenses used in WeatherAPP Libre.

## 1. Application Source Code & License

WeatherAPP Libre is free and open-source software. The complete source code is published under the **GNU General Public License version 3 (GPLv3)**.

- **Repository:** [github.com/adamjeremy-sk/WeatherAPP](https://github.com/adamjeremy-sk/WeatherAPP)
- **License:** GNU General Public License v3.0
- **Copyright:** © 2024-2026 Adam Hainstock and WeatherAPP Libre contributors.

This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more details.

You should have received a copy of the GNU General Public License along with this program. If not, see [https://www.gnu.org/licenses/](https://www.gnu.org/licenses/).

**Trademark Notice:** The "WeatherAPP Libre" name, the application logo, and the associated trade dress are proprietary identifiers of Adam Hainstock. The GPLv3 licence granted with the source code conveys no right, title, or interest in or to these Marks. Derivative works and forks must not use the WeatherAPP Libre name or logo in a way that suggests endorsement or affiliation.

## 2. Weather & Air Quality Data

WeatherAPP Libre fetches meteorological and air quality data via the [Open-Meteo API](https://open-meteo.com/). Open-Meteo is an open-source, free-to-use weather API that requires no API keys and does not track users.

### 2.1 Meteorological Models

The application routes requests to specific global models based on user selection. The underlying data is provided by national meteorological agencies under their respective open-data policies:

- **GEM (Global Environmental Multiscale Model)** — Environment and Climate Change Canada (ECCC).
- **GFS (Global Forecast System)** — NOAA / National Weather Service (USA).
- **GEFS (Global Ensemble Forecast System)** — NOAA / National Weather Service (USA).
- **ECMWF (IFS 0.25°)** — European Centre for Medium-Range Weather Forecasts.
- **CMA-GFS (GRAPES)** — China Meteorological Administration (CMA).

### 2.2 Air Quality & UV Data

The Air Quality Index (AQI) comes from Open-Meteo's Air Quality API, which uses data from the Copernicus Atmosphere Monitoring Service (CAMS). The UV index and the visibility come from the forecast model, or from Open-Meteo's best match when the model does not have them.

### 2.3 Charts

- **Measurements of airports:** Aviation Weather Center, NOAA / National Weather Service (aviationweather.gov). Public domain.
- **Canadian stations and records:** Environment and Climate Change Canada (api.weather.gc.ca). Contains information licensed under the Open Government Licence – Canada.
- **Records of stations in the United States:** Applied Climate Information System of the NOAA Regional Climate Centers (rcc-acis.org).
- **Earlier forecasts and past years:** Open-Meteo. The past years come from ERA5. Contains modified Copernicus Climate Change Service information, 2026. Neither the European Commission nor ECMWF is responsible for any use that may be made of it.

## 3. Weather Alerts

Severe weather alerts are sourced directly from official national meteorological networks, including **Environment and Climate Change Canada (ECCC)**, the **U.S. National Weather Service (NWS)** and the **MeteoAlarm network**.

WeatherAPP does not alter the safety instructions or severity classifications of official alerts. A U.S. warning with the highest damage threat is shown in red.

### 3.1 Environment and Climate Change Canada (ECCC)

Canadian alerts are fetched using the Common Alerting Protocol (CAP-CP) from the ECCC Datamart.

- **Source:** MSC GeoMet / Datamart (ECCC Open Data).
- **License:** Open Government Licence – Canada.
- **Attribution:** Contains information licensed under the Open Government Licence – Canada.

### 3.2 MeteoAlarm (Europe)

European alerts are fetched via the MeteoAlarm network, which aggregates official warnings from participating European National Meteorological Services.

- **Source:** MeteoAlarm (meteoalarm.org) and participating National Meteorological Services.
- **License / Terms:** Subject to the terms of use of MeteoAlarm and the respective issuing National Meteorological Service.
- **Attribution:** Alerts provided by MeteoAlarm and the respective National Meteorological Service.

**Note from MeteoAlarm:** Time delays between this website and the [www.meteoalarm.org](https://www.meteoalarm.org/) website are possible. For the most up-to-date awareness information as published by the participating National Meteorological and Hydrological Services, please refer to [www.meteoalarm.org](https://www.meteoalarm.org/).

### 3.3 National Weather Service (United States)

United States alerts are fetched from the National Weather Service (api.weather.gov).

- **Source:** NOAA / National Weather Service.
- **License:** Public domain.
- **Attribution:** The National Weather Service does not endorse this app.

## 4. Astronomy & Algorithms

To ensure user privacy and offline capability, WeatherAPP Libre does not use external astronomy APIs or third-party ephemeris libraries. All solar and lunar calculations are performed natively on-device.

- **Algorithms:** Based on the mathematical formulas published in *Astronomical Algorithms* by Jean Meeus.
- **Delta T Polynomials:** Uses the official polynomial expressions for Delta T (ΔT) published by Fred Espenak and Jean Meeus (NASA GSFC) in the *Five Millennium Canon of Solar Eclipses*.
- **Leap Seconds:** For dates since 1972, uses the official leap-second list of the International Earth Rotation and Reference Systems Service (IERS) instead of the Delta T polynomials (hpiers.obspm.fr/iers/bul/bulc/ntp/leap-seconds.list).
- **Implementation:** Custom native Kotlin/JVM implementation using iterative topocentric root-finding for precise rise/set times and azimuths.
- **Time Scales:** Calculations account for Terrestrial Time (TT), Delta T (ΔT), and atmospheric refraction.

## 5. Geocoding & Location

Location search and geocoding (converting city names to coordinates) is handled via the Open-Meteo Geocoding API.

- **Source:** Open-Meteo Geocoding API (sourcing from GeoNames and other open geographic databases).
- **License:** GeoNames data is licensed under the [Creative Commons Attribution 4.0 License](https://creativecommons.org/licenses/by/4.0/).

## 6. Open Source Libraries

WeatherAPP Libre is built using the Android SDK and several open-source libraries, primarily licensed under the Apache License 2.0.

- **Jetpack / AndroidX** (AppCompat, Activity, ConstraintLayout, WorkManager and others) — *The Android Open Source Project (Apache 2.0)*
- **Material Components for Android** — *The Android Open Source Project (Apache 2.0)*
- **Kotlin Coroutines** — *JetBrains (Apache 2.0)*
- **OkHttp** — *Square, Inc. (Apache 2.0)*
- **Retrofit** — *Square, Inc. (Apache 2.0)*
- **Gson** — *Google Inc. (Apache 2.0)*
- **Google Play App Update API** — *Google LLC (Google Play Terms of Service)*
- **LeakCanary** (Debug builds only) — *Square, Inc. (Apache 2.0)*
- **Moon position tables** — *astronomia*: The periodic terms of the Moon's longitude, latitude and distance come from Jean Meeus, *Astronomical Algorithms*, chapter 47, in the transcription of the astronomia package. Copyright (c) 2013 Sonia Keys, 2016 commenthol. MIT License: [github.com/commenthol/astronomia](https://github.com/commenthol/astronomia)

The MIT License (MIT)

Copyright (c) 2013 Sonia Keys

Copyright (c) 2016 Commenthol

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

## 7. Typography & Iconography

### 7.1 Typography

- **Overpass** — The typeface of the website. Licensed under the [SIL Open Font License 1.1](https://scripts.sil.org/cms/scripts/page.php?site_id=nrsi&id=OFL). The app uses the font of your phone.

### 7.2 Iconography

- **Feather Icons** — Used for UI navigation and system icons. Licensed under the [MIT License](https://opensource.org/licenses/MIT).
- **Material Icons** — Used for some system icons. *Google (Apache 2.0)*
- **Custom Weather Vector Icons** — A custom set of weather icons designed specifically for WeatherAPP Libre to replace standard emojis, ensuring consistent theme reactivity and visual identity across all devices.
- **Moon Phase Emojis** — Standard Unicode emoji characters used for moon phases, rendered natively by the device's operating system font.

### 7.3 Globe

Coastlines, lakes and the positions of the cities: made with [Natural Earth](https://www.naturalearthdata.com/), public domain.
