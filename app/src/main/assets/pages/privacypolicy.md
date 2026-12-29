# WeatherAPP Libre Privacy Policy

**Effective date:** September 23, 2026

**Last revised:** December 28, 2026

**Privacy at a glance:** No account. No GPS permission. No ads. No developer-operated analytics. The coordinates of your manually selected locations are sent only to Open-Meteo, for weather and air-quality data, and, if you opt in to severe weather alerts, to the U.S. National Weather Service for locations in the United States. With alerts on, Environment and Climate Change Canada (ECCC) can see which region's alerts the app downloads, and MeteoGate and MeteoAlarm (for European alerts) can see only the country of your location and which warnings the app downloads, which can show its region. When you open the charts, the services that provide the measurements can see which weather station the app asks for, but not your coordinates.

## 1. Introduction

WeatherAPP Libre ("WeatherAPP," "the Application," "we," "us," or "our") provides weather, air-quality, solar, lunar, and astronomical information while minimizing the information processed about its users. It is developed and published by Adam Hainstock in Canada, under the name Puppet Monkey Apps on Google Play.

WeatherAPP does not require an account, does not access Android device-location services, does not contain advertising SDKs, and does not include developer-operated analytics, behavioural tracking, or crash-reporting services.

To provide forecasts and location-search results, WeatherAPP sends manually entered search terms and selected geographic coordinates to third-party weather services. This Privacy Policy explains what is processed locally, what is transmitted to third parties, which permissions may be requested, and the choices available to users.

By installing or using WeatherAPP, you acknowledge the practices described in this Privacy Policy.

## 2. Information WeatherAPP Does Not Collect

WeatherAPP does not intentionally collect or maintain:

- **Device location from Android services:** WeatherAPP does not request or access precise or approximate device location through GPS, cellular positioning, Wi-Fi positioning, Bluetooth beacons, or Android location services.
- **Advertising identifiers:** WeatherAPP does not collect the Android Advertising ID or integrate advertising SDKs.
- **Persistent hardware identifiers:** WeatherAPP does not intentionally collect IMEI numbers, device serial numbers, MAC addresses, or similar identifiers.
- **Account information:** WeatherAPP does not require an account and does not collect usernames or passwords.
- **Contact information:** WeatherAPP does not collect names, telephone numbers, postal addresses, or email addresses through normal use.
- **Developer-operated analytics:** WeatherAPP does not include developer-operated usage analytics, behavioural profiling, session tracking, or advertising measurement.
- **Contacts, photos, microphone, or camera data:** WeatherAPP does not request access to contacts, photos, the microphone, or the camera.

## 3. Information Processed Locally on Your Device

WeatherAPP may store the following information locally in Android application storage.

### 3.1 Manually Selected Locations

Locations you search for, select, save, or assign to location tabs may be stored locally. This may include a place name, administrative region, country, latitude, and longitude.

### 3.2 Preferences

WeatherAPP may store theme and display settings, units, selected forecast model, saved location tabs, default and recent locations, cache settings, notification preferences, solar-alarm lead time, dismissed alerts, and other interface preferences required to preserve Application behaviour.

### 3.3 Cached Weather Data

Weather forecast responses may be stored locally in memory and persistent Android application storage. The cache lifetime may be configurable and determines when cached information is considered expired and should no longer be treated as current.

Expired entries may remain until replaced, cleared through Android settings or an in-app clearing function, or removed when the Application is uninstalled.

Values for the charts, such as past measurements and normal values, are stored in the same way.

### 3.4 Weather Alerts

If you opt in to severe weather alerts, the current alerts for your saved locations and a log of the alerts you have received are stored locally. You can clear both in the Application.

### 3.5 Astronomical Information

Some lunar and astronomical information is bundled with the Application or calculated locally. This bundled or calculated information is not transmitted to WeatherAPP-operated servers.

WeatherAPP does not operate a developer-controlled server for user accounts, analytics profiles, location histories, or forecast caching.

## 4. Information Transmitted to Third-Party Services

WeatherAPP requires internet access to provide weather, air-quality, geocoding, and update-related functionality.

### 4.1 Location Search

When you type a city, region, or place name into location search, the search text and a two-letter code for your language are transmitted to the Open-Meteo Geocoding API so matching places and coordinates can be returned, with their names in your language.

### 4.2 Weather and Air-Quality Requests

When you select or view a location, WeatherAPP may transmit its latitude and longitude, the requested forecast model, requested variables, forecast period, time-zone parameters, and other technical parameters required to return requested weather or air-quality information.

If you place a WeatherAPP widget on your home screen, these requests are also made in the background for the location shown on the widget, to keep it up to date. With the default settings this happens about once an hour; changing or turning off the forecast cache in the app's settings can make it more or less often.

