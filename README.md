# General Android Apps

Three Android apps (Kotlin + Jetpack Compose), each its own module.

## Blackfile — a reader for the SCP Wiki (`:blackfile`)

An unofficial, searchable database of about 10,000 SCP files, with their pictures.

- **Catalogue:** downloaded once (about 8 MB) and refreshed weekly. Search by number, name, tag or author; filter by class, series or files with pictures; sort by rating, date or name.
- **Files:** each article is laid out natively, with pictures, captions, tables, tabs, collapsible sections and tappable footnotes. Links to other files open in the app.
- **Quick facts:** description, containment, reading time and header details are lifted out of each article and shown first. Oddly formatted files go straight to the full text.
- **Connections:** which files mention which, as a list and as a map you can move through. Links to the previous and next file in a series are not counted. Files with none show others with similar tags.
- **Pictures:** full-screen viewer with swipe and pinch zoom. Files that have no picture get a contour plate generated from their number, in their class colour.
- **Offline:** opened files are kept, and whole series can be downloaded as text.
- **Reading:** dark and paper themes, text size, saved files, file of the day, random file. Files the wiki tags as adult are hidden unless turned on in settings.

No wiki content is stored in this repository; the app reads it from the [SCP Data API](https://scp-data.tedivm.com/) and the [SCP Wiki](https://scp-wiki.wikidot.com/), where it is shared under CC BY-SA 3.0. Every file shows its author, credits and a link to the original. The screenshots in `blackfile/screenshots/` use made-up sample files.

## Bestiary — a field guide to the strange (`:bestiary`)

25 cosmic entities, real and theoretical, each drawn live and ranked by how sure we are that it exists: **Observed**, **Inferred**, **Theoretical** or **Speculative**.

- **Ray-traced black holes:** Sgr A\*, M87\*, TON 618, Cygnus X-1 and 3C 273 are rendered by tracing light along Schwarzschild geodesics. The lensed accretion disc, its back side bent over the top, the photon ring and Doppler beaming are all computed, not painted. The geodesic integrator is unit-tested against the weak-field deflection formula and the photon-sphere capture radius.
- **Everything else is drawn by hand in code:** pulsars and magnetars with field lines and beams, Betelgeuse's boiling surface, a wormhole showing another galaxy through its throat, a Dyson swarm, a cosmic string, a false-vacuum bubble, Boltzmann brains.
- **Specimen pages:** size, mass and distance; the thing in human terms; what being there would be like; how we know; and a true-scale comparison against something familiar.
- **The scale dive:** one continuous zoom from a person to the observable universe, on a log ruler, with every entity at its true relative size. Pinch, drag, or let it dive on its own.

Screenshots are in `bestiary/screenshots/`. `00_contact_sheet.png` shows every specimen.

## Lumen — a living sky (`:app`)

Paints the real sky above a place. The sun, moon, stars and twilight colours are computed on-device from an offline ephemeris, and you swipe across the sky to travel through the day. It has a day arc, moon phases and 29 cities. Screenshots are in `app/screenshots/`.

## Build

```
./gradlew :blackfile:assembleDebug         # Blackfile APK
./gradlew :bestiary:assembleDebug          # Bestiary APK
./gradlew :app:assembleDebug               # Lumen APK
./gradlew testDebugUnitTest                # physics/astronomy tests + screenshot tests
./gradlew :bestiary:recordRoborazziDebug   # re-render screenshots (Robolectric)
```

`BLACKFILE_DATA=<folder>` and `BLACKFILE_LIVE=1` also run Blackfile's readers over real API files and the live sites.

Fonts: Fraunces, Manrope, Barlow, IBM Plex Serif and IBM Plex Mono, SIL Open Font License.
