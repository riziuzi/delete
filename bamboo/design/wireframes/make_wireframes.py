"""Lo-fi wireframes for the plant screens. Writes one SVG per screen plus board.svg (all of them).
Every SVG drags straight into Figma as editable vector + text layers.

    python make_wireframes.py [out_dir]
"""
import sys
from pathlib import Path

W, H = 360, 760          # phone frame (dp)
INK, MID, LIGHT, FILL, PAPER = "#2b2f2c", "#8a918c", "#c9cfca", "#eef1ee", "#ffffff"
ACC = "#3f9a5b"           # the one accent: "this is the primary action"
FONT = "Inter, Roboto, Arial, sans-serif"


def t(x, y, s, size=13, w=400, c=INK, anchor="start"):
    s = s.replace("&", "&amp;")
    return (f'<text x="{x}" y="{y}" font-family="{FONT}" font-size="{size}" font-weight="{w}" '
            f'fill="{c}" text-anchor="{anchor}">{s}</text>')


def box(x, y, w, h, r=8, fill=FILL, stroke=LIGHT, dash=False):
    d = ' stroke-dasharray="4 4"' if dash else ""
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{r}" fill="{fill}" stroke="{stroke}"{d}/>'


def chip(x, y, label, on=False, w=None):
    w = w or (len(label) * 6.5 + 18)
    fill, stroke, col = (INK, INK, PAPER) if on else (PAPER, LIGHT, INK)
    return box(x, y, w, 30, 15, fill, stroke) + t(x + w / 2, y + 20, label, 12, 500, col, "middle"), w


def chips(x, y, labels, on_index):
    out = []
    for i, lab in enumerate(labels):
        s, w = chip(x, y, lab, i == on_index)
        out.append(s)
        x += w + 6
    return "".join(out)


def button(x, y, w, label, primary=True):
    fill, col, stroke = (ACC, PAPER, ACC) if primary else (PAPER, INK, MID)
    return box(x, y, w, 48, 24, fill, stroke) + t(x + w / 2, y + 30, label, 15, 600, col, "middle")


def note(x, y, n, text):
    """Numbered annotation pin used on the board."""
    return (f'<circle cx="{x}" cy="{y}" r="10" fill="#f2c94c" stroke="{INK}"/>'
            + t(x, y + 4, str(n), 11, 700, INK, "middle"))


# ---------- plant glyphs: grey silhouettes, foot at (cx, gy), height h ----------

def bamboo(cx, gy, h, wilt=False):
    g = []
    for dx, hh in ((-14, 1.0), (0, 0.85), (13, 0.7)):
        top = gy - h * hh
        bend = 18 if wilt else 0
        g.append(f'<path d="M{cx+dx} {gy} Q{cx+dx} {top+h*.3} {cx+dx+bend} {top}" '
                 f'stroke="{MID}" stroke-width="6" fill="none" stroke-linecap="round"/>')
        for k in range(1, 5):                       # segment rings
            yy = gy - (gy - top) * k / 5
            g.append(f'<line x1="{cx+dx-4}" y1="{yy}" x2="{cx+dx+4}" y2="{yy}" stroke="{PAPER}" stroke-width="2"/>')
        for k, side in ((2, -1), (3, 1), (4, -1)):  # leaves
            yy = gy - (gy - top) * k / 5
            lx = cx + dx + side * 22
            ly = yy - (-6 if wilt else 8)
            g.append(f'<path d="M{cx+dx} {yy} Q{cx+dx+side*12} {yy-14} {lx} {ly} Q{cx+dx+side*8} {yy-2} {cx+dx} {yy}" '
                     f'fill="{LIGHT}" stroke="{MID}"/>')
    return "".join(g)


