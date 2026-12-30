#!/usr/bin/env python3
"""Paints the three stages and the crowds into ../src/main/assets/stages: light, haze and lens blur rather than line work. Needs numpy, Pillow and OpenCV."""
import os, sys, numpy as np, cv2
from PIL import Image
OUT = os.path.dirname(os.path.abspath(__file__)) + '/../src/main/assets/stages/'; W, H = 2300, 644
Y, X = np.mgrid[0:H, 0:W].astype(np.float32); R = np.random.default_rng(7)
def col(h): return np.array([int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)], np.float32) ** 2.2
def blur(a, s): return cv2.GaussianBlur(a, (0, 0), s) if s > 0 else a
def noise(w, h, f, seed, oct=5, aspect=1.):
    r = np.random.default_rng(seed); o = np.zeros((h, w), np.float32); a = .5
    for i in range(oct):
        g = r.random((max(2, int(h / f * 2 ** i * aspect) + 3), max(2, int(w / f * 2 ** i) + 3)), np.float32); o += a * cv2.resize(g, (w, h), interpolation=cv2.INTER_CUBIC); a *= .5
    return (o - o.min()) / (o.max() - o.min())
def grad(stops):
    t = Y[:, 0] / H; return np.stack([np.interp(t, [s[0] for s in stops], [col(s[1])[k] for s in stops]) for k in range(3)], -1)[:, None, :].repeat(W, 1).astype(np.float32)
def mask(draw, s=0):
    m = np.zeros((H * 2, W * 2), np.uint8); draw(m); return blur(cv2.resize(m, (W, H), interpolation=cv2.INTER_AREA).astype(np.float32) / 255, s)
def P(*p): return np.array([[int(x * 2), int(y * 2)] for x, y in p], np.int32)
def line(m, a, b, w, v=255): cv2.line(m, tuple(P(a)[0]), tuple(P(b)[0]), v, max(1, int(w * 2)), cv2.LINE_AA)
def over(img, m, c, k=1.): return img * (1 - m[..., None] * k) + c * m[..., None] * k
def lamp(img, x, y, r, c, k=1.): img += (np.exp(-((X - x) ** 2 + (Y - y) ** 2) / (r * r)) * k)[..., None] * c
def bloom(img, amount=.5):
    b = np.maximum(img - .75, 0); return img + sum(blur(b, s) * w for s, w in ((5, .5), (16, .45), (48, .4), (120, .35))) * amount
def bokeh(img, x, y, r, c, k):
    d = np.hypot(X - x, Y - y); img += (np.clip(r - d, 0, 1.6) / 1.6 * (.62 + .38 * np.clip(d / r, 0, 1) ** 3) * k)[..., None] * c
def finish(img, name, expose=1., grain=.004):
    img = np.maximum(img, 0) * expose; img = img * (2.51 * img + .03) / (img * (2.43 * img + .59) + .14); img = np.clip(img, 0, 1) ** (1 / 2.2)
    img = np.clip(img + R.normal(0, grain, (img.shape[0], img.shape[1], 1)), 0, 1); os.makedirs(OUT, exist_ok=True); Image.fromarray((img * 255).astype(np.uint8)).save(OUT + name + '.webp', quality=88, method=6); print(name, flush=True)
def truss(m, a, b, w, t=3.4):
    a, b = np.array(a, float), np.array(b, float); d = np.linalg.norm(b - a); u = (b - a) / d; n = np.array([-u[1], u[0]]) * w / 2
    for s in (-1, 1): line(m, a + n * s, b + n * s, t)
    k = 0; s = 1
    while k * w < d - 2: p, q = a + u * k * w, a + u * min(d, (k + 1) * w); line(m, p + n * s, q - n * s, t * .6); line(m, q + n, q - n, t * .55); k += 1; s = -s
def beams(img, x, y, ang, spread, c, k, reach=700):
    dx, dy = X - x, Y - y; a = np.arctan2(dx, dy) - np.radians(ang); r = np.hypot(dx, dy); f = np.exp(-(a / np.radians(spread)) ** 2) * np.exp(-r / reach) * (dy > -4) * k; return img + (f * (.6 + .7 * haze))[..., None] * c

