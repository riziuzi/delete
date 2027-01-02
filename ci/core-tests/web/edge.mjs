// Nothing leaves the glass: words and buttons are measured on small and large phones, with short and with very long subject names.
// The phone's own pages (check-in, alarm, sleep) are measured in bamboo/src/test/java/com/riziuzi/bamboo/ui/EdgeTest.kt.
import fs from 'node:fs';
import path from 'node:path';
import { group, study, night, same, yes, sleep, ROOT } from './kit.mjs';

// A subject may have 40 letters.
const NAMES = ['Bio', 'English speech', 'Environment and ecology revision, part 12', 'Environmentandecologyrevisionwithoutspac'], WIDTHS = [[320, 568], [360, 760], [390, 844], [412, 915]];
const st = h => JSON.parse(h.r.state), day = n => [study(n, '09:00', '10:00', { id: 'one' }), study(n + ' 2', '11:00', '12:00', { id: 'two' }), study('Polity', '14:00', '15:00'), night('22:00', '06:00')];

/** Every word that can be seen and crosses the left or the right edge. What ends with … or can be pushed sideways is left out. */
const LOOK = () => {
  const W = innerWidth, out = [], w = document.createTreeWalker(document.querySelector('#app'), NodeFilter.SHOW_TEXT);
  while (w.nextNode()) {
    const n = w.currentNode, t = n.textContent.trim(); if (!t || /^(STYLE|SCRIPT)$/.test(n.parentElement.tagName)) continue;
    let op = 1, skip = 0; for (let p = n.parentElement; p; p = p.parentElement) { const c = getComputedStyle(p); op *= +c.opacity; if (c.display === 'none' || c.visibility === 'hidden' || c.textOverflow === 'ellipsis' || (p.scrollWidth > p.clientWidth + 2 && /auto|scroll/.test(c.overflowX)) || (p.tagName === 'S' && p.closest('.wh'))) skip = 1; }
    if (skip || op < .15) continue; const g = document.createRange(); g.selectNodeContents(n);
    for (const r of g.getClientRects()) if (r.width > 2 && r.bottom > 2 && r.top < innerHeight - 2 && ((r.left < -1 && r.right > 4) || (r.right > W + 1 && r.left < W - 4))) { out.push(`"${t.slice(0, 50)}" from ${Math.round(r.left)} to ${Math.round(r.right)} of ${W}`); break; }
  }
  return out;
};
/** The same for words that are painted: everything that fillText writes during [ms]. */
const PAINTED = ms => new Promise(done => {
  const P = CanvasRenderingContext2D.prototype, was = P.fillText, out = new Set();
  P.fillText = function (t, x, y, ...z) { const k = this.canvas.getBoundingClientRect(); const f = /^rgba\(.*[ ,]([\d.]+)\)$/.exec(String(this.fillStyle)); if (this.globalAlpha * (f ? +f[1] : 1) > .15 && k.width > innerWidth * .9 && String(t).trim()) { const m = this.getTransform(), w = this.measureText(t).width, a = this.textAlign, l = x - (a === 'center' ? w / 2 : a === 'right' || a === 'end' ? w : 0), q = k.width / this.canvas.width, L = k.left + (l * m.a + y * m.c + m.e) * q, R = k.left + ((l + w) * m.a + y * m.c + m.e) * q; if (!m.b && !m.c && ((L < -1 && R > 4) || (R > innerWidth + 1 && L < innerWidth - 4))) out.add(`"${String(t).slice(0, 50)}" from ${Math.round(L)} to ${Math.round(R)} of ${innerWidth}`); window.__painted = (window.__painted || new Set()).add(String(t)); } return was.call(this, t, x, y, ...z); };
  setTimeout(() => { P.fillText = was; done([...out]); }, ms);
});

