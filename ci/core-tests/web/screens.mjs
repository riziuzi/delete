// Home, the alarm days, Settings, and every page in every state that the phone can be in.
import { group, study, night, nap, same, yes, at, hm, sleep } from './kit.mjs';

const PLAN = () => [study('Maths', '09:00', '10:00'), study('Polity', '10:00', '11:00'), study('History', '14:00', '15:00'), night('22:00', '06:00')];
const st = h => JSON.parse(h.r.state);

// ---------------------------------------------------------------- every page in every state
{
  const { test } = group('All pages');
  const PAGES = ['home', 'schedule', 'stories', 'analytics', 'coach', 'settings', 'tests', 'videos', 'mornings', 'house', 'pricing', 'hello/hi', 'hello/try', 'hello/wake', 'hello/study', 'hello/night'];
  const STATES = [
    ['a', 'on a new phone with an empty plan', '08:00', [], async () => {}],
    ['b', 'on a normal day', '12:00', PLAN(), async () => {}],
    ['c', 'while a block runs', '08:55', PLAN(), h => h.pass(20)],
    ['d', 'while a block is paused', '08:55', PLAN(), async h => { await h.pass(20); await h.act('pause', {}); }],
    ['e', 'while a check-in waits for its answer', '08:55', PLAN(), async h => { await h.pass(35); await h.pass(.2); }],
    ['f', 'after a block that nobody answered', '08:55', PLAN(), async h => { await h.pass(45); }],
    ['g', 'in the first minutes of the night', '21:55', PLAN(), h => h.pass(7)],
    ['h', 'in the middle of the night', '21:55', PLAN(), h => h.pass(300)],
    ['i', 'while the alarm rings', '21:55', PLAN(), async h => { await h.pass(485); await h.pass(.5); }],
    ['j', 'with the day changed for today only', '08:00', PLAN(), async h => { await h.act('edit', { on: 1 }); await h.act('time', { id: 'history', a: 960, b: 1020 }); await h.act('edit', { on: 0, only: 'today' }); }],
    ['k', 'with the app switched off by the widget', '08:00', PLAN(), h => h.act('rest', { on: 0 })],
  ];
  for (const [k, what, time, plan, set] of STATES) test(`O-01${k}`, `All pages open without an error ${what}`, async h => { await h.start(time, plan, { page: 'home' }); await set(h); for (const p of PAGES) { await h.goTo(...p.split('/')); await h.tick(); yes(!h.errors.length, `${p}: ${h.errors[0]}`); same(p.split('/')[0], await h.js(() => APP.cur)); } });
}

