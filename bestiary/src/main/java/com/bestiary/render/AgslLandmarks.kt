package com.bestiary.render

import androidx.compose.ui.graphics.Color
import com.bestiary.model.Art

/*
 * GPU portraits of the familiar things that line the scale dive, from a proton to the observable
 * universe. Same contract as the specimens (see AgslBodies.kt): body(p, P) returns light over
 * transparency, with P in units of the thing's half-size (its radius, or half its height or length).
 */

private const val LANDMARK_LIB = """
float3 keyLight() { return normalize(float3(-0.55, 0.45, 0.70)); }

float sdSeg(float2 p, float2 a, float2 b) {
    float2 pa = p - a;
    float2 ba = b - a;
    float h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
    return length(pa - ba * h);
}

float smin(float a, float b, float k) {
    float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
    return mix(b, a, h) - k * h * (1.0 - h);
}

// Approximate distance to an ellipse with semi-axes ab.
float sdEllipse(float2 p, float2 ab) {
    float k0 = length(p / ab);
    float k1 = length(p / (ab * ab));
    return k0 * (k0 - 1.0) / max(k1, 0.00001);
}

// A rounded surface for a flat silhouette: from a distance field's value d (negative inside)
// and gradient g, a normal that is edge-on at the outline and faces us [thick] inside it.
float3 silNormal(float d, float2 g, float thick) {
    float t = clamp(-d / thick, 0.0, 1.0);
    float k = 1.0 - t;
    return normalize(float3(g * k, sqrt(max(1.0 - k * k, 0.0)) + 0.001));
}

// Nearest feature point of a fixed 3D cell grid: its offset from x (xyz) and distance (w).
float4 cell3(float3 x) {
    float3 i = floor(x);
    float3 f = fract(x);
    float d = 8.0;
    float3 best = float3(0.0);
    for (int k = 0; k < 3; k++) {
        for (int j = 0; j < 3; j++) {
            for (int l = 0; l < 3; l++) {
                float3 g = float3(float(l) - 1.0, float(j) - 1.0, float(k) - 1.0);
                float3 r = g + hash33(i + g) - f;
                float dd = dot(r, r);
                if (dd < d) { d = dd; best = r; }
            }
        }
    }
    return float4(best, sqrt(d));
}

// Distances to the nearest and second-nearest points of a fixed 2D cell grid.
float2 worley2(float2 x) {
    float2 i = floor(x);
    float2 f = fract(x);
    float d1 = 8.0;
    float d2 = 8.0;
    for (int j = 0; j < 3; j++) {
        for (int l = 0; l < 3; l++) {
            float2 g = float2(float(l) - 1.0, float(j) - 1.0);
            float2 r = g + hash22(i + g) - f;
            float dd = length(r);
            if (dd < d1) { d2 = d1; d1 = dd; } else if (dd < d2) { d2 = dd; }
        }
    }
    return float2(d1, d2);
}

// A spiral galaxy in its own plane, the disc's edge at radius 1.
float3 spiralGalaxy(float2 G, float seed) {
    float r = length(G);
    float ang = atan(G.y, G.x) - time * 0.02 / (r + 0.25);
    float lr = log(r + 0.02);
    float wave = 2.0 * (ang - 2.7 * lr) + seed;
    float arms = pow(0.5 + 0.5 * cos(wave), 3.0);
    float clump = fbm2(G * 9.0 + seed);
    float disc = exp(-r * 3.0) * (1.0 - smoothstep(0.72, 1.05, r));
    float2 B = rot2(G, -0.5 - time * 0.01);
    float bar = exp(-(B.x * B.x / 0.03 + B.y * B.y / 0.002));
    float bulge = exp(-r * r * 70.0) * 3.0 + exp(-r * 10.0) * 0.5 + bar * 0.9;
    float3 c = float3(0.55, 0.7, 1.0) * arms * disc * (0.5 + 1.3 * clump) * 1.5;
    c += float3(1.0, 0.83, 0.62) * (bulge + disc * 0.3);
    // Pink star-forming knots strung along the arms.
    c += float3(1.0, 0.35, 0.55) * pow(noise2(G * 42.0 + seed * 3.0), 9.0) * arms * disc * 9.0;
    // Dust lanes trail just inside each arm.
    float dust = pow(0.5 + 0.5 * cos(wave - 0.6), 6.0) * smoothstep(0.06, 0.22, r) * (1.0 - smoothstep(0.8, 1.0, r));
    c *= 1.0 - 0.8 * clamp(dust * (0.6 + 0.7 * fbm2(G * 15.0)), 0.0, 1.0);
    return c;
}

float3 ellipticalGalaxy(float2 G) {
    float r = length(G);
    return float3(1.0, 0.86, 0.7) * (exp(-r * r * 40.0) * 1.6 + exp(-r * 6.0) * 0.35);
}
"""

private const val PROTON = """
float2 quark(float i) {
    float a = time * 0.7 + i * 2.0944 + 0.5 * sin(time * 1.3 + i * 2.0);
    float r = 0.4 + 0.12 * sin(time * 1.7 + i * 4.0);
    return float2(cos(a), sin(a)) * r;
}

float3 quarkGlow(float2 P, float2 q, float3 col) {
    float d = length(P - q);
    return col * (exp(-d * d / 0.006) * 2.5 + exp(-d * 9.0) * 0.45) + float3(1.0) * exp(-d * d / 0.0012) * 1.5;
}

float4 body(float2 p, float2 P) {
    float rr = length(P);
    float3 c = float3(0.0);
    // The sea: gluons and short-lived quark pairs, thinning out with no sharp edge.
    float3 q = float3(P * 2.4, time * 0.3);
    float n = fbm3(q);
    float3 sea = mix(float3(1.0, 0.3, 0.4), float3(0.35, 0.55, 1.0), smoothstep(0.3, 0.7, noise3(q * 1.3 + 5.0)));
    sea = mix(sea, float3(0.35, 1.0, 0.55), smoothstep(0.55, 0.85, noise3(q * 1.1 - 3.0)));
    c += sea * exp(-rr * rr * 2.0) * (0.1 + 1.1 * n * n);
    // Three valence quarks, red, green and blue, bound by flux tubes of colour field.
    float2 qa = quark(0.0);
    float2 qb = quark(1.0);
    float2 qc = quark(2.0);
    float tube = exp(-pow(sdSeg(P, qa, qb) / 0.045, 2.0)) + exp(-pow(sdSeg(P, qb, qc) / 0.045, 2.0)) + exp(-pow(sdSeg(P, qc, qa) / 0.045, 2.0));
    c += float3(1.0, 0.92, 0.85) * tube * 0.5 * (0.7 + 0.3 * noise2(P * 9.0 + time * 3.0));
    c += quarkGlow(P, qa, float3(1.0, 0.25, 0.3)) + quarkGlow(P, qb, float3(0.3, 1.0, 0.45)) + quarkGlow(P, qc, float3(0.35, 0.5, 1.0));
    return float4(c, clamp(maxc(c) * 1.3, 0.0, 1.0));
}
"""

private const val NUCLEUS = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float3 L = keyLight();
    float best = -10.0;
    float3 col = float3(0.0);
    float cov = 0.0;
    float cell = 0.2;
    // Protons and neutrons packed into a ball, two staggered layers deep.
    for (int layer = 0; layer < 2; layer++) {
        float fl = float(layer);
        float2 off = float2(0.5, 0.5) * fl;
        float2 gi = floor(P / cell + off);
        for (int j = -1; j <= 1; j++) {
            for (int i = -1; i <= 1; i++) {
                float2 id = gi + float2(float(i), float(j));
                float2 h = hash22(id + fl * 17.0);
                float2 ctr = (id + 0.5 + (h - 0.5) * 0.3 - off) * cell + 0.006 * sin(time * 3.0 + h * 40.0);
                float cr = length(ctr);
                float rad = cell * 0.64;
                float2 d = (P - ctr) / rad;
                float dd = dot(d, d);
                if (cr < 0.88 && dd < 1.0) {
                    float z = sqrt(1.0 - dd);
                    float depth = sqrt(max(1.0 - cr * cr, 0.0)) * 0.8 - fl * 0.25;
                    float zz = depth + z * rad;
                    if (zz > best) {
                        best = zz;
                        float3 nn = float3(d, z);
                        float proton = step(hash12(id * 1.3 + fl * 5.0), 0.4);
                        float3 base = mix(float3(0.5, 0.58, 0.75), float3(1.0, 0.34, 0.28), proton);
                        float lam = max(dot(nn, L), 0.0);
                        float spec = pow(max(dot(reflect(-L, nn), float3(0.0, 0.0, 1.0)), 0.0), 24.0);
                        float ao = 0.4 + 0.6 * smoothstep(-0.3, 0.8, depth);
                        col = base * (0.06 + lam * 1.15) * ao + float3(1.0) * spec * 0.45 * ao;
                        cov = 1.0 - smoothstep(1.0 - 2.0 * aa / rad, 1.0, sqrt(dd));
                    }
                }
            }
        }
    }
    float rr = length(P);
    float3 glow = float3(1.0, 0.55, 0.45) * exp(-max(rr - 0.8, 0.0) * 7.0) * 0.12 * (1.0 - cov);
    return float4(col * cov + glow, max(cov, clamp(maxc(glow), 0.0, 1.0)));
}
"""

private const val ATOM = """
float4 body(float2 p, float2 P) {
    float rr = length(P);
    // The electron has no orbit, only a cloud of places it might be: densest at the centre.
    float dens = exp(-2.0 * rr);
    float3 c = float3(0.3, 0.55, 1.0) * dens * 0.5 + float3(0.55, 0.75, 1.0) * exp(-rr * rr * 3.0) * 0.2;
    // Where it turns up each time you look: sparks drawn with that probability, flickering.
    c += float3(0.75, 0.88, 1.0) * maxc(starLayer(p, 3.0 * dp, floor(time * 10.0), 0.6 * dp, 1.0 - 0.3 * dens)) * 0.8;
    // The proton: really a hundred thousand times smaller than the atom.
    c += float3(1.0, 0.55, 0.45) * (exp(-rr * rr / 0.0004) * 3.0 + exp(-rr * 40.0) * 0.4);
    c *= 1.0 - smoothstep(1.5, 2.1, rr);
    return float4(c, clamp(maxc(c), 0.0, 1.0));
}
"""

private const val DNA = """
float3 baseColour(float k) {
    float h = hash12(float2(k, 3.7));
    return h < 0.25 ? float3(1.0, 0.42, 0.35) : (h < 0.5 ? float3(0.35, 0.78, 1.0) : (h < 0.75 ? float3(1.0, 0.8, 0.3) : float3(0.45, 1.0, 0.55)));
}

