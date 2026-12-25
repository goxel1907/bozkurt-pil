"""Kolyeleri Blender (bpy) ile render eder.
Kullanim: python render.py <cikti> <kip: still|frames> [id ...]"""
import bpy, bmesh, sys, os, json, math, glob
import numpy as np
from mathutils import Vector, Matrix
from svgpathtools import parse_path
from fontTools.ttLib import TTFont
from fontTools.pens.svgPathPen import SVGPathPen

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, 'src')
FRAMES, YAW = 21, 40.0          # kare sayisi, +-derece
W, H = 416, 480                 # sprite boyu
VIEW_H = 2.9                    # sprite'in dunya birimi olarak yuksekligi
TOP = 1.45                      # halkanin (pivot) z konumu ~ TOP-0.05

# ---------------------------------------------------------------- sahne
def reset():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    s = bpy.context.scene
    s.render.engine = 'CYCLES'
    s.cycles.device = 'CPU'
    s.cycles.samples = 56
    s.cycles.use_denoising = True
    s.cycles.max_bounces = 8
    s.render.film_transparent = True
    s.render.image_settings.file_format = 'PNG'
    s.render.image_settings.color_mode = 'RGBA'
    s.render.use_persistent_data = True
    s.view_settings.view_transform = 'Khronos PBR Neutral'
    w = bpy.data.worlds.new('w'); s.world = w; w.use_nodes = True
    nt = w.node_tree; nt.nodes.clear()
    out = nt.nodes.new('ShaderNodeOutputWorld'); bg = nt.nodes.new('ShaderNodeBackground')
    base = os.path.join(os.path.dirname(bpy.__file__))
    exr = [p for p in glob.glob(base + '/**/studiolights/world/*.exr', recursive=True) if p.endswith('studio.exr')]
    if exr:
        t = nt.nodes.new('ShaderNodeTexEnvironment'); t.image = bpy.data.images.load(exr[0])
        nt.links.new(t.outputs[0], bg.inputs[0])
    bg.inputs[1].default_value = 0.42
    nt.links.new(bg.outputs[0], out.inputs[0])
    def area(loc, size, power, col=(1, 1, 1), gloss=True):
        l = bpy.data.lights.new('a', 'AREA'); l.energy = power; l.size = size; l.color = col
        o = bpy.data.objects.new('a', l); o.location = loc; o.visible_glossy = gloss
        o.rotation_euler = (Vector((0, 0, 0)) - Vector(loc)).to_track_quat('-Z', 'Y').to_euler()
        s.collection.objects.link(o)
    area((-3, -4, 4), 1.6, 300)
    area((4, -3, 1), 1.2, 130, (1, .93, .82))
    area((-.6, -5, -4.4), 5, 190, (1, .95, .88))
    area((5, -2.2, -2), 2, 110, (.85, .92, 1))
    s['area'] = 0; reset.area = area; reset.bg = bg
    cd = bpy.data.cameras.new('c'); cd.type = 'ORTHO'; cd.ortho_scale = VIEW_H
    c = bpy.data.objects.new('c', cd); c.location = (0, -8, 0); c.rotation_euler = (math.pi / 2, 0, 0)
    s.collection.objects.link(c); s.camera = c
    root = bpy.data.objects.new('root', None); s.collection.objects.link(root)
    return root

