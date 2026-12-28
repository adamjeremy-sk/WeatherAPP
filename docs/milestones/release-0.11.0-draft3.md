# 0.11.0: the texts that still need Adam's yes (2026-12-27, night)

**Approved by Adam as sent, 2026-12-27 22:00.** Changed after that, because he wanted another place for the charts (22:40): the two sentences that say how to open them. The video goes to his channel: https://www.youtube.com/channel/UC-u9mloPRztLIw3N67JGpcA

Only what is new or changed since his yes of 16:27. The release date becomes the day of publishing. "Before" is what stands there today, or what he approved at 16:27.

## 1. Changelog

### Main page (this whole part takes the place of the earlier one)

> - The current weather has a new look: a globe with your place in the middle. It shows day and night on the Earth as they are at this moment, the lights of the cities, and the Sun and the Moon on their paths.
> - **Play the day** runs through the next 24 hours in about 20 seconds, with the forecast of each hour. Pause it, or drag the bar to any time.
> - The time and the date stand above the globe. For a place where the clock differs from yours, the app says whose time it is.
> - Everything is on one page now. The hourly forecast, the 7-day forecast and the pages for the Sun and the Moon are sections below the current weather. Tap a section to open it, and tap it again to close it.
> - Each closed section already shows its key fact, such as the next hour or tonight's dark sky window.
> - The lists are wider, and an open section has the whole screen.
> - **Menu Organization** in the settings sets the order of the sections, which ones are hidden, and which one is open when the app starts. Your old settings are kept.
> - The UV index and the visibility are shown with every forecast model. GEM, ECMWF and CMA-GFS lack one or both, so the app takes the missing values from Open-Meteo's best match. Tap the current weather to see where they come from.
> - A clear night shows a moon instead of a sun.
> - With a screen reader you can move the sections too, and the globe says in words what it shows.

Gone: "The current weather opens and closes too, independently of the other sections. Its tiles stand directly on the page."

### Charts (new part, after "Main page")

> - A new screen, turned sideways to use the full width of your phone. Open it with the row **Charts** on the main page.
> - **Hours:** yesterday, today and tomorrow. You see what was measured beside what had been forecast the day before. Tap any hour to read it in words.
> - **Days:** the past week and the days ahead, with the normal values for the time of year and the records. Outside Canada and the United States, the warmest and coldest since 1996 take the place of the records.
> - **Month:** a calendar with the high and low of each day. In Canada and the United States, it colours each day by how far it was from normal.
> - **Forecasts:** which forecast model was closest at your place in the last 7 and 30 days. Outside Canada, the 30 days appear after some weeks of use.
> - The measured values come from the nearest weather station, mostly an airport. Where there is none, the app says so and shows the values of the model.

### Alerts, one new point

> - European warnings name the national weather service that issued them and link to MeteoAlarm.

### A new last part, "App icon"

> - The app has a redrawn icon.

## 2. User manual

### Section 2, "The Main Page", first paragraphs (takes the place of the text approved at 16:27)

> The main page begins with the current weather. The globe has your place in the middle. The bright side of the Earth is where it is day right now, and on the dark side you see the lights of the cities. The Sun and the Moon stand on their paths where they are at this moment, as seen from your place. The coloured parts of the Sun's path are golden hour and blue hour.
>
> The time and the date above the globe are those of the place you look at. If the clock there differs from the one on your phone, a line below says whose time it is.
>
> **Play the day:** Tap the button under the globe to watch the next 24 hours in about 20 seconds. The temperature and the conditions below change with the hours. Tap **Pause** to stop, drag the bar to any time, or tap **Now** to return.
>
> Everything else is a section below. A closed section is a row with its name and its key fact. Tap a row to open the section in its place, and tap it again to close it. Only one section is open at a time. The Back button closes it too, unless it is the one that is open when the app starts.

### New in section 3, "Charts"