float4 strand(float2 u, float yS, float slope, float z, float aa, float3 L, float3 tint) {
    float w = 0.15 + 0.03 * z;
    float d = abs(u.y - yS) / sqrt(1.0 + slope * slope);
    float cov = 1.0 - smoothstep(w - aa, w + aa, d);
    float s = clamp((u.y - yS) / w, -1.0, 1.0);
    float3 n = float3(rot2(float2(0.0, s), -0.62), sqrt(max(1.0 - s * s, 0.0)));
    float lam = max(dot(n, L), 0.0);
    float spec = pow(max(dot(reflect(-L, n), float3(0.0, 0.0, 1.0)), 0.0), 30.0);
    float shade = 0.5 + 0.5 * z;
    return float4((tint * (0.1 + lam) + spec * 0.6) * shade, cov);
}

float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float3 L = keyLight();
    float2 u = rot2(P, 0.62);
    // One full turn every 3.4 nanometres, on a helix 2 nanometres wide.
    float k = 1.85;
    float ph = time * 0.6;
    float angA = k * u.x + ph;
    float angB = angA + 2.3;
    float4 A = strand(u, 0.82 * cos(angA), 0.82 * k * sin(angA), sin(angA), aa, L, float3(0.75, 0.82, 0.95));
    float4 B = strand(u, 0.82 * cos(angB), 0.82 * k * sin(angB), sin(angB), aa, L, float3(0.75, 0.82, 0.95));
    // Base pairs: the rungs, one every 0.34 nanometres.
    float idx = floor(u.x / 0.32 + 0.5);
    float xr = idx * 0.32;
    float yRA = 0.82 * cos(k * xr + ph);
    float yRB = 0.82 * cos(k * xr + ph + 2.3);
    float zR = 0.5 * (sin(k * xr + ph) + sin(k * xr + ph + 2.3));
    float tR = (u.y - yRA) / (yRB - yRA + 0.0001);
    float inR = (1.0 - smoothstep(0.045 - aa, 0.045 + aa, abs(u.x - xr))) * step(0.0, tR) * step(tR, 1.0);
    float3 colR = (tR < 0.5 ? baseColour(idx) : baseColour(idx + 0.5)) * (0.45 + 0.4 * (0.5 + 0.5 * zR));
    float zA = sin(angA);
    float zB = sin(angB);
    float4 back = zA < zB ? A : B;
    float4 front = zA < zB ? B : A;
    float3 c = back.rgb * back.a;
    float a = back.a;
    c = mix(c, colR, inR);
    a = max(a, inR);
    c = mix(c, front.rgb, front.a);
    a = max(a, front.a);
    return float4(c, a);
}
"""

private const val VIRUS = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float3 L = keyLight();
    float R = 0.7;
    float rr = length(P);
    float3 c = float3(0.0);
    float a = 0.0;
    // Spike proteins round the rim: stalks with club-shaped heads.
    float ang = atan(P.y, P.x) + time * 0.05;
    float N = 22.0;
    float sec = ang / 6.28318 * N;
    float along = (fract(sec) - 0.5) * 6.28318 / N * rr;
    float len = 0.22 + 0.07 * hash12(float2(floor(sec), 1.0));
    float stalk = (1.0 - smoothstep(0.016, 0.016 + aa, abs(along))) * step(R - 0.02, rr) * step(rr, R + len - 0.04);
    float head = 1.0 - smoothstep(0.05 - aa, 0.05 + aa, length(float2(rr - (R + len - 0.03), along) / float2(0.9, 1.0)));
    float spike = max(stalk, head);
    c = float3(1.0, 0.33, 0.28) * (0.3 + 0.8 * max(dot(normalize(float3(P, 0.4)), L), 0.0)) * spike;
    a = spike;
    // The envelope, studded with more spikes seen end-on.
    float2 Q = P / R;
    float q2 = dot(Q, Q);
    float cov = 1.0 - smoothstep(1.0 - aa / R, 1.0 + aa / R, sqrt(q2));
    float3 n = float3(Q, sqrt(max(1.0 - q2, 0.0)));
    float3 nr = rotY(n, time * 0.05);
    float spot = 1.0 - smoothstep(0.12, 0.3, cell3(nr * 4.5).w);
    float lam = max(dot(n, L), 0.0);
    float3 env = mix(float3(0.5, 0.58, 0.68), float3(0.78, 0.82, 0.88), fbm3(nr * 9.0));
    float3 col = env * (0.08 + lam);
    col = mix(col, float3(1.0, 0.36, 0.3) * (0.15 + lam * 1.1), spot);
    col += float3(0.8, 0.9, 1.0) * pow(1.0 - n.z, 3.0) * 0.22;
    c = mix(c, col, cov);
    a = max(a, cov);
    return float4(c, a);
}
"""

private const val BLOOD_CELL = """
float profile(float r) {
    // Evans and Fung's shape for a red blood cell: a thick rim round a dimpled centre.
    float r2 = r * r;
    return (0.21 + 2.0 * r2 - 1.12 * r2 * r2) * sqrt(max(1.0 - r2, 0.0)) * 0.42;
}

float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float3 L = keyLight();
    float tilt = 0.95 + 0.12 * sin(time * 0.35);
    float spin = time * 0.08;
    float2 Q = rot2(P, spin);
    Q.y /= cos(tilt);
    float r = length(Q);
    float cov = 1.0 - smoothstep(1.0 - aa * 2.0, 1.0 + aa * 2.0, r);
    float rc = min(r, 0.995);
    float h = profile(rc);
    float slope = (profile(min(rc + 0.01, 0.999)) - profile(max(rc - 0.01, 0.0))) / 0.02;
    float2 dir = Q / max(r, 0.0001);
    float3 n = normalize(float3(-dir * slope, 1.0));
    n = rotX(n, tilt);
    n.xy = rot2(n.xy, -spin);
    float lam = max(dot(n, L), 0.0);
    float spec = pow(max(dot(reflect(-L, n), float3(0.0, 0.0, 1.0)), 0.0), 28.0);
    // Thin in the middle, so lighter and more translucent there.
    float3 col = mix(float3(1.0, 0.32, 0.28), float3(0.55, 0.03, 0.06), clamp(h * 3.2, 0.0, 1.0));
    col = col * (0.18 + lam * 1.05) + float3(1.0, 0.85, 0.85) * spec * 0.35;
    col += float3(1.0, 0.25, 0.25) * pow(1.0 - abs(n.z), 3.0) * 0.25;
    return float4(col * cov, cov);
}
"""

private const val SAND = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float3 L = keyLight();
    float rr = length(P);
    float2 dir = P / max(rr, 0.0001);
    // An irregular quartz grain: a lumpy outline and flat, glinting facets.
    float Rb = 0.8 + 0.14 * (noise2(dir * 1.4 + 2.0) - 0.5) * 2.0 + 0.05 * (noise2(dir * 3.5 + 9.0) - 0.5) * 2.0;
    float cov = 1.0 - smoothstep(Rb - aa, Rb + aa, rr);
    float2 Q = P / Rb;
    float q2 = min(dot(Q, Q), 0.999);
    float3 n0 = float3(Q, sqrt(1.0 - q2));
    float spin = time * 0.12;
    float3 nr = rotY(rotX(n0, 0.3), spin);
    float4 cl = cell3(nr * 2.2);
    float3 pt = nr * 2.2 + cl.xyz;
    float3 facet = rotX(rotY(normalize(pt), -spin), -0.3);
    float3 n = normalize(mix(n0, facet, 0.7));
    float lam = max(dot(n, L), 0.0);
    float spec = pow(max(dot(reflect(-L, n), float3(0.0, 0.0, 1.0)), 0.0), 40.0);
    float3 quartz = mix(float3(0.82, 0.58, 0.3), float3(0.98, 0.86, 0.62), hash13(floor(pt)));
    float3 col = quartz * (0.08 + lam * 1.1) + float3(1.0, 0.95, 0.85) * spec * 1.2;
    // Light leaking through the glassy grain.
    col += quartz * 0.3 * pow(n0.z, 2.0) * (1.0 - lam);
    col *= 0.85 + 0.3 * fbm3(nr * 14.0);
    return float4(col * cov, cov);
}
"""

private const val FOOTBALL = """
// A truncated icosahedron: pentagons at an icosahedron's 12 corners, hexagons at its 20 faces.
// Returns (nearest, second nearest, nearest is a pentagon) in weighted angular distance.
float3 panels(float3 n) {
    float phi = 1.618034;
    float ip = 0.618034;
    float d1 = 9.0;
    float d2 = 9.0;
    float pent = 0.0;
    for (int s = 0; s < 4; s++) {
        float fs = float(s);
        float sa = mod(fs, 2.0) < 0.5 ? 1.0 : -1.0;
        float sb = fs < 1.5 ? 1.0 : -1.0;
        for (int m = 0; m < 3; m++) {
            float3 v = m == 0 ? float3(0.0, sa * phi, sb) : (m == 1 ? float3(sa * phi, sb, 0.0) : float3(sb, 0.0, sa * phi));
            float d = acos(clamp(dot(n, normalize(v)), -1.0, 1.0)) * 1.259;
            if (d < d1) { d2 = d1; d1 = d; pent = 1.0; } else if (d < d2) { d2 = d; }
            float3 w = m == 0 ? float3(0.0, sa * ip, sb * phi) : (m == 1 ? float3(sa * ip, sb * phi, 0.0) : float3(sb * phi, 0.0, sa * ip));
            float e = acos(clamp(dot(n, normalize(w)), -1.0, 1.0));
            if (e < d1) { d2 = d1; d1 = e; pent = 0.0; } else if (e < d2) { d2 = e; }
        }
    }
    for (int k = 0; k < 8; k++) {
        float fk = float(k);
        float3 w = float3(mod(fk, 2.0) < 0.5 ? 1.0 : -1.0, mod(floor(fk / 2.0), 2.0) < 0.5 ? 1.0 : -1.0, fk < 3.5 ? 1.0 : -1.0);
        float e = acos(clamp(dot(n, normalize(w)), -1.0, 1.0));
        if (e < d1) { d2 = d1; d1 = e; pent = 0.0; } else if (e < d2) { d2 = e; }
    }
    return float3(d1, d2, pent);
}

