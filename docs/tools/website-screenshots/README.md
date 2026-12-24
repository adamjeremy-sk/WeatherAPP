# Screenshots for the website
Draws the app's real screens with the live forecast and the live warnings of the moment, without a phone or an emulator (Robolectric with Android's own graphics).

1. Clone the repo into a throwaway folder and copy `WebsiteScreenshots.kt.txt` as `WebsiteScreenshots.kt` into `app/src/test/java/com/weatherapp/libre/shots/`. Never commit it there: it uses the network.
2. Choose places, themes and pages in the file. A place with a warning in force needs `alerts = true`.
3. Run `SHOTS_DIR=/tmp/shots ./gradlew :app:testDebugUnitTest --tests '*WebsiteScreenshots'`.
4. Scale the pictures to 540 pixels wide, save them as WebP in `website/images/screens/`, and change the date and the places named in `website/home.html`.

First used on 2026-12-23. It found N-62: the card and the widget named different weather.
