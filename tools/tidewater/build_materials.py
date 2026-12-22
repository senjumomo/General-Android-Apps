#!/usr/bin/env python3
"""Compiles Tidewater's Filament materials.   build_materials.py <matc> <output dir> [--desktop]

The shading code is taken from the web page (web/src/tidewater.html), so both versions look the same and there is one
place to edit. Only what differs in Filament is written here. matc must be from the same Filament version as the app's
dependency (see gradle/libs.versions.toml). --desktop also builds the Vulkan and desktop GL variants used by the host test."""
import pathlib, re, subprocess, sys, tempfile

WEB = (pathlib.Path(__file__).resolve().parents[2] / 'web/src/tidewater.html').read_text()
F, F2, F3, F4, M3, M4, T = 'float', 'float2', 'float3', 'float4', 'mat3', 'mat4', 'sampler2d'


def web(name, main='shade'):
    """A shader from the page without its inputs, outputs and uniforms, and with main() renamed."""
    s = re.search(r'<script type="x-shader" id="%s">(.*?)</script>' % name, WEB, re.S).group(1)
    s = re.sub(r'(?:layout\([^)]*\)\s*)?\b(?:flat )?(?:in|out|uniform) [^;{}()]*(?:\[\d+\])?;', '', s)
    s = re.sub(r'#define PI.*', '', s)
    return s.replace('void main()', f'void {main}()')


def drop(src, *names):
    """Removes whole functions that Filament needs written differently."""
    for n in names:
        m = re.search(r'(?:float|vec\d) %s\(' % n, src); assert m, n
        i = src.index('{', m.end()); depth = 0
        for j in range(i, len(src)):
            depth += (src[j] == '{') - (src[j] == '}')
            if not depth: break
        src = src[:m.start()] + src[j + 1:]
    return src


HEAD = 'precision highp float; precision highp int;\n'
# Vulkan stores rendered pictures upside down compared with GL. Only lookups that start from a screen or light position care.
FLIP = '''#if defined(TARGET_VULKAN_ENVIRONMENT) || defined(TARGET_METAL_ENVIRONMENT)
#define FLIP(u) vec2((u).x, 1. - (u).y)
#else
#define FLIP(u) (u)
#endif
'''
# Filament's depth runs from 1 (near) to 0 (far), hence the "1. -". Materials may not use hardware shadow samplers, so depths are compared here
SHADOW = '''
#ifdef HAS_SH
float litAt(vec2 u, float z) { return step(textureLod(materialParams_sh, FLIP(u), 0.).r, 1. - z); }
float sun1(vec3 p) {   // four neighbours, blended
    vec3 q = shp(uShM, p); if (any(greaterThan(abs(q.xy - .5), vec2(.499)))) return 1.; vec2 t = FLIP(q.xy) * vec2(textureSize(materialParams_sh, 0)) - .5, f = fract(t); ivec2 i = ivec2(floor(t));
    vec4 s = step(vec4(texelFetch(materialParams_sh, i, 0).r, texelFetch(materialParams_sh, i + ivec2(1, 0), 0).r, texelFetch(materialParams_sh, i + ivec2(0, 1), 0).r, texelFetch(materialParams_sh, i + ivec2(1, 1), 0).r), vec4(1. - q.z)); return mix(mix(s.x, s.y, f.x), mix(s.z, s.w, f.x), f.y);
}
#endif
#ifdef HAS_SHS
float sculptSh(vec3 p, float r) { vec3 q = shp(uShSM, p); if (any(greaterThan(abs(q.xy - .5), vec2(.49)))) return 1.; float s = 0.; for (int i = 0; i < 4; i++) { float a = (float(i) + r) * 1.5708; s += step(textureLod(materialParams_shs, FLIP(q.xy + vec2(cos(a), sin(a)) * (.004 + .012 * q.z * r)), 0.).r, 1. - q.z + .004); } return s * .25; }
#endif
#ifdef HAS_SOFT
float sunSoft(vec3 p) {
    vec3 q = shp(uShM, p); if (any(greaterThan(abs(q.xy - .5), vec2(.5)))) return 1.; float r0 = ign(), zb = 0., n = 0.;
    for (int i = 0; i < 5; i++) { float r = sqrt((float(i) + .5) / 5.) * .011, a = float(i) * 2.39996 + r0 * 6.2832, z = 1. - textureLod(materialParams_sh, FLIP(q.xy + vec2(cos(a), sin(a)) * r), 0.).r; if (z < q.z) { zb += z; n += 1.; } }
    if (n < .5) return 1.; if (n > 4.5) return 0.; float w = clamp((q.z - zb / n) * .030, .0006, .012), s = 0.;
    for (int i = 0; i < uTaps; i++) { float r = sqrt((float(i) + r0) / float(uTaps)) * w, a = float(i) * 2.39996 + r0 * 6.2832; s += litAt(q.xy + vec2(cos(a), sin(a)) * r, q.z); } return s / float(uTaps);
}
#endif
'''
# Haze and sun shafts, which the page adds in a pass of its own. Shafts come from a half-size picture that also stores how far each pixel was.
AIR = '''
vec3 air_(vec3 col, vec3 p, float far) {
    vec3 rd = p - uRo; float t = length(rd); rd /= t; if (far < .5) col = mix(col, sky(normalize(vec3(rd.x, .035 + max(rd.y, 0.) * .5, rd.z)), 4.), 1. - exp(-t * .0012 * uHaze));
    vec2 R = vec2(textureSize(materialParams_rays, 0)), q = FLIP(getNormalizedViewportCoord().xy) * R - .5, f = fract(q); ivec2 b = ivec2(floor(q)); float a = 0., wt = 0., z = far > .5 ? 1000. : t;
    for (int i = 0; i < 4; i++) { ivec2 e = ivec2(i & 1, i >> 1); vec2 h = texelFetch(materialParams_rays, clamp(b + e, ivec2(0), ivec2(R) - 1), 0).rg, g = mix(1. - f, f, vec2(e)); float w = (g.x * g.y + .01) / (.02 + abs(z - h.y) / z); a += h.x * w; wt += w; }
    return min(col + uSunCol * (a / wt) * (hg(dot(rd, uSun), .55) * .9 + .035) * .0105 * uHaze, vec3(100.));   // Filament's temporal pass works in 16-bit numbers on phones; much brighter than this rounds up to infinity
}
'''
PROBE = 'vec3 probe(vec3 p, vec3 d, float l) { d = normalize((p - uC) * .36 + d); return textureLod(materialParams_probe, vec2(atan(d.z, d.x) / (2. * PI) + .5, asin(clamp(d.y, -1., 1.)) / PI + .5), l).rgb; }\n'

