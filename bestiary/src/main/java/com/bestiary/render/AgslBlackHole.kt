package com.bestiary.render

/**
 * GPU portrait of a Schwarzschild black hole (M = 1, horizon r = 2).
 *
 * Each pixel traces its own light ray backwards with the orbit equation u'' = 3u² − u
 * (u = 1/r, integrated in the orbital angle φ by RK4). Along the way it collects light
 * from every crossing of the accretion disc's plane: the direct image, the image of the
 * disc's far side bent over the top, and the thinner rings of light that loop the hole.
 * Rays that escape pick up the lensed sky; rays that fall in see black (or, for a
 * wormhole, the sky of the other side).
 */
internal const val AGSL_BLACK_HOLE = """
uniform float2 origin;
uniform float pxPerM;
uniform float time;
uniform float dp;
uniform float bgOn;
uniform float2 incl;
uniform float2 disk;
uniform float3 hot;
uniform float3 warm;
uniform float3 cool;
uniform float spin;
uniform float hasDisk;
uniform float cluster;
uniform float wormhole;
uniform float jet;
uniform float3 jetColor;
uniform float fade;
// A star behind the hole (x, y in units of M, and its size; size 0 for none).
uniform float3 companion;
""" + AGSL_LIB + """
const float H = 0.08;
const float U0 = 0.001;
const float BCRIT = 5.196152;

float3 palette(float v) {
    if (v < 0.35) return mix(cool, warm, v / 0.35);
    if (v < 0.8) return mix(warm, hot, (v - 0.35) / 0.45);
    return mix(hot, float3(1.0), clamp((v - 0.8) / 0.9, 0.0, 1.0));
}

// Gas in the disc at radius r and orbital angle ang: turbulence plus fine rings.
float gas(float r, float ang, float seed) {
    float2 c = float2(cos(ang), sin(ang)) * r;
    float lr = log(r);
    float n = fbm2(c * 0.55 + seed);
    float rings = 0.5 + 0.5 * sin(lr * 46.0 + n * 7.0 + seed);
    float fil = fbm2(c * 1.6 - seed);
    return 0.12 + 0.62 * n * n * 1.6 + 0.5 * rings * fil;
}

float4 discSample(float r, float ph, float cosA, float sinA) {
    float sI = incl.x;
    float cI = incl.y;
    float sp = sin(ph);
    float p0 = sp * cosA;
    float p1 = sp * sinA;
    float p2 = cos(ph);
    float psi = atan(p1 * cI - p2 * sI, p0);
    // Doppler beaming and gravitational redshift.
    float beta = min(0.62, sqrt(1.0 / (r - 2.0)));
    float towards = -sI * p0;
    float gam = 1.0 / sqrt(1.0 - beta * beta);
    float g = sqrt(max(1.0 - 3.0 / r, 0.0)) / (gam * (1.0 - beta * towards));
    float boost = pow(g, 3.0);
    // Keplerian shear: inner gas laps outer gas. Two staggered phases keep it from winding up forever.
    float om = spin * pow(r, -1.5);
    float P = 10.0;
    float f1 = fract(time / P);
    float f2 = fract(time / P + 0.5);
    float w1 = 1.0 - abs(2.0 * f1 - 1.0);
    float gs = gas(r, psi - om * (f1 - 0.5) * P - time * 0.05, 0.0) * w1
             + gas(r, psi - om * (f2 - 0.5) * P - time * 0.05, 7.3) * (1.0 - w1);
    float rin = disk.x;
    float rout = disk.y;
    float em = pow(rin / r, 1.7) * smoothstep(rin * 0.97, rin * 1.2, r) * (1.0 - smoothstep(rout * 0.5, rout, r));
    float v = em * gs * boost * 2.4;
    float3 col = palette(v * 0.9) * v * 2.6;
    float a = clamp(v * 2.5, 0.0, 0.97);
    return float4(col, a);
}

float3 skyAt(float2 s) {
    // bgOn 0.5: a patch of stars only, added over the scene (the scale dive), so the hole has
    // something to bend even when it has no disc.
    if (bgOn < 0.25) return float3(0.0);
    float2 sp = s * pxPerM;
    float3 c = bgOn > 0.75 ? backdrop(sp + float2(1733.0, 911.0), dp) : starfield(sp + float2(1733.0, 911.0), dp) * 1.4;
    // In the dive, a faint haze of distant light too, so even a hole with nothing near it shows its shadow.
    if (bgOn < 0.75) c += float3(0.03, 0.035, 0.065) * (0.5 + fbm2(sp / (90.0 * dp)));
    if (cluster > 0.5) {
        float rs = length(s);
        float dens = 0.9 * exp(-rs / 26.0) + 0.2;
        c += starLayer(sp, 8.0 * dp, 5.0, 0.55 * dp, 1.0 - 0.6 * dens) * 1.3;
        c += starLayer(sp + 3.0, 13.0 * dp, 6.0, 0.75 * dp, 1.0 - 0.55 * dens) * 1.5;
        c += float3(1.0, 0.82, 0.6) * 0.3 * exp(-rs / 18.0) * dens;
    }
    if (companion.z > 0.0) {
        float dc = length(s - companion.xy) / companion.z;
        c += float3(1.0, 0.72, 0.45) * (step(dc, 1.0) * 2.5 + exp(-max(dc - 1.0, 0.0) * 1.2) * 0.5);
    }
    return c;
}

// Through a wormhole's throat: another sky, with a galaxy in it.
float3 otherSide(float b, float2 dir) {
    float f = clamp(b / BCRIT, 0.0, 0.995);
    float qq = 2.6 * f / (1.04 - f);
    float2 s = qq * dir;
    float3 c = starfield(s * 55.0 * dp + float2(311.0, 157.0), dp) * 1.4 + float3(0.02, 0.025, 0.06);
    c += nebula(s * 40.0 * dp, dp) * 2.0;
    float2 g = float2(s.x - 2.6, (s.y + 0.8) / 0.5);
    float rg = length(g);
    float ag = atan(g.y, g.x);
    float arm = pow(0.5 + 0.5 * cos(2.0 * (ag - 2.2 * log(rg + 0.1)) + time * 0.03), 3.0);
    c += float3(1.0, 0.85, 0.62) * exp(-rg * rg * 2.0) * 1.6 + float3(0.6, 0.75, 1.0) * exp(-rg * 0.8) * arm * 0.7;
    c += float3(0.55, 0.85, 1.0) * pow(f, 16.0) * 0.9;
    return c;
}

// Trace one ray at image-plane point q (in units of M). Returns light and coverage.
float4 shadeRay(float2 q) {
    float b = max(length(q), 0.0001);
    float cosA = q.x / b;
    float sinA = q.y / b;
    float phiC = atan(-incl.y, sinA * incl.x);
    if (phiC <= 0.0) phiC += PI;
    float u = U0;
    float w = sqrt(max(1.0 / (b * b) - u * u * (1.0 - 2.0 * u), 0.0));
    float phi = asin(min(1.0, b * U0));
    float3 acc = float3(0.0);
    float trans = 1.0;
    float state = 0.0;
    float phiEnd = 0.0;
    for (int j = 0; j < 4; j++) {
        for (int i = 0; i < 90; i++) {
            float k1u = w;
            float k1w = 3.0 * u * u - u;
            float u2 = u + 0.5 * H * k1u;
            float w2 = w + 0.5 * H * k1w;
            float k2u = w2;
            float k2w = 3.0 * u2 * u2 - u2;
            float u3 = u + 0.5 * H * k2u;
            float w3 = w + 0.5 * H * k2w;
            float k3u = w3;
            float k3w = 3.0 * u3 * u3 - u3;
            float u4 = u + H * k3u;
            float w4 = w + H * k3w;
            float k4u = w4;
            float k4w = 3.0 * u4 * u4 - u4;
            float nu = u + H / 6.0 * (k1u + 2.0 * k2u + 2.0 * k3u + k4u);
            float nw = w + H / 6.0 * (k1w + 2.0 * k2w + 2.0 * k3w + k4w);
            if (hasDisk > 0.5 && phi + H >= phiC) {
                float uc = mix(u, nu, (phiC - phi) / H);
                if (uc > 0.0 && trans > 0.01) {
                    float r = 1.0 / uc;
                    if (r >= disk.x && r <= disk.y) {
                        float4 d = discSample(r, phiC, cosA, sinA);
                        acc += trans * d.rgb;
                        trans *= 1.0 - d.a;
                    }
                }
                phiC += PI;
            }
            if (nu >= 0.5) { state = 1.0; break; }
            if (nu <= 0.0) { state = 2.0; phiEnd = phi + H * u / (u - nu); break; }
            u = nu;
            w = nw;
            phi += H;
        }
        if (state > 0.5) break;
    }
    if (state > 1.5) {
        float qq = b - 16.0 * (phiEnd - PI);
        float3 sky = skyAt(qq * float2(cosA, sinA));
        return float4(acc + trans * sky, 1.0 - trans + trans * step(0.75, bgOn));
    }
    if (wormhole > 0.5) return float4(acc + trans * otherSide(b, float2(cosA, sinA)), 1.0);
    return float4(acc, 1.0);
}

half4 main(float2 p) {
    float px = 1.0 / pxPerM;
    float2 q = (p - origin) * px;
    q.y = -q.y;
    float b = length(q);
    float4 o;
    // The photon ring is thinner than a pixel: average four rays there.
    if (abs(b - BCRIT) < 0.7 + 3.0 * px) {
        o = float4(0.0);
        for (int s = 0; s < 4; s++) {
            float fs = float(s);
            float2 off = float2(mod(fs, 2.0) - 0.5, floor(fs / 2.0) - 0.5) * 0.5 * px;
            o += shadeRay(q + off);
        }
        o *= 0.25;
    } else {
        o = shadeRay(q);
    }
    float3 c = o.rgb;
    float a = o.a;
    if (jet > 0.5) {
        float ay = abs(q.y);
        float width = (jet > 1.5 ? 0.16 : 0.32) + 0.045 * ay;
        float knots = 0.45 + 0.55 * fbm2(float2(ay * 0.3 - time * 1.4, q.y > 0.0 ? 0.0 : 9.0));
        float side = q.y > 0.0 ? 1.0 : 0.35;
        float j = exp(-pow(q.x / width, 2.0)) * smoothstep(2.5, 6.5, ay) * exp(-ay / 30.0) * knots * side;
        float sheath = exp(-pow(q.x / (width * 3.0), 2.0)) * smoothstep(2.5, 8.0, ay) * exp(-ay / 22.0) * side * 0.18;
        float3 jc = jetColor * (j * 1.6 + sheath) + float3(1.0) * j * j * 0.6;
        c += jc;
        a = max(a, clamp(maxc(jc), 0.0, 1.0));
    }
    if (fade > 0.0) {
        float v = 1.0 - smoothstep(0.6 * fade, 0.98 * fade, b);
        c *= v;
        a *= v;
    }
    c = tonemap(c * 1.1);
    // Dither only where something is drawn, so a transparent edge stays clean.
    c += (hash12(p + fract(time * 7.0) * 61.0) - 0.5) / 255.0 * a;
    return half4(c, a);
}
"""
internal const val AGSL_BLACK_HOLE_FOR_TEST = AGSL_BLACK_HOLE