def puff(cx, gy, h, wilt=False):
    r = h * .32
    cy = gy - h + r
    return (f'<path d="M{cx} {gy} L{cx} {cy+r*.4}" stroke="{MID}" stroke-width="8" stroke-linecap="round"/>'
            f'<circle cx="{cx-r*.55}" cy="{cy+r*.2}" r="{r*.7}" fill="{LIGHT}" stroke="{MID}"/>'
            f'<circle cx="{cx+r*.55}" cy="{cy+r*.25}" r="{r*.65}" fill="{LIGHT}" stroke="{MID}"/>'
            f'<circle cx="{cx}" cy="{cy-r*.2}" r="{r*.8}" fill="{FILL}" stroke="{MID}"/>')


def moonpetal(cx, gy, h, wilt=False):
    w = h * .22
    g = [f'<rect x="{cx-w/2}" y="{gy-h*.8}" width="{w}" height="{h*.8}" rx="{w/2}" fill="{LIGHT}" stroke="{MID}"/>',
         f'<path d="M{cx-w/2} {gy-h*.45} h-{w*.6} a{w*.3} {w*.3} 0 0 1 0 -{h*.2}" fill="none" stroke="{MID}" stroke-width="{w*.5}" stroke-linecap="round" opacity=".55"/>',
         f'<path d="M{cx+w/2} {gy-h*.35} h{w*.6} a{w*.3} {w*.3} 0 0 0 0 -{h*.25}" fill="none" stroke="{MID}" stroke-width="{w*.5}" stroke-linecap="round" opacity=".55"/>']
    for a in range(5):                                # flower on top
        import math
        ang = a * 2 * math.pi / 5
        g.append(f'<circle cx="{cx+math.cos(ang)*w*.45}" cy="{gy-h*.85+math.sin(ang)*w*.45}" r="{w*.3}" fill="{PAPER}" stroke="{MID}"/>')
    return "".join(g)


def fern(cx, gy, h, wilt=False):
    g = []
    for dx, s in ((-1, .9), (1, 1.0), (0, .75)):
        x2 = cx + dx * h * .35
        g.append(f'<path d="M{cx} {gy} Q{cx+dx*h*.05} {gy-h*s*.8} {x2} {gy-h*s*.85}" stroke="{MID}" stroke-width="4" fill="none"/>')
        g.append(f'<circle cx="{x2}" cy="{gy-h*s*.85+8}" r="8" fill="none" stroke="{MID}" stroke-width="4"/>')
        for k in range(1, 5):
            yy = gy - h * s * .8 * k / 5
            g.append(f'<ellipse cx="{cx+dx*h*.06*k-8}" cy="{yy}" rx="9" ry="4" fill="{LIGHT}"/>'
                     f'<ellipse cx="{cx+dx*h*.06*k+8}" cy="{yy}" rx="9" ry="4" fill="{LIGHT}"/>')
    return "".join(g)


def lily(cx, gy, h, wilt=False):
    g = [f'<path d="M{cx} {gy} Q{cx-6} {gy-h*.6} {cx+h*.18} {gy-h*.95}" stroke="{MID}" stroke-width="5" fill="none"/>',
         f'<path d="M{cx} {gy-h*.2} q-30 -10 -40 -40 q30 5 40 40" fill="{LIGHT}" stroke="{MID}"/>',
         f'<path d="M{cx} {gy-h*.3} q30 -10 36 -44 q-30 8 -36 44" fill="{LIGHT}" stroke="{MID}"/>']
    for k, (fx, fy) in enumerate(((.05, .7), (.14, .85), (.2, .98))):  # hanging lanterns
        x, y = cx + h * fx, gy - h * fy
        g.append(f'<line x1="{x}" y1="{y}" x2="{x}" y2="{y+12}" stroke="{MID}"/>'
                 f'<ellipse cx="{x}" cy="{y+22}" rx="9" ry="11" fill="{PAPER}" stroke="{MID}" stroke-width="1.5"/>')
    return "".join(g)


GLYPHS = [bamboo, puff, moonpetal, fern, lily]
NAMES = ["Jade Bamboo", "Emerald Puff", "Moonpetal", "Fiddlehead Fern", "Lantern Lily"]