NAMES = {'uNoise': 'noise', 'uSky': 'sky', 'uWA': 'wa', 'uWB': 'wb', 'uCau': 'cau', 'uAlb': 'alb', 'uNor': 'nor', 'uShore': 'shore', 'uAR': 'ar', 'uAM': 'am'}
VALUES = {'uShM': (M4, 'shM'), 'uShSM': (M4, 'shSM'), 'uRo': (F3, 'ro'), 'uSun': (F3, 'sun'), 'uSunCol': (F3, 'sunCol'), 'uSunRefr': (F3, 'sunRefr'), 'uC': (F3, 'ctr'), 'uTiles': (F2, 'tiles'), 'uTime': (F, 'time'),
          'uPix': (F, 'pix'), 'uFrame': (F, 'frame'), 'uSkyL': (F, 'skyL'), 'uHaze': (F, 'haze'), 'uTaps': ('int', 'taps'), 'uSimple': (F, 'simple'), 'uFlip': (F, 'flip'), 'uGm': (F3, 'gm'), 'uCam': (M3, 'cam'), 'uTan': (F2, 'tan'),
          'uShift': (F2, 'shift'), 'uR0': (M3, 'r0'), 'uVar': (F2, 'vari'), 'uH': (F, 'crest'), 'uTile': (F2, 'tile'), 'uN': ('int', 'count'), 'uSteps': ('int', 'steps'), 'uW': ('float4[24]', 'waves'), 'uFan': (F4, 'fan'), 'uVP': (M4, 'vp'), 'uRays': ('int', 'steps')}
EXTRA = {'sh': (T, 'float'), 'shs': (T, 'float'), 'rays': (T, 'float'), 'mirror': (T, 'float'), 'viewz': (T, 'float'), 'probe': (T, 'float'), 'p0': (T, 'float'), 'p1': (T, 'float'), 'scales': (F3, None), 'res': (F2, None), 'mvp': (M4, None), 'mie': (F, None)}
KIND = {'uNoise': 'sampler3d', 'uAlb': 'sampler2dArray', 'uNor': 'sampler2dArray'}

