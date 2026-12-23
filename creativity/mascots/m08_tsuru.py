"""Tsuru (鶴): an origami crane. Crisp folded facets of two-sided washi
(sakura outside, white inside). Its wings take the same gestures as arms;
the neck bows hello, tucks in to sleep and tilts to think."""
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
R = Rig('tsuru', 2.0)
R.look_gain = 0.25
R.sq_gain = 0.5
SCALE = 1.55
size = empty('tsuru_size', (0, 0, 0), R.root, rot=(0, 0, math.radians(-38)))
size.scale = (SCALE, SCALE, SCALE)
R.squash.parent = size


def paper_mat(name, outside, inside):
    """Two-sided washi: one colour on the front faces, white on the back."""
    m = mat(name, outside, 0.62, sss=0.06, sheen=0.25)
    nt = m.node_tree
    b = nt.nodes['Principled BSDF']
    geo = nt.nodes.new('ShaderNodeNewGeometry')
    mix = nt.nodes.new('ShaderNodeMix'); mix.data_type = 'RGBA'
    ins = [i for i in mix.inputs if i.type == 'RGBA']
    ins[0].default_value = srgb(outside)
    ins[1].default_value = srgb(inside)
    nt.links.new(geo.outputs['Backfacing'], mix.inputs[0])
    nz = nt.nodes.new('ShaderNodeTexNoise')
    nz.inputs['Scale'].default_value = 30.0
    nz.inputs['Detail'].default_value = 6.0
    bp = nt.nodes.new('ShaderNodeBump')
    bp.inputs['Strength'].default_value = 0.035
    nt.links.new(nz.outputs['Fac'], bp.inputs['Height'])
    nt.links.new(bp.outputs['Normal'], b.inputs['Normal'])
    nt.links.new([o for o in mix.outputs if o.type == 'RGBA'][0], b.inputs['Base Color'])
    m.use_backface_culling = False
    return m


paper = paper_mat('tsuru_paper', '#f08ea0', '#fbf6f0')


def facets(name, verts, faces, parent, m=paper):
    ob = mesh_obj(name, verts, faces, parent, m, smooth=False)
    for poly in ob.data.polygons:
        poly.use_smooth = False
    sol = ob.modifiers.new('paper', 'SOLIDIFY')
    sol.thickness = 0.008
    R.parts.append(ob)
    return ob


# body: a folded diamond
B = [(0.45, 0, 0.32), (0, -0.2, 0.3), (-0.45, 0, 0.32), (0, 0.2, 0.3), (0, 0, 0.56), (0, 0, 0.04)]
facets('tsuru_body', B, [(0, 1, 4), (1, 2, 4), (2, 3, 4), (3, 0, 4),
                         (1, 0, 5), (2, 1, 5), (3, 2, 5), (0, 3, 5)], R.squash)


def spike(name, base, tip, w, parent, fold=0.06):
    """A long folded point (neck, tail): two narrow facets meeting on a crease."""
    b = Vector(base)
    t = Vector(tip)
    v = [b + Vector((0, -w, 0)), b + Vector((0, w, 0)), b + Vector((-0.04, 0, fold)), t]
    return facets(name, v, [(0, 2, 3), (2, 1, 3), (1, 0, 3)], parent)


# neck (with head) and tail on pivots
neck = empty('tsuru_neck', (0.33, 0, 0.36), R.squash)
spike('tsuru_neckA', (0, 0, 0), (0.55, 0, 0.82), 0.07, neck)
head = empty('tsuru_head', (0.55, 0, 0.82), neck)
facets('tsuru_headA', [(0, -0.05, 0), (0, 0.05, 0), (0.02, 0, 0.06), (0.24, 0, -0.13)],
       [(0, 2, 3), (2, 1, 3), (1, 0, 3)], head)
tail = empty('tsuru_tail', (-0.33, 0, 0.36), R.squash)
spike('tsuru_tailA', (0, 0, 0), (-0.55, 0, 0.78), 0.07, tail)


def rot_channel(name, ob, idx, sign=1.0):
    base = ob.rotation_euler[idx]

    def setter(v):
        ob.rotation_euler[idx] = base + math.radians(v) * sign

    def keyer(f, arrive):
        keyp(ob, 'rotation_euler', f, arrive, index=idx)
    R.add_channel(name, setter, keyer, 0.0)


rot_channel('neck', neck, 1)
rot_channel('headp', head, 1)
rot_channel('headr', head, 0)
rot_channel('tail', tail, 1, -1.0)

# eyes: a bead on each side of the head
for side, y in ((-1, -0.032), (1, 0.032)):
    e = Eye(R, 'N' if side < 0 else 'F', None, 0, 0, 0.045, 0.05, 0.03, side,
            at=((0.06, y, 0.0), (0, y * 30, 0.25)), parent=head, arc_r=0.008)
    R.eyes.append(e)
R.blush_k = []

# wings: big folded triangles that gesture like arms
SH = {-1: Vector((0.0, -0.06, 0.5)), 1: Vector((0.0, 0.06, 0.5))}


def wing_mesh(side):
    v = [(-0.32, 0, 0), (0.26, 0, 0), (-0.02, 0.05 * side, -0.02), (-0.06, 0, -0.98)]
    return facets('tsuru_wing%d' % side, v, [(0, 2, 3), (2, 1, 3)], None)


