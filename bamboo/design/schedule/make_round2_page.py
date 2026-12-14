"""Builds schedule2.html: inspiration images (what we take from each) next to the round-2 mockups.

    python make_round2_page.py <gallery dir> <commons dir> <wikipedia dir>
"""
import json
import shutil
import sys
from pathlib import Path

gallery, commons, wp = (Path(a) for a in sys.argv[1:4])
insp = gallery / "inspiration"
insp.mkdir(exist_ok=True)
meta = {}
for d in (commons, wp):
    mp = d / "meta.json"
    if mp.exists():
        for k, v in json.loads(mp.read_text()).items():
            if (d / f"{k}.jpg").exists():
                meta[k] = dict(v, src=d / f"{k}.jpg")


def img(key, caption, take):
    m = meta.get(key)
    if not m:
        return ""
    shutil.copy(m["src"], insp / f"{key}.jpg")
    link = m.get("page", "")
    lic = m.get("license", "")
    return (f'<figure class="insp"><a href="{link}" target="_blank"><img src="inspiration/{key}.jpg" alt="{caption}"></a>'
            f'<figcaption><b>{caption}</b><span class="take">{take}</span>'
            f'<a class="src" href="{link}" target="_blank">source{(" · " + lic) if lic else ""}</a></figcaption></figure>')


def mock(key, title, note=""):
    return (f'<figure class="mock"><img src="schedule2/{key}.svg" alt="{title}"><figcaption><b>{title}</b>'
            f'<a href="schedule2/{key}.svg" download>.svg</a></figcaption>{f"<p>{note}</p>" if note else ""}</figure>')


