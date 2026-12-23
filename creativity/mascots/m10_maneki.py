"""Maneki (招き猫): the beckoning lucky cat in glossy porcelain. Calico
patches, a red collar with a gold bell, one paw raised to beckon (its hello
and its idle), the other holding a gold koban coin: Bamboo's coins."""
import sys, os, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import importlib
import studio, moves
importlib.reload(studio); importlib.reload(moves)
from studio import *
from mathutils import Vector, Matrix

sc = new_scene()
camera(target=(0, 0, 1.42), frame_h=4.1)
studio_lights()
R = Rig('maneki', 2.2)
R.sq_gain = 0.6

porcelain = mat('maneki_porcelain', '#fbf8f2', 0.16, coat=1.0, sss=0.05, spec=0.6)
orange = mat('maneki_orange', '#ee9a45', 0.18, coat=1.0)
blackp = mat('maneki_black', '#26211e', 0.18, coat=1.0)
pink = mat('maneki_pink', '#f5a3b3', 0.25, coat=0.8)
redc = mat('maneki_red', '#c8282a', 0.25, coat=1.0)
gold = mat('maneki_gold', '#e8b445', 0.22, metal=0.9, coat=0.3)

PROF = [(0.0, 0.0), (0.6, 0.0), (0.78, 0.1), (0.83, 0.34), (0.76, 0.68), (0.62, 0.93),
        (0.46, 1.06), (0.0, 1.1)]
body = lathe('maneki_body', PROF, segs=96, n=10, sy=0.9, mat=porcelain, parent=R.squash)
R.parts.append(body)
decal(R, body, 'maneki_spot1', (-0.45, 0.32), (0.22, 0.17), orange, lift=0.004)
decal(R, body, 'maneki_spot2', (0.52, 0.66), (0.14, 0.12), blackp, lift=0.004)

# head on its own pivot; head space == pivot space so face rays land right
headp = empty('maneki_headpiv', (0, 0, 1.02), R.squash)


def rot_channel(name, ob, idx):
    base = ob.rotation_euler[idx]

    def setter(v):
        ob.rotation_euler[idx] = base + math.radians(v)

    def keyer(f, arrive):
        keyp(ob, 'rotation_euler', f, arrive, index=idx)
    R.add_channel(name, setter, keyer, 0.0)


rot_channel('headt', headp, 1)
rot_channel('headn', headp, 0)
HC = 0.5
head = ellipsoid('maneki_head', (0.7, 0.6, 0.56), (0, 0, 0), segs=(80, 40), mat=porcelain,
                 parent=headp)
head.data.transform(Matrix.Translation((0, 0, HC)))
R.parts.append(head)
decal(R, head, 'maneki_patch', (-0.22, HC + 0.3), (0.17, 0.12), orange, lift=0.004,
      parent=headp)
# ears with pink insides
for sx, outer in ((-1, orange), (1, porcelain)):
    piv = empty('maneki_earpiv%d' % sx, (sx * 0.4, 0.0, HC + 0.38), headp,
                rot=(0, math.radians(sx * 26), 0))
    R.parts.append(lathe('maneki_ear%d' % sx, [(0.0, 0.0), (0.22, 0.02), (0.18, 0.16),
                                               (0.08, 0.3), (0.0, 0.36)], segs=40, n=6, sy=0.5,
                         mat=outer, parent=piv))
    inner = lathe('maneki_earin%d' % sx, [(0.0, 0.02), (0.14, 0.03), (0.11, 0.14),
                                          (0.05, 0.25), (0.0, 0.29)], segs=32, n=6, sy=0.3,
                  mat=pink, parent=piv)
    inner.location = (0, -0.05, 0.0)
    R.parts.append(inner)

# face
R.eyes = [Eye(R, 'L', head, -0.25, HC + 0.07, 0.17, 0.2, 0.09, -1, parent=headp),
          Eye(R, 'R', head, 0.25, HC + 0.07, 0.17, 0.2, 0.09, 1, parent=headp)]
p, n = ray_front(head, 0.0, HC - 0.06)
R.parts.append(ellipsoid('maneki_nose', (0.05, 0.035, 0.035), p + n * 0.012, mat=pink,
                         parent=headp))
ms = mouth_shapes()
R.mouth = surface_patch('maneki_mouth', head, ms, center=(0.0, HC - 0.17), size=(0.1, 0.075),
                        mat=mouth_mat('maneki_mouth'), parent=headp)
