"""Round 2: deeper versions of the liked concepts (lanterns, sundial, dandelion pods, kasumi strata, ink stalk,
firefly ring) plus two new ones (incense sticks, constellations). Still mockups, Figma-importable SVG.

    python make_round2.py <test-home renders dir> <out dir>
"""
import base64
import io
import math
import random
import sys
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).parent))
from make_schedule_concepts import (AMBER, BLOCKS, BLUE, DARK, FONT, H, MINT, MOON, NOW, W, bottom, header, hm,
                                    node, pill_text, polyline, t)

WARM = "#FFE6B0"
INK = "#173A30"

DEFS = ('<filter id="glow" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="3.2" result="b"/>'
        '<feMerge><feMergeNode in="b"/><feMergeNode in="SourceGraphic"/></feMerge></filter>'
        '<filter id="soft" x="-60%" y="-60%" width="220%" height="220%"><feGaussianBlur stdDeviation="7"/></filter>'
        '<filter id="soft2" x="-60%" y="-60%" width="220%" height="220%"><feGaussianBlur stdDeviation="2.4"/></filter>'
        '<filter id="blur1" x="-20%" y="-50%" width="140%" height="200%"><feGaussianBlur stdDeviation="1.4"/></filter>'
        '<filter id="haze" x="-60%" y="-60%" width="220%" height="220%"><feGaussianBlur stdDeviation="14"/></filter>')


# ---------------- bases ----------------

def clean_img(path):
    im = Image.open(path).convert("RGB").resize((W, H))
    px = im.load()
    bg = Image.new("RGB", (W, H))
    mask = Image.new("L", (W, H))
    for y in range(H):
        cs = sorted(px[x, y] for x in range(6))
        c = cs[3]
        a = 0 if y < 92 else (y - 92) / 12 if y < 104 else 1 if y < 650 else 1 - (y - 650) / 18 if y < 668 else 0
        for x in range(W):
            bg.putpixel((x, y), c)
            mask.putpixel((x, y), int(a * 255))
    return Image.composite(im, bg, mask)


def tint(img, top, top_a, bot, bot_a):
    over = Image.new("RGB", (W, H))
    mask = Image.new("L", (W, H))
    for y in range(H):
        f = y / H
        c = tuple(int(top[i] + (bot[i] - top[i]) * f) for i in range(3))
        a = top_a + (bot_a - top_a) * f
        for x in range(W):
            over.putpixel((x, y), c)
            mask.putpixel((x, y), int(a * 255))
    return Image.composite(over, img, mask)


def night(img):
    return tint(img, (0x1F, 0x4A, 0x52), .72, (0x0E, 0x26, 0x2E), .5)


def url(img):
    buf = io.BytesIO()
    img.save(buf, "JPEG", quality=88)
    return "data:image/jpeg;base64," + base64.b64encode(buf.getvalue()).decode()


def phone(base, body, title, defs=""):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="{W}" height="{H}" '
            f'viewBox="0 0 {W} {H}"><title>{title}</title><defs>{DEFS}{defs}</defs>'
            f'<image href="{base}" x="0" y="0" width="{W}" height="{H}"/>{header()}{body}</svg>')


def stars(rng, n=26, ymax=470):
    s = ""
    for _ in range(n):
        x, y, r = rng.uniform(8, 392), rng.uniform(60, ymax), rng.uniform(.5, 1.4)
        s += f'<circle cx="{x:.1f}" cy="{y:.1f}" r="{r:.2f}" fill="#fff" fill-opacity="{rng.uniform(.35, .85):.2f}"/>'
    return s


def sessions(b):
    return max(1, round((b["e"] - b["s"]) / 30))


def focus_bottom(left="10:00", line="Polity · session 3 of 5"):
    return (t(200, 742, left, 46, 700, "#fff", 1, "middle") + t(200, 768, line, 13, 500, "#fff", .85, "middle")
            + '<rect x="110" y="790" width="180" height="46" rx="23" fill="#fff" fill-opacity=".18"/>'
            + t(200, 819, "Give up", 15, 700, "#fff", 1, "middle"))


# ================= LANTERNS =================

P0, P1, P2 = (-8, 154), (200, 92), (408, 148)


def branch_pt(u):
    x = (1 - u) ** 2 * P0[0] + 2 * u * (1 - u) * P1[0] + u * u * P2[0]
    y = (1 - u) ** 2 * P0[1] + 2 * u * (1 - u) * P1[1] + u * u * P2[1]
    return x, y


def u_of(m):
    return .04 + (min(m, 1440) - 360) / 1080 * .92


def leaf(x, y, ang, L, wmax, col, op):
    a = math.radians(ang)
    dx, dy = math.cos(a), math.sin(a)
    px, py = -dy, dx
    tipx, tipy = x + dx * L, y + dy * L
    c1 = (x + dx * L * .35 + px * wmax, y + dy * L * .35 + py * wmax)
    c2 = (x + dx * L * .35 - px * wmax, y + dy * L * .35 - py * wmax)
    return (f'<path d="M{x:.1f} {y:.1f} Q{c1[0]:.1f} {c1[1]:.1f} {tipx:.1f} {tipy:.1f} Q{c2[0]:.1f} {c2[1]:.1f} {x:.1f} {y:.1f} Z" '
            f'fill="{col}" fill-opacity="{op}"/>')