> Tap the row **Charts** on the main page. The charts open on a screen of their own, turned sideways.
>
> - **Hours:** The solid line is what a weather station measured. The thin dotted line is what had been forecast for the same hours one day earlier. The dashed line is the forecast.
> - **Days:** High and low of the past week and of the days ahead. The grey band shows the normal values. The short marks are the records of the day in Canada and the United States, and elsewhere the warmest and the coldest since 1996.
> - **Month:** High and low of each day. In Canada and the United States, orange days were warmer than normal and blue days colder.
> - **Forecasts:** How far each model was off, on average, with the temperature of the next day. A shorter bar is better.
>
> Tap an hour or a day to read its values. **Show as a list** gives the same values as text. Tap ⓘ to see which station was used, how far away it is and where the data comes from. The normal values take a few minutes the first time you open the charts of a place. After that they stay on your phone.

## 3. Licences

### New: 2.3 Charts

> - **Measurements of airports:** Aviation Weather Center, NOAA / National Weather Service (aviationweather.gov). Public domain.
> - **Canadian stations and records:** Environment and Climate Change Canada (api.weather.gc.ca). Contains information licensed under the Open Government Licence – Canada.
> - **Records of stations in the United States:** Applied Climate Information System of the NOAA Regional Climate Centers (rcc-acis.org).
> - **Earlier forecasts and past years:** Open-Meteo. The past years come from ERA5. Contains modified Copernicus Climate Change Service information, 2026. Neither the European Commission nor ECMWF is responsible for any use that may be made of it.

### New: 7.3 Globe

> Coastlines, lakes and the positions of the cities: made with [Natural Earth](https://www.naturalearthdata.com/), public domain.

### 3.2 MeteoAlarm
Before: "Delays and discrepancies may exist; always refer to official national sources for critical safety information." Now the words that MeteoAlarm asks for:

> **Note from MeteoAlarm:** Time delays between this website and the [www.meteoalarm.org](https://www.meteoalarm.org/) website are possible. For the most up-to-date awareness information as published by the participating National Meteorological and Hydrological Services, please refer to [www.meteoalarm.org](https://www.meteoalarm.org/).

## 4. Privacy policy

### "Privacy at a glance", one new sentence at the end

> When you open the charts, the services that provide the measurements can see which weather station the app asks for, but not your coordinates.

### 3.3 Cached Weather Data, one new sentence at the end

> Values for the charts, such as past measurements and normal values, are stored in the same way.

### New: 5.2 Charts

> When you open the charts of a location, WeatherAPP requests past and earlier forecasts and weather data of past years from Open-Meteo, with the coordinates of the location. Past measurements come from the nearest weather station. The app finds that station on your device and then requests its data by the station's identifier:
>
> - **Aviation Weather Center (NOAA, aviationweather.gov):** airports in all countries. The request also names the app and its version, because the service asks for it.
> - **Environment and Climate Change Canada (api.weather.gc.ca):** stations in Canada.
> - **NOAA Regional Climate Centers (data.rcc-acis.org):** stations in the United States.
>
> These services do not receive your coordinates or the name of your location. They can see your IP address and which station was requested, which can show the region of your location. Nothing is requested from them until you open the charts.

## 5. Roadmap, 2.2 Forecasts, new points

> - A globe shows day and night, the Sun and the Moon over your place, and plays through the next 24 hours.
> - Charts compare the weather that was measured with what had been forecast, with the normal values and with the records.

## 6. Website

- Table "Who learns where you are looking", new line: **NOAA, Environment Canada and the U.S. climate centers** | Which weather station is nearest to your place | Only when you open the charts
- Section "One moment in the app": new pictures (globe, charts) with these words:
> - **Now** Your place on the globe, with day and night, the Sun and the Moon as they are at this moment.
> - **Play the day** The next 24 hours in 20 seconds, with the forecast of every hour.
> - **Charts** What was measured beside what had been forecast, for hours, days and the whole month.
> - **Which forecast was closest** The average error of each model at your place.

## 7. Google Play

### "What's new" (500 characters at most)

> New: a globe with your place in the middle, showing day and night, the Sun and the Moon as they are now. Play the day to watch the next 24 hours.
>
> New charts: what was measured beside what was forecast, normal values, records, and which forecast is closest where you live.
>
> Official warnings for the United States. German, Spanish, Indonesian, Portuguese and Russian. Everything on one page, and a redrawn icon.

### Video on YouTube
Title:
> WeatherAPP Libre: play the day

Description:
> The next 24 hours over your place, on a globe with day and night, the Sun and the Moon. Forecasts from five models, official warnings and charts that show how good the forecast was. No ads, no account, no location permission. https://www.weatherapplibre.ca/
