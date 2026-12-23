"""Bamboo mascot studio: shared helpers to model, rig, animate and render the
onboarding mascots in Blender 5.2 (EEVEE).

Every mascot script (m01_take.py ...) builds its character from scratch with
these helpers, lays its eight onboarding moments on one timeline, bakes the
spring follow-through, saves a .blend project and renders the clips:

  blender -b -P m01_take.py -- --save --clips all
  blender -b -P m01_take.py -- --stills 1,40,90 --res 360

Design rules for every character:
  * no visible joints: smooth revolved bodies, noodle limbs, lattice bends
  * squash and stretch keeps the volume, every move has anticipation and
    follow-through, ears / leaves / tassels are baked springs
  * every clip starts and ends on the same rest pose, so the app can chain
    idle -> moment -> idle without a jump
"""
import bpy, bmesh, math, os, sys, random
from mathutils import Vector, Matrix, Euler, Quaternion
from bpy_extras import anim_utils

FPS = 30
STUDIO = "C:/Users/rishi/BambooStudio/mascots"
FONT = "C:/Windows/Fonts/ARLRDBD.TTF"
UP = Vector((0, 0, 1))


# --------------------------------------------------------------- utilities
def opts():
    a = sys.argv[sys.argv.index('--') + 1:] if '--' in sys.argv else []
    o = {'save': False, 'stills': [], 'clips': [], 'res': 640, 'samples': 32,
         'out': None, 'sheet': None}
    i = 0
    while i < len(a):
        k = a[i]
        if k == '--save': o['save'] = True
        elif k == '--stills': o['stills'] = [int(x) for x in a[i + 1].split(',') if x]; i += 1
        elif k == '--clips': o['clips'] = a[i + 1].split(','); i += 1
        elif k == '--res': o['res'] = int(a[i + 1]); i += 1
        elif k == '--samples': o['samples'] = int(a[i + 1]); i += 1
        elif k == '--out': o['out'] = a[i + 1]; i += 1
        i += 1
    return o