haze = noise(W, H, 420, 3, 6, 1.6)
def main():
    img = grad([(0, '0a0d16'), (.45, '1b2233'), (.8, '39445c'), (1, '4a566e')]); white = col('dfe9ff')
    lamp(img, 640, 300, 420, col('b9cdf5'), .9); lamp(img, 1560, 330, 360, col('8fa9e8'), .55); img += (haze ** 2)[..., None] * col('8ea3cf') * .35
    for i in range(8): # The leaning columns of light.
        x = 610 + i * 142; top = 36 + (i % 3) * 16; m = mask(lambda q: truss(q, (x - 26, top), (x + 58, top + 400), 26), 1.1); img = over(img, m, col('10141f'), .92)
        tube = mask(lambda q: line(q, (x + 4, top + 4), (x + 86, top + 396), 9), 1.4); img += tube[..., None] * white * 2.6
        for k in range(6): lamp(img, x + 8 + k * 15.5, top + 26 + k * 72, 12, white, 3.4); 
        img = beams(img, x + 40, top + 180, 12 - i * 3.4, 5, white, .34)
    for x in (372, 1960): img = over(img, mask(lambda q: truss(q, (x, -20), (x, 650), 74, 6), .9), col('07090f'), .97)
    img = over(img, mask(lambda q: truss(q, (0, 26), (2300, 26), 46, 5), .9), col('07090f'), .97)
    for x in (196, 2132): # Hanging speaker lines.
        for k in range(8):
            t = np.radians((k - 3) * 3); m = mask(lambda q: cv2.fillPoly(q, [P(*[(x + dx * np.cos(t) - dy * np.sin(t), 64 + k * 41 + dx * np.sin(t) + dy * np.cos(t)) for dx, dy in ((-66, 0), (66, 0), (62, 37), (-62, 37))])], 255), .8); img = over(img, m, col('0b0e16')); img += (blur(m, 1) * np.exp(-((Y - 68 - k * 41) / 3.) ** 2))[..., None] * col('5a6c94') * .8
    hexa = [(1760, 110), (1856, 164), (1856, 380), (1760, 434), (1664, 380), (1664, 164)]
    scr = mask(lambda q: cv2.fillPoly(q, [P(*hexa)], 255), 1); led = (.55 + .45 * np.sin(X * .02 + 3 * haze * 6) * np.cos(Y * .017 + haze * 9)); img = over(img, scr, (col('8f7bd8') * led[..., None] + col('e8ddff') * (led[..., None] ** 4) * 1.6) * (.8 + .2 * ((X % 5 < 3.4) & (Y % 5 < 3.4)))[..., None])
    rim = mask(lambda q: cv2.polylines(q, [P(*hexa)], True, 255, 14, cv2.LINE_AA), 1); img += rim[..., None] * white * 4.
    for i in range(16): x = 90 + i * 142; lamp(img, x, 52, 9, white, 5); img = beams(img, x, 52, np.sin(i * 2.1) * 24, 2.6, col('b8ccff') if i % 3 else col('ffe0b0'), .55)
    img = blur(img, 1.5); img = bloom(img, .34); img = img * (.62 + .38 * np.clip((H - Y) / 340, 0, 1))[..., None] + (np.clip((Y - 380) / 260, 0, 1) * (.35 + .65 * haze))[..., None] * col('6f80a8') * .42
    finish(img, 'main', .33)
