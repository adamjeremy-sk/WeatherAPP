# 0.11.0, second part: public texts for Adam (2026-12-27)

**To change before the release (Adam, 2026-12-27 18:27): the current weather no longer opens and closes. Every sentence below that says so goes (changelog, manual, roadmap).**
Only what changes. "Before" stands where a sentence is replaced. The release date becomes the day of publishing.

## 1. Changelog (`changelog.md`, `docs/changelog.txt`)
**Main page**, first point, before: "The current weather stays on top. The hourly forecast, … are sections below it. Tap one to open it, and tap it again to close it."
> - Everything is on one page now, with the current weather on top. The hourly forecast, the 7-day forecast and the pages for the Sun and the Moon are sections below it. Tap a section to open it, and tap it again to close it.

New points:
> - The current weather opens and closes too, independently of the other sections. Its tiles stand directly on the page.
> - The UV index and the visibility are shown with every forecast model. GEM, ECMWF and CMA-GFS lack one or both, so the app takes the missing values from Open-Meteo's best match. Tap the current weather to see where they come from.
> - A clear night shows a moon instead of a sun.

New topic **Languages**:
> - The app now speaks German, Spanish, Indonesian, Brazilian Portuguese and Russian, besides English and French.
> - You can search for a place in your own language, for example "Москва" or "Ciudad de México".
> - The system settings of your phone let you choose a language for this app alone.
> - The manual and the other information pages are still in English.

**Times, places and widgets**, new points:
> - The weather icon of the widgets can be seen on light themes too.
> - A widget shows the same night visibility as the main page.
> - Large letters no longer cut off texts in the app. Small widgets leave something out instead.
> - Switches and buttons in the settings have the colours of your theme.

## 2. User manual (`usermanual.md`)
Section 2, first paragraph, before: "The current weather is always at the top of the main page. Everything else is a section below it. … Only one section is open at a time. The Back button closes it too, …"
> The main page begins with the current weather. Tap its row to close it, and tap it again to open it. It is open whenever the app starts. When it is closed, the row shows the temperature and the conditions.
>
> Everything else is a section below it. A closed section is a row with its name and its key fact. Tap a row to open the section in its place, and tap it again to close it. Only one of these sections is open at a time. The Back button closes it too, unless it is the one that is open when the app starts.

Section 3, after "When you switch models manually, …":
> GEM and ECMWF have no UV index and no visibility, and CMA-GFS has no UV index. The app then takes these values from Open-Meteo's best match, the model that Open-Meteo recommends for the place. Tap the current weather to see the source.

Section 6, "Behaviour Settings", new point:
> - **Language:** The app follows the language of your phone. To choose another one for this app alone, open the system settings of your phone, then the languages of this app.

## 3. Licences (`licenses.md`), 2.2, a correction
Before: "Air Quality Index (AQI) and UV Index data are sourced via Open-Meteo's Air Quality API, which aggregates data from the Copernicus Atmosphere Monitoring Service (CAMS) and NOAA."
> The Air Quality Index (AQI) comes from Open-Meteo's Air Quality API, which uses data from the Copernicus Atmosphere Monitoring Service (CAMS). The UV index and the visibility come from the forecast model, or from Open-Meteo's best match when the model does not have them.

## 4. Privacy policy (`privacypolicy.md`), 4.1
Before: "…, the search text is transmitted to the Open-Meteo Geocoding API so matching places and coordinates can be returned."
> When you type a city, region, or place name into location search, the search text and a two-letter code for your language are transmitted to the Open-Meteo Geocoding API so matching places and coordinates can be returned, with their names in your language.

Nothing else changes: the UV index and the visibility come from the same service, with the same coordinates.

## 5. Roadmap (`roadmap.md`), 2.4
Before: "The screens, the widgets and the notifications are available in English and French."
> - The screens, the widgets and the notifications are available in English, French, German, Spanish, Indonesian, Brazilian Portuguese and Russian.

## 6. Website (`home.html`)
- Table "Who learns where you are looking", Open-Meteo, before: "The coordinates of the places you picked, and the names you search for"
> The coordinates of the places you picked, and the names you search for with the language of your app
- Last section, before: "The app runs on Android 13 and later, in English and French, and its manual explains every page."
> The app runs on Android 13 and later, in seven languages, and its manual explains every page in English.

## 7. Google Play listing
If the text names the languages or the features of the main page, the same as above. For readers of the new languages: official warnings exist for Canada, the United States and the European countries of MeteoAlarm; there are none for Russia, Indonesia, Brazil and most of Latin America.

## Added 2026-12-27, evening: licences page, section 3.2 (R7.10), not approved yet
Takes the place of "Delays and discrepancies may exist; always refer to official national sources for critical safety information.":
> **Note from MeteoAlarm:** Time delays between this website and the [www.meteoalarm.org](https://www.meteoalarm.org/) website are possible. For the most up-to-date awareness information as published by the participating National Meteorological and Hydrological Services, please refer to [www.meteoalarm.org](https://www.meteoalarm.org/).
