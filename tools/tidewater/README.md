# Tidewater asset pipeline

Turns the distance-field rock of `web/coastal-raymarcher.html` into the mesh, baked light and textures that `web/tidewater.html` and the `:tidewater` Android module load. The results are committed in `tidewater/src/main/assets`, so none of this is needed to build either one.

Run in an empty working directory. Needs Node with Playwright, and Python with `bpy` 5.2, numpy, scipy, scikit-image and Pillow. Put the 2K maps of Poly Haven's `rock_face_03`, `rock_boulder_dry`, `rock_face_04` and `coast_sand_03` (diff, nor_gl, arm, disp) in `tex/` as `<name>_diff.jpg`, `_nor.png`, `_arm.jpg`, `_disp.png`. They are CC0.

| Step | Command | Makes |
| --- | --- | --- |
| 0 | `python3 expose.py` | `sea.html`, the old page with its internals reachable |
| 1 | `node export_rock.js`, `node export_sky.js` | `vol.f16`, `sky0..7.f32`, `sky.json` |
| 2 | `python3 mesh.py` | `hi.npz`, 1.16 M triangles with scanned relief |
| 3 | `python3 bake.py .15 96` | `baked.npz`, 174 k triangles with path-traced light for eight sun positions (about 15 minutes on 4 cores) |
| 4 | `python3 pack.py baked.npz <assets>` | `geo.bin`, `geo.json` |
| 5 | `python3 textures.py <assets>` | `c0..3.webp`, `n0..3.jpg` |
| 6 | `python3 build_web.py web/src/tidewater.html <assets> web/tidewater.html` | the web page (edit the template, not the output) |

`build_materials.py <matc> <assets>` compiles the Android materials in `materials/`. `matc` must come from the same Filament version as the app's dependency.
