"""Take (竹): a plump bamboo shoot. Cream at the root, fresh green at the
tip, a skirt of sheath leaves, two springy leaves on top."""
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
R = Rig('take', 2.0)

PROF = [(0.0, 0.0), (0.44, 0.0), (0.68, 0.07), (0.82, 0.26), (0.86, 0.52), (0.82, 0.82),
        (0.71, 1.12), (0.55, 1.42), (0.35, 1.68), (0.16, 1.86), (0.0, 1.94)]
SY = 0.92
skin = ramp_mat('take_skin', [(0.0, '#e6dc8e'), (0.16, '#cfe07f'), (0.4, '#a3d062'),
                              (0.72, '#6eb646'), (1.0, '#4e9a35')],
                lo=0.0, hi=1.94, rough=0.45, sss=0.06, noise=0.05)
body = lathe('take_body', PROF, segs=96, n=10, sy=SY, mat=skin, parent=R.squash)
R.parts.append(body)

_samp = catmull(PROF, 10)


def prof_r(z):
    for a, b in zip(_samp, _samp[1:]):
        if a.y <= z <= b.y:
            t = (z - a.y) / max(b.y - a.y, 1e-6)
            return lerp(a.x, b.x, t)
    return 0.0


# ---- sheath skirt: four pointed leaves wrapped round the base
sheath = ramp_mat('take_sheath', [(0.0, '#3f7a2c'), (0.55, '#5b9a3c'), (0.85, '#8cc25a'),
                                  (1.0, '#c9df86')],
                  lo=0.0, hi=0.62, rough=0.5, sss=0.05)


def husk(name, a_mid, a_half, z1, off=0.025):
    rows, cols = 18, 30
    verts, faces = [], []
    for j in range(rows + 1):
        t = j / rows
        for i in range(cols + 1):
            u = i / cols * 2 - 1
            a = a_mid + u * a_half
            ztop = 0.02 + (z1 - 0.02) * (1 - abs(u) ** 1.2) ** 1.6
            z = 0.02 + (ztop - 0.02) * t
            r = prof_r(z) + off * (1.0 + 0.6 * (1 - t)) + 0.012 * (1 - abs(u)) + 0.05 * t ** 3
            verts.append((r * math.cos(a), r * math.sin(a) * SY, z))
    for j in range(rows):
        for i in range(cols):
            a = j * (cols + 1) + i
            faces.append((a, a + 1, a + cols + 2, a + cols + 1))
    ob = mesh_obj(name, verts, faces, R.squash, sheath)
    so = ob.modifiers.new('thick', 'SOLIDIFY')
    so.thickness = 0.022
    so.offset = 1.0
    R.parts.append(ob)
    return ob


for i, (a, h) in enumerate(((-128, 0.56), (-52, 0.6), (18, 0.5), (90, 0.58), (162, 0.5),
                            (232, 0.54))):
    husk('take_husk%d' % i, math.radians(a), math.radians(46), h)

# ---- top leaves on springs
leafm = ramp_mat('take_leaf', [(0.0, '#5d9e3a'), (1.0, '#93cf5a')], lo=0.0, hi=0.6,
                 rough=0.45, sss=0.15)


def leaf(name, L, W, curl, parent):
    rows, cols = 18, 6
    verts, faces = [], []
    for j in range(rows + 1):
        s = j / rows
        w = W * math.sin(math.pi * min(1.0, s * 1.02)) ** 0.85 * (1 - 0.2 * s)
        for i in range(cols + 1):
            u = i / cols * 2 - 1
            verts.append((u * w, curl * L * s * s + abs(u) * w * 0.22, L * s))
    for j in range(rows):
        for i in range(cols):
            a = j * (cols + 1) + i
            faces.append((a, a + 1, a + cols + 2, a + cols + 1))
    ob = mesh_obj(name, verts, faces, parent, leafm)
    so = ob.modifiers.new('thick', 'SOLIDIFY')
    so.thickness = 0.016
    R.parts.append(ob)
    return ob


