// The line between the screens and the phone. In the app, window.Droid answers; on the web pages nothing does, and the
// screens keep their example day. ?mock=1 plays the phone's part, so that the live screens can be tested in a browser.
const BB = (() => {
  const Q = new URLSearchParams(location.search), mock = Q.has('mock'), N = window.Droid || null, live = !!N || mock;
  const B = { live, mock, s: null, on: [], calls: [] };
  const min = d => d.getHours() * 60 + d.getMinutes() + d.getSeconds() / 60;
  B.now = () => mock && B.clock != null ? B.clock : min(new Date());
  B.push = j => { const o = B.s; B.s = typeof j === 'string' ? JSON.parse(j) : j; B.on.forEach(f => { try { f(B.s, o); } catch (e) { console.error('push', e.stack || e); } }); };
  B.act = (n, a = {}) => { B.calls.push([n, a]); if (N) N.act(n, JSON.stringify(a)); else if (mock) B.phone(n, a); };
  B.shown = () => { B.onshow && B.onshow(); };
  // the native theme and the web theme are one
  B.day = key => { const d = new Date(); d.setDate(d.getDate() + key); return d; };
  if (N) { try { B.s = JSON.parse(N.state()); } catch (e) { console.error('state', e); B.s = {}; } const bg = B.s.night ? '#050A0C' : '#BFE6EE'; document.documentElement.style.background = document.body.style.background = bg; }
  if (mock) {
    const C = { sky: '#3E8FD0', saffron: '#E0A021', rose: '#D9637F', violet: '#7E6BD0', jade: '#34B082' }, p = (id, n, a, b, k, art, tone, o = {}) => ({ id, n, a, b, k, art, tone, plant: 0, ...o }), clone = o => JSON.parse(JSON.stringify(o));
    B.clock = +(Q.get('clock') || 680);
    const empty = Q.get('mock') === 'new', day = (h, sb, o = {}) => ({ h, sb, ...o });
    B.s = { coins: empty ? 0 : 430, onboarded: 1, name: 'Jade Bamboo', pro: 0, woven: 0, weave: 'house', night: 0, look: 'day', build: 'test',
      plan: empty ? [] : [p('m', 'Maths', 540, 630, 'focus', 'saffron', C.saffron, { done: 1 }), p('p', 'Polity', 660, 810, 'focus', 'sky', C.sky, { plant: 2 }), p('n', 'Nap', 840, 870, 'nap', 'lotus', '#E79AB0'), p('h', 'History', 960, 1020, 'focus', 'rose', C.rose), p('s', 'Sleep', 1380, 1830, 'sleep', 'moon', '#8C86D8')],
      gaps: empty ? [] : [{ a: 570, b: 600, key: 'g1', n: 'Maths', no: 0 }], tags: [{ n: 'Maths', c: C.saffron, art: 'saffron' }, { n: 'Polity', c: C.sky, art: 'sky' }, { n: 'History', c: C.rose, art: 'rose' }], tag: 'Polity', title: '', min: 60, voice: 1, desk: 0,
      snd: { on: 1, key: 'WIND', list: [['WIND', 'Wind'], ['RAIN', 'Rain on leaves'], ['LAKE', 'Lake']] }, own: [0], plant: 0, price: [0, 120, 200, 0, 250, 300], wake: 390, bed: 1380, push: 5, nap: 0, napm: 30, run: null, result: null, sleep: null,
      set: { ring: 'Bird', push: 5, photo: 0, over: 1, clear: 1, snd: 'Wind', voicelang: 'English', cam: 0, home: 'ARC', look: 'day', bg: 'PAPER', weave: 'house', pan: 1, aloud: 1, block: 1, blocksleep: 1, apps: 'Instagram, YouTube', nplan: 1, nend: 1, nday: 1, perms: 0 },
      touch: { today: empty ? 0 : 0, blocks: empty ? 0 : 1, total: empty ? 0 : 12 }, world: { day: empty ? 0 : 9, coins: empty ? 0 : 430, cold: 0, dry: 0, heat: 0, plots: empty ? [] : Array.from({ length: 9 }, (_, i) => ({ p: [i % 6, (i * 2) % 6], m: 60 + i * 20 })), log: [], lost: 0 },
      an: empty ? null : { today: 3, dom: 24, mname: 'December', dow1: 1, dim: 31, subj: [['Polity', C.sky], ['Maths', C.saffron], ['History', C.rose]], wk: [1.5, 2, 0, 1.5, 0, 0, 0], lw: [1, 1, 2, 0, 0, 1, 0], mo: [0, 1, 2, 1, 0, 0, 1, 2, 2, 1, 0, 1, 1, 2, 1, 0, 1, 2, 1, 1.5, 1.5, 2, 0, 1.5],
        day: { sb: [0, 1.5, 0], hr: [0, 0, 0, 60, 30, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], kept: [1, 1], sleep: 440, night: [[1390, 1830]], push: 'done at 6:41', longest: 90 }, week: { sb: [3, 1.5, .5], hr: [0, 0, 20, 100, 100, 30, 0, 0, 0, 40, 10, 0, 0, 0, 0, 0, 0, 0], kept: [5, 7], sleep: 425, night: [[1400, 1815], null, [1450, 1830], [1390, 1830]], push: '3 mornings, 15 push-ups' }, month: { sb: [12, 8, 6], hr: [0, 10, 60, 340, 360, 140, 80, 60, 40, 90, 130, 60, 20, 60, 0, 0, 0, 0], kept: [22, 30], sleep: 410, night: [[1420, 1810], [1400, 1815], null, [1395, 1822]], push: '14 mornings, 70 push-ups' },
        blocks: [{ n: 'Maths', a: 540, b: 630, art: 'saffron', tone: C.saffron }] },
      coach: empty ? {} : { pan: { ok: 1, big: '4 of 7', sub: 'days with a finished block', cards: [{ t: 'Finished blocks', k: 'cols', v: [1, 2, 0, 1, 0, 0, 0], l: ['F', 'S', 'S', 'M', 'T', 'W', 'T'], hi: 3, u: 'blocks' }] }, kon: { ok: 1, big: '9 to 11', sub: 'is when your light is strongest', cards: [{ t: 'Your hours', p: 'Minutes a day', k: 'cols', v: [0, 40, 30, 10], l: ['7 am', '9', '11', '1 pm'], hi: 1, u: 'min' }] }, fuku: { ok: 1, big: '7 h 05', sub: 'a night, this week', cards: [{ t: 'Your nights', k: 'nights', v: [[1400, 1815, 'F'], [1375, 1815, 'S'], null, [1390, 1830, 'M']] }] }, toki: { ok: 0, seen: 1 }, yuzu: { ok: 0, seen: 2 }, kuro: { ok: 1, big: '0', sub: 'times you picked up the phone', cards: [{ t: 'Pick-ups in a block', k: 'cols', v: [2, 1, 0], l: ['F', 'S', 'S'], hi: 2, u: 'times' }] }, poko: { ok: 0, seen: 0 } }, panel: { today: '1 h 30', next: 'Polity at 11' } };
    const S = () => B.s, send = () => { const c = clone(B.s); setTimeout(() => B.push(c), 40); };
    B.phone = (n, a) => { const s = S(), f = s.plan.find(q => q.id === a.id);
      if (n === 'start') { s.run = { id: a.id || 'free', n: f ? f.n : s.tag || 'Focus', art: f ? f.art : 'jade', tone: f ? f.tone : '#34B082', min: a.min, el: 0, at: Date.now(), grace: 9, paused: 0, plant: f ? f.plant : s.plant, sess: 0, of: Math.ceil((a.min || 30) / 30), voice: 1, desk: s.desk, title: s.title }; s.result = null; }
      if (n === 'cancel') s.run = null; if (n === 'pause') { s.run.el += Date.now() - s.run.at; s.run.at = Date.now(); s.run.paused = Date.now(); } if (n === 'resume') { s.run.paused = 0; s.run.at = Date.now(); }
      if (n === 'stop') { s.result = { id: 'x', plan: s.run.id, n: s.run.n, min: 12, coins: 0, done: 0, touch: 1, end: 'STOPPED_BY_STUDENT' }; s.run = null; } if (n === 'finish') { s.result = { id: 'x', plan: s.run.id, n: s.run.n, min: s.run.min, coins: 20, done: 1, touch: 0, end: 'ALL' }; const q = s.plan.find(z => z.id === s.run.id); if (q) q.done = 1; s.coins += 20; s.run = null; } if (n === 'dismiss') s.result = null;
      if (n === 'move') { f.b += a.a - f.a; f.a = a.a; } if (n === 'resize') f.b = a.b; if (n === 'skip') f.skip = 1; if (n === 'unskip') f.skip = 0; if (n === 'remove') s.plan.splice(s.plan.indexOf(f), 1);
      if (n === 'add') s.plan.push({ id: 'x' + s.plan.length + a.a, n: a.tag || 'Focus', a: a.a, b: a.b, k: 'focus', art: a.art || 'jade', tone: a.tone || '#34B082', plant: 0 }), s.plan.sort((x, y) => x.a - y.a); if (n === 'retag') { f.n = a.tag; const t = s.tags.find(q => q.n === a.tag); f.tone = t.c; f.art = t.art; }
      if (n === 'gap') { const g = s.gaps.find(q => q.key === a.key); if (a.ok) s.gaps.splice(s.gaps.indexOf(g), 1); else g.no = 1; } if (n === 'buy') { s.own.push(a.i); s.coins -= s.price[a.i]; s.plant = a.i; } if (n === 'plant') s.plant = a.i; if (n === 'tag') s.tag = a.n; if (n === 'onboarded') s.onboarded = 1; if (n === 'pro') s.pro = a.on; if (n === 'set') { s.set[a.k] = a.v; if (a.k === 'push') s.push = a.v; if (a.k === 'bg') s.woven = a.v === 'WOVEN' ? 1 : 0; if (a.k === 'weave') s.weave = a.v; }
      if (n !== 'open' && n !== 'theme') send(); };
  }
  return B;
})();
window.BB = BB; // the phone speaks to it by this name
