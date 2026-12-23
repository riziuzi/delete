"""The eight onboarding moments, written once for every mascot.

Each move starts and ends on the rest pose. A mascot passes a cfg dict:
  top      z of the head top (FX go above it)
  face     z of the eyes
  hw       half width of the body
  arm(name, side) -> (hand, bend, hrot) or None when the mascot has no arms
  hooks    optional {move: fn(R, f0)} to add the mascot's own touches
  hop      jump height scale (1.0 default)
"""
import math
from mathutils import Vector

ORDER = ['idle', 'hello', 'sleep', 'think', 'pushups', 'ask', 'cheer', 'tap']
LENGTH = {'idle': 96, 'hello': 78, 'sleep': 126, 'think': 80, 'pushups': 104,
          'ask': 70, 'cheer': 80, 'tap': 40}
GAP = 12


def arms(R, pose_l, pose_r=None):
    """Arm channels for named poses; {} if the mascot has no arms."""
    arm = R.cfg.get('arm')
    if arm is None or not R.arms:
        return {}
    pose_r = pose_r or pose_l
    out = {}
    pl = arm(pose_l, -1)
    pr = arm(pose_r, 1)
    if pl is not None:
        out['aL'] = pl
    if pr is not None:
        out['aR'] = pr
    return out


def hook(R, name, f0):
    fn = R.cfg.get('hooks', {}).get(name)
    if fn:
        fn(R, f0)


def k(R, f, arrive='smooth', **v):
    R.set_key(f, arrive, **v)


# ------------------------------------------------------------------ idle
def idle(R, f0):
    L = LENGTH['idle']
    R.clip('idle', f0, L)
    R.rest_key(f0)
    has_lat = R.lattice is not None
    for i, f in enumerate((f0 + 24, f0 + 72)):
        v = dict(sq=0.018)
        if has_lat:
            v['bulge'] = 0.7
        v.update(arms(R, 'breathe'))
        k(R, f, 'smooth', **v)
    for f in (f0 + 48,):
        v = dict(sq=0.0)
        if has_lat:
            v['bulge'] = 0.0
        v.update(arms(R, 'rest'))
        k(R, f, 'smooth', **v)
    k(R, f0 + 24, 'flow', rz=1.4)
    k(R, f0 + 48, 'flow', rz=0.0)
    k(R, f0 + 72, 'flow', rz=-1.4)
    # blink, a glance to the side and back
    k(R, f0 + 30, 'smooth', blink=0.0)
    k(R, f0 + 32, 'in', blink=1.0)
    k(R, f0 + 33, 'smooth', blink=1.0)
    k(R, f0 + 37, 'out', blink=0.0)
    k(R, f0 + 52, 'smooth', lx=0.0, lz=0.0)
    k(R, f0 + 57, 'out', lx=-0.035, lz=0.01)
    k(R, f0 + 74, 'smooth', lx=-0.035, lz=0.01)
    k(R, f0 + 80, 'inout', lx=0.0, lz=0.0)
    hook(R, 'idle', f0)
    R.rest_key(f0 + L)


