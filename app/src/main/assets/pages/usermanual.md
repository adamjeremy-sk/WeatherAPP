# User Manual

This manual explains how to manage your places, how to use the astronomical tools and how to adapt the app to your needs.

## 1. Getting Started & Locations

**The app does not request or use your device's GPS location.** Instead, you select and manage the places you want to follow yourself.

### Adding Your First Location

Upon opening the app, tap the location search bar at the top of the screen. Type the name of any city, town, or region. Select your desired location from the search results to load the current weather and astronomical data.

### Managing Location Tabs

You can track multiple locations simultaneously using the location tabs situated just below the place name.

- **Configuring Tab Count & Behavior:** Navigate to **Drawer > System > Location Tabs** to choose between 1 and 4 active tabs. Here you can also toggle whether tabs remain "sticky" at the top of the screen while scrolling, or scroll away with the weather data.
- **Assigning Locations:** Tap an empty tab (or use the main search bar) to assign a city to that slot.
- **Switching Locations:** Tap any active tab to instantly switch the app's data to that city.
- **Long-Press to Search:** Long-press any location tab to instantly open the location search drawer without needing to tap the top search bar.

## 2. The Main Page

The main page begins with the current weather. The globe has your place in the middle. The bright side of the Earth is where it is day right now, and on the dark side you see the lights of the cities. The Sun and the Moon stand on their paths where they are at this moment, as seen from your place. The coloured parts of the Sun's path are golden hour and blue hour.

The time and the date above the globe are those of the place you look at. If the clock there differs from the one on your phone, a line below says whose time it is.

**Play the day:** Tap the button under the globe to watch the next 24 hours in about 20 seconds. The temperature and the conditions below change with the hours. Tap **Pause** to stop, drag the bar to any time, or tap **Now** to return.

Everything else is a section below. A closed section is a row with its name and its key fact. Tap a row to open the section in its place, and tap it again to close it. Only one section is open at a time. The Back button closes it too, unless it is the one that is open when the app starts.

### The Sections

- **Hourly Forecast:** The next 36 hours with temperature, precipitation, and wind. *The row shows the next hour.*
- **7-Day Forecast:** High, low, and conditions for each day. *The row shows tomorrow.*
- **Natural Light:** Solar phases with golden hour and blue hour. *The row shows the light of the moment and how long it lasts.*
- **Lunar Calendar:** The Moon week by week, with eclipses and atmospheric phenomena. *The row shows the next main phase and its date.*
- **Night Visibility:** How much natural light the night has, from the Moon and the clouds. *The row shows the darkest hours that are left tonight.*
- **True Dark Sky:** The hours of astronomical darkness and how much the Moon disturbs them. *The row shows the next window tonight.*
- **Solunar Activity:** Major and minor activity periods of wildlife. *The row shows today's rating.*

### Menu Organization

Open the drawer, then **System > Menu Organization**, to arrange the sections.

- **Reorder:** Drag the handle on the left of a row up or down. With a screen reader, use the actions "Move up" and "Move down".
- **Hide:** Use the switch on the right to hide a section, for example Solunar Activity if you never use it.
- **Open at the start:** Long-press a row to have its section open when the app starts. Long-press it again to start with all sections closed.
- **Separators:** Use the stepper at the top to add gaps between groups of sections.

## 3. Weather Forecasts & Models

WeatherAPP Libre allows you to choose your preferred meteorological model, giving you transparency into where your data is coming from.

### Changing the Forecast Model

Open the main navigation drawer (swipe from the left edge or tap the menu icon) and select your preferred model:

- **GEM:** Environment and Climate Change Canada (Best for North America/Canada).
- **GFS / GEFS:** NOAA (USA) - Standard and Ensemble models.
- **ECMWF:** European Centre for Medium-Range Weather Forecasts (Highly accurate globally).
- **CMA-GFS:** China Meteorological Administration.

**Automatic Model Switching:** To ensure the highest local accuracy, the app can switch the model automatically. **Currently, this is exclusively available for locations in China**, where the app will automatically switch to the CMA-GFS model (note: this does not include Chinese weather alerts). No other locations currently support automatic model switching. This smart-routing feature is fully toggleable on or off in your settings, and we are actively working to expand this system to automatically route to the most accurate national forecasting infrastructure for other countries and continents.

