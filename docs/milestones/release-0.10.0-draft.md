# Release 0.10.0 (VC32): draft for Adam
Proposal of the Orchestrator, 2026-12-23. Nothing here is published. It covers everything since 0.9.0 (VC31): milestones R2, R3, R4 and R5.

## Why 0.10.0
New things for users (European alerts that work, a list of several warnings, French warnings) and no break with old data: by SemVer a new minor version.

## Changelog, draft
**Alerts**
- European weather alerts work. In 0.9.0 they never arrived.
- Canadian warnings are shown in French on a French phone.
- Several warnings at once: tap the banner to read each one in full.
- A warning found before you allowed notifications is announced as soon as you do.
- Warnings end on time without a network, and come back after a restart of the phone.

**Forecast**
- The hourly forecast shows the right hours. Before, it was shifted by the time zone of the place.
- Switching places never shows the values or warnings of the place before.
- An old forecast says how old it is, and the app reloads when a new day has begun.
- Air quality is shown.

**Sun and Moon**
- Moon phases, rise and set times and eclipses are checked against the U.S. Naval Observatory and NASA, to about a minute.
- After midnight, the night that is still running comes first.
- A bright summer night is called twilight, not night.
- The Moon's transit and apparent diameter are right; the solunar rating uses its whole scale.

**Widgets and app**
- Widgets follow the light and dark setting of the phone, keep their forecast after an update, and show no made-up weather when new.
- More of the app speaks French: notifications, lists, widgets.
- The information pages open without a network.

## Steps
1. Adam: phone checks in `for-adam.md` on a signed release build; first R3.16 (a tab in Europe), R5.1 and R5.2.
2. Adam: approve or change this changelog and the wording in `website-pending.md`.
3. Orchestrator: version 0.10.0, VC32, changelog in the app and on the website, date of the privacy policy, in one commit.
4. Adam: `git pull`, build and sign the release, upload it to Google Play.
