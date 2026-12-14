"""Builds round-3.html (Lantern sky): six lantern traditions, what each gives the lantern, and the app's own renders
(stills, the release, the lighting, the whole day) as frame players.

    python make_round3_page.py <out dir> <frames dir> <image dirs...>
The out dir gets round-3.html, lanterns/ (jpg frames) and inspiration-lanterns/ (images + CREDITS.md).
"""
import json
import shutil
import sys
from pathlib import Path

from PIL import Image

out, frames = Path(sys.argv[1]), Path(sys.argv[2])
img_dirs = [Path(d) for d in sys.argv[3:]]
insp = out / "inspiration-lanterns"
lf = out / "lanterns"
insp.mkdir(parents=True, exist_ok=True)
lf.mkdir(parents=True, exist_ok=True)
cred = json.loads((Path(__file__).parent / "lantern_credits.json").read_text(encoding="utf-8")) \
    if (Path(__file__).parent / "lantern_credits.json").exists() else {}

meta = {}
for d in img_dirs:
    mp = d / "meta.json"
    if mp.exists():
        for k, v in json.loads(mp.read_text(encoding="utf-8")).items():
            if (d / f"{k}.jpg").exists():
                meta[k] = dict(v, src=d / f"{k}.jpg")
used = []


def img(key, caption):
    m = meta.get(key)
    if not m:
        return ""
    shutil.copy(m["src"], insp / f"{key}.jpg")
    used.append(key)
    href = cred.get(key, {}).get("page") or m.get("page", "")
    return (f'<a class="ph" href="{href}" target="_blank"><img src="inspiration-lanterns/{key}.jpg" alt="{caption}">'
            f'<span>{caption}</span></a>')


def jpg(src, dst, w=400):
    im = Image.open(src).convert("RGB")
    if im.width != w:
        im = im.resize((w, int(im.height * w / im.width)))
    im.save(dst, "JPEG", quality=84)


# frames -> jpg
for p in sorted(frames.glob("still-*.png")):
    jpg(p, lf / (p.stem + ".jpg"))
for sub in ("release", "ignite", "day"):
    (lf / sub).mkdir(exist_ok=True)
    for p in sorted((frames / sub).glob("*.png")):
        jpg(p, lf / sub / (p.stem + ".jpg"), 360)
counts = {sub: len(list((lf / sub).glob("*.jpg"))) for sub in ("release", "ignite", "day")}