def srgb(h):
    """'#RRGGBB' -> linear RGBA tuple for node inputs."""
    h = h.lstrip('#')
    c = [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    lin = [x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4 for x in c]
    return (lin[0], lin[1], lin[2], 1.0)


def lerp(a, b, t):
    return a + (b - a) * t


def clamp(x, a=0.0, b=1.0):
    return max(a, min(b, x))


def link(ob, parent=None):
    bpy.context.scene.collection.objects.link(ob)
    if parent is not None:
        ob.parent = parent
    return ob


def empty(name, loc=(0, 0, 0), parent=None, size=0.15, rot=None):
    ob = bpy.data.objects.new(name, None)
    ob.empty_display_size = size
    ob.location = loc
    if rot is not None:
        ob.rotation_euler = rot
    return link(ob, parent)


def mesh_obj(name, verts, faces, parent=None, mat=None, smooth=True, uvs=None):
    me = bpy.data.meshes.new(name)
    me.from_pydata([tuple(v) for v in verts], [], faces)
    me.update()
    if uvs is not None:
        ul = me.uv_layers.new(name='UVMap')
        for poly in me.polygons:
            for li in poly.loop_indices:
                ul.data[li].uv = uvs[me.loops[li].vertex_index]
    if smooth:
        me.shade_smooth()
    if mat is not None:
        me.materials.append(mat)
    ob = bpy.data.objects.new(name, me)
    return link(ob, parent)


def look_rot(direction, up=UP):
    """Rotation whose -Y points along direction (faces outward) and Z up."""
    y = -direction.normalized()
    x = y.cross(up)
    if x.length < 1e-6:
        x = Vector((1, 0, 0))
    x.normalize()
    z = x.cross(y).normalized()
    m = Matrix((x, y, z)).transposed()
    return m.to_euler()


# --------------------------------------------------------------- scene
def new_scene(res=640, samples=32):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    sc = bpy.context.scene
    r = sc.render
    r.engine = 'BLENDER_EEVEE'
    r.resolution_x = r.resolution_y = res
    r.resolution_percentage = 100
    r.film_transparent = True
    r.fps = FPS
    r.image_settings.file_format = 'PNG'
    r.image_settings.color_mode = 'RGBA'
    r.image_settings.compression = 15
    sc.view_settings.view_transform = 'Standard'
    e = sc.eevee
    e.taa_render_samples = samples
    e.use_shadows = True
    e.shadow_ray_count = 3
    e.shadow_step_count = 8
    e.use_fast_gi = True
    e.use_raytracing = True
    w = bpy.data.worlds.new('studio')
    sc.world = w
    nt = w.node_tree
    nt.nodes.clear()
    tc = nt.nodes.new('ShaderNodeTexCoord')
    sep = nt.nodes.new('ShaderNodeSeparateXYZ')
    mr = nt.nodes.new('ShaderNodeMapRange')
    mr.inputs['From Min'].default_value = -1
    mr.inputs['From Max'].default_value = 1
    cr = nt.nodes.new('ShaderNodeValToRGB')
    el = cr.color_ramp.elements
    el[0].position = 0.0; el[0].color = srgb('#3a342e')
    el[1].position = 1.0; el[1].color = srgb('#c9d4e6')
    mid = el.new(0.5); mid.color = srgb('#8a8784')
    bg = nt.nodes.new('ShaderNodeBackground')
    bg.inputs['Strength'].default_value = 0.38
    out = nt.nodes.new('ShaderNodeOutputWorld')
    nt.links.new(tc.outputs['Generated'], sep.inputs[0])
    nt.links.new(sep.outputs['Z'], mr.inputs['Value'])
    nt.links.new(mr.outputs['Result'], cr.inputs['Fac'])
    nt.links.new(cr.outputs['Color'], bg.inputs['Color'])
    nt.links.new(bg.outputs[0], out.inputs[0])
    return sc


def aim(ob, target):
    d = Vector(target) - ob.location
    ob.rotation_euler = d.to_track_quat('-Z', 'Y').to_euler()


def camera(target=(0, 0, 1.45), frame_h=4.1, lens=85, elev=7.0):
    sc = bpy.context.scene
    cd = bpy.data.cameras.new('cam')
    cd.lens = lens
    cd.sensor_fit = 'VERTICAL'
    cd.sensor_height = 24
    cd.clip_start = 0.5
    cd.clip_end = 200
    cam = link(bpy.data.objects.new('cam', cd))
    d = frame_h * lens / 24
    t = Vector(target)
    a = math.radians(elev)
    cam.location = t + Vector((0, -d * math.cos(a), d * math.sin(a)))
    aim(cam, t)
    sc.camera = cam
    return cam


def area(name, loc, target, energy, size, color='#ffffff', shape='DISK'):
    ld = bpy.data.lights.new(name, 'AREA')
    ld.energy = energy
    ld.size = size
    ld.shape = shape
    ld.color = srgb(color)[:3]
    ob = link(bpy.data.objects.new(name, ld))
    ob.location = loc
    aim(ob, target)
    return ob


def studio_lights(k=1.0, key_col='#fff1e0', fill_col='#dfe8ff', rim_col='#ffffff'):
    t = (0, 0, 1.1)
    return [
        area('key', (-5.0, -7.0, 7.5), t, 1500 * k, 5.0, key_col),
        area('fill', (7.0, -6.0, 2.2), t, 320 * k, 7.0, fill_col),
        area('rim', (4.5, 6.5, 5.5), t, 2600 * k, 3.0, rim_col),
        area('kick', (-5.5, 5.0, 2.8), t, 1000 * k, 3.0, '#e8efff'),
        area('bounce', (0.0, -4.0, -1.5), t, 120 * k, 6.0, '#fff4e6'),
    ]


# --------------------------------------------------------------- materials
def _bsdf(m):
    return m.node_tree.nodes.get('Principled BSDF')


def mat(name, color, rough=0.5, sss=0.0, sheen=0.0, coat=0.0, spec=0.5,
        metal=0.0, emit=None, emit_k=0.0, sss_r=(0.5, 0.25, 0.12)):
    m = bpy.data.materials.new(name)
    b = _bsdf(m)
    b.inputs['Base Color'].default_value = srgb(color) if isinstance(color, str) else color
    b.inputs['Roughness'].default_value = rough
    b.inputs['Metallic'].default_value = metal
    b.inputs['Specular IOR Level'].default_value = spec
    if sss:
        b.inputs['Subsurface Weight'].default_value = sss
        b.inputs['Subsurface Radius'].default_value = sss_r
        b.inputs['Subsurface Scale'].default_value = 0.08
    if sheen:
        b.inputs['Sheen Weight'].default_value = sheen
        b.inputs['Sheen Roughness'].default_value = 0.45
    if coat:
        b.inputs['Coat Weight'].default_value = coat
        b.inputs['Coat Roughness'].default_value = 0.06
    if emit:
        b.inputs['Emission Color'].default_value = srgb(emit)
        b.inputs['Emission Strength'].default_value = emit_k
    m.diffuse_color = srgb(color) if isinstance(color, str) else color
    return m


def ramp_mat(name, stops, lo=0.0, hi=2.0, axis='Z', rough=0.5, sss=0.0,
             sheen=0.0, coat=0.0, spec=0.5, noise=0.0, bump=0.0):
    """Base colour runs through `stops` [(pos, '#hex')] along an object axis."""
    m = mat(name, stops[0][1], rough, sss, sheen, coat, spec)
    nt = m.node_tree
    b = _bsdf(m)
    tc = nt.nodes.new('ShaderNodeTexCoord')
    sep = nt.nodes.new('ShaderNodeSeparateXYZ')
    nt.links.new(tc.outputs['Object'], sep.inputs[0])
    mr = nt.nodes.new('ShaderNodeMapRange')
    mr.inputs['From Min'].default_value = lo
    mr.inputs['From Max'].default_value = hi
    src = sep.outputs[{'X': 0, 'Y': 1, 'Z': 2}[axis]]
    if noise:
        nz = nt.nodes.new('ShaderNodeTexNoise')
        nz.inputs['Scale'].default_value = 3.0
        add = nt.nodes.new('ShaderNodeMath')
        add.operation = 'MULTIPLY_ADD'
        nt.links.new(tc.outputs['Object'], nz.inputs['Vector'])
        nt.links.new(nz.outputs['Fac'], add.inputs[0])
        add.inputs[1].default_value = noise
        nt.links.new(src, add.inputs[2])
        src = add.outputs[0]
    nt.links.new(src, mr.inputs['Value'])
    cr = nt.nodes.new('ShaderNodeValToRGB')
    el = cr.color_ramp.elements
    el[0].position = stops[0][0]; el[0].color = srgb(stops[0][1])
    el[1].position = stops[-1][0]; el[1].color = srgb(stops[-1][1])
    for p, c in stops[1:-1]:
        e = el.new(p); e.color = srgb(c)
    nt.links.new(mr.outputs['Result'], cr.inputs['Fac'])
    nt.links.new(cr.outputs['Color'], b.inputs['Base Color'])
    if bump:
        nz2 = nt.nodes.new('ShaderNodeTexNoise')
        nz2.inputs['Scale'].default_value = 40.0
        nz2.inputs['Detail'].default_value = 4.0
        bp = nt.nodes.new('ShaderNodeBump')
        bp.inputs['Strength'].default_value = bump
        bp.inputs['Distance'].default_value = 0.02
        nt.links.new(tc.outputs['Object'], nz2.inputs['Vector'])
        nt.links.new(nz2.outputs['Fac'], bp.inputs['Height'])
        nt.links.new(bp.outputs['Normal'], b.inputs['Normal'])
    m['ramp'] = cr.name
    return m


def emissive(name, color, k=4.0):
    m = bpy.data.materials.new(name)
    nt = m.node_tree
    nt.nodes.clear()
    em = nt.nodes.new('ShaderNodeEmission')
    em.inputs['Color'].default_value = srgb(color)
    em.inputs['Strength'].default_value = k
    out = nt.nodes.new('ShaderNodeOutputMaterial')
    nt.links.new(em.outputs[0], out.inputs['Surface'])
    m.diffuse_color = srgb(color)
    return m


def radial_mat(name, color, alpha=1.0, power=1.6, emit=0.0, uv_center=(0.5, 0.5)):
    """Soft disc on a UV'd patch: alpha falls from the centre to the rim.
    Returns the material; its 'k' value node scales alpha (keyframeable)."""
    m = bpy.data.materials.new(name)
    m.surface_render_method = 'BLENDED'
    nt = m.node_tree
    nt.nodes.clear()
    tc = nt.nodes.new('ShaderNodeTexCoord')
    sub = nt.nodes.new('ShaderNodeVectorMath'); sub.operation = 'SUBTRACT'
    sub.inputs[1].default_value = (uv_center[0], uv_center[1], 0)
    ln = nt.nodes.new('ShaderNodeVectorMath'); ln.operation = 'LENGTH'
    mr = nt.nodes.new('ShaderNodeMapRange')
    mr.inputs['From Min'].default_value = 0.0
    mr.inputs['From Max'].default_value = 0.5
    mr.inputs['To Min'].default_value = 1.0
    mr.inputs['To Max'].default_value = 0.0
    pw = nt.nodes.new('ShaderNodeMath'); pw.operation = 'POWER'
    pw.inputs[1].default_value = power
    k = nt.nodes.new('ShaderNodeValue'); k.name = 'k'; k.label = 'k'
    k.outputs[0].default_value = alpha
    mul = nt.nodes.new('ShaderNodeMath'); mul.operation = 'MULTIPLY'
    tr = nt.nodes.new('ShaderNodeBsdfTransparent')
    if emit:
        sh = nt.nodes.new('ShaderNodeEmission')
        sh.inputs['Color'].default_value = srgb(color)
        sh.inputs['Strength'].default_value = emit
    else:
        sh = nt.nodes.new('ShaderNodeBsdfDiffuse')
        sh.inputs['Color'].default_value = srgb(color)
    mix = nt.nodes.new('ShaderNodeMixShader')
    out = nt.nodes.new('ShaderNodeOutputMaterial')
    L = nt.links.new
    L(tc.outputs['UV'], sub.inputs[0]); L(sub.outputs[0], ln.inputs[0])
    L(ln.outputs['Value'], mr.inputs['Value']); L(mr.outputs['Result'], pw.inputs[0])
    L(pw.outputs[0], mul.inputs[0]); L(k.outputs[0], mul.inputs[1])
    L(mul.outputs[0], mix.inputs['Fac'])
    L(tr.outputs[0], mix.inputs[1]); L(sh.outputs[0], mix.inputs[2])
    L(mix.outputs[0], out.inputs['Surface'])
    m.diffuse_color = srgb(color)
    return m


def alpha_k(m):
    """The keyframeable alpha/strength value socket of a radial material."""
    return m.node_tree.nodes['k'].outputs[0]


# --------------------------------------------------------------- geometry
def catmull(pts, n=10):
    """Smooth 2D polyline through pts (Catmull-Rom), n samples per segment."""
    P = [pts[0]] + list(pts) + [pts[-1]]
    out = []
    for i in range(1, len(P) - 2):
        p0, p1, p2, p3 = (Vector(P[j]) for j in (i - 1, i, i + 1, i + 2))
        for s in range(n):
            t = s / n
            t2, t3 = t * t, t * t * t
            out.append(0.5 * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2
                              + (-p0 + 3 * p1 - 3 * p2 + p3) * t3))
    out.append(Vector(pts[-1]))
    return out


def lathe(name, profile, segs=72, n=8, sx=1.0, sy=1.0, mat=None, parent=None,
          front_push=0.0):
    """Revolve a (radius, z) profile, bottom to top, round the Z axis.
    sx/sy make the cross-section elliptic; front_push bulges the -Y side."""
    pts = catmull(profile, n)
    verts, faces, uvs = [], [], []
    rings = []
    for (r, z) in pts:
        if r < 1e-4:
            rings.append([len(verts)])
            verts.append((0, 0, z)); uvs.append((0.5, z))
            continue
        ring = []
        for s in range(segs):
            a = 2 * math.pi * s / segs
            ca, sa = math.cos(a), math.sin(a)
            push = 1.0 + front_push * max(0.0, -sa) ** 2
            ring.append(len(verts))
            verts.append((r * ca * sx, r * sa * sy * push, z))
            uvs.append((s / segs, z))
        rings.append(ring)
    for i in range(len(rings) - 1):
        A, B = rings[i], rings[i + 1]
        if len(A) == 1 and len(B) > 1:
            for s in range(segs):
                faces.append((A[0], B[s], B[(s + 1) % segs]))
        elif len(B) == 1 and len(A) > 1:
            for s in range(segs):
                faces.append((A[s], B[0], A[(s + 1) % segs]))
        elif len(A) > 1 and len(B) > 1:
            for s in range(segs):
                faces.append((A[s], A[(s + 1) % segs], B[(s + 1) % segs], B[s]))
    # make normals point outward: our winding gives inward for some; fix with bmesh
    ob = mesh_obj(name, verts, faces, parent, mat)
    _outward(ob)
    return ob


