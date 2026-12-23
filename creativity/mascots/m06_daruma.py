"""Daruma (達磨): the papier-mache wishing doll. Red lacquer, a white face
framed in gold, painted brows and beard, 福 (good fortune) on the belly.
No arms: it talks with its whole body and, being a roly-poly, every knock
ends in a wobble that always comes back upright."""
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
R = Rig('daruma', 1.9)
R.sq_gain = 0.6
R.b_gain = 0.55
PIV = 0.55
rock = empty('daruma_rock', (0, 0, PIV), R.root)
R.squash.parent = rock
R.squash.location = (0, 0, -PIV)


def rock_channel(name, idx):
    def setter(v):
        rock.rotation_euler[idx] = math.radians(v)

    def keyer(f, arrive):
        keyp(rock, 'rotation_euler', f, arrive, index=idx)
    R.add_channel(name, setter, keyer, 0.0)


rock_channel('rock', 1)
rock_channel('rockf', 0)

PROF = [(0.0, 0.0), (0.36, 0.02), (0.66, 0.13), (0.87, 0.37), (0.93, 0.67), (0.87, 1.0),
        (0.73, 1.3), (0.5, 1.56), (0.22, 1.72), (0.0, 1.77)]
SY = 0.94
lac = ramp_mat('daruma_lacquer', [(0.0, '#9e1b18'), (0.45, '#cf2f27'), (1.0, '#d83a2e')],
               lo=0.0, hi=1.77, rough=0.32, coat=1.0, spec=0.6, bump=0.08)
body = lathe('daruma_body', PROF, segs=96, n=10, sy=SY, mat=lac, parent=R.squash)
R.parts.append(body)
rr = profile_fn(PROF)

# white face, framed with a gold line
face_m = mat('daruma_face', '#fbf4e6', 0.45, coat=0.6, sss=0.04)
FACE_C, FACE_S = (0.0, 1.02), (0.5, 0.44)
decal(R, body, 'daruma_face', FACE_C, FACE_S, face_m, lift=0.004)
gold = mat('daruma_gold', '#e6b54a', 0.28, metal=0.85, coat=0.4)
ring = []
for k_ in range(73):
    a = 2 * math.pi * k_ / 72
    x, z = FACE_C[0] + FACE_S[0] * 1.03 * math.cos(a), FACE_C[1] + FACE_S[1] * 1.03 * math.sin(a)
    p, n = ray_front(body, x, z)
    ring.append(p + n * 0.012)
R.parts.append(tube('daruma_trim', ring, 0.022, segs=10, mat=gold, parent=R.squash, caps=False))

# eye whites, then the eyes (painted pupils)
for sx in (-1, 1):
    decal(R, body, 'daruma_white%d' % sx, (sx * 0.2, 1.05), (0.165, 0.165),
          mat('daruma_w', '#ffffff', 0.4, coat=0.6), lift=0.006)
R.eyes = [Eye(R, 'L', body, -0.2, 1.05, 0.19, 0.21, 0.09, -1),
          Eye(R, 'R', body, 0.2, 1.05, 0.19, 0.21, 0.09, 1)]
ink = mat('daruma_ink', '#16120f', 0.4, coat=0.4)


def stroke(name, pts2d, r0, r1, lift=0.012):
    """A painted brush stroke on the face: thick in the middle, thin at the ends."""
    pts = []
    for (x, z) in catmull(pts2d, 8):
        p, n = ray_front(body, x, z)
        pts.append(p + n * lift)
    ob = tube(name, pts, r0, segs=12, mat=ink, parent=R.squash,
              taper=lambda t: (r1 / r0) + (1 - r1 / r0) * math.sin(math.pi * t) ** 0.7)
    R.parts.append(ob)
    return ob


# crane-wing brows and a turtle-shell beard (the traditional pairing)
brows = []
for sx in (-1, 1):
    brows.append(stroke('daruma_brow%d' % sx,
                        [(sx * 0.08, 1.23), (sx * 0.17, 1.29), (sx * 0.29, 1.29), (sx * 0.38, 1.23)],
                        0.03, 0.008))
for sx in (-1, 1):
    stroke('daruma_beard%d' % sx, [(sx * 0.1, 0.8), (sx * 0.2, 0.77), (sx * 0.31, 0.8),
                                   (sx * 0.37, 0.88)], 0.024, 0.006)
add_mouth(R, body, (0.0, 0.9), (0.1, 0.07))
add_blush(R, body, [(-0.36, 0.92), (0.36, 0.92)], (0.08, 0.05), alpha=0.6)