float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float3 L = keyLight();
    float4 s = sphere(P, aa);
    float3 n = rotX(rotY(s.xyz, time * 0.5), 0.35);
    float3 pn = panels(n);
    float seam = 1.0 - smoothstep(0.0, 0.035 + aa * 2.0, pn.y - pn.x);
    float3 leather = mix(float3(0.93, 0.93, 0.9), float3(0.05, 0.05, 0.07), pn.z);
    float lam = max(dot(s.xyz, L), 0.0);
    float spec = pow(max(dot(reflect(-L, s.xyz), float3(0.0, 0.0, 1.0)), 0.0), 30.0);
    // Each panel bulges a little between its seams.
    float puff = smoothstep(0.0, 0.25, pn.y - pn.x);
    float3 col = leather * (0.07 + lam * 1.05) * (0.8 + 0.2 * puff) + float3(1.0) * spec * 0.35 * puff;
    col *= 1.0 - 0.6 * seam;
    return float4(col * s.w, s.w);
}
"""

private const val PERSON = """
float sdf(float2 P) {
    float sw = 0.035 * sin(time * 0.8);
    float d = length(P - float2(0.0, 0.86)) - 0.115;
    d = smin(d, sdSeg(P, float2(0.0, 0.74), float2(0.0, 0.66)) - 0.045, 0.03);
    d = smin(d, sdSeg(P, float2(-0.155, 0.57), float2(0.155, 0.57)) - 0.06, 0.06);
    d = smin(d, sdSeg(P, float2(0.0, 0.52), float2(0.0, 0.12)) - 0.12, 0.06);
    d = smin(d, sdSeg(P, float2(-0.2, 0.55), float2(-0.255, 0.22)) - 0.05, 0.02);
    d = smin(d, sdSeg(P, float2(-0.255, 0.22), float2(-0.28 + sw, -0.08)) - 0.042, 0.02);
    d = smin(d, sdSeg(P, float2(0.2, 0.55), float2(0.255, 0.22)) - 0.05, 0.02);
    d = smin(d, sdSeg(P, float2(0.255, 0.22), float2(0.28 - sw, -0.08)) - 0.042, 0.02);
    d = smin(d, sdSeg(P, float2(-0.08, 0.08), float2(-0.1, -0.45)) - 0.068, 0.03);
    d = smin(d, sdSeg(P, float2(-0.1, -0.45), float2(-0.11, -0.93)) - 0.052, 0.02);
    d = smin(d, sdSeg(P, float2(0.08, 0.08), float2(0.1, -0.45)) - 0.068, 0.03);
    d = smin(d, sdSeg(P, float2(0.1, -0.45), float2(0.11, -0.93)) - 0.052, 0.02);
    d = smin(d, sdSeg(P, float2(-0.11, -0.95), float2(-0.19, -0.97)) - 0.032, 0.02);
    d = smin(d, sdSeg(P, float2(0.11, -0.95), float2(0.19, -0.97)) - 0.032, 0.02);
    return d;
}

float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float d = sdf(P);
    float cov = 1.0 - smoothstep(-aa, aa, d);
    float e = 0.004;
    float2 g = normalize(float2(sdf(P + float2(e, 0.0)) - sdf(P - float2(e, 0.0)), sdf(P + float2(0.0, e)) - sdf(P - float2(0.0, e))) + 0.00001);
    float3 n = silNormal(d, g, 0.07);
    // A figure like polished stone: warm key light, cool light from behind at the edges.
    float3 L = keyLight();
    float lam = max(dot(n, L), 0.0);
    float spec = pow(max(dot(reflect(-L, n), float3(0.0, 0.0, 1.0)), 0.0), 20.0);
    float rim = pow(1.0 - n.z, 2.5);
    float3 col = float3(0.86, 0.8, 0.74) * (0.06 + lam * 1.0) + float3(1.0, 0.95, 0.9) * spec * 0.3 + float3(0.45, 0.65, 1.0) * rim * 0.7;
    return float4(col * cov, cov);
}
"""

private const val WHALE = """
float sdf(float2 P) {
    float2 Q = P;
    // The tail beats slowly; the bend grows toward the flukes.
    Q.y -= 0.06 * sin(time * 1.1) * smoothstep(0.0, 1.0, Q.x) * Q.x;
    float d = sdEllipse(Q - float2(-0.2, 0.0), float2(0.74, 0.14));
    float t = clamp((Q.x - 0.3) / 0.56, 0.0, 1.0);
    d = smin(d, sdSeg(Q, float2(0.3, 0.0), float2(0.86, 0.02)) - mix(0.095, 0.025, t), 0.08);
    float2 F = Q - float2(0.9, 0.02);
    d = smin(d, sdEllipse(rot2(F, 0.55) - float2(0.035, 0.0), float2(0.11, 0.028)), 0.03);
    d = smin(d, sdEllipse(rot2(F, -0.55) - float2(0.035, 0.0), float2(0.11, 0.028)), 0.03);
    d = smin(d, sdEllipse(rot2(Q - float2(-0.45, -0.12), 0.5), float2(0.13, 0.022)), 0.03);
    d = smin(d, sdEllipse(rot2(Q - float2(0.42, 0.08), -0.5), float2(0.05, 0.018)), 0.02);
    return d;
}

float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float d = sdf(P);
    float cov = 1.0 - smoothstep(-aa, aa, d);
    float e = 0.004;
    float2 g = normalize(float2(sdf(P + float2(e, 0.0)) - sdf(P - float2(e, 0.0)), sdf(P + float2(0.0, e)) - sdf(P - float2(0.0, e))) + 0.00001);
    float3 n = silNormal(d, g, 0.1);
    // Sunlight from the surface above, rippled into caustics.
    float3 L = normalize(float3(-0.2, 0.85, 0.5));
    float lam = max(dot(n, L), 0.0);
    float caustic = pow(1.0 - abs(2.0 * noise2(P * 9.0 + float2(time * 0.4, 0.0)) - 1.0), 6.0);
    float3 skin = mix(float3(0.3, 0.4, 0.52), float3(0.58, 0.68, 0.78), fbm2(P * 16.0));
    // A paler throat, pleated with grooves.
    float throat = smoothstep(0.0, -0.06, P.y) * (1.0 - smoothstep(-0.1, 0.2, P.x));
    skin = mix(skin, float3(0.75, 0.8, 0.85) * (0.85 + 0.15 * sin(P.y * 170.0)), throat * 0.7);
    float3 col = skin * (0.1 + lam * 1.1) * (0.8 + 0.6 * caustic * max(n.y, 0.0));
    col += float3(0.5, 0.75, 1.0) * pow(1.0 - n.z, 3.0) * 0.25;
    col *= 1.0 - (1.0 - smoothstep(0.008, 0.016, length(P - float2(-0.74, -0.02))));
    return float4(col * cov, cov);
}
"""

private const val EIFFEL = """
float halfWidth(float y) {
    float t = (y + 1.0) * 0.5;
    return 0.016 + 0.35 * exp(-t * 4.2) + 0.01 * (1.0 - t);
}

float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float x = abs(P.x);
    float y = P.y;
    float w = halfWidth(y);
    float t = (y + 1.0) * 0.5;
    float inside = (1.0 - smoothstep(w - aa, w + aa, x)) * step(y, 0.9) * step(-1.0, y);
    // The legs stand apart below the second platform, around a great arch.
    float leg = 0.025 + 0.1 * (1.0 - t);
    float inner = w - leg;
    float gap = smoothstep(inner - aa, inner + aa, x) + (1.0 - step(y, -0.17));
    float arch = sdEllipse(float2(P.x, y + 1.0), float2(0.2, 0.34));
    inside *= clamp(gap, 0.0, 1.0) * smoothstep(-aa, aa, arch);
    // Iron lattice: cross-braced girders, solid along the outer edges.
    float f = 26.0;
    float l1 = abs(fract((y + x * 1.6) * f) - 0.5);
    float l2 = abs(fract((y - x * 1.6) * f) - 0.5);
    float l3 = abs(fract(y * f * 0.5) - 0.5);
    float lw = 0.09;
    float beams = 1.0 - smoothstep(lw, lw + aa * f * 1.6, min(min(l1, l2), l3));
    beams = mix(beams, 0.55, smoothstep(0.25, 0.6, aa * f));
    float edgeBeam = 1.0 - smoothstep(0.006, 0.006 + aa, abs(x - w));
    float innerBeam = (1.0 - smoothstep(0.006, 0.006 + aa, abs(x - inner))) * step(y, -0.17);
    float m = max(beams, max(edgeBeam, innerBeam)) * inside;
    // Platforms, and the antenna on top.
    float deck1 = (1.0 - smoothstep(0.016, 0.016 + aa, abs(y + 0.62))) * (1.0 - smoothstep(w + 0.025, w + 0.025 + aa, x));
    float deck2 = (1.0 - smoothstep(0.012, 0.012 + aa, abs(y + 0.17))) * (1.0 - smoothstep(w + 0.018, w + 0.018 + aa, x));
    float deck3 = (1.0 - smoothstep(0.01, 0.01 + aa, abs(y - 0.74))) * (1.0 - smoothstep(w + 0.012, w + 0.012 + aa, x));
    float mast = (1.0 - smoothstep(0.005, 0.005 + aa, x)) * step(0.88, y) * step(y, 1.0);
    m = max(m, max(max(deck1, deck2), max(deck3, mast)));
    // Lit gold from below at night, with the sparkle that runs over it each hour.
    float3 gold = float3(1.0, 0.62, 0.25) * (1.3 - 0.5 * t) * (0.8 + 0.4 * smoothstep(0.0, w, x));
    float sparkle = step(0.985, hash12(floor(p / (3.0 * dp)) + floor(time * 8.0) * 3.7)) * inside;
    float3 c = gold * m + float3(1.0, 0.97, 0.9) * sparkle * 2.0;
    float beacon = exp(-length(P - float2(0.0, 0.92)) * 60.0);
    c += float3(1.0, 0.9, 0.7) * beacon * 1.5;
    float a = max(m, clamp(maxc(c), 0.0, 1.0));
    return float4(c, a);
}
"""

private const val BURJ = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float t = (P.y + 1.0) * 0.5;
    // Setbacks spiral up the tower: the left and right edges step in at staggered heights.
    float wl = 0.15 * (1.0 - 0.88 * floor(t * 14.0) / 14.0);
    float wr = 0.15 * (1.0 - 0.88 * floor(t * 14.0 + 0.5) / 14.0);
    float tower = (1.0 - smoothstep(wr - aa, wr + aa, P.x)) * smoothstep(-wl - aa, -wl + aa, P.x) * step(t, 0.74) * step(0.0, t);
    float sw = mix(0.025, 0.002, clamp((t - 0.7) / 0.3, 0.0, 1.0));
    float spire = (1.0 - smoothstep(sw - aa, sw + aa, abs(P.x))) * step(0.7, t) * step(t, 1.0);
    float m = max(tower, spire);
    // Glass at dusk: the sunset in one face, the deep blue sky in the other.
    float side = smoothstep(-0.02, 0.02, P.x);
    float3 glass = mix(float3(0.06, 0.1, 0.22), float3(0.9, 0.48, 0.25), side * (0.5 + 0.5 * t));
    glass *= 0.85 + 0.25 * smoothstep(0.3, 0.5, abs(fract(P.x * 70.0) - 0.5) * 2.0);
    // Office lights in a grid of floors.
    float2 win = floor(float2(P.x * 120.0, P.y * 330.0));
    float lit = step(0.72, hash12(win + floor(time * 0.2)));
    float2 wf = fract(float2(P.x * 120.0, P.y * 330.0));
    float pane = step(0.2, wf.x) * step(wf.x, 0.8) * step(0.25, wf.y) * step(wf.y, 0.75);
    float fine = smoothstep(2.5, 1.0, aa * 330.0);
    float3 c = glass * m + float3(1.0, 0.86, 0.6) * lit * mix(0.3, pane, fine) * tower * 0.9;
    float blink = step(0.5, fract(time * 0.6));
    c += float3(1.0, 0.15, 0.1) * exp(-length(P - float2(0.0, 1.0)) * 90.0) * 3.0 * blink;
    return float4(c, max(m, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val EVEREST = """