def mat(name, col, metal=0., rough=.3, coat=0., emis=0., trans=0., bump=0., scale=8., dome=0.):
    m = bpy.data.materials.new(name); m.use_nodes = True
    nt = m.node_tree; b = nt.nodes['Principled BSDF']
    b.inputs['Base Color'].default_value = (*col, 1)
    b.inputs['Metallic'].default_value = metal
    b.inputs['Roughness'].default_value = rough
    b.inputs['Coat Weight'].default_value = coat * (.35 if dome else 1)
    b.inputs['Coat Roughness'].default_value = .30 if dome else .04
    b.inputs['Transmission Weight'].default_value = trans
    if dome:
        ge = nt.nodes.new('ShaderNodeNewGeometry'); sc = nt.nodes.new('ShaderNodeVectorMath'); sc.operation = 'MULTIPLY'
        sc.inputs[1].default_value = (dome, 0, dome); nt.links.new(ge.outputs['Position'], sc.inputs[0])
        ad = nt.nodes.new('ShaderNodeVectorMath'); nt.links.new(ge.outputs['Normal'], ad.inputs[0]); nt.links.new(sc.outputs[0], ad.inputs[1])
        no = nt.nodes.new('ShaderNodeVectorMath'); no.operation = 'NORMALIZE'; nt.links.new(ad.outputs[0], no.inputs[0])
        nt.links.new(no.outputs[0], b.inputs['Normal']); nt.links.new(no.outputs[0], b.inputs['Coat Normal'])
    if emis:
        b.inputs['Emission Color'].default_value = (*col, 1); b.inputs['Emission Strength'].default_value = emis
    if bump:
        n = nt.nodes.new('ShaderNodeTexNoise'); n.inputs['Scale'].default_value = scale; n.inputs['Detail'].default_value = 8
        bp = nt.nodes.new('ShaderNodeBump'); bp.inputs['Strength'].default_value = bump
        co = nt.nodes.new('ShaderNodeTexCoord'); nt.links.new(co.outputs['Object'], n.inputs['Vector'])
        nt.links.new(n.outputs[0], bp.inputs['Height'])
        if dome: nt.links.new(no.outputs[0], bp.inputs['Normal'])
        nt.links.new(bp.outputs[0], b.inputs['Normal'])
    return m

def srgb(h):
    c = [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    return tuple(x / 12.92 if x <= .04045 else ((x + .055) / 1.055) ** 2.4 for x in c)

GOLD = lambda r=.17: mat('gold', (1.0, .62, .19), 1, r + .05, bump=.05, scale=5, dome=.42)
DGOLD = lambda: mat('dgold', (.55, .30, .07), 1, .42, bump=.12, scale=22)
SILVER = lambda r=.16: mat('silver', (.90, .92, .96), 1, r + .05, bump=.05, scale=5, dome=.42)
RED = lambda: mat('red', srgb('D30613'), .0, .22, 1, dome=.22)
WHITE = lambda: mat('white', (.93, .93, .93), .0, .2, 1)

# ---------------------------------------------------------------- geometri
def add(o, root):
    if o.name not in bpy.context.scene.collection.objects: bpy.context.scene.collection.objects.link(o)
    o.parent = root; return o

def contours(conts, root, m, y=0., depth=.05, bevel=.02, res=3):
    """conts: (x,z) noktalarindan kapali konturlar; delikler cift-tek kuralina gore"""
    cu = bpy.data.curves.new('c', 'CURVE'); cu.dimensions = '2D'; cu.fill_mode = 'BOTH'
    cu.extrude = depth; cu.bevel_depth = bevel; cu.bevel_resolution = res; cu.offset = -bevel * .6
    for pts in conts:
        sp = cu.splines.new('POLY'); sp.points.add(len(pts) - 1)
        for p, (x, z) in zip(sp.points, pts): p.co = (x, z, 0, 1)
        sp.use_cyclic_u = True
    o = bpy.data.objects.new('c', cu); o.rotation_euler = (math.pi / 2, 0, 0); o.location = (0, y, 0)
    cu.materials.append(m); return add(o, root)

def mesh_op(root, m, smooth=True):
    o = bpy.context.object; o.data.materials.append(m)
    if smooth:
        for p in o.data.polygons: p.use_smooth = True
    o.parent = root; return o

def disc(root, m, r, y=0., t=.06, bevel=.02, z=0.):
    bpy.ops.mesh.primitive_cylinder_add(vertices=128, radius=r, depth=t, location=(0, y, z), rotation=(math.pi / 2, 0, 0))
    o = mesh_op(root, m)
    b = o.modifiers.new('b', 'BEVEL'); b.width = bevel; b.segments = 4; b.limit_method = 'ANGLE'
    return o

def torus(root, m, R, r, loc=(0, 0, 0), rot=(math.pi / 2, 0, 0), sc=(1, 1, 1)):
    bpy.ops.mesh.primitive_torus_add(major_radius=R, minor_radius=r, major_segments=128, minor_segments=24, location=loc, rotation=rot)
    o = mesh_op(root, m); o.scale = sc; return o

def ball(root, m, r, loc, sc=(1, 1, 1)):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=32, ring_count=16, radius=r, location=loc)
    o = mesh_op(root, m); o.scale = sc; return o