// ---------------------------------------------------------------- Home
{
  const { test, ask } = group('Home');
  test('H-01', 'The big button starts a free block with the length that stands there; minutes typed by hand count from 1 to 720, and anything else is refused in words', async h => { for (const [w, ok] of [['1', 1], ['45', 1], ['180', 1], ['0', 0], ['999', 0], ['', 0], ['abc', 0], ['12a', 0]]) { await h.start('12:00', [night('22:00', '06:00')], { page: 'home' }); await h.press('[data-n]'); await sleep(350); await h.press('[data-typ]'); await sleep(150); await h.pg.fill('.bw input', w); await h.pg.click('.bw .ok'); await sleep(250); const said = await h.js(() => document.querySelector('.bw p')?.textContent || ''); same(ok ? '' : 'Write a number from 1 to 720', said, `"${w}":`); const min = await h.js(() => APP.S.home.D.H.min); if (ok) { same(+w, min, `"${w}" on the page:`); await h.js(() => APP.S.home.sheet()); await sleep(350); await h.press('[data-go]'); await sleep(500); await h.settle(); yes(/^FOCUS/.test(h.r.run), `runs: "${h.r.run}"`); same(+w, st(h).run.min, 'minutes of the block'); } await h.ctx.close(); h.ctx = null; } });
  test('H-02', 'Cancel in the first nine seconds: nothing is left of it', async h => { await h.start('12:00', PLAN(), { page: 'home' }); await h.press('[data-go]'); await sleep(700); await h.press('[data-cancel]'); await sleep(400); await h.settle(); same('', h.r.run); });
  test('H-03', 'Pause and go on', async h => { await h.start('12:00', PLAN(), { page: 'home' }); await h.press('[data-go]'); await h.pg.waitForFunction(() => APP.S.home.D.H.gr <= 0, null, { timeout: 40000 }); await sleep(700); await h.press('[data-pause]'); yes(st(h).run.paused, 'the phone is not paused'); await h.press('[data-back]'); await sleep(200); await h.settle(); yes(!st(h).run.paused, 'the phone is still paused'); });
  test('H-11', 'The time of a block runs and nobody studies: Home shows what is left, until when, and "Continue"; a length set by hand is kept', async h => {
    const see = () => h.js(() => ['[data-sub] span', '[data-n]', '[data-by]', '[data-go]'].map(q => document.querySelector(q).innerText.trim()).join(' | ')), P = [study('Maths', '10:00', '11:00'), study('Polity', '15:00', '16:00'), night('22:00', '06:00')];
    await h.start('10:24', P, { page: 'home' }); await sleep(400); same('Maths | 36 | until 11 am | Continue', await see()); await h.press('[data-go]'); await sleep(500); await h.settle(); same([36, 'maths'], [st(h).run.min, st(h).run.id]);
    await h.start('10:24', P, { page: 'home' }); await sleep(400); await h.press('[data-n]'); await sleep(350); await h.press('[data-typ]'); await sleep(150); await h.pg.fill('.bw input', '45'); await h.pg.click('.bw .ok'); await sleep(300); await h.js(() => APP.S.home.sheet()); await sleep(350); same('Maths | 45 |  | Start now', await see()); await h.press('[data-go]'); await sleep(500); await h.settle(); same(45, st(h).run.min); });
  test('H-12', 'Without the widget Off is a button on Home: everything is off until tomorrow, and On brings it back', async h => {
    await h.start('08:00', PLAN(), { page: 'home' }); await sleep(600); await h.press('[data-power]'); await sleep(700); yes(st(h).rest, 'not off'); same('none', await h.js(() => getComputedStyle(document.querySelector('[data-power]')).display)); await h.press('.aqt'); await sleep(700); yes(!st(h).rest, 'still off'); same('grid', await h.js(() => getComputedStyle(document.querySelector('[data-power]')).display)); });
  test('H-13', 'The widget\'s time of the next block opens Home with this block ready', async h => { await h.start('08:00', [study('Maths', '10:00', '11:30'), night('22:00', '06:00')], { page: 'settings' }); await h.goTo('home', 'next'); await sleep(400); same('Maths 90 ready', await h.js(() => { const H = APP.S.home.D.H; return `${document.querySelector('[data-sub] span').innerText} ${H.min} ${H.mode}`; })); });
  test('K-02', 'Habit Analytics: names that count together are shown with their minutes, and two touches separate or join them', async h => {
    await h.start('08:59', [study('Maths', '09:00', '10:00'), study('Math', '10:10', '10:40'), study('Essay', '11:00', '11:30'), night('22:00', '06:00')]); for (let i = 0; i < 160; i++) { await h.pass(1); if (st(h).run && st(h).run.ask) await h.tell('tap', {}); } await h.goTo('analytics');
    const rows = () => h.js(() => [...document.querySelectorAll('.an [data-nm]')].map(e => e.innerText.replace(/\s+/g, ' ').trim())); const a = await rows(); same(2, a.length, a.join(', ')); yes(/^Maths/.test(a[0]), a[0]);
    await h.press('.an [data-nm="0"]'); yes(/Counted together/.test(await h.text('.an [data-names]')), 'nothing says what counts in it'); await h.press('[data-apart="Math"]'); await sleep(500); same(3, (await rows()).length, 'after Separate:'); await h.press('[data-join="Math"]'); await sleep(500); same(2, (await rows()).length, 'after joining:'); });
  test('H-10', 'Pause, the cross, and once more: the block is stopped by hand', async h => { await h.start('12:00', PLAN(), { page: 'home' }); await h.press('[data-go]'); await h.pg.waitForFunction(() => APP.S.home.D.H.gr <= 0, null, { timeout: 40000 }); await sleep(700); await h.press('[data-pause]'); await h.press('[data-stop]'); if (h.r.run) { await sleep(300); await h.press('[data-stop]'); } await sleep(400); await h.settle(); same('', h.r.run); });
  test('H-04', 'A block of one minute, added 3 minutes ahead on a phone where a block already ran: Home hangs its lantern at once, and shows it running at its time', async h => { await h.start('15:00', [study('Polity', '15:01', '15:02'), night('22:00', '06:00')], { page: 'home' }); await h.pass(1); await h.pass(.2); await h.act('cancel', {}); await h.pass(18.8); await h.act('edit', { on: 1 }); await h.act('add', { a: 923, b: 924, tag: 'Maths' }); await h.act('edit', { on: 0, only: 'every' }); await h.settle(); await sleep(400); same('1 open', await h.js(() => { const H = APP.S.home.D.H, l = H.bl.filter(b => b.n === 'Maths'); return `${l.length} ${l[0] && !H.done[l[0].id] && !H.skip[l[0].id] ? 'open' : 'closed'}`; }), 'lantern:'); await h.pass(3.1); await sleep(700); same('focus Maths', await h.js(() => { const H = APP.S.home.D.H; return `${H.mode} ${(H.bl.find(b => b.id === H.sub) || H.free || {}).n}`; })); });
  test('H-05', 'A block begins while Schedule is open: Home comes to the front (their rule: only at its beginning)', async h => { await h.start('08:55', PLAN()); await h.pass(6); await sleep(400); same('home', await h.js(() => APP.cur)); await h.goTo('settings'); await h.pass(1); same('settings', await h.js(() => APP.cur), 'later in the block'); });
  test('H-06', 'A check-in waits: Home has the button that opens it again', async h => { await h.start('08:55', PLAN(), { page: 'home' }); await h.pass(35); await h.pass(.2); await sleep(500); await h.press('[data-ans]'); yes(h.acts.some(a => a[0] === 'answer')); });
  test('H-07', 'After a block its result is shown, and it does not come back once it is closed', async h => { await h.start('08:55', [study('Maths', '09:00', '09:30'), night('22:00', '06:00')], { page: 'home' }); await h.pass(35.2); await h.tell('say', { w: 'maths' }); await sleep(900); yes(st(h).result, 'the phone has no result'); await h.act('dismiss', { id: st(h).result.id }); await h.open('home'); yes(!st(h).result, 'it came back'); });
  test('H-08', 'The moon, then the big button: the night begins with the time that stands there', async h => { await h.start('21:30', PLAN(), { page: 'home' }); await h.press('[data-sleep]'); await sleep(700); await h.press('[data-go]'); await sleep(700); await h.settle(); yes(/^SLEEP/.test(h.r.run), `runs: "${h.r.run}"`); same('06:00', h.r.alarm); });
  test('H-09', 'Bedtime comes while Bamboo is open on Home: the night begins and its page covers the screen (the soft sound: L-87)', async h => { await h.start('21:58', PLAN(), { page: 'home' }); await h.pass(3); await sleep(800); yes(/SLEEP/.test(h.r.run), 'no night runs'); });
}