float ridgeLine(float x) {
    float h = 0.58 - 1.35 * pow(abs(x - 0.04), 1.1);
    h = max(h, 0.3 - 1.6 * abs(x - 0.5));
    h = max(h, 0.05 - 1.4 * abs(x + 0.62));
    h += 0.16 * (ridge2(float2(x * 3.0, 1.3)) - 0.5) + 0.04 * (fbm2(float2(x * 14.0, 3.0)) - 0.5);
    return h;
}

float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float h = ridgeLine(P.x);
    float cov = (1.0 - smoothstep(h - aa, h + aa, P.y)) * smoothstep(-1.0, -0.55, P.y);
    // Crags lit from the left in the last light of day: alpenglow on the snow.
    float2 q = P * float2(5.0, 7.0);
    float e = 0.02;
    float hn = ridge2(q);
    float slope = (ridge2(q + float2(e, 0.0)) - ridge2(q - float2(e, 0.0))) / (2.0 * e);
    float faceL = smoothstep(-0.6, 0.6, -slope + 0.25 * sign(0.04 - P.x));
    float snowLine = -0.15 + 0.2 * fbm2(P * 3.0);
    float snow = smoothstep(snowLine, snowLine + 0.1, P.y) * smoothstep(0.35, 0.6, hn + 0.3 * (P.y - snowLine));
    float3 rock = mix(float3(0.16, 0.13, 0.14), float3(0.42, 0.33, 0.3), hn) * (0.4 + 0.9 * faceL);
    float3 snowC = mix(float3(0.32, 0.4, 0.62), float3(1.0, 0.78, 0.68), faceL);
    float3 col = mix(rock, snowC, snow);
    // Distance haze toward the foot.
    col = mix(col, float3(0.2, 0.26, 0.42), smoothstep(-0.2, -0.9, P.y) * 0.7);
    // The summit's plume of snow, blown east by the jet stream.
    float2 pl = P - float2(0.04, 0.58);
    float plume = smoothstep(0.0, 0.05, pl.x) * exp(-pl.x * 2.5) * exp(-pow((pl.y + pl.x * 0.12) / (0.025 + pl.x * 0.12), 2.0));
    plume *= 0.6 + 0.6 * fbm2(float2(pl.x * 9.0 - time * 0.4, pl.y * 20.0));
    float3 c = col * cov + float3(1.0, 0.85, 0.8) * plume * 0.7 * (1.0 - cov);
    return float4(c, max(cov, clamp(plume * 0.7, 0.0, 1.0)));
}
"""

private const val CITY = """
float4 body(float2 p, float2 P) {
    // A city from orbit at night: millions of lights, densest downtown, thinning to the edges,
    // with a bay biting into the coast.
    float coast = 0.8 + 0.35 * (fbm2(P * 2.2 + 4.0) - 0.5);
    float land = smoothstep(-0.02, 0.02, coast - length(P - float2(0.05, -0.1)));
    land *= smoothstep(-0.02, 0.02, length(P - float2(0.78, 0.4)) - 0.45 - 0.12 * (fbm2(P * 3.0) - 0.5));
    float core = 1.0 - smoothstep(0.0, 0.75, length(P - float2(0.2, 0.15)));
    float dens = land * clamp(0.25 + 0.8 * smoothstep(0.3, 0.8, fbm2(P * 3.5 + 1.0)) * (0.4 + 0.8 * core) + 0.5 * core, 0.0, 1.0);
    float3 lights = starLayer(p, 2.5 * dp, 1.0, 0.55 * dp, 1.0 - 0.85 * dens) + starLayer(p + 5.0, 4.0 * dp, 2.0, 0.7 * dp, 1.0 - 0.7 * dens);
    float roads = pow(ridge2(P * 1.6 + 7.0), 14.0) + pow(ridge2(P * 2.8 + 2.0), 18.0) * 0.6;
    float3 sodium = float3(1.0, 0.62, 0.28);
    float3 c = sodium * min(maxc(lights), 1.5) * 1.6 * land;
    c += mix(sodium, float3(0.9, 0.95, 1.0), core * 0.6) * dens * dens * 0.45;
    c += sodium * roads * land * 0.5 * (0.4 + dens);
    float3 ground = float3(0.012, 0.011, 0.016);
    float3 water = float3(0.004, 0.01, 0.024);
    c += mix(water, ground, land);
    float a = (land * 0.9 + 0.45 * (1.0 - land)) * (1.0 - smoothstep(0.85, 1.25, length(P)));
    return float4(c, max(a, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val HURRICANE = """
float4 body(float2 p, float2 P) {
    float rr = length(P);
    float ang = atan(P.y, P.x);
    // Bands of cloud wind inward along a spiral and wrap round the clear eye.
    float2 W = rot2(P, -1.9 * log(rr + 0.03) - time * 0.18);
    float cloud = fbm2(W * 3.0);
    float bands = 0.5 + 0.5 * sin(2.0 * ang + 6.0 * log(rr + 0.02) - time * 0.35);
    float dens = smoothstep(0.38, 0.72, cloud * 0.7 + bands * 0.45 + 0.25 * exp(-rr * 4.0));
    dens *= 1.0 - smoothstep(0.7, 1.05, rr + 0.2 * (cloud - 0.5));
    dens *= smoothstep(0.04, 0.085, rr);
    dens = clamp(dens + exp(-pow((rr - 0.1) / 0.035, 2.0)) * 0.8 * smoothstep(0.04, 0.085, rr), 0.0, 1.0);
    float detail = fbm2(W * 14.0);
    float shade = 0.75 + 0.5 * (fbm2(W * 3.0 + float2(0.03, -0.03)) - cloud) * 8.0;
    float3 cloudC = float3(0.95, 0.97, 1.0) * clamp(shade, 0.4, 1.3) * (0.7 + 0.4 * detail);
    float3 ocean = mix(float3(0.01, 0.05, 0.13), float3(0.02, 0.1, 0.2), fbm2(P * 4.0));
    float oc = 1.0 - smoothstep(0.85, 1.3, rr);
    float3 c = mix(ocean * oc, cloudC, dens);
    return float4(c, max(oc * 0.95, dens));
}
"""

private const val MOON = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float4 s = sphere(P, aa);
    float3 L = normalize(float3(-0.75, 0.25, 0.6));
    float lib = 0.3 + 0.05 * sin(time * 0.1);
    float3 n = rotY(s.xyz, lib);
    // Dark seas of old lava, and bright highlands.
    float maria = smoothstep(0.5, 0.6, fbm3(n * 1.6 + 3.0));
    float albedo = mix(0.62, 0.3, maria) * (0.85 + 0.3 * fbm3(n * 9.0));
    // Craters at two sizes: bowls that face away from the light on the near wall.
    float3 np = s.xyz;
    for (int o = 0; o < 2; o++) {
        float fo = float(o);
        float sc = fo < 0.5 ? 5.0 : 13.0;
        float4 cl = cell3(n * sc + fo * 11.0);
        float hs = hash13(floor(n * sc + fo * 11.0 + cl.xyz));
        float rc = 0.15 + 0.25 * hs;
        float exists = step(0.3, hs);
        float d = cl.w;
        float3 dir = rotY(normalize(-cl.xyz), -lib);
        float tilt = d < rc ? 1.4 * d / rc : -0.9 * exp(-(d - rc) / (0.18 * rc));
        np = normalize(np - dir * tilt * 0.35 * exists);
        albedo *= 1.0 + exists * (0.25 * exp(-pow((d - rc) / (0.12 * rc), 2.0)) - 0.12 * step(d, rc));
    }
    float lam = pow(max(dot(np, L), 0.0), 0.8);
    float3 col = float3(1.0, 0.98, 0.94) * albedo * lam * 1.4 + float3(0.02, 0.03, 0.05) * albedo;
    return float4(col * s.w, s.w);
}
"""

private const val MARS = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float4 s = sphere(P, aa);
    float rr = length(P);
    float3 L = normalize(float3(-0.6, 0.3, 0.75));
    float3 n = rotY(rotZ(s.xyz, 0.44), time * 0.04);
    float dark = smoothstep(0.5, 0.65, fbm3(n * 2.0 + 7.0));
    float3 col = mix(float3(0.78, 0.4, 0.2), float3(0.4, 0.2, 0.12), dark);
    col *= 0.8 + 0.35 * fbm3(n * 10.0);
    // An ice cap at the pole.
    float cap = smoothstep(0.88, 0.92, n.y + 0.04 * fbm3(n * 8.0));
    col = mix(col, float3(0.95, 0.93, 0.9), cap);
    float lam = max(dot(s.xyz, L), 0.0);
    float3 surf = col * (0.02 + lam * 1.25);
    surf += float3(1.0, 0.6, 0.45) * pow(1.0 - s.z, 4.0) * 0.25 * (0.2 + lam);
    float3 haze = float3(1.0, 0.55, 0.4) * exp(-max(rr - 1.0, 0.0) * 40.0) * 0.25 * max(dot(normalize(float3(P, 0.0)), L) + 0.3, 0.0) * step(1.0, rr);
    float3 c = surf * s.w + haze;
    return float4(c, max(s.w, clamp(maxc(haze), 0.0, 1.0)));
}
"""

private const val EARTH = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float4 s = sphere(P, aa);
    float rr = length(P);
    float3 L = normalize(float3(-0.6, 0.3, 0.75));
    float3 n = rotY(rotZ(s.xyz, 0.41), time * 0.04);
    float cont = fbm3(n * 1.7 + 4.0) + 0.1 * fbm3(n * 6.0);
    float land = smoothstep(0.53, 0.56, cont);
    float lat = abs(n.y);
    float desert = smoothstep(0.55, 0.75, fbm3(n * 3.0 + 9.0)) * (1.0 - smoothstep(0.1, 0.4, abs(lat - 0.3)));
    float3 landC = mix(float3(0.1, 0.26, 0.08), float3(0.62, 0.48, 0.28), desert);
    landC *= 0.75 + 0.5 * fbm3(n * 14.0);
    float ice = smoothstep(0.8, 0.86, lat + 0.06 * fbm3(n * 5.0));
    float3 ocean = mix(float3(0.01, 0.04, 0.14), float3(0.02, 0.14, 0.3), smoothstep(0.42, 0.53, cont));
    float3 albedo = mix(mix(ocean, landC, land), float3(0.92, 0.94, 0.97), ice);
    float3 nc = rotY(n, time * 0.012);
    float clouds = smoothstep(0.52, 0.76, fbm3(nc * 2.6 + float3(0.0, time * 0.01, 0.0)) + 0.18 * fbm3(nc * 9.0));
    float lam = dot(s.xyz, L);
    float day = smoothstep(-0.12, 0.12, lam);
    float3 surf = albedo * max(lam, 0.0) * 1.5;
    surf += float3(1.0, 0.9, 0.75) * pow(max(dot(reflect(-L, s.xyz), float3(0.0, 0.0, 1.0)), 0.0), 40.0) * (1.0 - land) * (1.0 - clouds) * 0.9;
    surf = mix(surf, float3(1.0) * max(lam, 0.0) * 1.35, clouds * 0.92);
    // Cities on the night side.
    float lights = land * (1.0 - ice) * smoothstep(0.55, 0.8, fbm3(n * 7.0 + 2.0)) * step(0.65, hash13(floor(n * 230.0)));
    surf += float3(1.0, 0.7, 0.35) * lights * (1.0 - day) * (1.0 - clouds * 0.8) * 1.3;
    surf += float3(0.3, 0.55, 1.0) * pow(1.0 - s.z, 3.0) * (0.15 + 1.2 * max(lam + 0.2, 0.0));
    float3 halo = float3(0.3, 0.55, 1.0) * exp(-max(rr - 1.0, 0.0) * 30.0) * 0.5 * max(dot(normalize(float3(P, 0.0)), L) + 0.3, 0.0) * step(1.0, rr);
    float3 c = surf * s.w + halo;
    return float4(c, max(s.w, clamp(maxc(halo), 0.0, 1.0)));
}
"""

private const val SATURN = """
float ringOpacity(float r) {
    // The faint C ring, the bright B ring, the Cassini Division, and the A ring with its Encke Gap.
    float o = 0.18 * smoothstep(0.545, 0.56, r) * (1.0 - smoothstep(0.66, 0.67, r));
    o += 0.9 * smoothstep(0.665, 0.69, r) * (1.0 - smoothstep(0.852, 0.86, r));
    o += 0.62 * smoothstep(0.89, 0.9, r) * (1.0 - smoothstep(0.994, 1.0, r));
    o *= smoothstep(0.003, 0.006, abs(r - 0.965));
    o *= 0.75 + 0.45 * noise2(float2(r * 160.0, 0.5));
    return clamp(o, 0.0, 1.0);
}

float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float3 L = normalize(float3(-0.7, 0.35, 0.6));
    float2 Q = rot2(P, 0.3);
    float inc = 0.42;
    float3 N = float3(0.0, cos(inc), sin(inc));
    float Rp = 0.44;
    // Where our line of sight meets the ring plane.
    float zr = -Q.y * N.y / N.z;
    float3 pr = float3(Q, zr);
    float rring = length(pr);
    // The planet, banded along its own latitudes.
    float q2 = dot(Q, Q) / (Rp * Rp);
    float pcov = 1.0 - smoothstep(1.0 - aa / Rp, 1.0 + aa / Rp, sqrt(q2));
    float zp = Rp * sqrt(max(1.0 - q2, 0.0));
    float3 n = float3(Q / Rp, zp / Rp);
    float lat = dot(n, N);
    float3 pcol = mix(float3(0.74, 0.62, 0.42), float3(0.96, 0.88, 0.7), 0.5 + 0.5 * sin(lat * 24.0 + 0.8 * fbm3(n * 4.0)));
    pcol = mix(pcol, float3(0.55, 0.62, 0.66), smoothstep(0.8, 0.95, abs(lat)));
    float lamP = max(dot(n, L), 0.0);
    float3 sp = float3(Q, zp);
    float u = -dot(sp, N) / dot(L, N);
    float ringShadow = u > 0.0 ? ringOpacity(length(sp + L * u)) : 0.0;
    float3 planet = pcol * (0.02 + lamP * 1.25) * (1.0 - 0.75 * ringShadow);
    // The rings, and the planet's shadow across them.
    float ro = ringOpacity(rring) * (1.0 - smoothstep(1.0, 1.0 + aa, rring));
    float3 rcol = mix(float3(0.6, 0.53, 0.44), float3(0.96, 0.89, 0.76), smoothstep(0.6, 0.8, rring)) * (0.85 + 0.3 * noise2(float2(rring * 90.0, 2.0)));
    float tl = dot(pr, L);
    float shadowed = (tl < 0.0 && length(pr - tl * L) < Rp) ? 1.0 : 0.0;
    float3 ring = rcol * (1.0 - 0.92 * shadowed) * 1.05;
    float3 c;
    float a;
    if (zr > zp) {
        c = ring * ro + planet * pcov * (1.0 - ro);
        a = ro + pcov * (1.0 - ro);
    } else {
        c = planet * pcov + ring * ro * (1.0 - pcov);
        a = pcov + ro * (1.0 - pcov);
    }
    return float4(c, a);
}
"""

private const val JUPITER = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float4 s = sphere(P, aa);
    float3 L = normalize(float3(-0.6, 0.3, 0.75));
    float3 n = s.xyz;
    float lat = n.y;
    float lon = atan(n.x, n.z) + time * 0.03;
    // Belts and zones, torn into eddies where neighbouring winds shear past each other.
    float warp = fbm2(float2(lon * 2.0, lat * 8.0) + time * 0.01);
    float l2 = lat + 0.05 * (warp - 0.5) + 0.02 * fbm2(float2(lon * 6.0, lat * 30.0));
    float bands = sin(l2 * 26.0);
    float3 col = mix(float3(0.62, 0.42, 0.28), float3(0.96, 0.89, 0.76), smoothstep(-0.4, 0.6, bands));
    col *= 0.9 + 0.15 * sin(l2 * 70.0 + warp * 4.0);
    // The Great Red Spot.
    float dl = mod(lon - 0.2 + 3.14159, 6.28318) - 3.14159;
    float2 sp = float2(dl * sqrt(max(1.0 - lat * lat, 0.0)), lat + 0.36) / float2(0.2, 0.09);
    float spot = 1.0 - smoothstep(0.7, 1.0, length(sp));
    float swirl = fbm2(rot2(sp, length(sp) * 2.5 - time * 0.4) * 2.5);
    col = mix(col, float3(0.8, 0.33, 0.18) * (0.8 + 0.35 * swirl), spot);
    float lam = max(dot(n, L), 0.0);
    float3 surf = col * (0.02 + lam * 1.25) * (0.75 + 0.25 * s.z);
    return float4(surf * s.w, s.w);
}
"""