def bail(root, m, z):
    """tasima halkasi: ustu TOP hizasinda, altta z noktasina baglanir"""
    torus(root, m, .10, .028, (0, 0, TOP - .13))
    n = max(0, TOP - .26 - z)
    bpy.ops.mesh.primitive_cylinder_add(vertices=32, radius=.05, depth=n + .06, location=(0, 0, z + n / 2)); mesh_op(root, m)
    ball(root, m, .068, (0, 0, TOP - .25), (1, 1, .7))

def rim(root, m, R, z=0., beads=64):
    torus(root, m, R, .045, (0, 0, z)); torus(root, m, R - .105, .018, (0, -.05, z))
    for i in range(beads):
        a = 2 * math.pi * i / beads
        ball(root, m, .026, ((R - .062) * math.cos(a), -.045, z + (R - .062) * math.sin(a)))

def circle(cx, cz, r, n=160, a0=0., a1=2 * math.pi):
    return [(cx + r * math.cos(a), cz + r * math.sin(a)) for a in np.linspace(a0, a1, n, endpoint=False)]

def star(cx, cz, r, rot=math.pi, n=5, k=None):
    k = k or math.sin(math.radians(18)) / math.sin(math.radians(54))
    return [(cx + (r if i % 2 == 0 else r * k) * math.cos(rot + i * math.pi / n),
             cz + (r if i % 2 == 0 else r * k) * math.sin(rot + i * math.pi / n)) for i in range(2 * n)]

def crescent(cx, cz, R, r, d, cut=0.):
    """tek kontur hilal: dis yaricap R, ic yaricap r, ic merkez d saga kayik"""
    x = (R * R - r * r + d * d) / (2 * d); z = math.sqrt(max(0, R * R - x * x))
    a = math.atan2(z, x); b = math.atan2(z, x - d)
    while cut and R - math.hypot(d + r * math.cos(b), r * math.sin(b)) < cut: b += .004
    if cut: a = math.atan2(r * math.sin(b), d + r * math.cos(b)) + .5 * cut / R
    out = [(cx + R * math.cos(t), cz + R * math.sin(t)) for t in np.linspace(a, 2 * math.pi - a, 140)]
    inn = [(cx + d + r * math.cos(t), cz + r * math.sin(t)) for t in np.linspace(2 * math.pi - b, b, 140)][1:-1]
    return out + inn

def ayyildiz(G, x0, z0, cut=0.):
    """resmi oranlar; G bayrak eni, x0 ucurum kenari, z0 dusey merkez"""
    return crescent(x0 + .5 * G, z0, .25 * G, .2 * G, .0625 * G, cut), star(x0 + (.3625 + 1 / 3 + .125) * G, z0, .125 * G)

def path_conts(paths, n=260):
    r = []
    for d in paths:
        for s in parse_path(d).continuous_subpaths():
            L = s.length()
            if L < 1e-3: continue
            pts = []
            for seg in s:
                k = 1 if type(seg).__name__ == 'Line' else max(3, int(n * seg.length() / L))
                pts += [seg.point(t) for t in np.linspace(0, 1, k, endpoint=False)]
            c = []
            for p in pts:
                if not c or abs(complex(*c[-1]) - p) > 1e-4: c.append((p.real, p.imag))
            # kaynak sekildeki kil gibi ince sivrilikleri at
            q = np.array(c); a = q - np.roll(q, 1, 0); b = np.roll(q, -1, 0) - q
            cs = (a * b).sum(1) / (np.linalg.norm(a, axis=1) * np.linalg.norm(b, axis=1) + 1e-9)
            c = [p for p, k in zip(c, cs) if k > -.985]
            if len(c) > 2: r.append(c)
    return r

