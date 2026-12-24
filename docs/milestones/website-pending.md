# Website changes waiting for Adam
Adam decided on 2026-12-15 that the root `*.html` pages (the live website) are not changed while he is away. Each gate that would change what a page says adds its wording here. At the next release Adam approves or edits it; then the Orchestrator applies it to the pages, together with the changelog for the new version.

Format: gate, page, then the proposed text (or the change in one line).

## Pending
Nothing. All earlier items went live with 0.10.0 (2026-12-23), except the roadmap below.

- **Rule from now on (D9)**: when a root page changes, its page in `app/src/main/assets/pages/` changes in the same commit; `InfoPageSyncTest` checks headings and links only, not the body text.

## Proposed, not yet approved: roadmap.html and roadmap.md (Orchestrator, 2026-12-23)
1. **The eight score tiles** (9.0/10 to 10/10) are our own marks, and nothing measures them. Before this month's fixes the page already gave 10/10 for alerts and astronomy. Proposal: remove the tiles and put this in their place:
   > **What the tests check**
   > - Sunrise, sunset, moonrise and moonset agree with the U.S. Naval Observatory to within a minute at the places and dates we test.
   > - Moon phases agree with the U.S. Naval Observatory, and eclipse times with NASA, to within about a minute.
   > - Weather alerts are read from recorded messages of Environment Canada and MeteoAlarm, and checked against the live services before a release.
   > - Every change is built and tested automatically before it is released.
2. **Introduction**: "is fully deployed and verified" becomes "is in place, with automated tests".
3. **3.2, "horizon dip"**: remove these two words; since R2.5 elevation no longer moves sunrise or sunset, as in an almanac.
4. **"All hardcoded UI strings are externalized to strings.xml"** (twice) becomes "The app's screens, widgets and notifications are available in English and French". The information pages stay in English.
Unchanged: everything else, the plans in section 5 included.

Also proposed to him on 2026-12-23, not answered yet:
- changelog.html and `changelog.md`, "About This Changelog": "grouped by the type of change" becomes "grouped by type of change or by topic", because 0.10.0 is grouped by topic.
- privacypolicy.html, 8.1: "Up to version 0.9.0 these screens load from weatherapplibre.ca and are kept on the phone for 7 days."