When you switch models manually, the app will automatically refresh the data for your current location.

GEM and ECMWF have no UV index and no visibility, and CMA-GFS has no UV index. The app then takes these values from Open-Meteo's best match, the model that Open-Meteo recommends for the place. Tap the current weather to see the source.

### Interacting with Forecasts

Tap any day in the **7-Day Forecast** list to expand it and view detailed daily metrics for that date. The **Hourly** page shows the next 36 hours.

### Charts

Tap the row **Charts** on the main page. The charts open on a screen of their own, turned sideways.

- **Hours:** The solid line is what a weather station measured. The thin dotted line is what had been forecast for the same hours one day earlier. The dashed line is the forecast.
- **Days:** High and low of the past week and of the days ahead. The grey band shows the normal values. The short marks are the records of the day in Canada and the United States, and elsewhere the warmest and the coldest since 1996.
- **Month:** High and low of each day. In Canada and the United States, orange days were warmer than normal and blue days colder.
- **Forecasts:** How far each model was off, on average, with the temperature of the next day. A shorter bar is better.

Tap an hour or a day to read its values. **Show as a list** gives the same values as text. Tap ⓘ to see which station was used, how far away it is and where the data comes from. The normal values take a few minutes the first time you open the charts of a place. After that they stay on your phone.

### Force Refreshing Data

Weather data is cached locally to save bandwidth and load instantly. If you want to force a fresh pull from the server, simply **swipe down** from the top of the main weather screen.

## 4. Natural Light & Astronomy

All the calculations on these pages are made on your phone.

### Natural Light (Golden & Blue Hour)

This page breaks the day into specific solar phases based on the sun's azimuth and elevation. The currently active phase is highlighted with a gold border. The Blue Hour window is calculated from -8° to -4° to provide an extended window for deep cobalt sky photography.

**Setting Solar Alarms:** Long-press any Natural Light segment (e.g., Golden Hour) to set a customizable alarm for that phase. The default lead time is 10 minutes, which can be adjusted in **Drawer > System > Notifications > Solar Phase Alarm Lead Time**.

### True Dark Sky Window

Designed for astrophotographers, this tool calculates periods of "Astronomical Darkness" (when the sun is below -18°) and cross-references it with the Moon Interference Index. It tells you exactly when the sky will be darkest for deep-sky observation.

### Night Visibility Forecast

This tool estimates the ambient light potential for the night. It factors in lunar illumination, moon altitude, and twilight. It also integrates with your cached weather data to account for **cloud cover attenuation**, giving you a realistic idea of how bright the night will actually be.

### Solunar Activity

Based on traditional solunar theory, this page calculates Major and Minor activity periods based on lunar transits (when the moon is directly overhead or underfoot) and moonrise/moonset times. Highly useful for fishing and wildlife observation.

### Moon Phase & Cycle

View the current lunar illumination, phase category, and synodic cycle progress. **Tap the Moon Phase & Cycle button** to instantly pop up a detailed calendar view showing the exact dates and times of the next month's major moon phases (New Moon, First Quarter, Full Moon, and Last Quarter).

### Lunar Calendar

The Lunar Calendar provides a comprehensive, week-by-week view of lunar phases, rise/set times, and geometric data. Designed for astronomers and photographers, it features a compact inline layout (Sunday through Saturday) with expandable cells for exhaustive daily details.

- **Dual Viewing Scores:** Each day displays a **Stellar** score (favoring dark skies and new moons for deep-space observation) and a **Selenic** score (favoring illuminated moons for lunar observation).
- **Special Events Filter & Caching:** Generate a 3-year forward-looking cache to instantly filter and view rare events like Total Lunar Eclipses (Blood Moons), Supermoons, Micromoons, and Syzygies. Special event days are distinctly highlighted and badged.
- **Navigation:** Use the on-screen chevrons, tap the date header to open a date picker, or use your device's hardware volume keys (when enabled in settings) to rapidly cycle through weeks with a built-in performance debounce.
- **Calendar Integration:** Long-press any day in the Lunar Calendar to instantly create a reminder in your device's native calendar app for major lunar events.

### Lunar Atmospheric Phenomena