def seed(cx, gy):
    return (f'<ellipse cx="{cx}" cy="{gy-6}" rx="7" ry="5" fill="{MID}"/>'
            f'<path d="M{cx} {gy-10} q-2 -10 6 -14" stroke="{MID}" stroke-width="2" fill="none"/>')


def island(cx, gy, rx, ry=None):
    ry = ry or rx * .22
    return (f'<path d="M{cx-rx} {gy} Q{cx} {gy+ry*3} {cx+rx} {gy} Z" fill="{FILL}" stroke="{LIGHT}"/>'
            f'<ellipse cx="{cx}" cy="{gy}" rx="{rx}" ry="{ry}" fill="{LIGHT}" stroke="{MID}"/>')


# ---------- frame chrome ----------

def frame(title, body, grey_bg=False):
    bg = "#f6f7f6" if grey_bg else PAPER
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}">'
            f'<title>{title}</title>'
            f'<rect width="{W}" height="{H}" rx="28" fill="{bg}" stroke="{INK}" stroke-width="2"/>'
            + t(24, 30, "9:41", 12, 600) + t(W - 24, 30, "● ● ▮", 11, 400, MID, "end")
            + body + '</svg>')


def top_bar(title, chip_label=None):
    s = (f'<g stroke="{INK}" stroke-width="2" stroke-linecap="round">'
         f'<line x1="22" y1="62" x2="40" y2="62"/><line x1="22" y1="68" x2="40" y2="68"/><line x1="22" y1="74" x2="40" y2="74"/></g>'
         + t(54, 74, title, 20, 700))
    if chip_label:
        s += box(W - 104, 52, 84, 28, 14, PAPER, MID) + t(W - 62, 71, chip_label, 12, 500, INK, "middle")
    return s


SPECIES_CHIPS = ["All", "Bamboo", "Puff", "Moon", "Fern", "Lily"]


def species_row(on):
    return t(20, 112, "PLANT", 10, 700, MID) + chips(20, 120, SPECIES_CHIPS, on)


def plant_stage(glyph_fn, grow):
    """Plant area + island. grow: None = seed, 0..1 = grown fraction."""
    gy = 450
    s = island(W / 2, gy, 120)
    if grow is None:
        s += seed(W / 2, gy)
    else:
        s += glyph_fn(W / 2, gy, 250 * grow, wilt=(grow == "wilt"))
    return s


# ---------- screens ----------

def s_idle():
    body = (top_bar("Test home", "Practice") + species_row(1) + plant_stage(bamboo, None)
            + t(W / 2, 520, "Jade Bamboo", 18, 700, INK, "middle")
            + t(W / 2, 542, "Pick a length, then plant", 13, 400, MID, "middle")
            + t(20, 580, "LENGTH", 10, 700, MID) + chips(20, 588, ["15 s", "1 min", "5 min", "25 min"], 1)
            + button(20, 660, W - 40, "Plant & start"))
    return frame("1 · Idle", body)


def s_growing():
    body = (top_bar("Test home", "Practice") + species_row(1)
            + island(W / 2, 450, 120) + bamboo(W / 2, 450, 250 * .45)
            + t(W / 2, 560, "00:33", 54, 300, INK, "middle")
            + t(W / 2, 590, "Growing Jade Bamboo · 45%", 13, 400, MID, "middle")
            + box(60, 606, W - 120, 6, 3, FILL, FILL) + box(60, 606, (W - 120) * .45, 6, 3, ACC, ACC)
            + button(90, 660, W - 180, "Give up", primary=False))
    return frame("2 · Growing", body)


def s_done():
    body = (top_bar("Test home", "Practice") + species_row(1)
            + island(W / 2, 450, 120) + bamboo(W / 2, 450, 250)
            + box(W / 2 - 70, 150, 140, 30, 15, ACC, ACC) + t(W / 2, 170, "✓ Fully grown", 12, 600, PAPER, "middle")
            + t(W / 2, 540, "Fully grown", 24, 700, INK, "middle")
            + t(W / 2, 566, "1 min of focus · Jade Bamboo", 13, 400, MID, "middle")
            + button(20, 660, W - 40, "Plant again"))
    return frame("3 · Fully grown", body)


