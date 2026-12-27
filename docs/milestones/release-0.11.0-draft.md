# Release 0.11.0 (VC34): draft for Adam
Proposal of the Orchestrator, 2026-12-24, brought up to date on 2026-12-26 with the finished code of R6.6 to R6.8. Nothing here is published. It covers everything since 0.10.1 (VC33): milestone R6. The pages are changed only in the release commit, because a push of them publishes the website.

## Why 0.11.0
Warnings for a new country and a new main page, and no break with old data: by SemVer a new minor version.

## 1. Changelog
### Main page
- Everything is on one page now. The current weather stays on top. The hourly forecast, the 7-day forecast and the pages for the Sun and the Moon are sections below it. Tap one to open it, and tap it again to close it.
- Each closed section already shows its key fact, such as the next hour or tonight's dark sky window.
- The lists are wider, and an open section has the whole screen.
- **Menu Organization** in the settings sets the order of the sections, which ones are hidden, and which one is open when the app starts. Your old settings are kept.
- With a screen reader you can move the sections too.

### Alerts
- Official warnings for the United States and its territories, from the National Weather Service. You are notified of warnings and watches. Advisories and statements appear in the app only. The texts are in English.
- When a tornado or flash flood warning becomes an emergency, your phone sounds again and says so.
- Fixed: after you had cleared the alert cache, a warning that became more severe could sound twice.

### Sun and Moon
- Golden hour and blue hour are shown in the far north, also on days when the Sun stays in their range for hours.
- The moons of the lunar calendar are easy to see in every theme.

### Times, places and widgets
- Every time in the app and its widgets follows your phone's 12-hour or 24-hour setting.
- British Columbia, Alberta, Manitoba and the Northwest Territories no longer change their clocks. The app shows the right time there, also on a phone that has not received the new rules.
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
**Section 2**, new in full (it replaces "The Main Menu & Navigation"):

> ## 2. The Main Page
>
> The current weather is always at the top of the main page. Everything else is a section below it. A closed section is a row with its name and its key fact. Tap a row to open the section in its place, and tap it again to close it. Only one section is open at a time. The Back button closes it too, unless it is the one that is open when the app starts.
>
> ### The Sections
>
> - **Hourly Forecast:** The next 36 hours with temperature, precipitation, and wind. *The row shows the next hour.*
> - **7-Day Forecast:** High, low, and conditions for each day. *The row shows tomorrow.*
> - **Natural Light:** Solar phases with golden hour and blue hour. *The row shows the light of the moment and how long it lasts.*
> - **Lunar Calendar:** The Moon week by week, with eclipses and atmospheric phenomena. *The row shows the next main phase and its date.*
> - **Night Visibility:** How much natural light the night has, from the Moon and the clouds. *The row shows the darkest hours that are left tonight.*
> - **True Dark Sky:** The hours of astronomical darkness and how much the Moon disturbs them. *The row shows the next window tonight.*
> - **Solunar Activity:** Major and minor activity periods of wildlife. *The row shows today's rating.*
>
> ### Menu Organization
>
> Open the drawer, then **System > Menu Organization**, to arrange the sections.
>
> - **Reorder:** Drag the handle on the left of a row up or down. With a screen reader, use the actions "Move up" and "Move down".
> - **Hide:** Use the switch on the right to hide a section, for example Solunar Activity if you never use it.
> - **Open at the start:** Long-press a row to have its section open when the app starts. Long-press it again to start with all sections closed.
> - **Separators:** Use the stepper at the top to add gaps between groups of sections.

The part "7-Day Forecast Placement" goes.

**Other sections of the manual:**
- Section 1, line 15, "just below the main menu": "just below the place name".
- Section 6, line 143: "**Menu Organization:** Set the order of the sections, hide sections, and choose the one that is open at the start (see Section 2)."; new after **Units**: "**Time format:** The app follows the 12-hour or 24-hour setting of your phone."
- Section 7, line 156: "**Long-Press a Row in Menu Organization:** Opens that section when the app starts; a second long press takes the choice away."; the volume keys work "while Natural Light or the Lunar Calendar is open".

**Section 5**:
- "Official weather alerts are supported for locations in Canada, through Environment and Climate Change Canada (ECCC), in the United States and its territories, through the National Weather Service (NWS), and in the European countries of the MeteoAlarm network."
- After "You get one notification per alert": "For the United States this applies to warnings, watches, civil emergency messages and evacuation orders. Advisories and statements are shown in the app without a notification, and the texts are in English."
- "your phone alerts again only if the severity increases" (line 126) becomes: "your phone alerts again only if the warning becomes more serious, for example when a U.S. tornado warning becomes a tornado emergency".
- "For supported regions (currently Canada and participating European countries)" (line 125) becomes: "In all supported countries".
- **Testing Alerts** (line 127) goes. The test alerts exist only in our own test builds, so nobody with the app from Google Play can do this. The sentence was wrong before 0.11.0 too.