def fit(conts, w=None, h=None, cx=0., cz=0., flip=True):
    a = np.array([p for c in conts for p in c]); lo, hi = a.min(0), a.max(0); s = 1e9
    if w: s = min(s, w / (hi[0] - lo[0]))
    if h: s = min(s, h / (hi[1] - lo[1]))
    m = (lo + hi) / 2; f = -1 if flip else 1
    return [[(cx + (x - m[0]) * s, cz + f * (z - m[1]) * s) for x, z in c] for c in conts]

_fonts = {}
def text(s, font, rtl=False, track=0.):
    if font not in _fonts: _fonts[font] = TTFont(os.path.join(SRC, font))
    f = _fonts[font]; gs = f.getGlyphSet(); cm = f.getBestCmap(); x = 0; out = []
    for ch in (reversed(s) if rtl else s):
        g = cm[ord(ch)]; pen = SVGPathPen(gs); gs[g].draw(pen)
        if pen.getCommands(): out += [[(px + x, pz) for px, pz in c] for c in path_conts([pen.getCommands()], 120)]
        x += gs[g].width + track
    return out

SHAPES = json.load(open(os.path.join(SRC, 'shapes_ccby.json')))

def rrect(w, h, r, cx=0., cz=0., n=14):
    p = []
    for sx, sz, a in ((1, 1, 0), (-1, 1, 1), (-1, -1, 2), (1, -1, 3)):
        for t in np.linspace(0, math.pi / 2, n):
            q = a * math.pi / 2 + t
            p.append((cx + sx * (w / 2 - r) + r * math.cos(q), cz + sz * (h / 2 - r) + r * math.sin(q)))
    return p

# ---------------------------------------------------------------- kolyeler
CZ = -.17; R0 = 1.12

