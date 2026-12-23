# General Android Apps

Three Android apps (Kotlin + Jetpack Compose), each its own module.

## Blackfile — a reader for the SCP Wiki (`:blackfile`)

An unofficial, searchable database of about 10,000 SCP files, with their pictures.

- **Cards:** every file opens as a card that can be read at a glance: a picture, a sentence or two, and up to three plain lines such as what triggers it and whether it can be stopped. Swipe sideways for the next one. The home screen is a deck of them, in a new order each day.
- **More when you want it:** each card leads to how it's contained, its incidents and logs, its connected files and the full article.
- **Where the words come from:** the cards for the 1,000 top-rated files were written for this app (`blackfile/src/main/assets/briefs.txt`). The rest are put together from the file's tags and the opening words of its article.
- **Catalogue:** downloaded once (about 8 MB) and refreshed weekly. Search by number, name, tag or author; filter by class, series or files with pictures; sort by rating, date or name.
- **Files:** each article is laid out natively, with pictures, captions, tables, tabs, collapsible sections and tappable footnotes. Links to other files open in the app.
- **Connections:** which files mention which, as a list and as a map you can move through. Links to the previous and next file in a series are not counted. Files with none show others with similar tags.
- **Pictures:** full-screen viewer with swipe and pinch zoom. Files that have no picture get a symbol for the kind of thing they are, on contour lines generated from their number, in their class colour.
- **Offline:** opened files are kept, and whole series can be downloaded as text.
- **Reading:** dark and paper themes, text size, saved files, random files. Seven picks a day on the home screen, and a clearance level that rises as you open files. Files the wiki tags as adult are hidden unless turned on in settings.

No wiki articles or pictures are stored in this repository; the app reads them from the [SCP Data API](https://scp-data.tedivm.com/) and the [SCP Wiki](https://scp-wiki.wikidot.com/), where they are shared under CC BY-SA 3.0. The 1,000 short summaries in `briefs.txt` are original wording that describes those articles, and are offered under the same licence. Every file shows its author, credits and a link to the original. The screenshots in `blackfile/screenshots/` use made-up sample files.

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

Fonts: Fraunces, Manrope, Barlow, Big Shoulders, IBM Plex Serif and IBM Plex Mono, SIL Open Font License.
