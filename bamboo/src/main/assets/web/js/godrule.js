// The one equation of the island. Four numbers, one for each thing that carries the land. Every evening each of them moves by
//     change = (1 - 2 x score) x push        score: 0 nothing done, 0.5 half done, 1 done        push: 1, and 1.5 from the third equal day on
// 0 is an ordinary day. Above it stands trouble, up to 16. Below it stands a blessing, down to -4: up to four bad days are carried by it.
// The biggest of the four decides how the island is (trouble), and it also decides which kind of trouble it is.
const RULE = (() => {
  const C = (v, a, b) => Math.max(a, Math.min(b, v)), LOW = -4, TOP = 16;
  const FORCE = [
    { k: 'wake', n: 'Waking up', w: 'Sun', c: '#F2A33A', bad: 'cold' },
    { k: 'study', n: 'Study blocks', w: 'Rain', c: '#3E8FD0', bad: 'dry' },
    { k: 'sleep', n: 'Sleep', w: 'Night', c: '#7E6BD0', bad: 'heat' },
    { k: 'here', n: 'Being here', w: 'Faith', c: '#2F9A74', bad: 'lonely' }];
  // from which number on a stage begins
  const STAGE = [[-99, 'gold', 'Golden days'], [-3.9, 'calm', 'Ordinary days'], [2, 'signs', 'First signs'], [4, 'hard', 'Hard times'], [7, 'ruin', 'Disaster'], [10, 'boats', 'They build boats'], [13, 'leave', 'The exodus'], [15.5, 'last', 'The last family']];
  // The good times, from the long document: four kinds in three sizes. crop: days in a row on which sleep, waking up and study were all good.
  // folk: days in a row without trouble. fest: days in a row with every planned block done. art: finished half hours, counted from the start.
  const GOOD = { crop: [3, 7, 30], folk: [14, 30, 60], fest: [3, 7, 21], art: [50, 200, 500] }, KINDS = ['crop', 'folk', 'fest', 'art'], size = (k, n) => GOOD[k].filter(q => n >= q).length;
  const BAD = { 2: 'signs', 3: 'hard', 5: 'boats', 6: 'leave', 7: 'last' }, RUIN = { wake: 'freeze', study: 'famine', sleep: 'fire', here: 'silence' };
  // what the world is called today: a trouble first; then what was reached in the last three days; then the biggest of what still goes on
  const nameOf = w => { if (w.s > 1) return BAD[w.s] || RUIN[w.why]; const l = KINDS.map(k => [k, size(k, w.good[k]), w.since[k] ? w.day - w.since[k] : 99]).filter(q => q[1] && (q[0] !== 'art' || q[2] < 3)), top = l.filter(q => q[2] < 3).sort((a, b) => a[2] - b[2] || b[1] - a[1])[0] || l.sort((a, b) => b[1] - a[1])[0]; return top ? top[0] + top[1] : w.s ? 'calm' : 'gold'; };
  const stageOf = p => { let i = 0; STAGE.forEach((s, j) => { if (p >= s[0]) i = j; }); return i; };
  const fresh = () => ({ day: 0, d: { wake: 0, study: 0, sleep: 0, here: 0 }, run: { wake: 0, study: 0, sleep: 0, here: 0 }, off: 0, grow: 0, plants: 0, folk: 2, temple: 0, dead: 0, gone: 0, coins: 0, gift: 0, p: 0, s: 1, why: 'wake', log: [], good: { crop: 0, folk: 0, fest: 0, art: 0 }, since: {}, got: {}, now: 'calm' });
  // how many people the land can feed, from the days it has grown
  const room = g => Math.round(6 + 1.15 * g + .0032 * g * g);
  const SHARE = [1.08, 1, .97, .9, .78, .62, .3, .04];
  // the temple, from 0 to 100: how much of it is built on a day in each stage, once the mountain has risen (after 107 days of growth)
  const BUILD = [6, 4, 1, 0, -5, -8, -12, -20], ALTAR = 107;
  // t: what the person did on this day. { wake, study, sleep: 0 to 1, off: a day off, sessions, streaks are counted here }
  function step(w, t) {
    w = { ...w, d: { ...w.d }, run: { ...w.run }, log: [], good: { ...w.good }, since: { ...w.since }, got: { ...w.got } }; w.day++; const s0 = w.s; w.off = t.off ? w.off + 1 : 0;
    // a day off moves nothing. From the fourth free day in a row the people begin to ask where you are
    const score = t.off ? { wake: .5, study: .5, sleep: .5, here: w.off < 4 ? .5 : 0 } : { wake: t.wake, study: t.study, sleep: t.sleep, here: t.here != null ? t.here : t.wake + t.study + t.sleep > 0 ? 1 : 0 };
    FORCE.forEach(({ k }) => { const q = score[k], g = Math.sign(q - .5), r = w.run[k]; w.run[k] = g && Math.sign(r) === g ? r + g : g; const push = Math.abs(w.run[k]) >= 3 ? 1.5 : 1; w.d[k] = C(w.d[k] + (1 - 2 * q) * push, LOW, TOP); });
    let top = FORCE[0]; FORCE.forEach(f => { if (f.k === 'here' ? w.d.here > 0 && w.d.here >= w.d[top.k] : w.d[f.k] > w.d[top.k]) top = f; }); w.p = w.d[top.k]; w.why = top.k; w.s = stageOf(w.p); w.kind = w.s > 1 ? top.bad : '';
    // growth: only a day with work lets the land grow, and never while there is a disaster
    if (!t.off && w.s < 4 && t.sessions !== 0) w.grow += t.study; w.plants += t.off ? 0 : t.sessions == null ? Math.round(t.study * 4) : t.sessions;
    // the temple rises stone by stone on days with work, and it falls stone by stone when the people stop trusting you
    const b = BUILD[w.s], t0 = w.temple; w.temple = C(t0 + (b < 0 || (!t.off && t.sessions !== 0 && w.grow >= ALTAR) ? b : 0) - (w.s > 1 && w.why === 'here' ? 3 : 0), 0, 100); w.fall = w.temple < t0 ? 1 : w.temple > t0 ? 0 : w.fall || 0;
    // on the first day there is only the couple that came by boat. Then people come slowly, and they go faster. Nobody moves to a place in trouble.
    // The first who are lost leave by boat; from stage 6 on some of them die
    const f0 = w.folk, full = Math.max(Math.min(4, f0), Math.round(room(w.grow) * SHARE[w.s])), want = w.day < 2 || w.s > 3 ? Math.min(f0, full) : full; w.folk += want > f0 ? Math.max(1, Math.ceil((want - f0) * .22)) : -Math.ceil((f0 - want) * [.3, .3, .3, .3, .3, .3, .45, .97][w.s]); const lost = Math.max(0, f0 - w.folk), die = w.s >= 6 ? Math.round(lost * .25) : 0; w.dead += die; w.gone += lost - die; w.nd = die; w.ng = lost - die;
    // coins: gifts at the temple while they trust you; in bad times they take them back
    w.gift = w.s <= 2 ? Math.round(w.folk * (w.s === 0 ? .6 : w.s === 1 ? .4 : .2)) : w.s === 3 ? 0 : -Math.round(w.coins * [0, 0, 0, 0, .04, .08, .15, .2][w.s]); w.coins = Math.max(0, w.coins + w.gift); w.up = w.s < s0 ? 1 : w.s > s0 ? -1 : 0;
    // the good times: a day off neither adds a day nor breaks the row
    const g = w.good, add = (k, n) => { const a = size(k, g[k]), b2 = size(k, n); g[k] = n; if (b2 > a) w.since[k] = w.day; else if (b2 < a) delete w.since[k]; };
    if (!t.off) { add('crop', t.wake >= .8 && t.study >= .8 && t.sleep >= .8 ? g.crop + 1 : 0); add('fest', t.study >= .999 && t.sessions !== 0 ? g.fest + 1 : 0); }
    add('folk', w.s < 2 ? g.folk + 1 : 0); add('art', w.plants); w.now = nameOf(w); KINDS.forEach(k => { for (let i = size(k, g[k]); i > 0; i--) if (!w.got[k + i]) w.got[k + i] = w.day; }); if (!w.got[w.now]) w.got[w.now] = w.day; return w;
  }
  const play = (days, w = fresh()) => days.map(t => (w = step(w, t)));
  return { step, play, fresh, stageOf, room, nameOf, size, GOOD, KINDS, STAGE, FORCE, LOW, TOP, ALTAR };
})();
if (typeof module !== 'undefined') module.exports = RULE;
