#!/usr/bin/env python3
"""Draws the bucket, the speaker, the water and the stand-in heads into ../src/main/assets/props. The fighters are in film/.

    g++ -O3 -march=native -ffast-math -std=c++17 render.cpp -o /tmp/render && python3 build.py        needs Pillow and numpy
"""
import os, struct, subprocess, tempfile
from concurrent.futures import ThreadPoolExecutor
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__)); OUT = HERE + '/../src/main/assets/'; WORK = tempfile.mkdtemp()
THREADS = 4


def load(p):
    b = open(p, 'rb').read(); w, h = struct.unpack('ii', b[:8]); os.remove(p)
    return Image.fromarray(np.frombuffer(b[8:], np.uint8).reshape(h, w, 4))


def render(jobs, threads=0):
    """jobs: (key, who, dress, scale). Gives back key -> path."""
    def one(j):
        f = f'{WORK}/{j[0]}.job'; open(f, 'w').write(f'{WORK}/{j[0]} ' + ' '.join(map(str, j[1:])) + '\n'); subprocess.run(['/tmp/render', f], check=True); return j[0]
    with ThreadPoolExecutor(threads or THREADS) as ex: yield from ex.map(one, jobs)


def props():
    os.makedirs(OUT + 'props', exist_ok=True)
    for key, who, dress, s in (('bucket0', 10, 0, 6), ('bucket1', 10, 1, 6), ('speaker', 11, 0, 3), ('water', 12, 0, 2.4), ('head_flag', 20, 0, 6), ('head_bass', 21, 0, 6), ('head_red', 22, 0, 6)):
        for k in render([(key, who, dress, s, 0)]): im = load(f'{WORK}/{k}'); im.crop(im.getbbox()).save(f'{OUT}props/{k}.webp', quality=90, method=6); print(k, flush=True)


if __name__ == '__main__':
    props()
