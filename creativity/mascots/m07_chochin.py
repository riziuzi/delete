"""Chōchin (提灯): a paper lantern spirit. Vermilion washi lit from inside,
bamboo ribs, black lacquer caps with gold rims, a tassel on a spring. It
floats and swings from its hanger like a real lantern; its light dims when
it falls asleep and flares when it cheers."""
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
R = Rig('chochin', 2.0)
HOV = 0.36
TOP = 1.86
hover = empty('chochin_hover', (0, 0, HOV), R.root)
swing = empty('chochin_swing', (0, 0, TOP), hover)
R.squash.parent = swing
R.squash.location = (0, 0, -TOP)


def rot_channel(name, ob, idx):
    def setter(v):
        ob.rotation_euler[idx] = math.radians(v)

    def keyer(f, arrive):
        keyp(ob, 'rotation_euler', f, arrive, index=idx)
    R.add_channel(name, setter, keyer, 0.0)


rot_channel('rock', swing, 1)
rot_channel('rockf', swing, 0)

PAPER = [(0.0, 0.2), (0.5, 0.21), (0.7, 0.36), (0.81, 0.62), (0.84, 0.92), (0.81, 1.22),
         (0.7, 1.48), (0.5, 1.63), (0.0, 1.64)]
paper = mat('chochin_paper', '#e8492f', 0.55, sss=0.35, emit='#ff5a24', emit_k=0.55,
            sss_r=(1.0, 0.4, 0.2))
pb = paper.node_tree.nodes['Principled BSDF']
# washi fibres: a little noise in the colour
nt = paper.node_tree
nz = nt.nodes.new('ShaderNodeTexNoise')
nz.inputs['Scale'].default_value = 18.0
nz.inputs['Detail'].default_value = 8.0
cr = nt.nodes.new('ShaderNodeValToRGB')
cr.color_ramp.elements[0].color = srgb('#d63a24')
cr.color_ramp.elements[1].color = srgb('#f2603a')
nt.links.new(nz.outputs['Fac'], cr.inputs['Fac'])
nt.links.new(cr.outputs['Color'], pb.inputs['Base Color'])
body = lathe('chochin_paper', PAPER, segs=96, n=10, mat=paper, parent=R.squash)
R.parts.append(body)
rr = profile_fn(PAPER)

rib = mat('chochin_rib', '#6b2614', 0.5)
for i in range(11):
    z = 0.3 + i * (1.54 - 0.3) / 10
    r = rr(z) + 0.004
    ring = [(r * math.cos(a), r * math.sin(a), z) for a in
            [2 * math.pi * k / 96 for k in range(97)]]
    R.parts.append(tube('chochin_rib%d' % i, ring, 0.011, segs=8, mat=rib, parent=R.squash,
                        caps=False))

black = mat('chochin_cap', '#191514', 0.25, coat=1.0)
gold = mat('chochin_gold', '#e2b04a', 0.3, metal=0.85)
for (z0, z1, r0, r1, nm) in ((0.08, 0.24, 0.5, 0.54, 'bot'), (1.6, 1.78, 0.54, 0.48, 'top')):
    cap = lathe('chochin_%s' % nm, [(0.0, z0), (r0, z0), (r0 + 0.02, (z0 + z1) / 2), (r1, z1),
                                   (0.0, z1)], segs=72, n=4, mat=black, parent=R.squash)
    R.parts.append(cap)
    zr = z1 if nm == 'bot' else z0
    rad = (r1 if nm == 'bot' else r0) + 0.02
    ring = [(rad * math.cos(a), rad * math.sin(a), zr) for a in
            [2 * math.pi * k / 96 for k in range(97)]]
    R.parts.append(tube('chochin_rim%s' % nm, ring, 0.016, segs=8, mat=gold, parent=R.squash,
                        caps=False))
# hanger loop
loop = [(0.0, 0.16 * math.cos(a), 1.78 + 0.13 + 0.13 * math.sin(a)) for a in
        [2 * math.pi * k / 48 for k in range(49)]]
R.parts.append(tube('chochin_loop', loop, 0.018, segs=8, mat=black, parent=R.squash,
                    caps=False))

# tassel on a spring
red = mat('chochin_tassel', '#c9302a', 0.6, sheen=0.6)
piv = empty('chochin_tasselpiv', (0, 0, 0.08), R.squash, rot=(math.radians(180), 0, 0))
R.parts.append(tube('chochin_cord', [(0, 0, 0), (0, 0, 0.18)], 0.014, mat=gold, parent=piv))
R.parts.append(ellipsoid('chochin_knot', (0.05, 0.05, 0.05), (0, 0, 0.2), mat=gold, parent=piv))
R.parts.append(lathe('chochin_tuft', [(0.0, 0.22), (0.04, 0.24), (0.09, 0.36), (0.11, 0.5),
                                      (0.0, 0.52)], segs=32, n=6, mat=red, parent=piv))
R.springs.append(Spring(piv, length=0.4, k=60, c=4.5, limit=50))

