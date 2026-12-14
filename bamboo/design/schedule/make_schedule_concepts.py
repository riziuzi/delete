"""Still mockups: ways to show today's schedule blocks on the Bamboo home screen, around the floating island.

Each concept is drawn as SVG over a real app render (the island), so it looks like the phone. The SVGs drag into
Figma: the render comes in as an image layer, every ring, arc, lantern and label as an editable vector or text layer.

    python make_schedule_concepts.py <test-home renders dir> <out dir>
"""
import base64
import io
import math
import sys
from pathlib import Path

from PIL import Image

W, H = 400, 860
FONT = "Roboto, Inter, Arial, sans-serif"
DARK = "#1E6F5C"
AMBER, BLUE, MINT, MOON = "#FFD08A", "#B4DEFF", "#E8FFF4", "#D3CCFF"

# A sample study day. Minutes after midnight; a focus block is made of 30-minute sessions.
BLOCKS = [
    dict(s=420, e=540, name="Maths", col=AMBER, g="∑"),
    dict(s=600, e=750, name="Polity", col=BLUE, g="§"),
    dict(s=840, e=860, name="Nap", col=MOON, g="☾", nap=True),
    dict(s=900, e=1020, name="Revision", col=MINT, g="↻"),
    dict(s=1200, e=1290, name="Maths", col=AMBER, g="∑"),
    dict(s=1380, e=1800, name="Sleep", col=MOON, g="☾", sleep=True),
]
NOW = 680  # 11:20, two sessions into Polity


def hm(m):
    m %= 1440
    h, mm = divmod(m, 60)
    suf = "am" if h < 12 else "pm"
    h = h % 12 or 12
    return f"{h}{suf}" if mm == 0 else f"{h}:{mm:02d}"


# ---------------- base images ----------------

def clean_base(path, night=False):
    im = Image.open(path).convert("RGB").resize((W, H))
    bg = Image.new("RGB", (W, H))
    px = im.load()
    for y in range(H):
        cs = sorted(px[x, y] for x in range(0, 6))
        c = cs[len(cs) // 2]
        for x in range(W):
            bg.putpixel((x, y), c)
    mask = Image.new("L", (W, H))
    for y in range(H):
        if y < 92: a = 0
        elif y < 104: a = (y - 92) / 12
        elif y < 650: a = 1
        elif y < 668: a = 1 - (y - 650) / 18
        else: a = 0
        for x in range(W):
            mask.putpixel((x, y), int(a * 255))
    out = Image.composite(im, bg, mask)
    if night:
        top, bot = (0x1F, 0x4A, 0x52), (0x10, 0x2A, 0x33)
        nb = Image.new("RGB", (W, H))
        for y in range(H):
            f = y / H
            c = tuple(int(top[i] + (bot[i] - top[i]) * f) for i in range(3))
            for x in range(W):
                nb.putpixel((x, y), c)
        out = Image.blend(out, nb, 0.66)
    buf = io.BytesIO()
    out.save(buf, "JPEG", quality=88)
    return "data:image/jpeg;base64," + base64.b64encode(buf.getvalue()).decode()


# ---------------- svg helpers ----------------

def t(x, y, s, size=12, w=500, fill="#fff", op=1.0, anchor="start"):
    s = s.replace("&", "&amp;")
    return (f'<text x="{x:.1f}" y="{y:.1f}" font-family="{FONT}" font-size="{size}" font-weight="{w}" '
            f'fill="{fill}" fill-opacity="{op}" text-anchor="{anchor}">{s}</text>')


DEFS = ('<defs>'
        '<filter id="glow" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="3.2" result="b"/>'
        '<feMerge><feMergeNode in="b"/><feMergeNode in="SourceGraphic"/></feMerge></filter>'
        '<filter id="soft" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="7"/></filter>'
        '</defs>')


def node(x, y, b, r=8.5, op=0.95):
    """Little glyph bead at the start of a block."""
    return (f'<circle cx="{x:.1f}" cy="{y:.1f}" r="{r:.1f}" fill="{b["col"]}" fill-opacity="{op}"/>'
            + t(x, y + r * 0.42, b["g"], r * 1.15, 700, DARK, op, "middle"))


def polyline(pts, col, width, op, extra=""):
    d = " ".join(f"{x:.1f},{y:.1f}" for x, y in pts)
    return (f'<polyline points="{d}" fill="none" stroke="{col}" stroke-opacity="{op}" stroke-width="{width}" '
            f'stroke-linecap="round" stroke-linejoin="round" {extra}/>')


def header():
    return ('<g stroke="#fff" stroke-width="2.4" stroke-linecap="round">'
            '<line x1="18" y1="22" x2="36" y2="22"/><line x1="18" y1="28" x2="36" y2="28"/><line x1="18" y1="34" x2="36" y2="34"/></g>'
            + t(52, 36, "Home", 21, 700)
            + '<rect x="276" y="14" width="106" height="28" rx="14" fill="#fff" fill-opacity=".2"/>'
            + t(329, 33, "Jade Bamboo", 12.5, 600, "#fff", 1, "middle"))


def bottom(pill, night=False):
    s = ""
    if pill:
        w = len(pill) * 6.6 + 34
        s += (f'<rect x="{200 - w / 2:.1f}" y="706" width="{w:.1f}" height="30" rx="15" fill="#fff" fill-opacity=".16"/>'
              + t(200, 726, pill, 12.5, 500, "#fff", .95, "middle"))
    x = 200 - (3 * 60 + 2 * 10) / 2
    for i, lab in enumerate(("15m", "25m", "50m")):
        on = i == 1
        s += (f'<rect x="{x:.1f}" y="752" width="60" height="30" rx="15" fill="#fff" fill-opacity="{1 if on else .2}"/>'
              + t(x + 30, 772, lab, 13, 600, DARK if on else "#fff", 1, "middle"))
        x += 70
    s += ('<rect x="74" y="798" width="252" height="50" rx="25" fill="#fff"/>'
          + t(200, 829, "Plant & start", 17, 700, "#14323A" if night else DARK, 1, "middle"))
    return s


def phone(base, body, title):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" '
            f'width="{W}" height="{H}" viewBox="0 0 {W} {H}"><title>{title}</title>{DEFS}'
            f'<image href="{base}" x="0" y="0" width="{W}" height="{H}"/>{header()}{body}</svg>')