def flag_image(path, n=1200):
    from PIL import Image, ImageDraw
    k = 2; G = n * k; im = Image.new('RGB', (G * 3 // 2, G), (227, 10, 23)); d = ImageDraw.Draw(im)
    for c in ayyildiz(1, 0, .5): d.polygon([(x * G, z * G) for x, z in c], fill=(255, 255, 255))
    im.resize((n * 3 // 2, n), Image.LANCZOS).save(path)

def bayrak(root):
    reset.area((-5, -.9, 1.5), 1.2, 260); reset.bg.inputs[1].default_value = .22
    g = GOLD(); p = os.path.join(bpy.app.tempdir, 'flag.png'); flag_image(p)
    w, h, top = 2.12, 2.12 / 1.5, .98
    nx, nz = 150, 100; bm = bmesh.new(); uv = bm.loops.layers.uv.new(); v = {}
    for j in range(nz + 1):
        for i in range(nx + 1):
            u, t = i / nx, j / nz
            k = t ** .8
            y = k * (.15 * math.sin(u * 9.2 + t * 1.6 + .5) + .035 * math.sin(u * 19 - t * 3))
            v[i, j] = bm.verts.new(((u - .5) * w * (1 - .035 * k), y, top - t * h - .02 * k * math.cos(u * 9.2 + .9)))
    for j in range(nz):
        for i in range(nx):
            f = bm.faces.new((v[i, j + 1], v[i + 1, j + 1], v[i + 1, j], v[i, j])); f.smooth = True
            for l, (a, b) in zip(f.loops, ((i, j + 1), (i + 1, j + 1), (i + 1, j), (i, j))): l[uv].uv = (a / nx, 1 - b / nz)
    me = bpy.data.meshes.new('f'); bm.to_mesh(me); o = add(bpy.data.objects.new('f', me), root)
    so = o.modifiers.new('s', 'SOLIDIFY'); so.thickness = .012
    m = mat('cloth', (1, 1, 1), 0, .42); b = m.node_tree.nodes['Principled BSDF']
    t = m.node_tree.nodes.new('ShaderNodeTexImage'); t.image = bpy.data.images.load(p); m.node_tree.links.new(t.outputs[0], b.inputs['Base Color'])
    b.inputs['Sheen Weight'].default_value = .25; me.materials.append(m)
    bpy.ops.mesh.primitive_cylinder_add(vertices=48, radius=.038, depth=2.26, location=(0, 0, top + .01), rotation=(0, math.pi / 2, 0)); mesh_op(root, g)
    for s in (-1, 1): ball(root, g, .075, (s * 1.15, 0, top + .01)); ball(root, g, .04, (s * 1.24, 0, top + .01))
    # askidan halkaya iki kol
    for s in (-1, 1):
        a, b_ = Vector((s * .62, 0, top)), Vector((0, 0, TOP - .24)); dv = b_ - a
        bpy.ops.mesh.primitive_cylinder_add(vertices=24, radius=.016, depth=dv.length, location=(a + b_) / 2, rotation=dv.to_track_quat('Z', 'Y').to_euler()); mesh_op(root, g)
        ball(root, g, .04, a)
    bail(root, g, TOP - .26)

def medal(root, frame, field, R=R0):
    disc(root, frame, R, .03, .10, z=CZ); disc(root, field, R - .09, -.03, .05, .005, z=CZ); rim(root, frame, R, CZ); bail(root, frame, CZ + R)

def madalyon(root):
    medal(root, GOLD(), RED())
    c, s = ayyildiz(2.35, -1.36, CZ, .014); w = SILVER(.12)
    contours([c], root, w, -.08, .04, .013); contours([s], root, w, -.08, .04, .02)

def ayyildiz_altin(root):
    g = GOLD(.13)
    contours([crescent(-.10, CZ, 1.12, .90, .27, .05)], root, g, 0, .075, .035, 6)
    contours([star(.36, CZ, .50)], root, RED(), 0, .05, .05, 5)
    contours([star(.36, CZ, .54)], root, g, .05, .03, .03, 4)
    # yildizi hilale baglayan ince cubuk
    bpy.ops.mesh.primitive_cylinder_add(vertices=24, radius=.022, depth=.9, location=(-.45, .06, CZ), rotation=(0, math.pi / 2, 0)); mesh_op(root, g)
    bail(root, g, CZ + 1.13)

def bozkurt(root):
    s = SILVER(.2); medal(root, s, mat('gok', srgb('0A63B8'), 0, .2, 1, dome=.22))
    contours(fit(path_conts(SHAPES['wolf-howl']), 1.86, 1.86, 0, CZ), root, s, -.075, .02, .022)

def wolf_mesh(root, m, height, base):
    bpy.ops.import_scene.gltf(filepath=os.path.join(SRC, 'wolf_cc0.glb'))
    o = [x for x in bpy.context.scene.objects if x.type == 'MESH' and x.name.startswith('Wolf')][0]
    co = [o.matrix_world @ v.co for v in o.data.vertices]
    a = np.array([c[:] for c in co]); lo, hi = a.min(0), a.max(0)
    L = hi[1] - lo[1]; Z = hi[2] - lo[2]
    # model -y ya da +y'ye bakar: kafa tarafi daha yuksek olandir
    front = -1 if a[a[:, 1] < lo[1] + .2 * L][:, 2].max() > a[a[:, 1] > hi[1] - .2 * L][:, 2].max() else 1
    mid = (lo + hi) / 2; P = a - [mid[0], mid[1], lo[2]]; P[:, 1] *= front       # kafa +y
    py, pz = .20 * L, .60 * Z                                                    # boyun mafsali
    out = []
    for x, y, z in P:
        t = np.clip((y - py + .25 * (z - pz)) / (.16 * L), 0, 1); t = t * t * (3 - 2 * t)
        if z < .42 * Z: t = 0
        q = math.radians(38) * t; dy, dz = y - py, z - pz
        out.append((x, py + dy * math.cos(q) - dz * math.sin(q), pz + dy * math.sin(q) + dz * math.cos(q)))
    P = np.array(out); P -= [0, 0, P[:, 2].min()]; k = height / P[:, 2].max()
    me = o.data; me.transform(Matrix.Identity(4))
    for v, (x, y, z) in zip(me.vertices, P): v.co = (y * k, x * k, base + z * k)  # yandan gorunum, saga bakar
    o.parent = None; o.matrix_world = Matrix.Identity(4); me.materials.clear(); me.materials.append(m)
    bm = bmesh.new(); bm.from_mesh(me); bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-4)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    for f in bm.faces: f.smooth = False
    bm.to_mesh(me); bm.free(); o.parent = root; return o

def kurt_hilal(root):
    g = GOLD(.13)
    contours([[(x, z) for x, z in crescent(0, 0, 1.12, .90, .20, .06)]], root, g, 0, .075, .035, 6)
    c = bpy.context.scene.collection.objects[-1]; c.rotation_euler = (math.pi / 2, math.radians(-90), 0); c.location = (0, 0, CZ)
    tip = [(-.63, CZ + .91), (.63, CZ + .91)]
    for x, z in tip:
        a, b_ = Vector((x, 0, z)), Vector((0, 0, TOP - .24)); dv = b_ - a
        bpy.ops.mesh.primitive_cylinder_add(vertices=24, radius=.02, depth=dv.length, location=(a + b_) / 2, rotation=dv.to_track_quat('Z', 'Y').to_euler()); mesh_op(root, g)
        ball(root, g, .055, a)
    o = wolf_mesh(root, mat('kurt', (.34, .37, .43), 1, .30, dome=.15), 1.28, CZ - .86); o.location.x = .02
    bail(root, g, TOP - .26)

def kurt_basi(root):
    g = GOLD(); medal(root, g, mat('siyah', (.012, .012, .016), 0, .16, 1, dome=.22))
    contours(fit(path_conts(SHAPES['wolf-head']), 1.68, 1.6, .02, CZ), root, SILVER(.16), -.08, .03, .022)

def foto_madalyon(root):
    g = GOLD(); medal(root, g, DGOLD())
    p = os.path.join(SRC, 'ataturk.png')
    r = R0 - .13; bm = bmesh.new(); uv = bm.loops.layers.uv.new()
    vs = [bm.verts.new((x, -.062, CZ + z)) for x, z in circle(0, 0, r)]; f = bm.faces.new(vs)
    for l in f.loops: l[uv].uv = (.5 + l.vert.co.x / r / 2, .5 + (l.vert.co.z - CZ) / r / 2)
    if f.normal.y > 0: f.normal_flip()
    me = bpy.data.meshes.new('p'); bm.to_mesh(me); o = add(bpy.data.objects.new('p', me), root)
    m = mat('photo', (1, 1, 1), 0, .3, .6); b = m.node_tree.nodes['Principled BSDF']
    t = m.node_tree.nodes.new('ShaderNodeTexImage'); t.image = bpy.data.images.load(p)
    m.node_tree.links.new(t.outputs[0], b.inputs['Base Color']); me.materials.append(m)

def imza(root):
    g = GOLD(.14); c = fit(json.load(open(os.path.join(SRC, 'imza.json'))), 2.02, .92, 0, CZ + .2)
    contours([rrect(2.34, 1.24, .2, 0, CZ + .2)], root, g, .03, .04, .04); contours([rrect(2.2, 1.10, .15, 0, CZ + .2)], root, RED(), -.03, .02, .01)
    contours(c, root, g, -.075, .02, .017); bail(root, g, CZ + .85)

def sonsuz(root):
    g = GOLD(.14); k = mat('siyah', (.012, .012, .016), 0, .16, 1); z0 = CZ
    contours([rrect(2.3, 1.72, .26, 0, z0)], root, g, .03, .05, .045, 5); contours([rrect(2.14, 1.56, .2, 0, z0)], root, k, -.05, .02, .01)
    contours(fit(text('1881', 'cinzel.woff', track=20), 1.6, .46, 0, z0 + .36, False), root, g, -.09, .02, .014)
    contours(fit(text('193', 'cinzel.woff', track=20), 1.0, .46, -.36, z0 - .34, False), root, g, -.09, .02, .014)
    # sonsuzluk: 8 rakami yatik
    a = .3; pts = [(a * 1.18 * math.cos(t) / (1 + math.sin(t) ** 2), a * 1.5 * math.sin(t) * math.cos(t) / (1 + math.sin(t) ** 2)) for t in np.linspace(0, 2 * math.pi, 120, endpoint=False)]
    cu = bpy.data.curves.new('i', 'CURVE'); cu.dimensions = '3D'; cu.bevel_depth = .046; cu.bevel_resolution = 6
    sp = cu.splines.new('POLY'); sp.points.add(len(pts) - 1); sp.use_cyclic_u = True
    for q, (x, z) in zip(sp.points, pts): q.co = (x + .60, -.105, z + z0 - .34, 1)
    cu.materials.append(g); add(bpy.data.objects.new('i', cu), root)
    bpy.ops.mesh.primitive_cylinder_add(vertices=24, radius=.014, depth=1.5, location=(0, -.09, z0 + .02), rotation=(0, math.pi / 2, 0)); mesh_op(root, g)
    bail(root, g, z0 + .88)

def gokturk(root):
    """Bengu tas: (Orhun yazisiyla 'Turk', sagdan sola)"""
    g = GOLD(.16); st = mat('tas', (.075, .082, .095), 0, .55, .25, bump=1., scale=4, dome=.3)
    w, h = 2.0, 1.95; b = CZ - 1.05
    arch = [(-w / 2, b), (w / 2, b), (w / 2, b + 1.45)] + [(w / 2 * math.cos(t), b + 1.45 + (h - 1.45) * math.sin(t)) for t in np.linspace(0, math.pi, 60)][1:-1] + [(-w / 2, b + 1.45)]
    contours([arch], root, st, 0, .11, .04)
    ins = [(x * .9, (z - CZ) * .9 + CZ) for x, z in arch]; ins2 = [(x * .865, (z - CZ) * .865 + CZ) for x, z in arch]
    contours([ins, ins2], root, g, -.14, .012, .008)
    t = text('\U00010C45\U00010C07\U00010C3C\U00010C30', 'oldturkic.woff', rtl=True, track=70)
    contours(fit(t, 1.56, .8, 0, CZ - .30, False), root, g, -.145, .03, .012)
    cr, s = crescent(-.09, CZ + .50, .25, .20, .0625, .02), star(.20, CZ + .50, .125)
    contours([cr], root, g, -.145, .02, .008); contours([s], root, g, -.145, .02, .008); bail(root, g, CZ + .92)

def kayi(root):
    """Kayi boyu damgasi: iki ok, ortada yay"""
    g = GOLD(.15); medal(root, g, mat('yesil', srgb('0A4F32'), 0, .2, 1, dome=.22)); y = -.08
    def bar(pts): contours([[(x, z + CZ) for x, z in pts]], root, g, y, .025, .02)
    t = .085
    bar([(-t, .56), (-.0, .70), (t, .56), (t, -.05), (0, -.05), (-t, -.05)]) if False else None
    for s in (-1, 1):
        c = s * .62; bar([(c - t, -.52), (c + t, -.52), (c + t, .52), (c - t, .52)])
    # ortadaki Y: yay ve ok
    bar([(-t, -.52), (t, -.52), (t, -.02), (.40, .42), (.34, .56), (.24, .52), (0, .19), (-.24, .52), (-.34, .56), (-.40, .42), (-t, -.02)])

def kilic(root):
    s = SILVER(.12); g = GOLD(.15); c = fit(path_conts(SHAPES['crossed-sabres']), 2.25, 2.1, 0, CZ)
    contours(c, root, s, -.02, .045, .009, 4)
    contours([crescent(-.08, CZ + .66, .26, .205, .065, .03)], root, g, 0, .05, .014)
    contours([star(.215, CZ + .66, .13)], root, g, 0, .05, .014)
    bpy.ops.mesh.primitive_cylinder_add(vertices=24, radius=.02, depth=2.0, location=(0, .06, CZ + .98), rotation=(0, math.pi / 2, 0)); mesh_op(root, g)
    bpy.ops.mesh.primitive_cylinder_add(vertices=24, radius=.018, depth=.5, location=(-.25, .06, CZ + .8)); mesh_op(root, g)
    bpy.ops.mesh.primitive_cylinder_add(vertices=24, radius=.018, depth=.42, location=(.20, .06, CZ + .85)); mesh_op(root, g)
    bail(root, g, CZ + 1.0)

def nazar(root):
    g = GOLD(.15)
    ball(root, mat('n1', srgb('0A2FA8'), 0, .04, 1), 1.08, (0, 0, CZ), (1, .24, 1))
    for r, c, y in ((.70, 'F4F8FF', -.205), (.47, '4DB6F2', -.243), (.23, '05070F', -.272)):
        ball(root, mat('n', srgb(c), 0, .04, 1), r, (0, y, CZ), (1, .10, 1))
    torus(root, g, 1.09, .05, (0, 0, CZ)); bail(root, g, CZ + 1.1)

def selcuklu(root):
    g = GOLD(.15); tq = mat('turkuaz', srgb('078C90'), 0, .16, 1, dome=.25); nv = mat('lacivert', srgb('0B2A6B'), 0, .16, 1)
    k8 = math.cos(math.pi / 4) / math.cos(math.pi / 8)
    def st8(r, a=math.pi / 8): return star(0, CZ, r, a, 8, k8)
    e = 0.
    contours([st8(1.14, e)], root, g, .03, .05, .035); contours([st8(1.02, e)], root, tq, -.04, .03, .01)
    contours([st8(.78, e), st8(.71, e)], root, g, -.075, .02, .012); contours([st8(.71, e)], root, nv, -.062, .015, .004)
    for i in range(8):
        a = i * math.pi / 4
        p = [(.15, 0), (.33, .085), (.60, 0), (.33, -.085)]
        contours([[(x * math.cos(a) - z * math.sin(a), CZ + x * math.sin(a) + z * math.cos(a)) for x, z in p]], root, g, -.09, .015, .012)
    ball(root, RED(), .115, (0, -.10, CZ), (1, .5, 1)); bail(root, g, CZ + 1.12)

ITEMS = dict(bayrak=bayrak, ayyildiz=ayyildiz_altin, madalyon=madalyon, bozkurt=bozkurt, kurt_hilal=kurt_hilal, kurt_basi=kurt_basi,
             ataturk=foto_madalyon, imza=imza, sonsuz=sonsuz, gokturk=gokturk, kayi=kayi, kilic=kilic, nazar=nazar, selcuklu=selcuklu)

def shot(path, w, h, samples):
    s = bpy.context.scene; s.render.resolution_x = w; s.render.resolution_y = h; s.cycles.samples = samples
    s.render.filepath = path; bpy.ops.render.render(write_still=True)

def zincir(out):
    for name, m in (('altin', GOLD), ('gumus', SILVER)):
        for k, rot in (('yuz', 0), ('yan', math.pi / 2)):
            root = reset(); bpy.context.scene.camera.data.ortho_scale = 2.4
            torus(root, m(.14), .62, .20, sc=(1, 1.45, 1)); root.rotation_euler[2] = rot
            shot(f'{out}/zincir_{name}_{k}.png', 96, 128, 64)

if __name__ == '__main__':
    out, kip, ids = sys.argv[1], sys.argv[2], sys.argv[3:]
    os.makedirs(out, exist_ok=True)
    if kip == 'zincir': zincir(out); sys.exit()
    for i in ids or ITEMS:
        root = reset(); ITEMS[i](root)
        if kip == 'still': shot(f'{out}/{i}.png', W * 2, H * 2, 96)
        elif kip == 'draft': shot(f'{out}/{i}.png', W, H, 24)
        else:
            for f in range(FRAMES):
                if os.path.exists(f'{out}/{i}_{f:02d}.png'): continue
                root.rotation_euler[2] = math.radians(-YAW + 2 * YAW * f / (FRAMES - 1)); shot(f'{out}/{i}_{f:02d}.png', W, H, 26)
        print('OK', i, flush=True)
