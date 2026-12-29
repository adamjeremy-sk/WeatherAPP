# WeatherAPP Libre

Weather, and the light it comes in. A free-software Android app that shows the
forecast on a living globe, checks how good that forecast was, and works out the
Sun, the Moon and the dark hours on your phone.

You choose places by name. The app has no location permission, no account, no
advertising, no analytics and no tracking.

[Google Play](https://play.google.com/store/apps/details?id=com.weatherapp.libre) ·
[Website](https://www.weatherapplibre.ca/) ·
[Film, 47 seconds](https://www.youtube.com/watch?v=QSg6KwymtqI) ·
[Changelog](https://www.weatherapplibre.ca/changelog.html) ·
[Privacy policy](https://www.weatherapplibre.ca/privacypolicy.html)

## Features

**Weather**

- A globe with your place in the middle: day and night as they are now, and
  "Play the day" for the next 24 hours
- Charts: what a weather station measured beside what had been forecast the day
  before, normal values, records, and which model was closest
- Five forecast models: ECCC GEM, NOAA GFS and GEFS, ECMWF, CMA-GFS
- 36 hours in detail and 7 days at a glance

**Sun and Moon**

- Golden hour, blue hour and every other phase of natural light, with alarms
- True dark sky, night visibility and solunar activity
- A lunar calendar with the eclipses, supermoons and micromoons of the next
  three years

**Official warnings, only if you turn them on**

- Canada: Environment and Climate Change Canada
- United States and its territories: National Weather Service
- Europe: the national services in the MeteoAlarm network

**And also**

- Up to four places, widgets in three sizes, twelve themes
- English, French, German, Spanish, Brazilian Portuguese, Russian and Indonesian

What is planned stands in the
[roadmap](https://www.weatherapplibre.ca/roadmap.html).

## Building

You need the Android SDK platform named in `app/build.gradle.kts` and a JDK that
can run Gradle; Android Studio brings both. The app runs on Android 13 and later.

    ./gradlew assembleDebug
    ./gradlew :app:testDebugUnitTest

No API key is needed. European warnings then use MeteoGate's free allowance of
50 requests an hour for each address. If you have a key of your own, add
`METEOGATE_API_KEY=your_key_here` to `local.properties`, which git ignores.

## Where things are

| Folder | What it holds |
|---|---|
| `app/` | The app: Kotlin, XML views, and its unit tests |
| `theme-engine/` | The colours of the twelve themes |
| `website/` | weatherapplibre.ca; its information pages come from `app/src/main/assets/pages/` |
| `docs/` | [Architecture](docs/ARCHITECTURE.md), plans, audits, tools and the sources of the test data |

The positions of the Sun and the Moon follow Jean Meeus, *Astronomical
Algorithms*. Tests compare them with the U.S. Naval Observatory, NASA and JPL.

## Data and credits

- Forecasts, air quality, place search and past weather: Open-Meteo (CC BY 4.0)
- Measurements for the charts: Aviation Weather Center (NOAA), Environment and
  Climate Change Canada, NOAA Regional Climate Centers
- Warnings: Environment and Climate Change Canada (Open Government Licence –
  Canada), U.S. National Weather Service (public domain), MeteoAlarm / EUMETNET
- Map of the globe: Natural Earth (public domain)

Every source and library with its licence:
[Licenses & Sources](https://www.weatherapplibre.ca/licenses.html), also in the
app.

## Contributing

Issues and pull requests are welcome. By submitting a pull request you agree that
your contribution is licensed under GPLv3.

## Licence

Copyright (C) 2026 Adam Hainstock. This program is free software released under
the GNU General Public License version 3; see [LICENSE](LICENSE). The WeatherAPP
Libre name and logo are reserved trademarks; see [NOTICE](NOTICE).