def current(now):
    for b in BLOCKS:
        if b["s"] <= now < b["e"]:
            return b
    return None


def upcoming(now):
    return next((b for b in BLOCKS if b["s"] > now), None)


def pill_text(now):
    c = current(now)
    if c:
        return f'{c["g"]}  {c["name"]} · {c["e"] - now} min left'
    n = upcoming(now)
    return f'{n["g"]}  {n["name"]} · in {n["s"] - now} min' if n else ""


# ---------------- A. Orbital Horizon Ring (Gemini's spec, flat) ----------------

def orbital_ring(now=NOW):
    cx, cy, r = 200, 545, 150

    def pt(m, rr=r):
        a = math.radians((m - now) / 1440 * 360)
        return cx + rr * math.sin(a), cy - rr * math.cos(a)

    def arc_pts(a, b, rr=r):
        n = max(2, int((b - a) / 4))
        return [pt(a + (b - a) * i / n, rr) for i in range(n + 1)]

    s = (f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="none" stroke="#fff" stroke-opacity=".06" stroke-width="16"/>'
         f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="none" stroke="#fff" stroke-opacity=".14" stroke-width="1.4"/>')
    for h in range(0, 24, 3):  # quiet hour dots
        x, y = pt(h * 60, r + 13)
        s += f'<circle cx="{x:.1f}" cy="{y:.1f}" r="1.3" fill="#fff" fill-opacity=".35"/>'
    for b in BLOCKS:
        done = b["e"] <= now
        if b["s"] <= now < b["e"]:
            s += polyline(arc_pts(b["s"], now), b["col"], 6, .95, 'filter="url(#glow)"')
            s += polyline(arc_pts(now, b["e"]), b["col"], 6, .4)
        else:
            s += polyline(arc_pts(b["s"], min(b["e"], now + 1439)), b["col"], 6, .28 if done else .62,
                          '' if done else 'filter="url(#glow)"')
        x, y = pt(b["s"])
        s += node(x, y, b, 8, .45 if done else .95)
    # fixed "now" dewdrop at 12 o'clock
    s += (f'<path d="M200 {cy - r - 26} C 207 {cy - r - 16}, 207 {cy - r - 9}, 200 {cy - r - 6} '
          f'C 193 {cy - r - 9}, 193 {cy - r - 16}, 200 {cy - r - 26} Z" fill="#fff" filter="url(#glow)"/>')
    return s + bottom(pill_text(now))


# ---------------- B. Sun path arc (from Sloww / Solar dial / Sectograph) ----------------

def sun_path(now=NOW):
    hz, rx, ry = 560, 178, 400
    t0, t1 = 360, 1320  # 6am .. 10pm across the sky

    def pt(m):
        th = math.pi * (1 - (m - t0) / (t1 - t0))
        return 200 + rx * math.cos(th), hz - ry * math.sin(th)

    def arc_pts(a, b):
        a, b = max(a, t0), min(b, t1)
        n = max(2, int((b - a) / 5))
        return [pt(a + (b - a) * i / n) for i in range(n + 1)]

    s = ('<line x1="0" y1="560" x2="86" y2="560" stroke="#fff" stroke-opacity=".22"/>'
         '<line x1="314" y1="560" x2="400" y2="560" stroke="#fff" stroke-opacity=".22"/>')
    s += polyline(arc_pts(t0, t1), "#fff", 2.4, .3, 'stroke-dasharray="0.1 8"')
    for m, lab in ((360, "6"), (720, "12"), (1080, "6"), (1320, "10")):
        x, y = pt(m)
        dy = 18 if m in (360, 1320) else -12
        s += t(x, y + dy, lab, 10, 500, "#fff", .5, "middle")
    for b in BLOCKS:
        if b.get("sleep"):
            continue
        done = b["e"] <= now
        if b["s"] <= now < b["e"]:
            s += polyline(arc_pts(b["s"], now), b["col"], 7, .95, 'filter="url(#glow)"')
            s += polyline(arc_pts(now, b["e"]), b["col"], 7, .42)
        else:
            s += polyline(arc_pts(b["s"], b["e"]), b["col"], 7, .3 if done else .7, '' if done else 'filter="url(#glow)"')
        x, y = pt(b["s"])
        s += node(x, y, b, 8, .45 if done else .95)
    sx, sy = pt(now)
    s += (f'<line x1="{sx:.1f}" y1="{sy:.1f}" x2="200" y2="500" stroke="#FFF6D8" stroke-opacity=".16" stroke-width="18" '
          f'stroke-linecap="round" filter="url(#soft)"/>'
          f'<circle cx="{sx:.1f}" cy="{sy:.1f}" r="26" fill="#FFF6D8" fill-opacity=".22" filter="url(#soft)"/>'
          f'<circle cx="{sx:.1f}" cy="{sy:.1f}" r="10" fill="#FFF6D8"/>')
    # sleep: a moon resting just past the right horizon
    s += node(384, 584, BLOCKS[-1], 8, .9) + t(384, 606, "11pm", 9.5, 500, "#fff", .55, "middle")
    return s + bottom(pill_text(now))


# ---------------- C. Island ring in perspective: what's nearest you is now ----------------

def island_ring(now=NOW, night=False):
    cx, cy, rx, ry = 200, 528, 178, 46

    def pt(m):
        ph = math.radians(90 - (m - now) / 1440 * 360)
        return cx + rx * math.cos(ph), cy + ry * math.sin(ph), math.sin(ph)

    def seg(a, b, col, wmin, wmax, omin, omax, glow=False):
        n = max(2, int((b - a) / 4))
        out = ""
        for i in range(n):
            x1, y1, d1 = pt(a + (b - a) * i / n)
            x2, y2, d2 = pt(a + (b - a) * (i + 1) / n)
            k = ((d1 + d2) / 2 + 1) / 2
            out += (f'<line x1="{x1:.1f}" y1="{y1:.1f}" x2="{x2:.1f}" y2="{y2:.1f}" stroke="{col}" '
                    f'stroke-opacity="{omin + (omax - omin) * k:.2f}" stroke-width="{wmin + (wmax - wmin) * k:.1f}" stroke-linecap="round"/>')
        attr = 'filter="url(#glow)"' if glow else ""
        return f'<g {attr}>{out}</g>'

    s = seg(now - 720, now + 720, "#fff", 1, 2.2, .1, .3)
    for b in BLOCKS:
        e = min(b["e"], now + 719)
        sstart = max(b["s"], now - 719)
        if sstart >= e:
            continue
        done = b["e"] <= now
        if b["s"] <= now < b["e"]:
            s += seg(b["s"], now, b["col"], 3, 8, .5, 1, True) + seg(now, b["e"], b["col"], 3, 8, .2, .5)
        else:
            s += seg(sstart, e, b["col"], 2.5, 8, .12 if done else .3, .35 if done else .85, not done)
        x, y, d = pt(sstart)
        s += node(x, y, b, 5.5 + 3.5 * (d + 1) / 2, (.3 if done else .55) + .4 * (d + 1) / 2)
    x, y, _ = pt(now)
    s += (f'<circle cx="{x:.1f}" cy="{y:.1f}" r="16" fill="#fff" fill-opacity=".25" filter="url(#soft)"/>'
          f'<circle cx="{x:.1f}" cy="{y:.1f}" r="5.5" fill="#fff"/>'
          f'<line x1="{x:.1f}" y1="{y + 10:.1f}" x2="{x:.1f}" y2="696" stroke="#fff" stroke-opacity=".25" stroke-dasharray="1 4"/>')
    if night:
        for sx, sy, r in ((40, 130, 1.2), (90, 210, .9), (300, 120, 1.4), (350, 260, 1), (160, 170, .8), (250, 300, 1.1),
                          (60, 360, .8), (330, 400, 1.2), (210, 110, 1), (120, 300, 1.3)):
            s += f'<circle cx="{sx}" cy="{sy}" r="{r}" fill="#fff" fill-opacity=".7"/>'
    return s + bottom(pill_text(now), night)


# ---------------- D. Hanging lanterns: the next block is lowered toward you ----------------

def lanterns(now=NOW):
    def x_of(m):
        return 40 + (min(m, 1440) - 360) / 1080 * 320

    s = ""
    for h, lab in ((6, "6am"), (12, "noon"), (18, "6pm"), (24, "12")):
        s += t(x_of(h * 60), 108, lab, 9.5, 500, "#fff", .45, "middle")
    for b in BLOCKS:
        x = x_of(b["s"]) + (-9 if b.get("nap") else 9 if b["s"] == 900 else 0)
        done = b["e"] <= now
        cur = b["s"] <= now < b["e"]
        if done:
            y = 150
        elif cur:
            y = 345
        else:
            y = 345 - 190 * (1 - math.exp(-(b["s"] - now) / 230))
        h = 15 + min(b["e"] - b["s"], 240) / 8
        op = .35 if done else 1
        s += f'<line x1="{x:.1f}" y1="116" x2="{x:.1f}" y2="{y:.1f}" stroke="#fff" stroke-opacity="{.18 if done else .38}" stroke-width="1"/>'
        if cur:
            s += f'<circle cx="{x:.1f}" cy="{y + h / 2:.1f}" r="{h:.1f}" fill="{b["col"]}" fill-opacity=".35" filter="url(#soft)"/>'
        s += (f'<rect x="{x - 5:.1f}" y="{y:.1f}" width="10" height="3.5" rx="1.5" fill="#fff" fill-opacity="{.5 * op:.2f}"/>'
              f'<rect x="{x - 11:.1f}" y="{y + 3:.1f}" width="22" height="{h:.1f}" rx="10" fill="{b["col"]}" '
              f'fill-opacity="{(.55 if cur else .3) * op:.2f}" stroke="{b["col"]}" stroke-opacity="{.9 * op:.2f}" stroke-width="1.2"/>')
        if cur:  # fill line = sessions done so far
            f = (now - b["s"]) / (b["e"] - b["s"])
            s += (f'<rect x="{x - 9:.1f}" y="{y + 5 + (h - 4) * (1 - f):.1f}" width="18" height="{(h - 4) * f:.1f}" rx="8" '
                  f'fill="{b["col"]}" fill-opacity=".9"/>')
        s += t(x, y + 3 + h / 2 + 4, b["g"], 11, 700, DARK if cur else "#fff", op, "middle")
    return s + bottom(pill_text(now))


# ---------------- E. Session pods drifting down to the seed ----------------

def pods(now=NOW):
    spots = [(64, 470, .32), (200, 410, 1), (292, 336, .9), (246, 252, .9), (318, 182, .9), (214, 128, .9)]
    trail = "M64 470 C 120 520, 170 470, 200 410 S 300 360, 292 336 S 220 290, 246 252 S 330 220, 318 182 S 230 150, 214 128"
    s = f'<path d="{trail}" fill="none" stroke="#fff" stroke-opacity=".22" stroke-width="1.6" stroke-dasharray="0.1 6" stroke-linecap="round"/>'
    s += '<path d="M200 434 L200 496" stroke="#fff" stroke-opacity=".25" stroke-dasharray="1 4"/>'
    for b, (x, y, op) in zip(BLOCKS, spots):
        cur = b["s"] <= now < b["e"]
        if b.get("sleep"):
            s += (f'<circle cx="{x}" cy="{y}" r="13" fill="{b["col"]}" fill-opacity=".12" stroke="{b["col"]}" stroke-opacity=".6"/>'
                  + t(x, y + 5, "☾", 14, 700, b["col"], .9, "middle"))
            continue
        n = max(1, round((b["e"] - b["s"]) / 30))
        r = 13 + 4.5 * math.sqrt(n) + (5 if cur else 0)
        done_n = n if b["e"] <= now else (now - b["s"]) / 30 if cur else 0
        if cur:
            s += f'<circle cx="{x}" cy="{y}" r="{r + 12}" fill="{b["col"]}" fill-opacity=".28" filter="url(#soft)"/>'
        s += (f'<circle cx="{x}" cy="{y}" r="{r:.1f}" fill="{b["col"]}" fill-opacity="{.16 * op:.2f}" '
              f'stroke="{b["col"]}" stroke-opacity="{.75 * op:.2f}" stroke-width="1.3"/>')
        for i in range(n):  # one dot per 30-minute session
            a = -math.pi / 2 + i * 2 * math.pi / n
            dx, dy = x + (r - 5) * math.cos(a), y + (r - 5) * math.sin(a)
            fill = 1 if i + 1 <= done_n else (.5 if i < done_n else 0)
            s += (f'<circle cx="{dx:.1f}" cy="{dy:.1f}" r="2.6" fill="#fff" fill-opacity="{fill * op:.2f}" '
                  f'stroke="#fff" stroke-opacity="{.8 * op:.2f}" stroke-width=".9"/>')
        s += t(x, y + 4.5, b["g"], 12, 700, "#fff", op, "middle")
    return s + bottom(pill_text(now))


# ---------------- F. A bamboo stalk ruler down the left edge ----------------

def stalk(now=NOW, night=False):
    top, bot, x = 120, 680, 30

    def y_of(m):
        return top + (min(m, 1440) - 360) / 1080 * (bot - top)

    s = (f'<rect x="{x - 4}" y="{top}" width="8" height="{bot - top}" rx="4" fill="#fff" fill-opacity=".1" '
         f'stroke="#fff" stroke-opacity=".22"/>')
    for h in range(6, 25):
        y = y_of(h * 60)
        big = h % 6 == 0
        s += f'<line x1="{x - (7 if big else 5)}" y1="{y:.1f}" x2="{x + (7 if big else 5)}" y2="{y:.1f}" stroke="#fff" stroke-opacity="{.45 if big else .2}" stroke-width="1.2"/>'
        if big:
            s += t(x - 11, y + 3.5, {6: "6", 12: "12", 18: "6", 24: "12"}[h], 9, 500, "#fff", .5, "end")
    for b in BLOCKS:
        y1, y2 = y_of(b["s"]), y_of(b["e"])
        done = b["e"] <= now
        cur = b["s"] <= now < b["e"]
        s += f'<rect x="{x - 3}" y="{y1:.1f}" width="6" height="{max(2, y2 - y1):.1f}" rx="3" fill="{b["col"]}" fill-opacity="{.4 if done else .85}"/>'
        L = (14 + min(b["e"] - b["s"], 180) / 5) * (1 if (done or cur) else .7)
        lx = x + 6
        s += (f'<path d="M{lx} {y1:.1f} Q{lx + L * .5:.1f} {y1 - 9:.1f} {lx + L:.1f} {y1 - 2:.1f} Q{lx + L * .5:.1f} {y1 + 5:.1f} {lx} {y1:.1f} Z" '
              f'fill="{b["col"]}" fill-opacity="{.35 if done else (.85 if cur else .5)}"/>')
        s += t(lx + L + 6, y1 + 2, b["g"], 10, 700, "#fff", .45 if done else .9)
    yn = y_of(now)
    s += (f'<circle cx="{x}" cy="{yn:.1f}" r="14" fill="#fff" fill-opacity=".3" filter="url(#soft)"/>'
          f'<circle cx="{x}" cy="{yn:.1f}" r="5" fill="#fff"/>')
    return s + bottom(pill_text(now), night)


# ---------------- G. Sky strata: the sky above the island is the rest of today ----------------

def strata(now=NOW):
    k, base = .42, 478  # px per minute; the island's top is "now"

    def y_of(m):
        return base - (m - now) * k

    s = ""
    for b in BLOCKS:
        y_top, y_bot = y_of(min(b["e"], now + 900)), y_of(b["s"])
        done = b["e"] <= now
        cur = b["s"] <= now < b["e"]
        hh = max(6, y_bot - y_top)
        gid = f'g{b["s"]}'
        peak = .08 if done else (.26 if cur else (.12 if b.get("sleep") else .17))
        s += (f'<linearGradient id="{gid}" x1="0" x2="1" y1="0" y2="0">'
              f'<stop offset="0" stop-color="{b["col"]}" stop-opacity="{peak:.2f}"/>'
              f'<stop offset=".5" stop-color="{b["col"]}" stop-opacity="{peak * .3:.2f}"/>'
              f'<stop offset="1" stop-color="{b["col"]}" stop-opacity="{peak * .9:.2f}"/></linearGradient>'
              f'<rect x="0" y="{y_top:.1f}" width="{W}" height="{hh:.1f}" rx="{min(hh / 2, 18):.1f}" fill="url(#{gid})"/>')
        if y_top > 96:
            yy = max(y_top, 100) + min(hh, 40) / 2
            s += (node(22, yy, b, 8, .4 if done else .95)
                  + t(36, yy + 3.5, hm(b["s"]), 10, 500, "#fff", .4 if done else .75))
        else:  # sleep runs off the top: tonight
            s += node(22, 112, b, 8) + t(36, 115.5, hm(b["s"]), 10, 500, "#fff", .75)
    s += (f'<line x1="318" y1="{base}" x2="384" y2="{base}" stroke="#fff" stroke-opacity=".5" stroke-dasharray="1 4"/>'
          + t(384, base - 6, "now", 10, 600, "#fff", .7, "end"))
    return s + bottom(pill_text(now))


CONCEPTS = [
    ("A-orbital-ring", "A · Orbital ring (Gemini)", orbital_ring, "idle"),
    ("B-sun-path", "B · Sun path", sun_path, "idle"),
    ("C-island-ring", "C · Island ring", island_ring, "idle"),
    ("D-lanterns", "D · Hanging lanterns", lanterns, "idle"),
    ("E-session-pods", "E · Session pods", pods, "idle"),
    ("F-stalk-ruler", "F · Bamboo stalk ruler", stalk, "idle"),
    ("G-sky-strata", "G · Sky strata", strata, "idle"),
    ("C2-island-ring-night", "C · Island ring, at night (10:40pm)", lambda: island_ring(1300, night=True), "night"),
    ("F2-stalk-with-plant", "F · Stalk ruler, plant growing", lambda: stalk(), "grown"),
]


def main():
    renders, out = Path(sys.argv[1]), Path(sys.argv[2])
    out.mkdir(parents=True, exist_ok=True)
    bases = {"idle": clean_base(renders / "1-idle.jpg"),
             "grown": clean_base(renders / "4-grown.jpg"),
             "night": clean_base(renders / "1-idle.jpg", night=True)}
    svgs = []
    for key, title, fn, base in CONCEPTS:
        svg = phone(bases[base], fn(), title)
        (out / f"{key}.svg").write_text(svg, encoding="utf-8")
        svgs.append((key, title, svg))
    gap, cols = 50, 5
    bw = cols * W + (cols + 1) * gap
    bh = 110 + 2 * (H + 60) + gap
    board = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{bw}" height="{bh}" viewBox="0 0 {bw} {bh}">{DEFS}',
             f'<rect width="{bw}" height="{bh}" fill="#E9EEEA"/>',
             t(gap, 60, "Bamboo · schedule on the home screen · concepts", 30, 700, "#1d2a25"),
             t(gap, 90, "Sample day at 11:20am: Maths done, Polity in progress, then nap, Revision, Maths, sleep.", 15, 400, "#5b6b64")]
    for i, (key, title, svg) in enumerate(svgs):
        x, y = gap + (i % cols) * (W + gap), 110 + (i // cols) * (H + 60)
        inner = svg.split("</title>", 1)[1].rsplit("</svg>", 1)[0].replace(DEFS, "")
        board.append(t(x, y + 18, title, 16, 700, "#1d2a25"))
        board.append(f'<g id="{key}" transform="translate({x},{y + 32})"><clipPath id="c{i}"><rect width="{W}" height="{H}" rx="26"/></clipPath>'
                     f'<g clip-path="url(#c{i})">{inner}</g></g>')
    board.append("</svg>")
    (out / "board.svg").write_text("".join(board), encoding="utf-8")
    print("wrote", len(svgs) + 1, "svgs to", out)


if __name__ == "__main__":
    main()