# 福 in gold on the belly, wrapped onto the curve
try:
    fuku = text_obj('daruma_kanji', '福', 0.4, 0.012, gold, R.squash, bevel=0.004)
    fuku.data.font = bpy.data.fonts.load('C:/Windows/Fonts/YuGothB.ttc', check_existing=True)
    p, n = ray_front(body, 0.0, 0.42)
    fuku.location = p + Vector((0, -0.06, 0))
    sw = fuku.modifiers.new('wrap', 'SHRINKWRAP')
    sw.target = body
    sw.wrap_method = 'PROJECT'
    sw.use_project_y = True
    sw.use_negative_direction = True
    sw.use_positive_direction = True
    sw.offset = 0.012
    # bake the wrap into a mesh now, so the body lattice deforms it only once
    bpy.context.view_layer.update()
    dg = bpy.context.evaluated_depsgraph_get()
    me = bpy.data.meshes.new_from_object(fuku.evaluated_get(dg))
    k_ob = link(bpy.data.objects.new('daruma_kanji_mesh', me), R.squash)
    k_ob.matrix_basis = fuku.matrix_basis.copy()
    bpy.data.objects.remove(fuku)
    R.parts.append(k_ob)
except Exception as e:
    print('kanji skipped', e)

# gold cloud swirls on both sides
for sx in (-1, 1):
    pts = []
    for k_ in range(40):
        t = k_ / 39
        a = sx * (math.pi * 0.25 + t * math.pi * 1.6)
        rad = 0.11 * (1 - 0.55 * t)
        x = sx * 0.62 + rad * math.cos(a)
        z = 0.55 + rad * math.sin(a)
        pts.append((x, z))
    pp = []
    for (x, z) in pts:
        p, n = ray_front(body, x, z)
        pp.append(p + n * 0.01)
    R.parts.append(tube('daruma_swirl%d' % sx, pp, 0.018, segs=8, mat=gold, parent=R.squash,
                        taper=lambda t: 1 - 0.6 * t))

R.make_lattice(2.2, 2.1, 2.3, z0=-0.05, bend=1.0, bendy=1.2, bulge=0.04)
R.finish_parts()
shadow = shadow_blob(1.1)


def wobble(R, f, amp, n=5, period=8, ch='rock'):
    """Roly-poly: tilt, then a decaying wobble that always ends upright."""
    a = amp
    for i in range(n):
        R.set_key(f + i * period // 2 + period // 4, 'flow', **{ch: a})
        a *= -0.55
    R.set_key(f + n * period // 2 + period // 4, 'smooth', **{ch: 0.0})


def h_hello(R, f0):
    wobble(R, f0 + 24, 14, n=6, period=10)


def h_tap(R, f0):
    wobble(R, f0 + 1, 22, n=6, period=9)


def h_think(R, f0):
    R.set_key(f0 + 9, 'out', rock=-9)
    R.set_key(f0 + 36, 'smooth', rock=-9)
    R.set_key(f0 + 42, 'inout', rock=6)
    R.set_key(f0 + 52, 'out', rock=0)


def h_cheer(R, f0):
    wobble(R, f0 + 28, 16, n=6, period=9)


def h_ask(R, f0):
    R.set_key(f0 + 9, 'out', rockf=-8, rock=5)
    R.set_key(f0 + 18, 'inout', rockf=-11)
    R.set_key(f0 + 26, 'inout', rockf=-7)
    R.set_key(f0 + 34, 'inout', rockf=-11)
    R.set_key(f0 + 58, 'inout', rockf=0, rock=0)


def h_sleep(R, f0):
    R.set_key(f0 + 44, 'smooth', rockf=0)
    R.set_key(f0 + 52, 'inout', rockf=-12)
    R.set_key(f0 + 55, 'back', rockf=2)
    R.set_key(f0 + 62, 'smooth', rockf=0)
    R.set_key(f0 + 72, 'inout', rockf=-9, rock=6)
    R.set_key(f0 + 100, 'smooth', rockf=-9, rock=6)
    R.set_key(f0 + 104, 'out', rockf=0, rock=0)
    wobble(R, f0 + 106, 8, n=4, period=8)


def h_pushups(R, f0):
    f = f0 + 16
    for i in range(3):
        R.set_key(f + 9, 'inout', rockf=-14)
        R.set_key(f + 18, 'out', rockf=-4)
        f += 20
    R.set_key(f + 4, 'out', rockf=0)


R.cfg = dict(top=1.77, face=1.06, hw=0.92, arm=None, hop=0.8,
             hooks={'hello': h_hello, 'tap': h_tap, 'think': h_think, 'cheer': h_cheer,
                    'ask': h_ask, 'sleep': h_sleep, 'pushups': h_pushups})
moves.lay_out(R)
R.bake(shadow)
run(R, 'm06')