WeatherAPP Libre estimates the likelihood of rare optical events caused by the interaction of moonlight with atmospheric conditions. These probabilities are displayed in the main **Moon Phase & Cycle** popup.

- **Lunar Moonbow:** Estimates the chance of a lunar rainbow based on high illumination, low moon altitude, and specific cloud/precipitation alignments.
- **Lunar Halo & Corona:** Calculates the probability of ice crystal or water droplet diffraction rings based on moon brightness and high-altitude/thin cloud cover.
- **Parselene (Mock Moon):** Estimates the likelihood of lunar sundogs based on specific cirrus cloud conditions.

*Note: If atmospheric conditions are unfavorable, the app will explicitly state that these phenomena are "Unlikely" so you always know the heuristics are actively running.*

## 5. Weather Alerts

WeatherAPP Libre integrates directly with official meteorological alert feeds. Official weather alerts are supported for locations in Canada, through Environment and Climate Change Canada (ECCC), in the United States and its territories, through the National Weather Service (NWS), and in the European countries of the MeteoAlarm network.

- **Zero Synthetic Alerts:** The app only displays official, government-issued warnings. It does not generate fake alerts based on forecast models.
- **Alerting Behavior:** In all supported countries, the app will automatically monitor and alert you for *any* active location tab that has a city assigned. You cannot block alerts for individual cities; however, you can dismiss an alert from the banner once it has appeared.
- **Alert Updates:** You get one notification per alert. For the United States this applies to warnings, watches, civil emergency messages and evacuation orders. Advisories and statements are shown in the app without a notification, and the texts are in English. When the issuing agency updates an alert, the existing notification is replaced quietly; your phone alerts again only if the warning becomes more serious, for example when a U.S. tornado warning becomes a tornado emergency. When an alert is cancelled or expires, its notification is removed.

## 6. Settings & Customization

The settings in the drawer control how the app behaves and what it looks like.

### Themes and Palettes

Choose from twelve handcrafted themes, including light, dark, and specialized "Boutique" palettes (like Frutiger Aero, Hardy Heron, Terracotta, and Aurora) that dynamically change the color of every card, icon, and chart in the app.

### Widget Settings

Navigate to **Drawer > System > Widgets** to access the centralized widget management menu. Here you can apply Boutique Themes to your home screen widgets (or set them to follow the app/system theme) and use the live-preview Opacity Slider to calibrate widget transparency against your wallpaper.

### Behaviour Settings

- **Menu Organization:** Set the order of the sections, hide sections, and choose the one that is open at the start (see Section 2).
- **Units:** Toggle between Metric (°C, km/h) and US Customary (°F, mph).
- **Time format:** The app follows the 12-hour or 24-hour setting of your phone.
- **Volume Key Date Cycling:** Enable this to use your phone's physical volume buttons to rapidly scroll forward and backward through dates while Natural Light or the Lunar Calendar is open.
- **Language:** The app follows the language of your phone. To choose another one for this app alone, open the system settings of your phone, then the languages of this app.

### Cache Management

Under **Settings > Cache**, you can adjust the Time-To-Live (TTL) for weather data. The default TTL is aligned to 60 minutes to synchronize with background polling intervals. A shorter TTL means more frequent server requests; a longer TTL saves battery and data but requires manual pull-to-refresh for new updates.

## 7. Pro-Tips & Hidden Gestures

These gestures are quicker than the menus:

- **Long-Press Location Tab:** Opens the location search drawer instantly.
- **Long-Press a Row in Menu Organization:** Opens that section when the app starts; a second long press takes the choice away.
- **Long-Press Natural Light Phase:** Instantly sets a solar alarm for that specific time of day.
- **Long-Press Lunar Calendar Day:** Instantly creates a native calendar reminder for a major moon phase or eclipse.
- **Pull-Down to Refresh:** Swiping down on the main screen forces a cache bypass and fetches fresh data.
- **Volume Keys (When Enabled):** Scrub through future and past dates on the Natural Light page, or cycle through weeks on the Lunar Calendar, without touching the screen.
- **Tap 7-Day Forecast Lines:** Expand any day in the weekly forecast to see granular daily details.
- **Tap Moon Phase & Cycle:** Instantly opens a popup displaying the next month of upcoming lunar phases, events, and atmospheric heuristics.
