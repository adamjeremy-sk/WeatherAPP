# For Adam: choices made while you were away, and checks for your phone
Started 2026-12-15 (R1 review, decision 6: the Orchestrator decides the small design choices inside gates and lists each one here). Website wording waiting for you is in `website-pending.md`.

**On 2026-12-28 0.11.0 went out after your two phone tests.** The tables of checks below stay as a list to look things up in; nothing in them holds anything up.

## Decisions left to the Orchestrator (Adam, 2026-12-22 20:23)
Adam: "I will defer them to you. Mark them all down and let me know what you would've offered and what you chose." There is no stop at the R3 and R2 reviews or before R4. A choice that would take about 1,000 changed lines or more to undo is not made: it waits for Adam, and the work goes on elsewhere.

| # | Question | What I would have offered | What I chose, and why | Cost to change later |
|---|---|---|---|---|
| 1 | Release before R4, or go on? | (a) stop, phone checks and a release of R3 + R2, then R4; (b) go on and release everything together; (c) go on, and mark the commit where R3 + R2 are complete | (c): you can release from that commit at any time, and no evening is lost | none |
| 2 | Mobile data for European alerts. A full list of Germany was 23 pages of 210 kB on 2026-12-22 (about 5 MB), read again every 3 hours, so up to 40 MB a day there in a wintry week; most countries need under 1 MB a day. The service does not compress | (a) keep 3 hours; (b) 6 hours, half the data, but a withdrawn warning can stay on screen up to 6 hours; (c) a "large lists on Wi-Fi only" setting | (a): a warning on time matters more than data, and the check of 2026-12-22 found no error with it | (b) 1 line and its tests; (c) about 150 lines |
| 3 | Back on the last settings screen: the code wanted to open the side menu again, but that never worked, so the app goes to the main screen | (a) make it work: Back opens the side menu; (b) keep what users know, and remove the dead code | (b): nobody missed it, and the arrow at the top goes to the main screen too | 5 lines |
| 4 | Default start location: the choice left the settings at some point, but its code is still there | (a) bring the choice back as a setting; (b) remove the leftovers; the app starts with the last place, as now | (b), in R4.12: the last place is what most people want | (a) about 60 lines, any time |
| 5 | Material library: 1.14.0 is out, but there a slider whose drag is interrupted jumps back to its old value | (a) 1.14.0 with that change; (b) 1.13.0, sliders as now | (b): nothing in 1.14.0 is needed | 1 line, plus one test |
| 6 | OkHttp 5 (the network library), a new main version | (a) take it now; (b) stay on 4.12.0 | (b): no gain for users, and every network path would need testing again | about 50 lines, any time |
| 7 | European alerts: checking every part of a long list for unusual warning levels costs up to 8 more pages (about 1.3 MB) every 3 hours, only in a country with very many warnings | (a) check always; (b) check once a day and save the data, with a rare case where a warning could stay hidden for hours | (a), for the same reason as number 2; it also made the code shorter | about 40 lines |
| 8 | European alerts: a few rare combinations can still show a warning late or keep an ended one a little longer (each with a time limit, listed in `MeteoGateSimulationTest`) | (a) go on until none is left; (b) stop at the limits: a warning in force is not lost, an ended one goes within 3 hours or at its expiry | (b): six readings, and what is left needs several failures at once | open |
| 9 | Two or more warnings at once: the banner only counted them, and none could be read in the app | (a) a full-screen list with the whole text and a Dismiss for each; (b) one warning after the other in the banner, with arrows | (a): it reads like the other screens and also shows the full text of a single warning | about 150 lines |
| 10 | Warnings found while notifications were off: announce them once they are on? | (a) yes, once, with sound; (b) silently | (a): the user has never heard of them. The price: someone who switches notifications off and on may hear a known warning once more | 5 lines |
| 11 | An old forecast without a network | (a) show it and say how old it is; (b) show "——" | (a): the card's header then reads "Forecast from Wed, Dec 23 • 4:38 AM" | 10 lines |
| 12 | The solunar rating never fell below 70 of 100, so "Fair" and "Poor" never appeared (audit L4) | (a) leave it; (b) spread the scale: 80 at new and full moon, 35 at the quarters, plus the bonuses as before | (b), after your "fix everything you found". It is a scale for a tradition, not a measurement: say so if you want other numbers | 1 line and its test |
| 13 | Alberta no longer changes its clocks. A phone whose Android has older time zone data shows every time of an Alberta place one hour early (N-60) | (a) leave it to Android's own updates; (b) where Open-Meteo's offset for the place disagrees with the phone, follow Open-Meteo | (a) for now: the phone's own world clock is wrong in the same way, and Android updates the data through Google Play. Check your phone first (list below); if it is wrong there, (b) is worth doing before the release | **Done since: (b) is in 0.11.0** (R6.3, 2026-12-24) |