private const val SUN = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float4 s = sphere(P, aa);
    float3 n = rotY(s.xyz, time * 0.01);
    float limb = 0.35 + 0.65 * pow(s.z, 0.55);
    // Granules: convection cells of hot rising gas ringed by cooler, darker lanes.
    float g = smoothstep(0.0, 0.8, voronoi3(n * 26.0));
    float fine = fbm3(n * 60.0 + time * 0.05);
    float spotN = fbm3(n * 3.0 + 11.0);
    float umbra = smoothstep(0.72, 0.75, spotN);
    float pen = smoothstep(0.66, 0.72, spotN) * (1.0 - umbra);
    float3 col = float3(1.0, 0.68, 0.32) * 2.0 * limb * (0.8 + 0.3 * (1.0 - g) + 0.1 * fine);
    col *= 1.0 - 0.6 * pen - 0.85 * umbra;
    col += float3(1.0, 0.85, 0.6) * (1.0 - s.z) * smoothstep(0.6, 0.66, spotN) * 0.6;
    // The corona, and prominences arching from the limb.
    float h = max(rr - 1.0, 0.0);
    float ang = atan(P.y, P.x);
    float streamers = 0.6 + 0.8 * fbm2(float2(ang * 3.0, h * 2.0 - time * 0.05));
    float3 corona = float3(1.0, 0.7, 0.4) * exp(-h * 7.0) * 0.7 * streamers + float3(1.0, 0.85, 0.7) * exp(-h * 2.5) * 0.06;
    float prom = pow(ridge2(float2(ang * 8.0, h * 14.0 - time * 0.2)), 6.0) * exp(-h * 18.0) * step(1.0, rr);
    corona += float3(1.0, 0.3, 0.22) * prom * 1.6;
    float3 c = corona * (1.0 - s.w) + col * s.w;
    return float4(c, max(s.w, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val OORT = """
float4 body(float2 p, float2 P) {
    float rr = length(P);
    // Trillions of icy bodies in a vast shell round a Sun that is just a bright star from here.
    float shell = smoothstep(0.15, 0.55, rr) * (1.0 - smoothstep(0.85, 1.05, rr));
    float inner = exp(-pow(P.y / 0.14, 2.0)) * smoothstep(0.04, 0.15, rr) * (1.0 - smoothstep(0.2, 0.45, rr));
    float prof = clamp(shell * (0.7 + 0.6 * fbm2(P * 3.0)) + inner, 0.0, 1.0);
    float3 ice = starLayer(p, 5.0 * dp, 3.0, 0.7 * dp, 1.0 - 0.3 * prof) * float3(0.75, 0.88, 1.0) * prof;
    float3 c = ice * 1.4 + float3(0.4, 0.55, 0.9) * prof * fbm2(P * 5.0) * 0.06;
    c += float3(1.0, 0.92, 0.75) * (exp(-rr * rr / 0.00005) * 5.0 + exp(-rr * 40.0) * 0.4);
    return float4(c, clamp(maxc(c), 0.0, 1.0));
}
"""

private const val ORION = """
float4 body(float2 p, float2 P) {
    float rr = length(P);
    float2 W = P + 0.35 * float2(fbm2(P * 2.0 + 3.0), fbm2(P * 2.0 + 7.0)) - 0.18;
    float n1 = fbm2(W * 2.2);
    float n2 = fbm2(W * 4.5 + 5.0);
    float2 ctr = float2(0.05, 0.08);
    float core = exp(-dot(P - ctr, P - ctr) * 9.0);
    // Glowing hydrogen (red) and oxygen (teal) lit by the hot young stars at its heart.
    float3 c = float3(1.0, 0.25, 0.35) * pow(n1, 2.5) * 2.2;
    c += float3(0.25, 0.85, 0.9) * pow(n2, 3.0) * core * 2.5;
    c += float3(1.0, 0.86, 0.75) * core * core * 0.7;
    float dust = smoothstep(0.55, 0.75, fbm2(W * 3.0 + 11.0));
    c *= (1.0 - 0.8 * dust) * exp(-rr * rr * 1.6);
    // The Trapezium: four bright stars.
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        float2 sp = ctr + float2(cos(fi * 1.7 + 0.4), sin(fi * 2.3 + 1.0)) * 0.03;
        float d = length(P - sp) * radius / dp;
        c += float3(0.85, 0.92, 1.0) * (exp(-d * d / 2.5) * 3.0 + exp(-d / 6.0) * 0.25);
    }
    c += starLayer(p, 9.0 * dp, 5.0, 0.6 * dp, 0.75) * exp(-rr * rr * 1.2) * 0.6;
    return float4(c, clamp(maxc(c) * 1.2, 0.0, 1.0));
}
"""

private const val MILKY_WAY = """
float4 body(float2 p, float2 P) {
    float2 G = P;
    G.y /= cos(0.35);
    float3 c = spiralGalaxy(G, 0.0);
    c += starLayer(p, 6.0 * dp, 7.0, 0.6 * dp, 0.8) * exp(-dot(G, G) * 2.5) * 0.8;
    return float4(c, clamp(maxc(c), 0.0, 1.0));
}
"""

private const val ANDROMEDA = """
float4 body(float2 p, float2 P) {
    // Seen nearly edge-on, with its two small companions.
    float2 G = rot2(P, 0.62);
    G.y /= cos(1.3);
    float3 c = spiralGalaxy(G, 1.7) * float3(1.0, 0.95, 0.9);
    c += ellipticalGalaxy((P - float2(0.1, 0.16)) / 0.18) * 0.8;
    c += ellipticalGalaxy(rot2(P - float2(-0.26, -0.36), 0.5) / float2(0.3, 0.16)) * 0.45;
    c += starLayer(p, 6.0 * dp, 8.0, 0.6 * dp, 0.82) * exp(-dot(G, G) * 2.0) * 0.6;
    return float4(c, clamp(maxc(c), 0.0, 1.0));
}
"""

private const val LOCAL_GROUP = """
float4 body(float2 p, float2 P) {
    // Two big spirals, the Milky Way and Andromeda, and a swarm of dwarf galaxies round them.
    float2 mw = float2(-0.28, -0.12);
    float2 m31 = float2(0.26, 0.16);
    float3 c = spiralGalaxy(rot2(P - mw, 0.4) / 0.04, 0.0) * 0.9;
    c += spiralGalaxy(rot2(P - m31, 0.62) / float2(0.05, 0.014), 1.7) * 0.9;
    c += float3(0.45, 0.4, 0.8) * (exp(-length(P - mw) * 5.0) + exp(-length(P - m31) * 5.0)) * 0.08;
    for (int i = 0; i < 40; i++) {
        float fi = float(i);
        float2 h = hash22(float2(fi, 4.2));
        float2 home = h.x < 0.5 ? mw : m31;
        float rr = 0.03 + 0.35 * pow(hash12(float2(fi, 8.1)), 1.5);
        float a = h.y * 6.28318 + time * 0.002 * (1.0 + h.x);
        float2 q = home + float2(cos(a), sin(a)) * rr;
        float d = length(P - q) * radius / dp;
        float size = 1.2 + 2.5 * hash12(float2(fi, 1.3));
        c += float3(1.0, 0.9, 0.78) * exp(-d * d / (size * size)) * 0.7;
    }
    return float4(c, clamp(maxc(c), 0.0, 1.0));
}
"""

private const val LANIAKEA = """
float4 body(float2 p, float2 P) {
    float rr = length(P);
    // The cosmic web: galaxies strung along filaments between great voids, clusters at the knots.
    float2 Pw = P + 0.22 * float2(fbm2(P * 2.0), fbm2(P * 2.0 + 5.0)) + float2(time * 0.003, 0.0);
    float2 w1 = worley2(Pw * 3.5);
    float2 w2 = worley2(Pw * 8.0 + 4.0);
    float keep = 0.25 + 0.9 * smoothstep(0.3, 0.65, fbm2(P * 5.0 + 2.0));
    float fil = (exp(-(w1.y - w1.x) / (0.03 + 0.05 * fbm2(P * 7.0))) * 0.9 + exp(-(w2.y - w2.x) / 0.035) * 0.4) * keep;
    float knots = exp(-w1.x * w1.x / 0.004) * 1.2 + exp(-w2.x * w2.x / 0.003) * 0.4;
    float env = 1.0 - smoothstep(0.8, 1.05, rr + 0.15 * (fbm2(P * 2.0) - 0.5));
    float inside = 0.25 + 0.75 * env;
    // Galaxies stream along the filaments toward the Great Attractor.
    float2 ga = P - float2(0.08, -0.06);
    float flow = pow(0.5 + 0.5 * sin(atan(ga.y, ga.x) * 30.0 + 3.0 * log(length(ga) + 0.02)), 10.0) * env * 0.12;
    float3 c = float3(1.0, 0.72, 0.42) * fil * inside * (0.5 + 0.6 * fbm2(P * 12.0));
    c += float3(0.85, 0.9, 1.0) * knots * inside;
    c += float3(1.0, 0.8, 0.55) * flow * fil;
    c += starLayer(p, 4.0 * dp, 9.0, 0.5 * dp, 0.6) * clamp(fil, 0.0, 1.0) * inside;
    c *= 1.0 - smoothstep(1.2, 1.7, rr);
    return float4(c, clamp(maxc(c), 0.0, 1.0));
}
"""

private const val UNIVERSE = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float ang = atan(P.y, P.x);
    // Everything we can see: the web of galaxies, deeper toward the edge, and at the edge the
    // afterglow of the Big Bang, mottled by the first ripples in the young universe.
    float2 Pw = P + 0.15 * float2(fbm2(P * 3.0), fbm2(P * 3.0 + 5.0));
    float2 w = worley2(Pw * 6.0);
    float2 w2 = worley2(Pw * 14.0 + 3.0);
    float keep = 0.3 + 0.9 * smoothstep(0.3, 0.65, fbm2(P * 8.0 + 2.0));
    float web = (exp(-(w.y - w.x) / 0.045) * 0.6 + exp(-(w2.y - w2.x) / 0.04) * 0.35) * keep;
    float3 c = float3(0.7, 0.65, 1.0) * web * (0.15 + 0.6 * rr) * (1.0 - smoothstep(0.88, 0.96, rr));
    float3 q = float3(cos(ang) * 9.0, sin(ang) * 9.0, rr * 4.0);
    float t = fbm3(q * 1.5);
    float3 cmb = mix(float3(0.25, 0.4, 0.95), float3(1.0, 0.5, 0.22), smoothstep(0.3, 0.7, t));
    cmb = mix(cmb, float3(1.0, 0.85, 0.6), smoothstep(0.65, 0.8, t));
    float shell = smoothstep(0.9, 0.975, rr) * (1.0 - smoothstep(1.0 - aa, 1.0 + aa, rr));
    c += cmb * shell * 0.95;
    c += float3(0.5, 0.35, 0.9) * exp(-pow((rr - 0.97) / 0.08, 2.0)) * 0.15;
    // Us, at the centre of our own view.
    c += float3(1.0, 0.95, 0.85) * (exp(-rr * rr / 0.00004) * 4.0 + exp(-rr * 50.0) * 0.3);
    float a = max(shell, clamp(maxc(c), 0.0, 1.0));
    a = max(a, 0.6 * (1.0 - smoothstep(0.96, 1.0, rr)));
    return float4(c, a);
}
"""

/** The program for [art], or null where it is drawn as a diagram instead. */
internal fun landmarkSource(art: Art): String? {
    val body = when (art) {
        Art.Proton -> PROTON
        Art.Nucleus -> NUCLEUS
        Art.Atom -> ATOM
        Art.Dna -> DNA
        Art.Virus -> VIRUS
        Art.BloodCell -> BLOOD_CELL
        Art.Sand -> SAND
        Art.Football -> FOOTBALL
        Art.Person -> PERSON
        Art.Whale -> WHALE
        Art.Eiffel -> EIFFEL
        Art.Burj -> BURJ
        Art.Everest -> EVEREST
        Art.City -> CITY
        Art.Hurricane -> HURRICANE
        Art.Moon -> MOON
        Art.Mars -> MARS
        Art.Earth -> EARTH
        Art.Saturn -> SATURN
        Art.Jupiter -> JUPITER
        Art.Sun -> SUN
        Art.OortCloud -> OORT
        Art.Orion -> ORION
        Art.MilkyWay -> MILKY_WAY
        Art.Andromeda -> ANDROMEDA
        Art.LocalGroup -> LOCAL_GROUP
        Art.Laniakea -> LANIAKEA
        Art.Universe -> UNIVERSE
        Art.Mercury, Art.Venus, Art.Uranus, Art.Neptune -> PLAIN_PLANET
        Art.Orbit -> return null
    }
    return BODY_HEADER + LANDMARK_LIB + body + BODY_MAIN
}

/** A landmark's colour, for its plain portrait and the drawing before Android 13. */
fun artTint(art: Art): Color = when (art) {
    Art.Nucleus, Art.BloodCell, Art.Mars -> Color(0xFFE0604A)
    Art.Dna, Art.Virus -> Color(0xFF9CC7FF)
    Art.Sand, Art.Burj, Art.Saturn -> Color(0xFFE8C890)
    Art.Hurricane, Art.Everest -> Color(0xFFE6ECF5)
    Art.OortCloud, Art.Laniakea -> Color(0xFFBFD4FF)
    Art.Orion -> Color(0xFFFF7A9A)
    Art.Andromeda -> Color(0xFFFFE6C0)
    Art.Mercury -> Color(0xFFA8A29A)
    Art.Venus -> Color(0xFFE8D2A0)
    Art.Uranus -> Color(0xFFA6E0E8)
    Art.Neptune -> Color(0xFF4F7BE0)
    else -> Color(0xFFEDEAF5)
}

/** How far, in radii, a landmark's light reaches: its drawing rectangle and fade. */
fun artReach(art: Art): Float = when (art) {
    Art.Sun -> 2.6f
    Art.Proton, Art.Atom, Art.Nucleus -> 2.3f
    Art.Hurricane, Art.Orion, Art.Laniakea, Art.Earth, Art.Mars -> 2.2f
    Art.Dna -> 2.6f
    else -> 2.0f
}

// ─────────────── Textured portraits (Solar System Scope maps, CC BY 4.0) ───────────────

private const val TEX_LIB = """
// Equirectangular map coordinates (0..1) of a direction on a sphere; longitude 0 faces us.
float2 equirect(float3 n) {
    return float2(atan(n.x, n.z) / 6.28318 + 0.5, 0.5 - asin(clamp(n.y, -1.0, 1.0)) / 3.14159);
}

// Undo the final tone curve, so a lit texture comes out in its own colours.
float3 untone(float3 x) { return -log(1.0 - clamp(x, float3(0.0), float3(0.985))) / 1.1; }
"""

private const val TEX_PLANET = """
uniform shader tex;
uniform float2 texSize;
uniform float spin;
uniform float tilt;
uniform float rough;
uniform float atmo;
uniform float3 atmoColor;
uniform float limb;

float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float4 s = sphere(P, aa);
    float rr = length(P);
    float3 L = normalize(float3(-0.6, 0.3, 0.75));
    float3 n = rotY(rotZ(s.xyz, tilt), -time * spin);
    float2 uv = equirect(n);
    float3 alb = tex.eval(uv * texSize).rgb;
    float lam = max(dot(s.xyz, L), 0.0);
    float lit = pow(lam, rough) * mix(1.0, 0.55 + 0.45 * s.z, limb);
    float3 surf = untone(alb * (0.015 + 1.08 * lit));
    surf += atmoColor * pow(1.0 - s.z, 3.0) * atmo * (0.15 + max(dot(s.xyz, L) + 0.2, 0.0));
    float3 halo = atmoColor * exp(-max(rr - 1.0, 0.0) * 30.0) * atmo * 0.5 * max(dot(normalize(float3(P, 0.0001)), L) + 0.3, 0.0) * step(1.0, rr);
    float3 c = surf * s.w + halo;
    return float4(c, max(s.w, clamp(maxc(halo), 0.0, 1.0)));
}
"""

private const val TEX_EARTH = """
uniform shader tex;
uniform float2 texSize;
uniform shader tex2;
uniform float2 tex2Size;
uniform shader tex3;
uniform float2 tex3Size;