# matc shortens parameter names by replacing text, so a parameter called n turns `int n` into `ibt b`. Refuse such names.
CLASH = [n for _, n in VALUES.values() if any(n in w for w in 'highp mediump float int vec2 vec3 vec4 mat3 mat4'.split())] + [n for n, (_, f) in EXTRA.items() if not f and any(n in w for w in 'highp mediump float int vec2 vec3 vec4 mat3 mat4'.split())]
assert not CLASH, f'matc would corrupt these parameter names: {CLASH}'

QUAD = dict(domain='device', extra='depthWrite: false, depthCulling: false, culling: none, variantFilter: [skinning, shadowReceiver, vsm, fog, directionalLighting]')
OBJ = dict(domain='object', extra='variantFilter: [skinning, shadowReceiver, vsm, fog, directionalLighting]')
RAW = ', blending: custom, blendFunction: { srcRGB: one, srcA: one, dstRGB: zero, dstA: zero }'   # keeps the alpha that is written
TWO = ', culling: none'
MAP = 'vec2 vUV; vec4 o;\n'                                # map makers: a texel's own coordinate, so reading the map back needs no flip
RUN = 'void material(inout MaterialInputs material) { prepareMaterial(material); %s material.baseColor = %s; }\n'
MAPRUN = RUN % ('vUV = gl_FragCoord.xy / materialParams.res; shade();', 'o')
ROCKV = '''void materialVertex(inout MaterialVertexInputs material) {
    highp vec3 p = getPosition().xyz * 16.5 + vec3(-8.25, -4.25, -8.25); vec4 a = getCustom0(); vec2 o = a.xy; vec3 n = vec3(o.x, 1. - abs(o.x) - abs(o.y), o.y); if (n.y < 0.) n.xz = (1. - abs(n.zx)) * vec2(n.x < 0. ? -1. : 1., n.z < 0. ? -1. : 1.);
    vec3 g0 = getCustom1().rgb, g1 = getCustom2().rgb; material.nrm = vec4(normalize(n), a.z * .5 + .5); material.gi = vec4(mix(g0 * g0 * uGm.x, g1 * g1 * uGm.y, uGm.z), 1.);
    material.na = textureLod(materialParams_noise, p * .11, 0.); material.nb = vec4(textureLod(materialParams_noise, p * .47 + .2, 0.).rgb, textureLod(materialParams_noise, p * vec3(.35, .06, .35), 0.).r);
}
'''
RINGV = 'void materialVertex(inout MaterialVertexInputs material) { material.nrm = vec4((getWorldFromModelMatrix() * vec4(getCustom0().xyz, 0.)).xyz, 0.); material.loc = vec4(getPosition().xyz, getCustom0().w); }\n'
DEVICEV = 'void materialVertex(inout MaterialVertexInputs material) { material.clipSpaceTransform = materialParams.mvp; }\n'
P = 'vec3 vP = getUserWorldPosition();'
ROCKIN = 'vec3 vP, vN, vG; float vA; vec4 vNa, vNb, o;\n'
ROCKSET = 'vP = getUserWorldPosition(); vP.y *= uFlip; vN = variable_nrm.xyz; vA = variable_nrm.w; vG = variable_gi.rgb; vNa = variable_na; vNb = variable_nb;'
lit = lambda: drop(web('s-lit'), 'sun1', 'sculptSh', 'sunSoft') + SHADOW
common = lambda: web('s-common')
ROCKA = ['position', 'custom0', 'custom1', 'custom2']