def branch(labels=True, nightmode=False):
    d = f"M{P0[0]} {P0[1]} Q{P1[0]} {P1[1]} {P2[0]} {P2[1]}"
    s = (f'<path d="{d}" fill="none" stroke="#0E3A2E" stroke-opacity=".18" stroke-width="5" transform="translate(0 2)"/>'
         f'<path d="{d}" fill="none" stroke="#EFFFF6" stroke-opacity="{.5 if nightmode else .62}" stroke-width="3.4" stroke-linecap="round"/>')
    for h in range(6, 25, 2):  # bamboo nodes
        x, y = branch_pt(u_of(h * 60))
        s += f'<ellipse cx="{x:.1f}" cy="{y:.1f}" rx="1.6" ry="3.4" fill="#EFFFF6" fill-opacity=".8"/>'
    lc = "#DFF5E8"
    for (x, y, a, L) in ((14, 148, 160, 26), (16, 150, 195, 22), (22, 147, 215, 18),
                         (384, 144, 20, 26), (386, 146, -15, 22), (380, 143, -40, 18),
                         (226, 94, -70, 16), (232, 94, -40, 14)):
        s += leaf(x, y, a, L, 3.6, lc, .45)
    if labels:
        for m, lab in ((360, "6am"), (720, "noon"), (1080, "6pm"), (1440, "12")):
            x, y = branch_pt(u_of(m))
            s += t(min(max(x, 16), 384), y + 16, lab, 9.5, 500, "#fff", .5, "middle")
    return s


def lantern(uid, cx, top, w, h, col, n, frac, state, glyph):
    """Paper lantern: n rib bands = n 30-minute sessions; lit from the bottom as they finish."""
    cy, rx, ry = top + h / 2, w / 2, h / 2
    lit = state == "now"
    dark = state == "missed"
    s = (f'<radialGradient id="lg{uid}" cx=".5" cy=".55" r=".6">'
         f'<stop offset="0" stop-color="{"#FFF8E2" if lit else "#FFFFFF"}" stop-opacity="{.98 if lit else .55 if state == "next" else .4}"/>'
         f'<stop offset=".75" stop-color="{col}" stop-opacity="{.85 if lit else .4}"/>'
         f'<stop offset="1" stop-color="{col}" stop-opacity="{.7 if lit else .3}"/></radialGradient>'
         f'<clipPath id="lc{uid}"><ellipse cx="{cx:.1f}" cy="{cy:.1f}" rx="{rx:.1f}" ry="{ry:.1f}"/></clipPath>')
    if lit:
        s += (f'<linearGradient id="cone{uid}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{WARM}" stop-opacity=".34"/>'
              f'<stop offset="1" stop-color="{WARM}" stop-opacity="0"/></linearGradient>'
              f'<path d="M{cx - rx * .5:.1f} {top + h:.1f} L{cx - rx * 2.6:.1f} {top + h + 120:.1f} L{cx + rx * 2.6:.1f} {top + h + 120:.1f} '
              f'L{cx + rx * .5:.1f} {top + h:.1f} Z" fill="url(#cone{uid})" filter="url(#soft2)"/>'
              f'<circle cx="{cx:.1f}" cy="{cy:.1f}" r="{h * .95:.1f}" fill="{WARM}" fill-opacity=".38" filter="url(#soft)"/>')
    elif state == "next":
        s += f'<circle cx="{cx:.1f}" cy="{cy:.1f}" r="{h * .7:.1f}" fill="{col}" fill-opacity=".2" filter="url(#soft)"/>'
    cap = "#3A2B22"
    s += f'<rect x="{cx - rx * .55:.1f}" y="{top - 4:.1f}" width="{rx * 1.1:.1f}" height="5" rx="2" fill="{cap}" fill-opacity=".75"/>'
    if dark:
        s += f'<ellipse cx="{cx:.1f}" cy="{cy:.1f}" rx="{rx:.1f}" ry="{ry:.1f}" fill="#123329" fill-opacity=".45" stroke="#fff" stroke-opacity=".25"/>'
    else:
        s += f'<ellipse cx="{cx:.1f}" cy="{cy:.1f}" rx="{rx:.1f}" ry="{ry:.1f}" fill="url(#lg{uid})"/>'
    if lit and frac > 0:
        y0 = top + h * (1 - frac / n)
        s += (f'<rect x="{cx - rx:.1f}" y="{y0:.1f}" width="{w:.1f}" height="{top + h - y0:.1f}" fill="#FFF1C9" fill-opacity=".7" '
              f'clip-path="url(#lc{uid})"/>')
    # ribs: strong at session boundaries, faint in between (paper texture)
    for i in range(1, n * 3):
        y = top + h * i / (n * 3)
        k = 1 - ((y - cy) / ry) ** 2
        if k <= 0:
            continue
        hw = rx * math.sqrt(k)
        strong = i % 3 == 0
        s += (f'<path d="M{cx - hw:.1f} {y:.1f} Q{cx:.1f} {y + 2.6:.1f} {cx + hw:.1f} {y:.1f}" fill="none" stroke="{INK}" '
              f'stroke-opacity="{(.42 if strong else .13) * (.6 if dark else 1):.2f}" stroke-width="{1.1 if strong else .6}"/>')
    s += t(cx, cy + h * .12, glyph, min(15, h * .34), 700, "#7A3B12" if lit else INK, .75 if lit else .5, "middle")
    s += (f'<rect x="{cx - rx * .45:.1f}" y="{top + h - 1:.1f}" width="{rx * .9:.1f}" height="4" rx="2" fill="{cap}" fill-opacity=".75"/>'
          f'<line x1="{cx:.1f}" y1="{top + h + 3:.1f}" x2="{cx:.1f}" y2="{top + h + 13:.1f}" stroke="{col}" stroke-opacity=".9" stroke-width="2.2" stroke-linecap="round"/>'
          f'<line x1="{cx - 2:.1f}" y1="{top + h + 11:.1f}" x2="{cx - 3:.1f}" y2="{top + h + 16:.1f}" stroke="{col}" stroke-opacity=".7"/>'
          f'<line x1="{cx + 2:.1f}" y1="{top + h + 11:.1f}" x2="{cx + 3:.1f}" y2="{top + h + 16:.1f}" stroke="{col}" stroke-opacity=".7"/>')
    return s


