# Screenshots for the website and Google Play
Draws the app's real screens with the live forecast and the live warnings of the moment, without a phone or an emulator (Robolectric with Android's own graphics).

1. Clone the repo into a throwaway folder and copy `Screens.kt.txt` as `Screens.kt` into `app/src/test/java/com/weatherapp/libre/shots/`. Never commit it there: it uses the network. `PlayScreens` draws 1080 x 1920 pixels for Google Play, `WebsiteScreens` the size for the website.
2. Choose places, themes and pages in the file. A place with a warning in force needs `alerts = true`.
3. Run `SHOTS_DIR=/tmp/shots ./gradlew :app:testDebugUnitTest --tests '*PlayScreens' --tests '*WebsiteScreens'`. When Open-Meteo refuses the address (429), record its answers on Adam's computer with the app's own requests (`WeatherRepository`), as `fc_<lat>_<lon>_<model or best>.json` and `air_<lat>_<lon>.json`, and let an interceptor in the throwaway copy's `sharedHttpClient` answer from them. The warnings come live.
4. Scale the pictures to 540 pixels wide, save them as WebP in `website/images/screens/`, and change the date and the places named in `website/home.html`.

Choose places in daylight for the current weather: a clear sky has the picture of a sun at night too (N-70). GEM gives no UV index and no visibility, GFS does. Google Play: 2 to 8 pictures, PNG without transparency, at least 1080 x 1920 for promotion (https://support.google.com/googleplay/android-developer/answer/9866151, read 2026-12-26).

First used on 2026-12-23. It found N-62: the card and the widget named different weather.