SECTIONS = [
    ("lanterns", "Hanging lanterns", "Your favourite, taken furthest.",
     [img("akari-noguchi-0", "Isamu Noguchi, Akari light sculpture",
          "Washi paper on a spiral of bamboo ribs glows softly from inside. We take the <b>ribs</b>: each band between strong ribs is one 30-minute session, and it lights up from the bottom as you finish sessions."),
      img("ch-chin", "Chōchin (Japanese paper lantern)",
          "Shape, the dark top and bottom caps, and the big painted mark on the paper. Our lanterns carry the subject glyph painted on, like a chōchin carries a family crest."),
      img("pingxi-sky-lantern-1", "Pingxi Sky Lantern Festival, Taiwan",
          "Thousands of lanterns released into the night. We take the <b>release</b>: a finished block lets go of the branch and drifts up as a sky lantern, so by night your sky holds everything you did today."),
      img("mobile-sculpture", "Mobile (Calder-style hanging sculpture)",
          "Many things hanging from one line, in balance. We hang every lantern from <b>one bamboo branch</b> that is also the time axis (6am left, midnight right)."),
      img("t-r-nagashi", "Tōrō nagashi (floating lanterns)",
          "Lanterns on water, drifting away. Idea for a <b>week view</b>: each past day is a lantern floating off on a pond under the island.")],
     [mock("L1-lanterns-day", "11:20am, before you plant", "Polity is lit and lowered, two of its five bands glowing. Next blocks hang higher the further away they are. Morning Maths has been released (top left)."),
      mock("L2-lanterns-focus", "During a session", "The lit lantern throws a warm cone of light down toward the growing plant."),
      mock("L3-lanterns-night", "10:40pm", "The day's finished blocks float in the night sky as sky lanterns; only Sleep still hangs, lowering."),
      mock("L0-lantern-states", "The lantern, up close", "Later, coming up, now, missed; released; and sizes for 2 h, 1 h, nap and sleep.")]),
    ("sundial", "Sun path → Sundial", "You said the beam looked naive. Rebuilt from how real light behaves.",
     [img("pantheon-oculus-light-1", "The Pantheon, Rome: light from the oculus",
          "A single shaft of sun that moves across the walls through the day; the building is a clock. We take a <b>light patch that moves over the island</b>, and the shaft's soft edges."),
      img("pantheon-oculus-light-2", "The Pantheon: the patch of light on the dome",
          "The light is warm where it lands and everything else stays cool. We light the <b>sun-facing rim of the island</b> and leave the rest in shade."),
      img("crepuscular-rays", "Crepuscular rays",
          "Light in several separate rays, fanning out, with dust floating in them. Replaces the single flat beam: <b>7 tapered rays + drifting motes</b>."),
      img("sundial", "Sundial",
          "The shadow is the hand. The sprout's <b>shadow on the turf points at the current block</b>, marked as coloured arcs on the island's front rim."),
      ],
     [mock("S1-sundial-morning", "8:40am", "Low peach sun on the left, long rays, the island lit from the left."),
      mock("S2-sundial-noon", "12:10pm", "High white sun, light falls almost straight down; the shadow hand points at Polity."),
      mock("S3-sundial-golden", "5:40pm", "Golden hour: warm sky, rays from the right, shadow swings left toward evening Maths.")]),
    ("pods", "Session pods → Dandelion clocks", "",
     [img("taraxacum-officinale", "Dandelion (in English folklore, blowing the seed head is a 'dandelion clock')",
          "The round seed head at the top of this botanical plate. Each pod is a seed head; <b>each sector of seeds is one session</b>. Finished sessions are blown away and drift off on the breeze.")],
     [mock("P1-dandelion-clocks", "Dandelion clocks", "The head above the seed has 2 of 5 sectors blown; upcoming heads are still full; morning Maths is bare.")]),
    ("strata", "Sky strata → Kasumi", "",
     [img("by-bu", "Byōbu (Japanese folding screen) on gold",
          "Gold ground and gold cloud bands (kasumi) that separate one scene from the next on a single screen. We use them to <b>separate one block from the next</b> in the sky."),
      img("yamato-e", "Yamato-e narrative painting",
          "See the gold mist bands across the top of this Tale of Genji scene: they cut the picture into moments. Our bands are rounded, lobed, offset left and right, with a pale gold top edge.")],
     [mock("K1-kasumi-strata", "Kasumi strata", "The band you're in wraps the island; later blocks float higher; finished ones sink below.")]),
    ("stalk", "Bamboo stalk ruler → ink bamboo", "",
     [img("ink-wash-painting", "Ink wash painting",
          "A whole figure in a few confident strokes, wet to dry. We draw the ruler with that economy: tapered culm segments, brush-mark nodes, leaf clusters. <b>Segment = 2 hours, leaf cluster = a block</b>.")],
     [mock("R1-ink-stalk", "Ink bamboo stalk", "A dewdrop on the stalk is now.")]),
    ("ring", "Island ring at night → firefly ring", "",
     [img("rings-of-saturn", "Rings of Saturn (Cassini)",
          "The ring is made of countless particles, with darker gaps. Our ring becomes <b>a swarm of fireflies</b>: dense and coloured where a block is, sparse in free time.")],
     [mock("N1-firefly-ring", "Firefly ring, 10:40pm", "Sleep is swinging round toward you; the brightest firefly at the front is now.")]),
    ("new", "New ideas from the research", "",
     [img("incense-clock", "Chinese incense clock (dragon-boat type)",
          "A stick of incense burns along the dragon's back; threads with weights hang across it and drop as the fire reaches them. Time you can see burning. Each block becomes <b>an incense stick planted in the island</b>; the one you're in burns down with smoke rising."),
      img("constellation", "Constellations",
          "At night each block is a constellation, <b>one star per session</b>; lines join as sessions are done, a missed one stays a dashed gap.")],
     [mock("X1-incense", "Incense sticks", "Height = time left. Morning Maths is a stub of ash."),
      mock("X2-constellations", "Constellations, 10:40pm", "The whole day as a sky you drew.")]),
]

MORE = [
    ("komorebi-text", "Komorebi (sun through leaves)", "Once the plant is grown, the sun in the sundial shines through its leaves and throws dappled light on the turf instead of one shadow."),
    ("kintsugi", "Kintsugi seams", "A missed session doesn't reset anything; it leaves a thin gold seam on the island, so breaks look honoured, not punished."),
    ("sea-of-clouds", "Sea of clouds", "As sleep gets close, soft clouds rise around the island from below: a wind-down cue you feel, not read."),
    ("water-clock", "Water clock", "A small spring on the island fills a pond as you focus today; a full pond = a full day of deep work."),
    ("light-painting", "Light painting", "When a block finishes, a light trail traces its arc once, like a long-exposure photo."),
    ("lantern-festival", "Lantern festival", "On a perfect day (every block done) the night sky fills with a few extra lanterns: a quiet celebration."),
    ("mobile-sculpture", "Balance", "The lantern branch tilts slightly toward the heavier half of the day, so you sense a packed afternoon at a glance."),
]