ARTS = [
    ("Gifu chōchin", "Japan",
     [img("gifu-lanterns", "Gifu lanterns, painted washi"), img("ch-chin", "Lantern makers, 19th-century photo")],
     "Made in the Mino region for about 300 years from very thin Mino washi over fine bamboo ribs; the paper is painted, "
     "mostly with flowers, before it is pasted on. A designated traditional craft of Japan since 1995.",
     [("https://en.wikipedia.org/wiki/Gifu_lanterns", "Wikipedia"), ("https://kougeihin.jp/en/craft/1409/", "Japan crafts council")],
     "<b>The body.</b> The ellipsoid shape, the lacquered top and bottom caps, the fine horizontal ribs. "
     "The <b>strong ribs part the 30-minute sessions</b>. A painted mark on the paper is the block's crest, and a faint painted bamboo sprig is on every lantern."),
    ("Akari light sculptures", "Isamu Noguchi, 1951",
     [img("akari-lamp", "Akari in an exhibition"), img("akari-noguchi-0", "Akari 10A")],
     "Noguchi designed the first Akari in 1951 after visiting Gifu: strips of washi glued over bamboo ribbing, the mould removed so the shade "
     "folds flat. He called them light sculptures, not lamps: the paper itself becomes the light.",
     [("https://noguchi.org/isamu-noguchi/digital-features/the-history-of-akari-light-sculptures", "Noguchi Museum"),
      ("https://www.dezeen.com/2024/10/14/isamu-noguchis-akari-lamps-ephemeral-mid-century-modern/amp/", "Dezeen")],
     "<b>The light.</b> The lit lantern glows from inside, warm at its heart and cooler at the edges. "
     "<b>Finished sessions glow band by band from the bottom up</b>, with a soft moving line where the light has reached."),
    ("Silk lanterns of Hội An", "Vietnam",
     [img("lantern-festival", "Silk lanterns at a lantern festival")],
     "In Hội An the bamboo is soaked in salt water, bent into a frame between two wooden rings, and covered in stretched silk; "
     "ball and garlic shapes are the most common, and tassels that sway in the breeze are added last. (Photo: silk lanterns at a festival; "
     "no free Hội An photo could be fetched.)",
     [("https://artsandculture.google.com/story/OgVhzMzesu9PIA", "Google Arts &amp; Culture"),
      ("https://vinwonders.com/en/wonderpedia/news/hoi-an-lantern-showing-a-long-standing-tradition-and-cultural-beauty/", "VinWonders")],
     "<b>The colour and the movement.</b> Each subject is a <b>tinted silk</b> with a sheen just left of centre, faint curved panel seams, "
     "and <b>three ribbons under a bead that sway</b> with the swing and the wind."),
    ("Fanous and akash kandil", "Egypt · India",
     [img("fanous", "Ramadan fanous"), img("kandeel", "Kandeel (akash kandil), pierced star")],
     "Pierced and cut lanterns throw patterns of light around them. In India the kandeel or <i>akasha deepa</i>, the "
     "\"lantern of the sky\", is hung high outside homes at Diwali, often on bamboo poles, with tassels.",
     [("https://en.wikipedia.org/wiki/Kandeel", "Wikipedia: Kandeel"), ("https://en.wikipedia.org/wiki/Fanous", "Wikipedia: Fanous")],
     "<b>The crown and the branch.</b> A row of <b>star cut-outs</b> near the top: dark when unlit, and when lit they <b>throw little stars of light</b> "
     "around the lantern and onto the island's turf. And, like a sky lamp on its pole, <b>every lantern hangs from one bamboo branch</b>, the day itself."),
    ("Yeondeunghoe lotus lanterns", "Korea",
     [img("lotus-lantern", "Lotus lanterns (yeondeung)"), img("paper-lantern", "Lanterns with hanging paper tags")],
     "The lotus lantern festival for the Buddha's birthday, on UNESCO's list since 2020. At Jogyesa temple people hang their own "
     "paper lantern with their name and a wish written on it.",
     [("https://ich.unesco.org/en/RL/yeondeunghoe-lantern-lighting-festival-in-the-republic-of-korea-00882", "UNESCO"),
      ("https://en.wikipedia.org/wiki/Yeondeunghoe", "Wikipedia")],
     "<b>The nap and the tag.</b> The nap is a small <b>lotus lantern</b> of three petal rows. Every lantern carries a <b>paper wish tag</b> "
     "on its own string with its time (\"3 pm\"), so the sky needs no other labels."),
    ("Sky lanterns: Yi Peng and Pingxi", "Thailand · Taiwan",
     [img("yi-peng-festival", "Yi Peng, Chiang Mai"), img("sky-lantern", "A sky lantern's flame"), img("pingxi-sky-lantern-1", "Pingxi Sky Lantern Festival")],
     "Thin paper on a bamboo frame with a flame at the open mouth: the warm air lifts it. At Yi Peng the release is the heart of the festival, "
     "and the lanterns carry worries away and wishes up.",
     [("https://en.wikipedia.org/wiki/Yi_Peng_festival", "Wikipedia: Yi Peng"), ("https://en.wikipedia.org/wiki/Sky_lantern", "Wikipedia: Sky lantern")],
     "<b>The release, the whole point.</b> When a block ends its lantern <b>flares, the knot loosens, and it unties from the branch</b>. "
     "As it rises the chōchin <b>becomes a sky lantern</b>: the caps fall away, the mouth opens, a flame shows, and it drifts up and settles. "
     "By night the sky holds every block you did today."),
]

cards = ""
for name, where, imgs, facts, srcs, take in ARTS:
    cards += (f'<section class="art"><div class="pics">{"".join(imgs)}</div><div class="txt"><h3>{name} <small>{where}</small></h3>'
              f'<p>{facts}</p><p class="src">{" · ".join(f"<a href={u} target=_blank>{t}</a>" for u, t in srcs)}</p>'
              f'<div class="take"><span>What the lantern takes</span><p>{take}</p></div></div></section>')