R.mouth_keys = [k for k in ms if k != 'smile']
R.parts.append(R.mouth)
bl = radial_mat('maneki_blush', '#ff6f86', 0.8, 1.2)
for sx in (-1, 1):
    R.parts.append(surface_patch('maneki_blush%d' % sx, head,
                                 {'b': (ell_upper(1, 1), ell_lower(1, 1))},
                                 center=(sx * 0.42, HC - 0.1), size=(0.1, 0.065), mat=bl,
                                 parent=headp, lift=0.004))
R.blush_k = [alpha_k(bl)]
R.blush_rest = 0.8
whisk = mat('maneki_whisker', '#2b2522', 0.4)
for sx in (-1, 1):
    for i, dz in enumerate((0.03, -0.04)):
        pts = []
        for (x, z) in catmull([(sx * 0.48, HC - 0.04 + dz), (sx * 0.58, HC - 0.03 + dz * 1.4),
                               (sx * 0.66, HC - 0.04 + dz * 1.9)], 5):
            pp, nn = ray_front(head, x, z)
            pts.append(pp + nn * 0.01)
        R.parts.append(tube('maneki_wh%d%d' % (sx, i), pts, 0.008, mat=whisk, parent=headp,
                            taper=lambda t: 1 - 0.7 * t))

# red collar and a gold bell
cz = 1.03
col = []
for k_ in range(97):
    a = 2 * math.pi * k_ / 96
    col.append((0.5 * math.cos(a), 0.45 * math.sin(a), cz))
R.parts.append(tube('maneki_collar', col, 0.055, segs=12, mat=redc, parent=R.squash, caps=False))
bellp = empty('maneki_bellpiv', (0, -0.48, cz - 0.03), R.squash, rot=(math.radians(180), 0, 0))
R.parts.append(ellipsoid('maneki_bell', (0.12, 0.12, 0.12), (0, 0, 0.12), mat=gold, parent=bellp))
R.parts.append(tube('maneki_slit', [(-0.06, -0.075, 0.13), (0.06, -0.075, 0.13)], 0.009,
                    mat=blackp, parent=bellp))
R.springs.append(Spring(bellp, length=0.12, k=180, c=8, limit=35))

# paws (rigid porcelain, so no curl), pads facing the camera, the coin in the left
SH = {-1: Vector((-0.6, -0.08, 0.86)), 1: Vector((0.6, -0.08, 0.86))}


def paw_mesh(side, coin=False):
    ob = lathe('maneki_paw%d' % side, [(0.0, 0.0), (0.13, 0.03), (0.135, 0.22), (0.15, 0.38),
                                       (0.12, 0.47), (0.0, 0.5)], segs=40, n=6, sy=0.85,
               mat=porcelain)
    for v in ob.data.vertices:
        v.co = Vector((v.co.x, -v.co.y, -v.co.z))
    ob.data.update()
    studio._outward(ob)
    for i, (x, z, r) in enumerate(((0.0, -0.4, 0.05), (-0.07, -0.33, 0.028),
                                   (0.0, -0.31, 0.028), (0.07, -0.33, 0.028))):
        pd = ellipsoid('maneki_pad%d%d' % (side, i), (r, 0.015, r * 0.85), (x, -0.115, z),
                       mat=pink, parent=ob)
        R.parts.append(pd)
    if coin:
        kb = ellipsoid('maneki_koban', (0.2, 0.03, 0.3), (0.0, -0.17, -0.42), mat=gold, parent=ob)
        R.parts.append(kb)
        for j in range(4):
            R.parts.append(tube('maneki_kline%d' % j, [(-0.13, -0.2, -0.3 - j * 0.07),
                                                       (0.13, -0.2, -0.3 - j * 0.07)], 0.007,
                                mat=mat('maneki_kl', '#b8862a', 0.3, metal=0.8), parent=ob))
    return ob


