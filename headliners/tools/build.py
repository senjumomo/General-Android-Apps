#!/usr/bin/env python3
"""Renders every pose in ../build/poses (written by the PoseBook test) and packs the sprites into ../src/main/assets.

    ./gradlew :headliners:testDebugUnitTest --tests '*PoseBook*'
    g++ -O3 -march=native -ffast-math -std=c++17 render.cpp -o /tmp/render
    python3 build.py [fighters|stills|props|sheet]        needs Pillow and numpy; about a quarter of an hour in all
"""
import io, os, struct, subprocess, sys, tempfile
from concurrent.futures import ThreadPoolExecutor
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__)); OUT = HERE + '/../src/main/assets/'; WORK = tempfile.mkdtemp()
NAMES = ['flag', 'bass', 'red']; SCALE = 1.4; THREADS = 4; ONLY = os.environ.get('ONLY', '').split()


def load(p):
    b = open(p, 'rb').read(); w, h = struct.unpack('ii', b[:8]); os.remove(p)
    return Image.fromarray(np.frombuffer(b[8:], np.uint8).reshape(h, w, 4))


def render(jobs, threads=0):
    """jobs: (key, who, dress, scale, puff, pose...). Gives back key -> path."""
    def one(j):
        f = f'{WORK}/{j[0]}.job'; open(f, 'w').write(f'{WORK}/{j[0]} ' + ' '.join(map(str, j[1:])) + '\n'); subprocess.run(['/tmp/render', f], check=True); return j[0]
    with ThreadPoolExecutor(threads or THREADS) as ex: yield from ex.map(one, jobs)


def webp(im, q=80):
    b = io.BytesIO(); im.save(b, 'WEBP', quality=q, method=6, alpha_quality=88); return b.getvalue()


def layer(im, left, top, scale):
    """Cropped picture, placed in fight units: x forward and y up of its top left corner."""
    box = im.getchannel('A').point(lambda a: 255 if a > 6 else 0).getbbox()
    if not box: return struct.pack('>ffi', 0, 0, 0)
    d = webp(im.crop(box)); return struct.pack('>ffi', left + box[0] / scale, top - box[1] / scale, len(d)) + d


def fighters():
    """Both outfits come out of one rendering. The work is spread over the processors, packing included."""
    os.makedirs(OUT + 'fighters', exist_ok=True)
    for w, n in enumerate(NAMES):
        poses = [list(map(float, l.split())) for l in open(f'{HERE}/../build/poses/{n}.txt')]
        def one(iv):
            i, v = iv; key = f'{n}_{i}'; list(render([(key, w, 2, SCALE, v[15], *v[:15], v[16])], 1)); l, t = v[0] - 215, v[1] + 215
            return [struct.pack('>17f', *v) + layer(load(f'{WORK}/{key}{d}'), l, t, SCALE) + layer(load(f'{WORK}/{key}{d}.f'), l, t, SCALE) for d in ('', '.b')]
        with ThreadPoolExecutor(THREADS) as ex:
            done = []
            for x in ex.map(one, enumerate(poses)):
                done.append(x)
                if len(done) % 50 == 0: print(n, len(done), 'of', len(poses), flush=True)
        for d in (0, 1):
            body = b''.join(x[d] for x in done); open(f'{OUT}fighters/{n}{d}.pak', 'wb').write(struct.pack('>if', len(poses), SCALE) + body); print(n, d, len(poses), len(body) // 1024, 'KB', flush=True)


def sheet():
    """Quick look at the key poses, heads on: build/sheets/keys_*.png. PoseBook's keys test writes the poses."""
    import math
    for w, n in enumerate(NAMES):
        L = [l.split() for l in open(f'{HERE}/../build/poses/keys_{n}.txt')]; L = [(a[0], list(map(float, a[1:]))) for a in L if not ONLY or a[0] in ONLY]
        p = f'{OUT}heads/{n}.webp'; head = Image.open(p if os.path.exists(p) else f'{OUT}props/head_{n}.webp').convert('RGBA'); tall = [71, 73, 69][w]; head = head.resize((round(tall * head.width / head.height), tall))
        cols = 9; im = Image.new('RGBA', (cols * 260, (len(L) + cols - 1) // cols * 350), (57, 65, 90, 255)); from PIL import ImageDraw; dr = ImageDraw.Draw(im)
        for i, (key, (name, v)) in enumerate(zip(render([(f'k{n}_{i}', w, 0, 1, 0, *v[:15], v[16]) for i, (_, v) in enumerate(L)]), L)):
            x, y = i % cols * 260 + 115, i // cols * 350 + 335; body, front = load(f'{WORK}/{key}'), load(f'{WORK}/{key}.f'); tile = Image.new('RGBA', im.size); at = (round(x + v[0] - 215), round(y - v[1] - 215))
            t = math.radians(v[2]); q = math.radians(v[14]); a = math.radians(v[2] * .45 + v[3] * .8); hx, hy = 6 * math.cos(t) + 102 * math.sin(t), 6 * math.sin(t) - 102 * math.cos(t); hx, hy = hx + 3 * math.cos(a) + 31 * math.sin(a), hy + 3 * math.sin(a) - 31 * math.cos(a)
            hx, hy = hx * math.cos(q) - hy * math.sin(q), hx * math.sin(q) + hy * math.cos(q); h = head.rotate(-math.degrees(a + q), Image.BICUBIC, expand=True)
            tile.paste(body, at); im.alpha_composite(tile); im.alpha_composite(h, (round(x + v[0] + hx - h.width / 2), max(0, round(y - v[1] + hy - h.height / 2)))); tile = Image.new('RGBA', im.size); tile.paste(front, at); im.alpha_composite(tile)
            dr.line((i % cols * 260, y, i % cols * 260 + 250, y), (120, 130, 160)); dr.text((i % cols * 260 + 6, y - 330), name, (255, 255, 255))
        im.convert('RGB').save(f'{HERE}/../build/sheets/keys_{n}.png'); print(n)


def stills():
    """The guard pose, large, for the menus."""
    os.makedirs(OUT + 'fighters', exist_ok=True); jobs = []
    for w, n in enumerate(NAMES):
        v = list(map(float, open(f'{HERE}/../build/poses/keys_{n}.txt').readline().split()[1:]))
        jobs += [(f'still_{n}{d}', w, d, 3.4, 0, *v[:15], v[16]) for d in (0, 1)]
    for key, j in zip(render(jobs), jobs):
        v = [*j[5:20], 0, j[20]]; l, t = v[0] - 215, v[1] + 215
        open(f'{OUT}fighters/{key}.pak', 'wb').write(struct.pack('>if17f', 1, 3.4, *v) + layer(load(f'{WORK}/{key}'), l, t, 3.4) + layer(load(f'{WORK}/{key}.f'), l, t, 3.4)); print(key, flush=True)


def props():
    os.makedirs(OUT + 'props', exist_ok=True)
    for key, who, dress, s in (('bucket0', 10, 0, 6), ('bucket1', 10, 1, 6), ('speaker', 11, 0, 3), ('water', 12, 0, 2.4), ('head_flag', 20, 0, 6), ('head_bass', 21, 0, 6), ('head_red', 22, 0, 6)):
        for k in render([(key, who, dress, s, 0)]): im = load(f'{WORK}/{k}'); im.crop(im.getbbox()).save(f'{OUT}props/{k}.webp', quality=90, method=6); print(k, flush=True)


if __name__ == '__main__':
    for what in sys.argv[1:] or ['props', 'stills', 'fighters']: globals()[what]()