{
  const { test } = group('Edge of the glass');
  // The questions as the app writes them (Evening.kt), and the messages of Home.
  const src = fs.readFileSync(path.join(ROOT, 'bamboo/src/main/java/com/riziuzi/bamboo/focus/Evening.kt'), 'utf8'), body = src.slice(src.indexOf('fun question(')).split('\n').slice(0, 14).filter(l => /-> "/.test(l)).map(l => l.slice(l.indexOf('-> "') + 4, l.lastIndexOf('"')));
  const fill = (t, n) => { let o = '', i = 0; while (i < t.length) { if (t.startsWith('${', i)) { let d = 0, j = i + 1; do { if (t[j] === '{') d++; if (t[j] === '}') d--; j++; } while (d); const e = t.slice(i, j); o += /Math/.test(e) ? '118' : /^\$\{at\(/.test(e) ? '12:34 pm' : '10:30'; i = j; } else if (t.startsWith('$name', i)) { o += n; i += 5; } else o += t[i++]; } return o; };
  const B = '<button style="width:36px;height:32px;border-radius:12px">y</button>', U = '<button style="height:32px;padding:0 13px;border-radius:12px;font-size:15px;font-weight:800">Undo</button>';
  const words = n => [...body.map(t => `${fill(t, n)} ${B}${B}`), `12:30 pm, ${n}. Was it completed? ${B}${B}`, `${n} removed for today ${U}`, `${n} added again`, `${n} started at 10:30 am, as planned`, `${n}, 10:30 am. Also in Schedule.`, 'Counted with half the coins', 'Unlocked with your first completed block', 'Not enough free time here'];

  test('Z-01', 'The messages and the five questions at the top of Home stay inside the glass, whole, with both buttons, on every width and with every name', async h => {
    same(5, body.length, 'questions found in Evening.kt'); const bad = [];
    for (const [width, height] of WIDTHS) {
      await h.start('12:00', day('Bio'), { page: 'home', width, height }); await sleep(600);
      for (const n of NAMES) bad.push(...(await h.js(async l => { const out = []; for (const t of l) { const e = document.querySelector('[data-toast]'); e.style.transition = 'none'; APP.S.home.toast(t); const g = document.createRange(); g.selectNodeContents(e); const r = e.getBoundingClientRect(), z = [...g.getClientRects(), r], b = [...e.querySelectorAll('button')]; const L = Math.min(...z.map(q => q.left)), R = Math.max(...z.map(q => q.right)); if (L < 6 || R > innerWidth - 6 || r.top < 0 || r.height > innerWidth * .4 || b.some(q => q.offsetWidth < 36 || q.offsetHeight < 32)) out.push(`${innerWidth}: "${e.innerText.slice(0, 60)}" ${Math.round(L)} to ${Math.round(R)}, ${Math.round(r.height)} high`); } return out; }, words(n))));
    }
    same([], bad);
  });
  for (const [k, [width, height]] of WIDTHS.entries()) test(`Z-02${'abcd'[k]}`, `A tap on a lantern, ${width} wide: its name stays inside the glass, also for the first and the last block of the day`, async h => {
    for (const n of NAMES) {
      await h.start('12:00', [study(n, '06:15', '06:45', { id: 'early' }), study(n + 'x', '20:30', '21:30', { id: 'late' }), night('22:00', '06:00')], { page: 'home', width, height }); await sleep(300);
      for (const id of ['early', 'late']) { await h.js(id => { const H = APP.S.home.D.H; H.tag = { t: 0, id: H.bl.find(b => b.id === id) ? id : H.bl[0].id }; window.__painted = new Set(); }, id); same([], await h.js(PAINTED, 700), `${width}, ${n}, ${id}:`); yes(await h.js(s => [...window.__painted].some(t => t.startsWith(s)), n.slice(0, 3)), `the name of ${id} was not painted: ${await h.js(() => [...window.__painted].join(' | '))}`); }
    }
  });
  for (const [k, [width, height]] of WIDTHS.entries()) test(`Z-03${'abcd'[k]}`, `Every page with very long subject names, ${width} wide: no word leaves the glass`, async h => {
    const bad = [];
    for (const n of NAMES.slice(2)) {
      await h.start('08:55', day(n), { page: 'home', width, height }); await h.pass(50); await sleep(400);
      for (const p of ['home', 'schedule', 'stories', 'analytics', 'coach', 'settings', 'videos', 'mornings', 'house', 'help']) {
        await h.goTo(p); await sleep(350);
        for (let i = 0; i < 4; i++) { for (const x of await h.js(LOOK)) bad.push(`${p}: ${x}`); if (!await h.js(() => { let m = 0; document.querySelectorAll('#app *').forEach(e => { if (e.offsetParent && e.scrollHeight > e.clientHeight + 60 && /auto|scroll/.test(getComputedStyle(e).overflowY)) { const a = e.scrollTop; e.scrollTop += e.clientHeight * .8; if (e.scrollTop !== a) m = 1; } }); return m; })) break; await sleep(160); }
      }
      await h.goTo('home'); await h.js(() => APP.menu()); await sleep(600); for (const x of await h.js(LOOK)) bad.push(`menu: ${x}`);
    }
    same([], [...new Set(bad)]);
  });
}

{
  const { test } = group('Test buttons');
  const PAGES = ['home', 'world', 'stories', 'coach', 'videos', 'mornings'], seen = h => h.js(() => [...document.querySelectorAll('.tst')].filter(e => getComputedStyle(e).display !== 'none' && e.getBoundingClientRect().width).length);
  const count = async h => { const o = []; for (const p of PAGES) { await h.goTo(p); await sleep(200); o.push(await h.js(() => [...APP.S[APP.cur].ui.querySelectorAll('.tst')].filter(e => getComputedStyle(e).display !== 'none').length)); } return o; };
  const inMenu = async h => { await h.goTo('home'); await h.js(() => APP.menu()); await sleep(500); const r = await h.js(() => [...document.querySelectorAll('[data-p] [data-to="tests"]')].length); await h.js(() => APP.phoneBack()); await sleep(450); return r; };
  test('Z-11', 'From the start no page has a Test button and the menu has no row Test; the Test page opens from Settings with its recorded values, and the switch there shows the buttons again', async h => {
    await h.start('12:00', day('Maths'), { page: 'home', width: 390, height: 844 }); same([0, 0, 0, 0, 0, 0], await count(h), 'buttons at the start'); same(0, await inMenu(h), 'rows at the start'); yes(st(h).trial, 'the Test page has no values');
    await h.goTo('settings'); await h.press('[data-r="test"]'); await sleep(500); await h.press('[data-ts=">tests"]'); await sleep(500); same('tests', await h.js(() => APP.cur)); yes(/Run from start to end/.test(await h.js(() => APP.S.tests.ui.innerText)), 'the page is empty');
    await h.goTo('settings'); await h.js(() => { const r = document.querySelector('[data-r="tests"]'); r.scrollIntoView({ block: 'center' }); }); await h.press('[data-r="tests"]'); await sleep(500); await h.settle(); same([1, 1, 1, 1, 1, 1], await count(h), 'after switching on'); same(1, await inMenu(h));
    await h.act('set', { k: 'tests', v: 0 }); same([0, 0, 0, 0, 0, 0], await count(h), 'after switching off'); same(0, await seen(h));
  });
  test('Z-12', 'The build for the Play Store has no Test: no button, no row, no part in Settings, and its page cannot be opened', async h => {
    await h.start('12:00', day('Maths'), { page: 'home', width: 390, height: 844 }); const real = h.push; h.push = function (x) { const s = JSON.parse(x); s.store = 1; s.set.tests = 1; delete s.trial; return real.call(this, JSON.stringify(s)); };
    try {
      await h.push(h.r.state); await sleep(150); same([0, 0, 0, 0, 0, 0], await count(h)); same(0, await inMenu(h)); await h.goTo('settings'); await sleep(200); same(0, await h.js(() => document.querySelectorAll('[data-w="test"], [data-ts], [data-r="tests"]').length)); yes(!/\btest\b/i.test(await h.js(() => APP.S.settings.ui.innerText)), 'the word stands in Settings');
    for (const s of ['alarm', 'coach-kuro', undefined]) { await h.js(s => APP.open('tests', s), s); await sleep(400); same('home', await h.js(() => APP.cur)); } same([], h.errors);
    } finally { h.push = real; }
  });
}

{
  const { test } = group('Kuro’s minute counter');
  test('Z-21', 'One name on every way to it, and its page names the five apps before and after it is switched on', async h => {
    await h.start('12:00', day('Maths'), { page: 'settings', width: 390, height: 844 }); const name = 'Kuro’s minute counter', all = t => ['Instagram', 'YouTube', 'TikTok', 'Facebook', 'Snapchat'].filter(a => !t.includes(a));
    same(name, await h.js(() => document.querySelector('[data-r="vids"] .nm').textContent)); await h.goTo('coach', 'kuro'); yes((await h.js(() => APP.S.coach.ui.innerText)).includes(name), 'Kuro as a coach'); await h.goTo('videos'); same(name, await h.js(() => document.querySelector('.kp0 h2').textContent));
    const say = () => h.js(() => document.querySelector('.kp0 .cds').innerText); same([], all(await say()), 'missing while it is off:'); await h.act('videos', { on: 1 }); const s = st(h); Object.assign(s.videos, { on: 1, over: 1, usage: 1, minutes: 1, count: 0, watch: 1, app: 'Instagram', min: 12 }); await h.push(JSON.stringify(s)); await sleep(300);
    same([], all(await say()), 'missing while it is on:'); same('12 min', await h.js(() => document.querySelector('.kp0 .big').textContent)); same('in video apps today', await h.js(() => document.querySelector('.kp0 .sub').textContent)); same([], await h.js(LOOK));
    const z = st(h), big = () => h.js(() => document.querySelector('.bkw .big').textContent); z.videos.stop = ''; await h.push(JSON.stringify(z)); await h.goTo('videos', 'back'); await sleep(300); same('', await big(), 'a number that nobody counted:'); z.videos.stop = '16 min'; await h.push(JSON.stringify(z)); await sleep(300); same('16 min', await h.js(() => document.querySelector('.bkw .big').textContent)); same([], await h.js(LOOK));
  });
}

{
  const pro = group('A code for Bamboo Pro'), test = (id, name, run) => pro.test(id, name, async h => { try { await run(h); } finally { delete h.push; delete h.act; } }); // the next case gets the plain phone again
  // The phone of these tests cannot sell and knows no code, so its answer is written over: code 0 none, 1 can be typed, 2 opened Pro. real: the app came from the Play Store.
  const phone = async (h, code, { real = 1, paid = 0, page = 'house', width = 390, height = 844 } = {}) => {
    const now = { code, paid }; await h.start('12:00', day('Maths'), { page: 'home', width, height }); const send = h.push, act = h.act;
    h.push = function (x) { const s = JSON.parse(x); s.pro = !!now.paid || now.code === 2; s.pay = { real, st: '', plan: 'yearly', code: now.code === 2 && now.paid ? 1 : now.code }; return send.call(this, JSON.stringify(s)); };
    h.act = function (n, a) { if (n === 'forgetcode') now.code = 1; return act.call(this, n, a); };
    await h.pg.exposeFunction('__code', () => { now.code = 2; }); await h.js(() => { window.Droid.code = t => { const ok = t.replace(/[^a-z0-9]/gi, '').toUpperCase() === 'TESTCODE23'; if (ok) window.__code(); return ok ? 1 : 0; }; });
    await h.push(h.r.state); await sleep(150); await h.goTo(page); await sleep(400); return now;
  };
  const field = h => h.js(() => { const e = APP.S.house.ui.querySelector('[data-code]'); return !!e && getComputedStyle(e).display !== 'none'; }), words = h => h.js(() => APP.S[APP.cur].ui.innerText), type = async (h, t) => { await h.js(t => { const i = document.querySelector('.bw input'); i.value = t; document.querySelector('.bw .ok').click(); }, t); await sleep(400); };
  const open = h => h.js(() => !!BB.s.pro);

  test('Z-31', 'A build without the secret file, such as the one on GitHub, shows no field for a code', async h => { await phone(h, 0); same(false, await field(h)); await h.goTo('pricing'); yes(!/code/i.test(await words(h))); same([], h.errors); });
  test('Z-32', 'A wrong code opens nothing and says so; the right one lights all seven windows at once, and the page offers no second code', async h => {
    await phone(h, 1); same(true, await field(h)); await h.js(() => APP.S.house.ui.querySelector('[data-code]').click()); await sleep(300);
    for (const t of ['', 'WRONG-CODE-99']) { await type(h, t); same('This code is not valid', await h.js(() => document.querySelector('.bw p').textContent)); same(false, await open(h)); }
    await type(h, 'test-code-23'); same(0, await h.js(() => document.querySelectorAll('.bw').length)); same(true, await open(h)); same('all', await h.js(() => APP.S.house.D.H.mode)); yes(/All coaches unlocked/.test(await words(h)), await words(h)); same(false, await field(h));
    await h.push(h.r.state); await sleep(200); same(true, await open(h), 'after the next news from the phone'); same([], h.errors);
  });
  test('Z-33', 'With a code the further numbers are open, Settings says Active, and My plan names the code and no price; locking it brings the free plan and the field back', async h => {
    const now = await phone(h, 2); await h.goTo('settings'); await sleep(200); const row = await h.js(() => document.querySelector('[data-r="pro"]').textContent); yes(/Active/.test(row), `Settings says: ${row}, pro ${await open(h)}`);
    await h.goTo('coach/kon'); await sleep(300); yes(!/Open with Pro/.test(await words(h)), 'the coach is locked'); await h.js(() => APP.open('pay', 'mine')); await sleep(500); let w = await words(h);
    yes(/Opened with a code/.test(w), w); yes(!/₹|Cancel Pro|Change plan|Renews/.test(w), w); await h.js(() => APP.S.pay.ui.querySelector('[data-no]').click()); await sleep(600);
    same('house', await h.js(() => APP.cur)); same(1, now.code); same(false, await open(h)); same(true, await field(h)); same([], h.errors);
  });
  test('Z-34', 'Who has paid sees the own plan and price, with or without a code on this phone', async h => { for (const c of [1, 2]) { await phone(h, c, { paid: 1, page: 'pay' }); await h.js(() => APP.open('pay', 'mine')); await sleep(400); const w = await words(h); yes(/Yearly plan/.test(w) && /Cancel Pro/.test(w) && !/code/i.test(w), w); } });
  for (const [k, [width, height]] of WIDTHS.entries()) test(`Z-35${'abcd'[k]}`, `The field for a code and My plan with a code, ${width} wide: no word leaves the glass, and the small window is whole`, async h => {
    const bad = [], WIDE = 'MWQ4A-WM8GD-HNW6M-QGM9W'; await phone(h, 1, { width, height }); bad.push(...await h.js(LOOK)); await h.js(() => APP.S.house.ui.querySelector('[data-code]').click()); await sleep(350); await type(h, WIDE); bad.push(...await h.js(LOOK)); same(true, await h.js(() => { const i = document.querySelector('.bw input'); return i.scrollWidth <= i.clientWidth; }), 'the whole code can be read');
    const r = await h.js(() => { const q = document.querySelector('.bw').getBoundingClientRect(); return [q.left >= 0, q.right <= innerWidth, q.bottom <= innerHeight * .55]; }); same([true, true, true], r, 'the window'); await type(h, 'TESTCODE23'); bad.push(...await h.js(LOOK)); await h.js(() => APP.open('pay', 'mine')); await sleep(500); bad.push(...await h.js(LOOK)); same([], bad);
  });
}

{
  const { test } = group('What the island shows');
  test('Z-41', 'Nobody on the island holds or sells alcohol or tobacco, and no sentence of the app names it', async h => {
    const J = path.join(ROOT, 'bamboo/src/main/assets/web'), WORD = /\b(beers?|wines?|whisk(e)?y|vodka|rum|liquor|alcohol\w*|drunk\w*|taverns?|pubs?|brewer\w*|champagne|cider|cocktails?|booze|tobacco|cigar\w*|smok(er|ers|ing)|hookah|opium|cannabis)\b/i, bad = [];
    for (const d of ['js', 'book']) for (const f of fs.readdirSync(path.join(J, d))) if (/\.(js|txt)$/.test(f) && f !== 'three.min.js') fs.readFileSync(path.join(J, d, f), 'utf8').split('\n').forEach((l, i) => { const m = WORD.exec(l); if (m) bad.push(`${f}:${i + 1} ${m[0]}`); });
    const t = fs.readFileSync(path.join(ROOT, 'book/thoughts.txt'), 'utf8').split('\n'); t.forEach((l, i) => { const m = WORD.exec(l); if (m) bad.push(`book ${i + 1} ${m[0]}`); }); same([], bad);
    await h.start('12:00', day('Maths'), { page: 'home' }); const it = await h.js(() => Object.fromEntries(Object.entries(GODFOLK.KIND).map(([k, v]) => [k, v.it]))); same(['coco'], it.swim); yes(it.man.includes('mug'));
  });
}