// ---------------------------------------------------------------- the first minutes
{
  const { test } = group('First minutes');
  const key = h => h.js(() => APP.cur === 'hello' ? ['hi', 'try', 'wake', 'study', 'night'][APP.S.hello.D.H.i] : APP.cur), times = h => h.js(() => { const H = APP.S.hello.D.H; return [H.wake, H.st, H.bed]; });
  const to = async (h, k) => { await h.goTo('hello', k); await sleep(900); }, next = async h => { await h.press('[data-o] [data-n="0"]'); await sleep(500); }, NEW = ['10:00', [], { first: 1, width: 390, height: 844 }];
  const where = h => h.js(() => { const S = APP.S.hello, r = S.ui.getBoundingClientRect(), q = S.ui.querySelector('[data-time]').getBoundingClientRect(); return [(q.x + q.width / 2 - r.x) / S.k, (q.y + q.height / 2 - r.y) / S.k]; });
  const pull = async (h, dx, before) => { const [x, y] = await where(h), dy = (await key(h)) === 'study' ? 32 : 60; await h.drag(x, y + dy, 0, { dx, hold: 60, before }); };
  const type = async (h, t, pm) => { await h.press('[data-time]'); await h.pg.fill('.bw input', t); if ((await h.js(() => document.querySelector('.bw .ap').innerText.trim())) !== pm) await h.press('.bw .ap'); await h.press('.bw .ok'); await sleep(250); return h.js(() => { const b = document.querySelector('.bw p'); return b ? b.innerText.trim() : ''; }); };
  test('O-12', 'Sun, lantern and moon: pulled with the finger and typed to the minute, also past midnight; study never lies inside sleep, and what is impossible is refused in words', async h => {
    await h.start(...NEW); await to(h, 'wake'); same([390, 1140, 1380], await times(h)); await pull(h, 60); let t = await times(h); yes(t[0] > 560 && t[0] <= 720 && t[0] % 5 === 0, 'sun: ' + t); same('', await type(h, '6:37', 'am')); same(397, (await times(h))[0]);
    yes(/Between/.test(await type(h, '2', 'pm')), 'a wake-up at 2 pm is taken'); await h.js(() => APP.phoneBack()); same('wake', await key(h), 'Back closes the field first');
    await to(h, 'study'); await pull(h, -60); t = await times(h); yes(t[1] < 1140 && t[1] >= t[0], 'lantern: ' + t); same('', await type(h, '11:30', 'pm')); t = await times(h); yes(t[2] >= t[1] + 60, 'sleep lies over the study: ' + t);
    await to(h, 'night'); yes(/You study until/.test(await type(h, '11', 'pm')), 'bedtime in the middle of the study'); await h.js(() => APP.phoneBack()); await to(h, 'study'); await type(h, '7', 'pm'); await to(h, 'night'); await type(h, '11', 'pm');
    // held at the edge the line slides on, past midnight
    await pull(h, 60, () => sleep(1500)); t = await times(h); yes(t[2] > 1440 && t[2] <= t[0] + 1380, 'moon: ' + t); const [x] = await where(h); yes(x > 55 && x < 345, 'too near to the edge, where Back begins: ' + x);
  });
  test('O-19', 'The whole way: six screens, an exam, no push-ups, Home with both lanterns; the plan is the one that stood there', async h => {
    await h.start(...NEW); same('hi', await key(h)); await next(h); same('try', await key(h)); await h.press('[data-n="1"]'); await h.pg.waitForFunction(() => APP.S.hello.D.H.ph === 3, null, { timeout: 30000 }); await sleep(1100); yes(h.acts.some(a => a[0] === 'open' && a[1].w === 'checkin'), 'the check-in does not open'); await h.js(() => BB.shown()); await sleep(2600); same('wake', await key(h));
    await h.press('[data-n="1"]'); await next(h); if ((await key(h)) === 'wake') { yes(h.acts.some(a => a[1].w === 'notes1'), 'nothing was asked'); await h.js(() => BB.shown()); await sleep(600); }
    same('study', await key(h)); await next(h); await h.press('.ob-s [data-v="1"]'); await sleep(600); same('night', await key(h)); same([], h.r.plan, 'planned too early'); await next(h); await h.pg.waitForFunction(() => APP.cur === 'home', null, { timeout: 8000 }); await h.settle();
    same(['NEET 1140 60', ' 1380 450'], h.r.plan.map(p => `${p.n} ${p.a} ${p.m}`)); same(0, st(h).push, 'push-ups'); await h.pg.waitForFunction(() => APP.S.home.D.H.story < 0, null, { timeout: 30000 }); same(0, h.errors.length, h.errors.join(' | ')); same(false, await h.js(() => APP.phoneBack()), 'Back leads into the first screens again');
  });
  test('O-20', 'Closed on any screen it goes on at the same one with the same times; Back goes one screen back and loses nothing, and on the first one it leaves the app', async h => {
    await h.start(...NEW); await to(h, 'wake'); await type(h, '7:10', 'am'); await to(h, 'study'); await type(h, '8', 'pm'); for (const k of ['hi', 'try', 'wake', 'study', 'night']) { await to(h, k); await h.tell('kill'); await h.tell('open'); await h.open('home'); await sleep(500); same([k, 430, 1200], [await key(h), ...(await times(h)).slice(0, 2)]); }
    for (const k of ['study', 'wake', 'try', 'hi']) { yes(await h.js(() => APP.phoneBack())); await sleep(300); same(k, await key(h)); } same(false, await h.js(() => APP.phoneBack())); same([430, 1200], (await times(h)).slice(0, 2)); same('hello', await h.js(() => APP.cur));
  });
  test('O-21', 'Moved during the ten seconds: it counts again and says so; held in the hand it counts on', async h => {
    await h.start(...NEW); await to(h, 'try'); await sleep(4200); const a = await h.js(() => APP.S.hello.D.H.cnt); yes(a > 1, 'it does not count: ' + a); await h.tap(200, 500); await sleep(200); yes(/I felt that/.test(await h.text('.scr [data-s]')) && await h.js(() => APP.S.hello.D.H.ph) === 0, 'a touch is not felt'); await h.press('[data-n="1"]'); await sleep(700); await h.tap(200, 500); await h.tap(200, 500); same(1, await h.js(() => APP.S.hello.D.H.ph));
  });
  test('O-22', 'After it: nothing is asked at once; Kuro asks on the next visit, the dot goes when the menu was opened, and there are never two lines in one visit', async h => {
    for (const bare of [1, 0]) { await h.start(NEW[0], NEW[1], { ...NEW[2], bare }); await h.js(() => { const H = APP.S.hello.D.H; H.exam = 'NEET'; APP.go('hello', 'night'); }); await sleep(700); await next(h); await h.pg.waitForFunction(() => APP.cur === 'home' && APP.S.home.D.H.story < 0, null, { timeout: 30000 }); await sleep(3200);
    const card = () => h.js(() => [...document.querySelectorAll('.aof')].filter(e => e.style.transform === 'none').map(e => e.querySelector('h3').innerText).join()); same('', await card(), 'asked on the last screen'); same(bare ? 'kuro' : '', st(h).first.card); const c = st(h).first.card, n = h.acts.filter(a => a[0] === 'met' && a[1].k === 'pencil').length, visit = () => h.js(() => { MEET.seen = 0; BB.shown(); });
    await visit(); await sleep(3600); same(c ? 'Block other apps while you study?' : '', await card()); if (c) { await h.press('.aof [data-no]'); await sleep(300); same('', st(h).first.card); }
    await h.goTo('schedule'); await sleep(1500); same(c ? '' : 'The pencil changes your day.', await h.js(() => { const b = APP.S.schedule.bubble; return b && b.classList.contains('on') ? b.innerText : ''; })); await visit(); if (c) { await h.pg.waitForFunction(() => { const b = APP.S.schedule.bubble; return b && b.classList.contains('on') && /pencil/.test(b.innerText); }, null, { timeout: 5000 }); }
    await h.goTo('home'); await h.js(() => APP.menu()); await sleep(500); await h.settle(); yes(st(h).first.said.includes('menu') && st(h).first.said.includes('pencil'), JSON.stringify(st(h).first.said)); await visit(); await h.goTo('schedule'); await sleep(1600); same(n + 1, h.acts.filter(a => a[0] === 'met' && a[1].k === 'pencil').length, 'said again'); }
  });
  test('O-23', 'After the first finished study: Yuzu comes in the first break and says who it is, and on a later visit Pan shows where everything else is; the widget is offered only after that', async h => {
    await h.start(...NEW); await h.act('firstday', { wake: 390, study: 1140, min: 60, bed: 1380, exam: 'NEET', push: 5 }); await h.open('home'); await sleep(600); await h.act('set', { k: 'loop', v: 1 }); same(1, +st(h).loop.on); await h.act('start', { id: '', min: 1 }); const said = () => h.js(() => { const b = APP.S.home.bubble; return b && b.classList.contains('on') ? b.innerText : ''; }), heard = async (re, ms) => { const end = Date.now() + ms; while (Date.now() < end) { if (re.test(await said())) return true; await sleep(250); } return false; };
    for (let i = 0; i < 12 && !st(h).first.fin; i++) { await h.pass(.25); if (st(h).run && st(h).run.ask) await h.tell('say', { w: 'biology' }); } yes(st(h).first.fin, 'no finished study: ' + JSON.stringify(st(h).run)); yes(await heard(/I am Yuzu/, 20000), 'no Yuzu: ' + JSON.stringify([st(h).loop, await h.js(() => [APP.S.home.D.H.mode, MEET.used, !!BB.s.run, !!BB.s.result])]));
    await h.act('loopstop', {}); await sleep(300); await h.js(() => { MEET.seen = 0; BB.shown(); }); yes(await heard(/Everything else is here/, 20000), 'Pan says nothing: ' + JSON.stringify(st(h).first)); same([], h.errors);
  });
}

