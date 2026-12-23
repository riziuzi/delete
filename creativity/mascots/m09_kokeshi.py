"""Kokeshi (こけし): a turned-wood doll. Maple grain, a lacquered black bob
with bangs and a red flower pin, painted red and green bands and plum
blossoms. No arms: it talks with its head (tilt, nod, turn) and a rock."""
import sys, os, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import importlib
import studio, moves
importlib.reload(studio); importlib.reload(moves)
from studio import *
from mathutils import Vector

sc = new_scene()
camera(target=(0, 0, 1.42), frame_h=4.1)
studio_lights()
R = Rig('kokeshi', 2.1)
R.sq_gain = 0.45
rockp = empty('kokeshi_rock', (0, 0, 0), R.root)
R.squash.parent = rockp


def rot_channel(name, ob, idx):
    base = ob.rotation_euler[idx]

    def setter(v):
        ob.rotation_euler[idx] = base + math.radians(v)

    def keyer(f, arrive):
        keyp(ob, 'rotation_euler', f, arrive, index=idx)
    R.add_channel(name, setter, keyer, 0.0)


def wood_mat(name, light='#eed6ab', dark='#dfbe8c'):
    """Lathe-turned maple: soft rings round the axis, a little figure."""
    m = mat(name, light, 0.42, coat=0.35, sss=0.04)
    nt = m.node_tree
    b = nt.nodes['Principled BSDF']
    tc = nt.nodes.new('ShaderNodeTexCoord')
    wv = nt.nodes.new('ShaderNodeTexWave')
    wv.wave_type = 'BANDS'
    wv.bands_direction = 'Z'
    wv.inputs['Scale'].default_value = 3.0
    wv.inputs['Distortion'].default_value = 2.5
    wv.inputs['Detail'].default_value = 3.0
    wv.inputs['Detail Scale'].default_value = 1.5
    nt.links.new(tc.outputs['Object'], wv.inputs['Vector'])
    cr = nt.nodes.new('ShaderNodeValToRGB')
    cr.color_ramp.elements[0].position = 0.25
    cr.color_ramp.elements[0].color = srgb(light)
    cr.color_ramp.elements[1].position = 1.0
    cr.color_ramp.elements[1].color = srgb(dark)
    nt.links.new(wv.outputs['Fac'], cr.inputs['Fac'])
    nt.links.new(cr.outputs['Color'], b.inputs['Base Color'])
    return m


wood = wood_mat('kokeshi_wood')
PROF = [(0.0, 0.0), (0.5, 0.0), (0.56, 0.04), (0.56, 0.14), (0.52, 0.3), (0.47, 0.62),
        (0.45, 0.92), (0.4, 1.04), (0.2, 1.09), (0.0, 1.1)]
body = lathe('kokeshi_body', PROF, segs=96, n=10, mat=wood, parent=R.squash)
R.parts.append(body)
rr = profile_fn(PROF)

red = mat('kokeshi_red', '#c8312c', 0.35, coat=0.6)
green = mat('kokeshi_green', '#3e7f4f', 0.35, coat=0.6)
yellow = mat('kokeshi_yellow', '#f0c24a', 0.35, coat=0.5)
for (z0, z1, m_, nm) in ((0.06, 0.13, red, 'b0'), (0.15, 0.18, green, 'b1'),
                         (0.86, 0.94, red, 'b2'), (0.95, 0.99, green, 'b3')):
    prof = [(0.0, z0)] + [(rr(z) + 0.006, z) for z in (z0, (z0 + z1) / 2, z1)] + [(0.0, z1)]
    R.parts.append(lathe('kokeshi_%s' % nm, prof, segs=96, n=3, mat=m_, parent=R.squash))

# plum blossoms painted on the front: five petals and a yellow heart each
for (cx, cz, s_) in ((-0.17, 0.52, 0.12), (0.2, 0.36, 0.1), (0.08, 0.7, 0.08)):
    for k_ in range(5):
        a = math.pi / 2 + 2 * math.pi * k_ / 5
        decal(R, body, 'kokeshi_petal', (cx + math.cos(a) * s_ * 0.55, cz + math.sin(a) * s_ * 0.55),
              (s_ * 0.42, s_ * 0.42), red, lift=0.004)
    decal(R, body, 'kokeshi_heart', (cx, cz), (s_ * 0.28, s_ * 0.28), yellow, lift=0.007)

