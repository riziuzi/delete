"""Hotaru (蛍): a firefly that hovers. Indigo body, cream face, a glowing
lantern belly with a soft halo, fluttering wings, antennae with glowing tips.
Its glow dims when it falls asleep and flares when it cheers."""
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
R = Rig('hotaru', 1.9)
HOV = 0.42
hover = empty('hotaru_hover', (0, 0, HOV), R.root, rot=(0, 0, math.radians(-18)))
R.squash.parent = hover

PROF = [(0.0, 0.0), (0.42, 0.02), (0.66, 0.14), (0.78, 0.38), (0.8, 0.66), (0.74, 0.96),
        (0.6, 1.22), (0.36, 1.42), (0.0, 1.5)]
SY = 0.9
skin = ramp_mat('hotaru_skin', [(0.0, '#2c3770'), (0.5, '#3b4c95'), (1.0, '#4b60b4')], lo=0.0,
                hi=1.5, rough=0.4, sss=0.05, coat=0.35)
body = lathe('hotaru_body', PROF, segs=96, n=10, sy=SY, mat=skin, parent=R.squash,
             front_push=0.05)
R.parts.append(body)
face = mat('hotaru_face', '#fff0d8', 0.5, sss=0.1)
decal(R, body, 'hotaru_facemask', (0.0, 0.76), (0.56, 0.45), face, lift=0.003)

# glowing lantern belly behind / under the body, with a halo
glow = mat('hotaru_glow', '#f2ff9e', 0.3, sss=0.4, emit='#e8ff6a', emit_k=4.0)
belly = ellipsoid('hotaru_belly', (0.52, 0.6, 0.46), (0.0, 0.42, 0.22), mat=glow,
                  parent=R.squash, rot=(math.radians(-25), 0, 0))
R.parts.append(belly)
ax = Vector((0.0, math.cos(math.radians(-25)), math.sin(math.radians(-25))))
for i, d in enumerate((0.16, 0.31, 0.44)):
    k_ = math.sqrt(max(0.0, 1 - (d / 0.56) ** 2)) * 1.05
    R.parts.append(ellipsoid('hotaru_band%d' % i, (0.5 * k_, 0.035, 0.44 * k_),
                             Vector((0.0, 0.42, 0.22)) + ax * d, mat=skin, parent=R.squash,
                             rot=(math.radians(-25), 0, 0)))
halo_m = radial_mat('hotaru_halo', '#f4ff8a', 0.55, 1.8, emit=2.2)
halo = mesh_obj('hotaru_halo', [(-1, 0, -1), (1, 0, -1), (1, 0, 1), (-1, 0, 1)], [(0, 1, 2, 3)],
                R.squash, halo_m, smooth=False, uvs=[(0, 0), (1, 0), (1, 1), (0, 1)])
halo.location = (0.0, 0.9, 0.35)
halo.scale = (1.35, 1, 1.15)
billboard(halo)
emit_sock = glow.node_tree.nodes['Principled BSDF'].inputs['Emission Strength']
socket_channel(R, 'glow', emit_sock, 4.0)
socket_channel(R, 'halo', alpha_k(halo_m), 0.55)

# wings: two translucent leaves on the back that flutter
wing_m = mat('hotaru_wing', '#eef4ff', 0.12, sss=0.2, emit='#dfe8ff', emit_k=0.25)
wb = wing_m.node_tree.nodes['Principled BSDF']
wb.inputs['Alpha'].default_value = 0.42
wing_m.surface_render_method = 'BLENDED'
wings = []
for sx in (-1, 1):
    piv = empty('hotaru_wingpiv%d' % sx, (sx * 0.22, 0.42, 1.18), R.squash,
                rot=(math.radians(-18), math.radians(sx * 58), 0))
    pts = []
    for k in range(40):
        a = 2 * math.pi * k / 40
        pts.append((0.22 * math.sin(a), 0.42 + 0.42 * math.cos(a) * (1 if math.cos(a) > 0 else 0.95)))
    w = flat_shape('hotaru_wing%d' % sx, pts, 0.012, wing_m, piv, smooth=True,
                   center=(0.0, 0.42))
    w.rotation_euler = (0, 0, 0)
    R.parts.append(w)
    wings.append(piv)