for i, (ry, rx, L, W) in enumerate(((-40, 8, 0.72, 0.19), (34, -6, 0.6, 0.16))):
    piv = empty('take_leafpiv%d' % i, (0.0, 0.0, 1.88), R.squash,
                rot=(math.radians(rx), math.radians(ry), 0))
    leaf('take_leaf%d' % i, L, W, 0.25, piv)
    R.springs.append(Spring(piv, length=L * 0.7, k=150, c=8.5, limit=50))

# ---- face
R.eyes = [Eye(R, 'L', body, -0.29, 1.0, 0.235, 0.31, 0.13, -1),
          Eye(R, 'R', body, 0.29, 1.0, 0.235, 0.31, 0.13, 1)]
mouthm = ramp_mat('take_mouth', [(0.0, '#5b1f2a'), (0.55, '#6e2633'), (1.0, '#e0707f')],
                  lo=0.0, hi=1.0, axis='Y', rough=0.5)
# tongue tint from UV v (bottom of the mouth) via a separate ramp on UV
mn = mouthm.node_tree
tc = mn.nodes.new('ShaderNodeTexCoord')
sepuv = mn.nodes.new('ShaderNodeSeparateXYZ')
mn.links.new(tc.outputs['UV'], sepuv.inputs[0])
mr = [n for n in mn.nodes if n.bl_idname == 'ShaderNodeMapRange'][0]
for l in list(mr.inputs['Value'].links):
    mn.links.remove(l)
inv = mn.nodes.new('ShaderNodeMath'); inv.operation = 'SUBTRACT'
inv.inputs[0].default_value = 1.0
mn.links.new(sepuv.outputs['Y'], inv.inputs[1])
mn.links.new(inv.outputs[0], mr.inputs['Value'])
R.mouth = surface_patch('take_mouth', body, mouth_shapes(), center=(0.0, 0.76),
                        size=(0.17, 0.12), mat=mouthm, parent=R.squash)
R.mouth_keys = [k for k in mouth_shapes().keys() if k != 'smile']
R.parts.append(R.mouth)
blush = radial_mat('take_blush', '#ff6f8a', 0.8, 1.1)
for sx in (-1, 1):
    b = surface_patch('take_blush%d' % sx, body,
                      {'b': (ell_upper(1, 1), ell_lower(1, 1))}, center=(sx * 0.5, 0.82),
                      size=(0.13, 0.08), mat=blush, parent=R.squash, lift=0.004)
    R.parts.append(b)
R.blush_k = [alpha_k(blush)]
R.blush_rest = 0.75

# ---- arms and feet
armm = mat('take_arm', '#86c254', 0.45, sss=0.1)
handm = mat('take_hand', '#a6d873', 0.45, sss=0.1)
SH = (0.72, -0.08, 0.62)
armf = moves.default_arm(SH, front=0.78, top=1.94, mouth_z=0.77, reach=0.52)
for name, side in (('aL', -1), ('aR', 1)):
    sh = Vector((SH[0] * side, SH[1], SH[2]))
    rest = armf('rest', side)
    R.arms[name] = Arm(R, side, sh, rest[0], 0.078, armm, handm, 0.105)
footm = mat('take_foot', '#e9dc9f', 0.5, sss=0.1)
for sx in (-1, 1):
    R.parts.append(ellipsoid('take_foot%d' % sx, (0.17, 0.21, 0.095), (sx * 0.3, -0.22, 0.07),
                             mat=footm, parent=R.squash))

R.make_lattice(2.3, 2.1, 2.75, z0=-0.05, bend=1.2, bendy=1.4, bulge=0.05)
R.finish_parts()
shadow = shadow_blob(1.15)

R.cfg = dict(top=1.94, face=1.0, hw=0.86, arm=armf, hop=1.0)
moves.lay_out(R)
R.bake(shadow)
run(R, 'm01')
