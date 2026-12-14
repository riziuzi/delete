"""Draws the species book: one SVG concept card per planned species (7-20), in the same flat, soft-gradient style
as the coded plants. Run: python make_book.py  (writes NN-key.svg next to this file and book.json)."""
import json, math, os, random

HERE = os.path.dirname(os.path.abspath(__file__))
W, H, GX, GY = 300, 380, 150, 318  # card size and ground point


def card(key, num, name, sky, ground, body, defs=""):
    rgb = [int(sky[1][i:i + 2], 16) for i in (1, 3, 5)]
    ink = '#f4f1ff' if 0.3 * rgb[0] + 0.59 * rgb[1] + 0.11 * rgb[2] < 140 else '#1d2b22'
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}">
<defs>
<linearGradient id="sky" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{sky[0]}"/><stop offset="1" stop-color="{sky[1]}"/></linearGradient>
<radialGradient id="shine" cx=".35" cy=".3" r=".7"><stop offset="0" stop-color="#fff" stop-opacity=".55"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></radialGradient>
{defs}
</defs>
<rect width="{W}" height="{H}" rx="26" fill="url(#sky)"/>
<ellipse cx="{GX}" cy="{GY + 8}" rx="112" ry="20" fill="{ground[1]}"/>
<ellipse cx="{GX}" cy="{GY + 2}" rx="104" ry="16" fill="{ground[0]}"/>
<ellipse cx="{GX + 6}" cy="{GY + 4}" rx="48" ry="7" fill="#000" opacity=".12"/>
{body}
<text x="22" y="{H - 22}" font-family="Nunito, Segoe UI, sans-serif" font-weight="800" font-size="19" fill="{ink}" opacity=".82">{name}</text>
<text x="{W - 22}" y="{H - 22}" text-anchor="end" font-family="Nunito, Segoe UI, sans-serif" font-weight="800" font-size="15" fill="{ink}" opacity=".45">#{num:02d}</text>
</svg>'''


def leaf(x, y, ang, ln, wd, fill, rib=None):
    """A pointed leaf from (x, y) pointing at ang degrees."""
    p = f'M0 0 Q{ln * .45:.1f} {-wd:.1f} {ln:.1f} 0 Q{ln * .45:.1f} {wd:.1f} 0 0Z'
    r = f'<path d="M0 0 L{ln * .9:.1f} 0" stroke="{rib}" stroke-width="1" opacity=".5"/>' if rib else ''
    return f'<g transform="translate({x:.1f} {y:.1f}) rotate({ang:.1f})"><path d="{p}" fill="{fill}"/>{r}</g>'


def weeping_willow():
    R = random.Random(7)
    b = ['<path d="M142 318 C146 270 136 240 128 200 M150 318 C156 260 170 230 186 196 M146 300 C150 250 150 210 152 168" stroke="#6b4a33" stroke-width="13" stroke-linecap="round" fill="none"/>',
         '<path d="M150 318 C156 260 170 230 186 196" stroke="#8a6446" stroke-width="4" fill="none" opacity=".6"/>',
         '<ellipse cx="152" cy="150" rx="92" ry="46" fill="#5f9a4a"/>', '<ellipse cx="140" cy="140" rx="70" ry="32" fill="#79b85a"/>']
    for i in range(34):
        x0 = 70 + i * 4.9 + R.uniform(-3, 3)
        y0 = 150 - math.sqrt(max(0, 1 - ((x0 - 152) / 94) ** 2)) * 40 + R.uniform(0, 14)
        ln = R.uniform(90, 160) * (1 - abs(x0 - 152) / 190)
        sway = R.uniform(4, 14) * (1 if x0 > 150 else -1)
        col = R.choice(['#7cbf5b', '#94d067', '#5e9c46', '#a9dc74'])
        b.append(f'<path d="M{x0:.1f} {y0:.1f} q{sway:.1f} {ln * .5:.1f} {sway * 1.6:.1f} {ln:.1f}" stroke="{col}" stroke-width="2" fill="none"/>')
        for k in range(1, int(ln / 10)):
            t = k * 10 / ln
            lx = x0 + sway * (2 * t * (1 - t) * .5 + t * t * 1.6) * 1.0
            ly = y0 + ln * t
            b.append(leaf(lx, ly, 90 + R.uniform(-35, 35) + (25 if k % 2 else -25), 9, 2.6, col))
    return card('weeping-willow', 7, 'Weeping Willow', ('#d7eef2', '#f4f7e4'), ('#8fc46a', '#6aa452'), '\n'.join(b))


def desert_saguaro():
    b = ['<path d="M130 318 L130 120 Q130 92 150 92 Q170 92 170 120 L170 318Z" fill="#4f9a5c"/>',
         '<path d="M130 230 Q96 232 96 200 L96 160 Q96 144 108 144 Q120 144 120 160 L120 204 L130 204Z" fill="#4a9157"/>',
         '<path d="M170 200 Q206 202 206 170 L206 132 Q206 116 194 116 Q182 116 182 132 L182 176 L170 176Z" fill="#56a463"/>']
    for x in (138, 146, 154, 162):
        b.append(f'<path d="M{x} 104 L{x} 318" stroke="#3b7d48" stroke-width="2" opacity=".6"/>')
    for x in (104, 112, 190, 198):
        b.append(f'<path d="M{x} 150 L{x} 204" stroke="#3b7d48" stroke-width="2" opacity=".55"/>')
    b.append('<path d="M134 110 Q134 98 148 96 L148 318 L134 318Z" fill="#fff" opacity=".14"/>')
    R = random.Random(3)
    for _ in range(60):
        x, y = R.uniform(128, 172), R.uniform(100, 316)
        b.append(f'<circle cx="{x:.1f}" cy="{y:.1f}" r=".9" fill="#f6f1d8" opacity=".9"/>')
    for i, (x, y) in enumerate([(144, 92), (156, 92), (150, 86), (108, 142), (194, 114)]):
        for a in range(0, 360, 72):
            r = math.radians(a + i * 10)
            b.append(f'<ellipse cx="{x + math.cos(r) * 5:.1f}" cy="{y + math.sin(r) * 5 - 3:.1f}" rx="4.4" ry="3" transform="rotate({a + i * 10} {x + math.cos(r) * 5:.1f} {y + math.sin(r) * 5 - 3:.1f})" fill="#ff8fb0"/>')
        b.append(f'<circle cx="{x}" cy="{y - 3}" r="2.6" fill="#ffe27a"/>')
    return card('desert-saguaro', 8, 'Desert Saguaro', ('#ffd9a8', '#fff1d6'), ('#e9c98b', '#d3ab66'), '\n'.join(b))


def sunflower():
    b = ['<path d="M150 318 C146 260 158 200 152 120" stroke="#4d8c3a" stroke-width="7" fill="none" stroke-linecap="round"/>']
    for (y, s) in [(270, 1), (232, -1), (196, 1)]:
        b.append(leaf(150, y, -25 if s > 0 else 205, 54, 18, '#5fa847', '#2f6b28'))
    cx, cy = 152, 104
    for ring, (n, ln, col) in enumerate([(22, 50, '#f2a91d'), (20, 44, '#ffcd2e')]):
        for i in range(n):
            a = i * 360 / n + ring * 8
            b.append(f'<g transform="translate({cx} {cy}) rotate({a})"><path d="M14 0 Q{ln * .6} -8 {ln} 0 Q{ln * .6} 8 14 0Z" fill="{col}"/></g>')
    b.append(f'<circle cx="{cx}" cy="{cy}" r="25" fill="#6b3f1d"/>')
    for i in range(140):
        r = 1.9 * math.sqrt(i)
        a = i * 137.508
        b.append(f'<circle cx="{cx + r * math.cos(math.radians(a)):.1f}" cy="{cy + r * math.sin(math.radians(a)):.1f}" r="1.1" fill="#3e2410"/>')
    b.append(f'<circle cx="{cx - 8}" cy="{cy - 8}" r="10" fill="#fff" opacity=".12"/>')
    return card('sunburst-sunflower', 9, 'Sunburst Sunflower', ('#9fd8ff', '#e8f6ff'), ('#8fc46a', '#6aa452'), '\n'.join(b))


def venus_snapper():
    b = []
    for i, (a, ln, op) in enumerate([(-150, 70, .55), (-30, 72, .5), (-118, 92, .3), (-62, 96, .25), (-90, 66, 0)]):
        r = math.radians(a)
        x, y = 150 + math.cos(r) * ln, 316 + math.sin(r) * ln
        b.append(f'<path d="M150 316 Q{150 + math.cos(r) * ln * .5 + 8:.1f} {316 + math.sin(r) * ln * .5:.1f} {x:.1f} {y:.1f}" stroke="#6fb54a" stroke-width="9" fill="none" stroke-linecap="round"/>')
        rot = a + 90
        g = [f'<g transform="translate({x:.1f} {y:.1f}) rotate({rot:.1f})">']
        # Two lobes open like a jaw: the inside red, teeth along the rims.
        for side in (-1, 1):
            g.append(f'<g transform="rotate({side * (32 - op * 40):.1f})">')
            g.append(f'<path d="M0 0 Q{side * 30} -18 {side * 6} -46 Q{side * 2} -26 0 0Z" fill="#7cc254"/>')
            g.append(f'<path d="M0 -3 Q{side * 22} -18 {side * 6} -42 Q{side * 4} -24 0 -3Z" fill="#e0465a"/>')
            for t in range(9):
                tt = t / 8
                px = side * (30 * 2 * tt * (1 - tt) + 6 * tt * tt) * .98
                py = -18 * 2 * tt * (1 - tt) - 46 * tt * tt
                g.append(f'<path d="M{px:.1f} {py:.1f} l{side * 7:.1f} {-3 - tt * 3:.1f}" stroke="#b9e27c" stroke-width="1.6" stroke-linecap="round"/>')
            g.append('</g>')
        g.append('</g>')
        b.append(''.join(g))
    b.append('<ellipse cx="150" cy="316" rx="30" ry="9" fill="#4f8f38"/>')
    return card('venus-snapper', 10, 'Venus Snapper', ('#cfe9d2', '#f1f7e6'), ('#6c8f4c', '#4f6f38'), '\n'.join(b))


def pitcher_vine():
    b = ['<path d="M120 318 C100 260 150 230 132 190 C116 154 170 140 176 104 C180 80 160 66 150 74" stroke="#5a9a3e" stroke-width="6" fill="none" stroke-linecap="round"/>']
    for (x, y, a) in [(128, 250, 200), (160, 190, -20), (140, 140, 200), (172, 110, -10)]:
        b.append(leaf(x, y, a, 42, 13, '#6fb54a', '#356b22'))
    for (x, y, s) in [(196, 150, 1), (96, 200, 0.9), (194, 262, 0.8)]:
        g = f'<g transform="translate({x} {y}) scale({s})">' \
            '<path d="M-10 -40 C-20 -34 -6 -26 -2 -36" stroke="#5a9a3e" stroke-width="3" fill="none"/>' \
            '<path d="M-14 -24 C-22 0 -18 34 0 40 C18 34 22 0 14 -24Z" fill="#c9df6a"/>' \
            '<path d="M-14 -24 C-22 0 -18 34 0 40 C-6 20 -8 0 -6 -24Z" fill="#a33a5c" opacity=".55"/>' \
            '<path d="M-6 -12 C-8 8 -4 26 2 34 M4 -14 C6 6 8 24 6 32" stroke="#8b2c4c" stroke-width="2" fill="none" opacity=".6"/>' \
            '<ellipse cx="0" cy="-24" rx="15" ry="5" fill="#7e2645"/>' \
            '<path d="M-15 -25 Q0 -31 15 -25" stroke="#e4f08a" stroke-width="3" fill="none"/>' \
            '<path d="M-2 -28 C-14 -46 12 -50 14 -32Z" fill="#b4d65d"/></g>'
        b.append(g)
    return card('pitcher-vine', 11, 'Pitcher Vine', ('#bfe6d6', '#ecf8ea'), ('#6c8f4c', '#4f6f38'), '\n'.join(b))


def mushroom_ring():
    b = ['<ellipse cx="150" cy="300" rx="96" ry="26" fill="#b8f5a8" opacity=".25"/>']
    R = random.Random(11)
    shrooms = []
    for i in range(9):
        a = math.radians(i * 40 + 10)
        shrooms.append((150 + math.cos(a) * 82, 300 + math.sin(a) * 20, R.uniform(.6, 1.0)))
    shrooms.append((150, 296, 1.8))
    for (x, y, s) in sorted(shrooms, key=lambda q: q[1]):
        h, r = 34 * s, 22 * s
        b.append(f'<path d="M{x - 5 * s:.1f} {y:.1f} Q{x - 7 * s:.1f} {y - h * .6:.1f} {x - 4 * s:.1f} {y - h:.1f} L{x + 4 * s:.1f} {y - h:.1f} Q{x + 7 * s:.1f} {y - h * .6:.1f} {x + 5 * s:.1f} {y:.1f}Z" fill="#f4ead8"/>')
        b.append(f'<path d="M{x - r:.1f} {y - h + 2:.1f} Q{x - r:.1f} {y - h - r * 1.2:.1f} {x:.1f} {y - h - r * 1.1:.1f} Q{x + r:.1f} {y - h - r * 1.2:.1f} {x + r:.1f} {y - h + 2:.1f}Z" fill="#e5484d"/>')
        b.append(f'<ellipse cx="{x:.1f}" cy="{y - h + 2:.1f}" rx="{r:.1f}" ry="{3 * s:.1f}" fill="#b92f3c"/>')
        for d in range(5):
            dx, dy = R.uniform(-.7, .7) * r, R.uniform(.3, .95) * r
            b.append(f'<circle cx="{x + dx:.1f}" cy="{y - h - dy * .9:.1f}" r="{R.uniform(1.6, 3.2) * s:.1f}" fill="#fff6ec"/>')
    for _ in range(18):
        b.append(f'<circle cx="{R.uniform(50, 250):.1f}" cy="{R.uniform(150, 290):.1f}" r="{R.uniform(1, 2.6):.1f}" fill="#d6ffb0" opacity="{R.uniform(.5, .95):.2f}"/>')
    return card('mushroom-ring', 12, 'Mushroom Ring', ('#2f3d5c', '#6a6f9a'), ('#4f7a46', '#355a34'), '\n'.join(b))


def lotus_pond():
    b = ['<ellipse cx="150" cy="300" rx="110" ry="34" fill="#4aa3c8"/>', '<ellipse cx="150" cy="296" rx="96" ry="26" fill="#6cc3e0"/>',
         '<path d="M84 296 q20 -6 40 0 M170 310 q20 -6 40 0" stroke="#fff" stroke-width="2" opacity=".5" fill="none"/>']
    for (x, y, r) in [(92, 300, 24), (206, 296, 28), (176, 316, 18)]:
        b.append(f'<path d="M{x} {y} L{x + r} {y - 3} A{r} {r * .4} 0 1 1 {x + r * .7} {y + r * .3}Z" fill="#4f9a3e"/>')
        b.append(f'<path d="M{x} {y} L{x + r} {y - 3}" stroke="#3a7a2e" stroke-width="1.4"/>')
    b.append('<path d="M150 296 C148 260 152 230 150 214" stroke="#4f9a3e" stroke-width="4" fill="none"/>')
    cx, cy = 150, 210
    for layer, (n, ln, wd, col, spread) in enumerate([(5, 46, 15, '#f7a3c0', 140), (5, 42, 14, '#ffc1d6', 110), (3, 36, 12, '#ffe0ea', 60)]):
        for i in range(n):
            a = -90 - spread / 2 + i * spread / (n - 1)
            b.append(f'<g transform="translate({cx} {cy}) rotate({a:.1f})"><path d="M0 0 Q{ln * .5:.1f} {-wd} {ln} 0 Q{ln * .5:.1f} {wd} 0 0Z" fill="{col}"/><path d="M4 0 L{ln * .8:.1f} 0" stroke="#e46d97" stroke-width="1" opacity=".4"/></g>')
    b.append(f'<ellipse cx="{cx}" cy="{cy - 6}" rx="9" ry="5" fill="#ffd34d"/>')
    return card('lotus-pond', 13, 'Lotus Pond', ('#ffd6e4', '#fff4ee'), ('#8fc46a', '#6aa452'), '\n'.join(b))


def bonsai_pine():
    b = ['<path d="M108 318 L116 286 L184 286 L192 318Z" fill="#3c5a78"/>', '<rect x="104" y="280" width="92" height="10" rx="4" fill="#4d7194"/>',
         '<ellipse cx="150" cy="282" rx="40" ry="5" fill="#6a4a30"/>',
         '<path d="M146 282 C130 250 176 236 160 206 C146 180 108 186 96 168 M158 214 C176 200 198 196 212 176 M150 236 C130 228 118 222 110 210" stroke="#7a5236" stroke-width="12" stroke-linecap="round" fill="none"/>',
         '<path d="M146 282 C130 250 176 236 160 206" stroke="#a0714c" stroke-width="3" fill="none" opacity=".6"/>']
    for (x, y, rx, ry) in [(92, 158, 38, 14), (214, 166, 34, 13), (150, 128, 50, 18), (108, 202, 24, 9), (176, 104, 26, 10)]:
        b.append(f'<ellipse cx="{x + 3}" cy="{y + 5}" rx="{rx}" ry="{ry}" fill="#1f5b3e"/>')
        b.append(f'<ellipse cx="{x}" cy="{y}" rx="{rx}" ry="{ry}" fill="#2f7f55"/>')
        b.append(f'<ellipse cx="{x - rx * .2:.1f}" cy="{y - ry * .35:.1f}" rx="{rx * .65:.1f}" ry="{ry * .5:.1f}" fill="#4aa56d"/>')
    return card('bonsai-pine', 14, 'Bonsai Pine', ('#f2e6d6', '#fbf6ee'), ('#bfae8c', '#a08f6c'), '\n'.join(b))


def baobab():
    b = ['<path d="M112 318 C104 250 118 190 128 150 L172 150 C182 190 196 250 188 318Z" fill="#a8846a"/>',
         '<path d="M112 318 C104 250 118 190 128 150 L140 150 C132 200 126 260 132 318Z" fill="#c6a386"/>',
         '<path d="M150 170 L150 300 M166 180 L170 300" stroke="#8d6c54" stroke-width="2" opacity=".5"/>']
    for (x2, y2) in [(96, 118), (120, 100), (146, 92), (176, 98), (204, 116), (90, 140), (212, 140)]:
        b.append(f'<path d="M150 152 Q{(150 + x2) / 2:.0f} {y2 + 30} {x2} {y2}" stroke="#a8846a" stroke-width="7" stroke-linecap="round" fill="none"/>')
        b.append(f'<ellipse cx="{x2}" cy="{y2 - 4}" rx="20" ry="9" fill="#5e9a44"/>')
        b.append(f'<ellipse cx="{x2 - 4}" cy="{y2 - 7}" rx="12" ry="5" fill="#84c060"/>')
    return card('baobab', 15, 'Baobab', ('#ffb47a', '#ffe3bf'), ('#d8b77c', '#b8945a'), '\n'.join(b))


def monstera():
    b = []
    for (a, ln, s) in [(-140, 120, .9), (-60, 130, 1.0), (-100, 150, 1.1), (-24, 96, .8), (-170, 92, .75)]:
        r = math.radians(a)
        x, y = 150 + math.cos(r) * ln, 316 + math.sin(r) * ln
        b.append(f'<path d="M150 316 Q{150 + math.cos(r) * ln * .4:.1f} {316 + math.sin(r) * ln * .7:.1f} {x:.1f} {y:.1f}" stroke="#3f8a3a" stroke-width="4" fill="none"/>')
        g = [f'<g transform="translate({x:.1f} {y:.1f}) rotate({a + 90:.1f}) scale({s})">',
             '<path d="M0 6 C-46 -4 -50 -60 0 -72 C50 -60 46 -4 0 6Z" fill="#2f8a46"/>',
             '<path d="M0 6 C-46 -4 -50 -60 0 -72 C-20 -50 -16 -10 0 6Z" fill="#3fa457"/>',
             '<path d="M0 4 L0 -66" stroke="#9fd98a" stroke-width="2"/>']
        for side in (-1, 1):
            for k in range(4):
                yy = -14 - k * 14
                g.append(f'<path d="M{side * 22} {yy - 2} L{side * 50} {yy - 8} L{side * 50} {yy + 2}Z" fill="#fff" opacity="0"/>')
                g.append(f'<path d="M{side * 30} {yy:.0f} Q{side * 40} {yy - 4} {side * 48} {yy - 2}" stroke="{["#cfe9d2", "#f1f7e6"][0]}" stroke-width="5" stroke-linecap="round" fill="none"/>')
                if k in (1, 2):
                    g.append(f'<ellipse cx="{side * 14}" cy="{yy - 5}" rx="3.4" ry="2.4" fill="#cfe9d2"/>')
        g.append('</g>')
        b.append(''.join(g))
    return card('monstera-jungle', 16, 'Monstera Jungle', ('#cfe9d2', '#f1f7e6'), ('#6c8f4c', '#4f6f38'), '\n'.join(b))


def bird_of_paradise():
    b = []
    for (a, ln) in [(-120, 150), (-70, 140), (-150, 100), (-40, 104)]:
        r = math.radians(a)
        x, y = 150 + math.cos(r) * ln, 316 + math.sin(r) * ln
        b.append(f'<path d="M150 316 L{x:.1f} {y:.1f}" stroke="#4f8f6a" stroke-width="4"/>')
        b.append(leaf(x, y, a, 64, 15, '#3f8a64', '#2a5e44'))
    b.append('<path d="M146 316 C142 250 150 200 158 170" stroke="#4f8f6a" stroke-width="6" fill="none"/>')
    b.append('<path d="M156 172 L224 160 L158 184Z" fill="#3a6f8f"/>')
    b.append('<path d="M156 172 L224 160 L200 170Z" fill="#c44d6a"/>')
    for (ang, ln, col) in [(-112, 62, '#ff8a1f'), (-96, 70, '#ffb02e'), (-80, 64, '#ff9a24'), (-64, 52, '#ffc14a'), (-128, 48, '#ff7a18')]:
        b.append(f'<g transform="translate(188 166) rotate({ang})"><path d="M0 0 Q{ln * .5} -7 {ln} 0 Q{ln * .5} 4 0 0Z" fill="{col}"/></g>')
    b.append('<g transform="translate(192 166) rotate(-30)"><path d="M0 0 Q26 -6 46 0 Q26 4 0 0Z" fill="#3c5fd6"/></g>')
    return card('bird-of-paradise', 17, 'Bird of Paradise', ('#ffe2a8', '#fff6e0'), ('#8fc46a', '#6aa452'), '\n'.join(b))


def dragons_blood():
    b = ['<path d="M146 318 L146 230 M154 318 L154 230" stroke="#9a8a78" stroke-width="12" stroke-linecap="round"/>']

    def fork(x, y, ang, ln, w, d):
        if d == 0:
            return [(x, y)]
        r = math.radians(ang)
        x2, y2 = x + math.cos(r) * ln, y + math.sin(r) * ln
        b.append(f'<path d="M{x:.1f} {y:.1f} L{x2:.1f} {y2:.1f}" stroke="#9a8a78" stroke-width="{w:.1f}" stroke-linecap="round"/>')
        return fork(x2, y2, ang - 26, ln * .78, w * .7, d - 1) + fork(x2, y2, ang + 26, ln * .78, w * .7, d - 1)

    fork(150, 236, -90, 26, 11, 4)
    b.append('<path d="M44 150 Q150 40 256 150 Q150 166 44 150Z" fill="#3b6f45"/>')
    b.append('<path d="M56 146 Q150 56 244 146 Q150 154 56 146Z" fill="#4f8a55"/>')
    b.append('<path d="M84 128 Q150 70 216 128 Q150 120 84 128Z" fill="#69a86a"/>')
    R = random.Random(5)
    for _ in range(40):
        a = R.uniform(math.pi * 1.05, math.pi * 1.95)
        x = 150 + math.cos(a) * R.uniform(40, 104)
        y = 150 + math.sin(a) * R.uniform(20, 86)
        b.append(f'<path d="M{x:.1f} {y:.1f} l{R.uniform(-5, 5):.1f} -9" stroke="#8cc47a" stroke-width="2" stroke-linecap="round"/>')
    b.append('<path d="M150 260 q-2 10 0 18" stroke="#b3202f" stroke-width="3" stroke-linecap="round"/><circle cx="150" cy="282" r="2.6" fill="#b3202f"/>')
    return card('dragons-blood-tree', 18, "Dragon's Blood Tree", ('#ffd0b0', '#fff0e2'), ('#c9a77a', '#a88458'), '\n'.join(b))


def wisteria():
    b = ['<path d="M70 318 C60 240 90 150 150 128 C210 150 240 240 230 318" stroke="#6b4f3e" stroke-width="10" fill="none" stroke-linecap="round"/>',
         '<path d="M70 318 C60 240 90 150 150 128 C210 150 240 240 230 318" stroke="#8c6b55" stroke-width="3" fill="none" opacity=".6"/>']
    R = random.Random(9)
    for i in range(15):
        t = (i + .5) / 15
        x = 70 + (230 - 70) * t
        y = 318 - math.sin(t * math.pi) * 186 + 14
        b.append(leaf(x, y - 4, R.uniform(-160, -20), 16, 5, '#7cbf5b'))
        ln = R.uniform(36, 70) * math.sin(t * math.pi)
        for k in range(10):
            u = k / 9
            col = ['#9c7ddf', '#b79af0', '#d2bff7', '#efe6ff'][min(3, int(u * 4))]
            b.append(f'<circle cx="{x + R.uniform(-1.5, 1.5):.1f}" cy="{y + u * ln:.1f}" r="{6.5 * (1 - u * .75):.1f}" fill="{col}"/>')
    return card('wisteria-arch', 19, 'Wisteria Arch', ('#e7dcff', '#fbf7ff'), ('#8fc46a', '#6aa452'), '\n'.join(b))


def crystal_coral():
    b = []
    R = random.Random(4)
    tips = []

    def grow(x, y, ang, ln, w, d):
        r = math.radians(ang)
        x2, y2 = x + math.cos(r) * ln, y + math.sin(r) * ln
        col = ['#7f5bd6', '#5f8ff0', '#4fc6e6', '#8ff0f0'][min(3, 4 - d)]
        nx, ny = -math.sin(r) * w, math.cos(r) * w
        b.append(f'<path d="M{x + nx:.1f} {y + ny:.1f} L{x2 + nx * .6:.1f} {y2 + ny * .6:.1f} L{x2 + math.cos(r) * w:.1f} {y2 + math.sin(r) * w:.1f} L{x2 - nx * .6:.1f} {y2 - ny * .6:.1f} L{x - nx:.1f} {y - ny:.1f}Z" fill="{col}"/>')
        b.append(f'<path d="M{x:.1f} {y:.1f} L{x2:.1f} {y2:.1f}" stroke="#fff" stroke-width="{w * .4:.1f}" opacity=".35"/>')
        if d == 0:
            tips.append((x2, y2))
            return
        for da in (-28 + R.uniform(-8, 8), 24 + R.uniform(-8, 8)):
            grow(x2, y2, ang + da, ln * R.uniform(.68, .82), w * .7, d - 1)

    grow(150, 318, -90, 70, 9, 4)
    for (x, y) in tips:
        b.append(f'<path d="M{x:.1f} {y - 7:.1f} L{x + 4:.1f} {y:.1f} L{x:.1f} {y + 7:.1f} L{x - 4:.1f} {y:.1f}Z" fill="#e9fbff"/>')
        b.append(f'<circle cx="{x:.1f}" cy="{y:.1f}" r="10" fill="#bdf6ff" opacity=".25"/>')
    return card('crystal-coral-tree', 20, 'Crystal Coral Tree', ('#1f2a55', '#4a3f7a'), ('#5a6a9a', '#3e4b78'), '\n'.join(b))


BOOK = [
    # num, key, name, inspired by, the idea, signature motion, palette
    (1, 'jade-bamboo', 'Jade Bamboo', 'Bamboo (Bambusoideae)', 'The starter and the tallest: five ringed culms with leaf sprays at every joint and a plume at each top.', 'Culms shoot up one after another; each joint pops a fan of leaves; plumes flutter.', ['#2f8f5b', '#7ed68f', '#cfeec0']),
    (2, 'emerald-puff', 'Emerald Puff', 'Broadleaf canopy tree', 'The tree you liked, in green: a curved trunk, branches and soft layered puffs.', 'Branches whip out, puffs pop with a squash and a seed burst; the trunk sways.', ['#2c9a47', '#6ad35f', '#4a3024']),
    (3, 'moonpetal', 'Moonpetal', 'Paddle cactus (Opuntia) + the Rive "Magic Plant"', 'Glowing blue paddles and pink sprigs, slowly breathing in the wind.', 'Each paddle sways on its own slow wave; motes rise from a pool of light.', ['#5b7cff', '#9fb4ff', '#f2b6e6']),
    (4, 'fiddlehead-fern', 'Fiddlehead Fern', 'Ostrich fern crosiers', 'Fronds that grow as tight coils and unroll into feathery leaves.', 'The coil unfurls with a whip at the end; leaflets appear only where it has unrolled.', ['#4c9a3a', '#a6d86a', '#8a5a34']),
    (5, 'lantern-lily', 'Lantern Lily', 'Chinese lantern / Gloriosa / fireflies', 'Strap leaves and crooked stems that hang buds which light up into lanterns.', 'Buds swing like pendulums, then flash on; fireflies drift at full growth.', ['#2f7a4a', '#ffb347', '#ffe9a8']),
    (6, 'cherry-blossom', 'Cherry Blossom', 'Prunus serrulata (sakura)', 'The original pink version of the canopy tree.', 'Same as Emerald Puff, with drifting petals.', ['#f7a3c0', '#ffd6e4', '#5b3a2c']),
    (7, 'weeping-willow', 'Weeping Willow', 'Salix babylonica', 'A curtain of long hanging strands that reach almost to the ground.', 'Strands lengthen as it grows and sway like hair, lagging behind the trunk.', ['#7cbf5b', '#a9dc74', '#6b4a33']),
    (8, 'desert-saguaro', 'Desert Saguaro', 'Carnegiea gigantea', 'A ribbed column cactus that sprouts arms, then crowns itself with flowers.', 'Arms bud out and bend upward with a spring; flowers pop open at the top.', ['#4f9a5c', '#ff8fb0', '#e9c98b']),
    (9, 'sunburst-sunflower', 'Sunburst Sunflower', 'Helianthus annuus', 'A tall stalk with a huge head of petals and a spiral seed disc.', 'The head turns to follow the sun; petals unfold one ring at a time.', ['#ffcd2e', '#f2a91d', '#6b3f1d']),
    (10, 'venus-snapper', 'Venus Snapper', 'Dionaea muscipula (Venus flytrap)', 'A rosette of toothy traps with red insides.', 'Traps slowly open; tap the plant and they snap shut, then reopen.', ['#7cc254', '#e0465a', '#b9e27c']),
    (11, 'pitcher-vine', 'Pitcher Vine', 'Nepenthes (tropical pitcher plant)', 'A climbing vine that hangs striped pitchers with lids.', 'Pitchers swell from tiny tendrils; lids flip open with a bounce.', ['#c9df6a', '#a33a5c', '#5a9a3e']),
    (12, 'mushroom-ring', 'Mushroom Ring', 'Amanita muscaria fairy ring', 'A night-time fairy ring of red-capped mushrooms around a big one.', 'Mushrooms pop up in a ring one by one; spores glow and drift.', ['#e5484d', '#fff6ec', '#d6ffb0']),
    (13, 'lotus-pond', 'Lotus Pond', 'Nelumbo nucifera', 'A small pond with lily pads and a pink lotus rising out of it.', 'Pads float and bob; the bud rises and opens petal layer by petal layer.', ['#ffc1d6', '#6cc3e0', '#4f9a3e']),
    (14, 'bonsai-pine', 'Bonsai Pine', 'Pinus parviflora bonsai', 'A twisted little pine with cloud-shaped pads, in a blue pot.', 'The trunk twists as it grows; foliage pads puff out in layers.', ['#2f7f55', '#7a5236', '#3c5a78']),
    (15, 'baobab', 'Baobab', 'Adansonia digitata', 'A huge bottle trunk with root-like branches, under a sunset.', 'The trunk swells (fills with water); small leaf clumps pop on every branch end.', ['#a8846a', '#5e9a44', '#ffb47a']),
    (16, 'monstera-jungle', 'Monstera Jungle', 'Monstera deliciosa', 'Big glossy leaves that split and get holes as they mature.', 'Leaves unroll from a spike; splits and holes open as they ripen.', ['#2f8a46', '#3fa457', '#9fd98a']),
    (17, 'bird-of-paradise', 'Bird of Paradise', 'Strelitzia reginae', 'Paddle leaves and a flower shaped like a bird’s head.', 'The beak bract tilts; orange crest petals fan out one at a time.', ['#ff8a1f', '#3c5fd6', '#3f8a64']),
    (18, 'dragons-blood-tree', "Dragon's Blood Tree", 'Dracaena cinnabari', 'A dense umbrella canopy on a trunk that forks again and again.', 'Branches fork in generations; the canopy domes over; a red resin drop on tap.', ['#4f8a55', '#9a8a78', '#b3202f']),
    (19, 'wisteria-arch', 'Wisteria Arch', 'Wisteria sinensis', 'A vine that grows into an arch dripping purple flower chains.', 'The vine climbs and bends over; flower chains lengthen and swing.', ['#9c7ddf', '#d2bff7', '#6b4f3e']),
    (20, 'crystal-coral-tree', 'Crystal Coral Tree', 'Fantasy: branching coral + quartz', 'A crystal tree that branches like coral and glows at the tips.', 'Facets grow out with a glassy chime; tips sparkle; light ripples up the branches.', ['#5f8ff0', '#8ff0f0', '#7f5bd6']),
]

DRAW = {7: weeping_willow, 8: desert_saguaro, 9: sunflower, 10: venus_snapper, 11: pitcher_vine, 12: mushroom_ring,
        13: lotus_pond, 14: bonsai_pine, 15: baobab, 16: monstera, 17: bird_of_paradise, 18: dragons_blood,
        19: wisteria, 20: crystal_coral}

if __name__ == '__main__':
    out = []
    for (num, key, name, inspired, idea, motion, palette) in BOOK:
        entry = dict(num=num, key=key, name=name, inspiredBy=inspired, idea=idea, motion=motion, palette=palette,
                     status='built' if num <= 5 else ('variant' if num == 6 else 'planned'), starter=num == 1)
        if num in DRAW:
            fn = f'{num:02d}-{key}.svg'
            with open(os.path.join(HERE, fn), 'w', encoding='utf-8') as f:
                f.write(DRAW[num]())
            entry['image'] = fn
        else:
            entry['image'] = f'{num:02d}-{key}.png'
        out.append(entry)
    with open(os.path.join(HERE, 'book.json'), 'w', encoding='utf-8') as f:
        json.dump(out, f, indent=2, ensure_ascii=False)
    print('wrote', len(out), 'entries')
