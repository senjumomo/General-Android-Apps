package com.bestiary.render

import com.bestiary.model.Look

/*
 * GPU portraits of everything that is not a black hole.
 *
 * Each look supplies `float4 body(float2 p, float2 P)`: p is the pixel, P the same point in units
 * of the body's radius (y up). It returns light over a transparent background (rgb) and coverage (a).
 * With `context` on (the specimen page) a body may paint its surroundings; in the scale dive it
 * draws only itself. With `bgOn` the starfield is painted behind, and bodies that bend or double
 * the light behind them can sample it through bgAt().
 */

internal const val BODY_HEADER = """
uniform float2 origin;
uniform float radius;
uniform float time;
uniform float dp;
uniform float bgOn;
uniform float context;
uniform float3 accent;
// > 0: fade everything out by this distance from the centre (in body radii), so the
// portrait has no hard edge where its drawing rectangle ends.
uniform float edge;
""" + AGSL_LIB + """
// bgOn 1: the full backdrop is painted. 0.5: only a patch of stars, added over the scene, so
// a body that bends light has something to bend in the scale dive. 0: nothing.
float3 bgAt(float2 p) {
    if (bgOn > 0.75) return backdrop(p, dp);
    if (bgOn > 0.25) return starfield(p, dp) * 1.4;
    return float3(0.0);
}

// Unit sphere at P: surface normal (xyz) and antialiased coverage (w).
float4 sphere(float2 P, float aa) {
    float rr = length(P);
    float z = sqrt(max(1.0 - rr * rr, 0.0));
    return float4(P.x, P.y, z, 1.0 - smoothstep(1.0 - aa, 1.0 + aa, rr));
}

// A dipole's field lines are the curves r = L sin²θ; draw a family of them.
float fieldLines(float2 P, float2 axis, float spacing, float width) {
    float rr = max(length(P), 0.0001);
    float c = dot(P, axis) / rr;
    float s2 = max(1.0 - c * c, 0.0001);
    float L = rr / s2;
    float x = log(L) / log(spacing);
    float d = abs(fract(x + 0.5) - 0.5);
    float w = width * 1.4 / rr;
    return (1.0 - smoothstep(w * 0.35, w, d)) * smoothstep(1.02, 1.3, rr) * (1.0 - smoothstep(7.0, 10.0, L));
}

float voronoi3(float3 x) {
    float3 i = floor(x);
    float3 f = fract(x);
    float d = 8.0;
    for (int k = 0; k < 3; k++) {
        for (int j = 0; j < 3; j++) {
            for (int l = 0; l < 3; l++) {
                float3 g = float3(float(l) - 1.0, float(j) - 1.0, float(k) - 1.0);
                float3 o = hash33(i + g);
                o = 0.5 + 0.42 * sin(time * 0.18 + 6.2831 * o);
                float3 r = g + o - f;
                d = min(d, dot(r, r));
            }
        }
    }
    return sqrt(d);
}

float3 smallGalaxy(float2 G) {
    float rg = length(G);
    float ag = atan(G.y, G.x);
    float arm = pow(0.5 + 0.5 * cos(2.0 * (ag - 2.3 * log(rg + 0.06))), 2.0);
    return float3(1.0, 0.86, 0.66) * exp(-rg * rg * 30.0) * 1.8
         + float3(0.7, 0.8, 1.0) * exp(-rg * 3.0) * arm * 0.6 * (1.0 - smoothstep(0.6, 1.0, rg));
}
"""

internal const val BODY_MAIN = """
half4 main(float2 p) {
    float2 P = (p - origin) / radius;
    P.y = -P.y;
    float4 o = body(p, P);
    float a = clamp(o.a, 0.0, 1.0);
    float3 c = o.rgb + bgAt(p) * (1.0 - a);
    if (bgOn > 0.75) a = 1.0;
    c = tonemap(max(c, float3(0.0)) * 1.1);
    c += (hash12(p + fract(time * 7.0) * 61.0) - 0.5) / 255.0 * a;
    if (edge > 0.0) {
        float v = 1.0 - smoothstep(0.55 * edge, 0.97 * edge, length(P));
        c *= v;
        a *= v;
    }
    return half4(c, a);
}
"""

