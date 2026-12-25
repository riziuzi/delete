"""Copies the screens drawn in HTML into the app's assets. Usage: python bamboo/web/sync.py "<folder of round 20>"
The app opens assets/web/index.html in ui/web/WebHome.kt; the files in assets are the ones that are built."""
import pathlib, shutil, sys

src = pathlib.Path(sys.argv[1]).resolve()
out = pathlib.Path(__file__).resolve().parent.parent / "src/main/assets/web"
own = out.parent.parent.parent.parent / "private/assets/web"  # licensed for the app only: never in git
for d in ("js", "css", "art", "font"):
    (out / d).mkdir(parents=True, exist_ok=True)
for d in ("sfx", "film/play"):
    (own / d).mkdir(parents=True, exist_ok=True)
for f in [*out.rglob("*"), *own.rglob("*")]:
    if f.is_file() and out / "film" not in f.parents:
        f.unlink()
JS = "bridge sfx playfilm cast friends plants page three.min home skins woven schedule analytics world3d coach settings shop ob app".split()
for f in JS:
    shutil.copy(src / f"js/{f}.js", out / f"js/{f}.js")
shutil.copy(src.parent / "round-15/kit.js", out / "js/kit.js")
shutil.copy(src / "css/look.css", out / "css/look.css")
shutil.copy(src / "shell.html", out / "index.html")
for f in (src / "font").glob("nunito*.woff2"):
    shutil.copy(f, out / "font" / f.name)
for n in ("pack.ogg", "pack.json"):
    shutil.copy(src / "sfx" / n, own / "sfx" / n)
for f in (src / "film/play").iterdir():
    if f.suffix in (".mp4", ".ogg", ".json"):
        shutil.copy(f, own / "film/play" / f.name)
for f in (src / "art").glob("*.webp"):
    shutil.copy(f, out / "art" / f.name)
print(sum(f.stat().st_size for f in out.rglob("*") if f.is_file()) // 1024, "KB")
