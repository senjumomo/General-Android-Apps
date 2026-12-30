#!/usr/bin/env python3
"""Renders every pose in ../build/poses (written by the PoseBook test) and packs the sprites into ../src/main/assets.

    ./gradlew :headliners:testDebugUnitTest --tests '*PoseBook*'
    g++ -O3 -march=native -ffast-math -std=c++17 render.cpp -o /tmp/render
    python3 build.py [fighters|stills|props]        needs Pillow and numpy; about a quarter of an hour in all
"""
import io, os, struct, subprocess, sys, tempfile
from concurrent.futures import ThreadPoolExecutor
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__)); OUT = HERE + '/../src/main/assets/'; WORK = tempfile.mkdtemp()
NAMES = ['flag', 'bass', 'red']; SCALE = 1.4; THREADS = 3


def load(p):
    b = open(p, 'rb').read(); w, h = struct.unpack('ii', b[:8]); os.remove(p)
    return Image.fromarray(np.frombuffer(b[8:], np.uint8).reshape(h, w, 4))


def render(jobs):
    """jobs: (key, who, dress, scale, puff, pose...). Gives back key -> path."""
    def one(j):
        f = f'{WORK}/{j[0]}.job'; open(f, 'w').write(f'{WORK}/{j[0]} ' + ' '.join(map(str, j[1:])) + '\n'); subprocess.run(['/tmp/render', f], check=True); return j[0]
    with ThreadPoolExecutor(THREADS) as ex: yield from ex.map(one, jobs)


def webp(im, q=86):
    b = io.BytesIO(); im.save(b, 'WEBP', quality=q, method=6, alpha_quality=92); return b.getvalue()


def layer(im, left, top, scale):
    """Cropped picture, placed in fight units: x forward and y up of its top left corner."""
    box = im.getchannel('A').point(lambda a: 255 if a > 6 else 0).getbbox()
    if not box: return struct.pack('>ffi', 0, 0, 0)
    d = webp(im.crop(box)); return struct.pack('>ffi', left + box[0] / scale, top - box[1] / scale, len(d)) + d


def fighters():
    os.makedirs(OUT + 'fighters', exist_ok=True)
    for dress in (0, 1):
        for w, n in enumerate(NAMES):
            poses = [list(map(float, l.split())) for l in open(f'{HERE}/../build/poses/{n}.txt')]; body = b''
            for key, v in zip(render([(f'{n}{dress}_{i}', w, dress, SCALE, v[15], *v[:15]) for i, v in enumerate(poses)]), poses):
                l, t = v[0] - 215, v[1] + 215
                body += struct.pack('>16f', *v) + layer(load(f'{WORK}/{key}'), l, t, SCALE) + layer(load(f'{WORK}/{key}.f'), l, t, SCALE)
            open(f'{OUT}fighters/{n}{dress}.pak', 'wb').write(struct.pack('>if', len(poses), SCALE) + body); print(n, dress, len(poses), len(body) // 1024, 'KB', flush=True)


def stills():
    """The guard pose, large, for the menus."""
    os.makedirs(OUT + 'fighters', exist_ok=True); jobs = []
    for w, n in enumerate(NAMES):
        v = list(map(float, open(f'{HERE}/../build/poses/{n}.txt').read().split('\n')[POSE_GUARD[w]].split()))
        jobs += [(f'still_{n}{d}', w, d, 3.4, 0, *v[:15]) for d in (0, 1)]
    for key, j in zip(render(jobs), jobs):
        v = j[5:]; l, t = v[0] - 215, v[1] + 215
        open(f'{OUT}fighters/{key}.pak', 'wb').write(struct.pack('>if16f', 1, 3.4, *v, 0) + layer(load(f'{WORK}/{key}'), l, t, 3.4) + layer(load(f'{WORK}/{key}.f'), l, t, 3.4)); print(key, flush=True)


def props():
    os.makedirs(OUT + 'props', exist_ok=True)
    for key, who, dress, s in (('bucket0', 10, 0, 6), ('bucket1', 10, 1, 6), ('speaker', 11, 0, 3), ('water', 12, 0, 2.4), ('head_flag', 20, 0, 6), ('head_bass', 21, 0, 6), ('head_red', 22, 0, 6)):
        for k in render([(key, who, dress, s, 0)]): im = load(f'{WORK}/{k}'); im.crop(im.getbbox()).save(f'{OUT}props/{k}.webp', quality=90, method=6); print(k, flush=True)


if __name__ == '__main__':
    # The line of the pose book that holds each fighter's guard, found by its feet and hands.
    GUARD = [(36, -44), (44, -52), (-26, -48)]; POSE_GUARD = []
    for w, n in enumerate(NAMES):
        L = [list(map(float, l.split())) for l in open(f'{HERE}/../build/poses/{n}.txt')]; POSE_GUARD.append(min(range(len(L)), key=lambda i: abs(L[i][4] - GUARD[w][0]) + abs(L[i][8] - GUARD[w][1]) + abs(L[i][14]) + abs(L[i][2] - [7, 5, 12][w])))
    for what in sys.argv[1:] or ['props', 'stills', 'fighters']: globals()[what]()