float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float4 s = sphere(P, aa);
    float rr = length(P);
    float3 L = normalize(float3(-0.6, 0.3, 0.75));
    float3 n = rotY(rotZ(s.xyz, 0.41), -time * 0.04);
    float2 uv = equirect(n);
    float2 cuv = float2(uv.x - time * 0.0015, uv.y);
    float3 day = tex.eval(uv * texSize).rgb;
    float3 night = tex2.eval(uv * tex2Size).rgb;
    float cloud = tex3.eval(cuv * tex3Size).r;
    float lamR = dot(s.xyz, L);
    float lam = max(lamR, 0.0);
    float dayF = smoothstep(-0.12, 0.12, lamR);
    // Oceans glint; clouds drift over everything.
    float water = smoothstep(0.04, 0.14, day.b - max(day.r, day.g));
    float3 col = day * lam * 1.05;
    col += float3(1.0, 0.9, 0.75) * pow(max(dot(reflect(-L, s.xyz), float3(0.0, 0.0, 1.0)), 0.0), 40.0) * water * (1.0 - cloud) * 0.6;
    col = mix(col, float3(lam * 1.02), cloud);
    float3 surf = untone(col);
    // Cities on the night side.
    float3 lights = max(night - float3(0.08), float3(0.0)) * 2.2 * float3(1.0, 0.85, 0.6);
    surf += untone(lights) * (1.0 - dayF) * (1.0 - cloud * 0.85);
    surf += float3(0.3, 0.55, 1.0) * pow(1.0 - s.z, 3.0) * (0.15 + 1.2 * max(lamR + 0.2, 0.0));
    float3 halo = float3(0.3, 0.55, 1.0) * exp(-max(rr - 1.0, 0.0) * 30.0) * 0.5 * max(dot(normalize(float3(P, 0.0001)), L) + 0.3, 0.0) * step(1.0, rr);
    float3 c = surf * s.w + halo;
    return float4(c, max(s.w, clamp(maxc(halo), 0.0, 1.0)));
}
"""

private const val TEX_SATURN = """
uniform shader tex;
uniform float2 texSize;
uniform shader tex2;
uniform float2 tex2Size;

