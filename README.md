# Lumen — a living sky

An Android app (Kotlin + Jetpack Compose) that paints the real sky above a place: the sun, moon, stars and twilight colours are computed on-device from an offline ephemeris. Swipe across the sky to travel through the day.

- **Sky:** gradient, sun bloom, moon phase, wheeling stars, drifting clouds and mountain ridges, all driven by the sun's actual altitude.
- **Day arc:** the sun's path over 24 hours above a ribbon of that day's sky colours; drag to scrub.
- **Moon:** phase, illumination, rise/set, next full/new moon, and the next 30 nights.
- **Places:** 29 cities with live sky swatches, or your own location (coarse permission).

Screenshots are in `app/screenshots/`.

## Build

```
./gradlew :app:assembleDebug          # APK
./gradlew :app:testDebugUnitTest      # astronomy tests
./gradlew :app:recordRoborazziDebug   # re-render screenshots (Robolectric)
```

Fonts: Fraunces and Manrope, SIL Open Font License.