# ------------------------------------------------------------------ hello
def hello(R, f0):
    L = LENGTH['hello']
    R.clip('hello', f0, L)
    c = R.cfg
    hop = c.get('hop', 1.0)
    R.rest_key(f0)
    lat = R.lattice is not None
    by = (lambda v: {'by': v}) if lat else (lambda v: {})
    bx = (lambda v: {'bx': v}) if lat else (lambda v: {})
    k(R, f0 + 5, 'out', sq=-0.11, **by(0.12), **arms(R, 'back'))
    k(R, f0 + 11, 'out', z=0.36 * hop, sq=0.10, **by(-0.05), eyes='happy', mouth='open',
      **arms(R, 'up'))
    k(R, f0 + 16, 'smooth', z=0.44 * hop, sq=0.02)
    k(R, f0 + 22, 'in', z=0.0, sq=0.03)
    k(R, f0 + 24, 'hit', sq=-0.13, **by(0.0), **arms(R, 'rest', 'wave_a'))
    k(R, f0 + 29, 'out', sq=0.05)
    k(R, f0 + 33, 'smooth', sq=0.0, mouth='grin', blush=0.95)
    # the wave: three swings, body sways against the hand
    f = f0 + 26
    for i in range(3):
        k(R, f + 4, 'flow', **arms(R, 'rest', 'wave_b'), rz=-2.5, **bx(0.12))
        k(R, f + 8, 'flow', **arms(R, 'rest', 'wave_a'), rz=1.5, **bx(0.04))
        f += 8
    k(R, f + 2, 'smooth', rz=0.0, **bx(0.0))
    k(R, f0 + 52, 'smooth', eyes='happy')
    k(R, f0 + 54, 'smooth', eyes='open', mouth='smile')
    k(R, f0 + 64, 'smooth', **arms(R, 'rest'), blush=R.blush_rest)
    top = c['top']
    wx = c.get('wave_fx', (c['hw'] + 0.45, -0.3, top - 0.1))
    R.sparkle(f0 + 30, wx, 0.15)
    R.sparkle(f0 + 40, (wx[0] + 0.2, wx[1], wx[2] + 0.3), 0.11)
    hook(R, 'hello', f0)
    R.rest_key(f0 + L)


# ------------------------------------------------------------------ sleep
def sleep(R, f0):
    """Yawn, nod off, snore (Zzz), then wake up bright."""
    L = LENGTH['sleep']
    R.clip('sleep', f0, L)
    c = R.cfg
    lat = R.lattice is not None
    by = (lambda v: {'by': v}) if lat else (lambda v: {})
    bulge = (lambda v: {'bulge': v}) if lat else (lambda v: {})
    R.rest_key(f0)
    k(R, f0 + 8, 'smooth', sq=-0.04, eyes='open', blink=0.3)
    k(R, f0 + 20, 'out', sq=0.10, **by(-0.12), eyes='closed', mouth='yawn', **arms(R, 'stretch'),
      rz=-3)
    k(R, f0 + 30, 'smooth', sq=0.11, rz=3)
    k(R, f0 + 40, 'inout', sq=-0.03, **by(0.0), eyes='open', blink=0.55, mouth='tiny',
      **arms(R, 'rest'), rz=0)
    k(R, f0 + 52, 'inout', **by(0.28), blink=0.8, sq=-0.05, rx=-6 if not lat else 0)
    k(R, f0 + 55, 'back', **by(-0.04), blink=0.0, esz=1.12, sq=0.03, rx=0)
    k(R, f0 + 62, 'smooth', esz=1.0, blink=0.45)
    k(R, f0 + 70, 'inout', **by(0.18), blink=0.75, sq=-0.04, rx=-4 if not lat else 0)
    k(R, f0 + 72, 'smooth', eyes='closed', mouth='o', **arms(R, 'sleep'))
    k(R, f0 + 84, 'smooth', **bulge(0.9), sq=0.0, mouth='tiny')
    k(R, f0 + 96, 'smooth', **bulge(0.0), sq=-0.05, mouth='o')
    k(R, f0 + 102, 'smooth', **by(0.18))
    # wake: eyes pop, a little hop
    k(R, f0 + 104, 'out', eyes='open', blink=0.0, esz=1.18, **by(-0.08), sq=0.08, z=0.12,
      mouth='open', rx=0, **arms(R, 'up'))
    k(R, f0 + 109, 'in', z=0.0, sq=-0.06, **by(0.0))
    k(R, f0 + 113, 'out', sq=0.02, esz=1.0, mouth='grin')
    k(R, f0 + 118, 'smooth', **arms(R, 'rest'), mouth='smile')
    top = c['top']
    R.zzz(f0 + 74, (c['hw'] * 0.55, -0.2, top + 0.05), n=3, gap=9)
    R.sparkle(f0 + 104, (-c['hw'] - 0.25, -0.3, top), 0.17)
    R.sparkle(f0 + 106, (c['hw'] + 0.3, -0.3, top + 0.25), 0.13)
    hook(R, 'sleep', f0)
    R.rest_key(f0 + L)


