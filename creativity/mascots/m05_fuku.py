"""Fuku (福, also "owl"): the night owl and sleep coach. Caramel plush
feathers, a cream belly with soft chevrons, cream face discs, springy ear
tufts, a small beak, wings that gesture like hands and three-toed feet."""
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
R = Rig('fuku', 2.0)

PROF = [(0.0, 0.0), (0.56, 0.0), (0.84, 0.13), (0.94, 0.42), (0.9, 0.8), (0.8, 1.12),
        (0.64, 1.4), (0.38, 1.62), (0.0, 1.7)]
SY = 0.9
feather = ramp_mat('fuku_feather', [(0.0, '#8a5a39'), (0.5, '#a8744c'), (1.0, '#b98657')],
                   lo=0.0, hi=1.7, rough=0.62, sheen=0.7, sss=0.04, bump=0.35)
body = lathe('fuku_body', PROF, segs=96, n=10, sy=SY, mat=feather, parent=R.squash,
             front_push=0.05)
R.parts.append(body)


def chevron_mat(name, base, mark):
    """Cream belly with rows of soft chevrons (a wave texture bent into Vs)."""
    m = mat(name, base, 0.65, sheen=0.6)
    nt = m.node_tree
    b = nt.nodes['Principled BSDF']
    tc = nt.nodes.new('ShaderNodeTexCoord')
    sp = nt.nodes.new('ShaderNodeSeparateXYZ')
    nt.links.new(tc.outputs['Object'], sp.inputs[0])
    ax = nt.nodes.new('ShaderNodeMath'); ax.operation = 'ABSOLUTE'
    nt.links.new(sp.outputs['X'], ax.inputs[0])
    mul = nt.nodes.new('ShaderNodeMath'); mul.operation = 'MULTIPLY_ADD'
    nt.links.new(ax.outputs[0], mul.inputs[0]); mul.inputs[1].default_value = 0.55
    nt.links.new(sp.outputs['Z'], mul.inputs[2])
    sn = nt.nodes.new('ShaderNodeMath'); sn.operation = 'SINE'
    m2 = nt.nodes.new('ShaderNodeMath'); m2.operation = 'MULTIPLY'
    nt.links.new(mul.outputs[0], m2.inputs[0]); m2.inputs[1].default_value = 34.0
    nt.links.new(m2.outputs[0], sn.inputs[0])
    st = nt.nodes.new('ShaderNodeMapRange')
    st.inputs['From Min'].default_value = 0.55
    st.inputs['From Max'].default_value = 0.95
    nt.links.new(sn.outputs[0], st.inputs['Value'])
    mix = nt.nodes.new('ShaderNodeMix'); mix.data_type = 'RGBA'
    ins = [i for i in mix.inputs if i.type == 'RGBA']
    ins[0].default_value = srgb(base)
    ins[1].default_value = srgb(mark)
    nt.links.new(st.outputs['Result'], mix.inputs[0])
    nt.links.new([o for o in mix.outputs if o.type == 'RGBA'][0], b.inputs['Base Color'])
    return m


belly = chevron_mat('fuku_belly', '#f4e6cf', '#d9b98f')
decal(R, body, 'fuku_belly', (0.0, 0.42), (0.6, 0.4), belly)
disc = mat('fuku_disc', '#f7ecd9', 0.6, sheen=0.5)
for sx in (-1, 1):
    decal(R, body, 'fuku_disc%d' % sx, (sx * 0.27, 1.02), (0.27, 0.27), disc, lift=0.0045)
R.eyes = [Eye(R, 'L', body, -0.27, 1.02, 0.22, 0.25, 0.13, -1),
          Eye(R, 'R', body, 0.27, 1.02, 0.22, 0.25, 0.13, 1)]
beak_m = mat('fuku_beak', '#f2a93b', 0.3, coat=0.7, sss=0.1)
p, n = ray_front(body, 0.0, 0.86)
beak = lathe('fuku_beak', [(0.0, 0.0), (0.085, 0.02), (0.07, 0.09), (0.03, 0.15), (0.0, 0.17)],
             segs=32, n=6, sy=0.8, mat=beak_m, parent=R.squash)
beak.location = p + n * 0.01
beak.rotation_euler = (math.radians(110), 0, 0)
R.parts.append(beak)
add_mouth(R, body, (0.0, 0.73), (0.11, 0.08))
add_blush(R, body, [(-0.5, 0.82), (0.5, 0.82)], (0.11, 0.07), alpha=0.7)

# ear tufts on springs
tuft = ramp_mat('fuku_tuft', [(0.0, '#a8744c'), (1.0, '#6e4528')], lo=0.0, hi=0.4, rough=0.6,
                sheen=0.6)
for sx in (-1, 1):
    piv = empty('fuku_tuftpiv%d' % sx, (sx * 0.42, 0.02, 1.48), R.squash,
                rot=(math.radians(-8), math.radians(sx * 38), 0))
    t = lathe('fuku_tuft%d' % sx, [(0.0, 0.0), (0.12, 0.03), (0.12, 0.14), (0.07, 0.3),
                                   (0.0, 0.42)], segs=32, n=6, sy=0.5, mat=tuft, parent=piv)
    R.parts.append(t)
    R.springs.append(Spring(piv, length=0.3, k=200, c=10, limit=30))

# wings
wing_m = ramp_mat('fuku_wing', [(0.0, '#5f3c24'), (0.55, '#8a5a39'), (1.0, '#a8744c')],
                  lo=-0.72, hi=0.0, rough=0.6, sheen=0.6, bump=0.3)
SH = (0.8, 0.0, 0.92)
armf = moves.default_arm(SH, front=0.88, top=1.7, mouth_z=0.75, reach=0.6)
for name, side in (('aL', -1), ('aR', 1)):
    w = lathe('fuku_wing%d' % side, [(0.0, 0.0), (0.17, 0.04), (0.24, 0.22), (0.22, 0.44),
                                     (0.13, 0.64), (0.0, 0.74)], segs=40, n=8, sy=0.32,
              mat=wing_m)
    for v in w.data.vertices:
        v.co = Vector((v.co.x, -v.co.y, -v.co.z))
    w.data.update()
    studio._outward(w)
    sh = Vector((SH[0] * side, SH[1], SH[2]))
    wa = WingArm(R, side, sh, w, curl=0.9)
    R.arms[name] = wa
    wa.pose(*armf('rest', side)[:3])

# three-toed feet
foot = mat('fuku_foot', '#f0a33a', 0.4, coat=0.5)
for sx in (-1, 1):
    for i, a in enumerate((-28, 0, 28)):
        r = math.radians(a)
        R.parts.append(ellipsoid('fuku_toe%d%d' % (sx, i), (0.055, 0.12, 0.05),
                                 (sx * 0.3 + math.sin(r) * 0.09, -0.3 - math.cos(r) * 0.06, 0.05),
                                 mat=foot, parent=R.squash, rot=(0, 0, r)))

R.make_lattice(2.4, 2.2, 2.4, z0=-0.05, bend=1.1, bendy=1.3, bulge=0.05)
R.finish_parts()
shadow = shadow_blob(1.2)

R.cfg = dict(top=1.95, face=1.02, hw=0.94, arm=armf, hop=0.85, wave_fx=(1.35, -0.3, 1.75))
moves.lay_out(R)
R.bake(shadow)
run(R, 'm05')
