# General Android Apps

Two Android apps (Kotlin + Jetpack Compose) and a game, each its own module.

## Bestiary — a field guide to the strange (`:bestiary`)

25 cosmic entities, real and theoretical, each drawn live and ranked by how sure we are that it exists: **Observed**, **Inferred**, **Theoretical** or **Speculative**.

- **Ray-traced black holes:** Sgr A\*, M87\*, TON 618, Cygnus X-1 and 3C 273 are rendered by tracing light along Schwarzschild geodesics. The lensed accretion disc, its back side bent over the top, the photon ring and Doppler beaming are all computed, not painted. The geodesic integrator is unit-tested against the weak-field deflection formula and the photon-sphere capture radius.
- **Everything else is drawn by hand in code:** pulsars and magnetars with field lines and beams, Betelgeuse's boiling surface, a wormhole showing another galaxy through its throat, a Dyson swarm, a cosmic string, a false-vacuum bubble, Boltzmann brains.
- **Specimen pages:** size, mass and distance; the thing in human terms; what being there would be like; how we know; and a true-scale comparison against something familiar.
- **The scale dive:** one continuous zoom from a person to the observable universe, on a log ruler, with every entity at its true relative size. Pinch, drag, or let it dive on its own.

Screenshots are in `bestiary/screenshots/`. `00_contact_sheet.png` shows every specimen.

## Lumen — a living sky (`:app`)

Paints the real sky above a place. The sun, moon, stars and twilight colours are computed on-device from an offline ephemeris, and you swipe across the sky to travel through the day. It has a day arc, moon phases and 29 cities. Screenshots are in `app/screenshots/`.

## The Long Ebb — survival on a dry seabed (`:longebb`)

The sea walked out and never came back. You are a small lamplighter in a copper diving bell, living on the bare seabed by day and hiding from the ghost tide that returns each night.

- **Survive:** gather driftwood, shells and eelgrass, craft tools, cook, and keep a driftfire burning. Light holds the tide back; outside it you soak, then drown. Every fifth night is a king tide.
- **Win:** mend the Dead Lamp in three stages to bring the sea home.
- **A new seabed each game:** five kinds of ground, five creatures, 22 items. The game saves itself; dying ends the save.
- **Made in code:** all art is drawn at run time with a scratchy, cross-hatched pen in muted sepia, and all sound and music is synthesised. No Compose and no runtime dependencies: `game/` is plain Kotlin rules, `ui/` draws them on a `View`.

Screenshots are in `longebb/screenshots/` and are redrawn by the tests.

## Build

```
./gradlew :bestiary:assembleDebug          # Bestiary APK
./gradlew :app:assembleDebug               # Lumen APK
./gradlew :longebb:assembleRelease          # The Long Ebb APK
./gradlew testDebugUnitTest                # physics/astronomy tests + screenshot tests
./gradlew :bestiary:recordRoborazziDebug   # re-render screenshots (Robolectric)
```

Fonts: Fraunces, Manrope and IM Fell DW Pica, SIL Open Font License.