# the head on its own pivot (kokeshi heads are separate, and turn)
headp = empty('kokeshi_headpiv', (0, 0, 1.06), R.squash)
rot_channel('headt', headp, 1)
rot_channel('headn', headp, 0)
rot_channel('headr', headp, 2)
rot_channel('rock', rockp, 1)
HR = 0.6
head = ellipsoid('kokeshi_head', (HR, HR * 0.96, HR * 0.98), (0, 0, 0), segs=(72, 36),
                 mat=wood, parent=headp)
# keep the head's own space equal to the pivot's, so face rays land in pivot space
from mathutils import Matrix
head.data.transform(Matrix.Translation((0, 0, HR * 0.92)))
R.parts.append(head)
# lacquered bob with bangs: a shell over the head, cut low at the back, high at the front
hair_m = mat('kokeshi_hair', '#16110e', 0.22, coat=1.0)
# a cap whose rim follows a smooth curve: low at the back, bangs at the front
NA, NV = 128, 28
verts, faces = [(0.0, 0.0, HR * 1.02)], []
for i in range(NA):
    az = 2 * math.pi * i / NA
    front = max(0.0, -math.sin(az))
    thr = lerp(-0.34, 0.34, front ** 1.4)
    phimax = math.acos(max(-0.99, min(0.99, thr)))
    for j in range(1, NV + 1):
        ph = phimax * j / NV
        r, z = math.sin(ph), math.cos(ph)
        verts.append((HR * 1.035 * r * math.cos(az), HR * 1.0 * r * math.sin(az), HR * 1.02 * z))
for i in range(NA):
    a, b = i, (i + 1) % NA
    faces.append((0, 1 + a * NV, 1 + b * NV))
    for j in range(NV - 1):
        faces.append((1 + a * NV + j, 1 + a * NV + j + 1, 1 + b * NV + j + 1, 1 + b * NV + j))
me = bpy.data.meshes.new('kokeshi_hair')
me.from_pydata(verts, [], faces)
me.update()
me.shade_smooth()
me.materials.append(hair_m)
hair = link(bpy.data.objects.new('kokeshi_hair', me), headp)
hair.location = (0, 0, HR * 0.92)
so = hair.modifiers.new('thick', 'SOLIDIFY')
so.thickness = 0.03
so.offset = 1.0
R.parts.append(hair)
# a red flower pin over the right ear
for k_ in range(6):
    a = 2 * math.pi * k_ / 6
    R.parts.append(ellipsoid('kokeshi_pin%d' % k_, (0.07, 0.04, 0.05),
                             (0.5 + 0.07 * math.cos(a), -0.14, HR * 0.92 + 0.26 + 0.07 * math.sin(a)),
                             mat=red, parent=headp, rot=(0, -a, 0)))
R.parts.append(ellipsoid('kokeshi_pinc', (0.045, 0.045, 0.045), (0.5, -0.18, HR * 0.92 + 0.26),
                         mat=yellow, parent=headp))

# painted face on the head
FZ = HR * 0.92
R.eyes = [Eye(R, 'L', head, -0.2, FZ - 0.05, 0.16, 0.18, 0.08, -1, parent=headp),
          Eye(R, 'R', head, 0.2, FZ - 0.05, 0.16, 0.18, 0.08, 1, parent=headp)]
for sx in (-1, 1):
    pts = []
    for (x, z) in catmull([(sx * 0.1, FZ + 0.09), (sx * 0.2, FZ + 0.125), (sx * 0.3, FZ + 0.09)], 6):
        p, n = ray_front(head, x, z)
        pts.append(p + n * 0.008)
    R.parts.append(tube('kokeshi_brow%d' % sx, pts, 0.011, mat=hair_m, parent=headp,
                        taper=lambda t: 0.4 + 0.6 * math.sin(math.pi * t)))