stills = [("still-1-dawn", "6:30 am · dawn", "Every lantern still on the branch. The sky warms."),
          ("still-2-morning", "8:40 am", "Maths is lit, two of four bands glowing; the next lanterns hang lower the nearer they are."),
          ("still-3-late-morning", "11:20 am", "Morning Maths is a small sky lantern up high; Polity is lit, throwing stars of light."),
          ("still-4-after-polity", "12:50 pm", "Polity has risen too. The lotus (nap) is lowering, next."),
          ("still-5-afternoon", "3:35 pm", "Revision lit; the plant grows as the day's sessions are done."),
          ("still-6-golden", "6:10 pm", "Golden hour: four lanterns in the sky."),
          ("still-7-dusk", "8:15 pm", "Dusk: the last focus lantern is lit, the sky lanterns drift down across the sky."),
          ("still-8-night", "10:40 pm", "Night: your day hangs in the sky as lanterns; only the moon lantern (sleep) remains, lowering.")]
stills_html = "".join(f'<figure><img src="lanterns/{k}.jpg"><figcaption><b>{t}</b>{d}</figcaption></figure>' for k, t, d in stills)


def player(pid, sub, prefix, n, title, note, fps):
    return (f'<div class="player" id="{pid}"><img src="lanterns/{sub}/{prefix}000.jpg"><div class="pc"><button>❚❚</button>'
            f'<input type="range" min="0" max="{n - 1}" value="0"><span class="lbl"></span></div>'
            f'<b>{title}</b><p>{note}</p></div>'
            f'<script>player("{pid}","lanterns/{sub}/{prefix}",{n},{fps});</script>')


