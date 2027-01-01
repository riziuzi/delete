// The real pages of Bamboo in a browser, and behind them Bamboo's own Kotlin code on the pretended phone (phone/tests/Serve.kt).
// A finger on the glass goes the whole way: page, bridge, app, plan, and back as a new state.
import { spawn } from 'node:child_process';
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
export const ROOT = process.env.BAMBOO_ROOT || path.resolve(here, '../../..');
export const OUT = process.env.OUT || path.join(ROOT, 'build/core-tests/phone');
const WEB = path.join(ROOT, 'bamboo/src/main/assets/web');
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.webp': 'image/webp', '.png': 'image/png', '.svg': 'image/svg+xml', '.json': 'application/json', '.woff2': 'font/woff2', '.ttf': 'font/ttf', '.mp4': 'video/mp4' };

/** The pages, served from the folder of the app. */
export const serve = () => new Promise(done => {
  const s = http.createServer((q, r) => {
    const p = path.normalize(path.join(WEB, decodeURIComponent(new URL(q.url, 'http://x').pathname)));
    if (!p.startsWith(WEB) || !fs.existsSync(p) || fs.statSync(p).isDirectory()) { r.writeHead(404); r.end(); return; }
    r.writeHead(200, { 'content-type': TYPES[path.extname(p)] || 'application/octet-stream' }); fs.createReadStream(p).pipe(r);
  }).listen(0, '127.0.0.1', () => done({ url: `http://127.0.0.1:${s.address().port}/index.html`, close: () => s.close() }));
});

export const browser = async () => {
  const { chromium } = await import('playwright');
  if (process.env.CHROMIUM === 'sparticuz') { const c = (await import('@sparticuz/chromium')).default; return chromium.launch({ executablePath: await c.executablePath(), args: ['--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage', '--force-color-profile=srgb'], headless: true }); }
  return chromium.launch({ headless: true });
};

/** The pretended phone as a program of its own, one line in, one line out. */
class Phone {
  constructor() {
    const env = { ...process.env }; delete env.JAVA_TOOL_OPTIONS;
    this.p = spawn('java', ['-Xmx400m', '-Duser.timezone=Asia/Kolkata', '-cp', fs.readFileSync(path.join(OUT, 'classpath'), 'utf8').trim(), 'tests.RunKt', '/tmp', 'serve', '/none'], { env, stdio: ['pipe', 'pipe', 'inherit'] });
    this.wait = []; let rest = '';
    this.p.stdout.on('data', b => { rest += b; let i; while ((i = rest.indexOf('\n')) >= 0) { const l = rest.slice(0, i); rest = rest.slice(i + 1); if (l[0] === '@') this.wait.shift()(JSON.parse(l.slice(1))); } });
  }
  ask(o) { return new Promise((yes, no) => { this.wait.push(r => r.error ? no(new Error(r.error)) : yes(r)); this.p.stdin.write(JSON.stringify(o) + '\n'); }); }
  end() { this.p.stdin.end(); this.p.kill(); }
}

export const sleep = ms => new Promise(r => setTimeout(r, ms));
export const hm = m => { m = ((Math.round(m) % 1440) + 1440) % 1440; return `${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`; };
export const at = t => { const [h, m] = t.split(':').map(Number); return h * 60 + m; };
const span = (from, to) => { const a = at(from); let b = at(to); if (b <= a) b += 1440; return { a, b }; };
export const study = (n, from, to, o = {}) => ({ id: o.id || n.toLowerCase(), n, k: 'focus', ...span(from, to), ...o });
export const night = (from, to, o = {}) => ({ id: 'night', n: '', k: 'sleep', ...span(from, to), ...o });
export const nap = (from, to) => ({ id: 'nap', n: '', k: 'nap', ...span(from, to) });

/** One phone with its page, and a finger. */
export class Hand {
  constructor(b, url) { this.b = b; this.url = url; this.phone = new Phone(); this.errors = []; this.toasts = []; this.acts = []; this.last = null; }

  /** A phone at [time] with this plan, and Bamboo open. [first]: just installed ([bare]: also without the two switches that Kuro needs), without a plan; the page opens where the app opens it. */
  async start(time, plan, { page = 'schedule', day = '2026-12-28', view = 'house', width = 300, height = 650, first = 0, bare = 0 } = {}) {
    this.view = view; this.size = { width, height };
    await this.took(await this.phone.ask({ c: 'new', time, day, plan, first: first ? 1 : 0, bare })); if (view !== 'house') await this.took(await this.phone.ask({ c: 'act', n: 'note', a: { k: 'dayview', v: view } }));
    await this.open(first ? 'home' : page); return this;
  }