private const val PULSAR = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float3 c = float3(0.0);
    float tilt = 0.4;
    // The magnetic axis sits 50 degrees off the spin axis and sweeps round with it.
    float th = time * 2.4;
    float3 m = float3(sin(0.87) * cos(th), cos(0.87), sin(0.87) * sin(th));
    float2 m2 = rot2(m.xy, tilt);
    float ml = max(length(m2), 0.001);
    float2 ax = m2 / ml;
    float3 m3 = float3(m2, m.z);
    if (context > 0.5) {
        // The Crab Nebula: synchrotron haze inside, red filaments of shed gas outside.
        float2 N = rot2(P, -tilt) / 7.5;
        float2 Ne = float2(N.x * 0.78, N.y * 1.02);
        float re = length(Ne) + 0.18 * (fbm2(N * 2.5 + 1.0) - 0.5);
        float env = 1.0 - smoothstep(0.62, 1.0, re);
        c += float3(0.42, 0.58, 1.0) * (exp(-re * 2.4) * 0.6 + exp(-re * 1.2) * 0.16) * env * (0.7 + 0.6 * fbm2(N * 5.0 - 2.0));
        float f = ridge2(N * 6.5 + float2(time * 0.003, 0.0));
        float fil = pow(f, 9.0) * smoothstep(0.2, 0.8, re) * env;
        c += mix(float3(1.0, 0.3, 0.18), float3(1.0, 0.75, 0.45), pow(f, 6.0)) * fil * 2.6;
        // The pulsar's wind: a tilted ring and a jet along the spin axis.
        float2 S = rot2(P, -tilt);
        float2 T = float2(S.x, S.y / 0.36);
        float tr = length(T);
        float ta = atan(T.y, T.x);
        float tor = exp(-pow((tr - 2.7) / 0.45, 2.0)) * (0.55 + 0.45 * sin(ta * 3.0 + time * 0.8)) * (0.6 + 0.4 * fbm2(T * 1.5 - time * 0.1));
        c += float3(0.7, 0.85, 1.0) * tor * 0.9;
        float jw = 0.22 + 0.07 * abs(S.y);
        float jt = exp(-pow(S.x / jw, 2.0)) * exp(-abs(S.y) / 3.2) * smoothstep(1.0, 1.7, abs(S.y));
        c += float3(0.6, 0.8, 1.0) * jt * (0.4 + 0.8 * fbm2(float2(S.y * 1.4 - time * 1.5, S.x * 2.0)));
    }
    // Lighthouse beams.
    float along = dot(P, ax);
    float perp = length(P - ax * along);
    float aal = abs(along);
    float bw = 0.08 + 0.1 * max(aal - 1.0, 0.0);
    float beam = exp(-pow(perp / bw, 2.0)) * exp(-aal / (1.5 + 5.0 * ml)) * smoothstep(0.95, 1.5, aal);
    float flash = pow(abs(m.z), 10.0);
    c += float3(0.72, 0.86, 1.0) * beam * (0.6 + 0.4 * ml) * 0.8;
    c += float3(0.8, 0.9, 1.0) * flash * exp(-rr * 0.9) * 0.8;
    c += float3(0.45, 0.7, 1.0) * fieldLines(P, ax, 1.55, 0.05) * exp(-rr / 2.6) * 0.55;
    c += float3(0.55, 0.75, 1.0) * exp(-max(rr - 1.0, 0.0) * 2.6) * 0.75 * step(1.0, rr);
    // The star: blue-white, hottest at its magnetic poles.
    float4 s = sphere(P, aa);
    float cap = pow(abs(dot(s.xyz, normalize(m3))), 40.0);
    float3 surf = mix(float3(0.55, 0.72, 1.0), float3(1.0), pow(s.z, 0.7)) * (0.95 + 0.2 * fbm3(rotY(s.xyz, th) * 5.0));
    surf += float3(1.0) * cap * 2.0;
    c = c * (1.0 - s.w) + surf * 1.4 * s.w;
    return float4(c, max(s.w, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val MAGNETAR = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float th = time * 0.8;
    float3 m = float3(sin(0.5) * cos(th), cos(0.5), sin(0.5) * sin(th));
    float2 ax = normalize(rot2(m.xy, 0.25));
    float3 c = float3(0.0);
    float ft = mod(time, 7.0);
    float burst = exp(-ft * 1.3);
    if (context > 0.5) c += accent * 0.08 * exp(-rr / 5.0);
    // Field lines, twisted, with charge streaming along them.
    float rr2 = max(rr, 0.001);
    float al = dot(P, ax) / rr2;
    float twist = 0.12 * sin(al * 3.0 + time * 0.4);
    float fl = fieldLines(P, normalize(ax + float2(-ax.y, ax.x) * twist), 1.45, 0.06);
    float flow = 0.55 + 0.45 * sin(log(rr2) * 9.0 - time * 3.0 + al * 4.0);
    c += mix(accent, float3(1.0, 0.85, 1.0), 0.3) * fl * exp(-rr / 3.4) * (0.6 + 0.6 * flow) * (1.0 + burst * 2.0);
    // A starquake's flare, every few seconds.
    float rt = 1.0 + ft * 2.2;
    c += mix(accent, float3(1.0), 0.5) * exp(-pow((rr - rt) / (0.08 + ft * 0.05), 2.0)) * burst * 1.4;
    c += accent * exp(-max(rr - 1.0, 0.0) * 2.2) * (0.5 + 1.6 * burst) * step(1.0, rr);
    // The crust: cracked, the cracks glowing.
    float4 s = sphere(P, aa);
    float3 n = rotY(s.xyz, th);
    float crack = pow(ridge3(n * 3.2), 4.0);
    float3 surf = mix(float3(0.62, 0.55, 0.85), float3(0.95, 0.92, 1.0), pow(s.z, 0.6)) * 0.9;
    surf += mix(float3(1.0, 0.35, 0.75), float3(1.0, 0.85, 0.6), crack) * crack * (1.4 + 2.0 * burst);
    c = c * (1.0 - s.w) + surf * 1.3 * s.w;
    return float4(c, max(s.w, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val WHITE_DWARF = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float3 c = float3(0.0);
    if (context > 0.5) {
        // Sirius A, its far brighter companion, just off to the side.
        float2 d = P - float2(-5.2, 4.2);
        float dl = length(d);
        float sp = exp(-abs(d.x) * 7.0) * exp(-abs(d.y) * 0.35) + exp(-abs(d.y) * 7.0) * exp(-abs(d.x) * 0.35);
        c += float3(0.85, 0.92, 1.0) * (2.5 * exp(-dl * 1.6) + 0.35 / (1.0 + dl * dl * 0.4) + sp * 0.35);
    }
    float4 s = sphere(P, aa);
    float3 surf = float3(0.86, 0.93, 1.0) * (0.75 + 0.25 * pow(s.z, 0.5)) * 1.8;
    float out1 = step(1.0, rr);
    c += float3(0.7, 0.82, 1.0) * (exp(-max(rr - 1.0, 0.0) * 1.6) * 0.9 + 0.12 / (rr * rr + 0.01)) * out1;
    float spk = exp(-abs(P.x) * 9.0) * exp(-abs(P.y) * 0.45) + exp(-abs(P.y) * 9.0) * exp(-abs(P.x) * 0.45);
    c += float3(0.8, 0.9, 1.0) * spk * 0.35 * out1;
    c = c * (1.0 - s.w) + surf * s.w;
    return float4(c, max(s.w, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val SUPERGIANT = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float2 dir = P / max(rr, 0.0001);
    // No sharp surface: the edge is ragged.
    float edge = 1.0 + 0.035 * (fbm2(dir * 2.2 + time * 0.03) - 0.5);
    float rs = rr / edge;
    float3 c = float3(0.0);
    float envR = context > 0.5 ? 1.0 : 0.35;
    // A dusty envelope of gas it has shed.
    float plume = fbm2(P * 2.0 + float2(time * 0.02, -time * 0.015));
    float dust = fbm2(P * 3.7 - 2.0);
    float halo = exp(-max(rs - 1.0, 0.0) * (1.8 / envR)) * (0.18 + 0.7 * plume * plume);
    halo *= 1.0 - 0.6 * smoothstep(0.5, 0.75, dust) * envR;
    c += float3(1.0, 0.34, 0.12) * halo * 0.9 * step(1.0, rs);
    float s = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, rs);
    float z = sqrt(max(1.0 - rs * rs, 0.0));
    float3 n = rotY(float3(P.x / edge, P.y / edge, z), time * 0.01);
    // Convection cells the size of planetary orbits, and two giant hot spots.
    float3 warpN = n * 1.8 + 0.35 * float3(fbm3(n * 3.0), fbm3(n * 3.0 + 7.0), fbm3(n * 3.0 + 13.0));
    float cells = 1.0 - smoothstep(0.0, 0.9, voronoi3(warpN));
    float fine = fbm3(n * 6.0 + time * 0.02);
    float spot = exp(-pow(length(n - normalize(float3(0.35, 0.3, 0.9))) / 0.38, 2.0))
               + 0.7 * exp(-pow(length(n - normalize(float3(-0.5, -0.4, 0.75))) / 0.3, 2.0));
    float T = clamp(-0.05 + 0.6 * cells + 0.4 * fine + 0.35 * spot, 0.0, 1.2);
    float3 hotc = T < 0.5 ? mix(float3(0.28, 0.03, 0.01), float3(1.0, 0.3, 0.06), T / 0.5)
                          : mix(float3(1.0, 0.3, 0.06), float3(1.0, 0.78, 0.45), (T - 0.5) / 0.7);
    float3 surf = hotc * (0.22 + 0.78 * pow(z, 0.8)) * 1.6;
    c = c * (1.0 - s) + surf * s;
    return float4(c, max(s, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val QUARK_STAR = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float out1 = step(1.0, rr);
    float3 c = float3(0.0);
    // So dense that it bends starlight into a ring around itself.
    float E = 1.45;
    float2 q = origin + (p - origin) * (1.0 - E * E / max(rr * rr, 1.0));
    c += (bgAt(q) * 1.6 - bgAt(p)) * out1;
    c += mix(accent, float3(1.0), 0.5) * exp(-pow((rr - E) / 0.05, 2.0)) * 0.22 * out1;
    // A corona of hot plasma, flaring.
    float2 dir = P / max(rr, 0.0001);
    float fl = pow(fbm2(dir * 2.5 + float2(time * 0.15, rr * 1.5 - time * 0.6)), 3.0);
    c += mix(accent, float3(1.0, 0.92, 1.0), 0.35) * (exp(-max(rr - 1.0, 0.0) * 4.5) * (0.7 + 2.2 * fl) + 0.05 / (rr * rr)) * out1;
    // Strange matter: free quarks in three colour charges, churning until they blur to white.
    float4 s = sphere(P, aa);
    float3 n = rotY(s.xyz, time * 0.4);
    float3 w = n * 3.0 + 0.6 * float3(fbm3(n * 2.0 + time * 0.1), fbm3(n * 2.0 + 5.0), fbm3(n * 2.0 - 3.0 + time * 0.07));
    float3 q3 = float3(fbm3(w + time * 0.17), fbm3(w + 11.0 - time * 0.13), fbm3(w + 23.0 + time * 0.11));
    float3 charge = pow(q3 / max(maxc(q3), 0.001), float3(4.0));
    float heat = fbm3(w * 1.7 - time * 0.2);
    float3 surf = mix(mix(float3(1.0, 0.95, 1.0), accent, 0.45) * (0.75 + 0.6 * heat), charge * 1.3 + 0.1, 0.13) * (0.4 + 0.8 * pow(s.z, 0.6)) * 1.35;
    surf = mix(surf, mix(accent, float3(1.0), 0.5) * 2.2, pow(1.0 - s.z, 5.0));
    surf += float3(1.0) * pow(noise3(n * 40.0 + float3(0.0, 0.0, time * 4.0)), 16.0) * 4.0;
    c = c * (1.0 - s.w) + surf * s.w;
    return float4(c, max(s.w, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val BOSON_STAR = """
float4 body(float2 p, float2 P) {
    float rr = length(P);
    float R = 1.15;
    float h = sqrt(max(R * R - rr * rr, 0.0));
    // A single quantum wave the size of a star, seen through: march through its glow.
    float3 c = float3(0.0);
    float breathe = 0.5 * sin(time * 0.9);
    float dz = 2.0 * h / 14.0;
    for (int i = 0; i < 14; i++) {
        float z = -h + (float(i) + 0.5) * dz;
        float3 v = rotY(rotX(float3(P, z), 0.5), time * 0.25);
        float r3 = max(length(v), 0.001);
        float kr = r3 * 10.5 + breathe;
        float j0 = sin(kr) / kr;
        float lobes = 0.55 + 0.45 * (v.x * v.x - v.y * v.y + 0.6 * v.z * v.y) / (r3 * r3);
        float dens = j0 * j0 * (1.0 + 30.0 * r3 * r3) * mix(1.0, lobes, smoothstep(0.1, 0.4, r3)) * (1.0 - smoothstep(0.85, R, r3));
        float3 col = mix(float3(0.9, 1.0, 1.0), accent, smoothstep(0.0, 0.7, r3));
        col = mix(col, float3(0.55, 0.6, 1.0), smoothstep(0.6, 1.05, r3));
        c += col * dens * dz;
    }
    c *= 3.4;
    c += float3(1.0) * pow(clamp(maxc(c), 0.0, 3.0) / 3.0, 3.0) * 1.5;
    // Starlight passing through is drawn towards the middle.
    float2 q = origin + (p - origin) * (1.0 - 0.35 * exp(-rr * rr * 1.2));
    c += bgAt(q) - bgAt(p);
    return float4(c, clamp(maxc(c) * 0.9, 0.0, 1.0));
}
"""

private const val GRAVASTAR = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float out1 = step(1.0, rr);
    float3 c = float3(0.0);
    // As compact as a black hole: starlight wraps round it.
    float E = 1.6;
    float2 q = origin + (p - origin) * (1.0 - E * E / max(rr * rr, 1.0));
    float mag = min(1.0 / max(abs(1.0 - pow(E / max(rr, 1.0), 4.0)), 0.3), 2.5);
    c += (bgAt(q) * mag - bgAt(p)) * out1;
    c += mix(accent, float3(1.0), 0.4) * exp(-pow((rr - 1.3) / 0.03, 2.0)) * 0.5 * out1;
    c += accent * exp(-max(rr - 1.0, 0.0) * 6.0) * 0.3 * out1;
    // A thin shell of exotic matter where a horizon would be: seen edge-on it brightens.
    float4 s = sphere(P, aa);
    float zi = sqrt(max(0.94 * 0.94 - rr * rr, 0.0));
    float path = (s.z - zi) / 0.06;
    float3 n = rotY(s.xyz, time * 0.12);
    float lattice = pow(ridge3(n * 5.0 + float3(0.0, time * 0.15, 0.0)), 5.0);
    float shimmer = 0.6 + 0.8 * fbm3(n * 3.0 - time * 0.2);
    float3 shell = mix(accent, float3(0.9, 1.0, 1.0), 0.35) * (path * 0.18 * shimmer + lattice * 0.9);
    // Inside, empty space pushing outward: dark, with a faint glow of vacuum energy.
    float inner = 1.0 - smoothstep(0.94 - aa, 0.94 + aa, rr);
    float3 vac = float3(0.004, 0.008, 0.02) + accent * 0.12 * pow(fbm2(P * 2.2 + time * 0.06), 2.0) * (1.0 - rr * rr);
    float3 surf = shell + vac * inner;
    c = c * (1.0 - s.w) + surf * s.w;
    return float4(c, max(s.w, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val ROGUE_PLANET = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float4 s = sphere(P, aa);
    float3 nt = rotX(s.xyz, -0.55);
    float3 n = rotY(nt, time * 0.05);
    // No sun: just the faint heat of its own interior, and starlight on its rim.
    float band = 0.5 + 0.5 * sin(n.y * 9.0 + 2.0 * fbm3(n * 2.5 + time * 0.01));
    float3 surf = float3(0.012, 0.016, 0.026);
    surf += float3(0.42, 0.1, 0.05) * band * 0.08 * (0.4 + 0.6 * s.z);
    surf += float3(0.35, 0.5, 0.8) * pow(1.0 - s.z, 3.0) * 0.22;
    // Aurorae, powered by its own magnetic field.
    float lon = atan(n.z, n.x);
    float curtain = 0.5 + 0.5 * sin(lon * 5.0 + time * 0.7 + 4.0 * fbm2(float2(lon * 2.0, time * 0.1)));
    float oval = exp(-pow((abs(nt.y) - 0.9) / 0.05, 2.0));
    surf += mix(float3(0.25, 1.0, 0.6), float3(0.9, 0.35, 0.8), smoothstep(0.9, 0.97, abs(nt.y))) * oval * (0.6 + 0.4 * curtain) * 0.5;
    float out1 = step(1.0, rr);
    float3 c = float3(0.25, 1.0, 0.6) * exp(-max(rr - 1.0, 0.0) * 30.0) * smoothstep(0.75, 0.98, P.y / max(rr, 0.001)) * 0.35 * out1;
    c += float3(0.3, 0.45, 0.7) * exp(-max(rr - 1.0, 0.0) * 30.0) * 0.12 * out1;
    c = c * (1.0 - s.w) + surf * s.w;
    return float4(c, max(s.w, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val ICE_PLANET = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float3 c = float3(0.0);
    float3 L = normalize(float3(0.75, 0.55, 0.38));
    if (context > 0.5) {
        // The Sun, hundreds of times farther away than from Earth: a bright star.
        float2 d = P - float2(3.6, 3.0);
        float dl = length(d);
        c += float3(1.0, 0.95, 0.85) * (1.8 * exp(-dl * 9.0) + 0.06 / (1.0 + dl * dl * 3.0));
    }
    float4 s = sphere(P, aa);
    float3 n = rotY(s.xyz, time * 0.04);
    float lam = max(dot(s.xyz, L), 0.0);
    float bands = 0.5 + 0.5 * sin(n.y * 10.0 + 2.2 * fbm3(n * 2.2));
    float3 base = mix(float3(0.42, 0.56, 0.68), float3(0.8, 0.9, 0.97), bands);
    float3 surf = base * (lam * 1.1 + 0.015);
    surf += float3(0.6, 0.8, 1.0) * pow(1.0 - s.z, 4.0) * (0.15 + 0.6 * lam);
    c += float3(0.5, 0.75, 1.0) * exp(-max(rr - 1.0, 0.0) * 28.0) * 0.25 * max(dot(normalize(float3(P, 0.0)), L), 0.0) * step(1.0, rr);
    c = c * (1.0 - s.w) + surf * s.w;
    return float4(c, max(s.w, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val OUMUAMUA = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float3 abc = float3(1.0, 0.16, 0.13);
    float a1 = time * 0.55;
    float a2 = time * 0.21;
    // It tumbles: take the view ray into its frame and hit the ellipsoid there.
    float3 o = rotX(rotZ(float3(P, -3.0), a1), a2);
    float3 d = rotX(rotZ(float3(0.0, 0.0, 1.0), a1), a2);
    float3 os = o / abc;
    float3 ds = d / abc;
    float A = dot(ds, ds);
    float B = 2.0 * dot(os, ds);
    float C = dot(os, os) - 1.0;
    float disc = B * B - 4.0 * A * C;
    float3 c = float3(0.0);
    if (context > 0.5) {
        // Stars smeared by how fast it is going.
        float3 sm = float3(0.0);
        for (int i = 0; i < 6; i++) { sm += bgAt(p + float2(float(i) * 3.0 * dp, float(i) * -1.2 * dp)); }
        c += sm / 6.0 - bgAt(p);
    }
    float cov = smoothstep(0.0, aa * 2.0, sqrt(max(disc, 0.0)) / A);
    if (disc > 0.0) {
        float t = (-B - sqrt(disc)) / (2.0 * A);
        float3 hit = o + d * t;
        float3 n = rotZ(rotX(normalize(hit / (abc * abc)), -a2), -a1);
        float3 L = normalize(float3(-0.45, 0.5, -0.74));
        float lam = max(dot(n, L), 0.0);
        float rough = fbm3(hit * float3(5.0, 14.0, 14.0));
        float3 rock = mix(float3(0.35, 0.18, 0.11), float3(0.7, 0.45, 0.3), rough);
        float spec = pow(max(dot(reflect(-L, n), float3(0.0, 0.0, -1.0)), 0.0), 12.0);
        float3 surf = rock * (lam * 1.6 + 0.07) + float3(0.9, 0.6, 0.4) * spec * 0.2;
        c = c * (1.0 - cov) + surf * cov;
    }
    return float4(c, max(cov, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val DARK_HALO = """
float4 body(float2 p, float2 P) {
    float rr = length(P);
    float3 c = float3(0.0);
    // Invisible mass, betrayed by how it bends the light behind it.
    float2 q = origin + (p - origin) * (1.0 + 0.12 / (rr * rr + 0.12));
    c += bgAt(q) - bgAt(p);
    float dens = 1.0 / (1.0 + pow(rr / 0.5, 2.0)) * (1.0 - smoothstep(0.8, 1.6, rr));
    float clump = fbm2(P * 3.2 + float2(time * 0.01, 0.0));
    float sub = pow(fbm2(P * 7.0 - 3.0), 4.0) * 2.0;
    c += accent * dens * (0.15 + 0.4 * clump + sub * 0.4) * 1.6;
    // The galaxy it holds.
    float2 G = rot2(P, 0.45) / 0.22;
    G.y /= 0.42;
    float rg = length(G);
    float ag = atan(G.y, G.x);
    float arm = pow(0.5 + 0.5 * cos(2.0 * (ag - 2.4 * log(rg + 0.08)) + time * 0.04), 2.5);
    float speck = 0.6 + 0.8 * noise2(G * 9.0);
    c += float3(1.0, 0.86, 0.65) * exp(-rg * rg * 9.0) * 2.0;
    c += float3(0.68, 0.8, 1.0) * exp(-rg * 1.4) * (0.15 + 0.85 * arm) * speck * 0.9 * (1.0 - smoothstep(1.0, 1.5, rg));
    return float4(c, clamp(maxc(c), 0.0, 1.0));
}
"""

private const val PRIMORDIAL = """
float4 body(float2 p, float2 P) {
    // A horizon the size of an atom, magnified here; its lensing reaches far wider.
    float R = 0.42;
    float E = 0.95;
    float aa = 1.5 / radius;
    float rr = length(P);
    float2 dir = P / max(rr, 0.0001);
    float out1 = step(R, rr);
    // Point-lens mapping: each pixel sees the sky at rr - E^2 / rr, so a ring of
    // stars piles up at the Einstein radius and the sky inside it turns over.
    float k = 1.0 - E * E / max(rr * rr, 0.0001);
    float2 q = origin + (p - origin) * k;
    float mag = 1.0 / max(abs(1.0 - pow(E / max(rr, 0.0001), 4.0)), 0.25);
    float3 c = (bgAt(q) * min(mag, 3.0) - bgAt(p)) * out1;
    c += float3(0.75, 0.85, 1.0) * exp(-abs(rr - E) * 14.0) * 0.08 * out1;
    // Hawking radiation: a flickering glow at the horizon.
    float tick = floor(time * 18.0);
    float flick = hash12(float2(tick, 3.0));
    float spark = pow(noise2(dir * 3.0 + float2(tick * 1.7, tick * 0.37)), 10.0) * 8.0;
    c += float3(0.7, 0.85, 1.0) * exp(-max(rr - R, 0.0) * 14.0) * out1 * (0.35 + 0.5 * flick + spark);
    float s = 1.0 - smoothstep(R - aa, R + aa, rr);
    c *= 1.0 - s;
    return float4(c, max(s, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val WHITE_HOLE = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float2 dir = P / max(rr, 0.0001);
    float lr = log(max(rr, 1.0));
    // Everything pours out; nothing gets in.
    float s1 = noise3(float3(dir * 3.5, lr * 2.5 - time * 1.3));
    float s2 = noise3(float3(dir * 7.0 + 4.0, lr * 4.0 - time * 2.1));
    float flow = pow(s1, 3.0) * 1.6 + pow(s2, 4.0) * 1.2;
    float fall = exp(-(rr - 1.0) * 0.85);
    float out1 = step(1.0, rr);
    float3 c = mix(float3(0.7, 0.75, 1.0), float3(1.0), fall) * flow * fall * out1 * 1.6;
    c += float3(0.85, 0.9, 1.0) * (0.84 / (rr * rr)) * out1;
    float s = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, rr);
    c = c * (1.0 - s) + float3(4.0, 4.0, 4.4) * s;
    return float4(c, max(s, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val PLANCK_STAR = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float out1 = step(1.0, rr);
    float3 c = float3(0.0);
    // Seen from outside it is a black hole: a shadow, starlight wrapped round it.
    float E = 1.5;
    float2 q = origin + (p - origin) * (1.0 - E * E / max(rr * rr, 1.0));
    c += (bgAt(q) * 1.5 - bgAt(p)) * out1;
    c += float3(1.0, 0.85, 0.6) * exp(-pow((rr - 1.27) / 0.02, 2.0)) * 0.9 * out1;
    c += float3(1.0, 0.7, 0.4) * exp(-max(rr - 1.0, 0.0) * 7.0) * 0.18 * out1;
    // Every few seconds the core bounces and the energy escapes as a flash and a shell of light.
    float cycle = fract(time / 6.0);
    float flash = exp(-cycle * 18.0);
    float rt = 1.0 + cycle * 4.0;
    float fade = pow(1.0 - cycle, 1.5);
    float2 dir = P / max(rr, 0.0001);
    float ragged = 0.7 + 0.6 * fbm2(dir * 4.0 + float2(floor(time / 6.0) * 7.0, 0.0));
    c += mix(accent, float3(0.8, 0.9, 1.0), 0.4) * exp(-pow((rr - rt) / (0.03 + 0.05 * cycle), 2.0)) * fade * ragged * 2.0 * out1;
    c += float3(0.6, 0.75, 1.0) * exp(-pow((rr - rt * 0.85) / 0.25, 2.0)) * fade * 0.2 * out1;
    // Inside the shadow, the core: matter squeezed to the Planck density, glimpsed.
    float s = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, rr);
    float rc = 0.3 * (1.0 + 0.06 * sin(time * 3.1)) * (1.0 + 0.5 * flash);
    float cz = sqrt(max(1.0 - pow(rr / rc, 2.0), 0.0));
    float3 cn = rotY(float3(P / rc, cz), time * 0.8);
    float plasma = fbm3(cn * 3.0 + time * 0.5);
    float core = 1.0 - smoothstep(rc - aa, rc + aa, rr);
    float3 coreC = mix(float3(1.0, 0.75, 0.95), float3(1.0, 1.0, 1.0), plasma) * (2.0 + 1.5 * pow(cz, 0.5)) * (1.0 + 2.0 * flash);
    float glow = exp(-max(rr - rc, 0.0) * 7.0) * (1.0 - core);
    float spikes = (exp(-abs(P.x) * 40.0) + exp(-abs(P.y) * 40.0)) * exp(-rr * 4.0);
    float3 inside = float3(0.005, 0.003, 0.01) + mix(accent, float3(1.0, 0.6, 0.9), 0.5) * glow * (0.5 + 1.5 * flash);
    inside += float3(1.0, 0.85, 1.0) * spikes * (0.3 + 1.5 * flash);
    inside = inside * (1.0 - core) + coreC * core;
    c = c * (1.0 - s) + inside * s;
    c += float3(1.0) * flash * exp(-rr * 1.2) * 1.5;
    return float4(c, max(s, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val COSMIC_STRING = """
float4 body(float2 p, float2 P) {
    float2 dirL = float2(cos(1.08), sin(1.08));
    float2 nrm = float2(-dirL.y, dirL.x);
    float along = dot(P, dirL);
    float wob = 0.01 * sin(along * 4.0 - time * 1.2) + 0.004 * sin(along * 11.0 + time * 2.0);
    float side = dot(P, nrm) - wob;
    float delta = 0.19;
    float3 c = float3(0.0);
    // Space around the string is missing a wedge: whatever lies behind it is seen twice.
    float band = 1.0 - smoothstep(2.4 * delta, 3.4 * delta, abs(side));
    float2 twin = p - float2(nrm.x, -nrm.y) * radius * 2.0 * delta * sign(side);
    c += starfield(twin, dp) * step(0.25, bgOn) * band * 0.9;
    float2 g0 = dirL * 0.55;
    c += smallGalaxy(rot2(P - g0 - nrm * delta * 1.05, 0.6) / 0.3);
    c += smallGalaxy(rot2(P - g0 + nrm * delta * 1.05, 0.6) / 0.3);
    float dist = abs(side);
    c += float3(0.88, 0.82, 1.0) * (exp(-pow(dist / 0.008, 2.0)) * 1.4 + exp(-dist * 30.0) * 0.18);
    return float4(c, clamp(maxc(c), 0.0, 1.0));
}
"""

private const val DYSON = """
// Which panel of the swarm a direction falls on: (coverage, per-panel random).
float2 panel(float3 n, float keep) {
    float lat = asin(clamp(n.y, -1.0, 1.0));
    float lon = atan(n.z, n.x);
    float bands = 38.0;
    float bi = floor((lat / PI + 0.5) * bands);
    float latc = ((bi + 0.5) / bands - 0.5) * PI;
    float cnt = max(1.0, floor(bands * 2.0 * cos(latc)));
    float u = (lon / (2.0 * PI) + 0.5) * cnt;
    float li = floor(u);
    float fu = fract(u);
    float fv = fract((lat / PI + 0.5) * bands);
    float h = hash12(float2(bi, li));
    float m = smoothstep(0.08, 0.16, fu) * (1.0 - smoothstep(0.84, 0.92, fu)) * smoothstep(0.1, 0.18, fv) * (1.0 - smoothstep(0.82, 0.9, fv));
    return float2(m * step(keep, h), h);
}

float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float3 c = float3(0.0);
    float ra = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, rr);
    float z = sqrt(max(1.0 - rr * rr, 0.0));
    float spinA = time * 0.06;
    float2 pb = panel(rotX(rotY(float3(P.x, P.y, -z), spinA), 0.35), 0.3);
    float2 pf = panel(rotX(rotY(float3(P.x, P.y, z), spinA), 0.35), 0.62);
    // Far side of the swarm: we see the panels' sunlit faces.
    float ab = pb.x * ra;
    c += mix(float3(1.0, 0.72, 0.32), float3(1.0, 0.9, 0.65), pb.y) * (0.45 + 0.5 * z) * ab * 0.9;
    // The star.
    float sr = 0.3;
    float srr = rr / sr;
    float sc = 1.0 - smoothstep(1.0 - aa / sr, 1.0 + aa / sr, srr);
    float sz = sqrt(max(1.0 - srr * srr, 0.0));
    float gran = fbm3(rotY(float3(P / sr, sz), time * 0.05) * 6.0);
    float3 star = float3(1.0, 0.85, 0.55) * (0.6 + 0.4 * pow(sz, 0.5)) * (0.85 + 0.3 * gran) * 3.2;
    float3 glow = float3(1.0, 0.7, 0.35) * exp(-max(srr - 1.0, 0.0) * 1.0) * 1.2 * step(1.0, srr);
    c = c * (1.0 - sc) + star * sc + glow * (1.0 - ab);
    // Near side: the panels' shaded backs, rims lit by the star behind them.
    float af = pf.x * ra * 0.92;
    float3 dark = float3(0.05, 0.04, 0.045) + float3(1.0, 0.75, 0.4) * (0.35 * pow(1.0 - z, 2.0) + 0.2 * exp(-rr * 3.0));
    c = c * (1.0 - af) + dark * af;
    float a = max(max(ab, af), max(sc, clamp(maxc(c), 0.0, 1.0)));
    return float4(c, a);
}
"""

private const val FALSE_VACUUM = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float out1 = step(1.0, rr);
    float s = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, rr);
    float3 c = float3(0.0);
    // The wall, sweeping outward at nearly the speed of light. It is a shell, so it shows
    // brightest at its rim, where we look along it.
    float z0 = sqrt(max(1.0 - rr * rr, 0.0));
    float z1 = sqrt(max(0.955 * 0.955 - rr * rr, 0.0));
    float path = (z0 - z1) / 0.045;
    float3 n = float3(P, z0);
    float turb = fbm3(n * 3.5 + float3(0.0, 0.0, -time * 0.4));
    float streak = pow(noise3(n * 9.0 + float3(0.0, 0.0, time * 0.3)), 3.0);
    float3 wallC = mix(accent, float3(1.0, 0.92, 0.98), 0.45 + 0.4 * turb);
    c += wallC * (path * 0.055 * (0.4 + turb) + streak * 0.2 * s) * 1.4;
    c += accent * exp(-max(rr - 1.0, 0.0) * 9.0) * 0.5 * out1;
    c += float3(1.0, 0.85, 0.95) * exp(-pow((rr - 1.0) / 0.012, 2.0)) * 1.2;
    // Inside, the laws of physics are different: space has set like a crystal and even
    // starlight comes through broken and red.
    float2 Q = P * 3.2;
    float2 tri = float2(Q.x + Q.y * 0.577, Q.y * 1.155);
    float2 cellId = floor(tri);
    float2 f = fract(tri);
    float facet = hash12(cellId + step(1.0, f.x + f.y) * 17.0);
    float2 shift = (hash22(cellId + step(1.0, f.x + f.y) * 31.0) - 0.5) * radius * 0.25;
    float3 sky = bgAt(p + shift) * float3(1.3, 0.35, 0.45) * (0.6 + 0.8 * facet);
    float edgeL = min(min(f.x, f.y), abs(1.0 - f.x - f.y));
    float crack = 1.0 - smoothstep(0.0, 0.035, edgeL);
    float3 inside = float3(0.035, 0.0, 0.014) + accent * 0.05 * facet * (0.3 + 0.7 * fbm2(P * 2.0 + time * 0.05));
    inside += mix(accent, float3(1.0), 0.3) * crack * 0.16 * (0.5 + 0.5 * sin(time * 1.3 + facet * 6.0));
    inside += sky;
    c += inside * s * (1.0 - smoothstep(0.85, 1.0, rr) * 0.5);
    return float4(c, max(s * 0.96, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val BOLTZMANN = """
float4 body(float2 p, float2 P) {
    // A cloud that has, by pure chance, arranged itself into a mind: seen from above,
    // two hemispheres of folded gas, with thoughts sparking across them.
    float2 B = P / float2(0.82, 1.0);
    float warp = fbm2(P * 1.6 + time * 0.02);
    float shape = length(B) + 0.18 * (warp - 0.5);
    float env = 1.0 - smoothstep(0.8, 1.1, shape);
    float fissure = 1.0 - exp(-pow(P.x / (0.035 + 0.03 * smoothstep(0.4, 0.9, abs(P.y))), 2.0)) * smoothstep(1.0, 0.6, abs(P.y));
    env *= fissure;
    float2 G = P * 4.2 + float2(fbm2(P * 2.0 + 3.0), fbm2(P * 2.0 - 5.0)) * 1.6;
    float folds = pow(ridge2(G), 4.0);
    float deep = pow(ridge2(G * 1.9 + 7.0), 6.0);
    float pulse = pow(0.5 + 0.5 * sin(dot(P, float2(3.0, 5.0)) * 2.0 - time * 2.4 + warp * 9.0), 8.0);
    float3 gas = mix(accent * 0.5, float3(1.0, 0.86, 0.95), folds);
    float3 c = gas * (0.3 + 2.4 * folds + 0.8 * deep) * env;
    c += float3(0.75, 0.85, 1.0) * folds * pulse * env * 3.0;
    c += accent * exp(-shape * shape * 2.0) * 0.18 * (1.0 - env * 0.5);
    // Its neurons are stars.
    c += starLayer(p, 6.0 * dp, 11.0, 0.8 * dp, 0.8) * env * (1.0 + 2.0 * folds) * 1.5;
    return float4(c, clamp(maxc(c), 0.0, 1.0));
}
"""

private const val ETA_CARINAE = """
float4 body(float2 p, float2 P) {
    // The Homunculus: two lobes of dust and gas blown out in the 1840s eruption, with a thin
    // spiky skirt around the waist and the star blazing at the centre.
    float ax = -0.72;
    float2 Q = rot2(P, -ax);
    float u = Q.x;
    float v = Q.y;
    float3 c = float3(0.0);
    if (context > 0.5) {
        // The Carina Nebula's glowing gas around it.
        float neb = fbm2(P * 0.7 + 4.0);
        float fil = pow(ridge2(P * 1.1 + float2(time * 0.004, 0.0)), 6.0);
        c += float3(0.9, 0.25, 0.2) * (neb * neb * 0.18 + fil * 0.3) * smoothstep(0.9, 2.2, length(P));
        c += float3(0.3, 0.55, 0.9) * pow(fbm2(P * 0.9 - 7.0), 3.0) * 0.12;
    }
    float side = u > 0.0 ? 1.0 : -1.0;
    float2 L = float2((abs(u) - 0.5) / 0.5, v / (0.42 + 0.1 * smoothstep(0.0, 0.6, abs(u))));
    float d = length(L);
    float edgeN = 0.06 * (fbm2(Q * 6.0 + 1.0) - 0.5);
    float shell = 1.0 - smoothstep(0.82, 1.0, d + edgeN);
    float limbB = 0.12 + 0.88 * pow(clamp(d + edgeN, 0.0, 1.0), 4.0);
    float2 M = Q * 9.0 + float2(0.0, time * 0.01);
    float mottle = fbm2(M) * 0.7 + 0.5 * fbm2(M * 2.3 + 9.0);
    float holes = 0.55 + 0.45 * smoothstep(0.3, 0.7, fbm2(Q * 7.0 + 2.0));
    holes *= 0.6 + 0.9 * exp(-length(P) * 1.6);
    // The lobe tilted towards us is brighter; the far one is dimmed and reddened by dust.
    float near = side > 0.0 ? 1.0 : 0.55;
    float3 dustC = mix(float3(0.7, 0.28, 0.16), float3(1.0, 0.8, 0.62), mottle);
    dustC = mix(dustC, float3(0.75, 0.25, 0.18), side > 0.0 ? 0.0 : 0.45);
    c += dustC * shell * limbB * holes * near * 1.5;
    // The skirt: streaks flung out along the waist.
    float ang = atan(v, u * 3.0);
    float streaks = pow(noise2(float2(ang * 9.0, 0.0) + 3.0), 3.0);
    float skirt = exp(-u * u / 0.006) * smoothstep(0.95, 0.15, abs(v)) * (0.3 + 1.5 * streaks);
    c += float3(1.0, 0.7, 0.55) * skirt * 0.5;
    // The star itself: millions of times the Sun's light.
    float rr = length(P);
    float spikes = (exp(-abs(P.x) * 120.0) * exp(-abs(P.y) * 1.8) + exp(-abs(P.y) * 120.0) * exp(-abs(P.x) * 1.8));
    float tw = 0.9 + 0.1 * sin(time * 2.0);
    c += float3(0.85, 0.92, 1.0) * (exp(-rr * 28.0) * 6.0 + exp(-rr * 7.0) * 0.6 + spikes * 0.7) * tw;
    return float4(c, clamp(maxc(c), 0.0, 1.0));
}
"""

private const val BROWN_DWARF = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float3 c = float3(0.0);
    if (context > 0.5) {
        // Its twin, Luhman 16A, a little way off.
        float2 d = P - float2(-3.4, 2.6);
        float dl = length(d);
        c += float3(1.0, 0.38, 0.22) * (exp(-dl * 2.2) * 0.6 + 0.04 / (1.0 + dl * dl));
        c += float3(1.0, 0.55, 0.4) * (1.0 - smoothstep(0.3, 0.33, dl)) * 0.8;
    }
    float4 s = sphere(P, aa);
    float3 n = rotY(rotX(s.xyz, 0.25), time * 0.08);
    // Bands and storms of iron and rock clouds; where they part, deeper, hotter layers shine.
    float w = fbm3(n * 2.0 + float3(0.0, 0.0, time * 0.02));
    float band = 0.5 + 0.5 * sin(n.y * 11.0 + w * 4.0);
    float storm = fbm3(float3(n.x * 4.0, n.y * 12.0, n.z * 4.0) + time * 0.03);
    float clouds = clamp(band * 0.6 + storm * 0.6 - 0.15, 0.0, 1.0);
    float3 deep = float3(1.0, 0.45, 0.2);
    float3 top = float3(0.38, 0.07, 0.12);
    float3 surf = mix(deep, top, clouds) * (0.35 + 0.75 * pow(s.z, 0.7)) * 1.1;
    surf += float3(0.9, 0.3, 0.4) * pow(1.0 - s.z, 3.0) * 0.25;
    float out1 = step(1.0, rr);
    c += float3(0.9, 0.25, 0.25) * exp(-max(rr - 1.0, 0.0) * 18.0) * 0.25 * out1;
    c = c * (1.0 - s.w) + surf * s.w;
    return float4(c, max(s.w, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val LAVA_WORLD = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float3 c = float3(0.0);
    float3 L = normalize(float3(0.8, 0.25, 0.4));
    if (context > 0.5) {
        // Its star, so close it fills a quarter of the sky.
        float2 d = P - float2(4.2, 1.3);
        float dl = length(d);
        float st = 1.0 - smoothstep(2.0, 2.04, dl);
        c += float3(1.0, 0.72, 0.4) * (st * 1.8 * (0.85 + 0.2 * fbm2(d * 4.0 + time * 0.05)) + exp(-max(dl - 2.0, 0.0) * 1.5) * 0.5 * (1.0 - st));
    }
    float4 s = sphere(P, aa);
    // Locked face-on to its star: one side is always day, and the day side is molten.
    float3 n = s.xyz;
    float lamR = dot(n, L);
    float rock = fbm3(n * 3.5 + 2.0);
    float cracks = pow(ridge3(n * 4.0 + float3(time * 0.01, 0.0, 0.0)), 6.0);
    float melt = smoothstep(-0.05, 0.5, lamR);
    float flow = fbm3(n * 6.0 + float3(time * 0.04, -time * 0.03, 0.0));
    float3 crust = float3(0.08, 0.06, 0.055) * (0.6 + 0.8 * rock) * (0.03 + 0.5 * max(lamR, 0.0));
    float3 magma = mix(float3(0.9, 0.18, 0.02), float3(1.0, 0.85, 0.35), flow * flow) * (1.2 + 1.5 * flow);
    float3 surf = mix(crust, magma, melt * smoothstep(0.25, 0.6, flow + 0.4 * melt));
    surf += float3(1.0, 0.35, 0.05) * cracks * (0.4 + 1.6 * melt);
    // A thick, hot atmosphere of its own outgassing.
    surf += float3(1.0, 0.55, 0.25) * pow(1.0 - s.z, 2.5) * (0.15 + 0.8 * max(lamR + 0.3, 0.0));
    float out1 = step(1.0, rr);
    c += float3(1.0, 0.5, 0.2) * exp(-max(rr - 1.0, 0.0) * 16.0) * 0.45 * max(dot(normalize(float3(P, 0.0001)), L) + 0.4, 0.0) * out1;
    c = c * (1.0 - s.w) + surf * s.w;
    return float4(c, max(s.w, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val KILONOVA = """
float4 body(float2 p, float2 P) {
    float aa = 1.5 / radius;
    float rr = length(P);
    float3 c = float3(0.0);
    // Two neutron stars spiral together, faster and faster, then merge: a flash, a jet of
    // gamma rays, and a cloud of fresh gold and platinum. Then it all starts again.
    float f = fract(time / 9.0);
    float tm = 0.62;
    float x = clamp(1.0 - f / tm, 0.0, 1.0);
    float a = 0.95 * pow(x, 0.25);
    float phi = -26.0 * pow(x, 0.625) + 0.6;
    float2 d = float2(cos(phi), sin(phi) * 0.55);
    float sr = 0.2;
    float3 ns = float3(0.75, 0.85, 1.0);
    // Ripples in spacetime, spiralling out.
    float ang = atan(P.y / 0.55, P.x);
    float wave = cos(2.0 * (ang - phi) + rr * 7.0 / max(a, 0.25));
    float gwAmp = f < tm ? (0.3 + 0.7 * (1.0 - x)) : exp(-(f - tm) * 30.0);
    float ring = smoothstep(0.3, 1.0, rr) * exp(-rr * 0.6);
    c += float3(0.45, 0.6, 1.0) * max(wave, 0.0) * gwAmp * ring * 0.16;
    float2 q = p + float2(cos(ang), sin(ang)) * radius * 0.05 * wave * gwAmp * ring;
    c += bgAt(q) - bgAt(p);
    if (f < tm) {
        for (int i = 0; i < 2; i++) {
            float2 cpos = d * a * (i == 0 ? 1.0 : -1.0);
            float2 R = (P - cpos) / sr;
            float rl = length(R);
            float4 s = sphere(R, aa / sr);
            float3 surf = ns * (0.8 + 0.5 * pow(s.z, 0.5)) * 1.6;
            // Tides stretch them as they close.
            c += ns * exp(-max(rl - 1.0, 0.0) * 1.4) * (0.25 + 0.6 * (1.0 - x)) * step(1.0, rl);
            c = c * (1.0 - s.w) + surf * s.w;
        }
        float2 bridge = P - d * dot(P, d);
        c += float3(0.8, 0.85, 1.0) * exp(-length(bridge) / 0.06) * exp(-abs(dot(P, d)) / max(a, 0.05)) * pow(1.0 - x, 3.0) * 1.5;
    } else {
        float e = (f - tm) / (1.0 - tm);
        float flash = exp(-e * 22.0);
        // The kilonova: a fast blue cloud at the poles, slower red debris round the waist.
        float Rb = 0.35 + 2.4 * pow(e, 0.7);
        float2 E = float2(P.x / 1.25, P.y);
        float re = length(E);
        float clump = fbm2(P * 3.0 / Rb + 5.0);
        float cloud = (1.0 - smoothstep(0.5 * Rb, Rb, re + 0.25 * (clump - 0.5) * Rb));
        float polar = smoothstep(0.2, 0.9, abs(P.y) / max(rr, 0.001));
        float3 col = mix(mix(float3(1.0, 0.35, 0.15), float3(0.5, 0.65, 1.0), polar * (1.0 - e)), float3(0.75, 0.18, 0.1), e * 0.6);
        float fade = (1.0 - e) * (1.0 - e);
        c += col * cloud * (0.4 + 0.9 * clump) * fade * 1.6;
        c += float3(1.0) * flash * (exp(-rr * 4.0) * 6.0 + exp(-rr) * 0.6);
        float jet = exp(-pow(P.x / (0.04 + 0.03 * abs(P.y)), 2.0)) * smoothstep(0.1, 0.4, abs(P.y)) * exp(-abs(P.y) * 0.5);
        c += float3(0.8, 0.85, 1.0) * jet * exp(-e * 6.0) * 1.5;
        // The remnant at the centre.
        c += ns * exp(-rr * 18.0) * 2.0;
    }
    return float4(c, clamp(maxc(c), 0.0, 1.0));
}
"""

private const val THORNE_ZYTKOW = """
float4 body(float2 p, float2 P) {
    // A red supergiant with a neutron star at its heart, shown with a slice cut away.
    float aa = 1.5 / radius;
    float rr = length(P);
    float3 c = float3(0.0);
    float2 dir = P / max(rr, 0.0001);
    float edge = 1.0 + 0.03 * (fbm2(dir * 2.2 + time * 0.03) - 0.5);
    float rs = rr / edge;
    c += float3(1.0, 0.3, 0.1) * exp(-max(rs - 1.0, 0.0) * 5.0) * (0.25 + 0.5 * fbm2(P * 2.0 + time * 0.02)) * step(1.0, rs);
    float s = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, rs);
    float z = sqrt(max(1.0 - rs * rs, 0.0));
    float3 n = rotY(float3(P / edge, z), time * 0.015);
    float cells = 1.0 - smoothstep(0.0, 0.9, voronoi3(n * 2.4 + 0.3 * fbm3(n * 3.0)));
    float T = clamp(0.1 + 0.55 * cells + 0.35 * fbm3(n * 6.0 + time * 0.02), 0.0, 1.0);
    float3 surf = mix(float3(0.35, 0.04, 0.01), float3(1.0, 0.42, 0.12), T) * (0.25 + 0.75 * pow(z, 0.7)) * 1.5;
    // The cutaway: a wedge opening towards the upper right.
    float a = atan(P.y, P.x);
    float cut = smoothstep(0.06, 0.02, abs(a - 0.55) - 0.5);
    float3 inner;
    {
        float turb = fbm2(float2(a * 3.0, rr * 6.0 - time * 0.15));
        float3 env = mix(float3(0.55, 0.08, 0.02), float3(1.0, 0.5, 0.12), smoothstep(1.0, 0.25, rr)) * (0.7 + 0.8 * turb) * 1.4;
        env += float3(1.0, 0.45, 0.15) * exp(-pow((rr - 0.5) / 0.015, 2.0)) * 0.6;
        float burn = exp(-pow((rr - 0.17) / 0.05, 2.0));
        env += float3(1.0, 0.8, 0.35) * burn * (1.0 + 0.6 * sin(a * 18.0 + time * 2.0)) * 1.5;
        float ns = exp(-rr * 60.0) * 9.0 + exp(-rr * 14.0) * 1.2;
        inner = env + float3(0.7, 0.85, 1.0) * ns;
        float rim = exp(-pow((abs(a - 0.55) - 0.5) / 0.01, 2.0)) * smoothstep(0.0, 0.3, rr);
        inner += float3(1.0, 0.6, 0.3) * rim * 0.5;
    }
    surf = mix(surf, inner, cut);
    c = c * (1.0 - s) + surf * s;
    return float4(c, max(s, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val DARK_STAR = """
float4 body(float2 p, float2 P) {
    // One of the universe's first stars, puffed up and powered not by fusion but by dark
    // matter destroying itself inside it.
    float rr = length(P);
    float3 c = float3(0.0);
    float2 dir = P / max(rr, 0.0001);
    // A halo of dark matter, its particles meeting and annihilating in tiny flashes.
    float halo = exp(-rr * 0.9) * (0.5 + 0.5 * fbm2(P * 1.4 + time * 0.03));
    c += float3(0.45, 0.3, 0.9) * halo * 0.16;
    float tick = floor(time * 6.0);
    c += float3(0.8, 0.75, 1.0) * starLayer(p + tick * 37.0, 9.0 * dp, 3.0 + tick, 0.9 * dp, 0.93) * exp(-rr * 0.5) * 2.2;
    // The star: huge, cool for its size, with no crisp edge.
    float soft = 1.0 - smoothstep(0.82, 1.06, rr + 0.04 * (fbm2(dir * 3.0 + time * 0.05) - 0.5));
    float z = sqrt(max(1.0 - rr * rr * 0.92, 0.0));
    float3 n = rotY(float3(P, z), time * 0.03);
    float gran = fbm3(n * 4.0 + time * 0.03);
    float3 surf = mix(float3(0.4, 0.55, 1.0), float3(0.95, 0.95, 1.0), pow(z, 1.2)) * (0.55 + 0.9 * gran * gran) * (0.35 + 0.75 * z) * 1.05;
    c += float3(0.6, 0.75, 1.0) * exp(-max(rr - 0.85, 0.0) * 4.0) * 0.45 * (1.0 - soft);
    c = c * (1.0 - soft) + surf * soft;
    return float4(c, max(soft, clamp(maxc(c), 0.0, 1.0)));
}
"""

private const val MATRIOSHKA = """
// Which panel of a shell a direction falls on: (coverage, per-panel random).
float2 panelOf(float3 n, float bands, float keep, float seed) {
    float lat = asin(clamp(n.y, -1.0, 1.0));
    float lon = atan(n.z, n.x);
    float bi = floor((lat / PI + 0.5) * bands);
    float latc = ((bi + 0.5) / bands - 0.5) * PI;
    float cnt = max(1.0, floor(bands * 2.0 * cos(latc)));
    float u = (lon / (2.0 * PI) + 0.5) * cnt;
    float li = floor(u);
    float fu = fract(u);
    float fv = fract((lat / PI + 0.5) * bands);
    float h = hash12(float2(bi + seed, li));
    float m = smoothstep(0.06, 0.12, fu) * (1.0 - smoothstep(0.88, 0.94, fu)) * smoothstep(0.08, 0.14, fv) * (1.0 - smoothstep(0.86, 0.92, fv));
    return float2(m * step(keep, h), h);
}

float4 body(float2 p, float2 P) {
    // Shells within shells around a star. Each catches the waste heat of the one inside it,
    // computes with it, and glows a little cooler.
    float aa = 1.5 / radius;
    float rr = length(P);
    float3 c = float3(0.0);
    c += float3(0.6, 0.12, 0.08) * exp(-max(rr - 1.0, 0.0) * 4.0) * 0.25 * step(1.0, rr);
    // The star.
    float sr = 0.16;
    float sc = 1.0 - smoothstep(sr - aa, sr + aa, rr);
    c += float3(1.0, 0.85, 0.55) * exp(-max(rr - sr, 0.0) * 9.0) * 0.9;
    c = c * (1.0 - sc) + float3(1.0, 0.92, 0.75) * 3.0 * sc;
    for (int k = 0; k < 3; k++) {
        float fk = float(k);
        float R = 0.42 + 0.29 * fk;
        float x = rr / R;
        float z = sqrt(max(1.0 - x * x, 0.0));
        float cov = 1.0 - smoothstep(1.0 - aa / R, 1.0 + aa / R, x);
        float3 n = rotX(rotY(float3(P.x / R, P.y / R, z), time * (0.07 - 0.02 * fk) + fk * 1.7), 0.3 + 0.25 * fk);
        float2 pn = panelOf(n, 18.0 + 8.0 * fk, 0.12 + 0.06 * fk, fk * 13.0);
        float m = pn.x * cov;
        // Inner shells run hot and orange; the outermost is a dull infrared red.
        float3 hot = k == 0 ? float3(1.0, 0.55, 0.2) : (k == 1 ? float3(0.75, 0.2, 0.08) : float3(0.32, 0.06, 0.05));
        float3 face = hot * (0.45 + 0.4 * pn.y) * (0.55 + 0.6 * z) * (k == 0 ? 1.6 : 1.0);
        face += float3(1.0, 0.75, 0.45) * pow(1.0 - z, 3.0) * (0.5 - 0.15 * fk);
        float lights = step(0.985, hash12(floor(n.xy * 120.0) + fk)) * (0.5 + 0.5 * sin(time * 3.0 + pn.y * 20.0));
        face += float3(1.0, 0.9, 0.7) * lights * 0.6 * pn.x;
        c = c * (1.0 - m) + face * m;
    }
    return float4(c, clamp(max(maxc(c), 1.0 - smoothstep(1.0 - aa, 1.0 + aa, rr)), 0.0, 1.0));
}
"""

private const val WARP_BUBBLE = """
float4 body(float2 p, float2 P) {
    // A ship sitting still inside a bubble of flat space, while space itself is squeezed ahead
    // of it and stretched out behind.
    float aa = 1.5 / radius;
    float rr = length(P);
    float3 c = float3(0.0);
    float wall = exp(-pow((rr - 1.0) / 0.1, 2.0));
    float ahead = P.x / max(rr, 0.001);
    // Starlight through the warp: crowded and blue in front, thinned and red behind.
    float2 q = origin + (p - origin) * (1.0 - 0.35 * wall * ahead) + float2(radius * 0.25 * wall, 0.0);
    float3 tint = mix(float3(1.4, 0.45, 0.3), float3(0.45, 0.75, 1.6), smoothstep(-0.8, 0.8, ahead));
    float3 sky = bgAt(q) * mix(float3(1.0), tint, smoothstep(0.4, 1.0, rr) * (1.0 - smoothstep(1.2, 2.2, rr)));
    if (context > 0.5) {
        float3 sm = float3(0.0);
        for (int i = 0; i < 8; i++) { sm += bgAt(q + float2(float(i) * 4.0 * dp * sign(ahead), 0.0)); }
        sky = mix(sky, sm / 8.0 * 1.6 * tint, smoothstep(1.1, 1.6, rr) * 0.7);
    }
    c += sky - bgAt(p);
    // The bubble wall: a shimmer of negative energy.
    float rip = fbm2(float2(atan(P.y, P.x) * 3.0, rr * 4.0 - time * 1.2));
    float3 wallC = mix(float3(0.55, 0.4, 1.0), float3(0.5, 0.95, 1.0), smoothstep(-0.5, 0.8, ahead));
    c += wallC * exp(-pow((rr - 1.0) / 0.025, 2.0)) * (0.4 + 0.9 * rip) * (0.5 + 0.6 * abs(ahead));
    c += wallC * wall * 0.07 * (0.6 + rip);
    // Bow and wake.
    c += float3(0.6, 0.85, 1.0) * exp(-pow((rr - 1.09) / 0.025, 2.0)) * smoothstep(0.55, 1.0, ahead) * 0.6;
    c += float3(0.35, 0.55, 1.0) * smoothstep(0.3, 1.0, ahead) * wall * 0.12;
    // The ship: a slim hull with a lit cabin.
    float2 S = P / 1.35;
    float hull = length(float2(S.x / 0.42, S.y / 0.075)) - 1.0;
    float fin = max(abs(S.y) - 0.16 + (S.x + 0.32) * 0.9, max(-(S.x + 0.36), S.x + 0.18));
    float shape = min(hull, fin * 6.0);
    float cov = 1.0 - smoothstep(-aa * 4.0, aa * 4.0, shape);
    float shade = 0.5 + 0.5 * smoothstep(-0.07, 0.07, S.y);
    float3 shipC = float3(0.18, 0.2, 0.24) * shade + float3(0.4, 0.65, 1.0) * smoothstep(0.2, 0.42, S.x) * 0.3 + float3(1.0, 0.45, 0.3) * smoothstep(-0.2, -0.42, S.x) * 0.2;
    float win = step(abs(S.y - 0.005), 0.012) * step(abs(fract(S.x * 22.0) - 0.5), 0.22) * step(abs(S.x), 0.26);
    shipC += float3(1.0, 0.85, 0.55) * win * 1.2;
    c = c * (1.0 - cov) + shipC * cov;
    return float4(c, clamp(max(maxc(c), cov), 0.0, 1.0));
}
"""

/** The full AGSL program for a non-black-hole look, or null for looks drawn by the ray tracer. */
internal fun bodySource(look: Look): String? {
    val body = when (look) {
        Look.Pulsar -> PULSAR
        Look.Magnetar -> MAGNETAR
        Look.WhiteDwarf -> WHITE_DWARF
        Look.RedSupergiant -> SUPERGIANT
        Look.QuarkStar -> QUARK_STAR
        Look.BosonStar -> BOSON_STAR
        Look.Gravastar -> GRAVASTAR
        Look.RoguePlanet -> ROGUE_PLANET
        Look.IcePlanet -> ICE_PLANET
        Look.Oumuamua -> OUMUAMUA
        Look.DarkHalo -> DARK_HALO
        Look.PrimordialBlackHole -> PRIMORDIAL
        Look.WhiteHole -> WHITE_HOLE
        Look.PlanckStar -> PLANCK_STAR
        Look.CosmicString -> COSMIC_STRING
        Look.DysonSphere -> DYSON
        Look.FalseVacuum -> FALSE_VACUUM
        Look.BoltzmannBrain -> BOLTZMANN
        Look.EtaCarinae -> ETA_CARINAE
        Look.BrownDwarf -> BROWN_DWARF
        Look.LavaWorld -> LAVA_WORLD
        Look.Kilonova -> KILONOVA
        Look.ThorneZytkow -> THORNE_ZYTKOW
        Look.DarkStar -> DARK_STAR
        Look.Matrioshka -> MATRIOSHKA
        Look.WarpBubble -> WARP_BUBBLE
        Look.BlackHole, Look.Quasar, Look.DisklessBlackHole, Look.Wormhole -> return null
    }
    return BODY_HEADER + body + BODY_MAIN
}