WeatherAPP does not intentionally add advertising identifiers, account identifiers, contact information, or persistent device identifiers to these requests.

As with any internet service, providers may automatically receive standard network and request information, such as the requesting IP address, request date and time, requested URL, and connection metadata. WeatherAPP does not control their independent logging, security, or retention practices.

## 5. Weather and Location Data Providers

WeatherAPP retrieves weather, geocoding, and air-quality information through **Open-Meteo**.

Open-Meteo processes and normalizes data from meteorological organizations and forecast systems that may include Environment and Climate Change Canada or the Canadian Meteorological Centre, NOAA, ECMWF, the China Meteorological Administration, and other providers selected by Open-Meteo's best-match service.

These organizations provide or operate forecast models. WeatherAPP does not necessarily connect directly to them.

- Open-Meteo: [https://open-meteo.com/](https://open-meteo.com/)
- Open-Meteo privacy information: [https://open-meteo.com/en/terms#privacy](https://open-meteo.com/en/terms#privacy)
- Open-Meteo licence: [https://open-meteo.com/en/licence](https://open-meteo.com/en/licence)

### 5.1 Air Quality and Visibility

The Open-Meteo Air Quality API is used to retrieve supported air-quality information, such as the current US Air Quality Index. Visibility is retrieved through the weather forecast service when available.

### 5.2 Charts

When you open the charts of a location, WeatherAPP requests past and earlier forecasts and weather data of past years from Open-Meteo, with the coordinates of the location. Past measurements come from the nearest weather station. The app finds that station on your device and then requests its data by the station's identifier:

- **Aviation Weather Center (NOAA, aviationweather.gov):** airports in all countries. The request also names the app and its version, because the service asks for it.
- **Environment and Climate Change Canada (api.weather.gc.ca):** stations in Canada.
- **NOAA Regional Climate Centers (data.rcc-acis.org):** stations in the United States.

These services do not receive your coordinates or the name of your location. They can see your IP address and which station was requested, which can show the region of your location. Nothing is requested from them until you open the charts.

## 6. Official Alerts

WeatherAPP displays weather alerts only when they are obtained from an identified official alert source. It does not generate alerts from forecast models.

Users should follow local authorities and official emergency-alert services during hazardous weather. WeatherAPP is not a substitute for official emergency communications.

### 6.1 Severe Weather Alert Providers

When you opt in to severe weather alerts, WeatherAPP contacts official alert sources directly based on your selected locations. This happens about every 15 minutes, also in the background, for as long as alerts are turned on:

- **Environment and Climate Change Canada (ECCC):** For Canadian locations, the app directly queries the ECCC Datamart (dd.weather.gc.ca) to download the CAP-CP alert files for your region. Whether an alert applies to your location is checked on your device. The files requested can show ECCC the province or territory of your location, but ECCC does not receive your coordinates.
- **MeteoGate / MeteoAlarm (EUMETNET):** For European locations, the app sends the country code of your selected location to the MeteoGate API (api.meteogate.eu) to retrieve aggregated alerts from European National Meteorological Services. The country code is the only information about your location that is sent to it; your coordinates are not. Whether an alert applies to your location is checked on your device. The shapes and texts of the warnings are then downloaded from the storage that MeteoAlarm links to (currently meteo.fra1.digitaloceanspaces.com). That service can see your IP address and which warning files were requested, which can show the region of your location, but not your coordinates.
- **U.S. National Weather Service (NWS):** For locations in the United States and its territories, the app sends the coordinates of the selected location, rounded to four decimals, to the NWS service (api.weather.gov), which answers with the alerts for that point. The request also names the app and its version, because the service requires it. It contains nothing that identifies you, but the NWS can see your IP address, as with any internet service.

Alert fetching only occurs after you explicitly opt in via the in-app consent dialog.

## 7. Google Play and Application Updates

WeatherAPP may interact with Google Play services to determine whether an update is available or to open its store listing. Google may process information under its own policies and account settings.

WeatherAPP does not receive your Google account password or payment-card information. Purchases are processed by Google Play under Google's terms and policies.

## 8. User-Initiated External Actions

WeatherAPP may let you open a donation page, open its Google Play listing, create an alarm through a clock application, or create an event through a calendar application.

These actions occur only after you select the relevant option. Receiving websites and applications may process information under their own privacy policies. WeatherAPP does not control those services.

### 8.1 In-App Information Pages

The Privacy, Licenses, About, Roadmap, Changelog, User Manual, and Almanac screens are bundled with the app and make no network request. Up to version 0.9.0 these screens load from weatherapplibre.ca and are kept on the phone for 7 days. The Donate option opens Ko-fi (ko-fi.com) in your web browser, outside the app. WeatherAPP does not add any user data or location information to that link. When Ko-fi opens in your browser, your browser and Ko-fi may process information, such as cookies, under their own policies.

### 8.2 This Website and E-mail

The website weatherapplibre.ca sets no cookies and contains no analytics. It is hosted on GitHub Pages, and GitHub logs the IP addresses of visitors for security purposes, under its own privacy statement.

The film on the front page is hosted by YouTube. Nothing is requested from YouTube until you press play. Then YouTube, a service of Google, receives your IP address and may store information in your browser, under its own privacy policy.

If you write to us, we receive your e-mail address and whatever you include in your message. We use this information only to answer you and to correct the problem you describe, and we delete it on request.

## 9. Advertising and Analytics

WeatherAPP is ad-free. It does not display advertisements, integrate advertising SDKs, use targeted-advertising profiles, sell information to advertisers or data brokers, or include developer-operated behavioural tracking.

WeatherAPP may be supported through direct purchases and voluntary donations.

## 10. Data Sharing, Sale, and Disclosure

WeatherAPP does not sell, rent, or lease user information and does not disclose it to advertising networks, data brokers, or marketing agencies.

WeatherAPP transmits manually entered search terms, selected coordinates, and required request parameters to weather, geocoding, and official alert providers solely to perform functionality requested by the user.

WeatherAPP does not maintain developer-controlled accounts, analytics profiles, or remote location histories. If we receive a legally valid request, we may respond as required by law. Because preferences and forecast caches are stored locally, we generally do not possess that information.

## 11. Data Retention and Deletion

Locally stored data remains until replaced, cleared through Android settings or an available in-app function, or removed when the Application is uninstalled.

Uninstalling normally removes app-specific storage. Starting with version 0.9.0, the data WeatherAPP stores on your device, including your locations, settings, and alert choices, is excluded from Android backups and device-to-device transfers. Backups made by earlier versions may still contain this data and remain subject to your Google and device-manufacturer backup settings.

WeatherAPP has no remote account or server-side user profile requiring a separate deletion request.

## 12. Security

WeatherAPP uses HTTPS when communicating with supported providers. Local information uses standard Android application storage and Android's application sandbox, subject to device and operating-system security.

No electronic storage or network transmission can be guaranteed completely secure. Users are responsible for maintaining device, screen-lock, operating-system, and backup security.

## 13. Android Permissions

WeatherAPP requests only permissions needed for its functionality.

### 13.1 Internet

The INTERNET permission retrieves forecasts, air-quality information, geocoding results, official alerts, and update-related information.

### 13.2 Notifications

On supported Android versions, WeatherAPP may request notification permission when the user enables weather notifications. This permission is optional and can be revoked in Android settings.

### 13.3 Background Updates and Alarms

Android grants several further permissions without asking. WeatherAPP uses them to check whether a network is available, to keep widgets and alerts up to date in the background and after a restart, and to pass an alarm that you request to your clock application. None of them gives access to personal information.

### 13.4 Permissions Not Requested

WeatherAPP does not request Android precise or approximate location, contacts, camera, microphone, or phone-state permissions for normal operation.

Clock and calendar actions use Android system intents after the user chooses the action. The receiving application controls any additional permission or confirmation process.

## 14. Children's Privacy

WeatherAPP is a general-audience weather application and is not designed to solicit personal information from children.

WeatherAPP does not require an account and does not intentionally collect names, contact information, advertising identifiers, or behavioural profiles from children or other users. The limited processing required for manually requested searches and forecasts applies regardless of age.

If you believe a child has provided personal information directly to us outside normal Application operation, contact us below.

## 15. International Processing

Third-party providers may process requests on infrastructure outside your province, territory, state, or country. Privacy laws may differ between jurisdictions. Using WeatherAPP involves transmitting the limited request information described in this Policy.

## 16. Your Choices and Rights

You may use WeatherAPP without Android location permission, choose locations manually, disable notifications, revoke notification permission, clear app cache or storage, uninstall the Application, and decline optional external links, calendar actions, alarm actions, or donation features.

Depending on your jurisdiction, you may have additional rights. Because WeatherAPP does not maintain user accounts or developer-controlled profiles, we may not possess information associated with a particular user.

## 17. Changes to This Privacy Policy

We may update this Policy to reflect changes to WeatherAPP, providers, legal requirements, or privacy practices. The **Last revised** date will be updated when material changes are made. Material changes may also be communicated through the Application or Google Play listing.

## 18. Contact

For privacy questions, support requests, or concerns, contact:

**Email:** adamhainstock@tutamail.com

Please do not send passwords, payment-card details, precise home addresses, or other sensitive information by email.
