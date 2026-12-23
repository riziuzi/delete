"""Pan: a round panda cub. Plush white fur with a soft sheen, droopy eye
patches, a glossy nose, black noodle paws and a bamboo leaf behind one ear."""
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
R = Rig('pan', 1.8)

PROF = [(0.0, 0.0), (0.56, 0.0), (0.86, 0.1), (0.99, 0.38), (1.0, 0.72), (0.92, 1.06),
        (0.72, 1.36), (0.42, 1.57), (0.0, 1.64)]
SY = 0.9
fur = ramp_mat('pan_fur', [(0.0, '#d9d6d0'), (0.3, '#f3f0ea'), (1.0, '#fbfaf6')], lo=0.0,
               hi=1.64, rough=0.62, sheen=0.9, sss=0.05, bump=0.25)
body = lathe('pan_body', PROF, segs=96, n=10, sy=SY, mat=fur, parent=R.squash, front_push=0.04)
R.parts.append(body)
black = mat('pan_black', '#2c2c34', 0.55, sheen=0.8)
black_soft = mat('pan_patch', '#33333d', 0.6, sheen=0.6)

# ears (stiff springs give them a tiny jiggle)
for sx in (-1, 1):
    piv = empty('pan_earpiv%d' % sx, (sx * 0.6, 0.06, 1.38), R.squash,
                rot=(0, math.radians(sx * 32), 0))
    R.parts.append(ellipsoid('pan_ear%d' % sx, (0.24, 0.14, 0.22), (0, 0, 0.14), mat=black,
                             parent=piv))
    R.springs.append(Spring(piv, length=0.3, k=420, c=16, limit=18))

# droopy eye patches, then eyes on top of them
for sx in (-1, 1):
    decal(R, body, 'pan_patch%d' % sx, (sx * 0.32, 0.9), (0.19, 0.25), black_soft,
          rot=math.radians(-sx * 28), lift=0.004)
R.eyes = [Eye(R, 'L', body, -0.31, 0.93, 0.17, 0.2, 0.11, -1, ink='#0b0b10', arc_col='#f6f3ee'),
          Eye(R, 'R', body, 0.31, 0.93, 0.17, 0.2, 0.11, 1, ink='#0b0b10', arc_col='#f6f3ee')]
nose = mat('pan_nose', '#1d1d24', 0.2, coat=1.0)
p, n = ray_front(body, 0.0, 0.76)
R.parts.append(ellipsoid('pan_nose', (0.085, 0.055, 0.058), p + n * 0.02, mat=nose,
                         parent=R.squash))
add_mouth(R, body, (0.0, 0.645), (0.12, 0.085))
add_blush(R, body, [(-0.6, 0.74), (0.6, 0.74)], (0.12, 0.075), alpha=0.7)

# a bamboo leaf tucked behind the right ear
leafm = ramp_mat('pan_leaf', [(0.0, '#4f9a37'), (1.0, '#8fcf58')], lo=0.0, hi=0.5, rough=0.45,
                 sss=0.15)
piv = empty('pan_leafpiv', (0.42, 0.12, 1.5), R.squash, rot=(math.radians(-10), math.radians(52), 0))
rows, cols, L, W = 18, 6, 0.5, 0.13
verts, faces = [], []
for j in range(rows + 1):
    s_ = j / rows
    w = W * math.sin(math.pi * min(1.0, s_ * 1.02)) ** 0.85 * (1 - 0.2 * s_)
    for i in range(cols + 1):
        u = i / cols * 2 - 1
        verts.append((u * w, 0.2 * L * s_ * s_ + abs(u) * w * 0.22, L * s_))
for j in range(rows):
    for i in range(cols):
        a = j * (cols + 1) + i
        faces.append((a, a + 1, a + cols + 2, a + cols + 1))
lf = mesh_obj('pan_leaf', verts, faces, piv, leafm)
lf.modifiers.new('thick', 'SOLIDIFY').thickness = 0.015
R.parts.append(lf)
R.springs.append(Spring(piv, length=0.35, k=170, c=9, limit=40))

# paws and feet
SH = (0.8, -0.04, 0.66)
armf = moves.default_arm(SH, front=0.9, top=1.64, mouth_z=0.64, reach=0.5)
for name, side in (('aL', -1), ('aR', 1)):
    sh = Vector((SH[0] * side, SH[1], SH[2]))
    R.arms[name] = Arm(R, side, sh, armf('rest', side)[0], 0.1, black, black, 0.125,
                       hand_shape=(1.0, 0.85, 1.0))
for sx in (-1, 1):
    R.parts.append(ellipsoid('pan_foot%d' % sx, (0.21, 0.25, 0.12), (sx * 0.38, -0.2, 0.08),
                             mat=black, parent=R.squash))
    pad = mat('pan_pad', '#f2a5b1', 0.5)
    R.parts.append(ellipsoid('pan_pad%d' % sx, (0.09, 0.03, 0.07), (sx * 0.38, -0.44, 0.1),
                             mat=pad, parent=R.squash, rot=(math.radians(-70), 0, 0)))

R.make_lattice(2.4, 2.2, 2.3, z0=-0.05, bend=1.1, bendy=1.3, bulge=0.05)
R.finish_parts()
shadow = shadow_blob(1.25)

R.cfg = dict(top=1.75, face=0.93, hw=1.0, arm=armf, hop=0.9)
moves.lay_out(R)
R.bake(shadow)
run(R, 'm02')