## Design choices the Orchestrator made
| Gate | Choice | Why |
|---|---|---|
| R3.2 | A corrupt alert-cache entry still reads as "no alerts", so a warning may alert a second time after it | The alternative (treat the next alerts as already known) could make a new warning silent |
| R3.2 | An alert notification is removed by Android at the alert's expiry, without network; an already expired alert is not posted | The app's sync needs a network, so it could not clear them offline |
| R3.2 | When a message keeps its id but its expiry changes, its notification is re-posted silently, even if you had swiped it away | Same as the existing rule for updates; the timeout must follow the new expiry |
| R3.8 | MeteoAlarm warning details are kept in memory for 3 hours, at most 500 | A CAP message does not change; the time limit bounds the damage if a link's content ever did |
| R3.9 | The search and recent-places screens are full-screen like the settings screens; the results list fills the screen; content stays above the keyboard | Rail 4 (no bottom sheets); the keyboard covered the results once the dialog drew edge to edge |
| R3.14 | No log line prints a place name either, not only coordinates; the routing log names the model and the host | A saved place tells where someone lives as well as coordinates do |
| R3.10 | An alert area without a drawn shape matches a place only on its whole name ("York" no longer matches "North York", but "Toronto" does not match "City of Toronto" either) | Every real alert file checked so far has a shape, so this is a fallback; a wrong warning is worse there than none from the fallback |
| R3.1 | Of the two hourly widget triggers, Android's own is switched off and the app's (needs a network, not on low battery) stays | The app's job waits for a network and spares a low battery; Android's did neither |
| R3.3 | With GEM (the default model) and ECMWF, the hourly details now show "——" for UV and visibility in every hour, where the boxes used to be hidden | These models do not give them; before, the main card showed UV 0 and 10 km as if they were real |
| R3.13a | "Clear cache" during a warning removes its notification at once; it comes back, silently, with the next sync. Without a network it stays away until there is one | The old notification had no cached alert behind it any more, and a second one was posted beside it |
| R3.15 | Removing a tab also forgets its warnings; when the place comes back as a tab, a warning in force sounds again, like for a new tab | Its notification was cancelled with the tab, and without this it would never have come back |
| R3.12 | The app's own pages: links are in the text colour and underlined (the theme colour was too pale on five themes); the privacy policy says that the info screens need no network, names the storage host of the European warnings, and is dated December 21, 2026 | Please read the privacy policy inside the app once before the release: its wording is yours. Change the date to the release date |
| R2.12 | A summer evening whose dusk ends after midnight (London in late July, St. John's in June, Alaska and Inuvik for months) belongs to the day it began. After midnight the Natural Light list of today starts with the part of that evening that is still running, highlighted; when it ends, the row goes. Under the midnight sun the daylight now reads "24h 00m", in the polar night "0h 00m" (it was "——") | Without the extra row the list had no highlighted row, for up to 45 minutes in London and almost 3 hours in Nome |
| R4.1 | Forecasts are files in the app's cache folder. If you (or Android, when storage is short) clear the cache, a widget without a network shows "--" until the next update; before, it still had the old forecast | The settings file shrinks from hundreds of kilobytes to a few, so the app starts and saves settings faster |
| R4.3 | Widgets on the "system" theme are white by day now and dark at night (your decision D10). Their accent (moon phase, light period, chosen tab) is the darker blue of the alert colour by day, because the theme's own blue is too pale on white | Every text has a contrast of at least 4.5:1 |
| N-60 (R6.3) | On a phone with old time zone rules the clock of a place comes from the forecast's own offset, where the phone's rules disagree at the moment of the fetch | Limits on a phone never updated: dates of the next winter in a forecast fetched in summer are an hour early, and dates before the change an hour late |
| N-63 (R6.2) | The full moon of the lunar calendar is gold with an outline | In the theme's rust red it looked like an eclipse |
| N-57, N-58 (R6.4) | A second hourly widget job without a network only redraws; measured values count for 60 minutes; after 24 hours a newer forecast of another model is used | Widgets stood still without a network |
| N-59 (R6.5) | In the far north golden and blue hour end or begin at the Sun's turning point when it does not reach the limit | Before, there was no golden hour on such days |
| R6.6 | Advisories and statements of the United States are not in the alert log. People who already said yes to alerts are not asked again. A warning that the phone first sees in the message that it will run out stays silent, unless it is an emergency | The log is a list of what was announced; the question for you is in the release draft |
| R6.6 | A tornado or flash flood emergency stands above red: it sounds although the warning was red before, and the banner names it even when there are several warnings | A Tornado Warning is of the highest severity from its first message, so the rise would have been silent |
| R6.7 | The rows show: the next hour, tomorrow, the light of now, the next main moon phase, the darkest hours left tonight, the next dark sky window, today's solunar rating | The moon's percent stands on the card above and differed by 1 % in the calendar |
| R6.7 | Only the handle drags a row in Organize Menu; a long press anywhere else chooses the section of the start. A screen reader has "Move up" and "Move down" | Before, a long press did both at once |
| R6.7 | Whoever had the 7-day list under the current weather starts with the 7-day section open; whoever had it as a menu item starts with all closed, unless he had chosen a default page | Everyone sees at the start what he saw before |
| R6.8 | After a change of the 12/24-hour setting the app builds its screen again when you return, which closes an open dialog; a widget follows within the hour | Android does not tell the app about the change while it is away |

## Checks for your phone (after the next release)
| Gate | What to check |
|---|---|
| N-60 | Add Edmonton or Calgary to the phone's world clock: it must show the same time as Regina. Then the app: the sunset of a Calgary tab must agree with https://aa.usno.navy.mil/data/RS_OneDay for UTC-6. If either is one hour early, tell the Orchestrator (decision 13) |
| R3.2 | Debug menu, "Short Expiry (2 Minutes)" test alert, then airplane mode: the banner and the notification both clear after 2 minutes |
| R3.9 | Search a city: the keyboard opens, results are visible above it and fill the screen; recent places open full screen; Back closes both |
| R3.1 | Place a 4x2 and a 2x1 widget, remove the 4x2: the 2x1 still updates within the next two hours. Restart the phone: widgets still update |
| R3.3 | Model GEM: the main card shows "——" for UV index and visibility. Model CMA-GFS: the 7-day list ends after about 5 days |
| R3.13a | With a warning active: clear the cache; the notification goes and comes back once, without sound. Add a tab for a place with a warning: the notification comes within a minute |
| R3.15 | Leave the app open on a place with the "Short Expiry" test alert: the banner disappears by itself after 2 minutes |
| R3.12 | Airplane mode: About, Licenses, Privacy, Roadmap, Changelog, User Manual and Almanac all open; links open in the browser; in Cache Inspector the largest entry opens within a second |
| R3.18 | With a warning in force: restart the phone; within about 15 minutes its notification is back, without sound |
| R2.4 | Compare sunrise, sunset, moonrise and moonset of your place with https://aa.usno.navy.mil/data/RS_OneDay : at most one minute apart |
| R4.14 | Theme settings: switch "system default" on and off, and pick a light theme from a dark one: the theme settings stay open or come back each time, and do not open by themselves at the next start |
| R2.12 | (summer, or a tab in the far north) after midnight the Natural Light list starts with the highlighted rest of the evening |
| R4.1 | Install over the old version: tabs, settings, theme and alert choice are all still there, and the widget still shows its forecast |
| R2.13 | With a tab in Europe: set an alarm for a sun phase there; the question names the time on your phone, and the clock app gets that time |
| R4.15 | Settings, Data cache, Alert log: Back (key or gesture) goes back to Data cache, a second Back closes it. Alerts screen: change the minutes before a sun alarm, leave, come back: the number is kept |
| R3.16 | European alerts did not work at all in 0.9.0. Add a tab for a place in Europe with a warning today (map: https://meteoalarm.org), wait up to 15 minutes: the banner and the notification come, and the text is in your phone's language where the country offers it. **On the release build**, because the old fault showed there too |
| R3.6b | Phone in French: a (debug) test alert, the banner, the widgets, the alert log and the names of the two notification channels in Android's settings are French; the high/low line fits the small widget |
| R4.5 | Release build: Settings, Alerts shows no test alert card. Debug build: the card and its menu work as before |
| R4.12 | Place each widget new: until its first update it shows only "Loading weather...", no made-up "18°C" or tab names. Alert log, sorted by severity: red before orange before yellow |
| R5.1 | Fresh install, or alerts off and on: answer Android's notification question late, with a warning in force at a tab: the notification comes after "Allow". With two warnings: tap the banner, read both, dismiss one. Phone in French: a Canadian warning is in French |
| R5.4 | (late May to July, or a tab in London) Natural Light: the middle of the night is "Astronomical Twilight", not "Night", where it never gets fully dark. Any evening: in the last sunny hour the widget says "Golden Hour". Solunar: "Fair" and "Poor" appear on days between the main moon phases |
| R5.2 | **Hourly page: "Now" is this hour's weather** (compare with another weather app). Airplane mode: switch between two tabs; nothing of the first tab stays, and an old forecast says from when it is. Leave the app open overnight: in the morning it shows today. Air quality shows a number. After the update the widgets still show their forecast. Turn the phone on the Lunar Calendar: it stays there |
| R5.3 | After midnight (before dawn): Dark Sky, Night Visibility and the large widget start with the night that is still running. Solunar: about once a month the Moon's transit shows "——", which is right |
| R4.8 | The libraries are new (Material, WorkManager, Retrofit). On the release build: look over all screens, buttons and sliders; the alert consent dialog; the widgets still update after two hours |
| R4.3 | A widget on the "system" theme: switch the phone between light and dark; the widget changes at once and everything stays readable. Try it with a low opacity on your wallpaper too |

### For 0.11.0, on a signed release build
| Gate | What to check |
|---|---|
| R6.7 | Install over 0.10.1: the section that you saw at the start is open; Organize Menu has your order and your hidden pages. Do it once with the app still in the recent apps |
| R6.7 | How the start feels: opening costs about 5 % more work on the main thread. Open and close each section; it comes to the top without a jerk. Turn the phone with a section open |
| R6.7 | With TalkBack: a row says its name, its fact, and open or closed. In Organize Menu "Move up" (menu of actions): the focus stays on the row |
| R6.6 | Add a tab for a place in the United States with a warning today (map: https://www.weather.gov): banner and notification within 15 minutes; a place with an advisory only: banner, no notification |
| R6.9a | With a section open: tap the notification of a warning, and change to a tab with a warning; the banner is on the screen. Leave a settings screen open while a warning arrives (debug menu), close it: the page goes to the banner once. Scroll fast while one arrives |
| R6.8 | Switch the phone between 12 and 24 hours: every page, the alert details and the widgets follow |
| R6.3 | See N-60 above: Calgary against https://aa.usno.navy.mil/data/RS_OneDay for UTC-6 |
| R6.4 | Airplane mode for a few hours: the widget goes on with the hours |
| R7.8, R7.9 | Install over 0.10.1: the globe is there, "Play the day" runs smoothly, the row Charts opens the four views, and the globe is still there after going back |
| R7.6 | Set the app to one of the new languages in the phone's settings: screens, widgets and notification channels follow |
| R7.10 | A European warning shows "MeteoAlarm" with its link and its disclaimer |

## Open questions for Adam (none blocks; moved here from the R6 handover)
- Open-Meteo's free service is for non-commercial use and the app is a paid download: ask info@open-meteo.com, make the app free with donations, pay a plan (needs a proxy for the key), host it ourselves, or use MET Norway.
- F-Droid.
- The Data safety form (`PLAY_DATA_SAFETY.md` in the claude.ai Project): the charts change no answer.