def profile_fn(prof, n=10):
    """r(z) of a lathe profile, for parts that hug the body."""
    samp = catmull(prof, n)

    def r(z):
        for a, b in zip(samp, samp[1:]):
            lo, hi = min(a.y, b.y), max(a.y, b.y)
            if lo <= z <= hi:
                t = (z - a.y) / (b.y - a.y) if abs(b.y - a.y) > 1e-9 else 0.0
                return lerp(a.x, b.x, t)
        return 0.0
    return r


def _outward(ob):
    bm = bmesh.new()
    bm.from_mesh(ob.data)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(ob.data)
    bm.free()
    ob.data.shade_smooth()


def ellipsoid(name, r, loc=(0, 0, 0), segs=(40, 20), mat=None, parent=None, rot=None):
    me = bpy.data.meshes.new(name)
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=segs[0], v_segments=segs[1], radius=1.0)
    bmesh.ops.scale(bm, vec=Vector(r), verts=bm.verts)
    bm.to_mesh(me)
    bm.free()
    me.shade_smooth()
    if mat is not None:
        me.materials.append(mat)
    ob = link(bpy.data.objects.new(name, me), parent)
    ob.location = loc
    if rot is not None:
        ob.rotation_euler = rot
    return ob


def tube(name, pts, radius, segs=14, mat=None, parent=None, taper=None, caps=True):
    """A smooth tube along 3D points with round caps: brows, closed eyes,
    whiskers, stems. taper(t) scales the radius along the path."""
    P = [Vector(p) for p in pts]
    if len(P) < 2:
        raise ValueError('tube needs 2+ points')
    verts, faces = [], []
    N = len(P)
    frames = []
    prev_n = None
    for i in range(N):
        t = (P[min(i + 1, N - 1)] - P[max(i - 1, 0)]).normalized()
        if prev_n is None:
            a = Vector((0, 1, 0)) if abs(t.y) < 0.9 else Vector((1, 0, 0))
            n_ = t.cross(a).normalized()
        else:
            n_ = (prev_n - t * prev_n.dot(t)).normalized()
        b_ = t.cross(n_).normalized()
        frames.append((t, n_, b_))
        prev_n = n_
    rings = []
    for i, p in enumerate(P):
        t, n_, b_ = frames[i]
        rr = radius * (taper(i / (N - 1)) if taper else 1.0)
        ring = []
        for s in range(segs):
            a = 2 * math.pi * s / segs
            ring.append(len(verts))
            verts.append(p + (n_ * math.cos(a) + b_ * math.sin(a)) * rr)
        rings.append((ring, rr))
    for i in range(N - 1):
        A, B = rings[i][0], rings[i + 1][0]
        for s in range(segs):
            faces.append((A[s], A[(s + 1) % segs], B[(s + 1) % segs], B[s]))
    if caps:
        for end in (0, N - 1):
            t, n_, b_ = frames[end]
            sgn = -1 if end == 0 else 1
            ring, rr = rings[end]
            prev = ring
            for k in range(1, 5):
                ang = (math.pi / 2) * k / 5
                c, s_ = math.cos(ang), math.sin(ang)
                cur = []
                for s in range(segs):
                    a = 2 * math.pi * s / segs
                    cur.append(len(verts))
                    verts.append(P[end] + t * (sgn * s_ * rr) +
                                 (n_ * math.cos(a) + b_ * math.sin(a)) * rr * c)
                for s in range(segs):
                    faces.append((prev[s], prev[(s + 1) % segs], cur[(s + 1) % segs], cur[s]))
                prev = cur
            tip = len(verts)
            verts.append(P[end] + t * sgn * rr)
            for s in range(segs):
                faces.append((prev[s], prev[(s + 1) % segs], tip))
    ob = mesh_obj(name, verts, faces, parent, mat)
    _outward(ob)
    return ob


def flat_shape(name, outline, thick=0.04, mat=None, parent=None, bevel=0.0, plane='XZ',
               center=None, smooth=False):
    """Extrude a closed 2D outline [(u, v)] into a thin slab in the XZ plane
    (facing the camera). The outline must be star-shaped round `center`
    (default: its average), which holds for sparkles, hearts and drops."""
    n = len(outline)
    cu = center or (sum(p[0] for p in outline) / n, sum(p[1] for p in outline) / n)
    h = thick / 2
    verts, faces = [], []
    for y in (-h, h):
        verts.append((cu[0], y, cu[1]))
        for (u, v) in outline:
            verts.append((u, y, v))
    top = n + 1
    for i in range(n):
        a, b = 1 + i, 1 + (i + 1) % n
        faces.append((0, b, a))
        faces.append((top, top + a, top + b))
        faces.append((a, b, top + b, top + a))
    ob = mesh_obj(name, verts, faces, parent, mat, smooth=False)
    _outward(ob)
    for poly in ob.data.polygons:
        poly.use_smooth = smooth
    if bevel:
        bv = ob.modifiers.new('bevel', 'BEVEL')
        bv.width = bevel
        bv.segments = 3
        bv.limit_method = 'ANGLE'
    return ob


def band_shape(name, A, B, thick=0.04, mat=None, parent=None, bevel=0.0, smooth=True):
    """A slab between two matching 2D paths A and B (crescents, petals, brows):
    quads join A[i] to B[i], so no centre point is needed."""
    n = len(A)
    h = thick / 2
    verts, faces = [], []
    for y in (-h, h):
        for p in A:
            verts.append((p[0], y, p[1]))
        for p in B:
            verts.append((p[0], y, p[1]))
    off = 2 * n
    for i in range(n - 1):
        a0, a1, b0, b1 = i, i + 1, n + i, n + i + 1
        faces.append((a0, a1, b1, b0))
        faces.append((off + a0, off + b0, off + b1, off + a1))
        faces.append((a0, off + a0, off + a1, a1))
        faces.append((b0, b1, off + b1, off + b0))
    faces.append((0, n, off + n, off + 0))
    faces.append((n - 1, off + n - 1, off + 2 * n - 1, 2 * n - 1))
    ob = mesh_obj(name, verts, faces, parent, mat, smooth=smooth)
    _outward(ob)
    if not smooth:
        for poly in ob.data.polygons:
            poly.use_smooth = False
    if bevel:
        bv = ob.modifiers.new('bevel', 'BEVEL')
        bv.width = bevel
        bv.segments = 3
    return ob


def crescent(r=0.13, c=0.55, n=40):
    """Outer and inner arcs of a crescent moon opening to the right. The inner
    arc is a circle centred at (c*r, 0) through both tips, so they meet."""
    A, B = [], []
    cc = c * r
    for k in range(n):
        t = k / (n - 1)
        a = math.pi * (0.5 + t)
        y = r * math.sin(a)
        A.append((r * math.cos(a), y))
        B.append((cc - math.sqrt(max(0.0, cc * cc + r * r - y * y)), y))
    return A, B


def star_outline(n=4, r=1.0, inner=0.0, samples=24):
    """Curved-side sparkle (astroid for n=4)."""
    pts = []
    for i in range(samples * n):
        t = 2 * math.pi * i / (samples * n)
        if n == 4:
            x = math.cos(t) ** 3
            y = math.sin(t) ** 3
            k = 1 + inner
            pts.append((x * r * k, y * r * k))
    return pts


def heart_outline(r=1.0, samples=72):
    pts = []
    for i in range(samples):
        t = 2 * math.pi * i / samples
        x = 16 * math.sin(t) ** 3
        y = 13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)
        pts.append((x * r / 17, y * r / 17))
    return pts


