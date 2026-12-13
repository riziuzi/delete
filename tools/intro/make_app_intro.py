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
swap("<script>\n(function () {\n  function fit() {", """<script>
// Settings from the app (window.UthoApp.params()), else from the address: app=1, or from=..&to=.. for one part.
window.__P = (window.UthoApp && window.UthoApp.params) ? String(window.UthoApp.params()) : location.search.replace(/^\\?/, '');
(function () {
  function fit() {""")
swap("  window.addEventListener('resize', fit); fit();", """  window.addEventListener('resize', fit); fit();
  window.__fit = fit;
  // A WebView can start the page before it has its size (0 wide): show any error in the app's log.
  window.addEventListener('error', function (e) { console.error('intro error: ' + e.message + ' @' + e.lineno); });""")
swap("</style>", """/* in the app: no tabs, no frame, the app's own Skip button */
.bar { display: none !important; }
html, body { background: #F6F5F1; overflow: hidden; }
.phone { box-shadow: none; border-radius: 0; }
#overlay [data-act] { display: none !important; }
</style>""")
swap("var bar = document.querySelector('.bar').offsetHeight;", """var bar = 0;
    if (/(^|[?&])from=/.test(window.__P)) {
      // One part only: the picture fills the view, the frame and text around it are left out.
      var s = Math.min(window.innerWidth / 358, window.innerHeight / 520);
      var ph = document.getElementById('phone'), wr = document.getElementById('wrap');
      wr.style.display = 'block'; wr.style.height = window.innerHeight + 'px';
      ph.style.position = 'absolute'; ph.style.transformOrigin = '0 0';
      ph.style.transform = 'translate(' + ((window.innerWidth - 358 * s) / 2 - 16 * s) + 'px,' + ((window.innerHeight - 520 * s) / 2 - 72 * s) + 'px) scale(' + s + ')';
      window.__fitK = s;
      return;
    }
    if (/(^|&)app=1/.test(window.__P)) {
      // The whole story in the app: same placement as one part (absolute, scaled from the top left), centred.
      var k2 = Math.min(1.25, window.innerWidth / 390, window.innerHeight / 844);
      var ph2 = document.getElementById('phone'), wr2 = document.getElementById('wrap');
      wr2.style.display = 'block'; wr2.style.height = window.innerHeight + 'px';
      ph2.style.position = 'absolute'; ph2.style.transformOrigin = '0 0';
      ph2.style.transform = 'translate(' + ((window.innerWidth - 390 * k2) / 2) + 'px,0px) scale(' + k2 + ')';
      window.__fitK = k2;
      return;
    }""")
swap("const qs = new URLSearchParams(location.search);", "const qs = new URLSearchParams(window.__P || '');")
swap("const calm = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;", "const calm = false; // in the app the intro is the content (Skip is always there)")
swap("let VER = fromHash() || qs.get('v') || 'A';", """let VER = 'A';
  let begun = false;
  const APP = qs.get('app') === '1';
  const FROM = qs.get('from') !== null ? parseFloat(qs.get('from')) : null;
  const TO = qs.get('to') !== null ? parseFloat(qs.get('to')) : null;
  let doneSent = false;""")
swap("""  function loop() {
    frame(stillT !== null ? stillT : (performance.now() - startAt) / 1000);""", """  function loop() {
    // Fit again whenever the view's size changes (it can be 0 x 0 when the page starts).
    if (window.__w !== window.innerWidth || window.__h !== window.innerHeight) {
      window.__w = window.innerWidth; window.__h = window.innerHeight;
      if (window.__fit) window.__fit();
    }
    let t = stillT !== null ? stillT : (performance.now() - startAt) / 1000;
    if (FROM !== null && TO !== null && TO > FROM) t = FROM + (t % (TO - FROM));
    else if (APP && !doneSent && t >= story.cfg().sheet) {
      doneSent = true;
      try { window.UthoApp.done(); } catch (e) { /* not in the app */ }
    }
    frame(t);""")
swap("""    load(VER);
    if (qs.get('t') !== null) stillT = parseFloat(qs.get('t'));""", """    load(VER);
    if (qs.get('t') !== null) stillT = parseFloat(qs.get('t'));
    // The whole story waits on its first frame until the app has shown the logo and calls __begin().
    if (APP && FROM === null) {
      stillT = 0;
      window.__begin = () => { if (!begun) { begun = true; stillT = null; seek(0); } };
      if (window.__beginAsked) window.__begin();
    }
    console.log('intro ready ' + window.innerWidth + 'x' + window.innerHeight + ' k=' + window.__fitK);
    setTimeout(function () {
      try {
        var cv = document.querySelector('#stage canvas');
        var px = cv.getContext('2d').getImageData(cv.width / 2, cv.height / 2, 1, 1).data;
        console.log('intro drawn: canvas ' + cv.width + 'x' + cv.height + ' centre ' + Array.from(px).join(',') + ' t=' + window.__t);
      } catch (e) { console.error('intro check: ' + e.message); }
    }, 1500);
    try { if (window.UthoApp && window.UthoApp.ready) window.UthoApp.ready(); } catch (e) { /* not in the app */ }""")
swap("try { if (fromHash() !== ver) history.replaceState(null, '', '#intro-' + ver.toLowerCase()); } catch (e) { /* the viewer may not allow it */ }", "")

os.makedirs(os.path.join(out_dir, "lib"), exist_ok=True)
open(os.path.join(out_dir, "index.html"), "w", encoding="utf-8").write(html)
shutil.copy(os.path.join(src_dir, "lib", "paper-slim.min.js"), os.path.join(out_dir, "lib", "paper-slim.min.js"))
print("wrote", os.path.join(out_dir, "index.html"), len(html))