// The ring map runs from the inner C ring (74,500 km) to the A ring's edge.
float4 ringAt(float r) {
    float u = (r - 0.531) / 0.469;
    if (u < 0.0 || u > 1.0) return float4(0.0);
    float2 ruv = float2(u, 0.5);
    float4 t = tex2.eval(ruv * tex2Size);
    return float4(t.rgb / max(t.a, 0.001), t.a);
}

float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float3 L = normalize(float3(-0.7, 0.35, 0.6));
    float2 Q = rot2(P, 0.3);
    float inc = 0.42;
    float3 N = float3(0.0, cos(inc), sin(inc));
    float Rp = 0.43;
    float zr = -Q.y * N.y / N.z;
    float3 pr = float3(Q, zr);
    float rring = length(pr);
    float q2 = dot(Q, Q) / (Rp * Rp);
    float pcov = 1.0 - smoothstep(1.0 - aa / Rp, 1.0 + aa / Rp, sqrt(q2));
    float zp = Rp * sqrt(max(1.0 - q2, 0.0));
    float3 n = float3(Q / Rp, zp / Rp);
    float3 nb = rotY(rotX(n, -inc), -time * 0.05);
    float2 uv = equirect(nb);
    float3 pcol = tex.eval(uv * texSize).rgb;
    float lamP = max(dot(n, L), 0.0);
    float3 sp = float3(Q, zp);
    float u = -dot(sp, N) / dot(L, N);
    float ringShadow = u > 0.0 ? ringAt(length(sp + L * u)).a : 0.0;
    float3 planet = untone(pcol * (0.015 + lamP * 1.08) * (0.6 + 0.4 * n.z) * (1.0 - 0.75 * ringShadow));
    float4 rg = ringAt(rring);
    float ro = rg.a * (1.0 - smoothstep(1.0, 1.0 + aa, rring));
    float tl = dot(pr, L);
    float shadowed = (tl < 0.0 && length(pr - tl * L) < Rp) ? 1.0 : 0.0;
    float3 ring = untone(rg.rgb * 0.95 * (1.0 - 0.92 * shadowed));
    float3 c;
    float a;
    if (zr > zp) {
        c = ring * ro + planet * pcov * (1.0 - ro);
        a = ro + pcov * (1.0 - ro);
    } else {
        c = planet * pcov + ring * ro * (1.0 - pcov);
        a = pcov + ro * (1.0 - pcov);
    }
    return float4(c, a);
}
"""

private const val TEX_SUN = """
uniform shader tex;
uniform float2 texSize;