def text_obj(name, s, size=0.5, extrude=0.05, mat=None, parent=None, bevel=0.012):
    cu = bpy.data.curves.new(name, 'FONT')
    cu.body = s
    try:
        cu.font = bpy.data.fonts.load(FONT, check_existing=True)
    except Exception:
        pass
    cu.size = size
    cu.extrude = extrude
    cu.bevel_depth = bevel
    cu.bevel_resolution = 3
    cu.align_x = 'CENTER'
    cu.align_y = 'CENTER'
    ob = link(bpy.data.objects.new(name, cu), parent)
    ob.rotation_euler = (math.radians(90), 0, 0)
    if mat is not None:
        cu.materials.append(mat)
    return ob


# --------------------------------------------------------------- projection
def ray_front(body, x, z):
    """Point and normal where a ray from the camera side (-Y) at (x, z) hits
    body, all in the body's local space (= its parent's space, since body
    parts sit at the parent's origin)."""
    hit, loc, nor, idx = body.ray_cast(Vector((x, -60.0, z)), Vector((0, 1, 0)))
    if not hit:
        raise RuntimeError('ray missed %s at %.2f %.2f' % (body.name, x, z))
    return Vector(loc), Vector(nor).normalized()


def surface_patch(name, body, shapes, center, size, n=26, m=6, rot=0.0, lift=0.006,
                  mat=None, parent=None):
    """A decal grid that hugs the body's front surface. shapes is an ordered
    dict name -> (upper(t), lower(t)) with t in [0, 1] giving (u, v) in [-1, 1]
    patch space; the first entry is the basis, the rest become shape keys."""
    bpy.context.view_layer.update()
    cx, cz = center
    sx, sz = size
    cr, sr = math.cos(rot), math.sin(rot)

    def grid(up, lo):
        pts = []
        for j in range(m + 1):
            s = j / m
            for i in range(n + 1):
                t = i / n
                a, b = up(t), lo(t)
                u = lerp(a[0], b[0], s)
                v = lerp(a[1], b[1], s)
                x = cx + (u * cr - v * sr) * sx
                z = cz + (u * sr + v * cr) * sz
                p, nrm = ray_front(body, x, z)
                pts.append(p + nrm * lift)
        return pts

    names = list(shapes.keys())
    base = grid(*shapes[names[0]])
    faces = []
    for j in range(m):
        for i in range(n):
            a = j * (n + 1) + i
            faces.append((a, a + 1, a + n + 2, a + n + 1))
    uvs = [(i / n, 1 - j / m) for j in range(m + 1) for i in range(n + 1)]
    ob = mesh_obj(name, base, faces, parent, mat, uvs=uvs)
    if len(names) > 1:
        ob.shape_key_add(name='Basis', from_mix=False)
        for k in names[1:]:
            kb = ob.shape_key_add(name=k, from_mix=False)
            for i, p in enumerate(grid(*shapes[k])):
                kb.data[i].co = p
    return ob


def ell_upper(w=1.0, h=1.0, cx=0.0, cz=0.0):
    return lambda t: (cx + w * math.cos(math.pi * (1 - t)), cz + h * math.sin(math.pi * (1 - t)))


def ell_lower(w=1.0, h=1.0, cx=0.0, cz=0.0):
    return lambda t: (cx + w * math.cos(math.pi * (1 - t)), cz - h * math.sin(math.pi * (1 - t)))


def arc(w, sag, cz=0.0):
    """Parabolic lip from (-w, cz) to (w, cz) that dips by sag at the middle."""
    return lambda t: (-w + 2 * w * t, cz - sag * (1 - (2 * t - 1) ** 2))


# mouth library: name -> (upper, lower) in patch space (-1..1)
def mouth_shapes(style='round'):
    S = {}
    S['smile'] = (arc(0.62, 0.32, 0.18), arc(0.62, 0.78, 0.18))
    S['open'] = (arc(0.55, 0.10, 0.30), arc(0.55, 1.15, 0.30))
    S['grin'] = (arc(0.78, 0.16, 0.30), arc(0.78, 1.20, 0.30))
    S['o'] = (ell_upper(0.28, 0.36, 0, -0.15), ell_lower(0.28, 0.36, 0, -0.15))
    S['yawn'] = (ell_upper(0.40, 0.62, 0, -0.20), ell_lower(0.40, 0.70, 0, -0.20))
    S['flat'] = (arc(0.40, -0.02, 0.0), arc(0.40, 0.10, 0.0))
    S['frown'] = (arc(0.45, -0.30, -0.25), arc(0.45, -0.12, -0.25))
    S['tiny'] = (arc(0.22, 0.10, 0.05), arc(0.22, 0.32, 0.05))
    S['effort'] = (lambda t: (-0.55 + 1.1 * t, 0.06 * math.sin(t * math.pi * 4)),
                   lambda t: (-0.55 + 1.1 * t, -0.16 + 0.06 * math.sin(t * math.pi * 4)))
    return S


def mouth_mat(name, dark='#5b1f2a', mid='#6e2633', tongue='#e0707f'):
    """Mouth colour: dark inside, a tongue tint at the bottom (UV v)."""
    m = mat(name, dark, 0.5)
    nt = m.node_tree
    b = _bsdf(m)
    tc = nt.nodes.new('ShaderNodeTexCoord')
    sep = nt.nodes.new('ShaderNodeSeparateXYZ')
    inv = nt.nodes.new('ShaderNodeMath'); inv.operation = 'SUBTRACT'
    inv.inputs[0].default_value = 1.0
    cr = nt.nodes.new('ShaderNodeValToRGB')
    el = cr.color_ramp.elements
    el[0].position = 0.0; el[0].color = srgb(dark)
    el[1].position = 1.0; el[1].color = srgb(tongue)
    e = el.new(0.55); e.color = srgb(mid)
    nt.links.new(tc.outputs['UV'], sep.inputs[0])
    nt.links.new(sep.outputs['Y'], inv.inputs[1])
    nt.links.new(inv.outputs[0], cr.inputs['Fac'])
    nt.links.new(cr.outputs['Color'], b.inputs['Base Color'])
    return m


def add_mouth(R, body, center, size, m=None, shapes=None, rot=0.0):
    shapes = shapes or mouth_shapes()
    m = m or mouth_mat(R.name + '_mouth')
    R.mouth = surface_patch(R.name + '_mouth', body, shapes, center=center, size=size,
                            mat=m, parent=R.squash, rot=rot)
    R.mouth_keys = [k for k in shapes.keys() if k != 'smile']
    R.parts.append(R.mouth)
    return R.mouth


def add_blush(R, body, centers, size, color='#ff6f8a', alpha=0.8, rest=0.75):
    m = radial_mat(R.name + '_blush', color, alpha, 1.1)
    for i, c in enumerate(centers):
        b = surface_patch('%s_blush%d' % (R.name, i), body,
                          {'b': (ell_upper(1, 1), ell_lower(1, 1))}, center=c, size=size,
                          mat=m, parent=R.squash, lift=0.004)
        R.parts.append(b)
    R.blush_k = [alpha_k(m)]
    R.blush_rest = rest
    return m


def decal(R, body, name, center, size, m, rot=0.0, lift=0.003, shape=None, parent=None):
    """A painted shape on the body (eye patch, belly, spots): ellipse by default.
    The grid gets denser with size so big decals hug strong curves."""
    shape = shape or (ell_upper(1, 1), ell_lower(1, 1))
    big = max(size)
    n = int(26 + 60 * big)
    mm = int(6 + 50 * big)
    ob = surface_patch(name, body, {'d': shape}, center=center, size=size, mat=m,
                       parent=parent or R.squash, rot=rot, lift=lift, n=n, m=mm)
    R.parts.append(ob)
    return ob


# --------------------------------------------------------------- keyframes
_ARRIVE = {
    'smooth': ('BEZIER', None, 'AUTO_CLAMPED'),
    'flow': ('BEZIER', None, 'AUTO'),
    'hit': ('BEZIER', None, 'VECTOR'),
    'lin': ('LINEAR', None, 'AUTO_CLAMPED'),
    'step': ('CONSTANT', None, 'AUTO_CLAMPED'),
    'back': ('BACK', 'EASE_OUT', 'AUTO_CLAMPED'),
    'elastic': ('ELASTIC', 'EASE_OUT', 'AUTO_CLAMPED'),
    'in': ('CUBIC', 'EASE_IN', 'AUTO_CLAMPED'),
    'out': ('CUBIC', 'EASE_OUT', 'AUTO_CLAMPED'),
    'inout': ('SINE', 'EASE_IN_OUT', 'AUTO_CLAMPED'),
    'expo': ('EXPO', 'EASE_OUT', 'AUTO_CLAMPED'),
}