# ------------------------------------------------------------------ think
def think(R, f0):
    L = LENGTH['think']
    R.clip('think', f0, L)
    c = R.cfg
    lat = R.lattice is not None
    bx = (lambda v: {'bx': v}) if lat else (lambda v: {})
    R.rest_key(f0)
    k(R, f0 + 9, 'out', lx=-0.04, lz=0.035, rz=5, **bx(-0.14), mouth='flat',
      **arms(R, 'rest', 'chin'))
    for i, f in enumerate(range(f0 + 16, f0 + 36, 6)):
        k(R, f, 'flow', **arms(R, 'rest', 'chin_tap' if i % 2 == 0 else 'chin'))
    k(R, f0 + 38, 'inout', lx=0.035, lz=0.04, rz=-3, **bx(0.08))
    k(R, f0 + 44, 'smooth', sq=-0.02)
    k(R, f0 + 47, 'out', sq=-0.09, esz=1.0, blink=0.0)
    k(R, f0 + 52, 'out', sq=0.09, z=0.2 * c.get('hop', 1.0), esz=1.2, lx=0.0, lz=0.0,
      mouth='open', rz=0, **bx(0.0), eyes='open', **arms(R, 'rest', 'point'))
    k(R, f0 + 58, 'in', z=0.0, sq=0.0)
    k(R, f0 + 60, 'hit', sq=-0.07)
    k(R, f0 + 64, 'out', sq=0.0, esz=1.0, mouth='grin')
    k(R, f0 + 70, 'smooth', **arms(R, 'rest'), mouth='smile')
    top = c['top']
    R.glyph(f0 + 12, '?', (c['hw'] * 0.75, -0.2, top + 0.3), 0.5, life=32, color='#8f7cf6')
    R.glyph(f0 + 51, '!', (c['hw'] * 0.75, -0.2, top + 0.32), 0.56, life=22, color='#ff9f43')
    R.burst(f0 + 51, (0, -0.1, c['face'] + 0.25), r0=c['hw'] + 0.45, r1=c['hw'] + 0.8, n=9)
    hook(R, 'think', f0)
    R.rest_key(f0 + L)


# ------------------------------------------------------------------ push-ups
def pushups(R, f0):
    L = LENGTH['pushups']
    R.clip('pushups', f0, L)
    c = R.cfg
    lat = R.lattice is not None
    by = (lambda v: {'by': v}) if lat else (lambda v: {})
    R.rest_key(f0)
    has_arms = bool(R.arms)
    k(R, f0 + 10, 'out', sq=-0.06, **by(0.25), **arms(R, 'floor'), mouth='flat', rx=0)
    top = c['top']
    nums = ['1', '2', '3']
    f = f0 + 16
    for i in range(3):
        k(R, f, 'smooth', sq=0.0, **by(0.28), **arms(R, 'floor'))
        k(R, f + 9, 'inout', sq=-0.2, **by(0.42), eyes='squeeze', mouth='effort',
          **arms(R, 'floor_bent'), z=-0.0)
        k(R, f + 18, 'out', sq=0.03, **by(0.24), eyes='open', mouth='flat', **arms(R, 'floor'))
        R.glyph(f + 17, nums[i], (0.0 + (i - 1) * 0.0, -0.4, top + 0.25), 0.52, life=16,
                color='#5aa83f')
        if i == 1:
            R.drop(f + 10, (c['hw'] * 0.55, -0.55, c['face'] + 0.3))
        f += 20
    # stand up proud and flex
    k(R, f + 4, 'out', sq=0.06, **by(-0.06), z=0.1, **arms(R, 'flex'), eyes='happy',
      mouth='grin')
    k(R, f + 9, 'in', z=0.0, sq=-0.05, **by(0.0))
    k(R, f + 13, 'out', sq=0.0)
    k(R, f + 20, 'smooth', **arms(R, 'flex2'))
    k(R, f + 26, 'smooth', eyes='open', mouth='smile', **arms(R, 'rest'))
    R.sparkle(f + 6, (-c['hw'] - 0.3, -0.3, c['face'] + 0.4), 0.15)
    R.sparkle(f + 8, (c['hw'] + 0.3, -0.3, c['face'] + 0.6), 0.12)
    hook(R, 'pushups', f0)
    R.rest_key(f0 + L)


