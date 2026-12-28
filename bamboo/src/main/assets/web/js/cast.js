// Pan and his friends, drawn live: flat shapes, big faces, real limbs. Every pose is a set of targets and every value
// has its own spring, so any mood can turn into any other mood at any moment. The same shapes can be drawn in Compose.
const Cast = (() => {
  const TAU = Math.PI * 2, L = (a, b, t) => a + (b - a) * t, C = (v, a = 0, b = 1) => Math.max(a, Math.min(b, v)), sin = Math.sin;

  // ------------------------------------------------------------ shapes
  function blob(cx, cy, w, h, k = .6, top = 1, bot = 1) { // a soft box; k .55 is an oval, .8 nearly a square; top and bot widen the ends
    const p = new Path2D(), a = w / 2, b = h / 2, T = a * top, B = a * bot;
    p.moveTo(cx, cy - b); p.bezierCurveTo(cx + T * k, cy - b, cx + a, cy - b * k, cx + a, cy);
    p.bezierCurveTo(cx + a, cy + b * k, cx + B * k, cy + b, cx, cy + b); p.bezierCurveTo(cx - B * k, cy + b, cx - a, cy + b * k, cx - a, cy);
    p.bezierCurveTo(cx - a, cy - b * k, cx - T * k, cy - b, cx, cy - b); p.closePath(); return p;
  }
  function pear(yT, yB, wT, wB) { // a body: narrow at the top, wide where it sits
    const p = new Path2D(), h = yB - yT, m = yT + h * .62;
    p.moveTo(0, yT); p.bezierCurveTo(wT * .5, yT, wT * .56, yT + h * .2, wB * .46, m - h * .06); p.bezierCurveTo(wB * .56, m + h * .2, wB * .42, yB, 0, yB);
    p.bezierCurveTo(-wB * .42, yB, -wB * .56, m + h * .2, -wB * .46, m - h * .06); p.bezierCurveTo(-wT * .56, yT + h * .2, -wT * .5, yT, 0, yT); p.closePath(); return p;
  }
  const oval = (x, y, a, b, r = 0) => { const p = new Path2D(); p.ellipse(x, y, a, b, r, 0, TAU); return p; };
  function turned(q, x, y, r) { const p = new Path2D(); p.addPath(q, new DOMMatrix().translate(x, y).rotate(r * 180 / Math.PI)); return p; }
  function leaf(x, y, len, w, r) { const q = new Path2D(); q.moveTo(0, 0); q.bezierCurveTo(-w, -len * .3, -w * .8, -len * .75, 0, -len); q.bezierCurveTo(w * .8, -len * .75, w, -len * .3, 0, 0); return turned(q, x, y, r); }
  function tri(x, y, w, h, r, round = 10) { // a soft ear: base centre x,y, pointing up, turned by r
    const q = new Path2D(); q.moveTo(-w / 2, 6); q.quadraticCurveTo(-w * .42, -h * .55, -round * .7, -h + round * .5); q.quadraticCurveTo(0, -h - round * .35, round * .7, -h + round * .5);
    q.quadraticCurveTo(w * .42, -h * .55, w / 2, 6); q.closePath(); return turned(q, x, y, r);
  }
  // base colour with a softer, darker rim on the side away from the light
  function shade(c, p, base, dark, dx = -7, dy = -9) { c.save(); c.clip(p); c.fillStyle = dark; c.fill(p); c.translate(dx, dy); c.fillStyle = base; c.fill(p); c.restore(); }
  function limb(c, x0, y0, x1, y1, bend, w, col, hand, hr) {
    const mx = (x0 + x1) / 2, my = (y0 + y1) / 2, dx = x1 - x0, dy = y1 - y0, d = Math.hypot(dx, dy) || 1;
    c.strokeStyle = col; c.lineWidth = w; c.lineCap = 'round'; c.beginPath(); c.moveTo(x0, y0); c.quadraticCurveTo(mx - dy / d * bend, my + dx / d * bend, x1, y1); c.stroke();
    if (hand) { c.fillStyle = hand; c.beginPath(); c.arc(x1, y1, hr || w * .58, 0, TAU); c.fill(); }
  }

  // ------------------------------------------------------------ faces
  function eye(c, a, side, x, y, w, h, o = {}) {
    const P = a.v, shut = Math.max(P.joy, P.nap), k = C(1 - shut * 1.6);
    const H = h * L(.06, 1, k) * (1 + P.wide * .16), W = w * (1 + P.wide * .08), px = P.lx * w * .26, py = P.ly * h * .22;
    if (shut > .42) { // closed: an arch when happy, a bowl when asleep
      const up = P.joy >= P.nap ? -1 : 1, q = C((shut - .42) / .4); c.strokeStyle = o.line || '#1E2430'; c.lineWidth = Math.max(5, w * .24); c.lineCap = 'round'; c.beginPath();
      c.moveTo(x - w * .74, y - up * h * .1 * q); c.quadraticCurveTo(x, y + up * h * .66 * q, x + w * .74, y - up * h * .1 * q); c.stroke(); return;
    }
    const p = oval(x, y, W, H); c.save(); c.clip(p); c.fillStyle = o.white || '#fff'; c.fill(p);
    const pw = w * (o.pupil || .66) * (1 - P.wide * .3), ph = h * (o.pupilH || o.pupil || .66) * (1 - P.wide * .3) * L(.2, 1, k);
    if (a.dizzy > 0) { c.strokeStyle = '#1E2430'; c.lineWidth = w * .15; c.beginPath(); for (let i = 0; i < 40; i++) { const r = w * .8 * i / 40, t = i * .42 + a.t * 9 * side; c.lineTo(x + Math.cos(t) * r, y + sin(t) * r); } c.stroke(); }
    else {
      c.fillStyle = o.ink || '#1E2430'; c.beginPath(); c.ellipse(x + px, y + py + h * .06, pw, ph, 0, 0, TAU); c.fill();
      c.fillStyle = '#fff'; c.beginPath(); c.ellipse(x + px * .8 - w * .2, y + py - h * .22, w * .2, h * .2, 0, 0, TAU); c.fill();
      c.globalAlpha *= .55; c.beginPath(); c.arc(x + px * .8 + w * .2, y + py + h * .34, w * .09, 0, TAU); c.fill(); c.globalAlpha /= .55;
    }
    c.restore(); c.save(); c.clip(oval(x, y, W + 1.4, H + 1.4)); // lids: they carry most of the mood
    const lid = C(Math.max(P.lid, a.blink) + (o.lid || 0) * (1 - P.wide)), tilt = -P.ba * .5 * side + (o.tilt || 0) * side;
    c.fillStyle = o.skin; c.save(); c.translate(x, y - h + lid * 2.02 * h); c.rotate(tilt); c.fillRect(-w * 2, -h * 3, w * 4, h * 3); c.restore();
    if (P.low > .02) { c.beginPath(); c.ellipse(x, y + h * (1.75 - P.low * .75), w * 1.5, h * .8, 0, 0, TAU); c.fill(); }
    c.restore();
    if (lid > .06 && lid < .9) { c.save(); c.clip(p); c.translate(x, y - h + lid * 2.02 * h); c.rotate(tilt); c.strokeStyle = o.line2 || 'rgba(20,24,34,.35)'; c.lineWidth = 3; c.beginPath(); c.moveTo(-w * 2, 0); c.lineTo(w * 2, 0); c.stroke(); c.restore(); }
    if (lid >= .9) { c.strokeStyle = o.line || '#1E2430'; c.lineWidth = Math.max(4, w * .2); c.lineCap = 'round'; c.beginPath(); c.moveTo(x - w * .8, y + h * .08); c.quadraticCurveTo(x, y + h * .28, x + w * .8, y + h * .08); c.stroke(); }
  }
  function eyes(c, a, dx, x, y, w, h, o) { [-1, 1].forEach(s => eye(c, a, s, s * dx + x, y, w, h, o)); }
  function brows(c, a, dx, x, y, w, col, th = 8) { const P = a.v; if (P.bo < .03) return; [-1, 1].forEach(s => { c.save(); c.globalAlpha *= C(P.bo); c.translate(s * dx + x, y - P.by * 12); c.rotate(-s * P.ba * .55); c.strokeStyle = col; c.lineWidth = th; c.lineCap = 'round';
    c.beginPath(); c.moveTo(-w, 2); c.quadraticCurveTo(0, -6, w, 2); c.stroke(); c.restore(); }); }
  function mouth(c, a, x, y, w, o = {}) {
    const P = a.v, W = w * P.mw, op = Math.max(0, P.mo + a.talk), cv = P.mc * w * .55, ink = o.ink || '#1E2430';
    c.lineCap = 'round'; c.lineJoin = 'round';
    if (op < .07) { c.strokeStyle = ink; c.lineWidth = o.th || 5; c.beginPath(); c.moveTo(x - W, y); c.quadraticCurveTo(x + P.ms * 9, y + cv, x + W, y - P.ms * 7); c.stroke(); return; }
    const h = op * w * 1.35, p = new Path2D(); p.moveTo(x - W, y - cv * .12); p.quadraticCurveTo(x, y + cv * .32, x + W, y - cv * .12);
    p.bezierCurveTo(x + W * 1.02, y + h * .85, x + W * .5, y + h * 1.18, x, y + h * 1.18); p.bezierCurveTo(x - W * .5, y + h * 1.18, x - W * 1.02, y + h * .85, x - W, y - cv * .12); p.closePath();
    c.save(); c.fillStyle = '#5B1E2D'; c.fill(p); c.strokeStyle = '#5B1E2D'; c.lineWidth = 3; c.stroke(p); c.clip(p); c.fillStyle = '#F0788A'; c.beginPath(); c.ellipse(x, y + h * 1.12, W * .72, h * .46, 0, 0, TAU); c.fill();
    if (o.teeth && op > .3) { c.fillStyle = '#fff'; c.fillRect(x - W, y - 4, W * 2, h * .24); } c.restore();
  }
  function cheeks(c, a, x, y, d, col = '#FF8FA0', r = 13) { const P = a.v; c.save(); c.globalAlpha *= C(P.bl) * .75; c.fillStyle = col; [-1, 1].forEach(s => { c.beginPath(); c.ellipse(x + s * d + P.lx * 5, y + P.ly * 3, r, r * .68, 0, 0, TAU); c.fill(); }); c.restore(); }
  const nose = (c, x, y, w, h, col) => { c.fillStyle = col; c.fill(oval(x, y, w, h)); c.fillStyle = 'rgba(255,255,255,.45)'; c.fill(oval(x - w * .28, y - h * .36, w * .3, h * .24)); };

  // ------------------------------------------------------------ things to hold (drawn at the hand; up is negative)
  const LF = '#4FB869', LFD = '#2F8F50', GOLD = '#F4C04D', GOLDD = '#D99A25', WOOD = '#8A5A33';
  const rr = (x, y, w, h, r) => { const p = new Path2D(); p.roundRect(x, y, w, h, r); return p; };
  const props = {
    bamboo(c) { c.save(); c.rotate(-.72); [[7, 2, 1.25, 40], [-7, 26, -1.5, 34], [6, 40, 1.9, 40]].forEach(q => { c.fillStyle = q[2] > 0 ? LF : LFD; c.fill(leaf(q[0], q[1], q[3], 11, q[2])); }); for (let i = 0; i < 4; i++) { c.fillStyle = i % 2 ? '#6FBF5F' : '#8CD77A'; c.fill(rr(-8, 40 - i * 28, 16, 27, 5)); } c.restore(); },
    lantern(c, a) { c.strokeStyle = WOOD; c.lineWidth = 7; c.lineCap = 'round'; c.beginPath(); c.moveTo(-6, 26); c.lineTo(16, -56); c.quadraticCurveTo(26, -76, 44, -66); c.stroke(); c.save(); c.translate(46, -64); c.rotate(sin(a.t * 2.2) * .09 - a.v.r * .8);
      const r = c.createRadialGradient(0, 42, 6, 0, 42, 100); r.addColorStop(0, 'rgba(255,214,120,.6)'); r.addColorStop(1, 'rgba(255,214,120,0)'); c.fillStyle = r; c.fillRect(-100, -58, 200, 200);
      c.strokeStyle = '#3B2A25'; c.lineWidth = 3; c.beginPath(); c.moveTo(0, 0); c.lineTo(0, 14); c.stroke(); shade(c, blob(0, 42, 48, 52, .62), '#FFE2A0', '#FFC25E', -4, -4); c.strokeStyle = 'rgba(160,90,30,.35)'; c.lineWidth = 2; [28, 42, 56].forEach(y => { c.beginPath(); c.moveTo(-22, y); c.quadraticCurveTo(0, y + 5, 22, y); c.stroke(); }); c.fillStyle = '#3B2A25'; c.fill(rr(-13, 12, 26, 7, 3)); c.fill(rr(-11, 65, 22, 6, 3)); c.restore(); },
    can(c, a) { const t = a.t; c.save(); c.rotate(.25 + sin(t * 2) * .07); c.strokeStyle = '#3A93B5'; c.lineWidth = 9; c.lineCap = 'round'; c.beginPath(); c.moveTo(44, 14); c.lineTo(80, -12); c.stroke(); c.beginPath(); c.arc(8, -20, 20, Math.PI * .95, Math.PI * 1.95); c.stroke(); shade(c, blob(20, 6, 64, 50, .74), '#5BB8D8', '#3A93B5', -4, -5); c.fillStyle = '#2F7F9E'; c.fill(oval(84, -15, 6, 13, -.7)); c.restore();
      for (let i = 0; i < 9; i++) { const q = (t * 1.5 + i / 9) % 1; c.fillStyle = `rgba(150,215,240,${1 - q * .5})`; c.beginPath(); c.arc(88 + q * 26 + (i % 3) * 5, -4 + q * q * 118, 4, 0, TAU); c.fill(); } },
    book(c, a) { c.save(); c.translate(0, -6); c.rotate(sin(a.t * 1.2) * .03); c.fillStyle = a.tone || '#3E8FD0'; c.fill(rr(-50, -34, 100, 64, 7)); c.fillStyle = 'rgba(0,0,0,.16)'; c.fillRect(-3, -34, 6, 64); c.fillStyle = 'rgba(255,255,255,.85)'; c.fill(rr(-40, -22, 30, 6, 3)); c.fill(rr(12, -22, 26, 6, 3)); c.fill(rr(12, -10, 18, 6, 3)); c.restore(); },
    glass(c) { c.save(); c.rotate(-.35); c.strokeStyle = WOOD; c.lineWidth = 11; c.lineCap = 'round'; c.beginPath(); c.moveTo(0, 22); c.lineTo(0, -22); c.stroke(); c.fillStyle = 'rgba(190,232,250,.55)'; c.beginPath(); c.arc(0, -54, 30, 0, TAU); c.fill(); c.strokeStyle = GOLD; c.lineWidth = 8; c.stroke(); c.strokeStyle = 'rgba(255,255,255,.9)'; c.lineWidth = 5; c.beginPath(); c.arc(0, -54, 19, 3.6, 4.6); c.stroke(); c.restore(); },
    coin(c, a) { c.save(); c.translate(0, -26); const s = Math.abs(Math.cos(a.t * 2.2)) * .75 + .25; c.scale(s, 1); c.fillStyle = GOLDD; c.fill(oval(3, 2, 24, 24)); c.fillStyle = GOLD; c.fill(oval(0, 0, 24, 24)); c.strokeStyle = '#FBE3A0'; c.lineWidth = 4; c.stroke(oval(0, 0, 16, 16)); c.fillStyle = LFD; c.fill(leaf(0, 11, 22, 7, 0)); c.restore(); },
    whistle(c) { c.save(); c.rotate(-.2); c.fillStyle = '#3E8FD0'; c.fill(oval(0, 0, 13, 13)); c.fill(rr(-30, -13, 32, 12, 3)); c.fillStyle = '#fff'; c.fill(oval(0, 0, 5, 5)); c.restore(); },
    cup(c, a) { c.fillStyle = '#F3F0E6'; c.beginPath(); c.moveTo(-20, -26); c.lineTo(20, -26); c.quadraticCurveTo(20, 10, 0, 10); c.quadraticCurveTo(-20, 10, -20, -26); c.fill(); c.fillStyle = '#7FB86A'; c.fill(oval(0, -26, 20, 5)); c.strokeStyle = 'rgba(255,255,255,.65)'; c.lineWidth = 4; c.lineCap = 'round'; [-7, 7].forEach((x, i) => { c.beginPath(); for (let k = 0; k < 8; k++) c.lineTo(x + sin(a.t * 3 + k * .8 + i) * 4, -36 - k * 4); c.stroke(); }); },
    key(c) { c.save(); c.rotate(-.5); c.strokeStyle = GOLD; c.lineWidth = 9; c.lineCap = 'round'; c.stroke(oval(0, -46, 15, 15)); c.beginPath(); c.moveTo(0, -31); c.lineTo(0, 16); c.moveTo(0, 14); c.lineTo(13, 14); c.moveTo(0, 0); c.lineTo(10, 0); c.stroke(); c.restore(); },
    gift(c) { shade(c, rr(-34, -46, 68, 58, 8), '#F2635B', '#CF463F', -5, -5); c.fillStyle = '#FFE3A0'; c.fillRect(-7, -46, 14, 58); c.fill(oval(-13, -54, 14, 9, .5)); c.fill(oval(13, -54, 14, 9, -.5)); },
    phone(c) { c.save(); c.rotate(-.12); c.fillStyle = '#1E2430'; c.fill(rr(-24, -62, 48, 82, 9)); c.fillStyle = '#BEE9DA'; c.fill(rr(-19, -56, 38, 70, 5)); c.restore(); },
    brush(c) { c.save(); c.rotate(.5); c.fillStyle = '#C98F55'; c.fill(rr(-5, -60, 10, 84, 5)); c.fillStyle = '#2A2E3A'; c.fill(leaf(0, -56, 34, 12, 0)); c.restore(); },
    flag(c, a) { c.strokeStyle = '#B98956'; c.lineWidth = 7; c.lineCap = 'round'; c.beginPath(); c.moveTo(0, 20); c.lineTo(0, -80); c.stroke(); c.fillStyle = '#34B082'; c.beginPath(); c.moveTo(2, -80); for (let i = 0; i <= 8; i++) c.lineTo(2 + i * 8, -80 + sin(a.t * 5 + i * .7) * i * .7); for (let i = 8; i >= 0; i--) c.lineTo(2 + i * 8, -44 + sin(a.t * 5 + i * .7) * i * .7); c.fill(); },
  };

  // ------------------------------------------------------------ the characters
  const DK = '#363D4B', DKD = '#262C38', X = {};
  const hold = (c, a, s, x, y) => { c.save(); c.translate(x, y); if (s < 0) c.scale(-1, 1); a.drawProp(c); c.restore(); };
  function arms(c, a, K, col, hand, front) { // a hand goes where the pose puts it; each arm is behind or in front of the body
    [-1, 1].forEach(s => { const q = s < 0 ? 'l' : 'r', P = a.v; if ((P[q + 'F'] > .5) !== front) return; const x = P[q + 'X'], y = P[q + 'Y'], mine = a.prop && a.propSide === s;
      if (mine && !a.propOver) hold(c, a, s, x, y); limb(c, s * K.sx, K.sy, x, y, s * P[q + 'B'], K.aw, col, hand, K.hr); if (mine && a.propOver) hold(c, a, s, x, y); });
  }
  function wings(c, a, K, front, base, dark, dy = 0, fat = 1) {
    [-1, 1].forEach(s => { const q = s < 0 ? 'l' : 'r', P = a.v; if ((P[q + 'F'] > .5) !== front) return; const x = P[q + 'X'], y = P[q + 'Y'], ox = x - s * K.sx, oy = y - K.sy - dy, len = Math.max(56, Math.hypot(ox, oy) + 18);
      if (a.prop && a.propSide === s) hold(c, a, s, x, y); c.save(); c.translate(s * K.sx, K.sy + dy); c.rotate(Math.atan2(oy, ox) + Math.PI / 2); const w = new Path2D(), f = 30 * fat; w.moveTo(0, 14); w.bezierCurveTo(-f * 1.1, 8, -f, -len * .7, -4, -len); w.bezierCurveTo(6, -len * 1.04, f, -len * .72, f * .9, -12); w.bezierCurveTo(f * .8, 8, 10, 16, 0, 14); shade(c, w, base, dark, -4, -4); c.restore(); });
  }
  const head = (c, a, x, y, fn) => { const P = a.v; c.save(); c.translate(x + P.hx, y + P.hy); c.rotate(P.hr); fn(P.lx, P.ly); c.restore(); };
  const each = fn => [-1, 1].forEach(fn), lift = (P, s) => s < 0 ? P.gl : P.gr;

  X.pan = { name: 'Pan', tone: '#34B082', h: 262, w: 210, sx: 62, sy: -104, aw: 34, hr: 20, face: -168, reach: 92, paw: DK, pose: { rest: [54, -58, 14, 1], down: [70, -40, 8, 1] },
    draw(c, a) { const P = a.v, st = P.st, up = st * 26;
      each(s => { c.fillStyle = DKD; c.fill(oval(s * L(60, 36, st), L(-24, -13, st) - lift(P, s), L(34, 31, st), L(31, 20, st), s * L(.25, 0, st))); if (st > .3) limb(c, s * 34, -50, s * 36, -16 - lift(P, s), 0, 38, DK); });
      c.translate(0, -up); arms(c, a, this, DK, DK, false);
      const b = pear(-134, -2, 118, 172); shade(c, b, '#FFFFFF', '#D5E2E4'); c.save(); c.clip(b); c.fillStyle = DK; c.fill(oval(0, -132, 98, 48)); c.restore();
      if (st < .9) each(s => { c.save(); c.globalAlpha *= 1 - st; c.translate(s * 62, -24 + up - lift(P, s)); c.rotate(s * .25); shade(c, oval(0, 0, 34, 31), DK, DKD, -4, -5); c.fillStyle = '#F6A9B4'; c.fill(oval(0, 5, 15, 12)); [-14, 0, 14].forEach((x, i) => c.fill(oval(x, -14 + (i === 1 ? -4 : 0), 5.5, 6))); c.restore(); });
      head(c, a, 0, -122, (x, y) => { c.translate(0, -56);
        each(s => { c.save(); c.translate(s * 74 - x * 5, -58 - y * 3); c.rotate(s * (.2 + P.ear * .5)); shade(c, oval(0, -8, 31, 30), DK, DKD, -4, -5); c.fillStyle = '#5B6475'; c.fill(oval(s * -2, -4, 15, 14)); c.restore(); });
        c.save(); c.translate(60 - x * 5, -66); c.rotate(.75 + P.ear * .8 + sin(a.t * 1.7) * .04); c.fillStyle = LF; c.fill(leaf(0, 0, 54, 15, 0)); c.strokeStyle = LFD; c.lineWidth = 3; c.lineCap = 'round'; c.beginPath(); c.moveTo(0, 0); c.lineTo(0, -42); c.stroke(); c.restore();
        const h = blob(0, 0, 208, 160, .64, .94, 1.04); shade(c, h, '#FFFFFF', '#D5E2E4'); const fx = x * 13, fy = y * 9; c.save(); c.clip(h); each(s => { c.fillStyle = DK; c.fill(oval(s * 47 + fx, 8 + fy, 31, 37, s * .5)); }); c.restore();
        eyes(c, a, 42, fx * 1.12, 6 + fy * 1.1, 17.5, 20.5, { skin: DK, line: '#fff', pupil: .76, line2: 'rgba(255,255,255,.28)' }); brows(c, a, 46, fx, -38 + fy, 15, '#4A5364');
        cheeks(c, a, fx * .8, 40 + fy, 80); const nx = fx * 1.35, ny = 32 + fy * 1.3; c.fillStyle = DKD; c.beginPath(); c.moveTo(nx - 13, ny - 5); c.quadraticCurveTo(nx, ny - 12, nx + 13, ny - 5); c.quadraticCurveTo(nx + 10, ny + 9, nx, ny + 9); c.quadraticCurveTo(nx - 10, ny + 9, nx - 13, ny - 5); c.fill(); c.fillStyle = 'rgba(255,255,255,.5)'; c.fill(oval(nx - 4, ny - 4, 4, 2.4)); mouth(c, a, nx, ny + 17, 15); });
      arms(c, a, this, DK, DK, true); } };

  X.take = { name: 'Take', tone: '#7CC658', h: 292, w: 176, sx: 66, sy: -84, aw: 20, hr: 14, face: -112, reach: 74, paw: '#8CD266',
    draw(c, a) { const P = a.v; each(s => { const l = lift(P, s); limb(c, s * 30, -30, s * 32, -10 - l, 0, 22, '#2E8049'); c.fillStyle = '#2E8049'; c.fill(oval(s * 37, -8 - l, 22, 12)); });
      c.translate(0, -14); arms(c, a, this, '#8CD266', '#8CD266', false);
      c.save(); c.translate(P.hx * .5, 0); const tip = P.hx * .6 + P.hr * 60, p = new Path2D(); p.moveTo(tip, -238); p.bezierCurveTo(20 + tip * .7, -214, 80, -146, 84, -78); p.bezierCurveTo(87, -24, 52, 0, 0, 0); p.bezierCurveTo(-52, 0, -87, -24, -84, -78); p.bezierCurveTo(-80, -146, -20 + tip * .7, -214, tip, -238); p.closePath();
      each(s => { c.save(); c.translate(tip, -228); c.rotate(s * (.75 + P.ear * .5) + P.hr * 1.4 + sin(a.t * 2 + s) * .04); c.fillStyle = s < 0 ? LF : '#5FCB78'; c.fill(leaf(0, 6, 62, 19, 0)); c.strokeStyle = 'rgba(20,90,50,.35)'; c.lineWidth = 3; c.beginPath(); c.moveTo(0, 0); c.lineTo(0, -44); c.stroke(); c.restore(); });
      shade(c, p, '#B4E67E', '#86CB5B'); c.save(); c.clip(p); c.fillStyle = '#7CC658'; c.beginPath(); c.moveTo(-90, -260); c.lineTo(90, -260); c.lineTo(90, -172); c.quadraticCurveTo(40, -196, 0, -158); c.quadraticCurveTo(-40, -196, -90, -172); c.fill();
      c.fillStyle = '#44A860'; c.beginPath(); c.moveTo(-96, -92); c.quadraticCurveTo(-34, -66, 26, 10); c.lineTo(-96, 10); c.fill(); c.fillStyle = '#36914F'; c.beginPath(); c.moveTo(96, -92); c.quadraticCurveTo(34, -66, -26, 10); c.lineTo(96, 10); c.fill(); c.strokeStyle = 'rgba(255,255,255,.22)'; c.lineWidth = 4; [[0, 0], [16, 14]].forEach(q => { c.beginPath(); c.moveTo(92, -70 + q[1]); c.quadraticCurveTo(44, -44 + q[1], 4 + q[0], 6); c.stroke(); }); c.restore(); c.restore();
      const fx = P.lx * 11 + P.hx * .6, fy = P.ly * 7 + P.hy * .5; eyes(c, a, 27, fx, -112 + fy, 19, 23, { skin: '#A3DB70', pupil: .72 }); brows(c, a, 30, fx, -146 + fy, 13, '#3C7D3A', 7); cheeks(c, a, fx * .8, -86 + fy, 52, '#FF9A86', 11);
      mouth(c, a, fx * 1.2, -88 + fy * 1.2, 14, { teeth: 1 }); arms(c, a, this, '#8CD266', '#8CD266', true); } };

  X.fuku = { name: 'Fuku', tone: '#5C68B8', h: 268, w: 200, sx: 82, sy: -112, aw: 30, hr: 17, face: -134, reach: 74, paw: '#845635', pose: { belly: [80, -44, 0, 1] },
    draw(c, a) { const P = a.v, B = '#A9764F', D = '#845635'; each(s => { const l = lift(P, s); c.strokeStyle = '#F0A03C'; c.lineWidth = 11; c.lineCap = 'round'; [-13, 0, 13].forEach(x => { c.beginPath(); c.moveTo(s * 34, -12 - l); c.lineTo(s * 34 + x, -4 - l); c.stroke(); }); });
      c.translate(0, -8); wings(c, a, this, false, D, '#6D4429'); const b = blob(0, -92, 184, 184, .66, .92, 1.04); shade(c, b, B, D); c.save(); c.clip(b); c.fillStyle = '#F5E3C4'; c.fill(oval(0, -28, 62, 60)); c.strokeStyle = '#D9B688'; c.lineWidth = 6; c.lineCap = c.lineJoin = 'round'; for (let r = 0; r < 3; r++) for (let i = -2; i <= 1; i++) { const x = i * 24 + (r % 2) * 12 + 6, y = -50 + r * 20; c.beginPath(); c.moveTo(x - 8, y); c.lineTo(x, y + 6); c.lineTo(x + 8, y); c.stroke(); } c.restore();
      head(c, a, 0, -98, (x, y) => { c.translate(0, -28); const fx = x * 12, fy = y * 8; each(s => { c.fillStyle = D; c.fill(tri(s * 62 - x * 4, -30, 48, 60, s * (.7 - P.ba * .3 + P.ear * .4), 8)); });
        c.fillStyle = '#FFF3DC'; each(s => c.fill(oval(s * 38 + fx, fy, 45, 45))); eyes(c, a, 36, fx * 1.15, fy * 1.1, 29, 31, { skin: '#C9936A', pupil: .66, lid: .16 });
        const bx = fx * 1.5, by = 24 + fy * 1.3, op = Math.max(P.mo, a.talk) * 14; if (op > 1) { c.fillStyle = '#C97A22'; c.beginPath(); c.moveTo(bx - 9, by + 2); c.quadraticCurveTo(bx, by + 14 + op * 1.5, bx + 9, by + 2); c.fill(); } c.fillStyle = '#F0A03C'; c.beginPath(); c.moveTo(bx - 13, by - 8); c.quadraticCurveTo(bx, by - 16, bx + 13, by - 8); c.quadraticCurveTo(bx + 6, by + 8, bx, by + 12); c.quadraticCurveTo(bx - 6, by + 8, bx - 13, by - 8); c.fill(); cheeks(c, a, fx, 34 + fy, 72, '#F58C7A', 11);
        c.save(); c.translate(-x * 5, -44); const sw = P.cap, hat = new Path2D(); hat.moveTo(-62, 4); hat.quadraticCurveTo(-46, -62, 14, -74); hat.quadraticCurveTo(70 + sw * 30, -78, 96 + sw * 40, -22 + Math.abs(sw) * 10); hat.quadraticCurveTo(66 + sw * 20, -42, 58, 6); hat.closePath(); shade(c, hat, '#5C68B8', '#454F98', -5, -5); c.save(); c.clip(hat); c.fillStyle = '#F7D774'; [[-14, -30, 6], [22, -48, 5], [34, -16, 5], [-34, -10, 4]].forEach(q => c.fill(oval(q[0], q[1], q[2], q[2]))); c.restore(); c.fillStyle = '#F6F2E8'; c.fill(oval(97 + sw * 40, -14 + Math.abs(sw) * 10, 15, 15)); c.fill(rr(-72, -6, 144, 21, 10)); c.restore(); });
      wings(c, a, this, true, D, '#6D4429'); } };

  X.chochin = { name: 'Chōchin', tone: '#F0593E', h: 262, w: 190, sx: 74, sy: -112, aw: 13, hr: 13, face: -122, reach: 70, paw: '#33272B',
    draw(c, a) { const P = a.v, g = a.glow, K = '#33272B'; c.translate(0, -14 + sin(a.t * 1.6) * 5); c.save(); c.translate(0, -226); c.rotate(sin(a.t * 1.3) * .035 - P.hx * .004); c.translate(0, 226);
      if (g > .01) { const r = c.createRadialGradient(0, -118, 40, 0, -118, 190); r.addColorStop(0, `rgba(255,186,90,${.55 * g})`); r.addColorStop(1, 'rgba(255,186,90,0)'); c.fillStyle = r; c.fill(oval(0, -118, 190, 190)); }
      c.strokeStyle = K; c.lineWidth = 7; c.lineCap = 'round'; c.beginPath(); c.arc(0, -212, 22, Math.PI, 0); c.stroke(); arms(c, a, this, K, K, false);
      c.save(); c.translate(0, -26); c.rotate(-P.hx * .01 + sin(a.t * 1.6 + 1) * .12); c.strokeStyle = GOLDD; c.lineWidth = 5; c.beginPath(); c.moveTo(0, 0); c.lineTo(0, 14); c.stroke(); const ts = new Path2D(); ts.moveTo(-8, 18); ts.lineTo(-14, 44); ts.quadraticCurveTo(0, 50, 14, 44); ts.lineTo(8, 18); ts.closePath(); shade(c, ts, '#F0593E', '#C73B25', -3, -3); c.fillStyle = GOLD; c.fill(oval(0, 14, 9, 7)); c.restore();
      const b = blob(0, -120, 176, 172, .7); shade(c, b, g > .5 ? '#FF7350' : '#E2573E', g > .5 ? '#EB4E30' : '#BE3E2A', -8, -8); c.save(); c.clip(b); if (g > .01) { const r = c.createRadialGradient(0, -110, 8, 0, -110, 96); r.addColorStop(0, `rgba(255,226,150,${.6 * g})`); r.addColorStop(1, 'rgba(255,200,110,0)'); c.fillStyle = r; c.fillRect(-100, -220, 200, 200); } c.strokeStyle = 'rgba(120,20,10,.2)'; c.lineWidth = 4; for (let i = -3; i <= 3; i++) { const y = -120 + i * 25; c.beginPath(); c.moveTo(-96, y - 4); c.quadraticCurveTo(0, y + 9, 96, y - 4); c.stroke(); } c.restore();
      c.fillStyle = K; c.fill(rr(-52, -216, 104, 22, 9)); c.fill(rr(-46, -46, 92, 20, 9)); c.fillStyle = GOLD; c.fillRect(-52, -199, 104, 5); c.fillRect(-46, -46, 92, 5);
      const fx = P.lx * 13 + P.hx * .4, fy = P.ly * 9 + P.hy * .3; eyes(c, a, 32, fx, -132 + fy, 20, 24, { skin: g > .5 ? '#FF8E60' : '#E2573E', pupil: .72 }); brows(c, a, 35, fx, -168 + fy, 15, K, 9); cheeks(c, a, fx * .8, -104 + fy, 58, '#FFC2A8', 13); mouth(c, a, fx * 1.2, -106 + fy * 1.2, 18, { teeth: 1 }); arms(c, a, this, K, K, true); c.restore(); } };

  X.kon = { name: 'Kon', tone: '#F08A3C', h: 288, w: 214, sx: 40, sy: -98, aw: 24, hr: 15, face: -166, reach: 84, paw: '#4A3330',
    draw(c, a) { const P = a.v, O = '#F28B3E', D = '#D26A22', W = '#FFF4E6', S = '#4A3330';
      c.save(); c.translate(34, -26); c.rotate(P.tail * .5 + sin(a.t * 1.5) * .06); const t = new Path2D(); t.moveTo(0, 14); t.bezierCurveTo(70, 26, 108, -20, 92, -78); t.bezierCurveTo(82, -114, 52, -118, 48, -92); t.bezierCurveTo(46, -58, 24, -40, -8, -26); t.closePath(); shade(c, t, O, D, -6, -6); c.save(); c.clip(t); c.fillStyle = W; c.beginPath(); c.moveTo(30, -130); c.lineTo(120, -130); c.lineTo(112, -62); c.lineTo(94, -76); c.lineTo(80, -58); c.lineTo(66, -74); c.lineTo(42, -60); c.fill(); c.restore(); c.restore();
      arms(c, a, this, S, S, false); const b = pear(-122, -2, 76, 128); shade(c, b, O, D); c.save(); c.clip(b); c.fillStyle = W; c.beginPath(); c.moveTo(-34, -130); c.quadraticCurveTo(-30, -50, 0, -34); c.quadraticCurveTo(30, -50, 34, -130); c.fill(); c.restore(); each(s => { c.fillStyle = S; c.fill(oval(s * 30, -10 - lift(P, s), 25, 14)); });
      head(c, a, 0, -112, (x, y) => { c.translate(0, -54); const fx = x * 13, fy = y * 9; each(s => { c.save(); c.translate(s * 58 - x * 5, -34 - y * 3); c.rotate(s * (.3 + P.ear * .5)); const e = tri(0, 0, 62, 82, 0, 9); c.fillStyle = s < 0 ? O : D; c.fill(e); c.save(); c.clip(e); c.fillStyle = S; c.fillRect(-40, -96, 80, 34); c.restore(); c.fillStyle = W; c.fill(tri(0, 2, 32, 44, 0, 6)); c.restore(); });
        const h = new Path2D(); h.moveTo(0, -62); h.bezierCurveTo(56, -62, 92, -40, 100, 6); h.bezierCurveTo(88, 26, 62, 34, 40, 50); h.bezierCurveTo(24, 62, 12, 68, 0, 68); h.bezierCurveTo(-12, 68, -24, 62, -40, 50); h.bezierCurveTo(-62, 34, -88, 26, -100, 6); h.bezierCurveTo(-92, -40, -56, -62, 0, -62); shade(c, h, O, D); c.save(); c.clip(h); c.fillStyle = W; each(s => { c.beginPath(); c.moveTo(s * 112, 6); c.bezierCurveTo(s * 70, -6, s * 44 + fx * .6, 14, s * 14 + fx, 34 + fy); c.lineTo(0, 90); c.lineTo(s * 112, 70); c.fill(); }); c.fill(oval(fx * 1.1, 46 + fy, 25, 26)); c.restore();
        eyes(c, a, 40, fx, fy, 18, 21, { skin: O, pupil: .72, tilt: .16, lid: .06 }); brows(c, a, 42, fx, -32 + fy, 14, W, 9); cheeks(c, a, fx * .8, 26 + fy, 66, '#FFA38A', 12); const nx = fx * 1.5, ny = 32 + fy * 1.4; nose(c, nx, ny, 11, 8, '#33232A'); mouth(c, a, nx, ny + 14, 13); }); arms(c, a, this, S, S, true); } };

  X.poko = { name: 'Poko', tone: '#3E6FA8', h: 278, w: 226, sx: 74, sy: -108, aw: 28, hr: 18, face: -168, reach: 86, paw: '#4E3D34',
    draw(c, a) { const P = a.v, B = '#A3876E', D = '#806651', M = '#4E3D34', W = '#F7EAD2';
      c.save(); c.translate(-66, -30); c.rotate(-.35 - P.tail * .6 + sin(a.t * 1.4) * .04); const t = blob(-26, -14, 78, 48, .62); shade(c, t, B, D, -4, -5); c.save(); c.clip(t); c.fillStyle = M; [-50, -24].forEach(x => c.fillRect(x, -50, 13, 80)); c.restore(); c.restore();
      each(s => { c.fillStyle = M; c.fill(oval(s * 44, -11 - lift(P, s), 32, 16)); }); arms(c, a, this, M, M, false);
      const b = blob(0, -72, 184, 144, .66, .8, 1.02); shade(c, b, B, D); c.save(); c.clip(b); c.fillStyle = W; c.fill(oval(0, -78, 60, 50));
      c.fillStyle = '#3E6FA8'; c.beginPath(); c.moveTo(-100, -62); c.quadraticCurveTo(0, -48, 100, -62); c.lineTo(100, 10); c.lineTo(-100, 10); c.fill(); c.fillStyle = '#335C8E'; c.beginPath(); c.moveTo(-100, -62); c.quadraticCurveTo(0, -48, 100, -62); c.lineTo(100, -52); c.quadraticCurveTo(0, -38, -100, -52); c.fill(); c.strokeStyle = W; c.lineWidth = 6; c.stroke(oval(0, -24, 15, 15)); c.fillStyle = W; c.fill(leaf(0, -15, 19, 7, 0)); c.restore();
      head(c, a, 0, -126, (x, y) => { c.translate(0, -44); const fx = x * 12, fy = y * 8; // the straw hat hangs behind his head
        c.save(); c.translate(-x * 7, -16); shade(c, oval(0, 0, 116, 62), '#EBC987', '#CFA55B', -4, -6); c.strokeStyle = 'rgba(150,105,45,.35)'; c.lineWidth = 3; [100, 82].forEach(r => c.stroke(oval(0, 0, r, r * .52))); c.restore();
        each(s => { c.save(); c.translate(s * 66 - x * 4, -40); c.rotate(s * (.35 + P.ear * .4)); shade(c, oval(0, 0, 24, 25), B, D, -3, -4); c.fillStyle = M; c.fill(oval(0, 3, 12, 13)); c.restore(); }); const h = blob(0, 0, 186, 128, .62, .9, 1.02); shade(c, h, B, D); c.save(); c.clip(h); c.fillStyle = W; c.fill(oval(fx * .7, 40 + fy, 74, 42)); c.fillStyle = M; each(s => { c.beginPath(); c.moveTo(s * 14 + fx, -10 + fy); c.bezierCurveTo(s * 40 + fx, -36 + fy, s * 88 + fx, -8 + fy, s * 92 + fx, 34 + fy); c.bezierCurveTo(s * 66 + fx, 40 + fy, s * 24 + fx, 34 + fy, s * 14 + fx, -10 + fy); c.fill(); }); c.restore();
        eyes(c, a, 40, fx * 1.1, 4 + fy, 17, 20, { skin: M, line: '#FFF4E0', pupil: .7, line2: 'rgba(255,255,255,.25)' }); brows(c, a, 42, fx, -34 + fy, 14, W, 9); cheeks(c, a, fx, 40 + fy, 70, '#FF9C8C', 12); const nx = fx * 1.45, ny = 26 + fy * 1.3; nose(c, nx, ny, 15, 11, '#33262A'); mouth(c, a, nx, ny + 17, 16);
        c.save(); c.translate(fx * -.3, -60); c.rotate(-.35 + P.cap * .5); c.fillStyle = LF; c.fill(leaf(0, 6, 46, 20, 0)); c.strokeStyle = LFD; c.lineWidth = 3; c.lineCap = 'round'; c.beginPath(); c.moveTo(0, 8); c.lineTo(0, -28); c.stroke(); c.restore(); }); arms(c, a, this, M, M, true); } };

  X.toki = { name: 'Toki', tone: '#E9554B', h: 292, w: 200, sx: 50, sy: -112, aw: 26, hr: 15, face: -178, reach: 78, paw: '#F1E9D8',
    draw(c, a) { const P = a.v, W = '#FFFDF6', D = '#E4DCCB'; [[-1.5, '#2F8F7A', 104], [-1.14, '#3FBF8F', 120], [-.8, GOLD, 112], [-.5, '#E9554B', 92]].forEach((q, i) => { c.save(); c.translate(-44, -74); c.rotate(q[0] + P.tail * .35 + sin(a.t * 1.6 + i * .5) * .035); c.fillStyle = q[1]; const f = new Path2D(); f.moveTo(-14, 6); f.bezierCurveTo(-26, -q[2] * .5, -22, -q[2] * .95, 8, -q[2]); f.bezierCurveTo(28, -q[2] * .82, 18, -q[2] * .3, 14, 6); c.fill(f); c.restore(); });
      each(s => { const l = lift(P, s); c.strokeStyle = '#EFA430'; c.lineWidth = 10; c.lineCap = c.lineJoin = 'round'; c.beginPath(); c.moveTo(s * 24, -46); c.lineTo(s * 26, -10 - l); [-15, 1, 15].forEach(q => { c.moveTo(s * 26, -10 - l); c.lineTo(s * 26 + q, -4 - l); }); c.stroke(); });
      c.translate(0, -30); wings(c, a, this, false, '#F1E9D8', '#D8CDB6', 26, .88); shade(c, pear(-150, 0, 96, 150), W, D);
      head(c, a, 0, -118, (x, y) => { c.translate(0, -46); const fx = x * 12, fy = y * 8; c.fillStyle = '#E9554B'; c.save(); c.translate(-x * 4, -44); c.rotate(P.ear * .15 + sin(a.t * 2.2) * .02); [[-26, 4, 19, 24, -.4], [0, -8, 21, 32, 0], [27, 4, 17, 22, .45]].forEach(q => c.fill(oval(...q))); c.restore();
        c.save(); c.fillStyle = '#3E8FD0'; c.translate(-62, -32); c.rotate(-.5 + P.tail * .4 + sin(a.t * 3) * .08); c.fill(rr(-36, -4, 38, 10, 3)); c.rotate(.55); c.fill(rr(-34, -2, 36, 10, 3)); c.restore();
        const h = blob(0, 0, 136, 118, .62); shade(c, h, W, D); c.save(); c.clip(h); c.fillStyle = '#3E8FD0'; c.fillRect(-80, -42, 160, 16); c.fillStyle = '#fff'; c.fill(oval(fx, -34, 6, 6)); c.restore();
        eyes(c, a, 31, fx, 4 + fy, 17, 21, { skin: W, pupil: .68, line2: 'rgba(120,100,70,.4)' }); brows(c, a, 32, fx, -22 + fy, 14, '#5B4A3A', 9); cheeks(c, a, fx, 28 + fy, 50, '#FF9C8C', 10); const bx = fx * 1.5, by = 28 + fy * 1.3, op = Math.max(P.mo, a.talk) * 20;
        c.fillStyle = '#E9554B'; each(s => c.fill(oval(bx + s * 8, by + 25 + op * .8, 9, 14))); if (op > 1) { c.fillStyle = '#5B1E2D'; c.beginPath(); c.moveTo(bx - 17, by + 2); c.lineTo(bx + 17, by + 2); c.lineTo(bx, by + 16 + op * .9); c.fill(); c.fillStyle = '#E08E1E'; c.beginPath(); c.moveTo(bx - 14, by + 5 + op * .5); c.quadraticCurveTo(bx, by + 24 + op, bx + 14, by + 5 + op * .5); c.quadraticCurveTo(bx, by + 12 + op * .7, bx - 14, by + 5 + op * .5); c.fill(); } c.fillStyle = '#F5AE35'; c.beginPath(); c.moveTo(bx - 21, by); c.quadraticCurveTo(bx, by - 23, bx + 21, by); c.quadraticCurveTo(bx + 12, by + 14, bx, by + 15); c.quadraticCurveTo(bx - 12, by + 14, bx - 21, by); c.fill(); if (op <= 1) { c.strokeStyle = 'rgba(150,85,10,.5)'; c.lineWidth = 3.5; c.lineCap = 'round'; c.beginPath(); c.moveTo(bx - 17, by + 2); c.quadraticCurveTo(bx, by + 2 + P.mc * 9, bx + 17, by + 2); c.stroke(); } });
      wings(c, a, this, true, '#F1E9D8', '#D8CDB6', 26, .88); } };

  X.yuzu = { name: 'Yuzu', tone: '#C08A55', h: 226, w: 240, sx: 66, sy: -70, aw: 28, hr: 16, face: -126, reach: 66, paw: '#8A5B34',
    draw(c, a) { const P = a.v, B = '#C68F59', D = '#9C6A3B', M = '#8A5B34'; each(s => { c.fillStyle = '#6E4626'; c.fill(oval(s * 52, -10 - lift(P, s), 27, 13)); }); arms(c, a, this, D, M, false);
      const b = blob(0, -66, 206, 132, .76, .94, 1); shade(c, b, B, D); c.save(); c.clip(b); c.fillStyle = '#DCAE7B'; c.fill(oval(0, -14, 66, 48)); c.restore();
      head(c, a, 0, -96, (x, y) => { c.translate(0, -38); const fx = x * 10, fy = y * 7; each(s => { c.save(); c.translate(s * 58 - x * 5, -44); c.rotate(s * (.4 + P.ear * .5)); c.fillStyle = D; c.fill(oval(0, 0, 14, 17)); c.fillStyle = '#6E4626'; c.fill(oval(0, 3, 7, 9)); c.restore(); });
        const h = blob(0, 0, 162, 118, .78, .88, 1.02); shade(c, h, B, D); c.save(); c.clip(h); c.fillStyle = '#A8713F'; c.fill(blob(fx, 34 + fy, 112, 66, .74)); c.restore(); eyes(c, a, 48, fx, -14 + fy, 16, 18, { skin: '#A97643', pupil: .78, lid: .2, line: '#3A2415', white: '#FFF7EA' }); brows(c, a, 50, fx, -40 + fy, 13, '#6E4626'); cheeks(c, a, fx, 12 + fy, 66, '#FF9C8C', 12); const nx = fx * 1.4, ny = 14 + fy * 1.3; c.fillStyle = '#4A2D18'; c.fill(blob(nx, ny, 50, 26, .7)); c.fillStyle = '#2B1A0F'; each(s => c.fill(oval(nx + s * 11, ny + 1, 4.5, 5.5, s * .4))); mouth(c, a, nx, ny + 25, 15, { ink: '#2B1A0F' });
        c.save(); c.translate(-x * 6 + P.cap * 30, -56 + Math.abs(P.cap) * 8); c.rotate(P.cap * 1.1); shade(c, oval(0, -20, 27, 24), '#FFD54A', '#EDB01F', -4, -5); c.fillStyle = 'rgba(255,255,255,.6)'; c.fill(oval(-9, -29, 6, 4, -.5)); c.fillStyle = '#6E4626'; c.fill(rr(-2.5, -50, 5, 10, 2)); c.fillStyle = LF; c.fill(leaf(1, -44, 28, 9, 1.15)); c.restore(); }); arms(c, a, this, D, M, true);
      if (a.tub > .02) { c.save(); c.translate(0, (1 - a.tub) * 80); c.globalAlpha *= a.tub; const w = new Path2D(); w.moveTo(-146, -66); w.lineTo(146, -66); w.lineTo(126, 8); w.quadraticCurveTo(0, 18, -126, 8); w.closePath(); shade(c, w, '#D9A866', '#B98242', -5, -6); c.save(); c.clip(w); c.strokeStyle = 'rgba(110,65,20,.28)'; c.lineWidth = 3; for (let i = -4; i <= 4; i++) { c.beginPath(); c.moveTo(i * 33, -70); c.lineTo(i * 29, 20); c.stroke(); } c.fillStyle = '#7A5230'; c.fillRect(-160, -46, 320, 8); c.fillRect(-160, -12, 320, 8); c.restore(); c.fillStyle = '#BFE6EE'; c.fill(oval(0, -67, 144, 15)); c.fillStyle = 'rgba(255,255,255,.7)'; [[-60, 1], [30, 2], [86, 3]].forEach(q => c.fill(oval(q[0] + sin(a.t + q[1]) * 5, -66, 20, 3.4))); c.restore(); } } };

  X.kuro = { name: 'Kuro', tone: '#7A62B8', h: 262, w: 200, sx: 46, sy: -92, aw: 24, hr: 15, face: -156, reach: 80, paw: '#3C3F58',
    draw(c, a) { const P = a.v, B = '#3A3D57', D = '#292B42'; const s1 = sin(a.t * 1.15), s2 = sin(a.t * 1.15 + 1.1), k = 1 + P.tail; c.strokeStyle = D; c.lineWidth = 21; c.lineCap = 'round'; c.beginPath(); c.moveTo(42, -16); c.bezierCurveTo(104, -6, 118 + s1 * 6 * k, -52, 96 + s1 * 9 * k, -84); c.quadraticCurveTo(82 + s2 * 14 * k, -112, 104 + s2 * 22 * k, -130); c.stroke();
      arms(c, a, this, B, '#474A66', false); shade(c, pear(-126, 0, 82, 140), B, D); each(s => shade(c, oval(s * 26, -10 - lift(P, s), 25, 14), '#474A66', D, -2, -4));
      c.save(); c.translate(P.hx * .5, -104); c.fillStyle = '#E9554B'; c.fill(rr(-44, -8, 88, 15, 7)); c.restore();
      head(c, a, 0, -110, (x, y) => { c.translate(0, -44); const fx = x * 12, fy = y * 8; each(s => { c.save(); c.translate(s * 54 - x * 5, -32 - y * 3); c.rotate(s * (.28 + P.ear * .6)); c.fillStyle = s < 0 ? B : D; c.fill(tri(0, 0, 58, 64, 0, 8)); c.fillStyle = '#9A7BD0'; c.fill(tri(0, 2, 32, 36, 0, 6)); c.restore(); }); const h = blob(0, 0, 186, 122, .64, .92, 1.03); shade(c, h, B, D);
        eyes(c, a, 42, fx, fy, 24, 25, { skin: B, white: '#F6D860', pupil: .42, pupilH: .86, lid: .34, tilt: -.1, line: '#F6D860', line2: 'rgba(0,0,0,.35)' }); brows(c, a, 42, fx, -34 + fy, 15, '#7D80A3'); cheeks(c, a, fx, 28 + fy, 70, '#C77BB0', 11); const nx = fx * 1.45, ny = 24 + fy * 1.3; c.fillStyle = '#E79AB4'; c.beginPath(); c.moveTo(nx - 8, ny - 4); c.lineTo(nx + 8, ny - 4); c.quadraticCurveTo(nx, ny + 8, nx - 8, ny - 4); c.fill(); mouth(c, a, nx, ny + 12, 13, { ink: '#D5D8EA', th: 4 });
        c.strokeStyle = 'rgba(210,214,235,.55)'; c.lineWidth = 3; c.lineCap = 'round'; each(s => each(q => { c.beginPath(); c.moveTo(s * 66 + fx, 24 + q * 7 + fy); c.lineTo(s * 104 + fx * .6, 20 + q * 13 + fy); c.stroke(); })); });
      c.save(); c.translate(P.hx * .5, -90); c.rotate(P.cap * .8); shade(c, oval(0, 4, 14, 14), GOLD, GOLDD, -3, -3); c.fillStyle = '#7A5312'; c.fillRect(-10, 5, 20, 3); c.fill(oval(0, 11, 3, 3)); c.restore(); arms(c, a, this, B, '#474A66', true); } };

  // ------------------------------------------------------------ where hands can be: names, the same for everybody
  function hands(K, n, s) { if (K.pose && K.pose[n]) { const q = K.pose[n]; return [s * q[0], q[1], q[2], q[3]]; } const S = K.sx, Y = K.sy, R = K.reach, f = K.face, w = K.w / 2, o = {
    rest: [S * .86, Y + R * .62, 10, 0], belly: [S * .3, Y + R * .52, 22, 1], hip: [S * 1.02, Y + R * .6, 34, 0], up: [w * .98, Y - R * .92, -10, 0], out: [w * 1.12, Y - R * .02, -8, 0],
    wave: [w * 1.06, Y - R * .72, -16, 0], chin: [S * .34, f + 58, 26, 1], mouth: [S * .2, f + 62, 26, 1], face: [w * .74, f + 40, 20, 1], ears: [w * .86, f - 34, 18, 1], heart: [S * .16, Y + R * .3, 26, 1], front: [S * .56, Y + R * .3, 24, 1],
    hold: [w * .82, Y + R * .12, 18, 1], point: [w * 1.3, Y - R * .2, -4, 1], floor: [w * .8, -6, 4, 1], book: [S * .5, Y + R * .42, 26, 1], lean: [w * 1.2, Y - R * .34, -6, 1], climb: [S * .1, Y - R * .3, 20, 1], climbLow: [S * .1, Y + R * .3, 20, 1], shrug: [w * 1.04, Y + R * .18, 26, 0], down: [S * 1.1, Y + R * .86, 6, 0] }[n] || [S, Y + R * .6, 10, 0];
    return [s * o[0], o[1], o[2], o[3]]; }

  // ------------------------------------------------------------ moods
  const REST = { x: 0, y: 0, r: 0, sq: 0, st: 0, hx: 0, hy: 0, hr: 0, lx: 0, ly: 0, lid: 0, joy: 0, nap: 0, low: 0, wide: 0, by: 0, ba: 0, bo: 0, mw: 1, mo: 0, mc: .8, ms: 0, bl: .7, ear: 0, tail: 0, cap: 0, gl: 0, gr: 0, yaw: 0, up: 0 };
  const MOOD = {
    calm: {}, happy: { mc: 1.1, mw: 1.1, low: .35, bl: 1 }, joy: { joy: 1, mo: .62, mw: 1.25, mc: 1, bl: 1 }, smile: { joy: 1, mc: 1.1, mw: 1.1, bl: 1 }, sad: { mc: -.8, mw: .8, ba: -.55, bo: 1, by: .3, ear: .9, lid: .2, ly: .5, hr: .04, bl: .35 },
    strict: { ba: .62, bo: 1, mc: -.45, mw: .8, lid: .18, bl: .3 }, sleepy: { lid: .55, mc: .2, mw: .7, hr: .06, hy: 6 }, sleep: { nap: 1, mc: .4, mw: .55, mo: .12, hr: .13, hy: 12, bl: .9, ear: .35 }, think: { lx: .7, ly: -.9, bo: 1, by: .6, ba: -.1, mc: -.1, mw: .55, ms: .8, hr: -.07 },
    shy: { bl: 1.3, lx: -.7, ly: .5, mc: .8, mw: .6, hr: .1, low: .3 }, shock: { wide: 1, mo: .55, mw: .62, mc: .1, by: 1, bo: 1, ear: -.5, sq: -.07 }, smug: { lid: .42, mc: .6, ms: 1.1, bo: 1, by: .4, ba: .12, lx: .35 }, love: { joy: 1, mc: 1.2, mw: 1.1, bl: 1.4 }, effort: { ba: .5, bo: 1, lid: .35, mo: .16, mw: 1.1, mc: -.3, bl: 1.3 }, proud: { joy: 1, mc: .9, hy: -5, hr: -.05, bl: 1.1 }, flat: { mc: .02, lid: .4, mw: .8, bl: .2 },
  };
  // ------------------------------------------------------------ actions: a mood, two hands, a thing to hold, and what moves over time.
  // P holds the targets: rX rY lX lY are the hands, lx ly the look, y the jump, sq the squash, gl gr the feet.
  const star = a => { if (a.burst < a.t - .5) { a.burst = a.t; a.puff('star', 3); } }, every = (a, s, k) => { if (a.t - a.zz > s) { a.zz = a.t; a.puff(k, 1); } };
  const ACT = {
    idle: {},
    wave: { m: 'joy', r: 'wave', f(a, t, P) { P.rX += sin(t * 9) * 16; P.rY += Math.cos(t * 9) * 5; P.hr += sin(t * 4.5) * .05; P.r = sin(t * 4.5) * .025; } },
    cheer: { m: 'joy', l: 'up', r: 'up', st: 1, f(a, t, P) { const q = (t * 1.5) % 1, j = q < .18 ? 0 : Math.max(0, sin((q - .18) * Math.PI / .82)); P.y = -j * 46; P.sq = q < .18 ? sin(q / .18 * Math.PI) * .16 : -j * .05; P.ear = q < .5 ? -.5 : .5; if (q < .05) star(a); } },
    hop: { m: 'joy', l: 'out', r: 'out', st: 1, f(a, t, P) { const q = (t * 1.9) % 1; P.y = -Math.max(0, sin(q * Math.PI)) * 24; P.sq = q < .12 || q > .9 ? .09 : -.02; P.r = sin(t * 6) * .05; } },
    joyful: { m: 'joy', l: 'out', r: 'out', f(a, t, P) { P.r = sin(t * 14) * .05 * Math.max(0, 1 - t); } },
    sleep: { m: 'sleep', l: 'belly', r: 'belly', f(a, t, P) { P.sq = sin(t * 1.5) * .022; P.hy += sin(t * 1.5) * 3; P.mo = .1 + Math.max(0, sin(t * 1.5)) * .14; every(a, 1.5, 'z'); } },
    think: { m: 'think', r: 'chin', f(a, t, P) { P.lx = sin(t * .8) > 0 ? .7 : -.7; P.hr = P.lx * -.09; } },
    strict: { m: 'strict', l: 'hip', r: 'hip', st: 1, f(a, t, P) { P.gr = Math.max(0, sin(t * 7)) * 7; } },
    sad: { m: 'sad', f(a, t, P) { P.hy += 5 + sin(t * 1.2) * 2; } },
    shy: { m: 'shy', l: 'heart', r: 'heart', f(a, t, P) { P.r = sin(t * 2) * .03; P.lx += sin(t * 1.3) * .4; } },
    love: { m: 'love', l: 'heart', r: 'heart', f(a, t, P) { P.r = sin(t * 3) * .04; every(a, .55, 'heart'); } },
    shock: { m: 'shock', l: 'face', r: 'face', f(a, t, P) { P.x = sin(t * 40) * Math.max(0, 1 - t * 2.4) * 5; } },
    munch: { m: 'happy', l: 'belly', r: 'mouth', prop: 'bamboo', f(a, t, P) { const q = (t * .42) % 1, bite = q < .16; P.up = bite ? 1 : 0; P.mo = bite ? .4 : Math.max(0, sin(t * 16)) * .1; P.mw = .8; P.low = .4; P.hy += bite ? 2 : sin(t * 16) * 1.4; P.lx = bite ? .3 : 0; } },
    read: { m: 'calm', l: 'book', r: 'book', prop: 'book', side: 0, f(a, t, P) { P.ly = .95; const q = (t * .34) % 1; P.lx = L(-.65, .65, (q * 3) % 1); P.hr = P.lx * .03; P.hy = 4; P.lid = .22; P.mc = .5; } },
    lead: { m: 'happy', l: 'hip', r: 'hold', prop: 'lantern', st: 1, f(a, t, P) { P.rY += sin(t * 2) * 3; } },
    walk: { m: 'happy', l: 'down', r: 'hold', prop: 'lantern', st: 1, f(a, t, P) { const w = t * 8.5; P.yaw = .72 * (a.dir || 1); P.hx = 3 * (a.dir || 1); P.hy = Math.abs(sin(w)) * 3; P.gl = Math.max(0, sin(w)) * 15; P.gr = Math.max(0, -sin(w)) * 15; P.y = -Math.abs(sin(w)) * 6; P.r = sin(w) * .04 + .03 * (a.dir || 1); P.lx = .5 * (a.dir || 1); P.lY += sin(w) * 8; P.ear = sin(w * 2) * .2; } },
    water: { m: 'happy', l: 'hip', r: 'hold', prop: 'can', st: 1, f(a, t, P) { P.rY -= 22; P.lx = .8; P.ly = .3; P.hr = .05; } },
    look: { m: 'happy', l: 'hip', r: 'hold', prop: 'glass', st: 1, f(a, t, P) { P.rX = L(a.K.bw * .4, a.K.bw * .58, .5 + sin(t * 1.1) * .5); P.rY = a.K.sy - 2; P.lx = .3 + sin(t * 1.1) * .6; P.hx = sin(t * 1.1) * 5; } },
    coin: { m: 'happy', l: 'hip', r: 'hold', prop: 'coin', st: 1, f(a, t, P) { P.rY += -Math.abs(sin(t * 2.2)) * 12; P.ly = -.1; P.lx = .4; } },
    whistle: { m: 'effort', l: 'hip', r: 'point', prop: 'whistle', st: 1, f(a, t, P) { const q = (t * 1.1) % 1; P.up = q < .5 ? 1.5 : 0; P.rX += q < .5 ? 8 : -4; P.rY += 10; P.sq = q < .5 ? -.05 : .03; P.lid = 0; P.ba = .4; P.mw = .5; P.mo = 0; if (q < .05 && a.burst < a.t - .5) { a.burst = a.t; a.puff('note', 2); } } },
    tea: { m: 'smile', l: 'front', r: 'front', prop: 'cup', side: 0, f(a, t, P) { const sip = (t * .22) % 1 > .68; P.up = sip ? 1 : 0; P.hy = sip ? 3 : 0; P.joy = sip ? 1 : 0; P.low = .3; } },
    soak: { m: 'smile', tub: 1, f(a, t, P) { P.y = sin(t * 1.1) * 2; P.joy = 0; P.nap = sin(t * .5) > -.2 ? 1 : 0; P.cap = sin(t * 1.1) * .1; every(a, .9, 'steam'); } },
    key: { m: 'proud', l: 'hip', r: 'hold', prop: 'key', st: 1, f(a, t, P) { P.rY -= 8; P.joy = 0; P.low = .3; P.lx = .3; } },
    gift: { m: 'joy', l: 'front', r: 'front', prop: 'gift', side: 0, st: 1, f(a, t, P) { P.y = -Math.abs(sin(t * 4)) * 6; } },
    phone: { m: 'flat', l: 'belly', r: 'hold', prop: 'phone', f(a, t, P) { P.rX = a.K.bw * .47; P.rY = a.K.sy + 24; P.lx = .7; P.ly = .7; } },
    flag: { m: 'joy', l: 'hip', r: 'hold', prop: 'flag', st: 1, f(a, t, P) { P.rY += sin(t * 5) * 7; P.r = sin(t * 2.5) * .04; } },
    push: { m: 'effort', l: 'floor', r: 'floor', f(a, t, P) { const q = .5 - Math.cos(t * 3.4) * .5; P.sq = .02 + q * .17; P.hy = q * 26; P.lid = q > .6 ? .5 : .15; P.mo = q > .6 ? .3 : .08; P.ly = .2; every(a, .8, 'sweat'); } },
    pushsoft: { m: 'happy', l: 'floor', r: 'floor', f(a, t, P) { const q = .5 - Math.cos(t * 3.4) * .5; P.sq = .02 + q * .17; P.hy = q * 26; P.low = .3; P.joy = q > .6 ? 1 : 0; P.mc = 1.1; P.ly = .1; } }, // push-ups with a friendly face, for the early morning
    point: { m: 'happy', l: 'hip', r: 'point', st: 1, f(a, t, P) { P.rX += sin(t * 5) * 7; P.lx = 1; P.ly = -.1; P.hr = .04; } },
    pointL: { m: 'happy', l: 'point', r: 'hip', st: 1, f(a, t, P) { P.lx = -1; P.lX -= sin(t * 5) * 7; P.ly = -.1; P.hr = -.04; } },
    peek: { m: 'happy', l: 'front', r: 'front', f(a, t, P) { P.ly = -.3; P.hr = sin(t * 1.4) * .05; } },
    climb: { m: 'happy', l: 'climbLow', r: 'climb', f(a, t, P) { P.r = sin(t * 1.4) * .02; P.gl = 6; P.gr = 14; } },
    lean: { m: 'happy', l: 'lean', r: 'rest', f(a, t, P) { P.r = -.06; P.lx = -.8; P.ly = -.1; P.hr = -.05; } },
    shrug: { m: 'think', l: 'shrug', r: 'shrug', f(a, t, P) { const q = -Math.max(0, sin(t * 2.4)) * 8; P.hr = .1; P.lx = 0; P.ly = 0; P.lY += q; P.rY += q; } },
    lie: { m: 'smug', r: 'chin', f(a, t, P) { P.lid = .4; } },
    no: { m: 'happy', r: 'wave', f(a, t, P) { P.rX += sin(t * 5) * 13; P.hr = sin(t * 5) * .04; } },
    // the new touches: carried, put down, stroked, tickled, a full turn, and planting
    held: { m: 'shock', l: 'up', r: 'up', f(a, t, P) { const k = Math.max(0, 1 - t * .9); P.wide = k; P.mo = .5 * k; P.mc = L(1, .1, k); P.bo = k; P.sq = -.09; P.st = 1; P.gl = 10 + sin(t * 9) * 9; P.gr = 10 - sin(t * 9) * 9; P.lX += sin(t * 6) * 9; P.rX += sin(t * 6 + 1) * 9; P.r += C((a.mv || 0) / 900, -.4, .4); P.ly = .4; P.ear = -.4; } },
    pat: { m: 'smile', f(a, t, P) { P.nap = 0; P.joy = 1; P.mw = .9; P.hr = (a.rub || 0) * .16; P.hx = (a.rub || 0) * 9; P.hy = 7 + sin(t * 3) * 1.5; P.sq = .035; P.ear = .7; P.bl = 1.4; every(a, .7, 'heart'); } },
    laugh: { m: 'joy', l: 'belly', r: 'belly', f(a, t, P) { P.y = -Math.abs(sin(t * 13)) * 5; P.sq = sin(t * 26) * .035; P.r = sin(t * 6.5) * .05; P.hr = sin(t * 13) * .04; P.mo = .6 + sin(t * 26) * .12; } },
    twirl: { m: 'joy', l: 'out', r: 'out', st: 1, f(a, t, P) { const q = C((t - .16) / .8), e = q * q * (3 - 2 * q); P.yaw = 0; a.spin = e * TAU; P.y = -Math.sin(q * Math.PI) * 34; P.sq = t < .16 ? .13 : -.04; if (q >= 1) a.spin = 0; } },
    plant: { m: 'happy', l: 'floor', r: 'floor', f(a, t, P) { const d = a.dir || 1, q = sin(t * 11); P.yaw = .45 * d; P.r = .13 * d; P.lx = .7 * d; P.ly = .9; P.lX = d * 66 - 14; P.rX = d * 66 + 14; P.lY = -22 + q * 9; P.rY = -22 - q * 9; P.hy = 9; P.sq = .05; } },
    proud: { m: 'proud', l: 'hip', r: 'hip', st: 1, f(a, t, P) { P.sq = -.02 + sin(t * 2) * .015; } },
  };
  const FREE = { idle: 1, proud: 1, lead: 1, coin: 1, key: 1, tea: 1, peek: 1, climb: 1, no: 1, flag: 1, shy: 1 }; // while doing these they look at your finger
  // stiffness and damping: eyes are quick, heads are slower, ears and tails swing
  const KS = { x: [260, 20], y: [900, 50], r: [160, 11], sq: [420, 15], hx: [170, 13], hy: [200, 14], hr: [150, 11], lx: [240, 24], ly: [240, 24], lid: [420, 34], joy: [620, 46], nap: [260, 30], ear: [170, 8], tail: [90, 7], cap: [90, 6], mo: [620, 34], st: [170, 18], yaw: [130, 17], gl: [900, 50], gr: [900, 50], bl: [60, 14], lF: [900, 60], rF: [900, 60] }, DEF = [210, 19];

  class Actor {
    constructor(who, act = 'idle') { this.K = X[who]; this.who = who; this.v = {}; this.d = {}; this.t = Math.random() * 9; this.blink = 0; this.nextBlink = 1 + Math.random() * 3; this.look = null; this.glance = 0; this.gx = this.gy = 0; this.talk = this.talkTo = this.dizzy = 0; this.glow = this.glowTo = who === 'chochin' || who === 'kon' ? 1 : 0; this.tub = 0; this.parts = []; this.zz = 0; this.burst = -9; this.pokes = 0; this.once = null; this.tone = null; this.set(act, true); }
    set(n, now) { if (this.name === n && !now) return this; this.name = n; this.A = ACT[n] || ACT.idle; this.at = 0; this.spin = 0; if (!now) { this.d.sq += 1.5; this.d.hy += 60; } this.prop = this.A.prop || null; this.propSide = this.A.side == null ? 1 : this.A.side; this.propOver = !!this.A.over; if (now) { const T = this.target(); for (const k in T) { this.v[k] = T[k]; this.d[k] = 0; } this.tub = this.A.tub || 0; } return this; }
    play(n, secs, then) { this.once = { back: this.once ? this.once.back : this.name, end: this.t + secs, then }; this.set(n); return this; } // do something for a moment, then go back
    say(ms = 1400) { this.talkTo = this.t + ms / 1000; }
    target() { const A = this.A, T = { ...REST, ...MOOD[A.m || 'calm'] }; if (A.st) T.st = 1; [T.lX, T.lY, T.lB, T.lF] = hands(this.K, A.l || 'rest', -1); [T.rX, T.rY, T.rB, T.rF] = hands(this.K, A.r || 'rest', 1); if (this.mv && this.name !== 'held') T.r += C(this.mv / 2200, -.12, .12); if (A.f) A.f(this, this.at, T);
      if (FREE[this.name]) { if (this.look) { T.lx = this.look[0]; T.ly = this.look[1]; } else if (this.glance > 0 && this.name === 'idle') { T.lx = this.gx; T.ly = this.gy; } } return T; }
    poke() { this.d.sq += 5; this.d.cap += 7; this.d.ear += 6; this.pokes++; clearTimeout(this.pt); this.pt = setTimeout(() => { this.pokes = 0; }, 1400); if (navigator.vibrate) navigator.vibrate(12);
      if (this.pokes >= 5) { this.pokes = 0; this.dizzy = 1.8; this.play('shock', 1.8); this.puff('star', 6); } else if (this.pokes === 3) this.play('twirl', 1.15); else this.play(this.pokes % 2 ? 'laugh' : 'shy', 1.1); }
    puff(k, n) { const R = Math.random; for (let i = 0; i < n; i++) this.parts.push({ k, x: (R() - .5) * this.K.w * (k === 'star' ? 1.2 : .4) + (k === 'z' || k === 'note' ? this.K.w * .4 : 0), y: -this.K.h * (k === 'steam' ? .35 : k === 'sweat' ? .8 : k === 'star' ? 1.04 : .92) + R() * 16, vx: (R() - .5) * (k === 'star' ? 160 : 24) + (k === 'z' || k === 'note' ? 18 : 0), vy: k === 'sweat' ? -70 : k === 'star' ? -90 - R() * 90 : -34 - R() * 14, g: k === 'sweat' ? 420 : k === 'star' ? 260 : 0, t: 0, L: k === 'z' ? 2.6 : k === 'steam' ? 2.4 : 1.1, r: (R() - .5) * .8, s: .8 + R() * .5 }); }
    step(dt) { dt = Math.max(.001, Math.min(dt, .034)); this.t += dt; this.at += dt; if (this.once && this.t > this.once.end) { const o = this.once; this.once = null; this.set(o.back); if (o.then) o.then(); }
      this.nextBlink -= dt; if (this.nextBlink < 0) { this.nextBlink = Math.random() < .22 ? .24 : 1.6 + Math.random() * 3.6; this.bk = 0; } if (this.bk != null) { this.bk += dt / .15; this.blink = sin(C(this.bk) * Math.PI); if (this.bk >= 1) { this.bk = null; this.blink = 0; } }
      this.glance -= dt; if (this.glance < -1.8) { this.glance = .8 + Math.random() * 1.4; this.gx = (Math.random() - .5) * 1.5; this.gy = (Math.random() - .6) * .8; }
      if (!this.turning && (this.turnTo || this.turnV)) { const home = Math.round(((this.turnTo || 0) + (this.turnV || 0) * .22) / TAU) * TAU; this.turnV = (this.turnV || 0) + ((home - this.turnTo) * 26 - this.turnV * 5) * dt; this.turnTo += this.turnV * dt; if (Math.abs(this.turnV) < .01 && Math.abs(home - this.turnTo) < .004) this.turnTo = this.turnV = 0; } this.dizzy = Math.max(0, this.dizzy - dt); this.talk = this.t < this.talkTo ? Math.max(0, sin(this.t * 22) * .28 + .1) : 0; this.glow += (this.glowTo - this.glow) * Math.min(1, dt * 4); this.tub += ((this.A.tub || 0) - this.tub) * Math.min(1, dt * 7);
      const T = this.target(), v = this.v, d = this.d; T.sq += sin(this.t * 2.1) * .008; const pr = v.r + v.hr, py = v.y, h = dt / 2; for (let i = 0; i < 2; i++) for (const k in T) { const s = KS[k] || DEF; d[k] += ((T[k] - v[k]) * s[0] - d[k] * s[1]) * h; v[k] += d[k] * h; }
      const hv = (v.r + v.hr - pr) / dt, yv = (v.y - py) / dt; d.cap -= hv * dt * 26; d.tail -= hv * dt * 12; d.ear += C(yv / 300, -1, 1) * dt * 26; // ears, tail, hat and leaf follow late
      this.parts = this.parts.filter(p => { p.t += dt; p.vy += p.g * dt; p.x += p.vx * dt; p.y += p.vy * dt; return p.t < p.L; }); }
    drawProp(c) { const f = props[this.prop]; if (f) f(c, this); }
    draw(c, x, y, s = 1, flip = 1) { const v = this.v, K = this.K; c.save(); c.translate(x, y); c.scale(s, s); if (this.shadow !== false) { const up = C(1 + v.y / 90, .45, 1); c.fillStyle = `rgba(10,40,34,${.17 * up})`; c.fill(oval(v.x, 3, K.w * .46 * up, 11 * up)); }
      c.save(); c.scale(flip, 1); c.translate(v.x, v.y); c.rotate(v.r); c.scale(1 + v.sq * .75, 1 - v.sq); const lk = v.lx; v.lx *= flip; K.draw(c, this); v.lx = lk;
      if (this.prop && this.propSide === 0) { const mx = (v.lX + v.rX) / 2, my = (v.lY + v.rY) / 2; c.translate(mx, my); this.drawProp(c); c.fillStyle = K.paw; [v.lX - mx, v.rX - mx].forEach(q => c.fill(oval(q * 1.02, 2, K.hr * .92, K.hr * .92))); } c.restore();
      this.parts.forEach(p => { const q = p.t / p.L; c.save(); c.globalAlpha *= C(Math.min(q * 6, (1 - q) * 2.4)); c.translate(p.x + (p.k === 'z' || p.k === 'steam' ? sin(p.t * 2.4) * 9 : 0), p.y); c.rotate(p.r * (p.k === 'star' ? p.t * 5 : 1)); c.scale(p.s, p.s); bit(c, p.k); c.restore(); }); c.restore(); }
  }
  function bit(c, k) {
    if (k === 'z') { c.strokeStyle = '#8FA6F0'; c.lineWidth = 7; c.lineCap = c.lineJoin = 'round'; c.beginPath(); c.moveTo(-11, -12); c.lineTo(11, -12); c.lineTo(-11, 12); c.lineTo(11, 12); c.stroke(); }
    if (k === 'heart') { c.fillStyle = '#FF6F8B'; c.beginPath(); c.moveTo(0, 14); c.bezierCurveTo(-26, -4, -14, -24, 0, -9); c.bezierCurveTo(14, -24, 26, -4, 0, 14); c.fill(); }
    if (k === 'star') { c.fillStyle = '#FFD257'; c.beginPath(); for (let i = 0; i < 10; i++) { const r = i % 2 ? 6 : 14, t = i / 10 * TAU - Math.PI / 2; c.lineTo(Math.cos(t) * r, sin(t) * r); } c.fill(); }
    if (k === 'note') { c.fillStyle = '#E9554B'; c.fill(oval(-5, 10, 8, 6, -.3)); c.fillRect(1, -18, 4, 28); c.fillRect(1, -18, 14, 6); }
    if (k === 'sweat') { c.fillStyle = '#8CD3F2'; c.beginPath(); c.moveTo(0, -11); c.quadraticCurveTo(9, 3, 0, 9); c.quadraticCurveTo(-9, 3, 0, -11); c.fill(); }
    if (k === 'steam') { const g = c.createRadialGradient(0, 0, 0, 0, 0, 17); g.addColorStop(0, 'rgba(255,255,255,.55)'); g.addColorStop(1, 'rgba(255,255,255,0)'); c.fillStyle = g; c.fill(oval(0, 0, 17, 17)); }
  }

  // ------------------------------------------------------------ on a page: <canvas data-cast="pan" data-act="wave">
  const all = [];
  function mount(cv, who, act, o = {}) {
    const a = new Actor(who, act), c = cv.getContext('2d'); let vis = false, raf = 0, last = 0, W = 0, H = 0, s = 1;
    const size = () => { const r = cv.getBoundingClientRect(); W = cv.offsetWidth; H = cv.offsetHeight; if (!W || !r.width) return; const d = Math.min(3, (window.devicePixelRatio || 1) * r.width / W); cv.width = W * d; cv.height = H * d; c.setTransform(d, 0, 0, d, 0, 0); s = o.scale || Math.min(W / (a.K.w * 1.62), H / (a.K.h * 1.2)); };
    const fr = n => { raf = 0; if (!vis) return; raf = requestAnimationFrame(fr); if (!W) size(); a.step((n - last) / 1000); last = n; c.clearRect(0, 0, W, H); a.draw(c, W * (o.x || .5), H - (o.foot == null ? 12 : o.foot) * s - 2, s, o.flip || 1); };
    new IntersectionObserver(e => { vis = e[0].isIntersecting; if (vis && !raf) { size(); last = performance.now(); raf = requestAnimationFrame(fr); } }, { rootMargin: '60px' }).observe(cv);
    new ResizeObserver(size).observe(cv); if (o.touch !== false) { let g = null; cv.style.touchAction = 'pan-y'; cv.addEventListener('pointerdown', e => { g = { x: e.clientX, x0: e.clientX, y0: e.clientY, on: false }; a.sv = 0; }); cv.addEventListener('pointermove', e => { if (!g) return; const dx = e.clientX - g.x; if (!g.on && Math.abs(e.clientX - g.x0) > 8) { g.on = true; a.turning = true; try { cv.setPointerCapture(e.pointerId); } catch (q) {} } if (g.on) { a.turnTo = (a.turnTo || 0) + dx * .014; a.sv = L(a.sv || 0, dx * .014 * 60, .5); a.turnV = a.sv; } g.x = e.clientX; });
      const up = e => { if (!g) return; const q = g; g = null; a.turning = false; if (!q.on && e.type === 'pointerup' && Math.hypot(e.clientX - q.x0, e.clientY - q.y0) < 9) { a.poke(); cv.dispatchEvent(new CustomEvent('poked')); } }; cv.addEventListener('pointerup', up); cv.addEventListener('pointercancel', up); }
    all.push({ a, cv }); cv.actor = a; return a;
  }
  // everybody looks at the finger or the mouse
  function lookAt(a, dx, dy, far = 520) { const d = Math.hypot(dx, dy) || 1, k = Math.min(1, d / 120); a.look = d < far ? [dx / d * k, dy / d * k] : null; clearTimeout(a.lt); a.lt = setTimeout(() => { a.look = null; }, 1500); }
  ['pointermove', 'pointerdown'].forEach(t => window.addEventListener(t, e => all.forEach(({ a, cv }) => { if (!cv.isConnected) return; const r = cv.getBoundingClientRect(); if (r.width) lookAt(a, e.clientX - (r.left + r.width / 2), e.clientY - (r.top + r.height * .42)); }), { passive: true }));
  const scan = () => document.querySelectorAll('canvas[data-cast]').forEach(cv => { if (!cv.actor) mount(cv, cv.dataset.cast, cv.dataset.act || 'idle', { flip: cv.dataset.flip ? -1 : 1, scale: +cv.dataset.scale || 0 }); });
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', scan); else setTimeout(scan, 0);
  return { Actor, mount, scan, lookAt, who: Object.keys(X), X, acts: Object.keys(ACT), blob, pear, shade, leaf, oval, tri, limb, props, rr, bit, ACT };
})();