def _fcurves(id_data):
    ad = id_data.animation_data
    if ad is None or ad.action is None:
        return None
    cb = anim_utils.action_get_channelbag_for_slot(ad.action, ad.action_slot)
    return cb.fcurves if cb else None


def keyp(owner, prop, frame, arrive='smooth', index=-1, back=None):
    """Insert a key on owner.prop at frame and shape how the curve ARRIVES at
    it (Blender stores interpolation on the previous key)."""
    owner.keyframe_insert(prop, index=index, frame=frame)
    idd = owner.id_data
    path = prop if owner == idd else owner.path_from_id(prop)
    fcs = _fcurves(idd)
    if fcs is None:
        return
    interp, easing, handle = _ARRIVE[arrive]
    val = getattr(owner, prop)
    n = len(val) if hasattr(val, '__len__') and not isinstance(val, str) else 1
    idxs = range(n) if index == -1 else [index]
    for i in idxs:
        fc = fcs.find(path, index=i if n > 1 or index != -1 else 0)
        if fc is None:
            continue
        kps = fc.keyframe_points
        cur = prev = None
        for kp in kps:
            if abs(kp.co.x - frame) < 0.01:
                cur = kp
            elif kp.co.x < frame and (prev is None or kp.co.x > prev.co.x):
                prev = kp
        if cur is not None:
            cur.handle_left_type = handle
            cur.handle_right_type = 'AUTO_CLAMPED' if handle == 'VECTOR' else handle
        if prev is not None:
            prev.interpolation = interp
            if easing:
                prev.easing = easing
            if back is not None and interp == 'BACK':
                prev.back = back
        fc.update()


# --------------------------------------------------------------- the rig
class Eye:
    def __init__(self, rig, tag, body, x, z, w, h, depth, side, ink='#15181f',
                 hl=True, tilt=0.0, arc_col=None, arc_r=None, at=None, parent=None):
        self.side = side
        if at is not None:
            p, nrm = Vector(at[0]), Vector(at[1]).normalized()
        else:
            p, nrm = ray_front(body, x, z)
            nrm = (nrm * 0.5 + Vector((0, -1, 0)) * 0.5).normalized()
        base = p - nrm * depth * 0.28
        rotm = look_rot(nrm)
        self.pivot = empty('%s_eye%s' % (rig.name, tag), base, parent or rig.squash, rot=rotm)
        self.pivot.rotation_euler.rotate_axis('Y', math.radians(tilt * side))
        self.look = empty(self.pivot.name + '_look', parent=self.pivot)
        self.size = empty(self.pivot.name + '_size', parent=self.look)
        self.open_vis = empty(self.pivot.name + '_open', parent=self.size)
        self.blink = empty(self.pivot.name + '_blink', parent=self.open_vis)
        ink_m = rig.mats.setdefault('ink', mat('ink', ink, rough=0.18, coat=1.0, spec=0.6))
        ball = ellipsoid(self.pivot.name + '_ball', (w / 2, depth / 2, h / 2), mat=ink_m,
                         parent=self.blink)
        rig.parts.append(ball)
        self.hl = empty(self.pivot.name + '_hl', parent=self.blink)
        if hl:
            hm = rig.mats.setdefault('hl', emissive('hl', '#ffffff', 3.2))
            a = ellipsoid(self.pivot.name + '_hl1', (w * 0.2, 0.01, w * 0.2),
                          (-w * 0.16 * side - w * 0.04, -depth * 0.5 - 0.003, h * 0.2), mat=hm,
                          parent=self.hl, segs=(20, 10))
            b = ellipsoid(self.pivot.name + '_hl2', (w * 0.09, 0.01, w * 0.09),
                          (w * 0.14 * side, -depth * 0.5 - 0.003, -h * 0.22), mat=hm,
                          parent=self.hl, segs=(16, 8))
            rig.parts += [a, b]
        # alternative eye states, drawn as round-capped strokes
        r = arc_r or max(0.022, w * 0.13)
        am = rig.mats['ink'] if arc_col is None else mat('arc', arc_col, 0.3)
        yy = -depth * 0.42
        hw = w * 0.52
        self.states = {'open': self.open_vis}
        self.happy = empty(self.pivot.name + '_happy', parent=self.size)
        rig.parts.append(tube(self.pivot.name + '_happyA',
                              [(hw * math.cos(a), yy, -h * 0.08 + h * 0.32 * math.sin(a))
                               for a in [math.pi * k / 10 for k in range(11)]], r, mat=am,
                              parent=self.happy))
        self.closed = empty(self.pivot.name + '_closed', parent=self.size)
        rig.parts.append(tube(self.pivot.name + '_closedA',
                              [(hw * math.cos(a), yy, h * 0.05 - h * 0.22 * math.sin(a))
                               for a in [math.pi * k / 10 for k in range(11)]], r, mat=am,
                              parent=self.closed))
        self.squeeze = empty(self.pivot.name + '_squeeze', parent=self.size)
        sx = -side
        rig.parts.append(tube(self.pivot.name + '_sqA',
                              [(-hw * 0.7 * sx, yy, h * 0.28), (hw * 0.55 * sx, yy, 0.0),
                               (-hw * 0.7 * sx, yy, -h * 0.28)], r, mat=am, parent=self.squeeze))
        self.states.update(happy=self.happy, closed=self.closed, squeeze=self.squeeze)
        for k, ob in self.states.items():
            ob.scale = (1, 1, 1) if k == 'open' else (0, 0, 0)


class Arm:
    """Noodle arm: one bevelled bezier from shoulder to a mitten hand."""

    def __init__(self, rig, side, shoulder, rest_hand, radius, mat_arm, mat_hand, hand_r,
                 hand_shape=(1.0, 0.8, 1.1)):
        self.rig, self.side = rig, side
        self.shoulder = Vector(shoulder)
        self.rest = Vector(rest_hand)
        cu = bpy.data.curves.new('%s_arm%d' % (rig.name, side), 'CURVE')
        cu.dimensions = '3D'
        cu.bevel_depth = radius
        cu.bevel_resolution = 6
        cu.use_fill_caps = True
        cu.resolution_u = 16
        sp = cu.splines.new('BEZIER')
        sp.bezier_points.add(2)
        for bp, rad in zip(sp.bezier_points, (1.35, 1.0, 0.85)):
            bp.handle_left_type = bp.handle_right_type = 'FREE'
            bp.radius = rad
        cu.materials.append(mat_arm)
        self.ob = link(bpy.data.objects.new(cu.name, cu), rig.squash)
        self.bp = sp.bezier_points
        self.hand = ellipsoid(cu.name + '_hand', tuple(hand_r * s for s in hand_shape),
                              mat=mat_hand, parent=rig.squash)
        rig.parts += [self.ob, self.hand]
        self.pose(self.rest, 0.0)

    def pose(self, hand, bend=0.0, hrot=0.0):
        s = self.shoulder
        h = Vector(hand)
        d = h - s
        L = max(d.length, 1e-4)
        perp = d.cross(Vector((0, 1, 0))).normalized() * self.side
        if perp.length < 1e-6:
            perp = Vector((self.side, 0, 0))
        mid = (s + h) / 2 + perp * bend * L * 0.5 + Vector((0, -0.04, 0))
        pts = [s, mid, h]
        tang = [(mid - s).normalized(), (h - s).normalized(), (h - mid).normalized()]
        lens = [(mid - s).length * 0.35, L * 0.22, (h - mid).length * 0.35]
        for bp, p, t, l in zip(self.bp, pts, tang, lens):
            bp.co = p
            bp.handle_left = p - t * l
            bp.handle_right = p + t * l
        self.hand.location = h
        self.hand.rotation_euler = (0, math.radians(hrot) * self.side, 0)

    def key(self, f, arrive):
        for bp in self.bp:
            for prop in ('co', 'handle_left', 'handle_right'):
                keyp(bp, prop, f, arrive)
        keyp(self.hand, 'location', f, arrive)
        keyp(self.hand, 'rotation_euler', f, arrive)