def materials():
    lens = 'vec3 ray(vec2 u) { return uCam * vec3((u * 2. - 1. - uShift) * uTan, 1.); }\n'
    air = web('s-atmos').replace('oR=vec4(R*bR,1.); oM=vec4(M*bM,1.);', 'o=vec4(mix(R*bR,M*bM,materialParams.mie),1.);')
    clip = 'vec4 c = materialParams.vp * vec4(p, 1.);'
    water = web('s-wfrag'); i = water.index('  // what lies below'); j = water.index('  float crest='); wat = water[:i] + '''
  // What lies below. Filament hands over the picture behind, bent by `thick`; how much water it crossed comes from the sea floor's height
  vec3 rf = refract(rd, n, 1. / 1.333); float path = 2., k = max(-rf.y, .1); for (int i = 0; i < 3; i++) { vec3 q = p + rf * path; float fl = all(lessThan(abs(q.xz), vec2(7.9))) ? -textureLod(uShore, q.xz / 16. + .5, 0.).g * 3.2 : -2.62; path = clamp((p.y - fl) / k, 0., 60.); }
  if (max(abs(p.x), abs(p.z)) > 30.) path = 60.; vec3 ex = exp(-EXT * path); vec3 col = (1. - F) * seaBody(.35 + .65 * vis) * (1. - exp(-EXT.g * path * 2.2)) * vec3(.9, 1., 1.) * 2.6; thick = min(path, 3.5) * max(-dot(n, rf), .05); thru = ex; float lace_ = 0.;
''' + water[j:]
    wat = drop(wat, 'lin', 'at').replace('vec4 mir=vec4(0.); if(mu.z>0.&&tw<60.)mir=textureLod(uRef,clamp(mu.xy,.002,.998),0.)', 'vec4 mir=vec4(0.); if(mu.z>0.&&tw<60.)mir=textureLod(materialParams_mirror,FLIP(clamp(mu.xy,.002,.998)),0.)')
    wat = wat.replace('float vis=sunSoft(p+vec3(0.,.05,0.))*sculptSh(p,ign());', 'float vis=sun1(p+vec3(0.,.05,0.))*sculptSh(p,ign());').replace('gl_FragCoord.xy/uRes', 'vec2(0.)').replace('col=mix(col,', 'lace_=fo; col=mix(col,').replace('o=vec4(col+add,-1.);', 'thru*=1.-lace_; nrm=n; o=vec4(col+add,1.);')
    assert 'materialParams_mirror' in wat and 'lace_=fo' in wat and 'nrm=n' in wat and 'sun1(p+' in wat and 'uCol' not in wat and 'uZ' not in wat, 'the page\'s water shader changed: update this script'
    at = 'vec3 at(vec3 p) { ' + clip + ' return vec3(c.xy / c.w * .5 + .5, c.w); }\n'
    waveh = 'float waveH(vec2 x, float l) { return textureLod(materialParams_wa, x / uTiles.x, l).x + textureLod(materialParams_wb, mat2(.8290, .5592, -.5592, .8290) * x / uTiles.y, l + 2.4).x; }\n'
    return {
        'wave': dict(QUAD, raw=1, frag=MAP + web('s-wave').replace('uW[i]', 'materialParams.waves[i]') + MAPRUN),
        'atmos': dict(QUAD, raw=1, frag=MAP + common() + air + MAPRUN),
        'skymap': dict(QUAD, raw=1, frag=MAP + common() + web('s-sky') + MAPRUN),
        'probemix': dict(QUAD, raw=1, frag=RUN % ('highp vec2 u = gl_FragCoord.xy / materialParams.res; vec3 a = textureLod(materialParams_p0, u, 0.).rgb, b = textureLod(materialParams_p1, u, 0.).rgb;', 'vec4(mix(a * a * materialParams.scales.x, b * b * materialParams.scales.y, materialParams.scales.z), 1.)')),
        'caustic': dict(QUAD, extra=QUAD['extra'] + ', blending: custom, blendFunction: { srcRGB: one, srcA: one, dstRGB: one, dstA: one }', vars=['ab'],
                        vert='void materialVertex(inout MaterialVertexInputs material) { highp vec2 u = getPosition().xy, b = u - textureLod(materialParams_wb, u, 0.).yz * .25 * materialParams.scales.x / materialParams.scales.y; material.ab = vec4(u, b); material.clipSpacePosition = vec4(FLIP(b) * 2. - 1., 0., 1.); }\n',
                        frag='float X(vec2 a, vec2 b) { return abs(a.x * b.y - a.y * b.x); }\n' + RUN % ('highp vec2 a = variable_ab.xy, b = variable_ab.zw;', 'vec4(min(X(dFdx(a), dFdy(a)) / max(X(dFdx(b), dFdy(b)), 1e-9), 14.))')),
        'depth': dict(domain='device', extra='culling: none, colorWrite: false, variantFilter: [skinning, shadowReceiver, vsm, fog, directionalLighting]', vert=DEVICEV, frag=RUN % ('', 'vec4(0.)')),
        'viewz': dict(OBJ, extra=OBJ['extra'] + TWO, frag=RUN % (P, 'vec4(length(vP - materialParams.ro), 0., 0., 1.)')),
        'rays': dict(QUAD, raw=1, defs='HAS_SH', frag=common() + lit() + lens + '''void material(inout MaterialInputs material) {
    prepareMaterial(material); float t = texelFetch(materialParams_viewz, ivec2(gl_FragCoord.xy), 0).r; if (t <= 0.) t = 1000.; vec3 rd = normalize(ray(FLIP(gl_FragCoord.xy / materialParams.res))); if (rd.y < -.001) t = min(t, -uRo.y / rd.y); float m = min(t, 34.), j = ign(), s = 0.;
    for (int i = 0; i < uRays; i++) { float f = (float(i) + j) / float(uRays), a = m * f * (.35 + .65 * f); vec3 p = uRo + rd * a; s += sun1(p) * m * (.35 + 1.3 * f) / float(uRays) * exp(-max(p.y, 0.) * .16) * (.45 + 1.1 * textureLod(uNoise, p * .05 + vec3(uTime * .006, 0., uTime * .003), 0.).r); }
    material.baseColor = vec4(s, min(t, 1000.), 0., 1.);
}
'''),
        'back': dict(QUAD, extra=OBJ['extra'] + ', depthWrite: false' + TWO, frag=common() + lit() + lens + AIR + '''void material(inout MaterialInputs material) {
    prepareMaterial(material); vec3 d = normalize(ray(getNormalizedViewportCoord().xy)); vec4 s = textureLod(uSky, skyUV(d), 0.); vec3 c = s.rgb; float r = acos(min(dot(d, uSun), 1.)) / .0085; if (r < 1.) c += uSunCol * s.a * 95. * (1. - .55 * (1. - sqrt(1. - r * r))) * smoothstep(1., .82, r);
    material.baseColor = vec4(air_(c, uRo + d, 1.), 1.);
}
'''),
        'rocklite': dict(OBJ, extra=OBJ['extra'] + TWO, attrs=ROCKA, vars=['nrm', 'gi', 'na', 'nb'], vert=ROCKV, defs='HAS_SH', frag=ROCKIN + common() + lit() + web('s-lfrag').replace('if(vP.y<uClip)discard;', 'if(vP.y<0.)discard;') + RUN % (ROCKSET + ' shade();', 'o')),
        # Rock under water skips the haze: the water in front of it adds it
        'rock': dict(OBJ, attrs=ROCKA, vars=['nrm', 'gi', 'na', 'nb'], vert=ROCKV, defs='HAS_SH HAS_SHS HAS_SOFT', frag=ROCKIN + common() + lit() + web('s-rfrag') + AIR + RUN % (ROCKSET + ' shade();', 'vec4(mix(min(o.rgb, vec3(100.)), air_(o.rgb, vP, 0.), smoothstep(-.10, 0., vP.y - (abs(vP.y) < 1.2 ? waveH(vP.xz, 1.) : 0.))), 1.)')),
        'bronze': dict(OBJ, extra=OBJ['extra'] + TWO, attrs=['position', 'custom0'], vars=['nrm', 'loc'], vert=RINGV, defs='HAS_SH HAS_SHS HAS_SOFT', frag='vec3 vP, vN, vL; float vK; vec4 o;\n' + common() + lit() + PROBE + web('s-bfrag') + AIR
                       + RUN % ('vP = getUserWorldPosition(); vN = variable_nrm.xyz; if (uSimple > 0.) { vP.y = -vP.y; vN.y = -vN.y; if (vP.y < 0.) discard; } vL = variable_loc.xyz; vK = variable_loc.w; shade(); if (uSimple < 1.) o.rgb = air_(o.rgb, vP, 0.);', 'vec4(o.rgb, 1.)')),
        'glass': dict(OBJ, extra=OBJ['extra'] + TWO, defs='HAS_SH', frag='vec3 vP; vec4 o;\n' + common() + lit() + PROBE + web('s-gfrag') + AIR + RUN % ('vP = getUserWorldPosition(); shade();', 'vec4(air_(o.rgb, vP, 0.), 1.)')),
        'water': dict(OBJ, shading='lit', extra='culling: none, refractionMode: screenspace, refractionType: thin, variantFilter: [skinning, shadowReceiver, vsm, fog, directionalLighting]', attrs=['position', 'tangents'], defs='HAS_SH HAS_SHS',
                      vert=waveh + '''void materialVertex(inout MaterialVertexInputs material) {
    highp vec2 g = getPosition().xy; highp float a = uFan.x + (g.x * 2. - 1.) * uFan.y, r = g.y <= 0. ? 0. : uFan.z * pow(uFan.w / uFan.z, g.y); highp vec3 p = vec3(uRo.x + sin(a) * r, 0., uRo.z + cos(a) * r);
    p.y = waveH(p.xz, clamp(log2(r * .05 * 256. / uTiles.x), 0., 8.)) * smoothstep(400., 60., r); material.worldPosition = vec4(p - getWorldOffset(), 1.);
}
''', frag='vec3 vP, thru, nrm; float thick; vec4 o;\n' + common() + lit() + at + wat + AIR + '''void material(inout MaterialInputs material) {
    vP = getUserWorldPosition(); shade(); material.normal = vec3(nrm.x, -nrm.z, nrm.y); prepareMaterial(material);
    material.baseColor = vec4(thru, 1.); material.roughness = 0.; material.metallic = 0.; material.reflectance = .35; material.transmission = 1.; material.ior = 1.333; material.microThickness = thick; material.emissive = vec4(air_(o.rgb, vP, 0.), 0.);
}
'''),
    }