def sky_lantern(x, y, sz, op):
    """A finished block, released: a small paper sky lantern drifting up."""
    return (f'<circle cx="{x:.1f}" cy="{y:.1f}" r="{sz * 1.6:.1f}" fill="{WARM}" fill-opacity="{.3 * op:.2f}" filter="url(#soft2)"/>'
            f'<path d="M{x - sz * .55:.1f} {y - sz:.1f} L{x + sz * .55:.1f} {y - sz:.1f} Q{x + sz * .9:.1f} {y + sz * .2:.1f} {x + sz * .6:.1f} {y + sz:.1f} '
            f'L{x - sz * .6:.1f} {y + sz:.1f} Q{x - sz * .9:.1f} {y + sz * .2:.1f} {x - sz * .55:.1f} {y - sz:.1f} Z" '
            f'fill="#FFE9BF" fill-opacity="{.85 * op:.2f}"/>'
            f'<rect x="{x - sz * .45:.1f}" y="{y + sz * .55:.1f}" width="{sz * .9:.1f}" height="{sz * .45:.1f}" fill="#FFB25E" fill-opacity="{.75 * op:.2f}"/>')


def lanterns(now=NOW, nightmode=False, released_spots=None):
    s = branch(nightmode=nightmode)
    uid = 0
    for i, b in enumerate(BLOCKS):
        n = sessions(b)
        done = b["e"] <= now
        cur = b["s"] <= now < b["e"]
        if done:
            continue
        x, by = branch_pt(u_of(b["s"]))
        x += -9 if b.get("nap") else 9 if b["s"] == 900 else 0
        if b.get("sleep"):
            w = h = 26
            n = 1
        elif b.get("nap"):
            w = h = 17
        else:
            w, h = 26, 20 + n * 7
        top = 330 if cur else 330 - 150 * (1 - math.exp(-(b["s"] - now) / 230))
        state = "now" if cur else "next" if b is next((c for c in BLOCKS if c["s"] > now), None) else "later"
        frac = (now - b["s"]) / 30 if cur else 0
        s += (f'<line x1="{x:.1f}" y1="{by:.1f}" x2="{x:.1f}" y2="{top - 4:.1f}" stroke="#fff" '
              f'stroke-opacity="{.55 if cur else .35}" stroke-width=".9"/>')
        s += lantern(uid, x, top, w, h, b["col"], n, frac, state, b["g"])
        uid += 1
    for (x, y, sz, op) in (released_spots or []):
        s += sky_lantern(x, y, sz, op)
    return s


def lantern_states():
    rows = [("later", "Later", "unlit paper,\nhangs high"), ("next", "Coming up", "lowers, a\nfaint glow"),
            ("now", "Now · 2 of 5", "lit; each band\n= 30 min done"), ("missed", "Missed", "stays dark")]
    s = (f'<rect width="{W}" height="{H}" fill="url(#bgsheet)"/>'
         + t(24, 96, "The lantern, up close", 22, 700) + t(24, 120, "One lantern per block. One paper band per 30-minute session.", 12.5, 400, "#fff", .85))
    for i, (st, name, sub) in enumerate(rows):
        x = 62 + i * 92
        top = 190 if st != "now" else 200
        s += f'<line x1="{x}" y1="140" x2="{x}" y2="{top - 4}" stroke="#fff" stroke-opacity=".4"/>'
        s += lantern(100 + i, x, top, 40, 92, BLUE, 5, 2.6 if st == "now" else 0, st, "§")
        s += t(x, 340, name, 12.5, 700, "#fff", 1, "middle")
        for j, line in enumerate(sub.split("\n")):
            s += t(x, 358 + j * 15, line, 11, 400, "#fff", .75, "middle")
    s += f'<line x1="24" y1="420" x2="376" y2="420" stroke="#fff" stroke-opacity=".2"/>'
    s += t(24, 452, "Done → released", 15, 700)
    s += t(24, 472, "A finished block lets go of the branch and drifts up as a", 12, 400, "#fff", .85)
    s += t(24, 488, "sky lantern. By night the sky holds everything you did today.", 12, 400, "#fff", .85)
    for i, (x, y, sz) in enumerate(((90, 560, 16), (170, 530, 12), (240, 552, 14), (310, 520, 10))):
        s += sky_lantern(x, y, sz, 1 - i * .15)
    s += f'<line x1="24" y1="610" x2="376" y2="610" stroke="#fff" stroke-opacity=".2"/>'
    s += t(24, 642, "Sizes and kinds", 15, 700)
    s += lantern(120, 70, 670, 26, 48, AMBER, 4, 0, "later", "∑") + t(70, 760, "2 h focus", 11, 500, "#fff", .8, "middle")
    s += lantern(121, 160, 670, 26, 34, MINT, 2, 0, "later", "↻") + t(160, 760, "1 h focus", 11, 500, "#fff", .8, "middle")
    s += lantern(122, 245, 676, 17, 17, MOON, 1, 0, "later", "☾") + t(245, 760, "Nap", 11, 500, "#fff", .8, "middle")
    s += lantern(123, 325, 672, 26, 26, MOON, 1, 0, "next", "☾") + t(325, 760, "Sleep", 11, 500, "#fff", .8, "middle")
    return s