def sunset():
    img = grad([(0, '2c2a55'), (.28, '6b4478'), (.5, 'c4605c'), (.68, 'f59a4c'), (.85, 'ffc878'), (1, 'ffd796')]); c = noise(W, H, 620, 21, 7, 5.); d = noise(W, H, 260, 5, 6, 7.)
    cl = np.clip((c * .65 + d * .35 - .47) * 4, 0, 1) * np.clip((420 - Y) / 220, 0, 1); lit = np.clip(1 - np.hypot((X - 1420) / 1100, (Y - 450) / 520), 0, 1); img = over(img, cl, col('ff9a6a') * (1.2 + 1.6 * lit[..., None]) * (.4 + .9 * d[..., None]) + col('4a3563') * .5 * (1 - lit[..., None]), .78)
    lamp(img, 1420, 436, 330, col('ffcf7a'), 1.5); lamp(img, 1420, 436, 46, col('fff2cf'), 26)
    prof = np.interp(X[0], [0, 190, 320, 385, 520, 700, 940, 1015, 1090, 1230, 1330, 1440, 1640, 2000, 2300], [470, 408, 312, 297, 299, 293, 296, 320, 402, 452, 424, 470, 502, 512, 520]); rough = noise(W, H, 90, 8, 6)[0] * 16 - 8 + noise(W, H, 14, 9, 3)[0] * 4; top = prof + rough
    m = np.clip(Y - top[None], 0, 1); ridge = noise(W, H, 120, 31, 6, .28); ridge = np.clip((ridge - cv2.GaussianBlur(np.roll(ridge, 7, 1), (0, 0), 3)) * 5 + .5, 0, 1); rock = col('3b2a4d') * (.55 + 1. * ridge[..., None]) + col('d9705a') * (np.clip(ridge - .62, 0, 1) * 1.3)[..., None]
    fog = np.clip((Y - 330) / 230, 0, 1)[..., None]; img = over(img, blur(m, .8), rock * (1 - .72 * fog) + col('e08a5c') * .75 * fog)
    hill = 545 + noise(W, H, 300, 12, 4)[0] * 26 - 13; img = over(img, blur(np.clip((Y - hill[None]) / 2, 0, 1), .8), col('2b1d33') * (1 - .3 * haze[..., None]) + col('a3593f') * .12)
    trees = np.zeros((H, W), np.float32)
    for i in range(260): x, r = R.random() * W, 5 + R.random() * 13; y = hill[int(x)] - r * .3; cv2.circle(trees, (int(x), int(y)), int(r), 1, -1, cv2.LINE_AA)
    img = over(img, blur(trees * np.clip(noise(W, H, 9, 44, 2) * 3 - .5, 0, 1), 1), col('22172b'))
    for i in range(18): # Tents with somebody's lamp on inside.
        x = 40 + i * 131 + R.random() * 40; h = 44 + R.random() * 34; b = 590; c1 = col(['b04a3c', 'c9983a', '2f7f73', 'c9bfae'][i % 4]); m = mask(lambda q: cv2.fillPoly(q, [P((x - 62, b), (x - 6, b - h), (x + 4, b - h), (x + 66, b))], 255), .9); g = np.clip(1 - np.hypot((X - x) / 60, (Y - b) / h), 0, 1); img = over(img, m, c1 * (.22 + 1.3 * g[..., None] * (i % 2)) + col('ffb060') * (g[..., None] ** 2) * .8 * (i % 2) + col('ff9a60') * .1)
    for x in (120, 760, 1330, 2180): img = over(img, mask(lambda q: truss(q, (x, 180), (x, 640), 18, 3.4), .9), col('150e1c')); [lamp(img, x + dx, 186, 9, col('ffe2a8'), 6) for dx in (-16, 0, 16)]
    img = over(img, mask(lambda q: [line(q, (1830, 330), (1830 + s * 92, 640), 9) for s in (-1, 1)], .8), col('0a0710')); img = blur(img, 1.2); img = bloom(img, .4); finish(img, 'sunset', .5)
