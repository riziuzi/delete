"""Makes the in-app copy of the intro (version A) from the board's Paper.js page.

Source: the intro page built on the board (v8/dist/index.html). The app copy:
  - drops the A/B/C tabs and the web font (works offline; Android's Roboto is used),
  - fills the screen with no phone frame,
  - with ?app=1 tells the app (window.UthoApp.done()) when the story reaches the setup sheet,
  - with ?from=..&to=.. loops one part only (used to show one phone place).
Run: python3 tools/intro/make_app_intro.py <path to v8/dist>
"""
import os
import shutil
import sys

src_dir = sys.argv[1] if len(sys.argv) > 1 else "/home/claude/v8/dist"
out_dir = os.path.join(os.path.dirname(__file__), "..", "..", "app", "src", "main", "assets", "intro")
html = open(os.path.join(src_dir, "index.html"), encoding="utf-8").read()


def swap(old, new, count=1):
    global html
    if html.count(old) != count:
        raise SystemExit("expected %d of: %s (found %d)" % (count, old[:80], html.count(old)))
    html = html.replace(old, new)


swap('<link href="https://fonts.googleapis.com/css2?family=Roboto:wght@400;500;700&amp;display=swap" rel="stylesheet">\n', "")
swap("</style>", """/* in the app: no tabs, no frame, the app's own Skip button */
.bar { display: none !important; }
html, body { background: #F6F5F1; overflow: hidden; }
.phone { box-shadow: none; border-radius: 0; }
#overlay [data-act] { display: none !important; }
</style>""")
swap("var bar = document.querySelector('.bar').offsetHeight;", """var bar = 0;
    if (/[?&]from=/.test(location.search)) {
      // One part only: the picture fills the view, the frame and text around it are left out.
      var s = Math.min(window.innerWidth / 358, window.innerHeight / 520);
      var ph = document.getElementById('phone'), wr = document.getElementById('wrap');
      wr.style.display = 'block'; wr.style.height = window.innerHeight + 'px';
      ph.style.position = 'absolute'; ph.style.transformOrigin = '0 0';
      ph.style.transform = 'translate(' + ((window.innerWidth - 358 * s) / 2 - 16 * s) + 'px,' + ((window.innerHeight - 520 * s) / 2 - 72 * s) + 'px) scale(' + s + ')';
      window.__fitK = s;
      return;
    }""")
swap("let VER = fromHash() || qs.get('v') || 'A';", """let VER = 'A';
  const APP = qs.get('app') === '1';
  const FROM = qs.get('from') !== null ? parseFloat(qs.get('from')) : null;
  const TO = qs.get('to') !== null ? parseFloat(qs.get('to')) : null;
  let doneSent = false;""")
swap("""  function loop() {
    frame(stillT !== null ? stillT : (performance.now() - startAt) / 1000);""", """  function loop() {
    let t = stillT !== null ? stillT : (performance.now() - startAt) / 1000;
    if (FROM !== null && TO !== null && TO > FROM) t = FROM + (t % (TO - FROM));
    else if (APP && !doneSent && t >= story.cfg().sheet) {
      doneSent = true;
      try { window.UthoApp.done(); } catch (e) { /* not in the app */ }
    }
    frame(t);""")
swap("try { if (fromHash() !== ver) history.replaceState(null, '', '#intro-' + ver.toLowerCase()); } catch (e) { /* the viewer may not allow it */ }", "")

os.makedirs(os.path.join(out_dir, "lib"), exist_ok=True)
open(os.path.join(out_dir, "index.html"), "w", encoding="utf-8").write(html)
shutil.copy(os.path.join(src_dir, "lib", "paper-slim.min.js"), os.path.join(out_dir, "lib", "paper-slim.min.js"))
print("wrote", os.path.join(out_dir, "index.html"), len(html))