class WingArm:
    """A wing (or paw, fin) that takes the same poses as an Arm: it swings to
    point at the pose's hand target, keeps its flat face toward the camera and
    curls at the tip with the pose's bend."""

    def __init__(self, rig, side, shoulder, ob, curl=0.9):
        self.rig, self.side = rig, side
        self.shoulder = Vector(shoulder)
        self.pivot = empty('%s_wingpiv%d' % (rig.name, side), self.shoulder, rig.squash)
        self.pivot.rotation_mode = 'QUATERNION'
        ob.parent = self.pivot
        self.ob = ob
        self.curl = curl
        self.bend = ob.modifiers.new('curl', 'SIMPLE_DEFORM')
        self.bend.deform_method = 'BEND'
        self.bend.deform_axis = 'Y'
        rig.parts.append(ob)
        self.rest = None

    def pose(self, hand, bend=0.0, hrot=0.0):
        d = (Vector(hand) - self.shoulder)
        if d.length < 1e-6:
            d = Vector((0, 0, -1))
        d.normalize()
        q = Vector((0, 0, -1)).rotation_difference(d)
        n = q @ Vector((0, -1, 0))
        t = Vector((0, -1, 0)) - d * d.dot(Vector((0, -1, 0)))
        if t.length > 1e-4:
            t.normalize()
            n = (n - d * n.dot(d)).normalized()
            ang = math.atan2(d.dot(n.cross(t)), n.dot(t))
            q = Quaternion(d, ang) @ q
        q = q @ Quaternion((0, 1, 0), math.radians(hrot) * self.side)
        self.pivot.rotation_quaternion = q
        self.bend.angle = -self.side * (0.25 + bend) * self.curl

    def key(self, f, arrive):
        keyp(self.pivot, 'rotation_quaternion', f, arrive)
        keyp(self.bend, 'angle', f, arrive)


class Spring:
    """Baked follow-through for a dangling part (leaf, ear, tassel, antenna).
    The pivot's rest local rotation is kept; the bake adds the lag on top."""

    def __init__(self, pivot, length=0.5, k=160.0, c=11.0, limit=55.0, gravity=0.0,
                 scale=1.0, bend=None, bend_gain=1.2):
        self.pivot, self.L, self.k, self.c = pivot, length, k, c
        self.bend, self.bend_gain, self.bend_angle = bend, bend_gain, 0.0
        self.limit = math.radians(limit)
        self.gravity = gravity
        self.scale = scale
        q = pivot.rotation_euler.to_quaternion()
        pivot.rotation_mode = 'QUATERNION'
        pivot.rotation_quaternion = q
        self.rest_q = q.copy()
        self.rest_loc = pivot.location.copy()

    def rest_world(self):
        par = self.pivot.parent.matrix_world if self.pivot.parent else Matrix()
        return par @ Matrix.LocRotScale(self.rest_loc, self.rest_q, Vector((1, 1, 1)))

    def reset(self):
        W = self.rest_world()
        self.tip = W @ Vector((0, 0, self.L))
        self.vel = Vector((0, 0, 0))

    def step(self, dt, sub=6):
        W = self.rest_world()
        base = W.translation
        target = W @ Vector((0, 0, self.L))
        h = dt / sub
        for _ in range(sub):
            acc = (target - self.tip) * self.k - self.vel * self.c + Vector((0, 0, -self.gravity))
            self.vel += acc * h
            self.tip += self.vel * h
            d = self.tip - base
            if d.length > 1e-6:
                self.tip = base + d.normalized() * self.L
        r = (target - base).normalized()
        d = (self.tip - base).normalized()
        q = r.rotation_difference(d)
        ang = q.angle * self.scale
        if ang > self.limit:
            ang = self.limit
        q = Quaternion(q.axis, ang) if q.angle > 1e-6 else Quaternion()
        par_q = (self.pivot.parent.matrix_world.to_quaternion() if self.pivot.parent
                 else Quaternion())
        local = par_q.inverted() @ q @ par_q
        out = local @ self.rest_q
        if self.bend is not None:
            delta = self.rest_q.inverted() @ out
            self.bend_angle = delta.to_euler('XYZ').y * self.bend_gain
        return out