def late():
    img = grad([(0, '04060f'), (.4, '0d1230'), (.75, '2a2048'), (1, '43305a')]); lamp(img, 1150, 640, 900, col('5a3a78'), .5)
    for layer, (dark, lo, hi, s) in enumerate((('0c1024', 240, 430, 2.4), ('080a18', 170, 330, 1.6))):
        x = -20.
        while x < W:
            w = 70 + R.random() * 120; h = lo + R.random() * (hi - lo); t = 612 - h; m = np.zeros((H, W), np.float32); cv2.rectangle(m, (int(x), int(t)), (int(x + w), H), 1, -1); img = over(img, blur(m, s * .5), col(dark) * (1 + .8 * np.clip((Y - t) / h, 0, 1)[..., None]) + col('4a3a78') * .05); win = np.zeros((H, W, 3), np.float32); yy = t + 14
            while yy < 590:
                xx = x + 9
                while xx < x + w - 12:
                    if R.random() < .34: win[int(yy):int(yy) + 9, max(0, int(xx)):max(0, int(xx) + 6)] = col(['ffd08a', 'ffb867', 'a9d4ff', 'fff0cf'][R.integers(4)]) * (.5 + 2.2 * R.random() ** 2)
                    xx += 13
                yy += 18
            img += blur(win, s) * 1.2; x += w + 4
    for i in range(70): bokeh(img, R.random() * W, 430 + R.random() * 150, 6 + R.random() * 13, col(['ff9a4a', 'ff5a5a', '58d0ff', 'ffd98a', 'a77bff'][R.integers(5)]), .22 + R.random() * .5)
    for i, x in enumerate((230, 820, 1410, 1990)): # Food trucks, open late.
        c1 = col(['6e1f1c', '16494a', '7c4c16', '2f2c60'][i]); body = mask(lambda q: cv2.fillPoly(q, [P((x - 170, 404), (x - 158, 392), (x + 150, 392), (x + 168, 420), (x + 172, 590), (x - 170, 590))], 255), 1.); shade = .3 + .9 * np.clip((Y - 392) / 40, 0, 1) * np.exp(-np.clip(Y - 450, 0, 999) / 130); img = over(img, body, c1 * shade[..., None]); img += (body * np.exp(-((Y - 397) / 4) ** 2))[..., None] * col('9aa8d8') * .5
        hatch = mask(lambda q: cv2.rectangle(q, tuple(P((x - 118, 446))[0]), tuple(P((x + 78, 528))[0]), 255, -1), 1.2); inner = col('ffcf86') * (1.5 + 2. * np.exp(-((Y - 450) / 26) ** 2))[..., None] * (.55 + .45 * noise(W, H, 40, 60 + i, 3))[..., None]; img = over(img, hatch, inner)
        for px in (-70, 30): img = over(img, mask(lambda q: (cv2.circle(q, tuple(P((x + px, 480))[0]), 24, 255, -1), cv2.ellipse(q, tuple(P((x + px, 532))[0]), (50, 76), 0, 180, 360, 255, -1)), 1.6) * hatch, col('1a1016'))
        for k in range(9): m = mask(lambda q: cv2.fillPoly(q, [P((x - 128 + k * 24, 432), (x - 104 + k * 24, 432), (x - 108 + k * 24, 462), (x - 132 + k * 24, 462))], 255), .9); img = over(img, m, (col('d8d0c0') if k % 2 else c1) * .75)
        lamp(img, x - 20, 500, 150, col('ffb45a'), .5); img += (mask(lambda q: line(q, (x - 110, 418), (x + 70, 418), 5), 1.2))[..., None] * col(['ff5a7a', '5affd8', 'ffd05a', '9a8aff'][i]) * 5
        for k in (-104, 104): img = over(img, mask(lambda q: cv2.circle(q, tuple(P((x + k, 594))[0]), 52, 255, -1), 1.), col('07070b'))
    img = blur(img, 1.1); img = bloom(img, .55); finish(img, 'late', .6)
def ground():
    """One tile of each floor, looked at from straight above; the game lays them in perspective."""
    S = 1024; yy, xx = np.mgrid[0:S, 0:S].astype(np.float32)
    def tile(f, seed, o=6):
        r = np.random.default_rng(seed); out = np.zeros((S, S), np.float32); a = .5
        for i in range(o):
            n = max(2, round(S / f * 2 ** i))
            if n > S // 2: break
            g = np.pad(r.random((n, n), np.float32), 3, 'wrap'); q = S // n * 0 + S / n; big = cv2.resize(g, None, fx=np.ceil(q), fy=np.ceil(q), interpolation=cv2.INTER_CUBIC); k = int(np.ceil(q)); big = big[3 * k:3 * k + n * k, 3 * k:3 * k + n * k]; out += a * cv2.resize(big, (S, S), interpolation=cv2.INTER_AREA); a *= .5
        return (out - out.min()) / (out.max() - out.min())
    def slabs(n): g = S / n; return np.minimum(np.minimum(xx % g, g - xx % g), np.minimum(yy % g, g - yy % g))
    a, b, s = tile(300, 1), tile(30, 2, 5), slabs(4)
    main_ = (col('2b3040') * (.5 + .8 * a[..., None]) * (.75 + .5 * b[..., None])) * (.25 + .75 * np.clip(s / 3.5, 0, 1))[..., None] + (np.exp(-((s - 6) / 2.4) ** 2) * .25)[..., None] * col('7f92bd')
    e = tile(80, 3); g = tile(9, 12, 3); dirt = col('7a5238') * (.7 + .35 * a[..., None]) * (.55 + .9 * b[..., None]) * (.6 + .8 * g[..., None]) + (np.clip(e - .6, 0, 1) * 1.6 * g)[..., None] * col('6b6432') * .5
    w = np.clip((tile(260, 9) - .5) * 6, 0, 1); road = col('1c1f30') * (.55 + .6 * b[..., None]) * (1 - .55 * w[..., None]) + (w ** 2)[..., None] * col('3c3c5e') * .22
    for n, i in (('main_floor', main_), ('sunset_floor', dirt), ('late_floor', road)): finish(i, n, 1.05, .01)
