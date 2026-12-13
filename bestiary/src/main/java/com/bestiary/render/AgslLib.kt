package com.bestiary.render

/**
 * Shared AGSL: hashing, noise, a starfield and small geometry helpers.
 * Expects the including shader to declare the uniforms `time` and `dp` (pixels per dp).
 */
internal const val AGSL_LIB = """
const float PI = 3.14159265;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.x, p.y, p.x) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float2 hash22(float2 p) {
    float3 p3 = fract(float3(p.x, p.y, p.x) * float3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

float hash13(float3 p3) {
    p3 = fract(p3 * 0.1031);
    p3 += dot(p3, p3.zyx + 31.32);
    return fract((p3.x + p3.y) * p3.z);
}

float3 hash33(float3 p3) {
    p3 = fract(p3 * float3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yxz + 33.33);
    return fract((p3.xxy + p3.yxx) * p3.zyx);
}

float noise2(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    float a = hash12(i);
    float b = hash12(i + float2(1.0, 0.0));
    float c = hash12(i + float2(0.0, 1.0));
    float d = hash12(i + float2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float noise3(float3 p) {
    float3 i = floor(p);
    float3 f = fract(p);
    float3 u = f * f * (3.0 - 2.0 * f);
    float n000 = hash13(i);
    float n100 = hash13(i + float3(1.0, 0.0, 0.0));
    float n010 = hash13(i + float3(0.0, 1.0, 0.0));
    float n110 = hash13(i + float3(1.0, 1.0, 0.0));
    float n001 = hash13(i + float3(0.0, 0.0, 1.0));
    float n101 = hash13(i + float3(1.0, 0.0, 1.0));
    float n011 = hash13(i + float3(0.0, 1.0, 1.0));
    float n111 = hash13(i + float3(1.0, 1.0, 1.0));
    return mix(mix(mix(n000, n100, u.x), mix(n010, n110, u.x), u.y),
               mix(mix(n001, n101, u.x), mix(n011, n111, u.x), u.y), u.z);
}

float fbm2(float2 p) {
    float s = 0.0;
    float a = 0.5;
    for (int i = 0; i < 5; i++) {
        s += a * noise2(p);
        p = float2(p.x * 1.6 - p.y * 1.2, p.x * 1.2 + p.y * 1.6) + 7.3;
        a *= 0.5;
    }
    return s / 0.97;
}

float fbm3(float3 p) {
    float s = 0.0;
    float a = 0.5;
    for (int i = 0; i < 5; i++) {
        s += a * noise3(p);
        p = p * 2.02 + float3(5.1, 1.7, 9.2);
        a *= 0.5;
    }
    return s / 0.97;
}

// Sharp, branching filaments.
float ridge2(float2 p) {
    float s = 0.0;
    float a = 0.5;
    for (int i = 0; i < 5; i++) {
        float n = 1.0 - abs(2.0 * noise2(p) - 1.0);
        s += a * n * n;
        p = float2(p.x * 1.6 - p.y * 1.2, p.x * 1.2 + p.y * 1.6) + 3.1;
        a *= 0.5;
    }
    return s / 0.97;
}

float ridge3(float3 p) {
    float s = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        float n = 1.0 - abs(2.0 * noise3(p) - 1.0);
        s += a * n * n;
        p = p * 2.03 + float3(2.3, 7.1, 4.4);
        a *= 0.5;
    }
    return s / 0.94;
}

// One star per grid cell, in roughly (1 - thresh) of the cells; p and sizes in pixels.
float3 starLayer(float2 p, float cell, float seed, float rad, float thresh) {
    float2 g = p / cell;
    float2 id = floor(g);
    float2 f = fract(g) * cell;
    float h = hash12(id + seed);
    if (h < thresh) return float3(0.0);
    float2 pos = (0.2 + 0.6 * hash22(id + seed * 1.7)) * cell;
    float d = length(f - pos);
    float m = (h - thresh) / (1.0 - thresh);
    float br = 0.1 + 2.4 * pow(m, 7.0);
    float tw = 0.85 + 0.15 * sin(time * (1.0 + 2.0 * hash12(id + seed * 5.3)) + 6.28 * h);
    float glow = exp(-d * d / (rad * rad)) * br * tw + exp(-d / (rad * 2.5)) * br * 0.04;
    float3 tint = mix(float3(1.0, 0.8, 0.6), float3(0.72, 0.84, 1.0), hash12(id + seed * 3.1));
    return tint * glow;
}

float3 starfield(float2 p, float d) {
    return starLayer(p, 21.0 * d, 1.0, 0.5 * d, 0.5)
         + starLayer(p + 7.0, 37.0 * d, 2.0, 0.65 * d, 0.45)
         + starLayer(p + 13.0, 67.0 * d, 3.0, 0.95 * d, 0.4);
}

// Faint coloured gas far away, so the dark is never flat.
float3 nebula(float2 p, float d) {
    float2 q = p / (240.0 * d);
    float n = fbm2(q + 3.1);
    float m = fbm2(q * 1.7 - 1.3);
    return float3(0.12, 0.06, 0.2) * n * n * n * 0.9 + float3(0.02, 0.07, 0.14) * m * m * m * 0.9;
}

float3 backdrop(float2 p, float d) {
    return float3(0.006, 0.006, 0.016) + nebula(p, d) + starfield(p, d);
}

float3 tonemap(float3 c) { return 1.0 - exp(-c); }

float maxc(float3 c) { return max(c.r, max(c.g, c.b)); }

float2 rot2(float2 v, float a) {
    float c = cos(a);
    float s = sin(a);
    return float2(c * v.x - s * v.y, s * v.x + c * v.y);
}

float3 rotY(float3 n, float a) {
    float c = cos(a);
    float s = sin(a);
    return float3(c * n.x + s * n.z, n.y, -s * n.x + c * n.z);
}

float3 rotX(float3 n, float a) {
    float c = cos(a);
    float s = sin(a);
    return float3(n.x, c * n.y - s * n.z, s * n.y + c * n.z);
}

float3 rotZ(float3 n, float a) {
    float c = cos(a);
    float s = sin(a);
    return float3(c * n.x - s * n.y, s * n.x + c * n.y, n.z);
}
"""