class Rig:
    CH = ('x', 'y', 'z', 'rx', 'ry', 'rz', 'sq', 'bx', 'by', 'bulge', 'lx', 'lz',
          'blink', 'esz', 'eyes', 'mouth', 'blush')

    def __init__(self, name, height=2.0):
        self.name = name
        self.H = height
        self.mats = {}
        self.parts = []          # meshes deformed by the body lattice
        self.eyes = []
        self.arms = {}
        self.springs = []
        self.mouth = None
        self.mouth_keys = []
        self.blush_k = []
        self.extra = {}          # custom channels: name -> (setter, keyer, rest)
        self.clips = {}
        self.fxn = 0
        self.root = empty(name + '_root', size=0.4)
        self.squash = empty(name + '_squash', parent=self.root, size=0.3)
        self.lattice = None
        self.state = {}

    # ---- lattice for bends and breathing
    def make_lattice(self, w, d, h, z0=0.0, bend=0.45, bendy=0.3, bulge=0.06):
        ld = bpy.data.lattices.new(self.name + '_lat')
        ld.points_u, ld.points_v, ld.points_w = 3, 3, 6
        for a in ('interpolation_type_u', 'interpolation_type_v', 'interpolation_type_w'):
            setattr(ld, a, 'KEY_BSPLINE')
        lat = link(bpy.data.objects.new(self.name + '_lat', ld), self.squash)
        lat.location = (0, 0, z0 + h / 2)
        lat.scale = (w, d, h)
        lat.hide_render = True
        self.lattice = lat
        lat.shape_key_add(name='Basis', from_mix=False)
        U, V, W_ = 3, 3, 6
        defs = {
            'bx+': lambda u, v, t: Vector((bend * t * t / w, 0, -0.08 * bend * t * t / h)),
            'bx-': lambda u, v, t: Vector((-bend * t * t / w, 0, -0.08 * bend * t * t / h)),
            'by+': lambda u, v, t: Vector((0, -bendy * t * t / d, -0.05 * bendy * t * t / h)),
            'by-': lambda u, v, t: Vector((0, bendy * t * t / d, -0.05 * bendy * t * t / h)),
            'bulge': lambda u, v, t: Vector((u * 2 * bulge * math.sin(math.pi * t) / 1,
                                             v * 2 * bulge * math.sin(math.pi * t) / 1, 0)),
        }
        for kname, fn in defs.items():
            kb = lat.shape_key_add(name=kname, from_mix=False)
            for wi in range(W_):
                for vi in range(V):
                    for ui in range(U):
                        i = ui + vi * U + wi * U * V
                        co = Vector(ld.points[i].co)
                        t = wi / (W_ - 1)
                        kb.data[i].co = co + fn(co.x, co.y, t)
        return lat

    def finish_parts(self):
        """Give every body part the lattice modifier."""
        if self.lattice is None:
            return
        for ob in self.parts:
            if ob.type in ('MESH', 'CURVE') and 'lat' not in ob.modifiers:
                md = ob.modifiers.new('lat', 'LATTICE')
                md.object = self.lattice

    # ---- channel setters
    def _kb(self, name):
        return self.lattice.data.shape_keys.key_blocks[name]

    def set_key(self, f, arrive='smooth', **v):
        """Set channels and keyframe them at frame f. Squash goes first so a
        planted hand (4th arm value True) can cancel it and stay put."""
        order = sorted(v.items(), key=lambda kv: 0 if kv[0] == 'sq' else 1)
        for k, val in order:
            if k in ('x', 'y', 'z'):
                i = 'xyz'.index(k)
                self.root.location[i] = val
                keyp(self.root, 'location', f, arrive, index=i)
            elif k in ('rx', 'ry', 'rz'):
                i = 'xyz'.index(k[1])
                self.root.rotation_euler[i] = math.radians(val)
                keyp(self.root, 'rotation_euler', f, arrive, index=i)
            elif k == 'sq':
                s = 1.0 + val * self.sq_gain
                xy = 1.0 / math.sqrt(max(s, 0.05))
                self.squash.scale = (xy, xy, s)
                keyp(self.squash, 'scale', f, arrive)
            elif k in ('bx', 'by'):
                pos, neg = self._kb(k + '+'), self._kb(k + '-')
                vv = val * self.b_gain
                pos.value, neg.value = max(vv, 0), max(-vv, 0)
                keyp(pos, 'value', f, arrive)
                keyp(neg, 'value', f, arrive)
            elif k == 'bulge':
                kb = self._kb('bulge')
                kb.value = val
                keyp(kb, 'value', f, arrive)
            elif k in ('lx', 'lz'):
                for e in self.eyes:
                    i = 0 if k == 'lx' else 2
                    e.look.location[i] = val * self.look_gain
                    keyp(e.look, 'location', f, arrive, index=i)
            elif k == 'blink':
                for e in self.eyes:
                    e.blink.scale = (1, 1, max(0.06, 1 - val))
                    keyp(e.blink, 'scale', f, arrive, index=2)
                    s = 1.0 if val < 0.55 else 0.0
                    e.hl.scale = (s, s, s)
                    keyp(e.hl, 'scale', f, 'step')
            elif k == 'esz':
                for e in self.eyes:
                    e.size.scale = (val, val, val)
                    keyp(e.size, 'scale', f, arrive)
            elif k == 'eyes':
                self._eyes_state(f, val)
            elif k == 'mouth':
                self._mouth(f, val, arrive)
            elif k == 'blush':
                for sock in self.blush_k:
                    sock.default_value = val
                    keyp(sock, 'default_value', f, arrive)
            elif k in self.arms:
                arm = self.arms[k]
                hand, bend = Vector(val[0]), val[1]
                hrot = val[2] if len(val) > 2 else 0.0
                if len(val) > 3 and val[3]:
                    s = self.squash.scale
                    hand = Vector((hand.x / s.x, hand.y / s.y, hand.z / s.z))
                arm.pose(hand, bend, hrot)
                arm.key(f, arrive)
            elif k in self.extra:
                setter, keyer, _ = self.extra[k]
                setter(val)
                keyer(f, arrive)
            else:
                raise KeyError(k)
            self.state[k] = val

    def _eyes_state(self, f, name):
        for e in self.eyes:
            for k, ob in e.states.items():
                s = 1.0 if k == name else 0.0
                ob.scale = (s, s, s)
                keyp(ob, 'scale', f, 'step')

    def _mouth(self, f, val, arrive):
        if self.mouth is None:
            return
        if isinstance(val, str):
            val = {val: 1.0} if val != 'smile' else {}
        kbs = self.mouth.data.shape_keys.key_blocks
        for k in self.mouth_keys:
            kbs[k].value = val.get(k, 0.0)
            keyp(kbs[k], 'value', f, arrive)

    def rest(self):
        r = dict(x=0, y=0, z=0, rx=0, ry=0, rz=0, sq=0, bx=0, by=0, bulge=0, lx=0, lz=0,
                 blink=0, esz=1.0, eyes='open', mouth='smile', blush=self.blush_rest)
        if self.lattice is None:
            for k in ('bx', 'by', 'bulge'):
                r.pop(k)
        armf = getattr(self, 'cfg', {}).get('arm')
        for side, arm in self.arms.items():
            r[side] = armf('rest', arm.side) if armf else (arm.rest, 0.0, 0.0)
        for k, (_, _, rv) in self.extra.items():
            r[k] = rv
        return r

    blush_rest = 0.55
    sq_gain = 1.0
    b_gain = 1.0
    look_gain = 1.0

    def rest_key(self, f, arrive='smooth', **over):
        r = self.rest()
        r.update(over)
        self.set_key(f, arrive, **r)

    def clip(self, name, f0, length):
        self.clips[name] = (f0, f0 + length)
        return f0

    def add_channel(self, name, setter, keyer, rest):
        self.extra[name] = (setter, keyer, rest)

    # ---- springs and shadow, baked per frame
    def bake(self, shadow=None, shadow_r=1.0):
        sc = bpy.context.scene
        heavy = []
        for ob in sc.objects:
            for md in ob.modifiers:
                if md.show_viewport:
                    heavy.append(md)
                    md.show_viewport = False
        dt = 1.0 / FPS
        for name, (f0, f1) in sorted(self.clips.items(), key=lambda kv: kv[1][0]):
            loop = name == 'idle'
            passes = 2 if loop else 1
            for sp in self.springs:
                sc.frame_set(f0)
                sp.reset()
            for p in range(passes):
                for f in range(f0, f1 + 1):
                    sc.frame_set(f)
                    for sp in self.springs:
                        q = sp.step(dt)
                        if p == passes - 1:
                            sp.pivot.rotation_quaternion = q
                            keyp(sp.pivot, 'rotation_quaternion', f, 'lin')
                            if sp.bend is not None:
                                sp.bend.angle = sp.bend_angle
                                keyp(sp.bend, 'angle', f, 'lin')
                    if shadow is not None and p == passes - 1:
                        zz = self.root.matrix_world.translation
                        hgt = max(0.0, zz.z)
                        k = 1.0 - 0.55 * min(1.0, hgt / 1.2)
                        s = 1.0 - 0.35 * min(1.0, hgt / 1.2)
                        for ob, sock in shadow:
                            ob.location.x, ob.location.y = zz.x, zz.y
                            ob.scale = (s, s, 1)
                            keyp(ob, 'location', f, 'lin')
                            keyp(ob, 'scale', f, 'lin')
                            sock.default_value = ob['base'] * k
                            keyp(sock, 'default_value', f, 'lin')
        for md in heavy:
            md.show_viewport = True

    # ---- FX helpers (world-space, not deformed)
    def _fx_mat(self, key, maker):
        if key not in self.mats:
            self.mats[key] = maker()
        return self.mats[key]

    def fx_pop(self, ob, f_in, f_out, loc0, loc1, s=1.0, spin=0.0, hold_loc=None, out_len=6,
               in_len=7):
        """Pop a world-space FX object in (with overshoot), drift, pop out."""
        ob.scale = (0, 0, 0)
        ob.location = loc0
        keyp(ob, 'scale', f_in - 1, 'step')
        keyp(ob, 'location', f_in, 'smooth')
        ob.scale = (s, s, s)
        keyp(ob, 'scale', f_in + in_len, 'back', back=2.2)
        ob.location = loc1
        keyp(ob, 'location', f_out, 'out')
        keyp(ob, 'scale', f_out - out_len, 'smooth')
        ob.scale = (0, 0, 0)
        keyp(ob, 'scale', f_out, 'in')
        if spin:
            r0 = ob.rotation_euler.copy()
            keyp(ob, 'rotation_euler', f_in, 'smooth')
            ob.rotation_euler = (r0.x, r0.y + math.radians(spin), r0.z)
            keyp(ob, 'rotation_euler', f_out, 'out')
            ob.rotation_euler = r0

    def sparkle(self, f, loc, size=0.16, life=16, color='#ffe7a0', drift=(0, 0, 0.12)):
        m = self._fx_mat('spark' + color, lambda: emissive('spark' + color, color, 6.0))
        self.fxn += 1
        ob = flat_shape('fx_spark%d' % self.fxn, star_outline(4, 1.0), 0.06, m)
        ob.scale = (size, size, size)
        base = Vector(loc)
        ob.rotation_euler = (0, math.radians(random.uniform(-20, 20)), 0)
        self.fx_pop(ob, f, f + life, base, base + Vector(drift), size, spin=90, out_len=7)
        return ob

    def heart(self, f, loc, size=0.2, life=24, color='#ff6b8a', rise=0.45):
        m = self._fx_mat('heart', lambda: mat('heart', color, 0.25, coat=0.8, sss=0.2))
        self.fxn += 1
        ob = flat_shape('fx_heart%d' % self.fxn, heart_outline(1.0), 0.35, m, bevel=0.12, smooth=True)
        base = Vector(loc)
        self.fx_pop(ob, f, f + life, base, base + Vector((0, 0, rise)), size, out_len=8)
        return ob

    def glyph(self, f, s, loc, size=0.5, life=22, color='#5aa83f', rise=0.15, spin=0.0):
        key = 'glyph' + color
        m = self._fx_mat(key, lambda: mat(key, color, 0.35, coat=0.5, sss=0.1))
        self.fxn += 1
        ob = text_obj('fx_%s%d' % ('t', self.fxn), s, 1.0, 0.12, m, bevel=0.03)
        base = Vector(loc)
        ob.rotation_euler = (math.radians(90), 0, 0)
        self.fx_pop(ob, f, f + life, base, base + Vector((0, 0, rise)), size, out_len=6)
        return ob

    def drop(self, f, loc, size=0.11, life=22):
        m = self._fx_mat('drop', lambda: mat('drop', '#9fd4ff', 0.08, coat=1.0, sss=0.3))
        self.fxn += 1
        ob = lathe('fx_drop%d' % self.fxn,
                   [(0, -1.0), (0.55, -0.75), (0.75, -0.3), (0.5, 0.25), (0.18, 0.75), (0, 1.1)],
                   segs=24, n=6, mat=m)
        base = Vector(loc)
        self.fx_pop(ob, f, f + life, base, base + Vector((0.05, 0, -0.35)), size, out_len=6)
        return ob

    def zzz(self, f, loc, n=3, gap=14, color='#7b8fe0'):
        obs = []
        for i in range(n):
            o = self.glyph(f + i * gap, 'z', Vector(loc) + Vector((0.18 * i, 0, 0.2 * i)),
                           size=0.34 + 0.1 * i, life=34, color=color, rise=0.35)
            o.rotation_euler = (math.radians(90), math.radians(-12), 0)
            obs.append(o)
        return obs

    def confetti(self, f, origin, n=34, life=40, spread=1.6, up=4.0, seed=3):
        rnd = random.Random(seed)
        cols = ['#ff6b6b', '#ffd166', '#06d6a0', '#4cc9f0', '#b388ff', '#ff9f68']
        for i in range(n):
            c = cols[i % len(cols)]
            m = self._fx_mat('conf' + c, lambda c=c: mat('conf' + c, c, 0.4, sss=0.1))
            self.fxn += 1
            ob = ellipsoid('fx_conf%d' % self.fxn, (0.05, 0.012, 0.03), mat=m, segs=(10, 6))
            p = Vector(origin)
            ang = rnd.uniform(0, 2 * math.pi)
            v = Vector((math.cos(ang) * rnd.uniform(0.4, 1.0) * spread,
                        -rnd.uniform(0.2, 1.2), rnd.uniform(0.65, 1.0) * up))
            spin = Vector((rnd.uniform(-14, 14), rnd.uniform(-14, 14), rnd.uniform(-14, 14)))
            ob.scale = (0, 0, 0)
            keyp(ob, 'scale', f - 1, 'step')
            for k in range(life + 1):
                t = k / FPS
                drag = math.exp(-1.6 * t)
                pos = p + Vector((v.x * (1 - drag) / 1.6, v.y * (1 - drag) / 1.6,
                                  v.z * (1 - drag) / 1.6 - 2.2 * t * t))
                ob.location = pos
                ob.rotation_euler = (spin.x * t, spin.y * t, spin.z * t)
                sc = 1.0 if k < life - 8 else max(0.0, (life - k) / 8)
                if k < 3:
                    sc = k / 3
                ob.scale = (sc, sc, sc)
                if k % 2 == 0 or k == life:
                    keyp(ob, 'location', f + k, 'lin')
                    keyp(ob, 'rotation_euler', f + k, 'lin')
                    keyp(ob, 'scale', f + k, 'lin')

    def burst(self, f, center, r0=0.9, r1=1.35, n=8, color='#ffd166', life=12, rad=0.035):
        m = self._fx_mat('burst' + color, lambda: emissive('burst' + color, color, 4.0))
        c = Vector(center)
        for i in range(n):
            a = 2 * math.pi * i / n + 0.3
            d = Vector((math.cos(a), -0.2, math.sin(a)))
            self.fxn += 1
            ob = tube('fx_ray%d' % self.fxn, [(0, 0, -0.12), (0, 0, 0.12)], rad, segs=10, mat=m)
            ob.rotation_euler = Vector((0, 0, 1)).rotation_difference(d).to_euler()
            ob.scale = (0, 0, 0)
            ob.location = c + d * r0
            keyp(ob, 'scale', f - 1, 'step')
            keyp(ob, 'location', f, 'smooth')
            ob.scale = (1, 1, 1)
            keyp(ob, 'scale', f + 3, 'out')
            ob.location = c + d * r1
            keyp(ob, 'location', f + life, 'out')
            ob.scale = (1, 1, 0.2)
            keyp(ob, 'scale', f + life - 2, 'smooth')
            ob.scale = (0, 0, 0)
            keyp(ob, 'scale', f + life, 'in')