// ---------------------------------------------------------------- alarm days
{
  const { test } = group('Alarm days');
  const days = async h => { await h.goTo('settings'); await h.js(() => NIGHTS.open(APP.S.settings.ui, () => {})); await sleep(700); };
  test('D-01', 'No alarm tomorrow: one touch and Save, and the phone has it', async h => { await h.start('12:00', PLAN(), { page: 'home' }); await days(h); await h.press('[data-q="1"]'); await h.press('[data-save]'); await sleep(300); await h.settle(); same(['2026-12-29'], st(h).alarm.off); });
  test('D-02', 'Off until I am back, and on again', async h => { await h.start('12:00', PLAN(), { page: 'home' }); await days(h); await h.press('[data-q="o"]'); await h.press('[data-save]'); await sleep(300); await h.settle(); same(1, +st(h).alarm.open); await sleep(3500); await days(h); await h.press('[data-q="o"]'); await h.press('[data-save]'); await sleep(300); await h.settle(); same(0, +st(h).alarm.open); same([], st(h).alarm.off); });
  test('D-03', 'Never on Sundays', async h => { await h.start('12:00', PLAN(), { page: 'home' }); await days(h); await h.press('[data-w="7"]').catch(() => h.press('[data-w="0"]')); await h.press('[data-save]'); await sleep(300); await h.settle(); same([7], st(h).alarm.week); });
}

