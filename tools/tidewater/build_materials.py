#!/usr/bin/env python3
"""Expands and compiles Tidewater's Filament materials.  build_materials.py <matc> <output dir>
matc must be from the same Filament version as the app's dependency (see gradle/libs.versions.toml)."""
import subprocess, sys, pathlib, tempfile
here = pathlib.Path(__file__).parent / 'materials'; lib, lit = (here / 'lib.glsl').read_text(), (here / 'lit.glsl').read_text()
LIT = [('float3', n) for n in ('ro', 'sun', 'sunCol', 'sunRefr', 'ctr')] + [('float2', 'tiles')] + [('float', n) for n in ('time', 'pix', 'frame', 'haze')] + [('mat4', 'sunM', 'high'), ('sampler3d', 'noise'), ('sampler2d', 'sky'), ('sampler2d', 'sunz', 'high')]
QUAD = dict(domain='device', extra='depthWrite: false, depthCulling: false, culling: none, variantFilter: [skinning, shadowReceiver, vsm, fog]', shading='unlit', attrs=[], blend='opaque')
SOLID = dict(domain='object', shading='unlit', extra='variantFilter: [skinning, fog]', attrs=[], blend='opaque')
RAW = 'blendFunction: { srcRGB: one, srcA: one, dstRGB: zero, dstA: zero }'
M = {
    'wave':    dict(QUAD, blend='custom', extra=QUAD['extra'] + ', ' + RAW, params=[('float4[24]', 'w', 'high'), ('float2', 'tile'), ('int', 'n')]),
    'caustic': dict(QUAD, blend='add', vars=['a', 'b'], params=[('sampler2d', 'wb'), ('float2', 'k')]),
    'atmos':   dict(QUAD, params=[('float3', 'sun', 'high'), ('float', 'haze'), ('float', 'mie')]),
    'skymap':  dict(QUAD, blend='custom', extra=QUAD['extra'] + ', ' + RAW, params=[('float3', 'sun'), ('float3', 'sunCol'), ('float', 'steps'), ('sampler3d', 'noise'), ('sampler2d', 'ar'), ('sampler2d', 'am')]),
    'lightz':  dict(SOLID, params=[('mat4', 'sunM', 'high')], extra=SOLID['extra'] + ', culling: none', lib=''),
    'viewz':   dict(SOLID, params=[('float3', 'ro', 'high')], extra=SOLID['extra'] + ', culling: none', lib=''),
    'rays':    dict(QUAD, params=LIT + [('sampler2d', 'viewz', 'high'), ('mat3', 'cam'), ('float4', 'lens'), ('int', 'steps')], lit=1),
    'air':     dict(QUAD, blend='add', params=[('sampler2d', 'rays', 'high'), ('float3', 'sun'), ('float3', 'sunCol'), ('mat3', 'cam'), ('float4', 'lens'), ('float', 'haze')]),
    'back':    dict(QUAD, extra='depthWrite: false, culling: none, variantFilter: [skinning, shadowReceiver, vsm, fog]', params=LIT + [('mat3', 'cam'), ('float4', 'lens'), ('float', 'sea')], lit=1),
    'rocklite':dict(SOLID, extra=SOLID['extra'] + ', culling: none', attrs=['tangents', 'custom0', 'custom1'], vars=['gi', 'wn'], params=LIT + [('float4', 'gm')], lit=1),
    'rock':    dict(SOLID, shading='lit', attrs=['tangents', 'custom0', 'custom1'], vars=['gi'], extra='customSurfaceShading: true, variantFilter: [skinning, fog]', params=LIT + [('float4', 'gm'), ('sampler2dArray', 'alb'), ('sampler2dArray', 'nor'), ('sampler2d', 'cau')], lit=1),
    'bronze':  dict(SOLID, shading='lit', attrs=['tangents'], vars=['loc'], extra='customSurfaceShading: true, culling: none, variantFilter: [skinning, fog]', params=LIT + [('float', 'part'), ('samplerCubemap', 'probe')], lit=1),
    'glass':   dict(SOLID, extra='culling: none, variantFilter: [skinning, fog]', params=LIT + [('mat3', 'r0'), ('samplerCubemap', 'probe')], lit=1),
    'water':   dict(SOLID, shading='lit', extra='customSurfaceShading: true, culling: none, refractionMode: screenspace, refractionType: thin, variantFilter: [skinning, fog]', params=LIT + [('sampler2d', 'wa'), ('sampler2d', 'wb'), ('sampler2d', 'mirror'), ('sampler2d', 'shore'), ('float4', 'fan', 'high'), ('float2', 'vari'), ('float', 'h'), ('mat4', 'vp', 'high')], attrs=['tangents'], lit=1),
}
def expand(name, m):
    src = (here / f'{name}.glsl').read_text(); vert, frag = src.split('//--- fragment'); vert = vert.replace('//--- vertex', '').strip()
    def par(p):
        t, n = p[0], p[1]; q = f', precision: {p[2]}' if len(p) > 2 else ''
        if t == 'samplerCubemap' or t.startswith('sampler'): q += ', format: float'
        return f'{{ type: {t}, name: {n}{q} }}'
    L = m.get('lib', lib) + (lit if m.get('lit') else '')
    head = f"material {{ name: {name}, shadingModel: {m['shading']}, vertexDomain: {m['domain']}, blending: {m['blend']}, {m['extra']}, parameters: [ {', '.join(par(p) for p in m['params'])} ], requires: [ {', '.join(m['attrs'])} ], variables: [ {', '.join(m.get('vars', []))} ] }}\n"
    return head + (f'vertex {{\n#define uTiles materialParams.tiles\n{lib if m.get("lib") is None else ""}{vert}\n}}\n' if vert else '') + f'fragment {{\n{L}{frag}\n}}\n'
if __name__ == '__main__':
    matc, out = sys.argv[1], pathlib.Path(sys.argv[2]); out.mkdir(parents=True, exist_ok=True); only = sys.argv[3:]; bad = 0
    with tempfile.TemporaryDirectory() as d:
        for n, m in M.items():
            if only and n not in only: continue
            f = pathlib.Path(d) / f'{n}.mat'; f.write_text(expand(n, m)); r = subprocess.run([matc, '-a', 'vulkan', '-a', 'opengl', '-p', 'mobile', '-o', str(out / f'{n}.filamat'), str(f)], capture_output=True, text=True)
            print(n, 'ok' if r.returncode == 0 else 'FAILED', (out / f'{n}.filamat').stat().st_size if r.returncode == 0 else (r.stderr + r.stdout)[-1800:]); bad |= r.returncode != 0
    sys.exit(bad)