# ------------------------------------------------------------------ ask
def ask(R, f0):
    L = LENGTH['ask']
    R.clip('ask', f0, L)
    c = R.cfg
    lat = R.lattice is not None
    by = (lambda v: {'by': v}) if lat else (lambda v: {})
    R.rest_key(f0)
    k(R, f0 + 9, 'out', **by(0.24), esz=1.22, mouth='tiny', blush=1.0, rz=6,
      **arms(R, 'chest'), lz=0.02)
    k(R, f0 + 18, 'inout', **by(0.32), rz=4)
    k(R, f0 + 26, 'inout', **by(0.22), rz=7, **arms(R, 'chest2'))
    k(R, f0 + 34, 'inout', **by(0.32), rz=4, **arms(R, 'chest'))
    k(R, f0 + 42, 'inout', **by(0.24), rz=6)
    k(R, f0 + 44, 'smooth', blink=0.0)
    k(R, f0 + 46, 'in', blink=1.0)
    k(R, f0 + 50, 'out', blink=0.0)
    k(R, f0 + 58, 'inout', **by(0.0), esz=1.0, rz=0, mouth='smile', lz=0.0,
      **arms(R, 'rest'), blush=R.blush_rest)
    R.heart(f0 + 22, (c['hw'] + 0.15, -0.3, c['top'] + 0.05), 0.17)
    R.sparkle(f0 + 12, (-c['hw'] * 0.4, -0.7, c['face'] + 0.15), 0.08, color='#ffffff')
    hook(R, 'ask', f0)
    R.rest_key(f0 + L)


# ------------------------------------------------------------------ cheer
def cheer(R, f0):
    L = LENGTH['cheer']
    R.clip('cheer', f0, L)
    c = R.cfg
    hop = c.get('hop', 1.0)
    lat = R.lattice is not None
    by = (lambda v: {'by': v}) if lat else (lambda v: {})
    R.rest_key(f0)
    k(R, f0 + 7, 'out', sq=-0.17, **by(0.1), eyes='happy', **arms(R, 'back'), rz=0)
    k(R, f0 + 13, 'out', z=0.72 * hop, sq=0.15, **by(-0.06), mouth='grin', **arms(R, 'up'))
    k(R, f0 + 19, 'smooth', z=0.86 * hop, sq=0.03)
    k(R, f0 + 26, 'in', z=0.0, sq=0.06, rz=360)
    k(R, f0 + 28, 'hit', sq=-0.17, **by(0.0))
    k(R, f0 + 33, 'out', sq=0.07, z=0.22 * hop)
    k(R, f0 + 38, 'in', z=0.0, sq=0.0)
    k(R, f0 + 40, 'hit', sq=-0.08)
    k(R, f0 + 44, 'out', sq=0.0)
    for i, f in enumerate(range(f0 + 46, f0 + 62, 5)):
        k(R, f, 'flow', **arms(R, 'up2' if i % 2 == 0 else 'up'))
    k(R, f0 + 64, 'smooth', eyes='open', mouth='smile', **arms(R, 'rest'))
    k(R, f0 + 72, 'smooth', rz=360)
    top = c['top']
    R.confetti(f0 + 17, (0, -0.2, top + 0.5 * hop), n=36, life=44)
    R.sparkle(f0 + 18, (-c['hw'] - 0.35, -0.3, top + 0.2), 0.17)
    R.sparkle(f0 + 21, (c['hw'] + 0.4, -0.3, top + 0.45), 0.14)
    hook(R, 'cheer', f0)
    R.rest_key(f0 + L, rz=360)


