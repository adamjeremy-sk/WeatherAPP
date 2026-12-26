# R6 handover: where version 0.11.0 stands (2026-12-24, 14:45)
For the next Orchestrator. HANDOFF.md §1 says what to do next; this file holds the detail of the gates that are not finished. Delete it when R6 is closed.

The coders of these gates belonged to the old chat and cannot be resumed. A new coder needs: `docs/AGENTS.md`, the prompt of the gate, the section below, and a copy of the branch.

## How to go on with a branch
```
git clone https://github.com/adamjeremy-sk/WeatherAPP /home/claude/weatherapp     # then docs/tools/cloud-workspace/setup.sh
git clone /home/claude/weatherapp /home/claude/copies/r6.6 && cd /home/claude/copies/r6.6
git checkout -b r6.6 main && git fetch origin   # fetch the wip branch in the first clone before cloning, or from GitHub
git merge --squash origin/wip/r6.6-us-warnings && git reset   # the unfinished work as uncommitted changes on top of main
```
A finished gate goes to `main` as ONE signed commit; the wip branches are never merged as they are. Adam may delete them after 0.11.0.

---

## R6.6 — Warnings for the United States: DONE 2026-12-26 (c12a5ef)
How it works stands in ARCHITECTURE.md. **Public texts:** the most important one is `privacypolicy.md` line 7, "sent only to Open-Meteo". All proposals are in `release-0.11.0-draft.md`.

---

## R6.7 — The new main page. Branch `wip/r6.7-main-page` (70df66a)
Prompt: `R6.7-prompt.md`. Pictures: `R6.7-pictures/` on the branch (test data; seen by Adam 2026-12-24; remove before the merge). Risk HIGH for the saved settings; Opus coder; a second reader for part B.

**State.** Part A (sections that open in place) is written and works, but is not green: 25 of 28 tests pass; `theGlideStartsWhereTheRowWasTappedAndEndsAtTheTop`, `theLinkOfTheWidgetEndsAGlide` and `aFingerEndsAGlide` fail. Not run: the full suite, `spotlessApply`, the builds. **Parts B, C and D are not begun.**

**Design.** `SectionLook`: name and icon of each `InlineSubTab`. `SectionOrder`: the pure function `sectionGroups(order, isShown)`; skips CURRENT, unknown names and duplicates; a separator starts a new group. `MainSections`: owns the seven rows (`item_section_row.xml`) and pages (`section_pages.xml`); `arrange()` applies order and hiding, `openAndScroll()` and `close()` ask for a page through a callback, `show()` only sets what is visible, `startSection()` is the default. `SectionScroller`: puts the opened row at the top, looks again after every layout (lists arrive late), and stops as soon as the scroll position is not the one it set. A tap: `MainSections` → `MainActivity` → `AstronomyDisplayManager.switchInlineSubTab` (state, saving, drawing) → `MainSections.show`.

**Decisions made, accepted by the Orchestrator:** the widget's link scrolls to the top and leaves the open section open. A fresh start saves its section (before, a turn of the phone right after it jumped to the page of the session before; red run on the old code). The titles inside the pages went, because the row is the title. The key fact stands on its own line under the name.