def expand(name, m):
    vert, frag = m.get('vert', ''), m['frag']; body = vert + frag; params, defs = [], ''.join(f'#define {d}\n' for d in m.get('defs', '').split())
    has = m.get('defs', '').split(); used = lambda w, s=body: re.search(r'\b%s\b' % w, s)
    if 'HAS_SH' not in has: frag = frag.replace('uShM', '0')
    for u, n in NAMES.items():
        if used(u) or used('materialParams_' + n):
            stages = [s for s, t in (('vertex', vert), ('fragment', frag)) if re.search(r'\b(%s|materialParams_%s)\b' % (u, n), t)]
            params.append(f'{{ type: {KIND.get(u, T)}, name: "{n}", precision: high, stages: [{", ".join(stages)}] }}'); defs += f'#define {u} materialParams_{n}\n'
    for u, (t, n) in VALUES.items():
        if (used(u) or used(r'materialParams\.' + n)) and not (u == 'uRays' and name != 'rays') and not (u == 'uSteps' and name == 'rays') and not (u == 'uShSM' and 'HAS_SHS' not in has): params.append(f'{{ type: {t}, name: "{n}", precision: high }}'); defs += f'#define {u} materialParams.{n}\n'
    for n, (t, f) in EXTRA.items():
        if n in ('sh', 'shs') and 'HAS_' + n.upper() not in has: continue
        if used(('materialParams_' if f else r'materialParams\.') + n): params.append(f'{{ type: {t}, name: "{n}", precision: high' + (f', format: {f}' if f else '') + ' }')
    req = [a for a in m.get('attrs', []) if a != 'position']
    head = f"material {{ name: {name}, shadingModel: {m.get('shading', 'unlit')}, vertexDomain: {m['domain']}, {m['extra']}{RAW if m.get('raw') else ''}, apiLevel: 2, parameters: [ {', '.join(params)} ]"
    if req: head += f", requires: [ {', '.join(req)} ]"
    if m.get('vars'): head += ', variables: [ ' + ', '.join(f'{{ name: {v}, precision: high }}' for v in m['vars']) + ' ]'
    return head + ' }\n' + (f'vertex {{\n{FLIP}{defs}{vert}}}\n' if vert else '') + f'fragment {{\n{HEAD}{FLIP}{defs}{frag}}}\n'


if __name__ == '__main__':
    args = [a for a in sys.argv[1:] if not a.startswith('--')]; matc, out, only = args[0], pathlib.Path(args[1]), args[2:]; out.mkdir(parents=True, exist_ok=True); bad = 0
    target = ['-a', 'opengl', '-a', 'vulkan', '-p', 'all'] if '--desktop' in sys.argv else ['-a', 'opengl', '-p', 'mobile']
    with tempfile.TemporaryDirectory() as d:
        jobs = []
        for n, m in materials().items():
            if only and n not in only: continue
            f = pathlib.Path(d) / f'{n}.mat'; f.write_text(expand(n, m)); jobs.append((n, f, subprocess.Popen([matc, *target, '-o', str(out / f'{n}.filamat'), str(f)], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)))
        for n, f, j in jobs:
            log = j.communicate()[0]; ok = j.returncode == 0; bad |= not ok; print(n, f'{(out / (n + ".filamat")).stat().st_size} bytes' if ok else 'FAILED\n' + '\n'.join(l for l in log.splitlines() if 'rror' in l)[:1500])
    sys.exit(bad)
