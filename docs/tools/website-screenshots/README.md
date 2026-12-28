# Pictures and films for the website and Google Play
Draws the app's real screens with live answers of the services, without a phone or an emulator (Robolectric with Android's own graphics). The answers are recorded once, on a computer that the services answer, so every picture shows the same moment and can be drawn again.

| File | What it is |
|---|---|
| `Places.kt.txt` | the public cities of the pictures, and the U.S. cities where a warning is looked for |
| `Recorded.kt.txt` | answers the app from the recordings, and notes in `wanted.txt` what is missing |
| `Wanted.kt.txt` | asks through the app's own code for all that the pictures need |
| `fetch.py` | fetches what `wanted.txt` lists |
| `Screens.kt.txt` | the pictures: `PlayScreens`, `ChartScreens`, `WebsiteScreens`, `WebsiteChartScreens` |
| `Film.kt.txt` | the films: `playTheDay`, `turningGlobe`; needs `ffmpeg` |

## How
1. Clone the repo into a throwaway folder; nothing of this is committed there. Copy the five `.kt.txt` files without `.txt` into `app/src/test/java/com/weatherapp/libre/shots/`.
2. In that folder only, give the shared client of `net/HttpCall.kt` the recordings:
   ```kotlin
   val sharedHttpClient: OkHttpClient by lazy { OkHttpClient.Builder().apply { forPictures?.let(::addInterceptor) }.build() }
   var forPictures: okhttp3.Interceptor? = null
   ```
3. `RECORDED=<folder> ./gradlew :app:testDebugUnitTest --tests '*.Wanted' -i` writes `wanted.txt` there. No request leaves the computer.
4. Copy `fetch.py` beside it and run it where the services answer. It waits 70 s between the three archive requests. Bring its files back.
5. Run step 3 again: the lines `WANT warnings …` show where a warning is in force. For the forecast of such a city set `WARNED="South Lake Tahoe"`, and fetch once more. Repeat until `wanted.txt` does not grow.
6. Draw, with the clock at the end of `fetched-at.txt` (`cloud-workspace/gwtime` shifts it for the tests alone):
   `RECORDED=<folder> SHOTS_DIR=<folder> … :app:testDebugUnitTest --tests '*.PlayScreens' -i`
7. Look at every picture: nothing cut, no "——", no loading sign, only public cities.
8. For the website scale to 540 x 1171 (charts 1171 x 540), save as WebP in `website/images/screens/`, and change the date and the places named in `website/home.html`.

## To know
- The addresses name dates, so record and list on the same day of the place. The hour matters too: choose places by the light that they have then.
- Warnings: only the U.S. service answers with one request. A Canadian warning takes a chain of requests through folders.
- No whole number of dp gives 1080 x 1920 with a page as high as this one, so the screen is a little larger and its edges are left out.
- The month's colours show how far from normal a day was only in Canada and the United States.
- Google Play: 2 to 8 pictures, PNG without transparency, at least 1080 x 1920 for promotion (https://support.google.com/googleplay/android-developer/answer/9866151, read 2026-12-26). The PNG files that the tool writes still have an alpha channel, all opaque: take it away.

First used on 2026-12-23, when it found N-62: the card and the widget named different weather. Renewed on 2026-12-28 for the globe, the charts and the films.
