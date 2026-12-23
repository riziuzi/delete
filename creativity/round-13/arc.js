// Round 12: the home arc as a little simulation you can touch. One engine, used by the playground (your finger)
// and by every demo (a scripted finger). Drawn like the app: the same arc, lanterns, sky lanterns and bubble.
(function () {
const TAU = Math.PI * 2, W = 400, H = 700;
const clamp = (v, a = 0, b = 1) => Math.max(a, Math.min(b, v));
const lerp = (a, b, t) => a + (b - a) * t;
const smooth = (a, b, x) => { const t = clamp((x - a) / (b - a)); return t * t * (3 - 2 * t); };
const easeOut = t => 1 - (1 - t) * (1 - t);
const X = h => 10 + (h - 6) / 18 * 380;
const Y = x => 118 + 72 * ((x - 200) / 200) ** 2;
const NOW = 11.5;
const BLOCKS = {
  P: { h: 9, len: 70, c: '#F4E7C6', ink: '#8A4B2A', tas: '#7FA6C9', name: 'Polity' },
  R: { h: 15, len: 36, c: '#CDEBDC', ink: '#5B7A6D', tas: '#9CC9B5', name: 'Revision' },
  M: { h: 20.5, len: 26, c: '#F1D3A8', ink: '#7A5636', tas: '#D9A35A', name: 'Maths' },
  S: { h: 23.6, len: 22, c: '#DEDEF4', moon: true, tas: '#A6A8D6', name: 'Sleep' },
};
const RISEN = [{ x: 30, y: 72, d: 0 }, { x: 112, y: 40, d: 1 }, { x: 64, y: 22, d: 2 }];
const DEPTH = [{ s: 1, a: 1, g: .9 }, { s: .72, a: .8, g: .55 }, { s: .5, a: .55, g: .3 }];

function pal() {
  const n = (window.Kit && Kit.theme() === 'night');
  return n ? { night: true, sky0: '#0B2528', sky1: '#04100F', card: '#0F1A18', ink: '#E3ECE7', soft: '#8FA39B', em: '#5FD1A0', land0: '#0d2a22', land1: '#061612' }
    : { night: false, sky0: '#3EB787', sky1: '#30A97C', card: '#FFFFFF', ink: '#1E2B26', soft: '#5B6B64', em: '#2F9E73', land0: '#2f8f62', land1: '#1f6b47' };
}

// ------------------------------------------------------------------------------------------------ drawing parts
function lanternBody(ctx, b, x, y, o = {}) {
  const s = o.scale || 1;
  ctx.save(); ctx.globalAlpha *= o.alpha ?? 1; ctx.translate(x, y); ctx.rotate(o.rot || 0); ctx.scale(s, s);
  if (o.glow) { const g = ctx.createRadialGradient(0, 0, 4, 0, 0, 50); g.addColorStop(0, `rgba(255,236,180,${.6 * o.glow})`); g.addColorStop(1, 'rgba(255,236,180,0)'); ctx.fillStyle = g; ctx.beginPath(); ctx.arc(0, 0, 50, 0, TAU); ctx.fill(); }
  const dim = o.dim;
  ctx.strokeStyle = dim ? 'rgba(200,205,202,.6)' : b.tas; ctx.lineWidth = 1.4; ctx.lineCap = 'round';
  [-2, 0, 2].forEach(d => { ctx.beginPath(); ctx.moveTo(0, b.moon ? 18 : 22); ctx.quadraticCurveTo(d, 32, d * 1.6, 40); ctx.stroke(); });
  if (b.moon) {
    ctx.fillStyle = b.c; ctx.beginPath(); ctx.arc(0, 0, 16, 0, TAU); ctx.fill();
    ctx.fillStyle = '#7C7FBF'; ctx.beginPath(); ctx.arc(-1, 0, 7, 0, TAU); ctx.fill(); ctx.fillStyle = b.c; ctx.beginPath(); ctx.arc(2.5, -2.5, 6, 0, TAU); ctx.fill();
    ctx.fillStyle = '#3a3a3a'; ctx.fillRect(-5, -19, 10, 3.5); ctx.fillRect(-5, 15.5, 10, 3.5);
  } else {
    ctx.fillStyle = dim ? '#C9CFCC' : b.c; ctx.beginPath(); ctx.ellipse(0, 0, 13, 20, 0, 0, TAU); ctx.fill();
    if (o.warm) { ctx.fillStyle = `rgba(255,214,120,${.55 * o.warm})`; ctx.beginPath(); ctx.ellipse(0, 0, 13, 20, 0, 0, TAU); ctx.fill(); }
    ctx.strokeStyle = 'rgba(60,50,30,.16)'; ctx.lineWidth = 1;
    [-12, -6, 0, 6, 12].forEach(d => { const w = 13 * Math.sqrt(1 - (d / 20) ** 2); ctx.beginPath(); ctx.moveTo(-w, d); ctx.quadraticCurveTo(0, d + 2.5, w, d); ctx.stroke(); });
    ctx.beginPath(); ctx.ellipse(0, 0, 6, 20, 0, 0, TAU); ctx.stroke();
    ctx.fillStyle = 'rgba(255,255,255,.28)'; ctx.beginPath(); ctx.ellipse(-5, -6, 4, 9, 0, 0, TAU); ctx.fill();
    ctx.fillStyle = dim ? '#8b928f' : '#3a3a3a'; ctx.beginPath(); ctx.roundRect(-7, -23, 14, 5, 1.5); ctx.fill(); ctx.beginPath(); ctx.roundRect(-7, 18, 14, 5, 1.5); ctx.fill();
    ctx.fillStyle = dim ? '#7b827f' : b.ink; ctx.font = '700 15px Georgia, serif'; ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
    ctx.fillText(Object.keys(BLOCKS).find(k => BLOCKS[k] === b) || '', 0, 1);
  }
  ctx.restore();
}
// the dashed lantern on an empty string with the undo curl: [soft] is the round-12 softer one
function ghost(ctx, x, y, alpha = 1, soft = true) {
  if (alpha <= 0.01) return;
  ctx.save(); ctx.globalAlpha *= alpha; ctx.translate(x, y); ctx.lineCap = 'round'; ctx.lineJoin = 'round';
  if (soft) {
    ctx.fillStyle = 'rgba(255,255,255,.08)'; ctx.beginPath(); ctx.ellipse(0, 0, 13, 20, 0, 0, TAU); ctx.fill();
    ctx.setLineDash([2.5, 3.5]); ctx.strokeStyle = 'rgba(255,255,255,.55)'; ctx.lineWidth = 1; ctx.stroke(); ctx.setLineDash([]);
    ctx.strokeStyle = 'rgba(255,255,255,.78)'; ctx.lineWidth = 1.3;
    ctx.beginPath(); ctx.arc(1, 1.5, 5.5, Math.PI * 1.05, Math.PI * 2.2); ctx.stroke();
    ctx.beginPath(); ctx.moveTo(-6.6, -2.2); ctx.lineTo(-5.4, 2.4); ctx.lineTo(-1, .8); ctx.stroke();
  } else {
    ctx.fillStyle = 'rgba(255,255,255,.16)'; ctx.beginPath(); ctx.ellipse(0, 0, 13, 20, 0, 0, TAU); ctx.fill();
    ctx.setLineDash([3.5, 3]); ctx.strokeStyle = '#fff'; ctx.lineWidth = 1.6; ctx.stroke(); ctx.setLineDash([]);
    ctx.strokeStyle = '#fff'; ctx.lineWidth = 2.4;
    ctx.beginPath(); ctx.arc(1, 2, 7, Math.PI * 1.05, Math.PI * 2.2); ctx.stroke();
    ctx.beginPath(); ctx.moveTo(-9, -3); ctx.lineTo(-7, 3.5); ctx.lineTo(-1, 1); ctx.stroke();
  }
  ctx.restore();
}
function skyLantern(ctx, x, y, d, t) {
  const D = DEPTH[d], s = D.s;
  ctx.save(); ctx.globalAlpha *= D.a; ctx.translate(x, y + Math.sin(t * 1.1 + x) * 2.5 * s); ctx.scale(s, s);
  const g = ctx.createRadialGradient(0, 14, 2, 0, 10, 40); g.addColorStop(0, `rgba(255,214,140,${.55 * D.g})`); g.addColorStop(1, 'rgba(255,214,140,0)');
  ctx.fillStyle = g; ctx.beginPath(); ctx.arc(0, 8, 40, 0, TAU); ctx.fill();
  ctx.fillStyle = '#F6E6BE'; ctx.beginPath(); ctx.moveTo(-10, 18); ctx.lineTo(-12, -10); ctx.quadraticCurveTo(-12, -20, 0, -20); ctx.quadraticCurveTo(12, -20, 12, -10); ctx.lineTo(10, 18); ctx.closePath(); ctx.fill();
  ctx.strokeStyle = 'rgba(150,110,60,.28)'; ctx.lineWidth = 1; [-10, -2, 6, 13].forEach(yy => { ctx.beginPath(); ctx.moveTo(-11.5, yy); ctx.lineTo(11.5, yy); ctx.stroke(); });
  ctx.fillStyle = 'rgba(255,170,80,.9)'; ctx.beginPath(); ctx.ellipse(0, 17, 5, 2.5, 0, 0, TAU); ctx.fill();
  ctx.restore();
}
function plant(ctx, x, y, s, t) {
  ctx.save(); ctx.translate(x, y); ctx.scale(s, s); ctx.lineCap = 'round';
  [[-14, 118, -.05], [0, 150, .02], [13, 126, .07], [26, 96, .1], [-26, 84, -.12]].forEach(([dx, hgt, lean], i) => {
    const sw = Math.sin(t * 1.2 + i) * .012;
    ctx.strokeStyle = '#3f8a3a'; ctx.lineWidth = 4.2;
    ctx.beginPath(); ctx.moveTo(dx, 0); ctx.lineTo(dx + Math.sin(lean + sw) * hgt, -Math.cos(lean + sw) * hgt); ctx.stroke();
    ctx.strokeStyle = 'rgba(25,60,25,.55)'; ctx.lineWidth = 1.2;
    for (let k = 1; k < hgt / 26; k++) { const px = dx + Math.sin(lean + sw) * k * 26, py = -Math.cos(lean + sw) * k * 26; ctx.beginPath(); ctx.moveTo(px - 3, py); ctx.lineTo(px + 3, py); ctx.stroke(); }
    ctx.fillStyle = '#6cbf5a';
    for (let k = 2; k < hgt / 22; k += 1.5) { const px = dx + Math.sin(lean + sw) * k * 22, py = -Math.cos(lean + sw) * k * 22, side = (k | 0) % 2 ? 1 : -1;
      ctx.save(); ctx.translate(px, py); ctx.rotate(side * (.9 + Math.sin(t * 1.6 + k) * .05)); ctx.beginPath(); ctx.ellipse(side * 9, 0, 10, 2.6, 0, 0, TAU); ctx.fill(); ctx.restore(); }
  });
  ctx.restore();
}
function pill(ctx, p, s, x, y, a = 1) {
  if (a <= 0.01) return;
  ctx.save(); ctx.globalAlpha = a; ctx.font = '500 13px Roboto, system-ui'; const w = ctx.measureText(s).width + 26;
  ctx.fillStyle = p.night ? 'rgba(15,26,24,.94)' : 'rgba(255,255,255,.95)'; ctx.beginPath(); ctx.roundRect(x - w / 2, y - 14, w, 28, 14); ctx.fill();
  ctx.fillStyle = p.em; ctx.textAlign = 'center'; ctx.textBaseline = 'middle'; ctx.fillText(s, x, y + .5); ctx.restore();
}
function finger(ctx, x, y, a = 1) {
  if (a <= 0.01) return; ctx.save(); ctx.globalAlpha = a;
  ctx.fillStyle = 'rgba(255,255,255,.42)'; ctx.strokeStyle = 'rgba(15,25,20,.5)'; ctx.lineWidth = 1.8;
  ctx.beginPath(); ctx.arc(x, y, 16, 0, TAU); ctx.fill(); ctx.stroke(); ctx.restore();
}

// ------------------------------------------------------------------------------------------------ the simulation
const sims = [];
class HomeSim {
  // o: { interactive, script(t) → {x,y,down}|null, period, tiltFn(t), softUndo (default true), stringLight (default true),
  //      freePull (pull any way, default true), showFinger, noFocus }
  constructor(canvas, o = {}) {
    this.cv = canvas; this.ctx = canvas.getContext('2d'); this.o = Object.assign({ softUndo: true, stringLight: true, freePull: true }, o);
    this.tilt = 0; this.visible = true; this.reset();
    if (o.interactive) this.bind();
    const io = new IntersectionObserver(es => es.forEach(e => this.visible = e.isIntersecting)); io.observe(canvas);
    sims.push(this);
  }
  reset() {
    this.t = 0; this.zoom = 0; this.zoomGoal = null; this.chip = null; this.focus = null; this.ptr = null; this.fingerAt = null;
    this.L = Object.entries(BLOCKS).map(([k, b], i) => ({ k, b, a: 0, w: 0, len: b.len, lenV: 0, mode: 'hang', ph: i * 1.7, cx: 0, cy: 0, vx: 0, vy: 0, t0: 0, alpha: 1, ready: false, readyAt: -9,
      pullable: k === 'R' || k === 'M', lit: k === 'P' }));
  }
  k() { return 1 + .35 * this.zoom; }
  toArc(sx, sy) { const k = this.k(); return [200 + (sx - 200) / k, 40 + (sy - 40 - 30 * this.zoom) / k]; }
  pivot(l) { const x = X(l.b.h); return [x, Y(x)]; }
  center(l) { const [px, py] = this.pivot(l); if (l.mode === 'grab' || l.mode === 'fly' || l.mode === 'launch') return [l.cx, l.cy]; const R = l.len + 22; return [px + Math.sin(l.a) * R, py + Math.cos(l.a) * R]; }
  hit(sx, sy) {
    const [x, y] = this.toArc(sx, sy);
    for (const l of this.L) {
      const [px, py] = this.pivot(l);
      if (l.mode === 'ghost') { const gy = py + l.b.len + 22; if (Math.hypot(x - px, y - gy) < 26) return { l, ghost: true }; continue; }
      if (l.mode !== 'hang') continue;
      const [cx, cy] = this.center(l);
      if (Math.hypot(x - cx, y - cy) < 28) return { l };
      // the string counts too (below the arc, so the arc itself stays tappable)
      const sx2 = px + Math.sin(l.a) * l.len, sy2 = py + Math.cos(l.a) * l.len;
      const tt = clamp(((x - px) * (sx2 - px) + (y - py) * (sy2 - py)) / ((sx2 - px) ** 2 + (sy2 - py) ** 2 || 1));
      const qx = px + (sx2 - px) * tt, qy = py + (sy2 - py) * tt;
      if (y > py + 10 && Math.hypot(x - qx, y - qy) < 14) return { l };
    }
    return null;
  }
  // ---------------------------------------------------------------- touch (real or scripted)
  down(sx, sy) {
    if (this.focus) return;
    const h = this.hit(sx, sy);
    this.ptr = { sx, sy, x0: sx, y0: sy, hist: [[this.t, sx, sy]], h, moved: false, z0: this.zoom, kind: null };
    if (h && !h.ghost) {
      const l = h.l, [cx, cy] = this.center(l), [ax, ay] = this.toArc(sx, sy);
      this.ptr.off = [cx - ax, cy - ay];
    }
  }
  move(sx, sy) {
    const p = this.ptr; if (!p) return;
    p.sx = sx; p.sy = sy; p.hist.push([this.t, sx, sy]); if (p.hist.length > 6) p.hist.shift();
    const dx = sx - p.x0, dy = sy - p.y0;
    if (!p.moved && Math.hypot(dx, dy) > 7) {
      p.moved = true;
      if (p.h && !p.h.ghost) { p.kind = 'grab'; const l = p.h.l; const [cx, cy] = this.center(l); l.mode = 'grab'; l.cx = cx; l.cy = cy; }
      else if (!p.h && Math.abs(dy) > Math.abs(dx)) { p.kind = 'zoom'; p.zdown = dy > 0; }
    }
    if (p.kind === 'grab') {
      const l = p.h.l, [ax, ay] = this.toArc(sx, sy);
      let nx = ax + p.off[0], ny = ay + p.off[1];
      if (!this.o.freePull) { const [cx0] = this.center({ ...l, mode: 'hang', a: 0 }); if (ny >= this.pivot(l)[1] + l.b.len + 22) nx = cx0; }
      l.cx = nx; l.cy = ny;
      const [px, py] = this.pivot(l), dist = Math.hypot(l.cx - px, l.cy - py);
      const r = l.pullable && l.cy > py && dist - 22 - l.b.len > 110;
      if (r && !l.ready) { l.readyAt = this.t; if (this.o.interactive && navigator.vibrate) navigator.vibrate(8); }
      l.ready = r;
    } else if (p.kind === 'zoom') {
      this.zoom = clamp(p.z0 + dy / 150); this.zoomGoal = null;
    }
  }
  up() {
    const p = this.ptr; this.ptr = null; if (!p) return;
    if (!p.moved) {
      if (p.h && p.h.ghost) { const l = p.h.l; l.mode = 'hang'; l.len = 2; l.lenV = 260; l.a = 0; l.w = 0; l.alpha = 0; l.t0 = this.t; this.chip = [`${l.b.name} is back`, this.t]; }
      else if (p.h) { p.h.l.w += 2.2; }
      return;
    }
    if (p.kind === 'zoom') { this.zoomGoal = p.zdown ? (this.zoom > .2 ? 1 : 0) : (this.zoom < .8 ? 0 : 1); return; }
    if (p.kind !== 'grab') return;
    const l = p.h.l, hs = p.hist, a = hs[0], b = hs[hs.length - 1], dt = Math.max(.016, b[0] - a[0]);
    const k = this.k(), vx = (b[1] - a[1]) / dt / k, vy = (b[2] - a[2]) / dt / k;
    const [px, py] = this.pivot(l);
    l.ready = false;
    if (vy < -650 || l.cy < py + 4) { l.mode = 'fly'; l.vx = vx * .6; l.vy = Math.min(vy, -380); l.t0 = this.t; this.chip = [`${l.b.name} · skipped today`, this.t + .3]; return; }
    if (l.pullable && l.cy > py && Math.hypot(l.cx - px, l.cy - py) - 22 - l.b.len > 110) {
      l.mode = 'launch'; l.t0 = this.t; l.fx = l.cx; l.fy = l.cy;
      if (!this.o.noFocus) this.focus = { l, t0: this.t };
      return;
    }
    // too early: it springs back up its string and swings, like a real one
    const dx = l.cx - px, dy = l.cy - py, R = Math.max(10, Math.hypot(dx, dy));
    l.a = Math.atan2(dx, dy); l.len = R - 22;
    const ta = [Math.cos(l.a), -Math.sin(l.a)], ra = [Math.sin(l.a), Math.cos(l.a)];
    l.w = clamp((vx * ta[0] + vy * ta[1]) / R, -6, 6); l.lenV = clamp(vx * ra[0] + vy * ra[1], -900, 900);
    l.mode = 'hang';
  }
  bind() {
    const c = this.cv, pos = e => { const r = c.getBoundingClientRect(); return [(e.clientX - r.left) / r.width * W, (e.clientY - r.top) / r.height * H]; };
    c.style.touchAction = 'none';
    c.addEventListener('pointerdown', e => { c.setPointerCapture(e.pointerId); this.down(...pos(e)); this.fingerAt = pos(e); });
    c.addEventListener('pointermove', e => { if (this.ptr) { this.move(...pos(e)); this.fingerAt = pos(e); } });
    const end = () => { this.up(); this.fingerAt = null; };
    c.addEventListener('pointerup', end); c.addEventListener('pointercancel', end);
  }
  // ---------------------------------------------------------------- step
  step(dt) {
    this.t += dt;
    const o = this.o;
    if (o.tiltFn) this.tilt = o.tiltFn(this.t);
    if (o.script) {
      const P = o.period || 6;
      if (this.t > P) { this.reset(); }
      const f = o.script(this.t);
      const was = this.sdown;
      if (f && f.down && !was) { this.down(f.x, f.y); this.sdown = true; }
      else if (f && f.down && was) this.move(f.x, f.y);
      else if (was && (!f || !f.down)) { this.up(); this.sdown = false; }
      this.fingerAt = f && (f.down || f.show) ? [f.x, f.y] : null;
    }
    if (this.zoomGoal != null) { const d = this.zoomGoal - this.zoom; this.zoom += Math.sign(d) * Math.min(Math.abs(d), dt / .38); if (Math.abs(d) < .001) this.zoomGoal = null; }
    for (const l of this.L) {
      if (l.mode === 'hang') {
        const R = l.len + 22, rest = this.tilt * .32 + .035 * Math.sin(this.t * 1.4 + l.ph);
        l.w += (-(700 / R) * Math.sin(l.a - rest) - 1.7 * l.w) * dt; l.a += l.w * dt;
        l.lenV += (-230 * (l.len - l.b.len) - 15 * l.lenV) * dt; l.len += l.lenV * dt;
        l.alpha = Math.min(1, l.alpha + dt / .3);
      } else if (l.mode === 'fly') {
        l.vy -= 520 * dt; l.vx *= .97; l.cx += l.vx * dt; l.cy += l.vy * dt;
        if (this.t - l.t0 > .55) { l.mode = 'ghost'; l.gt = l.t0; }
      } else if (l.mode === 'launch' && !this.focus && this.t - l.t0 > 2.5) {
        // the block never started (say, a permission was asked): it goes back up its string
        const [px, py] = this.pivot(l), dx = l.fx - px, dy = l.fy - py;
        l.a = Math.atan2(dx, dy); l.len = Math.hypot(dx, dy) - 22; l.w = 0; l.lenV = 0; l.mode = 'hang';
      }
    }
    if (this.focus) {
      const s = this.t - this.focus.t0;
      if (s > 5.2) { const l = this.focus.l; l.mode = 'hang'; l.len = l.b.len; l.a = 0; l.w = 0; l.alpha = 0; this.focus = null; }
    }
  }
  // ---------------------------------------------------------------- draw
  draw() {
    const ctx = this.ctx, p = pal(), t = this.t, dpr = Math.min(2, window.devicePixelRatio || 1);
    const cw = this.cv.clientWidth; if (!cw) return;
    const need = Math.round(cw * dpr); if (this.cv.width !== need) { this.cv.width = need; this.cv.height = Math.round(need * H / W); }
    ctx.setTransform(this.cv.width / W, 0, 0, this.cv.width / W, 0, 0);
    // sky
    const g = ctx.createLinearGradient(0, 0, 0, H); g.addColorStop(0, p.sky0); g.addColorStop(1, p.sky1); ctx.fillStyle = g; ctx.fillRect(0, 0, W, H);
    ctx.fillStyle = p.night ? 'rgba(255,255,255,.035)' : 'rgba(255,255,255,.07)';
    [[300, 60, 46], [340, 70, 36], [262, 74, 30], [90, 230, 40], [130, 238, 30]].forEach(([x, y, r]) => { ctx.beginPath(); ctx.arc(x + Math.sin(t * .1) * 4, y, r, 0, TAU); ctx.fill(); });
    if (p.night) for (let i = 0; i < 46; i++) { const x = (i * 83.3) % W, y = (i * 47.9) % 200; ctx.fillStyle = `rgba(255,255,240,${.25 + .4 * ((i * 7) % 5) / 5})`; ctx.fillRect(x, y, 1.4, 1.4); }
    // finished lanterns at their depths: they drift toward the low side too
    RISEN.forEach(r => skyLantern(ctx, r.x + this.tilt * (3 - r.d) * 7, r.y, r.d, t));
    // the arc, close or not
    const k = this.k();
    ctx.save(); ctx.translate(200, 40 + 30 * this.zoom); ctx.scale(k, k); ctx.translate(-200, -40);
    ctx.lineCap = 'round';
    ctx.strokeStyle = 'rgba(255,255,255,.8)'; ctx.lineWidth = 2 / k; ctx.setLineDash([3, 3]); ctx.beginPath();
    for (let x = X(NOW); x <= W + 60; x += 3) x === X(NOW) ? ctx.moveTo(x, Y(x)) : ctx.lineTo(x, Y(x)); ctx.stroke();
    ctx.setLineDash([]); ctx.strokeStyle = 'rgba(255,248,215,.95)'; ctx.lineWidth = 3 / k * 1.1; ctx.beginPath();
    for (let x = -60; x <= X(NOW); x += 3) x === -60 ? ctx.moveTo(x, Y(x)) : ctx.lineTo(x, Y(x)); ctx.stroke();
    ctx.fillStyle = 'rgba(255,255,255,.92)'; ctx.font = '500 12px Roboto, system-ui'; ctx.textAlign = 'center';
    [[6, '6 am'], [9, '9 am'], [12, '12 pm'], [15, '3 pm'], [18, '6 pm'], [21, '9 pm'], [24, '12 am']].forEach(([h, s]) => { const x = X(h); ctx.fillText(s, this.zoom > .05 ? x : clamp(x, 18, W - 22), Y(x) - 10); });
    // the nap's lotus
    const lx = X(13.6), ly = Y(lx); ctx.strokeStyle = 'rgba(255,255,255,.7)'; ctx.lineWidth = 1.2; ctx.beginPath(); ctx.moveTo(lx, ly); ctx.lineTo(lx + Math.sin(this.tilt * .32) * 22, ly + 22); ctx.stroke();
    ctx.fillStyle = '#F4B6C6'; [-1, 0, 1].forEach(q => { ctx.beginPath(); ctx.ellipse(lx + Math.sin(this.tilt * .32) * 30 + q * 6, ly + 30 - Math.abs(q), 4, 8, q * .6, 0, TAU); ctx.fill(); });
    for (const l of this.L) this.drawLantern(ctx, l, p);
    // now
    const nx = X(NOW), ny = Y(nx), gl = ctx.createRadialGradient(nx, ny, 0, nx, ny, 30); gl.addColorStop(0, 'rgba(255,252,225,.55)'); gl.addColorStop(1, 'rgba(255,252,225,0)');
    ctx.fillStyle = gl; ctx.beginPath(); ctx.arc(nx, ny, 30, 0, TAU); ctx.fill(); ctx.fillStyle = '#FFF8DC'; ctx.beginPath(); ctx.arc(nx, ny, 6, 0, TAU); ctx.fill();
    ctx.restore();
    // round 13: while the arc is close the bubble sinks until half of it shows; the controls go down with it
    const sink = 202 * this.zoom, br = 112, bc = [200, 470 + sink];
    ctx.save();
    const bg = ctx.createRadialGradient(bc[0] - br * .3, bc[1] - br * .4, 10, bc[0], bc[1], br); bg.addColorStop(0, 'rgba(255,255,255,.10)'); bg.addColorStop(1, 'rgba(255,255,255,.03)');
    ctx.fillStyle = bg; ctx.beginPath(); ctx.arc(bc[0], bc[1], br, 0, TAU); ctx.fill();
    ctx.strokeStyle = 'rgba(255,255,255,.45)'; ctx.lineWidth = 1.4; ctx.stroke();
    ctx.strokeStyle = 'rgba(255,255,255,.5)'; ctx.lineWidth = 3; ctx.beginPath(); ctx.arc(bc[0], bc[1], br - 12, Math.PI * 1.08, Math.PI * 1.32); ctx.stroke();
    ctx.fillStyle = '#7a4a2a'; ctx.beginPath(); ctx.ellipse(bc[0], bc[1] + br * .52, br * .46, br * .14, 0, 0, TAU); ctx.fill();
    ctx.fillStyle = '#4fa252'; ctx.beginPath(); ctx.ellipse(bc[0], bc[1] + br * .47, br * .46, br * .1, 0, 0, TAU); ctx.fill();
    plant(ctx, bc[0], bc[1] + br * .47, br / 112 * .62, t);
    ctx.restore();
    // the bottom: time and start
    ctx.fillStyle = '#fff'; ctx.textAlign = 'center'; ctx.font = '300 40px Roboto, system-ui'; ctx.fillText('25:00', 200, 640 + sink);
    ctx.fillStyle = 'rgba(255,255,255,.95)'; ctx.beginPath(); ctx.roundRect(140, 656 + sink, 120, 32, 16); ctx.fill();
    ctx.fillStyle = p.em; ctx.font = '500 14px Roboto, system-ui'; ctx.fillText('Start focus', 200, 677 + sink);
    if (this.chip) { const a = smooth(this.chip[1], this.chip[1] + .2, t) * (1 - smooth(this.chip[1] + 2, this.chip[1] + 2.4, t)); pill(ctx, p, this.chip[0], 200, 330, a); }
    if (this.focus) this.drawFocus(ctx, p);
    if (this.o.phoneIcon) {
      // the phone in your hand, tilted the same way
      ctx.save(); ctx.translate(200, 300); ctx.rotate(this.tilt * .32); ctx.strokeStyle = '#fff'; ctx.lineWidth = 2.2;
      ctx.beginPath(); ctx.roundRect(-13, -22, 26, 44, 6); ctx.stroke(); ctx.fillStyle = '#fff'; ctx.fillRect(-4, 16, 8, 2); ctx.restore();
    }
    if (this.fingerAt && (this.o.script || this.o.showFinger)) finger(ctx, this.fingerAt[0], this.fingerAt[1], .9);
  }
  drawLantern(ctx, l, p) {
    const [px, py] = this.pivot(l), t = this.t;
    ctx.fillStyle = 'rgba(40,40,40,.7)'; ctx.beginPath(); ctx.arc(px, py, 2.2, 0, TAU); ctx.fill();
    if (l.mode === 'ghost') {
      const ga = smooth(l.gt + .3, l.gt + .7, t);
      const gy = py + l.b.len + 22;
      ctx.strokeStyle = 'rgba(255,255,255,.6)'; ctx.lineWidth = 1; ctx.beginPath(); ctx.moveTo(px, py); ctx.lineTo(px, gy - 20); ctx.stroke();
      ghost(ctx, px, gy, ga, this.o.softUndo);
      return;
    }
    if (l.mode === 'fly') {
      const s = t - l.t0, a = 1 - smooth(.05, .55, s);
      ctx.strokeStyle = `rgba(255,255,255,${.6})`; ctx.lineWidth = 1; ctx.beginPath(); ctx.moveTo(px, py); ctx.lineTo(px, py + 10); ctx.stroke();
      lanternBody(ctx, l.b, l.cx, l.cy, { alpha: a, rot: l.vx * .0004, scale: 1 - .25 * smooth(0, .55, s) });
      return;
    }
    let cx, cy, rot, warm = 0, glow = l.lit ? .8 : 0;
    if (l.mode === 'launch') {
      cx = l.fx; cy = l.fy;
      if (this.focus) { const s = t - this.focus.t0; const g = easeOut(smooth(.35, 1.4, s)); cx = lerp(l.fx, 200, g); cy = lerp(l.fy, 150, g); }
    } else [cx, cy] = this.center(l);
    const dx = cx - px, dy = cy - py, dist = Math.hypot(dx, dy);
    rot = -Math.atan2(dx, dy);
    const tx = cx - Math.sin(-rot) * 22, ty = cy - Math.cos(-rot) * 22;   // where the string meets the lantern's top
    const ready = (l.mode === 'grab' && l.ready) || l.mode === 'launch';
    // the string: slack (a soft sag) when pushed shorter than it hangs, straight when pulled
    const slack = Math.max(0, l.b.len - (dist - 22));
    ctx.save(); ctx.lineCap = 'round';
    if (ready && this.o.stringLight) {
      // round 12: the string lights up warm when it is pulled far enough to start
      const rs = l.mode === 'launch' ? 1 : smooth(l.readyAt, l.readyAt + .25, t);
      ctx.shadowColor = `rgba(255,214,120,${.9 * rs})`; ctx.shadowBlur = 10;
      ctx.strokeStyle = `rgba(255,226,150,${.55 + .45 * rs})`; ctx.lineWidth = 1.2 + 1.2 * rs;
      ctx.beginPath(); ctx.moveTo(px, py); ctx.lineTo(tx, ty); ctx.stroke(); ctx.shadowBlur = 0;
      for (let i = 0; i < 3; i++) { const q = ((t * .9 + i / 3) % 1); ctx.fillStyle = `rgba(255,244,210,${.9 * rs * Math.sin(q * Math.PI)})`; ctx.beginPath(); ctx.arc(lerp(px, tx, q), lerp(py, ty, q), 2.1, 0, TAU); ctx.fill(); }
      const rg = ctx.createRadialGradient(px, py, 0, px, py, 16); rg.addColorStop(0, `rgba(255,230,160,${.7 * rs})`); rg.addColorStop(1, 'rgba(255,230,160,0)'); ctx.fillStyle = rg; ctx.beginPath(); ctx.arc(px, py, 16, 0, TAU); ctx.fill();
      warm = rs; glow = Math.max(glow, .7 * rs);
    } else {
      ctx.strokeStyle = 'rgba(255,255,255,.75)'; ctx.lineWidth = 1.2; ctx.beginPath(); ctx.moveTo(px, py);
      if (slack > 1) { const mx = (px + tx) / 2 + slack * .45 * (dx >= 0 ? -1 : 1), my = (py + ty) / 2 + slack * .3; ctx.quadraticCurveTo(mx, my, tx, ty); } else ctx.lineTo(tx, ty);
      ctx.stroke();
    }
    ctx.restore();
    if (l.mode === 'launch' && this.focus && t - this.focus.t0 > .45) return;   // from here the focus view draws it
    lanternBody(ctx, l.b, cx, cy, { rot, glow, warm, alpha: l.alpha });
  }
  drawFocus(ctx, p) {
    const s = this.t - this.focus.t0, l = this.focus.l;
    const a = smooth(.45, 1.4, s) * (1 - smooth(4.6, 5.2, s));
    if (a <= 0) return;
    ctx.save(); ctx.globalAlpha = a;
    const g = ctx.createLinearGradient(0, 0, 0, H); g.addColorStop(0, p.night ? '#0a2220' : '#2f9c70'); g.addColorStop(.55, p.land0); g.addColorStop(1, p.land1);
    ctx.fillStyle = g; ctx.fillRect(0, 0, W, H);
    ctx.fillStyle = 'rgba(0,0,0,.12)'; ctx.beginPath(); ctx.ellipse(200, 560, 230, 60, 0, 0, TAU); ctx.fill();
    plant(ctx, 200, 520, 1.25, this.t);
    ctx.restore();
    // the lantern glides on from where it was let go to hang over the plant, lit (one lantern, never two)
    const gk = easeOut(smooth(.35, 1.4, s)), fade = 1 - smooth(4.6, 5.2, s);
    const k = this.k(), [px, py] = this.pivot(l);
    const sx0 = 200 + (l.fx - 200) * k, sy0 = 40 + 30 * this.zoom + (l.fy - 40) * k, spx = 200 + (px - 200) * k, spy = 40 + 30 * this.zoom + (py - 40) * k;
    const lx = lerp(sx0, 200, gk), ly = lerp(sy0, 150, gk), sc = lerp(k, 1.45, gk);
    ctx.save(); ctx.globalAlpha = fade;
    ctx.strokeStyle = `rgba(255,226,150,${.9 - .35 * gk})`; ctx.lineWidth = 1.6 - .4 * gk; ctx.beginPath(); ctx.moveTo(lerp(spx, 200, gk), lerp(spy, 0, gk)); ctx.lineTo(lx, ly - 22 * sc); ctx.stroke();
    lanternBody(ctx, l.b, lx, ly, { scale: sc, glow: 1, warm: .5 + .5 * (1 - gk), rot: (1 - gk) * -Math.atan2(l.fx - px, l.fy - py) });
    ctx.restore();
    ctx.save(); ctx.globalAlpha = a;
    const ta = smooth(1.2, 1.9, s);
    ctx.globalAlpha = a * ta; ctx.fillStyle = '#fff'; ctx.textAlign = 'center';
    ctx.font = '400 15px Roboto, system-ui'; ctx.fillText(l.b.name, 200, 596);
    ctx.font = '300 48px Roboto, system-ui'; ctx.fillText('30:00', 200, 648);
    ctx.restore();
  }
}
let last = performance.now();
function frame(now) {
  const dt = Math.min(.033, (now - last) / 1000); last = now;
  for (const s of sims) { if (!s.visible) continue; s.step(dt); s.draw(); }
  requestAnimationFrame(frame);
}
requestAnimationFrame(frame);

// scripted fingers: a few keyframes [t, x, y, down]
function path(keys) {
  return t => {
    if (t < keys[0][0] || t > keys[keys.length - 1][0]) return null;
    for (let i = 0; i < keys.length - 1; i++) {
      const [t0, x0, y0, d0] = keys[i], [t1, x1, y1] = keys[i + 1];
      if (t >= t0 && t <= t1) { const u = (t - t0) / (t1 - t0 || 1), e = u < .5 ? 2 * u * u : 1 - Math.pow(-2 * u + 2, 2) / 2; return { x: lerp(x0, x1, e), y: lerp(y0, y1, e), down: !!d0, show: true }; }
    }
    return null;
  };
}
window.Arc12 = { HomeSim, path, ghost, lanternBody, skyLantern, BLOCKS, X, Y, pal, W, H, plant };
})();