def arm(name, side):
    s = side
    P = {
        'rest': (Vector((0.02, s * 0.85, 0.6)), 0.0, 0),
        'breathe': (Vector((0.02, s * 0.82, 0.68)), 0.0, 0),
        'back': (Vector((-0.2, s * 0.6, 0.55)), 0.0, 0),
        'up': (Vector((0.05, s * 0.25, 1.0)), 0.0, 0),
        'up2': (Vector((0.05, s * 0.75, 0.6)), 0.0, 0),
        'wave_a': (Vector((0.1, s * 0.3, 1.0)), 0.0, 0) if s < 0 else (Vector((0.02, s * 0.85, 0.6)), 0.0, 0),
        'wave_b': (Vector((0.1, s * 0.8, 0.45)), 0.0, 0) if s < 0 else (Vector((0.02, s * 0.85, 0.6)), 0.0, 0),
        'stretch': (Vector((0.0, s * 0.2, 1.0)), 0.0, 0),
        'chin': (Vector((0.6, s * 0.4, 0.6)), 0.0, 0) if s < 0 else (Vector((0.02, s * 0.85, 0.6)), 0.0, 0),
        'chin_tap': (Vector((0.62, s * 0.35, 0.66)), 0.0, 0) if s < 0 else (Vector((0.02, s * 0.85, 0.6)), 0.0, 0),
        'point': (Vector((0.1, s * 0.15, 1.0)), 0.0, 0) if s < 0 else (Vector((0.02, s * 0.85, 0.6)), 0.0, 0),
        'floor': (Vector((0.15, s * 0.7, -0.5)), 0.0, 0),
        'floor_bent': (Vector((0.15, s * 0.95, -0.25)), 0.0, 0),
        'flex': (Vector((0.0, s * 0.6, 0.9)), 0.0, 0),
        'flex2': (Vector((0.0, s * 0.45, 1.0)), 0.0, 0),
        'chest': (Vector((0.6, s * 0.4, 0.2)), 0.0, 0),
        'chest2': (Vector((0.6, s * 0.35, 0.28)), 0.0, 0),
        'sleep': (Vector((-0.1, s * 0.5, -0.2)), 0.0, 0),
        'squish': (Vector((0.0, s * 0.95, 0.2)), 0.0, 0),
    }
    d, bend, hr = P[name]
    return (SH[side] + d, bend, hr, False)


for nm, side in (('aL', -1), ('aR', 1)):
    w = wing_mesh(side)
    R.parts.remove(w)
    wa = WingArm(R, side, SH[side], w, curl=0.0)
    R.arms[nm] = wa
    wa.pose(*arm('rest', side)[:3])

R.finish_parts()
shadow = shadow_blob(1.15)


def h_hello(R, f0):
    R.set_key(f0 + 26, 'smooth', neck=0, headp=0)
    R.set_key(f0 + 36, 'inout', neck=34, headp=20)
    R.set_key(f0 + 46, 'smooth', neck=34, headp=20)
    R.set_key(f0 + 56, 'inout', neck=0, headp=0)


def h_sleep(R, f0):
    R.set_key(f0 + 20, 'out', neck=-14, headp=-20)
    R.set_key(f0 + 40, 'inout', neck=0, headp=0)
    R.set_key(f0 + 52, 'inout', neck=24, headp=18)
    R.set_key(f0 + 55, 'back', neck=-4, headp=-6)
    R.set_key(f0 + 62, 'smooth', neck=4, headp=4)
    R.set_key(f0 + 74, 'inout', neck=58, headp=46, tail=-10)
    R.set_key(f0 + 100, 'smooth', neck=58, headp=46, tail=-10)
    R.set_key(f0 + 105, 'out', neck=-12, headp=-14, tail=6)
    R.set_key(f0 + 114, 'inout', neck=0, headp=0, tail=0)


def h_think(R, f0):
    R.set_key(f0 + 9, 'out', headr=-18, neck=-6)
    R.set_key(f0 + 38, 'inout', headr=14, neck=-8)
    R.set_key(f0 + 52, 'out', headr=0, neck=-14, headp=-12)
    R.set_key(f0 + 64, 'inout', neck=0, headp=0)


def h_ask(R, f0):
    R.set_key(f0 + 9, 'out', neck=18, headr=-12)
    R.set_key(f0 + 18, 'inout', neck=24)
    R.set_key(f0 + 26, 'inout', neck=16)
    R.set_key(f0 + 34, 'inout', neck=24)
    R.set_key(f0 + 58, 'inout', neck=0, headr=0)


def h_cheer(R, f0):
    R.set_key(f0 + 13, 'out', neck=-16, headp=-18, tail=-12)
    R.set_key(f0 + 40, 'smooth', neck=-16, headp=-18, tail=-12)
    R.set_key(f0 + 64, 'inout', neck=0, headp=0, tail=0)


def h_tap(R, f0):
    R.set_key(f0 + 2, 'hit', neck=-10, headr=16, tail=10)
    R.set_key(f0 + 8, 'flow', headr=-12, tail=-8)
    R.set_key(f0 + 14, 'flow', headr=8, tail=5)
    R.set_key(f0 + 20, 'flow', headr=-4, tail=-2)
    R.set_key(f0 + 28, 'smooth', neck=0, headr=0, tail=0)


def h_pushups(R, f0):
    f = f0 + 16
    for i in range(3):
        R.set_key(f + 9, 'inout', neck=16, headp=8)
        R.set_key(f + 18, 'out', neck=-6, headp=-4)
        f += 20
    R.set_key(f + 6, 'inout', neck=0, headp=0)


R.cfg = dict(top=1.95, face=1.2, hw=0.9, arm=arm, hop=0.8,
             hooks={'hello': h_hello, 'sleep': h_sleep, 'think': h_think, 'ask': h_ask,
                    'cheer': h_cheer, 'tap': h_tap, 'pushups': h_pushups})
moves.lay_out(R)
R.bake(shadow)
run(R, 'm08')