# ================= SUNDIAL =================

def sun_pt(m):
    th = math.pi * (1 - (m - 360) / 960)
    return 200 + 195 * math.cos(th), 600 - 440 * math.sin(th), math.sin(th)


def sundial(now, light, rng):
    sx, sy, elev = sun_pt(now)
    ix, iy = 200, 505
    s = ""
    # path: a fine bead track, blocks as thin lit stretches
    pts = [sun_pt(360 + i * 6)[:2] for i in range(161)]
    s += polyline(pts, "#fff", 1.6, .26, 'stroke-dasharray="0.1 5"')
    for b in BLOCKS:
        if b.get("sleep"):
            continue
        a, e = max(b["s"], 360), min(b["e"], 1320)
        seg = [sun_pt(a + (e - a) * i / 30)[:2] for i in range(31)]
        done = b["e"] <= now
        s += polyline(seg, b["col"], 3, .3 if done else .85, '' if done else 'filter="url(#glow)"')
        x, y, _ = sun_pt(a)
        s += node(x, y, b, 6, .45 if done else .9)
    # light: a wide haze, then crepuscular rays toward the island
    dx, dy = ix - sx, iy - sy
    dist = math.hypot(dx, dy)
    ang = math.atan2(dy, dx)
    L = dist + 170
    rays = f'<linearGradient id="ray" gradientUnits="userSpaceOnUse" x1="{sx:.1f}" y1="{sy:.1f}" x2="{sx + math.cos(ang) * L:.1f}" y2="{sy + math.sin(ang) * L:.1f}">' \
           f'<stop offset="0" stop-color="{light}" stop-opacity=".55"/><stop offset=".55" stop-color="{light}" stop-opacity=".16"/>' \
           f'<stop offset="1" stop-color="{light}" stop-opacity="0"/></linearGradient>'
    beams = ""
    for k, (off, wend, op) in enumerate(((0, 150, .5), (-9, 40, .7), (-4, 26, .9), (3, 34, .8), (8, 22, .6), (13, 30, .45), (-15, 24, .4))):
        a = ang + math.radians(off)
        ex, ey = sx + math.cos(a) * L, sy + math.sin(a) * L
        px, py = -math.sin(a), math.cos(a)
        w0 = 4 if k else 30
        beams += (f'<path d="M{sx + px * w0:.1f} {sy + py * w0:.1f} L{ex + px * wend:.1f} {ey + py * wend:.1f} '
                  f'L{ex - px * wend:.1f} {ey - py * wend:.1f} L{sx - px * w0:.1f} {sy - py * w0:.1f} Z" fill="url(#ray)" fill-opacity="{op}"/>')
    s += rays + f'<g filter="url(#soft2)" style="mix-blend-mode:screen">{beams}</g>'
    for _ in range(34):  # dust in the light
        f = rng.uniform(.25, .95)
        o = rng.uniform(-.09, .09)
        a = ang + o
        x, y = sx + math.cos(a) * dist * f * 1.1, sy + math.sin(a) * dist * f * 1.1
        s += f'<circle cx="{x:.1f}" cy="{y:.1f}" r="{rng.uniform(.5, 1.5):.2f}" fill="#fff" fill-opacity="{rng.uniform(.3, .85):.2f}"/>'
    # the sun: bloom, corona, core, faint lens ghosts
    s += (f'<circle cx="{sx:.1f}" cy="{sy:.1f}" r="80" fill="{light}" fill-opacity=".22" filter="url(#haze)"/>'
          f'<circle cx="{sx:.1f}" cy="{sy:.1f}" r="30" fill="{light}" fill-opacity=".5" filter="url(#soft)"/>'
          f'<circle cx="{sx:.1f}" cy="{sy:.1f}" r="11" fill="#FFFDF3"/>')
    for f, r in ((.55, 5), (.8, 9), (1.25, 4)):
        gx, gy = sx + (200 - sx) * 2 * f, sy + (430 - sy) * 2 * f
        if 20 < gx < 380 and 60 < gy < 680:
            s += f'<circle cx="{gx:.1f}" cy="{gy:.1f}" r="{r}" fill="#fff" fill-opacity=".09" stroke="#fff" stroke-opacity=".12"/>'
    # the island takes the light: pool on the turf, rim light on the sun-facing side
    side = -1 if sx < 165 else 1 if sx > 235 else 0
    s += f'<ellipse cx="{200 + side * 22}" cy="516" rx="88" ry="11" fill="{light}" fill-opacity=".32" filter="url(#soft2)"/>'
    if side == -1:
        rim = "M94 523 Q108 598 198 630"
    elif side == 1:
        rim = "M306 523 Q292 598 202 630"
    else:
        rim = "M96 516 Q200 494 304 516"
    s += f'<path d="{rim}" fill="none" stroke="{light}" stroke-opacity=".75" stroke-width="3" stroke-linecap="round" filter="url(#soft2)"/>'
    # sundial on the turf: block marks on the front rim, the sprout's shadow is the hand
    cx, cy, rx, ry = 200, 521, 116, 19

    def rim_pt(m):
        ph = math.radians((min(max(m, 360), 1320) - 360) / 960 * 180)
        return cx + rx * math.cos(ph), cy + ry * math.sin(ph)

    for h in range(6, 23, 2):
        x, y = rim_pt(h * 60)
        s += f'<circle cx="{x:.1f}" cy="{y:.1f}" r="1.2" fill="#fff" fill-opacity=".55"/>'
    for b in BLOCKS:
        if b.get("sleep"):
            continue
        seg = [rim_pt(b["s"] + (b["e"] - b["s"]) * i / 12) for i in range(13)]
        done = b["e"] <= now
        s += polyline(seg, b["col"], 3.2, .4 if done else .95)
    tx, ty = rim_pt(now)
    bx, by = 200, 509
    px, py = -(ty - by), (tx - bx)
    n = math.hypot(px, py) or 1
    px, py = px / n * 2.6, py / n * 2.6
    s += (f'<path d="M{bx + px:.1f} {by + py:.1f} L{tx:.1f} {ty:.1f} L{bx - px:.1f} {by - py:.1f} Z" fill="#0B2A20" '
          f'fill-opacity=".5" filter="url(#soft2)"/>'
          f'<circle cx="{tx:.1f}" cy="{ty:.1f}" r="4" fill="#fff" filter="url(#glow)"/>')
    return s + bottom(pill_text(now))


