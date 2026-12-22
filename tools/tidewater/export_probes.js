// Step 7, Android only. Reads two things out of web/tidewater.html: the noise volume (noise.bin, deflated) and what the
// sculpture sees around it for each of the eight baked sun positions (p0..7.webp, square roots, scale in probes.json).
// node export_probes.js <assets dir>
const { chromium } = require('playwright'), fs = require('fs'), path = require('path'), zlib = require('zlib');
(async () => {
  const out = process.argv[2], page = fs.readFileSync(path.join(__dirname, '../../web/tidewater.html'), 'utf8'), a = "requestAnimationFrame(frame); setTimeout(() => load"; if (!page.includes(a)) throw new Error('the page changed');
  const tmp = path.join(process.cwd(), 'probes.html'); fs.writeFileSync(tmp, page.replace(a, "window.X = { gl, cube, noise, K: HEAD_GEO.keys, go(t) { setSun(t); gl.bindVertexArray(emptyVAO); bakeSun(); while (!sharpenSky()); bakeSea(4, 1); render(0, 1e6); } }; setTimeout(() => load"));
  const b = await chromium.launch(), p = await b.newPage({ viewport: { width: 64, height: 64 } }); p.on('pageerror', e => console.log('ERR', e.message)); await p.goto('file://' + tmp); await p.waitForFunction(() => window.X, null, { timeout: 60000 });
  const noise = await p.evaluate(() => { const g = X.gl, f = g.createFramebuffer(), o = new Uint8Array(64 ** 3 * 4); g.bindFramebuffer(g.FRAMEBUFFER, f); for (let z = 0; z < 64; z++) { g.framebufferTextureLayer(g.FRAMEBUFFER, g.COLOR_ATTACHMENT0, X.noise.tex, 0, z); g.readPixels(0, 0, 64, 64, g.RGBA, g.UNSIGNED_BYTE, o.subarray(z * 16384)); } let s = ''; for (let i = 0; i < o.length; i += 32768) s += String.fromCharCode.apply(null, o.subarray(i, i + 32768)); return btoa(s); });
  const raw = Buffer.from(noise, 'base64'); fs.writeFileSync(path.join(out, 'noise.bin'), zlib.deflateRawSync(raw, { level: 9 })); const scale = [];
  for (let k = 0; k < 8; k++) {
    const r = await p.evaluate(k => {
      X.go(X.K[k]); const g = X.gl, f = g.createFramebuffer(), F = []; g.bindFramebuffer(g.FRAMEBUFFER, f); for (let i = 0; i < 6; i++) { const a = new Float32Array(128 * 128 * 4); g.framebufferTexture2D(g.FRAMEBUFFER, g.COLOR_ATTACHMENT0, g.TEXTURE_CUBE_MAP_POSITIVE_X + i, X.cube.tex, 0); g.readPixels(0, 0, 128, 128, g.RGBA, g.FLOAT, a); F.push(a); }
      const at = (x, y, z) => { const X_ = Math.abs(x), Y = Math.abs(y), Z = Math.abs(z); let i, s, t, m; if (X_ >= Y && X_ >= Z) { m = X_; i = x > 0 ? 0 : 1; s = x > 0 ? -z : z; t = -y; } else if (Y >= Z) { m = Y; i = y > 0 ? 2 : 3; s = x; t = y > 0 ? z : -z; } else { m = Z; i = z > 0 ? 4 : 5; s = z > 0 ? x : -x; t = -y; }
        const u = Math.min(127, (s / m * .5 + .5) * 128 | 0), v = Math.min(127, (t / m * .5 + .5) * 128 | 0), o = (v * 128 + u) * 4; return [F[i][o], F[i][o + 1], F[i][o + 2]]; };
      const W = 512, H = 256, o = new Float32Array(W * H * 3); for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) for (let n = 0; n < 9; n++) { const u = ((x + (n % 3 + .5) / 3) / W - .5) * 2 * Math.PI, e = ((y + ((n / 3 | 0) + .5) / 3) / H - .5) * Math.PI, c = at(Math.cos(e) * Math.cos(u), Math.sin(e), Math.cos(e) * Math.sin(u)); for (let j = 0; j < 3; j++) o[(y * W + x) * 3 + j] += Math.min(c[j], 40) / 9; }
      let m = 0; for (const v of o) m = Math.max(m, v); const cv = new OffscreenCanvas(W, H), cx = cv.getContext('2d'), im = cx.createImageData(W, H); for (let i = 0; i < W * H; i++) { for (let j = 0; j < 3; j++) im.data[i * 4 + j] = Math.sqrt(o[i * 3 + j] / m) * 255 + .5; im.data[i * 4 + 3] = 255; } cx.putImageData(im, 0, 0);
      return cv.convertToBlob({ type: 'image/webp', quality: .92 }).then(b => b.arrayBuffer()).then(b => ({ m, err: g.getError(), d: btoa(String.fromCharCode(...new Uint8Array(b))) }));
    }, k); fs.writeFileSync(path.join(out, `p${k}.webp`), Buffer.from(r.d, 'base64')); scale.push(+r.m.toFixed(4)); if (r.err) throw new Error('GL error ' + r.err);
  }
  fs.writeFileSync(path.join(out, 'probes.json'), JSON.stringify(scale)); console.log('noise', raw.length, 'probe scales', scale.join(' ')); await b.close(); fs.unlinkSync(tmp);
})();