float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float4 s = sphere(P, aa);
    float3 n = rotY(s.xyz, -time * 0.01);
    float2 uv = equirect(n);
    float3 base = tex.eval(uv * texSize).rgb;
    float limb = 0.4 + 0.6 * pow(s.z, 0.5);
    // Granules boil over the map's larger patterns.
    float g = smoothstep(0.0, 0.8, voronoi3(n * 30.0));
    float3 col = untone(clamp(base * 1.1 * limb, 0.0, 1.0)) * (0.85 + 0.3 * (1.0 - g)) * 1.3;
    float h = max(rr - 1.0, 0.0);
    float ang = atan(P.y, P.x);
    float streamers = 0.6 + 0.8 * fbm2(float2(ang * 3.0, h * 2.0 - time * 0.05));
    float3 corona = float3(1.0, 0.6, 0.3) * exp(-h * 7.0) * 0.7 * streamers + float3(1.0, 0.8, 0.6) * exp(-h * 2.5) * 0.06;
    float prom = pow(ridge2(float2(ang * 8.0, h * 14.0 - time * 0.2)), 6.0) * exp(-h * 18.0) * step(1.0, rr);
    corona += float3(1.0, 0.3, 0.22) * prom * 1.6;
    float3 c = corona * (1.0 - s.w) + col * s.w;
    return float4(c, max(s.w, clamp(maxc(c), 0.0, 1.0)));
}
"""

// Before a planet's map has loaded: a lit sphere in its colour, with faint bands.
private const val PLAIN_PLANET = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float4 s = sphere(P, aa);
    float3 L = normalize(float3(-0.6, 0.3, 0.75));
    float lam = max(dot(s.xyz, L), 0.0);
    float bands = 0.9 + 0.1 * sin(s.y * 14.0 + 2.0 * fbm3(s.xyz * 3.0));
    float3 col = accent * bands * (0.02 + lam * 1.1);
    col += accent * pow(1.0 - s.z, 3.0) * 0.2;
    return float4(col * s.w, s.w);
}
"""

/** A textured program, the maps it samples (by uniform name), and its own float uniforms. */
class TexSpec(val key: String, val source: String, val maps: List<Pair<String, Tex>>, val floats: List<Pair<String, FloatArray>>)

private val texPlanetSource by lazy { BODY_HEADER + LANDMARK_LIB + TEX_LIB + TEX_PLANET + BODY_MAIN }

private fun planet(t: Tex, spin: Float, tilt: Float = 0f, rough: Float = 1f, atmo: Float = 0f, atmoColor: FloatArray = floatArrayOf(0f, 0f, 0f), limb: Float = 0f) =
    TexSpec(
        "tex:planet", texPlanetSource, listOf("tex" to t),
        listOf(
            "spin" to floatArrayOf(spin), "tilt" to floatArrayOf(tilt), "rough" to floatArrayOf(rough),
            "atmo" to floatArrayOf(atmo), "atmoColor" to atmoColor, "limb" to floatArrayOf(limb),
        ),
    )

private val specs: Map<Art, TexSpec> by lazy {
    mapOf(
        Art.Moon to planet(Tex.Moon, 0.005f, rough = 0.75f),
        Art.Mercury to planet(Tex.Mercury, 0.01f, rough = 0.75f),
        Art.Venus to planet(Tex.Venus, 0.004f, atmo = 0.6f, atmoColor = floatArrayOf(1f, 0.85f, 0.6f), limb = 0.6f),
        Art.Mars to planet(Tex.Mars, 0.04f, tilt = 0.44f, atmo = 0.25f, atmoColor = floatArrayOf(1f, 0.6f, 0.45f)),
        Art.Jupiter to planet(Tex.Jupiter, 0.06f, tilt = 0.05f, atmo = 0.12f, atmoColor = floatArrayOf(1f, 0.9f, 0.8f), limb = 1f),
        Art.Uranus to planet(Tex.Uranus, 0.05f, tilt = 1.71f, atmo = 0.3f, atmoColor = floatArrayOf(0.6f, 0.9f, 1f), limb = 1f),
        Art.Neptune to planet(Tex.Neptune, 0.05f, tilt = 0.49f, atmo = 0.35f, atmoColor = floatArrayOf(0.4f, 0.6f, 1f), limb = 1f),
        Art.Earth to TexSpec(
            "tex:earth", BODY_HEADER + LANDMARK_LIB + TEX_LIB + TEX_EARTH + BODY_MAIN,
            listOf("tex" to Tex.EarthDay, "tex2" to Tex.EarthNight, "tex3" to Tex.EarthClouds), emptyList(),
        ),
        Art.Saturn to TexSpec(
            "tex:saturn", BODY_HEADER + LANDMARK_LIB + TEX_LIB + TEX_SATURN + BODY_MAIN,
            listOf("tex" to Tex.Saturn, "tex2" to Tex.SaturnRing), emptyList(),
        ),
        Art.Sun to TexSpec("tex:sun", BODY_HEADER + LANDMARK_LIB + TEX_LIB + TEX_SUN + BODY_MAIN, listOf("tex" to Tex.Sun), emptyList()),
    )
}

/** The textured portrait for [art], where there is one. */
fun texSpec(art: Art): TexSpec? = specs[art]

// Planet Nine: Neptune's map recoloured into a colder, paler world, lit by a far-off Sun.
private const val TEX_ICE_GIANT = """
uniform shader tex;
uniform float2 texSize;

float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float3 c = float3(0.0);
    float3 L = normalize(float3(0.75, 0.55, 0.38));
    if (context > 0.5) {
        // The Sun, hundreds of times farther away than from Earth: a bright star.
        float2 d = P - float2(3.6, 3.0);
        float dl = length(d);
        float spk = exp(-abs(d.x) * 30.0) * exp(-abs(d.y) * 2.0) + exp(-abs(d.y) * 30.0) * exp(-abs(d.x) * 2.0);
        c += float3(1.0, 0.95, 0.85) * (2.2 * exp(-dl * 9.0) + 0.06 / (1.0 + dl * dl * 3.0) + spk * 0.5);
    }
    float4 s = sphere(P, aa);
    float3 n = rotY(rotZ(s.xyz, 0.3), -time * 0.03);
    float3 m = tex.eval(equirect(n) * texSize).rgb;
    float g = clamp((dot(m, float3(0.3, 0.45, 0.25)) - 0.18) / 0.45, 0.0, 1.0);
    float3 alb = mix(float3(0.22, 0.34, 0.46), float3(0.88, 0.94, 0.98), smoothstep(0.05, 0.95, g));
    alb = mix(alb, accent * 0.9, 0.15);
    float lamR = dot(s.xyz, L);
    float lam = max(lamR, 0.0);
    float3 surf = untone(alb * (0.012 + 1.05 * pow(lam, 0.9) * (0.6 + 0.4 * s.z)));
    surf += float3(0.55, 0.8, 1.0) * pow(1.0 - s.z, 3.0) * (0.06 + 0.9 * max(lamR + 0.15, 0.0));
    float3 halo = float3(0.5, 0.75, 1.0) * exp(-max(rr - 1.0, 0.0) * 28.0) * 0.4 * max(dot(normalize(float3(P, 0.0001)), L) + 0.2, 0.0) * step(1.0, rr);
    c = c * (1.0 - s.w) + surf * s.w + halo;
    return float4(c, max(s.w, clamp(maxc(c), 0.0, 1.0)));
}
"""

// A rogue planet: a gas giant with no sun. Its belts glow faintly with its own heat, starlight
// grazes its rim, and its aurorae burn on.
private const val TEX_ROGUE = """
uniform shader tex;
uniform float2 texSize;

float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float4 s = sphere(P, aa);
    float3 nt = rotX(s.xyz, -0.5);
    float3 n = rotY(nt, -time * 0.04);
    float3 m = tex.eval(equirect(n) * texSize).rgb;
    float lum = dot(m, float3(0.3, 0.5, 0.2));
    float3 L = normalize(float3(-0.7, 0.25, 0.4));
    float lam = max(dot(s.xyz, L), 0.0);
    // Faint starlight from one side, enough to show the bands.
    float3 surf = untone(m * (0.02 + 0.16 * lam));
    // Heat from inside: the thin, dark belts let it out.
    float heat = pow(clamp(1.0 - lum * 1.3, 0.0, 1.0), 2.0);
    surf += float3(0.55, 0.12, 0.04) * heat * 0.26 * (0.5 + 0.5 * pow(s.z, 0.6));
    surf += float3(0.35, 0.5, 0.85) * pow(1.0 - s.z, 3.0) * (0.06 + 0.4 * lam);
    // Aurorae, powered by its own magnetic field.
    float lon = atan(n.z, n.x);
    float curtain = 0.5 + 0.5 * sin(lon * 6.0 + time * 0.7 + 4.0 * fbm2(float2(lon * 2.0, time * 0.1)));
    float oval = exp(-pow((abs(nt.y) - 0.88) / 0.04, 2.0));
    float3 aur = mix(float3(0.25, 1.0, 0.6), float3(0.9, 0.35, 0.8), smoothstep(0.88, 0.96, abs(nt.y)));
    surf += aur * oval * (0.5 + 0.5 * curtain) * 0.7;
    float out1 = step(1.0, rr);
    float3 c = float3(0.25, 1.0, 0.6) * exp(-max(rr - 1.0, 0.0) * 22.0) * smoothstep(0.7, 0.98, abs(P.y) / max(rr, 0.001)) * 0.4 * out1;
    c += float3(0.35, 0.5, 0.85) * exp(-max(rr - 1.0, 0.0) * 30.0) * 0.15 * max(dot(normalize(float3(P, 0.0001)), L) + 0.4, 0.0) * out1;
    c = c * (1.0 - s.w) + surf * s.w;
    return float4(c, max(s.w, clamp(maxc(c), 0.0, 1.0)));
}
"""

private val lookSpecs: Map<com.bestiary.model.Look, TexSpec> by lazy {
    mapOf(
        com.bestiary.model.Look.IcePlanet to TexSpec("tex:iceGiant", BODY_HEADER + LANDMARK_LIB + TEX_LIB + TEX_ICE_GIANT + BODY_MAIN, listOf("tex" to Tex.Neptune), emptyList()),
        com.bestiary.model.Look.RoguePlanet to TexSpec("tex:rogue", BODY_HEADER + LANDMARK_LIB + TEX_LIB + TEX_ROGUE + BODY_MAIN, listOf("tex" to Tex.Jupiter), emptyList()),
    )
}

/** The textured portrait for a specimen's [look], where there is one; the procedural one stands in while its map loads. */
fun lookTexSpec(look: com.bestiary.model.Look): TexSpec? = lookSpecs[look]