mshapes = mouth_shapes()
R.mouth = surface_patch('kokeshi_mouth', head, mshapes, center=(0.0, FZ - 0.25),
                        size=(0.1, 0.075), mat=mouth_mat('kokeshi_mouth', '#8a1d1d', '#9e2420',
                                                           '#e66b6b'), parent=headp)
R.mouth_keys = [k for k in mshapes if k != 'smile']
R.parts.append(R.mouth)
bl = radial_mat('kokeshi_blush', '#ff7a8a', 0.75, 1.2)
for sx in (-1, 1):
    b = surface_patch('kokeshi_blush%d' % sx, head, {'b': (ell_upper(1, 1), ell_lower(1, 1))},
                      center=(sx * 0.35, FZ - 0.18), size=(0.1, 0.065), mat=bl, parent=headp,
                      lift=0.004)
    R.parts.append(b)
R.blush_k = [alpha_k(bl)]
R.blush_rest = 0.75

shadow = shadow_blob(0.9)


def h_hello(R, f0):
    R.set_key(f0 + 24, 'smooth', headt=0)
    for i, f in enumerate(range(f0 + 28, f0 + 52, 8)):
        R.set_key(f, 'flow', headt=12 if i % 2 == 0 else -12, rock=-3 if i % 2 == 0 else 3)
    R.set_key(f0 + 56, 'inout', headt=0, rock=0)


def h_think(R, f0):
    R.set_key(f0 + 9, 'out', headt=-16, headr=-10)
    R.set_key(f0 + 36, 'smooth', headt=-16, headr=-10)
    R.set_key(f0 + 42, 'inout', headt=10, headr=12)
    R.set_key(f0 + 52, 'out', headt=0, headr=0, headn=-6)
    R.set_key(f0 + 62, 'inout', headn=0)


def h_sleep(R, f0):
    R.set_key(f0 + 20, 'out', headn=-12)
    R.set_key(f0 + 40, 'inout', headn=0)
    R.set_key(f0 + 52, 'inout', headn=20, headt=6)
    R.set_key(f0 + 55, 'back', headn=-3, headt=0)
    R.set_key(f0 + 62, 'smooth', headn=4)
    R.set_key(f0 + 74, 'inout', headn=16, headt=18)
    R.set_key(f0 + 100, 'smooth', headn=16, headt=18)
    R.set_key(f0 + 105, 'out', headn=-8, headt=0)
    R.set_key(f0 + 114, 'inout', headn=0)


def h_ask(R, f0):
    R.set_key(f0 + 9, 'out', headt=14, headn=10)
    R.set_key(f0 + 18, 'inout', headn=16)
    R.set_key(f0 + 26, 'inout', headn=8)
    R.set_key(f0 + 34, 'inout', headn=16)
    R.set_key(f0 + 58, 'inout', headt=0, headn=0)


def h_cheer(R, f0):
    for i, f in enumerate(range(f0 + 44, f0 + 64, 5)):
        R.set_key(f, 'flow', headt=10 if i % 2 == 0 else -10)
    R.set_key(f0 + 66, 'inout', headt=0)


def h_tap(R, f0):
    R.set_key(f0 + 1, 'smooth', headr=0, rock=0)
    R.set_key(f0 + 4, 'out', headr=24, rock=6)
    R.set_key(f0 + 10, 'flow', headr=-16, rock=-4)
    R.set_key(f0 + 16, 'flow', headr=9, rock=2)
    R.set_key(f0 + 22, 'flow', headr=-4, rock=-1)
    R.set_key(f0 + 30, 'smooth', headr=0, rock=0)


def h_pushups(R, f0):
    f = f0 + 16
    for i in range(3):
        R.set_key(f + 9, 'inout', headn=14)
        R.set_key(f + 18, 'out', headn=-4)
        f += 20
    R.set_key(f + 6, 'inout', headn=0)


R.cfg = dict(top=2.25, face=1.55, hw=0.62, arm=None, hop=0.75,
             hooks={'hello': h_hello, 'think': h_think, 'sleep': h_sleep, 'ask': h_ask,
                    'cheer': h_cheer, 'tap': h_tap, 'pushups': h_pushups})
moves.lay_out(R)
R.bake(shadow)
run(R, 'm09')