def s_gave_up():
    body = (top_bar("Test home", "Practice") + species_row(1)
            + island(W / 2, 450, 120) + bamboo(W / 2, 450, 110, wilt=True)
            + t(W / 2, 540, "It wilted", 24, 700, INK, "middle")
            + t(W / 2, 566, "Gave up at 45%", 13, 400, MID, "middle")
            + button(20, 660, W - 40, "Plant again"))
    return frame("4 · Gave up", body, grey_bg=True)


def s_garden():
    spots = [(0, .54, .65, .66), (1, .24, .69, .54), (2, .82, .72, .44), (3, .30, .86, .42), (4, .68, .87, .44)]
    g = island(W / 2, 388, W * .45, 30)
    for sp, x, y, w in spots:
        g += GLYPHS[sp](W * (.5 + (x - .5) * .85), 365 + (y - .65) / .22 * 47, w * 200)
    body = (top_bar("Test home", "Practice") + species_row(0) + g
            + t(W / 2, 560, "00:33", 54, 300, INK, "middle")
            + t(W / 2, 590, "Growing all five · 45%", 13, 400, MID, "middle")
            + button(90, 660, W - 180, "Give up", primary=False))
    return frame("5 · All together", body)


def s_drawer():
    rows = [("Focus Grove", False), ("Terraced Mountain", False), ("Habit Analytics", False),
            ("World & coins", False), ("Schedule", False), ("—", False), ("Test", False),
            ("Tree lab", False), ("Test home", True), ("—", False), ("Try the check-in", False), ("Permissions", False)]
    g = box(0, 0, W, H, 28, "#00000022", "none")
    g += f'<path d="M28 0 H290 V{H} H28 Q0 {H} 0 {H-28} V28 Q0 0 28 0Z" fill="{PAPER}" stroke="{INK}" stroke-width="2"/>'
    g += t(24, 80, "Bamboo", 22, 700)
    y = 120
    for label, on in rows:
        if label == "—":
            g += f'<line x1="20" y1="{y+4}" x2="270" y2="{y+4}" stroke="{LIGHT}"/>'
            y += 16
            continue
        if on:
            g += box(12, y - 6, 266, 46, 23, "#e3f1e7", ACC)
        g += box(26, y + 6, 20, 20, 5, FILL, MID) + t(58, y + 22, label, 14, 600 if on else 400)
        if on:
            g += t(58, y + 36, "New plants on the home screen", 10, 400, MID)
        y += 50
    return frame("6 · Menu", top_bar("Test home") + g)


def s_book():
    built = NAMES + ["Cherry Blossom"]
    planned = ["Weeping Willow", "Desert Saguaro", "Sunflower", "Venus Snapper", "Pitcher Vine", "Mushroom Ring",
               "Lotus Pond", "Bonsai Pine", "Baobab", "Monstera", "Bird of Paradise", "Dragon's Blood",
               "Wisteria Arch", "Crystal Coral"]
    g = top_bar("Species") + t(20, 112, "6 growing · 14 coming", 12, 400, MID)
    cw, ch = 100, 118
    for i, name in enumerate(built + planned):
        col, row = i % 3, i // 3
        x, y = 20 + col * (cw + 10), 128 + row * (ch + 10)
        if y + ch > H - 20:
            break
        ready = i < len(built)
        g += box(x, y, cw, ch, 12, PAPER if ready else FILL, MID if ready else LIGHT, dash=not ready)
        if ready and i < 5:
            g += GLYPHS[i](x + cw / 2, y + 78, 62)
        elif ready:
            g += puff(x + cw / 2, y + 78, 62)
        else:
            g += t(x + cw / 2, y + 60, "?", 26, 300, LIGHT, "middle")
        g += t(x + 8, y + 98, name if len(name) < 15 else name[:13] + "…", 10, 600, INK if ready else MID)
        tag = "Starter" if i == 0 else ("Grow" if ready else "Locked")
        g += t(x + 8, y + 111, tag, 9, 500, ACC if ready else MID)
    return frame("7 · Species book", g)