// ---------------------------------------------------------------- Settings
{
  const { test, ask } = group('Settings page');
  const open = async (h, k) => { await h.goTo('settings'); await h.js(k => { const r = document.querySelector(`.se [data-r="${k}"]`); if (!r) return; const p = r.closest('[data-c]'), box = r.closest('.bx') && r.closest('.rw'); if (p && !p.classList.contains('on')) p.querySelector('[data-p]').click(); if (box && !box.classList.contains('on')) box.querySelector('.ln').click(); }, k); await sleep(650); };
  const SW = ['photo', 'readtext', 'game', 'voicecheck', 'aloud', 'cam', 'loop', 'block', 'dnd', 'blocksleep', 'offalarm', 'sfx', 'pan', 'nplan', 'nend', 'nback', 'nday', 'nworld', 'nboth'];
  for (const [i, part] of [SW.slice(0, 7), SW.slice(7, 13), SW.slice(13)].entries()) test(`E-01${'abc'[i]}`, `Each switch does what it shows, off and on again: ${part.join(', ')}`, async h => { await h.start('12:00', PLAN(), { page: 'home' }); for (const k of part) { await open(h, k); const was = +!!st(h).set[k]; await h.press(`.se [data-r="${k}"]`); same(1 - was, +!!st(h).set[k], k); await sleep(250); await h.press(`.se [data-r="${k}"]`); same(was, +!!st(h).set[k], `${k}, back`); } });
  test('E-02', 'Push-ups: up and down one by one, and the phone has the number', async h => { await h.start('12:00', PLAN(), { page: 'home' }); await open(h, 'push'); const n = st(h).set.push; await h.press('.se [data-pu="1"]'); await h.press('.se [data-pu="1"]'); await sleep(700); await h.settle(); same(n + 2, st(h).set.push); await h.press('.se [data-pu="-1"]'); await sleep(700); await h.settle(); same(n + 1, st(h).set.push); });
  test('E-03', 'Bedtime and wake-up time in Settings change the night of the plan', async h => { await h.start('12:00', PLAN(), { page: 'home' }); await open(h, 'wake'); await h.press('.se [data-r="wake"]'); await sleep(500); await h.press('.se [data-k="wake"][data-d="1"]'); await sleep(300); await h.settle(); same('22:00-06:15', h.plan().match(/night=(\S+)/)[1]); });
  test('E-04', 'The pre-alarm music is chosen and switched off', async h => { await h.start('12:00', PLAN(), { page: 'home' }); await open(h, 'softset'); await h.press('.se [data-r="softset"]'); await sleep(500); await h.press('.se [data-k="softset"][data-v="OCEAN"]'); same('OCEAN', st(h).set.softset); await sleep(300); await h.press('.se [data-k="softset"][data-v="off"]'); same('off', st(h).set.softset); });
}