# ================= DANDELION PODS =================

def seed(x, y, ang, L, col, op):
    a = math.radians(ang)
    tx, ty = x + math.cos(a) * L, y + math.sin(a) * L
    s = f'<line x1="{x:.1f}" y1="{y:.1f}" x2="{tx:.1f}" y2="{ty:.1f}" stroke="#fff" stroke-opacity="{.55 * op:.2f}" stroke-width=".7"/>'
    for k in (-50, -25, 0, 25, 50):
        b = a + math.radians(k)
        s += (f'<line x1="{tx:.1f}" y1="{ty:.1f}" x2="{tx + math.cos(b) * 5.5:.1f}" y2="{ty + math.sin(b) * 5.5:.1f}" '
              f'stroke="{col}" stroke-opacity="{.9 * op:.2f}" stroke-width=".7"/>')
    return s


def dandelions(now, rng):
    spots = [(70, 470), (200, 396), (296, 330), (248, 248), (320, 176), (214, 122)]
    trail = "M70 470 C 120 520, 170 470, 200 396 S 310 360, 296 330 S 220 290, 248 248 S 330 214, 320 176 S 230 146, 214 122"
    s = f'<path d="{trail}" fill="none" stroke="#fff" stroke-opacity=".16" stroke-width="1.4" stroke-dasharray="0.1 6" stroke-linecap="round"/>'
    for b, (x, y) in zip(BLOCKS, spots):
        if b.get("sleep"):
            s += (f'<circle cx="{x}" cy="{y}" r="11" fill="{b["col"]}" fill-opacity=".12" stroke="{b["col"]}" stroke-opacity=".6"/>'
                  + t(x, y + 5, "☾", 13, 700, b["col"], .9, "middle"))
            continue
        n = sessions(b)
        done = b["e"] <= now
        cur = b["s"] <= now < b["e"]
        done_n = n if done else int((now - b["s"]) // 30) if cur else 0
        R = 14 + 3.4 * n + (6 if cur else 0)
        op = .45 if done else 1 if cur else .75
        if cur:
            s += f'<circle cx="{x}" cy="{y}" r="{R + 14}" fill="{b["col"]}" fill-opacity=".3" filter="url(#soft)"/>'
        per = 9
        for i in range(n):
            a0 = -90 + i * 360 / n
            for j in range(per):
                ang = a0 + (j + .5) * 360 / n / per
                if i < done_n:  # blown: these seeds are drifting away up-left
                    if done and j % 3:
                        continue
                    d = rng.uniform(R * 1.4, R * 4.2)
                    dxy = math.radians(rng.uniform(190, 250))
                    sx, sy = x + math.cos(dxy) * d, y + math.sin(dxy) * d
                    s += seed(sx, sy, ang + rng.uniform(-30, 30), R * .55, b["col"], .55 * op)
                else:
                    s += seed(x, y, ang, R, b["col"], op)
        s += f'<circle cx="{x}" cy="{y}" r="3.2" fill="{b["col"]}" fill-opacity="{op}"/>'
        s += node(x + R * .8, y + R * .8, b, 6.5, op)
    return s + bottom(pill_text(now))


# ================= KASUMI STRATA =================

def kasumi(now=NOW):
    k, base = .42, 478

    def y_of(m):
        return base - (m - now) * k

    s = ""
    for i, b in enumerate(BLOCKS):
        y_top, y_bot = y_of(min(b["e"], now + 900)), y_of(b["s"])
        done = b["e"] <= now
        cur = b["s"] <= now < b["e"]
        hh = max(14, y_bot - y_top)
        if y_top < 70:
            y_top, hh = 70, max(26, y_bot - 70)
        if cur:
            x0, w = -30, W + 60
        elif i % 2:
            x0, w = 96, 330
        else:
            x0, w = -26, 320
        op = .1 if done else .34 if cur else .16 if b.get("sleep") else .24
        bumps = ""
        nb = max(2, int(w / 120))
        for j in range(nb):
            bx = x0 + w * (j + .7) / (nb + .4)
            r = min(hh * .8, 24) * (1 if j % 2 else .8)
            bumps += f'<circle cx="{bx:.1f}" cy="{y_top + r * .35:.1f}" r="{r:.1f}" fill="{b["col"]}"/>'
            if j % 2 == 0:
                bumps += f'<circle cx="{bx + 18:.1f}" cy="{y_top + hh - r * .2:.1f}" r="{r * .7:.1f}" fill="{b["col"]}"/>'
        s += (f'<g opacity="{op:.2f}" filter="url(#blur1)"><rect x="{x0:.1f}" y="{y_top:.1f}" width="{w:.1f}" height="{hh:.1f}" rx="{min(hh / 2, 20):.1f}" '
              f'fill="{b["col"]}"/>{bumps}</g>'
              f'<line x1="{x0 + 22:.1f}" y1="{y_top + 1.5:.1f}" x2="{x0 + w - 22:.1f}" y2="{y_top + 1.5:.1f}" stroke="#FFF7DA" '
              f'stroke-opacity="{.15 if done else .45}" stroke-width="1"/>')
        lx = 26 if (cur or i % 2 == 0) else 300
        ly = y_top + min(hh, 40) / 2 + 2
        s += node(lx, ly, b, 8, .45 if done else .95) + t(lx + 14, ly + 3.5, hm(b["s"]), 10, 600, "#fff", .45 if done else .85)
    s += (f'<line x1="318" y1="{base}" x2="384" y2="{base}" stroke="#fff" stroke-opacity=".5" stroke-dasharray="1 4"/>'
          + t(384, base - 6, "now", 10, 600, "#fff", .7, "end"))
    return s + bottom(pill_text(now))


# ================= INK STALK =================

def ink_stalk(now=NOW):
    top, bot, x = 118, 684, 30

    def y_of(m):
        return top + (min(m, 1440) - 360) / 1080 * (bot - top)

    s = ""
    for h in range(6, 24, 2):  # culm segments, slightly tapered, with a highlight
        y1, y2 = y_of(h * 60) + 1.5, y_of((h + 2) * 60) - 1.5
        w1, w2 = 7.5 + (h - 6) * .12, 7.5 + (h - 4) * .12
        s += (f'<path d="M{x - w1 / 2:.1f} {y1:.1f} L{x + w1 / 2:.1f} {y1:.1f} L{x + w2 / 2:.1f} {y2:.1f} L{x - w2 / 2:.1f} {y2:.1f} Z" '
              f'fill="#fff" fill-opacity=".15"/>'
              f'<line x1="{x - w1 / 2 + 1.6:.1f}" y1="{y1 + 3:.1f}" x2="{x - w2 / 2 + 1.6:.1f}" y2="{y2 - 3:.1f}" stroke="#fff" stroke-opacity=".3" stroke-width="1"/>')
    for h in range(6, 25, 2):
        y = y_of(h * 60)
        s += (f'<path d="M{x - 7:.1f} {y:.1f} Q{x:.1f} {y - 3.2:.1f} {x + 7:.1f} {y:.1f} Q{x:.1f} {y + 2:.1f} {x - 7:.1f} {y:.1f} Z" fill="#fff" fill-opacity=".5"/>')
        if h % 6 == 0:
            s += t(x - 11, y + 3.5, {6: "6", 12: "12", 18: "6", 24: "12"}[h], 9, 500, "#fff", .5, "end")
    for b in BLOCKS:
        y1, y2 = y_of(b["s"]), y_of(b["e"])
        done = b["e"] <= now
        cur = b["s"] <= now < b["e"]
        s += f'<rect x="{x - 3.2}" y="{y1:.1f}" width="6.4" height="{max(2.5, y2 - y1):.1f}" rx="3" fill="{b["col"]}" fill-opacity="{.4 if done else .85}"/>'
        L = (16 + min(b["e"] - b["s"], 180) / 5.5) * (1 if (done or cur) else .72)
        op = .42 if done else .9 if cur else .6
        for a, f in ((-28, .8), (4, 1), (30, .7)):
            s += leaf(x + 3, y1, a, L * f, 3.2 * (L / 40 + .4), b["col"], op)
        s += t(x + 8 + L + 6, y1 + 3, b["g"] + "  " + hm(b["s"]), 10, 600, "#fff", .45 if done else .85)
    yn = y_of(now)
    s += (f'<circle cx="{x}" cy="{yn:.1f}" r="14" fill="#fff" fill-opacity=".35" filter="url(#soft)"/>'
          f'<path d="M{x} {yn - 9:.1f} C{x + 5:.1f} {yn - 3:.1f} {x + 5:.1f} {yn + 4:.1f} {x} {yn + 4:.1f} C{x - 5:.1f} {yn + 4:.1f} {x - 5:.1f} {yn - 3:.1f} {x} {yn - 9:.1f} Z" fill="#fff"/>')
    return s + bottom(pill_text(now))


# ================= FIREFLY RING (night) =================

def firefly_ring(now, rng):
    cx, cy, rx, ry = 200, 528, 178, 46
    s = stars(rng)

    def block_at(m):
        for b in BLOCKS:
            for off in (0, 1440, -1440):
                if b["s"] <= m + off < b["e"]:
                    return b
        return None

    dots = []
    for i in range(1500):
        ph = rng.uniform(0, 2 * math.pi)
        m = now + (90 - math.degrees(ph)) / 360 * 1440
        b = block_at(m)
        if b is None and rng.random() < .55:
            continue
        rr = 1 + rng.gauss(0, .03 if b else .045)
        x = cx + rx * rr * math.cos(ph)
        y = cy + ry * rr * math.sin(ph) + rng.gauss(0, 1.3)
        d = (math.sin(ph) + 1) / 2
        if b:
            done = (b["e"] if b["e"] > b["s"] else b["e"] + 1440) <= now
            col, op, r = b["col"], (.18 if done else .45) + .45 * d, .7 + .9 * d
        else:
            col, op, r = "#fff", .06 + .16 * d, .45 + .5 * d
        dots.append((d, f'<circle cx="{x:.1f}" cy="{y:.1f}" r="{r:.2f}" fill="{col}" fill-opacity="{op:.2f}"/>'))
    s += "".join(d for _, d in sorted(dots))
    for b in BLOCKS:
        ph = math.radians(90 - (b["s"] - now) / 1440 * 360)
        x, y, d = cx + rx * math.cos(ph), cy + ry * math.sin(ph), (math.sin(ph) + 1) / 2
        if abs(b["s"] - now) < 720:
            s += node(x, y, b, 5 + 3 * d, .4 + .5 * d)
    x, y = cx, cy + ry
    s += (f'<circle cx="{x}" cy="{y}" r="22" fill="#FFF3B0" fill-opacity=".35" filter="url(#soft)"/>'
          f'<circle cx="{x}" cy="{y}" r="4.5" fill="#FFFBE0"/>')
    for _ in range(14):  # a few fireflies wandering off the ring
        fx, fy = rng.uniform(70, 330), rng.uniform(380, 600)
        s += (f'<circle cx="{fx:.1f}" cy="{fy:.1f}" r="5" fill="#F7F3A0" fill-opacity=".25" filter="url(#soft2)"/>'
              f'<circle cx="{fx:.1f}" cy="{fy:.1f}" r="1.3" fill="#FFFBD0"/>')
    return s + bottom(pill_text(now), True)


# ================= NEW: INCENSE STICKS =================

def incense(now=NOW):
    xs = [128, 160, 226, 246, 268, 290]
    s = ""
    for b, x in zip(BLOCKS, xs):
        base = 514 if x < 150 or x > 280 else 512
        dur = b["e"] - b["s"]
        done = b["e"] <= now
        cur = b["s"] <= now < b["e"]
        if b.get("sleep"):
            s += node(x, base - 20, b, 7, .85)
            continue
        if done:
            s += (f'<line x1="{x}" y1="{base}" x2="{x}" y2="{base - 5}" stroke="#555" stroke-opacity=".8" stroke-width="2.4"/>'
                  f'<ellipse cx="{x}" cy="{base + 1}" rx="5" ry="1.6" fill="#ddd" fill-opacity=".5"/>')
            continue
        full = dur * .6
        left = full * ((b["e"] - now) / dur if cur else 1)
        top = base - left
        s += (f'<line x1="{x}" y1="{base}" x2="{x}" y2="{top:.1f}" stroke="#7A4A2A" stroke-width="2.6" stroke-linecap="round"/>'
              f'<line x1="{x}" y1="{base - 8}" x2="{x}" y2="{top:.1f}" stroke="{b["col"]}" stroke-width="2.6" stroke-linecap="round" stroke-opacity=".95"/>')
        if cur:
            s += (f'<circle cx="{x}" cy="{top:.1f}" r="9" fill="#FF9A4A" fill-opacity=".45" filter="url(#soft2)"/>'
                  f'<circle cx="{x}" cy="{top:.1f}" r="2.2" fill="#FFD27A"/>'
                  f'<linearGradient id="smoke" x1="0" y1="1" x2="0" y2="0"><stop offset="0" stop-color="#fff" stop-opacity=".55"/>'
                  f'<stop offset="1" stop-color="#fff" stop-opacity="0"/></linearGradient>'
                  f'<path d="M{x} {top - 2:.1f} C {x - 14} {top - 40:.1f}, {x + 18} {top - 70:.1f}, {x + 2} {top - 110:.1f} '
                  f'S {x - 30} {top - 170:.1f}, {x - 6} {top - 230:.1f} S {x + 30} {top - 290:.1f}, {x + 14} {top - 330:.1f}" '
                  f'fill="none" stroke="url(#smoke)" stroke-width="2.2" stroke-linecap="round"/>'
                  f'<path d="M{x} {top - 2:.1f} C {x + 10} {top - 50:.1f}, {x - 16} {top - 90:.1f}, {x + 8} {top - 150:.1f} '
                  f'S {x + 34} {top - 220:.1f}, {x + 18} {top - 270:.1f}" fill="none" stroke="url(#smoke)" stroke-width="1.2" stroke-opacity=".7"/>')
        s += node(x, top - (16 if cur else 11), b, 6, .95 if cur else .8) if not cur else node(x - 16, top + 6, b, 6.5, 1)
    return s + bottom(pill_text(now))


# ================= NEW: CONSTELLATIONS =================

def constellations(now, rng):
    s = stars(rng, 40, 560)
    shapes = {  # star positions per block (relative), roughly one per session
        420: [(0, 0), (18, -14), (36, -6), (50, -22)],
        600: [(0, 0), (14, 16), (34, 12), (46, -4), (30, -20)],
        840: [(0, 0)],
        900: [(0, 0), (16, -18), (34, -10), (40, 10)],
        1200: [(0, 0), (20, 8), (38, -6)],
    }
    centres = {420: (40, 330), 600: (100, 220), 840: (178, 170), 900: (230, 210), 1200: (300, 300)}
    missed = {(900, 2)}
    for b in BLOCKS:
        if b["s"] not in shapes:
            continue
        ox, oy = centres[b["s"]]
        pts = [(ox + dx, oy + dy) for dx, dy in shapes[b["s"]]]
        done = b["e"] <= now
        for i in range(len(pts) - 1):
            ok = done and (b["s"], i + 1) not in missed and (b["s"], i) not in missed
            dash = "" if ok else 'stroke-dasharray="2 3"'
            s += (f'<line x1="{pts[i][0]}" y1="{pts[i][1]}" x2="{pts[i + 1][0]}" y2="{pts[i + 1][1]}" stroke="{b["col"]}" '
                  f'stroke-opacity="{.7 if ok else .14}" stroke-width="1" {dash}/>')
        for i, (x, y) in enumerate(pts):
            if (b["s"], i) in missed:
                s += f'<circle cx="{x}" cy="{y}" r="2.6" fill="none" stroke="{b["col"]}" stroke-opacity=".6"/>'
            else:
                s += (f'<circle cx="{x}" cy="{y}" r="7" fill="{b["col"]}" fill-opacity=".3" filter="url(#soft2)"/>'
                      f'<circle cx="{x}" cy="{y}" r="2.4" fill="#FFFBEA"/>')
        s += node(ox - 4, oy + 22, b, 6.5, .9)
    s += t(200, 640, "Today's sky: 15 of 16 sessions", 13, 600, "#fff", .85, "middle")
    s += t(200, 658, "one star per session · a dashed gap is one you missed", 10.5, 400, "#fff", .6, "middle")
    return s + bottom(pill_text(now), True)


# ================= build =================

def main():
    renders, out = Path(sys.argv[1]), Path(sys.argv[2])
    out.mkdir(parents=True, exist_ok=True)
    idle = clean_img(renders / "1-idle.jpg")
    grow = clean_img(renders / "2-running-40.jpg")
    nidle = night(idle)
    bases = dict(idle=url(idle), focus=url(grow), night=url(nidle),
                 morning=url(tint(idle, (255, 196, 160), .34, (255, 226, 196), .1)),
                 noon=url(tint(idle, (236, 255, 244), .16, (255, 255, 255), 0)),
                 golden=url(tint(idle, (255, 172, 92), .42, (255, 150, 90), .16)))
    sheet_bg = ('<linearGradient id="bgsheet" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#3FB888"/>'
                '<stop offset="1" stop-color="#2BA379"/></linearGradient>')
    morning_rel = [(34, 74, 9, .8)]
    night_rel = [(52, 66, 8, .55), (118, 120, 10, .75), (182, 196, 6, .8), (262, 232, 9, .9), (318, 262, 9, 1)]
    frames = [
        ("L1-lanterns-day", "Lanterns · 11:20am", "idle", lambda: lanterns(NOW, released_spots=morning_rel) + bottom(pill_text(NOW)), ""),
        ("L2-lanterns-focus", "Lanterns · during a session", "focus", lambda: lanterns(NOW, released_spots=morning_rel) + focus_bottom(), ""),
        ("L3-lanterns-night", "Lanterns · 10:40pm", "night",
         lambda: stars(random.Random(3)) + lanterns(1360, True, night_rel) + bottom(pill_text(1360), True), ""),
        ("L0-lantern-states", "The lantern, up close", "idle", lantern_states, sheet_bg),
        ("S1-sundial-morning", "Sundial · 8:40am", "morning", lambda: sundial(520, "#FFE0C2", random.Random(1)), ""),
        ("S2-sundial-noon", "Sundial · 12:10pm", "noon", lambda: sundial(730, "#FFFBEA", random.Random(2)), ""),
        ("S3-sundial-golden", "Sundial · 5:40pm", "golden", lambda: sundial(1060, "#FFD08A", random.Random(4)), ""),
        ("P1-dandelion-clocks", "Dandelion clocks", "idle", lambda: dandelions(NOW, random.Random(5)), ""),
        ("K1-kasumi-strata", "Kasumi strata", "idle", kasumi, ""),
        ("R1-ink-stalk", "Ink bamboo stalk", "idle", ink_stalk, ""),
        ("N1-firefly-ring", "Firefly ring · 10:40pm", "night", lambda: firefly_ring(1360, random.Random(6)), ""),
        ("X1-incense", "New · Incense sticks", "idle", incense, ""),
        ("X2-constellations", "New · Constellations · 10:40pm", "night", lambda: constellations(1360, random.Random(7)), ""),
    ]
    svgs = []
    for key, title, base, fn, extra in frames:
        svg = phone(bases[base], fn(), title, extra)
        (out / f"{key}.svg").write_text(svg, encoding="utf-8")
        svgs.append((key, title, svg))
    print("wrote", len(svgs), "svgs to", out)


if __name__ == "__main__":
    main()