html = f"""<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Bamboo · Lantern sky · round 3</title><style>
body{{margin:0;background:#E9EEEA;font:15px/1.55 Roboto,Inter,Arial,sans-serif;color:#1d2a25}}
.wrap{{max-width:1180px;margin:auto;padding:22px}} h1{{margin:0;font-size:28px}} h2{{font-size:23px;margin:42px 0 6px}}
.sub{{color:#5b6b64;margin:4px 0}} a{{color:#2BA379}}
.box{{background:#fff;border-radius:16px;padding:16px 20px;margin:16px 0}}
.dl{{display:inline-block;background:#1E6F5C;color:#fff;text-decoration:none;font-weight:700;padding:12px 22px;border-radius:26px;margin-top:6px}}
.art{{display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1.15fr);gap:22px;background:#fff;border-radius:18px;padding:16px;margin:16px 0}}
@media(max-width:760px){{.art{{grid-template-columns:1fr}}}}
.pics{{display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:8px}}
.ph{{position:relative;display:block;border-radius:12px;overflow:hidden;text-decoration:none}} .ph img{{width:100%;height:210px;object-fit:cover;display:block}}
.ph span{{position:absolute;left:0;right:0;bottom:0;padding:16px 8px 6px;font-size:11.5px;color:#fff;background:linear-gradient(transparent,#0009)}}
.txt h3{{margin:2px 0 6px;font-size:19px}} .txt small{{font-weight:500;color:#5b6b64;font-size:13px;margin-left:6px}}
.txt p{{margin:6px 0;font-size:14.5px}} .src{{font-size:12.5px}}
.take{{background:#EFF7F1;border-left:4px solid #2BA379;border-radius:10px;padding:10px 14px;margin-top:10px}}
.take span{{font-size:11px;font-weight:800;letter-spacing:.08em;text-transform:uppercase;color:#1E6F5C}}
.grid{{display:grid;grid-template-columns:repeat(auto-fill,minmax(250px,1fr));gap:18px}}
figure{{margin:0}} figure img{{width:100%;border-radius:20px;display:block;box-shadow:0 6px 24px #0002}}
figcaption{{font-size:13.5px;padding:8px 2px}} figcaption b{{display:block}}
.players{{display:grid;grid-template-columns:repeat(auto-fill,minmax(300px,1fr));gap:22px}}
.player img{{width:100%;border-radius:20px;display:block;box-shadow:0 6px 24px #0002;background:#2BA379}}
.pc{{display:flex;gap:10px;align-items:center;margin:8px 0}} .pc button{{border:0;background:#1E6F5C;color:#fff;border-radius:20px;width:40px;height:32px;font-size:13px}}
.pc input{{flex:1}} .lbl{{font-size:12px;color:#5b6b64;width:52px;text-align:right}} .player p{{margin:2px 0;font-size:13.5px}}
.anat li{{margin:4px 0}}
</style>
<script>
function player(id,base,n,fps){{const r=document.getElementById(id),im=r.querySelector('img'),b=r.querySelector('button'),s=r.querySelector('input'),l=r.querySelector('.lbl');
const pre=[];for(let i=0;i<n;i++){{const x=new Image();x.src=base+String(i).padStart(3,'0')+'.jpg';pre.push(x);}}
let i=0,on=true;const show=()=>{{im.src=pre[i].src;s.value=i;l.textContent=(i+1)+'/'+n;}};
setInterval(()=>{{if(on){{i=(i+1)%n;show();}}}},1000/fps);b.onclick=()=>{{on=!on;b.textContent=on?'❚❚':'▶';}};s.oninput=()=>{{on=false;b.textContent='▶';i=+s.value;show();}};show();}}
</script></head><body><div class="wrap">
<h1>Lantern sky · round 3</h1>
<p class="sub">Your favourite from round 2 (lanterns on the branch + the lantern that floats away when a block is done), built for real in the app.
Six lantern traditions went into one lantern. Everything below is rendered from the app's own code.</p>
<div class="box"><b>In the app:</b> ☰ → <b>Lantern sky</b>. Tap <b>Play the day</b> to watch 6 am → midnight in a minute, drag the slider to any time,
tap a lantern to swing it and read it. If you have a plan in Schedule, the chip at the top switches to <b>My plan</b>.<br>
<a class="dl" href="https://github.com/riziuzi/delete/releases/latest">Download the app (GitHub release)</a></div>

<h2>The lantern, in one line per tradition</h2>
<ul class="anat box">
<li><b>Gifu chōchin</b> → body, ribs, lacquer caps, painted mark &amp; sprig · strong ribs = the 30-minute sessions</li>
<li><b>Akari</b> → the glow from inside; sessions light band by band</li>
<li><b>Hội An silk</b> → tinted silk with a sheen, panel seams, swaying ribbons</li>
<li><b>Fanous &amp; kandil</b> → a crown of star cut-outs that throws stars of light; lanterns hung high on bamboo</li>
<li><b>Yeondeunghoe</b> → the nap's lotus lantern; a paper wish tag with each block's time</li>
<li><b>Sky lanterns</b> → the release: untie, transform, rise, and fill the night sky</li>
</ul>

<h2>Six lantern arts</h2><p class="sub">Click any photo for its source and licence (credits: <a href="inspiration-lanterns/CREDITS.md">CREDITS.md</a>).</p>
{cards}

<h2>Animated, from the app</h2><p class="sub">Frames rendered on the PC from the real Compose code, played back here.</p>
<div class="players">
{player("pd", "day", "d", counts["day"], "The whole day in a minute", "6 am to midnight: lanterns lower as their time nears, light up, untie and rise; the plant grows with every session; dusk, stars, fireflies.", 8)}
{player("pr", "release", "r", counts["release"], "Release: Polity ends at 12:30", "It flares, the knot loosens, it lets go of the branch and becomes a sky lantern on its way up.", 10)}
{player("pi", "ignite", "i", counts["ignite"], "Lighting: the nap at 2 pm", "A ring of light opens and the lotus lantern glows.", 12)}
</div>

<h2>Through the day</h2>
<div class="grid">{stills_html}</div>

<div class="box" style="margin-top:36px"><b>Where it lives.</b> App code: <code>bamboo/src/main/java/com/riziuzi/bamboo/ui/lanterns/</code>
(LanternDay = the day's logic, LanternArt = the drawing, LanternSky = the screen). Renders: <code>LanternFrames</code> test.
Rounds 1 and 2: <a href="round-1.html">round-1.html</a> · <a href="round-2.html">round-2.html</a>.</div>
</div></body></html>"""
(out / "round-3.html").write_text(html, encoding="utf-8")

rows = ["| Image | Source | Author | Licence |", "|---|---|---|---|"]
for k in used:
    c = cred.get(k, {})
    rows.append(f"| `{k}.jpg` | [{c.get('file', k)}]({c.get('page', meta[k].get('page', ''))}) | {c.get('artist', '') or '—'} | {c.get('license', '') or 'see source'} |")
(insp / "CREDITS.md").write_text("# Lantern inspiration credits\n\nFrom Wikimedia Commons (via Commons or Wikipedia), used as a design moodboard with attribution.\n\n"
                                 + "\n".join(rows) + "\n", encoding="utf-8")
print("images:", len(used), "frames:", counts)
