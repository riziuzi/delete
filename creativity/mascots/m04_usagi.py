"""Usagi (兎): the moon rabbit. Soft cream fur, tall ears that bend and
flop on springs (one smooth curve, no hinge), a pink nose, long feet and a
small crescent-moon clip."""
import sys, os, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import importlib
import studio, moves
importlib.reload(studio); importlib.reload(moves)
from studio import *
from mathutils import Vector

sc = new_scene()
camera(target=(0, 0, 1.45), frame_h=4.15)
studio_lights()
R = Rig('usagi', 2.4)

PROF = [(0.0, 0.0), (0.5, 0.0), (0.78, 0.1), (0.9, 0.36), (0.9, 0.7), (0.8, 1.02), (0.6, 1.3),
        (0.34, 1.48), (0.0, 1.54)]
SY = 0.9
fur = ramp_mat('usagi_fur', [(0.0, '#e4dcea'), (0.28, '#f7f2f4'), (1.0, '#fffdf9')], lo=0.0,
               hi=1.54, rough=0.6, sheen=0.85, sss=0.06, bump=0.2)
body = lathe('usagi_body', PROF, segs=96, n=10, sy=SY, mat=fur, parent=R.squash, front_push=0.04)
R.parts.append(body)


def ear_mat():
    """Cream outside, pink inside (front face, an ellipse in object space)."""
    m = mat('usagi_ear', '#fbf7f6', 0.6, sheen=0.85, sss=0.08)
    nt = m.node_tree
    b = nt.nodes['Principled BSDF']
    tc = nt.nodes.new('ShaderNodeTexCoord')
    sp = nt.nodes.new('ShaderNodeSeparateXYZ')
    nt.links.new(tc.outputs['Object'], sp.inputs[0])
    # ellipse: (x/0.085)^2 + ((z-0.5)/0.36)^2
    def node(op, a=None, b_=None):
        n = nt.nodes.new('ShaderNodeMath'); n.operation = op
        for i, v in enumerate((a, b_)):
            if v is None:
                continue
            if isinstance(v, (int, float)):
                n.inputs[i].default_value = v
            else:
                nt.links.new(v, n.inputs[i])
        return n.outputs[0]
    ex = node('POWER', node('DIVIDE', sp.outputs['X'], 0.09), 2.0)
    ez = node('POWER', node('DIVIDE', node('SUBTRACT', sp.outputs['Z'], 0.52), 0.37), 2.0)
    inside = node('LESS_THAN', node('ADD', ex, ez), 1.0)
    front = node('LESS_THAN', sp.outputs['Y'], -0.01)
    mask = node('MULTIPLY', inside, front)
    mix = nt.nodes.new('ShaderNodeMix'); mix.data_type = 'RGBA'
    ins = [i for i in mix.inputs if i.type == 'RGBA']
    ins[0].default_value = srgb('#fbf7f6')
    ins[1].default_value = srgb('#f6b3c2')
    nt.links.new(mask, mix.inputs[0])
    out = [o for o in mix.outputs if o.type == 'RGBA'][0]
    nt.links.new(out, b.inputs['Base Color'])
    return m


earm = ear_mat()
EAR = [(0.0, 0.0), (0.13, 0.04), (0.165, 0.28), (0.16, 0.58), (0.12, 0.84), (0.0, 0.98)]
for sx in (-1, 1):
    piv = empty('usagi_earpiv%d' % sx, (sx * 0.27, 0.02, 1.4), R.squash,
                rot=(math.radians(-6), math.radians(sx * 13), 0))
    ear = lathe('usagi_ear%d' % sx, EAR, segs=48, n=8, sy=0.42, mat=earm, parent=piv)
    bend = ear.modifiers.new('bend', 'SIMPLE_DEFORM')
    bend.deform_method = 'BEND'
    bend.deform_axis = 'Y'
    bend.angle = 0.0
    R.parts.append(ear)
    R.springs.append(Spring(piv, length=0.75, k=95, c=6.5, limit=40, bend=bend, bend_gain=1.6))

# crescent moon clip at the right ear's base
moon_m = mat('usagi_moon', '#ffc94d', 0.25, emit='#ffb830', emit_k=0.35, coat=0.8, metal=0.3)
A_, B_ = crescent(0.17, 0.5)
moon = band_shape('usagi_moon', A_, B_, 0.05, moon_m, R.squash, bevel=0.01)
p, n = ray_front(body, 0.4, 1.24)
moon.location = p + n * 0.05
moon.rotation_euler = look_rot((n + Vector((0, -1.2, 0))).normalized())
moon.rotation_euler.rotate_axis('Y', math.radians(-30))
R.parts.append(moon)

# face
R.eyes = [Eye(R, 'L', body, -0.28, 0.88, 0.19, 0.24, 0.12, -1),
          Eye(R, 'R', body, 0.28, 0.88, 0.19, 0.24, 0.12, 1)]
nose = mat('usagi_nose', '#f28da3', 0.3, coat=0.8, sss=0.2)
p, n = ray_front(body, 0.0, 0.73)
R.parts.append(ellipsoid('usagi_nose', (0.055, 0.04, 0.04), p + n * 0.015, mat=nose,
                         parent=R.squash))
add_mouth(R, body, (0.0, 0.63), (0.12, 0.085))
add_blush(R, body, [(-0.52, 0.72), (0.52, 0.72)], (0.12, 0.075), alpha=0.75)

# arms, long feet, a cotton tail
SH = (0.74, -0.05, 0.62)
armf = moves.default_arm(SH, front=0.8, top=1.54, mouth_z=0.63, reach=0.48)
paw = mat('usagi_paw', '#fffaf6', 0.6, sheen=0.8)
for name, side in (('aL', -1), ('aR', 1)):
    sh = Vector((SH[0] * side, SH[1], SH[2]))
    R.arms[name] = Arm(R, side, sh, armf('rest', side)[0], 0.078, fur, paw, 0.1)
for sx in (-1, 1):
    R.parts.append(ellipsoid('usagi_foot%d' % sx, (0.17, 0.33, 0.1), (sx * 0.33, -0.28, 0.07),
                             mat=paw, parent=R.squash))
    R.parts.append(ellipsoid('usagi_pad%d' % sx, (0.07, 0.025, 0.05), (sx * 0.33, -0.6, 0.08),
                             mat=nose, parent=R.squash, rot=(math.radians(-80), 0, 0)))
R.parts.append(ellipsoid('usagi_tail', (0.2, 0.2, 0.19), (0.0, 0.78, 0.34), mat=fur,
                         parent=R.squash))

R.make_lattice(2.3, 2.2, 2.7, z0=-0.05, bend=1.1, bendy=1.3, bulge=0.05)
R.finish_parts()
shadow = shadow_blob(1.15)

R.cfg = dict(top=1.95, face=0.88, hw=0.9, arm=armf, hop=0.95,
             wave_fx=(1.3, -0.3, 1.6))
moves.lay_out(R)
R.bake(shadow)
run(R, 'm04')