## 5. Other pages
- **Roadmap** 1.3: "For Australia, we are examining the warnings of the Bureau of Meteorology." The sentence on the United States goes to 2.1: "Official warnings cover Canada, through Environment and Climate Change Canada, the United States, through the National Weather Service, and the European countries in the MeteoAlarm network." Section 3: "recorded messages from Environment Canada, MeteoAlarm and the National Weather Service".
- **About** line 50: "The sections of the main page can be rearranged, and you can hide those you do not use" instead of "The menu can be rearranged to show only the pages you use". Section 3: "from Environment and Climate Change Canada, from the National Weather Service in the United States and, in Europe, from the national services in the MeteoAlarm network". Section 7: the same three.
- **Licences** section 3: the NWS among the named services, and a new 3.3: "United States alerts are fetched from the National Weather Service (api.weather.gov). Source: NOAA / National Weather Service. License: public domain. The National Weather Service does not endorse this app." Line 43 says that the app does not alter severity: true for Canada and Europe; for the United States it needs "A U.S. warning with the highest damage threat is shown in red."
- **Website, start page**: a row "U.S. National Weather Service | The coordinates of your places in the United States | Only with alerts on and a place there"; "by Environment Canada, by the U.S. National Weather Service or by one of Europe's national weather services"; "Each warning produces a single notification" stays true; "sounds again only when the severity increases" (`website/home.html` line 77) becomes "sounds again only when it becomes more serious". New screenshots of the main page and the pages that look different.
- **README**: the NWS among the features and under Data Attribution.
- **Google Play listing**: Adam changes it himself if it names Canada and Europe.

## 6. Questions for Adam
1. The texts above: as they stand, or changed?
1b. New words inside the app, already in the code and easy to change, English and French, are listed in section 8.
1c. The settings screen is called "Menu Organization", although there is no menu any more. Keep the name (proposal: yes, people know it), or call it "Page Organization" / « Organisation de la page »?
2. People who already turned alerts on: from this version on, the coordinates of their places in the United States go to the National Weather Service. The question they answered named ECCC, MeteoAlarm "and other regional meteorological services". Proposal: do not ask again; the changelog and the privacy policy say it. The app looks for alerts in the background, so this can begin before they open the updated app. The new privacy policy is therefore online before you upload the version (step 3 before step 5).

## 7. Steps
1. Done 2026-12-26: final read by a fresh reader (one fault, being fixed: a new warning was off the screen while a section was open); pictures of the new main page to Adam.
2. Adam: this draft.
3. Orchestrator: version 0.11.0, VC34, all pages, in one commit. It publishes the website and the privacy policy.
4. Adam: build and sign the release, phone checks (end of `for-adam.md`).
5. Adam: upload it to Google Play.

## 8. New words in the app
| Where | English | French |
|---|---|---|
| Row of Hourly | 4:00 PM • 16°C • 30% precip. | 16:00 • 16°C • précip. 30 % |
| Row of 7-day | Tomorrow: 21°C / 1°C | Demain : 21°C / 1°C |
| Row of Natural Light | Golden Hour until 4:46 PM | Heure dorée jusqu'à 16:46 |
| Row of Lunar Calendar | Last Quarter • Dec 30; on its day: Full Moon today, 6:28 PM | Dernier quartier • 30 déc.; Pleine lune aujourd'hui à 18:28 |
| Menu Organization, explanation | Drag the handle of a row to move its section on the main page. Use the switch to show or hide it. Long-press a row to have its section open when the app starts; long-press it again to start with all sections closed. | Faites glisser la poignée d'une ligne pour déplacer sa section sur la page principale. Utilisez l'interrupteur pour l'afficher ou la masquer. Appuyez longuement sur une ligne pour que sa section soit ouverte au démarrage ; appuyez de nouveau longuement pour que toutes les sections soient fermées. |
| Menu Organization, messages | Open when the app starts: Hourly Forecast; All sections are closed when the app starts | Section ouverte au démarrage : Prévisions horaires; Toutes les sections sont fermées au démarrage |
| Settings, line under Menu Organization | Reorder the sections of the main page, hide some, and choose the one that is open at the start. | Réorganisez les sections de la page principale, masquez-en et choisissez celle qui est ouverte au démarrage. |
| Alert settings, new sentence | Advisories of the United States are shown in the app only. | Les avis des États-Unis sont affichés dans l'application seulement. |
| Alert settings, corrected: the app watches all tabs | ... for the places on your tabs (was: for your active city) | ... pour les lieux de vos onglets (was: pour votre ville active) |
| Question about alerts, new name in the list | the U.S. National Weather Service (NWS) | see `alert_consent_message` in `values-fr/strings.xml` |
| Title of an emergency | TORNADO EMERGENCY, FLASH FLOOD EMERGENCY | the same: the service's own names |
| Share text | ... with official alerts from Environment Canada, MeteoAlarm and the U.S. National Weather Service. | see `share_message_body` |