**Next, part A:** Robolectric's `idle()` probably runs the whole animation at once; pause the choreographer in the three glide tests. Then `spotlessApply`, lower `config/size-baseline.txt` (`MainActivity` 490→426, `AstronomyDisplayManager` 732→603, `activity_main.xml` 687→647), the full suite, new pictures (those on the branch are older than the last scroller).
**Part B:** move the menu settings out of `LocationPreferences` (at its size limit) into a file of their own, keys unchanged. "None saved" will mean 7-day, so the migration writes CURRENT for people who had the 7-day list as a menu item and no default saved. The default section can be hidden. The placement switch goes, and `getSevenDayAsMenuItem` in `MainSections.isChosen` with it. **The migration runs only when the version code rises to 34.**
**Part C:** key facts. Times follow the phone's 12/24-hour setting through one function (Adam, 14:22); `AstronomyDisplayManager.formatInstant` rounds to the minute as the lists do and can become it (`UnitUtils.formatLocationTime` does not round). Natural Light: Night is cut at midnight on the page, so "until when" needs the next day. Hourly is the next hour, 7-day is tomorrow, Lunar Calendar is today (its page starts on Sunday): these three do not equal the first line of their page. Night Visibility: "the rating of tonight" would mostly be the first line, dusk, and say "Bright Night"; use the best period of the night instead (Orchestrator). An auto-sized text with `wrap_content` height shrinks and does not grow back: give the line a fixed height in sp. A closed 7-day section still works out its list and eight moons: measure it.
**Part D:** unused strings `subtab_current`, `subtab_seven_day`, `subtab_hourly`, `subtab_natural_light`, `subtab_dark_sky`, `subtab_night_vis`, `title_dark_sky`, `title_night_vis`, `title_solunar`, `label_show_seven_day_menu`, `desc_show_seven_day_menu`, after B also `*_seven_day_placement*` and `toast_cannot_disable_default` (`subtab_solunar` is in use); dead layouts `section_today_details`, `section_today_summary`, `section_forecast`, `section_header`, `section_metric_grid`, `section_overlays`, `section_states`, `section_sun_moon`; `ThemeManager.repository`. Grep again before deleting (rule 8).
**Opening cost:** the "before" numbers (146 to 460 ms) are not usable, the JVM was still warming up. One long common warm-up, then before and after again (`OpeningCostTest`, runs when `OPENING_COST` names a file; the old source is `main`).
**No test yet:** change of theme or units while a section is open.
**Manual:** `user_manual.md` lines 24, 39, 42, 43, 46, 48, 143 and 156 become wrong; look at 26 to 35 and 44.
**For Adam's eye:** the icons of Dark Sky (a filled disc) and Solunar (a ring) look weak beside the others.
**2026-12-26, 16:40:** parts A to C are on the branch and green (1,667 tests). Decided on the way: only the handle drags a row in Organize Menu, a screen reader has "Move up" and "Move down"; the migration also writes the 7-day page under `app_inline_sub_tab_index` when the user saw the 7 days under the current weather, because Android may restore the old screen; Night Visibility's fact is the longest stretch of the darkest rating that is left, hours first; the Lunar Calendar's fact is the next main phase with its date, not the percent, which the card shows for another moment of the day; "until 16:19" ends when the clock shows 16:19; a closed 7-day section has no list. Opening costs about 5 % more processor time on the main thread for a user who had the current weather with the 7 days (81.7 to 86.1 ms, one clean pair). Phone checks for Adam: the focus of TalkBack after "Move up", and how the start feels. Open: fix 3 (the two facts), part D, the reader's second verdict.
**Trap:** `MaterialCardView` overwrites the class name for a screen reader, so the button is the inner `layoutSectionButton`.

---

## R6.8 — Every time follows the phone's 12/24-hour setting (N-64). Not begun
Prompt ready: `R6.8-prompt.md`. Decided by Adam 2026-12-24, 14:22. After R6.7, because both change the same lists. Sonnet coder.

## R6.9 — Final read and the release. Not begun
1. A fresh reader follows the main paths of the whole app from start to end (as R4.13).
2. Texts: `release-0.11.0-draft.md` holds the proposals for changelog, privacy policy, Data safety form, manual, roadmap, licences, website and README, and the questions for Adam. Manual section 2 waits for the finished main page; add the 12/24-hour setting. **Adam approves the texts before anything goes to `main`**, because `main` publishes the live website.
3. `for-adam.md`: result of decision 13 (N-60), the choices listed below, the phone checks of 0.11.0. `ARCHITECTURE.md`: NWS, the main page, times of day. `R6-review.md`.
4. One release commit: 0.11.0, version code 34, pages, website, new screenshots. CI green. Then Adam's phone checks, then he uploads it.
5. `orchestration/PLAY_DATA_SAFETY.md` in the claude.ai Project: the note about the coordinates sent to the National Weather Service.

**Choices made in R6 so far, for `for-adam.md`:**
- N-60: the offset of the forecast is used where the phone's rules disagree at the moment of the fetch. Limits on a phone never updated: a forecast fetched in summer keeps the name, so dates of the next winter are an hour early; while the offset is used, dates before the change are an hour late.
- N-63: the full moon is drawn in gold with an outline; in the theme's rust red it looked like an eclipse.
- N-57/58: a second hourly widget job without a network, only for redrawing; measured values count for 60 minutes; a newer forecast of another model is used after 24 hours.
- N-59: golden and blue hour in the far north end or begin at the Sun's turning point when it does not reach the limit. Accepted: a single "Midnight Sun" row on dates with one, and an alarm on a period that begins at a turn.
- US alerts: quiet ones are not in the alert log; redirects to other hosts are refused; people who already said yes to alerts are not asked again (a question for Adam in the draft).

## Left over from R6.5 (done, on `main`)
Two planned mutation runs were skipped for time (last crossing taken as the start; grazes dropped); by reading, the test `betweenTwoTransitsOutsideTheLimits_…` catches both. On the mornings of the same far-north nights the civil twilight stands above the blue hour, which is right by start time and stays.

## Open questions for Adam (none blocks)
- Open-Meteo's free service is for non-commercial use and the app is a paid download: ask info@open-meteo.com, make the app free with donations, pay a plan (needs a proxy for the key), host it ourselves, or use MET Norway.
- F-Droid.
- The Data safety form for the versions already out (`PLAY_DATA_SAFETY.md`).
