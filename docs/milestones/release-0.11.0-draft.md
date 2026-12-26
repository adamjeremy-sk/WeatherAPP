# Release 0.11.0 (VC34): draft for Adam
Proposal of the Orchestrator, 2026-12-24. Nothing here is published. It covers everything since 0.10.1 (VC33): milestone R6. The pages are changed only in the release commit, because a push of them publishes the website.

## Why 0.11.0
Warnings for a new country and a new main page, and no break with old data: by SemVer a new minor version.

## 1. Changelog
**Main page**
- Everything is on one page now. The weather of the moment stays on top, and the hourly forecast, the 7-day forecast and the pages for the Sun and the Moon are sections below it. Tap one to open it in place.
- Each closed section already tells the most important thing, such as the next hour or tonight's dark window.
- The lists are wider, and an opened section has the whole screen.
- Organize Menu sets the order of the sections, which ones are hidden, and which one is open at the start.

**Alerts**
- Official warnings for the United States and its territories, from the National Weather Service. You are notified of warnings and watches; advisories and statements appear in the app only. The texts are in English.

**Sun and Moon**
- Golden hour and blue hour are shown in the far north, also on days when the Sun stays in their range for hours.
- The moons of the lunar calendar are easy to see in every theme.

**Places and widgets**
- British Columbia, Alberta, Manitoba and the Northwest Territories no longer change their clocks. The app now shows the right time there, also on a phone that has not received the new rules.
- Without a network, widgets go on with the hours of the last forecast.

## 2. Privacy policy (date: the day of the release)
**At a glance**, new text of the third to fifth sentence:

> The coordinates of your manually selected locations are sent only to Open-Meteo, for weather and air-quality data, and, if you opt in to severe weather alerts, to the U.S. National Weather Service for locations in the United States. With alerts on, Environment and Climate Change Canada (ECCC) can see which region's alerts the app downloads, and MeteoGate and MeteoAlarm (for European alerts) can see only the country of your location and which warnings the app downloads, which can show its region.

**Section 6.1**, new third entry of the list:

> - **U.S. National Weather Service (NWS):** For locations in the United States and its territories, the app sends the coordinates of the selected location, rounded to four decimals, to the NWS service (api.weather.gov), which answers with the alerts for that point. The request also names the app and its version, because the service requires it. It contains nothing that identifies you, but the NWS can see your IP address, as with any internet service.

**Section 10**, second paragraph:

> WeatherAPP transmits manually entered search terms, selected coordinates, and required request parameters to weather, geocoding, and official alert providers solely to perform functionality requested by the user.

## 3. Google Play, Data safety form
No answer changes. In the note for "Location > Approximate location": coordinates of chosen places also go to the National Weather Service when alerts are on and the place is in the United States. The answer stays "Collected and shared".

## 4. User manual
**Section 2** is written again when the page is final (R6.7): the sections, the key facts, Organize Menu without the 7-day switch, the start section.

**Section 5**:
- "Official weather alerts are supported for locations in Canada, through Environment and Climate Change Canada (ECCC), in the United States and its territories, through the National Weather Service (NWS), and in the European countries of the MeteoAlarm network."
- After "You get one notification per alert": "For the United States this applies to warnings and watches. Advisories and statements are shown in the app without a notification, and the texts are in English."
- "your phone alerts again only if the severity increases" (line 126) gets: "or if a U.S. warning becomes a tornado emergency or a flash flood emergency".
- Testing Alerts: "a test ECCC, MeteoAlarm or NWS alert".

## 5. Other pages
- **Roadmap** 1.3: "For Australia, we are examining the warnings of the Bureau of Meteorology." The sentence on the United States goes to 2.1: "Official warnings cover Canada, through Environment and Climate Change Canada, the United States, through the National Weather Service, and the European countries in the MeteoAlarm network." Section 3: "recorded messages from Environment Canada, MeteoAlarm and the National Weather Service".
- **About** section 3: "from Environment and Climate Change Canada, from the National Weather Service in the United States and, in Europe, from the national services in the MeteoAlarm network". Section 7: the same three.
- **Licences** section 3: the NWS among the named services, and a new 3.3: "United States alerts are fetched from the National Weather Service (api.weather.gov). Source: NOAA / National Weather Service. License: public domain. The National Weather Service does not endorse this app." Line 43 says that the app does not alter severity: true for Canada and Europe; for the United States it needs "A U.S. warning with the highest damage threat is shown in red."
- **Website, start page**: a row "U.S. National Weather Service | The coordinates of your places in the United States | Only with alerts on and a place there"; "by Environment Canada, by the U.S. National Weather Service or by one of Europe's national weather services"; "Each warning produces a single notification" stays true; "sounds again only when the severity increases" (`website/home.html` line 77) becomes "sounds again only when it becomes more serious". New screenshots of the main page and the pages that look different.
- **README**: the NWS among the features and under Data Attribution.
- **Google Play listing**: Adam changes it himself if it names Canada and Europe.

## 6. Questions for Adam
1. The texts above: as they stand, or changed?
2. People who already turned alerts on: from this version on, the coordinates of their places in the United States go to the National Weather Service. The question they answered named ECCC, MeteoAlarm "and other regional meteorological services". Proposal: do not ask again; the changelog and the privacy policy say it.

## 7. Steps
1. Orchestrator: final read by a fresh reader; pictures of the new main page to Adam.
2. Adam: phone checks in `for-adam.md` on a signed release build.
3. Adam: this draft.
4. Orchestrator: version 0.11.0, VC34, all pages, in one commit.
5. Adam: `git pull`, build and sign the release, upload it to Google Play.
