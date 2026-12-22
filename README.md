# General Android Apps

Two Android apps (Kotlin + Jetpack Compose), each its own module.

## Bestiary — a field guide to the strange (`:bestiary`)

25 cosmic entities, real and theoretical, each drawn live and ranked by how sure we are that it exists: **Observed**, **Inferred**, **Theoretical** or **Speculative**.

- **Ray-traced black holes:** Sgr A\*, M87\*, TON 618, Cygnus X-1 and 3C 273 are rendered by tracing light along Schwarzschild geodesics. The lensed accretion disc, its back side bent over the top, the photon ring and Doppler beaming are all computed, not painted. The geodesic integrator is unit-tested against the weak-field deflection formula and the photon-sphere capture radius.
- **Everything else is drawn by hand in code:** pulsars and magnetars with field lines and beams, Betelgeuse's boiling surface, a wormhole showing another galaxy through its throat, a Dyson swarm, a cosmic string, a false-vacuum bubble, Boltzmann brains.
- **Specimen pages:** size, mass and distance; the thing in human terms; what being there would be like; how we know; and a true-scale comparison against something familiar.
- **The scale dive:** one continuous zoom from a person to the observable universe, on a log ruler, with every entity at its true relative size. Pinch, drag, or let it dive on its own.

Screenshots are in `bestiary/screenshots/`. `00_contact_sheet.png` shows every specimen.

## Lumen — a living sky (`:app`)

Paints the real sky above a place. The sun, moon, stars and twilight colours are computed on-device from an offline ephemeris, and you swipe across the sky to travel through the day. It has a day arc, moon phases and 29 cities. Screenshots are in `app/screenshots/`.

## Pocket rasterizer (`web/software-rasterizer.html`)

A real-time 3D software renderer for phone browsers in one HTML file: no WebGL, no libraries, no build step. Every pixel of the floating island is computed in JavaScript and written to a 2D canvas. Drag to orbit, pinch to zoom, double-tap to reset; the bottom sheet switches shading, resolution and the depth view.

## Tidewater grotto (`web/coastal-raymarcher.html`)

A photorealistic coastal scene in one HTML file: raw WebGL2, no libraries, no build step. The rock is baked into a 3D distance field at load; water, caustics, sky, sunlight and the glass and bronze sculpture are then raymarched every frame and rebuilt to full size by a temporal upscaler. Drag to orbit, pinch to zoom, double-tap to reset. The bottom sheet sets time of day, waves, bloom, exposure, focus, resolution and quality; "Take a still" freezes time and refines the picture.

## Build

```
./gradlew :bestiary:assembleDebug          # Bestiary APK
./gradlew :app:assembleDebug               # Lumen APK
./gradlew testDebugUnitTest                # physics/astronomy tests + screenshot tests
./gradlew :bestiary:recordRoborazziDebug   # re-render screenshots (Robolectric)
```

Fonts: Fraunces and Manrope, SIL Open Font License.