cards = []
for sid, title, sub, insps, mocks in SECTIONS:
    cards.append(f'<section id="{sid}"><h2>{title}</h2>{f"<p class=sub>{sub}</p>" if sub else ""}'
                 f'<h3>Inspiration, and the part we use</h3><div class="row">{"".join(i for i in insps if i)}</div>'
                 f'<h3>Mockups</h3><div class="row">{"".join(mocks)}</div></section>')
more = "".join(
    f'<div class="idea">{img(k, n, d) if k in meta else f"<b>{n}</b><p>{d}</p>"}</div>' for k, n, d in MORE)

html = f"""<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Bamboo · schedule, round 2</title><style>
body{{margin:0;background:#E9EEEA;font:15px/1.5 Roboto,Inter,Arial,sans-serif;color:#1d2a25}}
.wrap{{max-width:1240px;margin:auto;padding:20px}} h1{{margin:0;font-size:27px}} h2{{font-size:22px;margin:40px 0 0}}
h3{{font-size:13px;text-transform:uppercase;letter-spacing:.06em;color:#5b6b64;margin:18px 0 8px}} .sub{{color:#5b6b64;margin:2px 0}}
nav a{{display:inline-block;margin:8px 8px 0 0;padding:4px 12px;border-radius:14px;background:#fff;color:#1E6F5C;text-decoration:none;font-size:13px;font-weight:600}}
.row{{display:grid;grid-template-columns:repeat(auto-fill,minmax(270px,1fr));gap:20px}}
figure{{margin:0;background:#fff;border-radius:16px;overflow:hidden}}
figure.insp img{{width:100%;height:220px;object-fit:cover;display:block}}
figure.mock{{background:none}} figure.mock img{{width:100%;display:block;border-radius:22px;box-shadow:0 6px 24px #0002}}
figcaption{{padding:10px 14px 14px;font-size:13.5px}} figcaption>b{{display:block;margin-bottom:4px}}
figure.mock figcaption{{padding:10px 2px 0;display:flex;justify-content:space-between}} figure.mock p{{margin:2px 2px;font-size:13.5px;color:#33433c}}
.take{{display:block;color:#33433c}} .src{{display:inline-block;margin-top:6px;font-size:11.5px;color:#2BA379}}
a{{color:#2BA379}} .box{{background:#fff;border-radius:14px;padding:14px 18px;margin:14px 0;font-size:14px}}
.ideas{{display:grid;grid-template-columns:repeat(auto-fill,minmax(270px,1fr));gap:20px}} .idea>b{{display:block}} .idea{{background:#fff;border-radius:16px}}
.idea>p{{margin:4px 14px 14px}} .idea>b{{padding:14px 14px 0}}
</style></head><body><div class="wrap">
<h1>Schedule on the home screen · round 2</h1>
<p class="sub">Your five favourites taken further, the sun path rebuilt, and two new ideas. Every image is from Wikimedia Commons / Wikipedia (click it for the source and licence).</p>
<nav><a href="#lanterns">Lanterns</a><a href="#sundial">Sundial</a><a href="#pods">Dandelions</a><a href="#strata">Kasumi</a><a href="#stalk">Ink stalk</a><a href="#ring">Firefly ring</a><a href="#new">New</a><a href="#more">More ideas</a></nav>
<div class="box"><b>Into Figma:</b> every mockup has an <i>.svg</i> link; drag the file onto a Figma canvas. Round 1 is still at <a href="schedule.html">schedule.html</a>.</div>
{"".join(cards)}
<section id="more"><h2>More features to explore</h2><p class="sub">Not drawn yet; tell me which to draw next.</p><div class="ideas">{more}</div></section>
<div class="box" style="margin-top:34px"><b>Research notes.</b>
<a href="https://en.wikipedia.org/wiki/Incense_clock">Incense clocks</a> ·
<a href="https://projects.mcah.columbia.edu/jaanus/record/kasumi">Kasumi (JAANUS dictionary)</a> ·
<a href="https://www.dezeen.com/2024/10/14/isamu-noguchis-akari-lamps-ephemeral-mid-century-modern/amp/">Noguchi's Akari, Dezeen</a> ·
<a href="https://noguchi.org/isamu-noguchi/digital-features/the-history-of-akari-light-sculptures">History of Akari, Noguchi Museum</a> ·
<a href="https://landartgenerator.org/blagi/archives/76449">Diurnal Shadow, Land Art Generator</a> ·
<a href="https://en.wikipedia.org/wiki/Sundial">Sundial</a></div>
</div></body></html>"""
(gallery / "schedule2.html").write_text(html, encoding="utf-8")
print("images used:", len(list(insp.glob("*.jpg"))))