def rgba(rgb, a, name, q=88):
    rgb = np.clip(np.maximum(rgb, 0), 0, 1) ** (1 / 2.2); os.makedirs(os.path.dirname(OUT + name), exist_ok=True)
    Image.fromarray((np.clip(np.dstack([rgb, a]), 0, 1) * 255).astype(np.uint8)).save(OUT + name + '.webp', quality=q, method=6, exact=True); print(name, flush=True)
def crowds():
    """Backs of heads against the light: three rows a stage, soft with distance, each strip meeting its own other end."""
    CW, CH, Z = 1400, 230, 2
    mess = noise(CW, CH, 22, 77, 4); looks = dict(main=('0b0d15', 'c4d4ff', '46557c'), sunset=('180c18', 'ffb070', '7a3f4c'), late=('08081a', 'c58cff', '3a2f66'))
    for name, (dark, rim, air) in looks.items():
        for row in range(3):
            r = np.random.default_rng(row * 11 + len(name)); z = .82 + row * .17; lay = np.zeros((CH, CW, 4), np.float32); people = []; x = 0.
            while x < CW: people.append((x, r.random())); x += (31 + r.random() * 17) * z
            for depth in (0, 1):
                for n, (px, q) in enumerate(people):
                    if n % 2 != depth: continue
                    y = 112 - row * 5 + depth * 9 + q * 16; k = 15.5 * z; m = np.zeros((CH * Z, CW * Z), np.uint8); phone = np.zeros_like(m); pose = int(r.integers(9)); hair = r.random(); lean = r.normal(0, 4)
                    def E(cx, cy, a, b, rot=0):
                        for o in (-CW, 0, CW): cv2.ellipse(m, (int((cx + o) * Z), int(cy * Z)), (int(a * Z), int(b * Z)), rot, 0, 360, 255, -1, cv2.LINE_AA)
                    def limb(p, q2, w):
                        for o in (-CW, 0, CW): cv2.line(m, (int((p[0] + o) * Z), int(p[1] * Z)), (int((q2[0] + o) * Z), int(q2[1] * Z)), 255, int(w * Z), cv2.LINE_AA)
                    E(px + lean, y, k * .86, k * 1.12); E(px + lean, y - k * .22, k * (1.02 + hair * .16), k * (1. + hair * .12)); limb((px + lean, y + k * .8), (px, y + k * 1.9), k * 1.25)
                    for j in range(5): b = r.random() * 3.1 + 3.1; E(px + lean + np.cos(b) * k * .72, y - k * .3 + np.sin(b) * k * .85, k * .34, k * .3)
                    if hair > .72: E(px + lean, y + k * .7, k * 1.02, k * 1.5)
                    E(px, y + k * 2.75, k * 2.15, k * 1.4); E(px, y + k * 2.1, k * 1.15, k * .9); E(px, y + k * 5.4, k * 1.8, k * 3.4)
                    def arm(s, up, out): e = (px + s * k * (1.9 + out), y + k * (.9 - up * .5)); h = (px + s * k * (1.5 + out * 1.6), y - k * (1.3 + up * 1.9)); limb((px + s * k * 1.6, y + k * 2.4), e, k * .78); limb(e, h, k * .6); E(h[0], h[1] - k * .25, k * .42, k * .5); return h
                    if pose in (0, 1): arm(1 if pose else -1, .4 + r.random() * .7, r.random() * .5)
                    elif pose == 2: arm(1, .5 + r.random() * .5, .2); arm(-1, .5 + r.random() * .5, .2)
                    elif pose == 3:
                        h = arm(1, .35, -.5)
                        for o in (-CW, 0, CW): cv2.rectangle(phone, (int((h[0] + o - k * .38) * Z), int((h[1] - k * 1.5) * Z)), (int((h[0] + o + k * .38) * Z), int((h[1] - k * .2) * Z)), 255, -1)
                    a = cv2.resize(m, (CW, CH), interpolation=cv2.INTER_AREA).astype(np.float32) / 255; p = cv2.resize(phone, (CW, CH), interpolation=cv2.INTER_AREA).astype(np.float32) / 255
                    wrap = lambda im, s: cv2.GaussianBlur(np.concatenate([im[:, -40:], im, im[:, :40]], 1), (0, 0), s)[:, 40:-40]
                    edge = np.clip(wrap(a, .6) - np.roll(wrap(a, .9), 3, 0), 0, 1) * (.45 + 1.1 * mess) + .06 * np.clip(a - np.roll(wrap(a, 6), 9, 0), 0, 1); yy = np.arange(CH, dtype=np.float32)[:, None]; low = np.exp(-np.clip(yy - 90, 0, 999) / 62)
                    c = col(dark) * (1.1 + q) + col(air) * (.2 - row * .07) * low[..., None] + (edge * low * (.75 + .5 * q))[..., None] * col(rim) * 1.1
                    c = c * (1 - p[..., None]) + col('dbe9ff') * 1.1 * p[..., None]; al = np.maximum(a, p); lay[..., :3] = lay[..., :3] * (1 - al[..., None]) + c * al[..., None]; lay[..., 3] = 1 - (1 - lay[..., 3]) * (1 - al)
            s = (2.2, 1.3, 1.9)[row]; f = np.concatenate([lay[:, -40:], lay, lay[:, :40]], 1); f = np.pad(f, ((0, 30), (0, 0), (0, 0)), 'edge'); f = cv2.GaussianBlur(f, (0, 0), s)[:CH, 40:-40]
            rgba(f[..., :3] / np.maximum(f[..., 3:], 1e-3), f[..., 3], f'{name}_crowd{row}', 82)