def arm(name, side):
    s = side
    raised = s > 0
    P = {
        'rest': (0.72, -0.12, 1.55) if raised else (0.24, -0.8, 0.5),
        'breathe': (0.74, -0.12, 1.58) if raised else (0.24, -0.8, 0.52),
        'beckon': (0.66, -0.62, 1.22) if raised else (0.24, -0.8, 0.5),
        'back': (0.9, 0.2, 0.7),
        'up': (0.62, -0.25, 1.9),
        'up2': (0.8, -0.25, 1.75),
        'wave_a': (0.66, -0.62, 1.22) if raised else (0.24, -0.8, 0.5),
        'wave_b': (0.9, -0.2, 1.62) if raised else (0.24, -0.8, 0.5),
        'stretch': (0.4, 0.0, 2.2),
        'chin': (0.22, -0.82, 1.3) if raised else (0.24, -0.8, 0.5),
        'chin_tap': (0.22, -0.86, 1.36) if raised else (0.24, -0.8, 0.5),
        'point': (0.62, -0.2, 2.0) if raised else (0.24, -0.8, 0.5),
        'floor': (0.42, -0.85, 0.05),
        'floor_bent': (0.5, -0.78, 0.1),
        'flex': (0.95, -0.2, 1.45),
        'flex2': (0.98, -0.2, 1.55),
        'chest': (0.14, -0.82, 0.78),
        'chest2': (0.16, -0.84, 0.82),
        'sleep': (0.62, -0.3, 0.25),
        'squish': (1.0, -0.2, 0.6),
    }
    x, y, z = P[name]
    return (Vector((s * x, y, z)), 0.0, 0.0, name.startswith('floor'))


for nm, side in (('aL', -1), ('aR', 1)):
    w = paw_mesh(side, coin=side < 0)
    wa = WingArm(R, side, SH[side], w, curl=0.0)
    R.arms[nm] = wa
    wa.pose(*arm('rest', side)[:3])

# curled tail behind
tail = []
for k_ in range(30):
    t = k_ / 29
    a = math.pi * 0.2 + t * math.pi * 1.2
    tail.append((0.5 * math.cos(a) * (1 - 0.3 * t), 0.55 + 0.2 * t, 0.15 + 0.5 * t))
R.parts.append(tube('maneki_tail', tail, 0.09, mat=porcelain, parent=R.squash,
                    taper=lambda t: 1 - 0.35 * t))

R.make_lattice(2.4, 2.2, 2.6, z0=-0.05, bend=0.9, bendy=1.0, bulge=0.04)
R.finish_parts()
shadow = shadow_blob(1.15)


def beckon(R, f, n=2, period=14):
    for i in range(n):
        R.set_key(f + i * period + period // 2, 'inout', **moves.arms(R, 'rest', 'beckon'))
        R.set_key(f + (i + 1) * period, 'inout', **moves.arms(R, 'rest'))


def h_idle(R, f0):
    beckon(R, f0 + 8, n=2, period=16)
    beckon(R, f0 + 56, n=2, period=16)


def h_hello(R, f0):
    R.set_key(f0 + 30, 'smooth', headt=0)
    R.set_key(f0 + 40, 'inout', headt=-10)
    R.set_key(f0 + 56, 'inout', headt=0)


def h_think(R, f0):
    R.set_key(f0 + 9, 'out', headt=-14)
    R.set_key(f0 + 38, 'inout', headt=10)
    R.set_key(f0 + 52, 'out', headt=0)


def h_ask(R, f0):
    R.set_key(f0 + 9, 'out', headt=12, headn=8)
    R.set_key(f0 + 18, 'inout', headn=14)
    R.set_key(f0 + 26, 'inout', headn=6)
    R.set_key(f0 + 34, 'inout', headn=14)
    R.set_key(f0 + 58, 'inout', headt=0, headn=0)


def h_sleep(R, f0):
    R.set_key(f0 + 52, 'inout', headn=16)
    R.set_key(f0 + 55, 'back', headn=-3)
    R.set_key(f0 + 62, 'smooth', headn=3)
    R.set_key(f0 + 74, 'inout', headn=14, headt=12)
    R.set_key(f0 + 100, 'smooth', headn=14, headt=12)
    R.set_key(f0 + 105, 'out', headn=-6, headt=0)
    R.set_key(f0 + 114, 'inout', headn=0)


def h_tap(R, f0):
    R.set_key(f0 + 2, 'hit', headt=14)
    R.set_key(f0 + 8, 'flow', headt=-10)
    R.set_key(f0 + 14, 'flow', headt=6)
    R.set_key(f0 + 20, 'flow', headt=-3)
    R.set_key(f0 + 28, 'smooth', headt=0)


R.cfg = dict(top=2.25, face=1.6, hw=0.85, arm=arm, hop=0.75,
             wave_fx=(1.3, -0.3, 2.0),
             hooks={'idle': h_idle, 'hello': h_hello, 'think': h_think, 'ask': h_ask,
                    'sleep': h_sleep, 'tap': h_tap})
moves.lay_out(R)
R.bake(shadow)
run(R, 'm10')