# ------------------------------------------------------------------ tap
def tap(R, f0):
    L = LENGTH['tap']
    R.clip('tap', f0, L)
    c = R.cfg
    lat = R.lattice is not None
    bx = (lambda v: {'bx': v}) if lat else (lambda v: {})
    R.rest_key(f0)
    k(R, f0 + 2, 'hit', sq=-0.22, **bx(0.1), eyes='squeeze', mouth='o', **arms(R, 'squish'))
    k(R, f0 + 7, 'out', sq=0.13, z=0.06, eyes='happy', mouth='grin', **bx(-0.06),
      **arms(R, 'up'))
    k(R, f0 + 12, 'flow', sq=-0.07, z=0.0, rz=-4, **bx(0.04))
    k(R, f0 + 17, 'flow', sq=0.035, rz=3, **bx(-0.02), **arms(R, 'rest'))
    k(R, f0 + 22, 'flow', sq=-0.012, rz=-1.5, **bx(0.0))
    k(R, f0 + 28, 'smooth', sq=0.0, rz=0, eyes='open', mouth='smile')
    R.sparkle(f0 + 3, (-c['hw'] - 0.2, -0.35, c['face'] + 0.35), 0.11)
    R.sparkle(f0 + 4, (c['hw'] + 0.25, -0.35, c['face'] + 0.55), 0.09)
    hook(R, 'tap', f0)
    R.rest_key(f0 + L)


MOVES = {'idle': idle, 'hello': hello, 'sleep': sleep, 'think': think, 'pushups': pushups,
         'ask': ask, 'cheer': cheer, 'tap': tap}


def lay_out(R, only=None):
    """Place all moments on the timeline, one after another."""
    f = 0
    for name in ORDER:
        if only and name not in only:
            continue
        MOVES[name](R, f)
        f += LENGTH[name] + GAP
    return f


def default_arm(shoulder, front, top, mouth_z, reach=0.5):
    """Arm poses from a few body measurements (squash space)."""
    sx, sy, sz = shoulder

    def arm(name, side):
        s = side
        P = {
            'rest': ((s * (sx + 0.2), sy - 0.06, sz - reach * 0.55), 0.18, 0),
            'breathe': ((s * (sx + 0.23), sy - 0.06, sz - reach * 0.5), 0.2, 0),
            'back': ((s * (sx + 0.22), sy + 0.28, sz - reach * 0.45), 0.08, 0),
            'up': ((s * (sx + 0.42), sy - 0.12, sz + reach * 1.15), 0.12, 10),
            'up2': ((s * (sx + 0.34), sy - 0.12, sz + reach * 1.3), 0.18, -10),
            'wave_a': ((s * (sx + 0.2), sy - 0.22, sz + reach * 1.05), 0.45, -15),
            'wave_b': ((s * (sx + 0.48), sy - 0.22, sz + reach * 0.92), 0.25, 25),
            'stretch': ((s * 0.28, sy - 0.02, top + 0.18), 0.04, 0),
            'chin': ((s * 0.16, -front - 0.1, mouth_z - 0.1), 0.75, 0),
            'chin_tap': ((s * 0.17, -front - 0.12, mouth_z - 0.05), 0.8, 0),
            'point': ((s * (sx + 0.12), sy - 0.25, top + 0.2), 0.0, 0),
            'floor': ((s * (sx - 0.24), -front - 0.22, 0.05), 0.1, 0),
            'floor_bent': ((s * (sx - 0.24), -front - 0.22, 0.05), 0.8, 0),
            'flex': ((s * (sx + 0.12), sy - 0.2, sz + reach * 0.9), 1.15, 0),
            'flex2': ((s * (sx + 0.16), sy - 0.2, sz + reach * 0.98), 1.25, 0),
            'chest': ((s * 0.11, -front - 0.1, sz - 0.1), 0.55, 0),
            'chest2': ((s * 0.13, -front - 0.12, sz - 0.06), 0.6, 0),
            'sleep': ((s * (sx + 0.12), sy - 0.06, sz - reach * 0.62), 0.12, 0),
            'squish': ((s * (sx + 0.34), sy - 0.06, sz - reach * 0.25), 0.3, 0),
        }
        p = P[name]
        return (Vector(p[0]), p[1], p[2], name.startswith('floor'))

    return arm
