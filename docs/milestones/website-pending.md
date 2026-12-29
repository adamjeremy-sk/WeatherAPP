# Website changes waiting for Adam
Wording of the public pages that waits for his yes. After it the Orchestrator applies it.

Format: gate, page, then the proposed text (or the change in one line).

## Pending
**"Public beta" stays** until Adam says that the app leaves it (2026-12-28 18:18: "soon, but not yet"). Then the word goes from `website/home.html`, `website/pages/support.md`, `website/pages/form.html`, the roadmap and his GitHub profile.

All earlier items went live with 0.10.0 (2026-12-23) and 0.11.0 (2026-12-28).

- **Since 2026-12-23** app and website are made from the same `app/src/main/assets/pages/*.md`, so there is nothing to keep in step. A push to `main` publishes them.

## Done after 0.10.0 (2026-12-23)
The roadmap wording, the changelog intro and the 7 days in privacy policy 8.1: Adam left them to the Orchestrator (20:08); applied the same evening to the pages and to the bundled copies.

## Published 2026-12-28, approved 18:18
Found in the document sweep of 2026-12-28; each was checked against the code of 0.11.0. On the website since that evening, in the app with 0.11.1.

**1. User manual, section 1** (there is no search bar and no empty tab)
> Upon opening the app, tap the name of the place at the top of the screen, then **Search New City**. Type the name of any city, town, or region, and select it from the results.
>
> - **Assigning Locations:** Every tab starts with a city. Long-press a tab to choose another place for it.

"Long-Press to Search" in the same list goes; in section 7:
> - **Long-Press Location Tab:** Opens your recent places, where you can also search for a new one.

**2. User manual, sections 4 and 7** (nothing is called "Moon Phase & Cycle", and it opens a text, not a calendar)
> ### Moon Phase
>
> Tap **Moon Phase** in the current weather to see the illumination, the age and the distance of the Moon, its rising and setting times, and the dates and times of the next main phases.

Under "Lunar Atmospheric Phenomena": "in the window that **Moon Phase** opens". Section 7:
> - **Tap Moon Phase:** Shows the next main phases and the chance of a halo or a moonbow.

**3. User manual, section 6:** "Under **Settings > Cache**" becomes "Under **Drawer > System > Data Cache**".

**4. About, section 1, new second paragraph** (the globe and the charts are missing)
> The main page opens with a globe that shows day and night around your place, and **Play the day** runs through the next 24 hours. Charts compare what a weather station measured with what had been forecast the day before.

Section 5, at the end:
> The app speaks English, French, German, Spanish, Brazilian Portuguese, Russian and Indonesian.

Section 7, at the end:
> The measurements in the charts come from the Aviation Weather Center and the Regional Climate Centers of NOAA and from Environment and Climate Change Canada.

**5. Licenses, sections 6 and 7** (the app has no Inter font; Retrofit is missing; some icons are Google's)
> - **Jetpack / AndroidX** (AppCompat, Activity, ConstraintLayout, WorkManager and others) — *The Android Open Source Project (Apache 2.0)*
> - **Kotlin Coroutines** — *JetBrains (Apache 2.0)*
> - **Retrofit** — *Square, Inc. (Apache 2.0)*
> - **Overpass** — The typeface of the website. Licensed under the SIL Open Font License 1.1. The app uses the font of your phone.
> - **Material Icons** — *Google (Apache 2.0)*

"A custom 28-state vector icon set" becomes "A custom set of weather icons".

**6. The film plays on the front page** (Adam, 2026-12-28 18:14). The picture stays until somebody presses play, so that nothing comes from YouTube before. Under it:
> The film comes from YouTube, which learns of your visit only when you press play.

Footer of every page: "... loads nothing from other servers, except the film from YouTube when you press play." Privacy policy, 8.2:
> The film on the front page is hosted by YouTube. Nothing is requested from YouTube until you press play. Then YouTube, a service of Google, receives your IP address and may store information in your browser, under its own privacy policy.