def s_island():
    g = top_bar("World & coins") + box(W - 104, 52, 84, 28, 14, PAPER, MID) + t(W - 62, 71, "◎ 240", 12, 600, INK, "middle")
    # isometric-ish island block
    cx, cy = W / 2, 330
    g += (f'<path d="M{cx} {cy-120} L{cx+150} {cy-40} L{cx} {cy+40} L{cx-150} {cy-40} Z" fill="{LIGHT}" stroke="{MID}"/>'
          f'<path d="M{cx-150} {cy-40} L{cx} {cy+40} L{cx} {cy+110} L{cx-150} {cy+30} Z" fill="{FILL}" stroke="{MID}"/>'
          f'<path d="M{cx+150} {cy-40} L{cx} {cy+40} L{cx} {cy+110} L{cx+150} {cy+30} Z" fill="#dfe4e0" stroke="{MID}"/>')
    minis = [(0, -60, -70), (1, 30, -80), (2, -20, -30), (3, 70, -35), (4, -95, -40), (0, 10, 5), (1, -50, 0)]
    for sp, dx, dy in minis:
        g += GLYPHS[sp](cx + dx, cy + dy, 46)
    g += t(20, 520, "Your island", 18, 700) + t(20, 542, "Each finished session plants a mini here", 12, 400, MID)
    for i, (n, v) in enumerate((("Plants", "7"), ("Species", "5"), ("Coins", "240"))):
        x = 20 + i * 110
        g += box(x, 562, 100, 64, 12) + t(x + 12, 590, v, 20, 700) + t(x + 12, 612, n, 11, 400, MID)
    g += button(20, 660, W - 40, "Grow another")
    return frame("8 · Island", g)


SCREENS = [("1-idle", s_idle), ("2-growing", s_growing), ("3-grown", s_done), ("4-gave-up", s_gave_up),
           ("5-all-together", s_garden), ("6-menu", s_drawer), ("7-species-book", s_book), ("8-island", s_island)]


def board(svgs):
    gap, cols, head = 60, 4, 120
    bw = cols * W + (cols + 1) * gap
    rows = (len(svgs) + cols - 1) // cols
    bh = head + rows * (H + 70) + gap
    out = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{bw}" height="{bh}" viewBox="0 0 {bw} {bh}">',
           f'<rect width="{bw}" height="{bh}" fill="#e7e9e7"/>',
           t(gap, 64, "Bamboo · plant screens · wireframes", 30, 700),
           t(gap, 94, "Lo-fi. Grey = placeholder art; green = the one primary action on each screen.", 15, 400, MID)]
    for i, (name, svg) in enumerate(svgs):
        x = gap + (i % cols) * (W + gap)
        y = head + (i // cols) * (H + 70)
        inner = svg.split(">", 1)[1].rsplit("</svg>", 1)[0]
        label = inner.split("<title>")[1].split("</title>")[0]
        out.append(t(x, y + 20, label, 16, 700))
        out.append(f'<g id="{name}" transform="translate({x},{y + 36})">{inner}</g>')
    out.append("</svg>")
    return "".join(out)


def main():
    out = Path(sys.argv[1] if len(sys.argv) > 1 else Path(__file__).parent)
    out.mkdir(parents=True, exist_ok=True)
    svgs = []
    for name, fn in SCREENS:
        svg = fn()
        (out / f"{name}.svg").write_text(svg, encoding="utf-8")
        svgs.append((name, svg))
    (out / "board.svg").write_text(board(svgs), encoding="utf-8")
    print("wrote", len(svgs) + 1, "svgs to", out)


if __name__ == "__main__":
    main()