def fx():
    """White on clear, tinted by the game: what sparks, smoke, fire and impacts are made from."""
    def grid(w, h): yy, xx = np.mgrid[0:h, 0:w].astype(np.float32); return (xx - w / 2 + .5) / (w / 2), (yy - h / 2 + .5) / (h / 2)
    def put(a, n, c=None): rgba(np.ones(a.shape + (3,), np.float32) if c is None else c, np.clip(a, 0, 1), '../fx/' + n, 90)
    x, y = grid(256, 256); d = np.hypot(x, y); t = np.arctan2(y, x); n1, n2 = noise(256, 256, 90, 5, 6), noise(256, 256, 60, 6, 6); fade_ = np.clip(1 - d, 0, 1)
    put(np.clip((n1 * 1.5 - .25) * fade_ ** .8 * 1.5, 0, 1) * np.clip((1 - d) * 3, 0, 1), 'smoke')
    put(np.clip(np.exp(-((d - .8) / .035) ** 2) + .55 * np.exp(-np.clip(.8 - d, 0, 9) / .12) * (d < .8) * .7, 0, 1) * (.75 + .5 * n2) * np.clip((1 - d) * 9, 0, 1), 'ring')
    r = np.random.default_rng(4); rays = sum((.4 + r.random()) * np.exp(-((((t - a + np.pi) % (2 * np.pi)) - np.pi) / (.018 + r.random() * .05)) ** 2) * np.exp(-d / (.16 + r.random() * .28)) for a in r.random(26) * 2 * np.pi)
    put(np.clip(np.exp(-(d / .075) ** 2) * 1.3 + rays * .95 + .2 * np.exp(-d / .14), 0, 1) * np.clip((1 - d) * 4, 0, 1), 'hit')
    put(np.clip(np.exp(-np.abs(y) / .035) * np.exp(-np.abs(x) / .3) + np.exp(-(d / .1) ** 2), 0, 1) * np.clip((1 - np.abs(x)) * 4, 0, 1), 'flare')
    x2, y2 = grid(256, 64); put(np.exp(-(y2 / .34) ** 2) * np.clip((x2 + 1) / 2, 0, 1) ** 2 * np.clip((1 - x2) * 14, 0, 1), 'streak')
    x3, y3 = grid(128, 256); w = noise(128, 256, 70, 8, 5); w2 = noise(128, 256, 40, 9, 5); q = (y3 + 1) / 2; body = .62 * np.sqrt(np.clip(q, 0, 1)) * (1 - .55 * np.clip(q - .75, 0, 1) * 4); xx = x3 + (w - .5) * .9 * (1 - q); f = np.clip((body - np.abs(xx)) * 5 * (.5 + w2), 0, 1) * np.clip((1 - q) * 6, 0, 1) * np.clip(q * 5, 0, 1); put(f, 'flame')
    x4, y4 = grid(256, 512); q = (y4 + 1) / 2; s = .06 + .52 * q; put(np.exp(-(x4 / s) ** 2) * (1 - q) ** 1.1 * np.clip((1 - np.abs(x4)) * 5, 0, 1) * .9, 'beam')
    h = noise(1024, 256, 360, 12, 6, 1.7); m = np.clip(np.arange(1024) / 200, 0, 1)[None]; h = h * m + np.roll(h, 512, 1) * (1 - m); yy = np.arange(256)[:, None] / 255.; put(np.clip(h * 1.6 - .5, 0, 1) * np.sin(yy * np.pi) ** 1.3 * np.sin((np.arange(1024)[None] + .5) / 1024 * np.pi) ** 2, 'haze')
    drop = np.clip((1 - np.hypot(x, y)) * 8, 0, 1); c = np.stack([.18 + .5 * (np.clip(y, 0, 1)) ** 2, .42 + .4 * np.clip(y, 0, 1) ** 2, .62 + .3 * np.clip(y, 0, 1)], -1) + (np.exp(-(np.hypot(x + .35, y + .4) / .2) ** 2) * 1.4)[..., None]; put(cv2.resize(drop * (.55 + .45 * d), (64, 64), interpolation=cv2.INTER_AREA), 'drop', cv2.resize(c.astype(np.float32), (64, 64), interpolation=cv2.INTER_AREA))