# antennae with glowing tips, on springs
ant_m = mat('hotaru_ant', '#2c3770', 0.4)
tip_m = emissive('hotaru_tip', '#f4ff8a', 5.0)
for sx in (-1, 1):
    piv = empty('hotaru_antpiv%d' % sx, (sx * 0.16, -0.02, 1.42), R.squash,
                rot=(math.radians(-12), math.radians(sx * 24), 0))
    pts = [(0, 0, 0), (sx * 0.02, -0.04, 0.16), (sx * 0.08, -0.08, 0.32), (sx * 0.17, -0.06, 0.44)]
    pts = [tuple(p) for p in catmull([(p[0], p[2]) for p in pts], 6)]
    path = [(x, -0.04 * (z / 0.44), z) for (x, z) in pts]
    R.parts.append(tube('hotaru_ant%d' % sx, path, 0.026, mat=ant_m, parent=piv))
    R.parts.append(ellipsoid('hotaru_tip%d' % sx, (0.06, 0.06, 0.06), path[-1], mat=tip_m,
                             parent=piv))
    R.springs.append(Spring(piv, length=0.4, k=120, c=7, limit=45))

# face
R.eyes = [Eye(R, 'L', body, -0.22, 0.83, 0.19, 0.25, 0.115, -1),
          Eye(R, 'R', body, 0.22, 0.83, 0.19, 0.25, 0.115, 1)]
add_mouth(R, body, (0.0, 0.6), (0.12, 0.085))
add_blush(R, body, [(-0.42, 0.64), (0.42, 0.64)], (0.1, 0.065), alpha=0.75)

# little arms
SH = (0.66, -0.06, 0.55)
armf = moves.default_arm(SH, front=0.74, top=1.5, mouth_z=0.6, reach=0.42)
cream = mat('hotaru_hand', '#fff0d8', 0.5, sss=0.1)
for name, side in (('aL', -1), ('aR', 1)):
    sh = Vector((SH[0] * side, SH[1], SH[2]))
    R.arms[name] = Arm(R, side, sh, armf('rest', side)[0], 0.06, skin, cream, 0.085)

R.make_lattice(2.2, 2.4, 2.4, z0=-0.1, bend=1.1, bendy=1.2, bulge=0.05)
R.finish_parts()
shadow = shadow_blob(0.95, strength=0.28)


def hooks_sleep(R, f0):
    R.set_key(f0 + 40, 'smooth', glow=4.0, halo=0.55)
    R.set_key(f0 + 74, 'inout', glow=0.8, halo=0.12)
    R.set_key(f0 + 100, 'smooth', glow=1.0, halo=0.15)
    R.set_key(f0 + 104, 'out', glow=9.0, halo=0.95)
    R.set_key(f0 + 118, 'smooth', glow=4.0, halo=0.55)


def hooks_cheer(R, f0):
    R.set_key(f0 + 10, 'smooth', glow=4.0, halo=0.55)
    R.set_key(f0 + 17, 'out', glow=11.0, halo=1.0)
    R.set_key(f0 + 40, 'smooth', glow=7.0, halo=0.8)
    R.set_key(f0 + 66, 'smooth', glow=4.0, halo=0.55)


def hooks_tap(R, f0):
    R.set_key(f0 + 1, 'smooth', glow=4.0, halo=0.55)
    R.set_key(f0 + 3, 'out', glow=10.0, halo=1.0)
    R.set_key(f0 + 20, 'smooth', glow=4.0, halo=0.55)


def hooks_think(R, f0):
    R.set_key(f0 + 49, 'smooth', glow=4.0, halo=0.55)
    R.set_key(f0 + 52, 'out', glow=10.0, halo=1.0)
    R.set_key(f0 + 68, 'smooth', glow=4.0, halo=0.55)


R.cfg = dict(top=1.5 + HOV + 0.3, face=0.82 + HOV, hw=0.8, arm=armf, hop=0.8,
             hooks={'sleep': hooks_sleep, 'cheer': hooks_cheer, 'tap': hooks_tap,
                    'think': hooks_think})
moves.lay_out(R)
# hover bob and wing flutter, a whole number of cycles in every clip
cycle_bake(R, hover, 'location', 2, 0.07, 48)
for i, piv in enumerate(wings):
    sx = -1 if i == 0 else 1
    base = piv.rotation_euler[1]
    cycle_bake(R, piv, 'rotation_euler', 1, math.radians(26) * sx, 6, base=base)
R.bake(shadow)
run(R, 'm03')
