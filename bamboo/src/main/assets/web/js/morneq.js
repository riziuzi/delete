// The equation of the morning. It reads your mornings, your nights and your plan, and it decides every number of the next morning.
//
//   What you need on a Monday  =  trust x your own Mondays  +  (1 - trust) x all your days
//   trust  =  n / (n + noise / difference)      n: how many Mondays it has seen
//             noise: how much two Mondays differ from each other. difference: how much the weekdays really differ.
//   If all your days are alike, "difference" is zero, so trust is zero and every day is treated the same.
//
// Every number has a goal that follows from this need. Once a week it moves a small step towards its goal, and only when the goal is
// further away than chance could explain. In the first week nothing moves at all.
const MORNEQ = (() => {
  const C = (v, a, b) => Math.max(a, Math.min(b, v)), sum = a => a.reduce((s, v) => s + v, 0), avg = a => a.length ? sum(a) / a.length : 0;
  const NIGHT = 2.2, PRIOR = 7; // two equal weekdays usually differ by about two minutes; this guess counts as much as seven real mornings
  // Y[d] is the list of minutes from the first sound until up, for weekday d (0 Monday)
  function learn(Y) {
    const all = Y.flat(); if (!all.length) return { all: 0, noise: NIGHT, dif: 0, day: Array(7).fill(0), trust: Array(7).fill(0), n: 0 };
    const m = avg(all), dm = Y.map(avg), used = Y.filter(y => y.length), wk = Math.min(...used.map(y => y.length)), df = sum(used.map(y => y.length - 1));
    const inside = sum(Y.map((y, d) => sum(y.map(v => (v - dm[d]) ** 2)))), s2 = (inside + PRIOR * NIGHT * NIGHT) / (df + PRIOR), between = sum(used.map(y => (avg(y) - m) ** 2)) / Math.max(1, used.length - 1), t2 = Math.max(0, between - s2 / wk);
    const trust = Y.map(y => t2 < .2 || !y.length ? 0 : y.length / (y.length + s2 / t2)); return { all: m, noise: Math.sqrt(s2), dif: Math.sqrt(t2), trust, n: all.length, day: Y.map((y, d) => trust[d] * dm[d] + (1 - trust[d]) * m), sure: Math.sqrt(s2 / Math.max(1, wk)) }; }
  // the numbers that can be controlled: [key, what it is, where it starts, the biggest step in one week]
  const NUM = { music: [10, 2], pull: [5, .5], rise: [3, .5], push: [10, 1] };
  const goal = (need, first, week = 0) => ({ music: Math.max(Math.min(C(need, 5, 30), 7), C(need, 5, 30) - .5 * Math.max(0, week - 4)), pull: C(need / 3, 2, 8), rise: C((first - 390) / 30, 1.5, 5), push: 10 });
  const fresh = () => ({ w: 0, Y: Array.from({ length: 7 }, () => []), x: Array.from({ length: 7 }, () => Object.fromEntries(Object.entries(NUM).map(([k, v]) => [k, v[0]]))), L: null });
  // one more week: seven new mornings, then one small step. o.month: after the first month the music gets half a minute shorter a week, down to seven
  function week(s, mornings, first, o = {}) { mornings.forEach((v, d) => s.Y[d].push(v)); s.w++; const L = s.L = learn(s.Y); if (s.w < 2) return s; for (let d = 0; d < 7; d++) { const g = goal(L.day[d], first[d], o.month ? s.w : 0); for (const k in NUM) { const far = g[k] - s.x[d][k], doubt = k === 'music' ? (o.month && s.w > 4 ? .2 : L.sure * .6) : k === 'pull' ? L.sure * .2 : .15; if (Math.abs(far) > doubt) s.x[d][k] += C(far, -NUM[k][1], NUM[k][1]); } } return s; }
  // tonight: a short night never starts the music earlier. It makes it a step louder, and the rest gentler
  function tonight(s, d, sleep, usual, loud) { const x = s.x[d], miss = Math.max(0, usual - sleep), up = miss > 3 ? 2 : miss > 1.5 ? 1 : 0; return { music: Math.round(x.music), loud: Math.min(8, loud + up), pull: Math.round(x.pull * 2) / 2, rise: Math.round((x.rise + miss * .5) * 2) / 2, push: Math.max(5, Math.round(x.push - 1.5 * Math.max(0, miss - 1))), read: miss > 1.5 ? 'short' : 'long', miss, up }; }
  return { learn, goal, fresh, week, tonight, NUM, C };
})();
if (typeof module !== 'undefined') module.exports = MORNEQ;