def cloth():
    h, w = 80, 320; yy, xx = np.mgrid[0:h, 0:w].astype(np.float32); t = (yy - 5) / (h - 10) * 4; c = np.zeros((h, w, 3), np.float32)
    for i, k in enumerate(('e0a21c', '12703e', 'e9e4d8', '1a3782')): c[(t >= i) & (t < i + 1)] = col(k)
    weave = 1 + .1 * np.sin(yy * 2.1) * np.sin(xx * 2.1) + (noise(w, h, 40, 5, 4) - .5) * .35; a = np.clip(np.minimum(yy - 3, h - 4 - yy) / 2, 0, 1); rgba(c * weave[..., None], a, '../fx/cloth')
def wheel():
    S = 840; m = np.zeros((S, S), np.uint8); c = S // 2; q = lambda a, r: (int(c + np.cos(a) * r), int(c + np.sin(a) * r))
    for r, w in ((376, 9), (352, 4), (190, 4)): cv2.circle(m, (c, c), r, 255, w, cv2.LINE_AA)
    for i in range(16): a = i * np.pi / 8; cv2.line(m, (c, c), q(a, 376), 255, 5, cv2.LINE_AA); cv2.line(m, q(a, 190), q(a + np.pi / 8, 352), 255, 2, cv2.LINE_AA); cv2.line(m, q(a + np.pi / 8, 190), q(a, 352), 255, 2, cv2.LINE_AA)
    for i in range(16): cv2.circle(m, q(i * np.pi / 8, 388), 17, 255, -1, cv2.LINE_AA)
    cv2.circle(m, (c, c), 26, 255, -1, cv2.LINE_AA); a = cv2.GaussianBlur(m.astype(np.float32) / 255, (0, 0), 1.4); g = np.zeros((S, S, 3), np.float32) + col('1c1226')
    l = np.zeros((S, S), np.float32)
    for i in range(48): cv2.circle(l, q(i * np.pi / 24, 376), 4, 1, -1, cv2.LINE_AA)
    glow = np.clip(l * 1.2 + cv2.GaussianBlur(l, (0, 0), 7) * 2.2, 0, 1); al = 1 - (1 - a) * (1 - glow); rgb = (g * (a * (1 - glow))[..., None] + col('ffdba0') * 1.3 * glow[..., None]) / np.maximum(al, 1e-3)[..., None]; rgba(cv2.resize(rgb, (420, 420), interpolation=cv2.INTER_AREA), cv2.resize(al, (420, 420), interpolation=cv2.INTER_AREA), 'wheel')
if __name__ == '__main__':
    for f in sys.argv[1:] or ['main', 'sunset', 'late', 'ground', 'crowds', 'fx', 'cloth', 'wheel']: globals()[f]()
