# How the fighters are filmed

Each fighter is a sculpted human with modelled clothes, moved by motion capture. The cloth is simulated and every picture is path traced, then cropped and packed for the game.

| File | What it does |
| --- | --- |
| `hl.py`, `wear.py`, `cast.py` | the bodies, clothes, light and camera |
| `bvh.py`, `motion.py`, `book.py` | cut recordings into moves, one frame for each sixtieth of a second. The lengths match `Moves.kt` |
| `drape.py` | the cloth |
| `film.py` | draws the pictures |
| `pack.py` | writes `src/main/assets/fighters/*.pak` |

## Running it

1. Python with `bpy numba scipy pillow`, and a folder for the downloads, named in `$FILM`.
2. In it, `mpfb2/` cloned from github.com/makehumancommunity/mpfb2, also installed as a Blender extension, and `bvh/` with the clips named in `book.py`, from the Carnegie Mellon motion capture database.
3. `python rest.py`, once.
4. `THREADS=1 python film.py flag,bass,red all pictures`, started once for each processor. They share the work, and a run that was cut short carries on when the `.lock` folders of unfinished moves are removed. It takes a couple of hours on four processors.
5. `PX=3.4 ONLY=0 python film.py flag,bass,red idle still`, for the menus.
6. `python pack.py pictures` and `python pack.py still`.
7. `python hair.py folder` draws the golden hair of Z Mode, which is cropped to 176,96–796,640, halved and kept as `props/gold_*.webp`.

`FRACT=.3,.6 SPP=6` before `film.py` draws just two rough pictures of each move, for a look over.

## Sources

- Body shapes: MakeHuman, through MPFB (CC0).
- Motion: the CMU Graphics Lab Motion Capture Database, mocap.cs.cmu.edu, which was created with funding from NSF EIA-0196217. Free to use in products; the recordings themselves may not be resold.
