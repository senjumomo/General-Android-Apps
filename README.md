# General Android Apps

Two Android apps (Kotlin + Jetpack Compose) and two games, each its own module.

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

- **Survive:** gather, craft, cook, and keep a light burning. Light holds the tide back; outside it you soak, then drown. Every fifth night is a king tide.
- **Nerve:** dark, fog, caves and bosses wear it down; warm fires, good meals, sleep and the Dead Lamp restore it. When it runs low, tide wraiths come for you.
- **Win:** mend the Dead Lamp in seven repairs to bring the sea home. Two of them need something only a boss carries.
- **Craft:** 61 recipes made by hand, at a tinker's bench, in a kiln or in a chowder pot. A few are only learned from logbook pages.
- **Explore:** a new seabed each game, with old camps, buried chests, a whale fall and trench caves.
- **Seasons:** calm, fog, salt winds, red bloom and deep cold, four days each. Food spoils unless you dry, salt or cook it.
- **Creatures:** ten kinds and two bosses, each with its own habits. Boatbacks defend their herd, and pinchers and eels hunt smaller things.
- **People:** five characters, one of them without a helmet. Three are unlocked through the journal, which carries over between games.
- **Either way up:** plays in landscape or portrait, each with its own layout, and can be turned over mid-game. Settings can hold it one way.
- **Handling:** stick or tap-to-walk, one button for whatever is closest, a quick step to dodge blows, pinned recipes, a map, left-handed layout, and a gentle mode where falling is not the end. The game saves itself, and saves from older versions still open.
- **Living ink:** fires throw long, flickering shadows, outlines shiver as if redrawn by hand, and the dark is cross-hatching that closes in as the light goes. Creatures walk on jointed legs and open their jaws before they bite, firelight catches the near side of things, the ground ripples under the tide with foam at the edge of your light, dark shapes slide past close to the camera, and when Nerve runs low the page bends and ink bleeds in. No shaders, so it runs on every supported phone; it can be turned off in Settings.
- **Made in code:** all art is drawn at run time with a scratchy, cross-hatched pen in muted sepia, and all sound and music is synthesised. No Compose and no runtime dependencies: `game/` is plain Kotlin rules, `ui/` draws them on a `View`.

Screenshots are in `longebb/screenshots/` and are redrawn by the tests.

## Headliners — a festival fighting game (`:headliners`)

Three fighters, three stages, best of three rounds.

- **Fighters:** Flagman (kickboxer), Bassline (heavyweight) and Red Bucket (showman), each with a stance, walk, guard and set of blows of their own, three specials and a super. They can be renamed in the game.
- **Modes:** a four-fight arcade run, versus the computer at three levels, two players on one phone, and training.
- **Fighting:** three-hit chains that run on into specials and supers, launchers, sweeps, overheads, throws, dashes, and high and low blocking. Touch, controller or keyboard.
- **Z Mode:** a switch in the settings, off by default. It adds a KI button: ki blasts, a Kamehameha (forward), Instant Transmission (back), powering up to golden hair (hold down), and a second super each on down: Spirit Bomb, Final Flash and Special Beam Cannon. Two beams that meet are settled by whoever taps faster. Switched off, nothing else in the game changes.
- **Bodies:** sculpted humans in simulated clothes, moved by motion capture and path traced ahead of time in Blender, some 1,100 pictures per fighter. Every move is its own recording, one frame for each tick, so what is shown is always what was filmed. How to film them again is in `headliners/tools/film/README.md`, with the sources (MakeHuman, CMU motion capture).
- **Faces:** if `headliners/src/main/assets/heads/{flag,bass,red}.webp` exist they are used as the fighters' heads, unaltered. They come from a real photograph, so they are not in the repository; plain modelled heads are used without them.
- **Stages, crowds and effects:** painted by `headliners/tools/stages.py`, the props by `headliners/tools/build.py`; light, haze, people and cloth move at run time.
- **Made in code:** `game/` is plain Kotlin rules in fixed ticks, `ui/` puts it on a `View`, and all sound and music is synthesised. No runtime dependencies.

After changing how long a move lasts in `Moves.kt`, film it again: a test fails if a recording and its move differ in length.

Screenshots are in `headliners/screenshots/`, with the modelled heads, and are redrawn by the tests.

## Build

```
./gradlew :bestiary:assembleDebug          # Bestiary APK
./gradlew :app:assembleDebug               # Lumen APK
./gradlew :longebb:assembleRelease          # The Long Ebb APK
./gradlew :headliners:assembleRelease       # Headliners APK
./gradlew testDebugUnitTest                # physics/astronomy tests + screenshot tests
./gradlew :bestiary:recordRoborazziDebug   # re-render screenshots (Robolectric)
```

Fonts: Fraunces, Manrope, IM Fell DW Pica, Anton and Barlow Condensed, SIL Open Font License.
