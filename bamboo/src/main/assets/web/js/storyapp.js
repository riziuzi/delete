// The stories as a page of the app. The phone sends the numbers (BB.s.story), and here they become sentences.
// A story whose number was not measured is not told. Nothing is asked, except the three things after a block, and that can be ignored.
const TALES = (() => {
  const { C, span } = R20, SET = STORY.SETS;
  const PLANT = ['jade-bamboo', 'emerald-puff', 'moonpetal', 'fiddlehead-fern', 'lantern-lily', 'cherry-blossom'], of = (k, i, o) => ({ ...SET[k].list[i], ...o }), count = (n, f = span) => q => f(Math.round(n * C(q)));
  const h12 = h => (h % 12) || 12, ampm = h => h % 24 < 12 ? 'am' : 'pm', between = (a, b) => ampm(a) === ampm(b) ? `${h12(a)} to ${h12(b)} ${ampm(b)}` : `${h12(a)} ${ampm(a)} to ${h12(b)} ${ampm(b)}`, clock = m => `${h12(Math.floor(m / 60))}${m % 60 ? ':' + String(m % 60).padStart(2, '0') : ''} ${ampm(m / 60)}`, days = n => n === 1 ? '1 day' : n + ' days', start = min => () => BB.act('start', { id: '', min });
  const day0 = () => { const d = new Date(); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`; };

  // Kuro has a part only while he really counts on this phone.
  const kuroOn = s => !!(s.videos || {}).active;
  const make = {
    evening(s, t) { const l = [], V = (t.day || []).map(b => b.m), big = V.length ? Math.max(...V) : 0, g = V.indexOf(big), on = (t.week || []).filter(d => d.on).length;
      if (big >= 10) l.push(of('evening', 0, { d: { v: V, g, art: t.day.map(b => b.art) }, n: span(big), c: count(big), ct: STORY.pathT(V)[g], h: t.long ? `Yesterday: ${span(t.long)}` : '', say: t.long && big > t.long ? 'Longer than yesterday. Well done.' : '' }));
      const p = t.picks || {}; if (kuroOn(s) && p.t != null) { const less = p.y != null && p.y > p.t, k = C(p.t, 1, 6); l.push(of('evening', 1, { d: { n: p.t }, n: String(p.t), c: q => String(less ? p.y - Math.round((p.y - p.t) * C(q)) : Math.round(p.t * C(q))), ct: [.55, .85 + (k - 1) * .42], step: k, h: p.y == null ? '' : `Yesterday: ${p.y}`, say: !p.t ? 'Not once. Very good.' : less ? `${p.y - p.t} fewer than yesterday.` : 'Put the phone in another room next time.' })); }
      if (t.stairs) l.push(of('evening', 2, { d: t.stairs, n: span(t.stairs.a), h: `Before the break: ${span(t.stairs.b[t.stairs.b.length - 1])}` }));
      if (on && s.age >= 6) l.push(of('evening', 3, { d: { l: t.week.map(d => d.l), art: t.week.map(d => d.on ? PLANT[d.p] || PLANT[0] : '') }, n: on + ' of 7', c: q => Math.min(on, Math.ceil(on * C(q))) + ' of 7', step: on, h: '', say: on === 7 ? 'You studied every day. I am proud of you.' : t.week[6].on ? '' : 'You can still add today with one short block.', go: s.plan.some(b => b.k === 'focus') ? null : ['Add a block at 9 am', 'Added to your plan'], act: () => BB.act('add', { a: 540, b: 600, tag: s.tag || '' }) }));
      return l; },
    after(s, t) { return t.last && t.last.ok && !t.last.broke ? [of('after', 0, { d: { name: t.last.n }, act: i => { const l = (t.recall || '').split(';').filter(Boolean); l.push([day0(), t.last.n.replace(/[;|]/g, ' '), i ? 0 : 1].join('|')); BB.act('note', { k: 'recall', v: l.slice(-20).join(';') }); BB.act('note', { k: 'recalloff', v: '' }); }, ask: SET.after.list[0].ask })] : []; },
    broke(s, t) { const b = t.last; if (!b || !b.broke) return []; const u = b.min <= 60 ? 10 : b.min <= 180 ? 30 : 60, F = Array.from({ length: 6 }, (_, i) => C(b.min / u - i)), hd = t.hard, m = hd && hd.at <= 15 ? 10 : hd && hd.at <= 20 ? 15 : 20;
      const l = [of('broke', 0, { d: { full: F }, n: span(b.min), c: count(b.min) })];
      if (hd) l.push(of('broke', 1, { d: hd, n: hd.at + ' min', h: `Most often between minute ${hd.a} and ${hd.b}` }));
      l.push(of('broke', 2, {}), of('broke', 3, { n: m + ' min', go: [`Start ${m} minutes`, 'Block started'], h: hd && m < hd.at ? 'It ends before you usually stop.' : 'Short blocks are easier to complete.', act: start(m) })); return l; },
    // days before the app was on this phone are not missed days
    back(s, t) { const on = t.before || [], k = on.filter(Boolean).length, dark = 7 - k; if (!k || on[6]) return []; const l = s.age >= 7 ? [of('back', 0, { d: { on }, n: k + ' of 7', say: dark === 1 ? 'One missed day is no problem.' : 'You can start again today.' })] : [];
      const c = t.came || []; if (c.length > 1) { const m = Math.round(c.reduce((a, q) => a + q[1], 0) / c.length); l.push(of('back', 1, { d: { l: c }, n: span(m), h: `Average of the last ${c.length} times`, say: m <= 45 ? 'A short block is enough to start again.' : 'One block is enough to start again.' })); }
      l.push(of('back', 2, { go: ['Start 25 minutes', 'Block started'], act: start(25) })); return l; },
    sunday(s, t) { const l = [], b = t.best, sl = t.sleep || [], e = t.exam;
      if (b) l.push(of('sunday', 0, { d: { a: b.a % 12, b: b.a % 12 + 2 }, n: between(b.a, b.b) }));
      if (sl.length > 1 && sl.every((q, i) => !i || q[1] < sl[0][1])) { l.push(of('sunday', 1, { d: { v: sl }, n: sl[0][2], t: sl[0][0] === '7 h +' ? 'Average study time after 7 h of sleep or more' : 'Average study time after 6 to 7 h of sleep', h: `After ${sl[sl.length - 1][0] === '6 h' ? '6 to 7 h' : 'less than 6 h'}: ${sl[sl.length - 1][2]}` })); }
      if (e && e.days > 0) { const all = Math.round(e.days / Math.max(.02, 1 - e.k)); l.push(of('sunday', 2, { d: { k: e.k }, n: days(e.days), c: q => days(Math.round(all - (all - e.days) * C(q))), t: `Time until ${e.n || 'your exam'}`, h: all > e.days ? `${all - e.days} of ${all} days used` : '', say: e.k > .6 ? 'Start with past papers now.' : '' })); }
      if (t.up) l.push(of('sunday', 3, { d: { n: t.up }, n: `+${t.up} ${t.up === 1 ? 'block' : 'blocks'}`, h: 'Compared with days when you get up late', go: null })); return l; },
    // one tip a day, and every day another one
    kontip(s, t) { const l = [], e = t.exam || {}, X = STORY.exam(e.n || '', s.tags.map(q => q.n)), f = t.forget, day = d => new Date(Date.now() + d * 864e5).toLocaleDateString('en', { weekday: 'long' }), x = e.n || 'your exam';
      if (e.reach && e.days > 0) { const [a, b] = e.reach; l.push(of('kontip', 0, { d: { now: C(e.k, .14, .8), p: C(e.reach[2] / 100, .04, .9), a: C(a / 100, .08, .94), b: C(b / 100, .1, .97) }, t: `Study hours completed by ${x}`, n: a + '%', c: (q, H) => (H.done ? b : a) + '%', h: `Projected from your last 4 weeks, ${days(e.days)} left`, say: b > a ? `15 more minutes a day: ${b}%.` : 'You are on schedule.', go: b > a ? ['Show 15 more minutes a day', `${b}% with 15 more minutes a day`] : null })); }
      if (f) l.push(of('kontip', 2, { d: { t: f.t, l: f.l }, n: f.n, h: `Last studied ${days(f.days)} ago`, act: () => { BB.act('tag', { n: f.n }); BB.act('start', { id: '', min: 15 }); } }));
      if (X.at) l.push(of('kontip', 5, { d: { a: X.at / 60 % 12, b: X.at / 60 % 12 + X.min / 60 }, t: `Start of the first paper, ${X.name}`, n: clock(X.at), h: `It ends at ${clock(X.at + X.min)}.`, go: null }));
      if (X.q) l.push(of('kontip', 4, { n: Math.round(X.min * 60 / X.q) + ' sec', c: q => Math.round(X.min * 60 / X.q * C(q)) + ' sec', d: { n: X.q }, t: `Time per question in ${X.name}` }));
      if (X.minus) l.push(of('kontip', 3, { h: `Correct answer: +${X.plus} marks. Wrong answer: −${X.minus}.` }));
      if (e.days >= 3 && e.days <= 14) { const m = Math.round(e.days / 2); l.push(of('kontip', 8, { d: { t: [0, m / e.days, (e.days - 1) / e.days], l: ['today', day(m), day(e.days - 1).slice(0, 3) + '.'], end: 'exam' }, t: `Revision days before ${x}`, h: `Today, ${day(m)} and ${day(e.days - 1)}`, go: null })); }
      if (!(t.week || []).some(d => d.on)) l.push(of('kontip', 7, { act: start(20) }));
      // The planned time only from blocks this student has made. What it leads to is the exam, not a number of blocks.
      const w = s.planweek || 0; if (w >= 120) l.push(of('kontip', 6, { d: { v: Array(Math.min(10, Math.floor(w / 30))).fill(30), g: 0 }, n: span(w), c: count(w), h: e.days >= 7 ? `Until ${x}: ${Math.round(w / 420 * e.days)} h` : '' }));
      return l.length ? [l[Math.floor(Date.now() / 864e5) % l.length]] : l; },
    mood(s) { const b = s.back || {}; return STORY.tenCards({ a: b.a || s.tag || 'Focus', o: b.o, min: b.min || 0, last: b.last, step: b.due ? b.step : 0 }).map(q => ({ ...q, act: i => i ? q.end && BB.act('freeday') : BB.act('ten', { n: q.sub }) })); },
  };
  const all = s => { const t = s.story || {}, o = {}; Object.keys(make).forEach(k => { const list = make[k](s, t); if (list.length) o[k] = { name: SET[k].name, list }; }); return o; };
  // which one a friend has ready now. seen: it was opened already, so nobody waits with a gold ring
  function ready(s, now = BB.now()) { const t = s && s.story; if (!t || s.run) return null; const o = all(s), d = day0(), fresh = t.last && t.last.end > Date.now() - 3 * 36e5, wd = new Date().getDay(), wait = s.plan.some(b => b.k === 'focus' && !b.done && !b.skip && b.b > now), off = (s.story.off || '').split(',').filter(Boolean); let seen = {}; try { seen = JSON.parse(t.seen || '{}') || {}; } catch (e) {}
    const l = [['broke', fresh && t.last.broke, t.last && t.last.id], ['after', fresh && t.last.ok && !t.last.broke && off.length < 7, t.last && t.last.id], ['back', !(t.day || []).length, d], ['evening', (t.day || []).length && (!wait || now >= 1260), d], ['sunday', (wd === 0 && now >= 1020) || (wd === 1 && now < 720), d], ['kontip', 1, d]].filter(q => o[q[0]] && q[1]).map(([k, , id]) => ({ k, id, seen: seen[k] === id, who: o[k].list[0].w }));
    return l.find(q => !q.seen) || l[0] || null; }
  function mark(s, r) { if (!r) return; let seen = {}; try { seen = JSON.parse(s.story.seen || '{}') || {}; } catch (e) {} if (seen[r.k] !== r.id) { seen[r.k] = r.id; s.story.seen = JSON.stringify(seen); BB.act('note', { k: 'storyseenat', v: s.story.seen }); }
    // seven days in a row without an answer: Kon does not come with the three things any more
    if (r.k === 'after') { const l = (s.story.off || '').split(',').filter(Boolean), d = day0(); if (!l.includes(d)) { l.push(d); s.story.off = l.slice(-7).join(','); BB.act('note', { k: 'recalloff', v: s.story.off }); } } }
  // the answers about the three things are a number too
  function known(s) { const l = ((s.story && s.story.recall) || '').split(';').filter(Boolean).slice(-10); if (l.length < 3) return null; const g = l.filter(q => q.endsWith('|1')).length; return { n: `${g} of ${l.length}`, q: 'Recall after study', h: `Blocks after which you named 3 things, last ${l.length}.`, p: { k: 'known', n: l.length, g } }; }
  return { all, ready, mark, known, day0, kuroOn };
})();

const makeStories = S => {
  const LV = typeof BB !== 'undefined' && BB.live; let own = {}, test = 0, age = null, D = null, tb = null, low = null;
  const has = id => (!id.startsWith('kuro') || TALES.kuroOn(BB.s)) && !!KPI.get(...id.split('-')), fresh = () => { own = LV ? TALES.all(BB.s) : STORY.SETS; if (!Object.keys(own).length) own = { mood: STORY.SETS.mood }; };
  fresh(); S.sets = () => test || !LV ? STORY.SETS : own;
  S.more = Q => { if (test || !LV) return Q.k; const l = Q.k.filter(has); KPI.D[Q.w].forEach(k => { const id = `${Q.w}-${k.id}`; if (l.length < 3 && !l.includes(id) && has(id)) l.push(id); }); return l; };
  S.due = () => test ? 'Ten minutes' : LV && BB.s.back && BB.s.back.due ? BB.s.back.t : ''; S.page = w => S.nav('analytics', w); S.close = () => S.leave ? S.leave() : S.nav('home');
  S.did = (Q, kind, i) => { if (!LV) return; if (test) { APP.toast('Test only. Nothing was changed.'); return; } if (Q.act) setTimeout(() => Q.act(i), kind === 'ask' && Q.sc === 'recall' ? 0 : 1300); };
  D = STORY.make(S); const H = D.H, days = () => 0;
  function open(k) { H.age = age == null ? days() : age; if (test || !LV) { D.state(k || 'evening'); return; } fresh(); KPI.extra = { 'kon-known': TALES.known(BB.s) }; const r = TALES.ready(BB.s); if (!k) k = r ? r.k : 'mood'; if (r && r.k === k) TALES.mark(BB.s, r); D.state(own[k] ? k : 'mood'); }
  if (typeof TESTS !== 'undefined') { const NM = { evening: 'Today', after: 'After a block', broke: 'Block stopped early', back: 'After a day without study', sunday: 'This week', kontip: 'Exam tips', mood: 'Ten minutes' };
    tb = TESTS.put(S, () => [['My own numbers', Object.keys(LV ? TALES.all(BB.s) : {}).map(k => [NM[k], () => { test = 0; open(k); }])], ['With example numbers', Object.entries(NM).map(([k, n]) => [n, () => { test = 1; open(k); }])], ['Only the last page', [['Show it', () => { if (!H.place) S.ui.querySelector('[data-x]').click(); }]]]], { right: 23, top: 816 }); }
  return { ...D, H, state: k => { test = 0; open(k); }, resume: () => { if (H.place) return true; if (!D.cur) return false; D.tell(H.i, 1, 1); return true; }, back: () => { if (H.sheet) { D.sheet(0); return true; } return false; }, draw: c => { D.draw(c); if (H.place) { c.fillStyle = S.night ? '#000' : '#F3F7F2'; c.fillRect(-60, -120, 520, 124); } if (low !== !!H.place) { low = !!H.place; S.signs && S.signs(); } }, get cur() { return D.cur; } };
};

// the round face on Home: one friend has something to tell. A gold ring means that you have not heard it yet
const storyDoor = S => {
  if (typeof BB === 'undefined' || !BB.live) return { sync() {} };
  const b = document.createElement('button'); b.type = 'button'; b.className = 'sdoor'; b.innerHTML = '<canvas width="96" height="96"></canvas>'; Object.assign(b.style, { position: 'absolute', left: '76px', top: '20px', width: '48px', height: '48px', borderRadius: '50%', padding: 0, display: 'none', pointerEvents: 'auto', transition: 'opacity .3s' }); S.ui.appendChild(b); let was = '';
  const cv = b.firstChild, menu = S.ui.querySelector('[data-m]'); setInterval(() => { if (b.style.display !== 'none' && !document.hidden) { const v = menu && menu.style.opacity === '0' ? 0 : 1; if (+b.style.opacity !== v) { b.style.opacity = v; b.style.pointerEvents = v ? 'auto' : 'none'; } } }, 300); Object.assign(cv.style, { width: '48px', height: '48px', borderRadius: '50%', display: 'block' }); b.onclick = () => { R20.sfx('open'); S.nav('stories'); };
  function sync(show = true) { const r = BB.s.set && BB.s.set.pan === 0 ? null : TALES.ready(BB.s), on = show && r; b.style.display = r ? '' : 'none'; b.style.opacity = on ? 1 : 0; b.style.pointerEvents = on ? 'auto' : 'none'; if (!r) return; b.style.boxShadow = r.seen ? '0 0 0 2px rgba(255,255,255,.55)' : '0 0 0 3.5px #FFC93F, 0 0 0 6px rgba(255,255,255,.35)'; b.setAttribute('aria-label', `Open ${Cast.X[r.who].name}'s story`);
    const key = r.who + S.night; if (key === was) return; was = key; const f = new Cast.Actor(r.who, 'idle'), c = cv.getContext('2d'), z = 96 / (f.K.w * .92); for (let i = 0; i < 20; i++) f.step(.03); c.setTransform(1, 0, 0, 1, 0, 0); c.clearRect(0, 0, 96, 96); c.fillStyle = R20.mix(f.K.tone, S.night ? '#101C19' : '#ffffff', .62); c.fillRect(0, 0, 96, 96); f.shadow = false; f.draw(c, 48, 48 - f.K.face * z * .82, z * .82, 1); }
  return { sync, b };
};