  took(r) { this.r = r; this.off = r.now - Date.now(); for (const l of r.js) if (/toast\((['"])(.*?)\1/.test(l)) this.toasts.push(/toast\((['"])(.*?)\1/.exec(l)[2]); return r; }
  now() { return Date.now() + this.off; }

  async open(page = 'schedule') {
    if (this.ctx) await this.ctx.close();
    this.ctx = await this.b.newContext({ viewport: this.size, deviceScaleFactor: 1, hasTouch: true, reducedMotion: 'no-preference', timezoneId: 'Asia/Kolkata', locale: 'en-IN' });
    const pg = this.pg = await this.ctx.newPage(); this.last = null;
    pg.on('pageerror', e => this.errors.push(String(e.message).slice(0, 200))); pg.on('console', m => { if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) this.errors.push(m.text().slice(0, 200)); });
    await pg.exposeFunction('__act', (n, a) => { this.queue = (this.queue || Promise.resolve()).then(() => this.act(n, JSON.parse(a || '{}'))).catch(e => this.errors.push('app: ' + String(e.message).slice(0, 300))); });
    // The page's clock runs with the phone's clock.
    await pg.addInitScript(({ off, state }) => {
      const R = Date; window.__off = off; const N = function (...a) { return new.target ? (a.length ? new R(...a) : new R(R.now() + window.__off)) : new R(R.now() + window.__off).toString(); }; N.now = () => R.now() + window.__off; N.parse = R.parse; N.UTC = R.UTC; N.prototype = R.prototype; window.Date = N;
      window.Droid = { state: () => state, act: (n, a) => { window.__act(n, a); }, sfx() {}, hushed: () => 1, book: () => '' };
    }, { off: this.off, state: this.r.state });
    await pg.goto(this.url); await pg.waitForFunction(() => window.APP && window.BB && window.APP.go); await sleep(350);
    if (page !== 'home') await this.goTo(page);
  }
  async goTo(page, st) { await this.pg.evaluate(([p, s]) => APP.go(p, s), [page, st]); await sleep(page === 'schedule' ? 900 : 500); }

  async act(n, a) { this.acts.push([n, a]); const r = this.took(await this.phone.ask({ c: 'act', n, a, now: this.now() })); for (const l of r.js) await this.pg.evaluate(s => { try { (0, eval)(s); } catch (e) { console.error('js', e.message); } }, l).catch(() => {}); if (r.truth) this.last = null; await sleep(40); await this.push(r.state); }
  /** The phone sends its state, as the app does after each action and every half minute; the same state is not sent twice. */
  async push(state) { if (state === this.last) return; this.last = state; await this.pg.evaluate(s => BB.push(s), state).catch(() => {}); }
  /** The app's own look every 30 seconds. */
  async tick() { await this.settle(); const r = this.took(await this.phone.ask({ c: 'push', now: this.now() })); await this.push(r.state); await sleep(60); }
  /** Time passes ([min] minutes), on the phone and on the page. */
  async pass(min) { await this.settle(); this.took(await this.phone.ask({ c: 'pass', ms: Math.round(min * 60000) })); await this.pg.evaluate(o => { window.__off = o; }, this.off); await this.push(this.r.state); await sleep(120); return this.r; }
  async tell(c, o = {}) { await this.settle(); const r = this.took(await this.phone.ask({ c, now: this.now(), ...o })); if (!this.closed) await this.push(r.state); return r; }
  async settle() { let q; do { q = this.queue; await q; } while (q !== this.queue); }

  // ------------------------------------------------------------ the finger
  js(f, a) { return this.pg.evaluate(f, a); }
  /** A point of the drawn picture, in the glass's own coordinates. */
  pt(x, y) { return this.js(([x, y]) => { const S = APP.S[APP.cur]; return [((S.ex || 0) + x) * S.k, ((S.ey || 0) + y) * S.k]; }, [x, y]); }
  async tap(x, y) { const [a, b] = await this.pt(x, y); await this.pg.mouse.move(a, b); await this.pg.mouse.down(); await sleep(40); await this.pg.mouse.up(); await sleep(420); await this.settle(); }
  async drag(x, y, dy, { hold = 420, dx = 0, steps = 12, before = null } = {}) {
    const [a, b] = await this.pt(x, y), [c, d] = await this.pt(x + dx, y + dy); await this.pg.mouse.move(a, b); await this.pg.mouse.down(); await sleep(hold); for (let i = 1; i <= steps; i++) { await this.pg.mouse.move(a + (c - a) * i / steps, b + (d - b) * i / steps); await sleep(35); } await sleep(160); if (before) await before(); await this.pg.mouse.up(); await sleep(750); await this.settle();
  }
  /** Presses a button: the first one that can be seen and really lies on top. [within]: a place inside it, from its middle. */
  async press(sel, within = [0, 0]) {
    let r = null, end = Date.now() + 6000;
    while (!(r = await this.js(([sel, dx, dy]) => { for (const e of document.querySelectorAll(sel)) { const b = e.getBoundingClientRect(); if (b.width < 2 || b.height < 2 || getComputedStyle(e).pointerEvents === 'none') continue; const x = b.x + b.width / 2 + dx, y = b.y + b.height / 2 + dy, t = document.elementFromPoint(x, y); if (t && (t === e || e.contains(t) || t.contains(e))) return [x, y]; e.scrollIntoView({ block: 'nearest', inline: 'center' }); } return null; }, [sel, ...within]))) { if (Date.now() > end) throw new Wrong(`the button ${sel} cannot be pressed`); await sleep(80); }
    await this.pg.mouse.move(r[0], r[1]); await this.pg.mouse.down(); await sleep(30); await this.pg.mouse.up(); await sleep(380); await this.settle();
  }
  text(sel) { return this.js(s => (document.querySelector(s) || {}).innerText || '', sel); }

  // ------------------------------------------------------------ Schedule
  /** What is drawn now. */
  sees() { return this.js(() => { const H = APP.S.schedule.D.H, V = H.view; return { ed: V.ed, v: V.v, sheet: V.sheet, sel: H.sel && H.sel.n, be: document.querySelectorAll('.be').length, bl: H.bl.map(b => ({ id: b.id, n: b.n, a: b.a, b: b.b, k: b.k, brk: b.brk || 0, y: b.y, h: b.h })), lay: (H.lay || []).map(q => ({ kind: q.i.ses ? 'tag' : q.i.gap ? (q.i.brk ? 'break' : 'free') : 'block', y: q.y, h: q.h, a: q.i.a, b: q.i.b })) }; }); }
  async block(n) { const s = await this.sees(), b = s.bl.find(q => q.n === n || q.id === n); if (!b) throw new Wrong(`${n} is not on the page`); return b; }
  async tapBlock(n, dy = .5) { const b = await this.block(n); await this.tap(200, b.y + b.h * dy); }
  async pen(on = true) { await this.press(on ? '[data-pen]' : '[data-done]'); await sleep(350); }
  async done(which) { await this.pen(false); if (which) await this.answer(which); }
  /** "Only today" or "Every day". */
  async answer(which) { await this.press(`[data-card] [data-w="${which === 'today' ? 1 : 0}"]`); }
  /** The plan as the phone has it. */
  plan() { return this.r.plan.map(p => `${p.id}=${hm(p.a)}-${hm(p.a + p.m)}${p.brk > 0 ? `|brk${p.brk}` : p.brk < 0 ? '|alone' : ''}`).join(' '); }
  /** The plan as the page draws it. */
  async drawn() { const s = await this.sees(); return s.bl.slice().sort((p, q) => (p.a % 1440) - (q.a % 1440)).map(p => `${p.id}=${hm(p.a)}-${hm(p.b)}${p.brk > 0 ? `|brk${p.brk}` : p.brk < 0 ? '|alone' : ''}`).join(' '); }
  async shot(file) { fs.mkdirSync(path.dirname(file), { recursive: true }); await this.pg.screenshot({ path: file }); }
  async end() { try { await this.settle(); } catch { } await this.ctx?.close().catch(() => {}); this.phone.end(); }
}

export class Wrong extends Error {}
export const same = (want, got, what = '') => { if (JSON.stringify(want) !== JSON.stringify(got)) throw new Wrong(`${what} expected <${want}> but was <${got}>`.trim()); };
export const yes = (b, what = '') => { if (!b) throw new Wrong(what || 'not true'); };

export const cases = [], group = name => ({ test: (id, what, run) => cases.push({ id, area: name, what, run }), ask: (id, what, run) => cases.push({ id, area: name, what, run, ask: true }) });
