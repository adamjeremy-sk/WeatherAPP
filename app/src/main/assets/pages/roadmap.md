# Roadmap

WeatherAPP Libre is in public beta, and this page lists the features we plan to add next as well as those that are already part of the app. The [changelog](https://www.weatherapplibre.ca/changelog.html) describes each release in detail.

## 1. Planned

These features are planned, but none of them has a date yet.

### 1.1 Meteor Showers

- The app will hold a small database of the major annual showers, with the dates of their peaks and the point in the sky from which they appear to come.
- For any place you choose, it will calculate how high that point stands during the night.
- In combination with the moonlight and the hours of true darkness, this produces a score for each night, which is calculated entirely on your phone.

### 1.2 Aurora Forecast

- The app will show the current geomagnetic activity, which the Space Weather Prediction Center of NOAA publishes continuously.
- It will compare this activity with the magnetic latitude of your place to estimate whether an aurora could be visible there.
- The forecast clouds will then show whether the sky is clear enough to see it.

### 1.3 More Countries With Official Warnings

- For Australia, we are examining the warnings of the Bureau of Meteorology.

### 1.4 Extensions

- A documented format will let anyone contribute a new theme or an additional source of forecasts without changing the app itself.
- A catalogue at weatherapplibre.ca will collect these extensions, which you will be able to browse and install directly from the app.

## 2. Already in the App

### 2.1 Warnings

- Official warnings cover Canada, through Environment and Climate Change Canada, the United States, through the National Weather Service, and the European countries in the MeteoAlarm network.
- The app never generates a warning from a forecast, and it checks for warnings only after you agree.

### 2.2 Forecasts

- You can choose among five weather models, and every page names the one it shows.
- The hourly forecast covers 36 hours and the daily forecast covers seven days.
- A globe shows day and night, the Sun and the Moon over your place, and plays through the next 24 hours.
- Charts compare the weather that was measured with what had been forecast, with the normal values and with the records.
- Widgets in three sizes bring the forecast to your home screen.

### 2.3 Sun and Moon

- The app calculates every phase of natural light, the hours of true darkness and the brightness of the night.
- The lunar calendar includes eclipses, supermoons and micromoons for the next three years.

### 2.4 Privacy and Language

- There are no advertisements, accounts or analytics, and the app has no permission to use your location.
- The screens, the widgets and the notifications are available in English, French, German, Spanish, Indonesian, Brazilian Portuguese and Russian.

## 3. What the Tests Check

- Sunrise, sunset, moonrise and moonset agree with the U.S. Naval Observatory to within a minute at the places and dates we test.
- The phases of the Moon agree with the U.S. Naval Observatory, and the times of eclipses with NASA, to within about a minute.
- The alert reader is tested with recorded messages from Environment Canada, MeteoAlarm and the National Weather Service, and compared with the live services before a release.
- Every change to the application is built and tested automatically before it is published.