def cycle_bake(R, obj, prop, index, amp, period, phase=0.0, base=None, mode='sin'):
    """Key a seamless oscillation on obj.prop[index] for every clip: each clip
    gets a whole number of cycles, so every clip starts and ends on the same
    value and slope (idle -> moment -> idle chains without a seam)."""
    base = getattr(obj, prop)[index] if base is None else base
    for name, (f0, f1) in R.clips.items():
        L = f1 - f0
        n = max(1, round(L / period))
        P = L / n
        for f in range(f0, f1 + 1):
            t = (f - f0) / P
            v = math.sin(2 * math.pi * (t + phase))
            if mode == 'abs':
                v = abs(v)
            getattr(obj, prop)[index] = base + amp * v
            keyp(obj, prop, f, 'lin', index=index)
    getattr(obj, prop)[index] = base


def socket_channel(R, name, sock, rest):
    """A keyframeable custom channel on a shader value (glow, tint...)."""
    def setter(v):
        sock.default_value = v
    def keyer(f, arrive):
        keyp(sock, 'default_value', f, arrive)
    R.add_channel(name, setter, keyer, rest)


def billboard(ob):
    """Keep a flat glow card facing the camera whatever the body does."""
    c = ob.constraints.new('DAMPED_TRACK')
    c.target = bpy.context.scene.camera
    c.track_axis = 'TRACK_NEGATIVE_Y'
    return ob


def shadow_blob(radius=1.0, strength=0.42):
    """Soft contact shadow under the character (EEVEE has no shadow catcher)."""
    out = []
    for i, (r, a, pw) in enumerate(((radius, strength * 0.7, 1.4), (radius * 0.55, strength, 2.0))):
        m = radial_mat('shadow%d' % i, '#000000', a, pw)
        verts = [(-r, -r * 0.62, 0), (r, -r * 0.62, 0), (r, r * 0.62, 0), (-r, r * 0.62, 0)]
        ob = mesh_obj('shadow%d' % i, verts, [(0, 1, 2, 3)], mat=m,
                      uvs=[(0, 0), (1, 0), (1, 1), (0, 1)], smooth=False)
        ob.location.z = 0.004 + 0.001 * i
        ob['base'] = a
        out.append((ob, alpha_k(m)))
    return out


# --------------------------------------------------------------- render
def render_frames(frames, outdir, prefix='f'):
    sc = bpy.context.scene
    os.makedirs(outdir, exist_ok=True)
    for f in frames:
        sc.frame_set(f)
        sc.render.filepath = os.path.join(outdir, '%s%04d.png' % (prefix, f))
        bpy.ops.render.render(write_still=True)


def render_clip(name, f0, f1, outdir):
    sc = bpy.context.scene
    d = os.path.join(outdir, name)
    os.makedirs(d, exist_ok=True)
    for fn in os.listdir(d):
        if fn.endswith('.png'):
            os.remove(os.path.join(d, fn))
    sc.frame_start, sc.frame_end = f0, f1
    sc.render.filepath = d + '/'
    bpy.ops.render.render(animation=True)


def run(rig, build_label):
    """Standard tail of every mascot script: save, stills, clips."""
    o = opts()
    sc = bpy.context.scene
    sc.render.resolution_x = sc.render.resolution_y = o['res']
    sc.eevee.taa_render_samples = o['samples']
    last = max(f1 for f0, f1 in rig.clips.values())
    sc.frame_start, sc.frame_end = 0, last
    out = o['out'] or os.path.join(STUDIO, rig.name)
    os.makedirs(out, exist_ok=True)
    with open(os.path.join(out, 'clips.txt'), 'w') as fh:
        for k, (a, b) in sorted(rig.clips.items(), key=lambda kv: kv[1][0]):
            fh.write('%s %d %d\n' % (k, a, b))
    if o['save']:
        sc.frame_set(0)
        bpy.ops.wm.save_as_mainfile(filepath=os.path.join(out, rig.name + '.blend'))
    if o['stills']:
        render_frames(o['stills'], os.path.join(out, 'stills'))
    clips = list(rig.clips) if o['clips'] == ['all'] else o['clips']
    for c in clips:
        f0, f1 = rig.clips[c]
        render_clip(c, f0, f1 - 1 if c == 'idle' else f1, os.path.join(out, 'clips'))
    print('DONE', build_label, rig.name, 'frames 0-%d' % last)