# halo of light around the lantern
halo_m = radial_mat('chochin_halo', '#ffb15a', 0.45, 1.6, emit=1.8)
halo = mesh_obj('chochin_halo', [(-1, 0, -1), (1, 0, -1), (1, 0, 1), (-1, 0, 1)], [(0, 1, 2, 3)],
                R.squash, halo_m, smooth=False, uvs=[(0, 0), (1, 0), (1, 1), (0, 1)])
halo.location = (0.0, 1.0, 0.92)
halo.scale = (1.7, 1, 1.7)
billboard(halo)
socket_channel(R, 'glow', pb.inputs['Emission Strength'], 0.55)
socket_channel(R, 'halo', alpha_k(halo_m), 0.45)

# face painted on the paper
R.eyes = [Eye(R, 'L', body, -0.25, 1.0, 0.19, 0.24, 0.1, -1, ink='#140d0b'),
          Eye(R, 'R', body, 0.25, 1.0, 0.19, 0.24, 0.1, 1, ink='#140d0b')]
add_mouth(R, body, (0.0, 0.76), (0.14, 0.1), m=mouth_mat('chochin_mouth', '#3a0e0a', '#4a120c',
                                                         '#ff9a6a'))
add_blush(R, body, [(-0.48, 0.82), (0.48, 0.82)], (0.11, 0.07), color='#ffd2a8', alpha=0.7)

R.make_lattice(2.2, 2.2, 2.4, z0=-0.2, bend=0.9, bendy=1.1, bulge=0.05)
R.finish_parts()
shadow = shadow_blob(1.0, strength=0.26)


def swing_decay(R, f, amp, n=5, period=12, ch='rock'):
    a = amp
    for i in range(n):
        R.set_key(f + i * period // 2 + period // 4, 'flow', **{ch: a})
        a *= -0.62
    R.set_key(f + n * period // 2 + period // 4, 'smooth', **{ch: 0.0})


def light(R, f, glow, halo, arrive='smooth'):
    R.set_key(f, arrive, glow=glow, halo=halo)


def h_hello(R, f0):
    swing_decay(R, f0 + 22, 16, n=6, period=12)
    light(R, f0 + 8, 0.55, 0.45); light(R, f0 + 14, 1.32, 0.8, 'out'); light(R, f0 + 50, 0.55, 0.45)


def h_tap(R, f0):
    swing_decay(R, f0 + 1, 20, n=5, period=11)
    light(R, f0 + 1, 0.55, 0.45); light(R, f0 + 4, 1.65, 0.95, 'out'); light(R, f0 + 24, 0.55, 0.45)


def h_think(R, f0):
    R.set_key(f0 + 9, 'out', rock=-8)
    R.set_key(f0 + 38, 'inout', rock=6)
    R.set_key(f0 + 52, 'out', rock=0)
    light(R, f0 + 49, 0.55, 0.45); light(R, f0 + 52, 1.76, 1.0, 'out'); light(R, f0 + 68, 0.55, 0.45)


def h_cheer(R, f0):
    light(R, f0 + 10, 0.55, 0.45); light(R, f0 + 17, 1.98, 1.0, 'out'); light(R, f0 + 44, 1.21, 0.75)
    light(R, f0 + 66, 0.55, 0.45)
    swing_decay(R, f0 + 28, 12, n=5, period=12)


def h_ask(R, f0):
    R.set_key(f0 + 9, 'out', rockf=-9, rock=5)
    R.set_key(f0 + 18, 'inout', rockf=-12)
    R.set_key(f0 + 26, 'inout', rockf=-8)
    R.set_key(f0 + 34, 'inout', rockf=-12)
    R.set_key(f0 + 58, 'inout', rockf=0, rock=0)
    light(R, f0 + 9, 0.88, 0.6); light(R, f0 + 58, 0.55, 0.45)


def h_sleep(R, f0):
    light(R, f0 + 40, 0.55, 0.45)
    light(R, f0 + 74, 0.14, 0.1, 'inout')
    light(R, f0 + 100, 0.17, 0.12)
    light(R, f0 + 104, 1.87, 1.0, 'out')
    light(R, f0 + 118, 0.55, 0.45)
    R.set_key(f0 + 72, 'inout', rock=5)
    R.set_key(f0 + 86, 'inout', rock=-4)
    R.set_key(f0 + 100, 'inout', rock=3)
    R.set_key(f0 + 106, 'out', rock=0)


def h_pushups(R, f0):
    f = f0 + 16
    for i in range(3):
        R.set_key(f + 9, 'inout', rockf=-10)
        R.set_key(f + 18, 'out', rockf=-3)
        f += 20
    R.set_key(f + 4, 'out', rockf=0)
    light(R, f0 + 10, 0.55, 0.45); light(R, f, 1.43, 0.9, 'out'); light(R, f + 22, 0.55, 0.45)


R.cfg = dict(top=1.78 + HOV + 0.2, face=1.0 + HOV, hw=0.84, arm=None, hop=0.7,
             hooks={'hello': h_hello, 'tap': h_tap, 'think': h_think, 'cheer': h_cheer,
                    'ask': h_ask, 'sleep': h_sleep, 'pushups': h_pushups})
moves.lay_out(R)
cycle_bake(R, hover, 'location', 2, 0.06, 48)
R.bake(shadow)
run(R, 'm07')
