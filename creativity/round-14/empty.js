// Round 14: empty screens, 5 + 5 each. Every option is drawn here as a phone in the app's own palette (day and
// night), and redrawn when the look changes. E.mount('schedule') fills a page's #apps and #art.
const E = (() => {
  let N = 0;
  const SUB = { maths: '#E2A33B', polity: '#5B8FB9', rev: '#4FA88A', hist: '#E0675C', dsa: '#8E7CC3', moon: '#6F7FA8' };
  const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;');
  const f = n => +(+n).toFixed(1);

  function ctx() {
    const p = Kit.pal(), n = ++N, defs = []; let k = 0;
    const stops = s => s.map(([o, col, a]) => `<stop offset="${o}" stop-color="${col}" stop-opacity="${a ?? 1}"/>`).join('');
    const id = () => `e${n}_${k++}`;
    return {
      p, night: p.night, defs,
      rad(s, at = 'cx="50%" cy="50%" r="50%"') { const i = id(); defs.push(`<radialGradient id="${i}" ${at}>${stops(s)}</radialGradient>`); return `url(#${i})`; },
      lin(s, at = 'x1="0" y1="0" x2="0" y2="1"') { const i = id(); defs.push(`<linearGradient id="${i}" ${at}>${stops(s)}</linearGradient>`); return `url(#${i})`; },
      blur(sd) { const i = id(); defs.push(`<filter id="${i}" x="-60%" y="-60%" width="220%" height="220%"><feGaussianBlur stdDeviation="${sd}"/></filter>`); return `url(#${i})`; },
      // ink (day) / chalk (night)
      ink: p.night ? '#C9D6D0' : '#2E3A35',
    };
  }

  // ---------------------------------------------------------------- primitives
  const T = (x, y, s, size, fill, a = '') => `<text x="${f(x)}" y="${f(y)}" font-size="${size}" fill="${fill}" ${a}>${esc(s)}</text>`;
  const L = (x1, y1, x2, y2, st, w = 1, a = '') => `<line x1="${f(x1)}" y1="${f(y1)}" x2="${f(x2)}" y2="${f(y2)}" stroke="${st}" stroke-width="${f(w)}" stroke-linecap="round" ${a}/>`;
  const C = (cx, cy, r, fill, a = '') => `<circle cx="${f(cx)}" cy="${f(cy)}" r="${f(r)}" fill="${fill}" ${a}/>`;
  const R = (x, y, w, h, rx, fill, a = '') => `<rect x="${f(x)}" y="${f(y)}" width="${f(w)}" height="${f(h)}" rx="${f(rx)}" fill="${fill}" ${a}/>`;
  const P = (d, fill, a = '') => `<path d="${d}" fill="${fill}" ${a}/>`;
  const G = (a, inner) => `<g ${a}>${inner}</g>`;
  const O = (cx, cy, r, st, w = 1, a = '') => C(cx, cy, r, 'none', `stroke="${st}" stroke-width="${f(w)}" ${a}`);
  const E2 = (cx, cy, rx, ry, fill, a = '') => `<ellipse cx="${f(cx)}" cy="${f(cy)}" rx="${f(rx)}" ry="${f(ry)}" fill="${fill}" ${a}/>`;
  const stroke = (col, w, extra = '') => `stroke="${col}" stroke-width="${f(w)}" stroke-linecap="round" stroke-linejoin="round" ${extra}`;
  // An arc in degrees, 0 = top, clockwise.
  function arc(cx, cy, r, a0, a1) {
    const at = a => [cx + r * Math.sin(a * Math.PI / 180), cy - r * Math.cos(a * Math.PI / 180)];
    const [x0, y0] = at(a0), [x1, y1] = at(a1);
    return `M${f(x0)} ${f(y0)}A${f(r)} ${f(r)} 0 ${a1 - a0 > 180 ? 1 : 0} 1 ${f(x1)} ${f(y1)}`;
  }
  const polar = (cx, cy, r, a) => [cx + r * Math.sin(a * Math.PI / 180), cy - r * Math.cos(a * Math.PI / 180)];

  // ---------------------------------------------------------------- glyphs
  const burger = (x, y, col) => [0, 5.5, 11].map(d => L(x, y + d, x + 16, y + d, col, 1.8)).join('');
  const crescent = (cx, cy, r, col, tick = false, a = '') =>
    P(`M${f(cx)} ${f(cy - r)}A${f(r)} ${f(r)} 0 0 0 ${f(cx)} ${f(cy + r)}A${f(r * 1.25)} ${f(r * 1.25)} 0 0 1 ${f(cx)} ${f(cy - r)}Z`, col, `transform="rotate(-25 ${f(cx)} ${f(cy)})" ${a}`) +
    (tick ? P(`M${f(cx + r * 0.05)} ${f(cy + r * 0.05)}l${f(r * 0.3)} ${f(r * 0.32)}l${f(r * 0.6)} ${f(-r * 0.7)}`, 'none', stroke(col, r * 0.2)) : '');
  const sprout = (x, y, s, col, a = '') => G(a,
    P(`M${f(x)} ${f(y)}q${f(-1 * s)} ${f(-9 * s)} 0 ${f(-16 * s)}`, 'none', stroke(col, 1.6 * s)) +
    P(`M${f(x)} ${f(y - 10 * s)}c${f(-3 * s)} ${f(-6 * s)} ${f(-10 * s)} ${f(-6 * s)} ${f(-12 * s)} ${f(-3 * s)}c${f(4 * s)} ${f(4 * s)} ${f(9 * s)} ${f(5 * s)} ${f(12 * s)} ${f(3 * s)}z`, col) +
    P(`M${f(x)} ${f(y - 15 * s)}c${f(3 * s)} ${f(-6 * s)} ${f(9 * s)} ${f(-7 * s)} ${f(12 * s)} ${f(-5 * s)}c${f(-3 * s)} ${f(5 * s)} ${f(-8 * s)} ${f(7 * s)} ${f(-12 * s)} ${f(5 * s)}z`, col));
  const mic = (x, y, s, col, w = 1.4) => R(x - 3 * s, y - 7 * s, 6 * s, 10 * s, 3 * s, 'none', stroke(col, w * s)) +
    P(`M${f(x - 5.5 * s)} ${f(y)}a${f(5.5 * s)} ${f(5.5 * s)} 0 0 0 ${f(11 * s)} 0`, 'none', stroke(col, w * s)) + L(x, y + 5.5 * s, x, y + 8.5 * s, col, w * s);
  const cam = (x, y, s, col, w = 1.4) => R(x - 8 * s, y - 5 * s, 16 * s, 11 * s, 2.5 * s, 'none', stroke(col, w * s)) + O(x, y + 0.5 * s, 3.2 * s, col, w * s) + R(x - 3.5 * s, y - 7.5 * s, 7 * s, 2.5 * s, 1 * s, col);
  const tick = (x, y, s, col, w = 1.6) => P(`M${f(x - 5 * s)} ${f(y)}l${f(3.5 * s)} ${f(3.5 * s)}l${f(6.5 * s)} ${f(-7 * s)}`, 'none', stroke(col, w * s));
  const plus = (x, y, s, col, w = 1.6) => L(x - 5 * s, y, x + 5 * s, y, col, w * s) + L(x, y - 5 * s, x, y + 5 * s, col, w * s);
  const sun = (x, y, r, col) => C(x, y, r, col) + Array.from({ length: 8 }, (_, i) => {
    const a = i * Math.PI / 4; return L(x + Math.cos(a) * r * 1.55, y + Math.sin(a) * r * 1.55, x + Math.cos(a) * r * 2.05, y + Math.sin(a) * r * 2.05, col, r * 0.32);
  }).join('');
  const star4 = (x, y, r, col, a = '') => P(`M${f(x)} ${f(y - r)}Q${f(x)} ${f(y)} ${f(x + r)} ${f(y)}Q${f(x)} ${f(y)} ${f(x)} ${f(y + r)}Q${f(x)} ${f(y)} ${f(x - r)} ${f(y)}Q${f(x)} ${f(y)} ${f(x)} ${f(y - r)}Z`, col, a);
  const cloudOff = (x, y, s, col) => P(`M${f(x - 7 * s)} ${f(y + 4 * s)}h${f(13 * s)}a${f(3.5 * s)} ${f(3.5 * s)} 0 0 0 0 ${f(-7 * s)}a${f(5 * s)} ${f(5 * s)} 0 0 0 ${f(-9.5 * s)} ${f(-1 * s)}a${f(3.5 * s)} ${f(3.5 * s)} 0 0 0 ${f(-3.5 * s)} ${f(8 * s)}z`, 'none', stroke(col, 1.2 * s)) + L(x - 8 * s, y - 7 * s, x + 8 * s, y + 7 * s, col, 1.2 * s);
  const lock = (x, y, s, col) => R(x - 6 * s, y - 2 * s, 12 * s, 10 * s, 2 * s, col) + P(`M${f(x - 4 * s)} ${f(y - 2 * s)}v${f(-3 * s)}a${f(4 * s)} ${f(4 * s)} 0 0 1 ${f(8 * s)} 0v${f(3 * s)}`, 'none', stroke(col, 1.5 * s));
  const redo = (x, y, r, col, w = 2.4) => P(arc(x, y, r, 40, 330), 'none', stroke(col, w)) +
    P(`M${f(polar(x, y, r, 40)[0] - 1)} ${f(polar(x, y, r, 40)[1] - 7)}L${f(polar(x, y, r, 40)[0] + 1)} ${f(polar(x, y, r, 40)[1] + 1)}L${f(polar(x, y, r, 40)[0] - 7)} ${f(polar(x, y, r, 40)[1] + 3)}`, 'none', stroke(col, w));
  const snow = (x, y, r, col, w = 1.3) => [0, 60, 120].map(a => { const [x0, y0] = polar(x, y, r, a), [x1, y1] = polar(x, y, r, a + 180); return L(x0, y0, x1, y1, col, w); }).join('') +
    [0, 60, 120, 180, 240, 300].map(a => { const [bx, by] = polar(x, y, r * 0.62, a), [l1x, l1y] = polar(bx, by, r * 0.28, a - 45), [l2x, l2y] = polar(bx, by, r * 0.28, a + 45); return L(bx, by, l1x, l1y, col, w * 0.8) + L(bx, by, l2x, l2y, col, w * 0.8); }).join('');
  const fab = c => C(262, 574, 24, c.p.em) + plus(262, 574, 1.1, '#fff', 2);
  const arrowL = (x, y, col) => L(x, y, x + 14, y, col, 1.8) + P(`M${x + 6} ${y - 6}L${x} ${y}L${x + 6} ${y + 6}`, 'none', stroke(col, 1.8));
  const bars = (x, y, col) => [[-6, 7], [0, 11], [6, 5]].map(([dx, h]) => R(x + dx - 2, y + 11 - h, 4, h, 1, col)).join('');
  const dots3 = (x, y, col, r = 2.4) => [-7, 0, 7].map((dx, i) => C(x + dx, y, r, col, `opacity="${[1, .7, .4][i]}"`)).join('');

  // A paper lantern hanging from its string; y = the top of the body.
  function lantern(c, x, y, s, col, o = {}) {
    const w = 20 * s, h = 26 * s, cy = y + h / 2, a = o.a ?? 1, lac = o.lacquer || '#7A4A3A';
    let g = '';
    if (o.str !== 0) g += L(x, y - (o.str ?? 14) * s, x, y, o.strCol || c.p.tx3, 0.8 * s);
    if (o.lit) g += C(x, cy, w * 1.8, c.rad([[0, o.glow || '#FFD98A', 0.55 * o.lit], [1, o.glow || '#FFD98A', 0]]));
    g += R(x - w * 0.27, y - 1.5 * s, w * 0.54, 3 * s, s, lac, o.ghost ? 'opacity=".5"' : '');
    if (o.ghost) {
      g += E2(x, cy, w / 2, h / 2, o.fill || 'none', stroke(col, 1.1 * s, `stroke-dasharray="${f(2.6 * s)} ${f(2.8 * s)}"`));
    } else {
      g += E2(x, cy, w / 2, h / 2, col);
      g += E2(x, cy, w * 0.22, h / 2, 'none', `stroke="rgba(0,0,0,.14)" stroke-width="${f(0.8 * s)}"`);
      g += [0.28, 0.5, 0.72].map(k => { const hw = w / 2 * Math.sqrt(1 - Math.pow((k - .5) * 2, 2)); return L(x - hw, y + h * k, x + hw, y + h * k, 'rgba(0,0,0,.10)', 0.7 * s); }).join('');
      g += E2(x - w * 0.17, cy - h * 0.12, w * 0.11, h * 0.25, '#fff', `opacity="${o.lit ? .45 : .22}"`);
    }
    g += R(x - w * 0.22, y + h - 1.5 * s, w * 0.44, 3 * s, s, lac, o.ghost ? 'opacity=".5"' : '');
    g += L(x, y + h + 1.5 * s, x, y + h + 8 * s, o.ghost ? col : '#C9573C', 1.2 * s, o.ghost ? 'opacity=".6"' : '');
    if (o.letter) g += T(x, cy + 3.2 * s, o.letter, 9 * s, o.ghost ? col : 'rgba(0,0,0,.42)', 'text-anchor="middle" font-family="Georgia,serif"');
    return G(`opacity="${a}"`, g);
  }
  function stars(n, y0, y1, seed = 3, col = '#FFFDEF', k = 1) {
    const r = Kit.rng(seed); let s = '';
    for (let i = 0; i < n; i++) s += C(r() * 300, y0 + r() * (y1 - y0), (0.35 + r() * 0.8) * k, col, `opacity="${(0.25 + r() * 0.55).toFixed(2)}"`);
    return s;
  }
  const card = c => c.night ? '#0F1A18' : '#FFFFFF';
  const chip = (c, x, y, w, inner) => R(x - w / 2, y - 12, w, 24, 12, card(c), c.night ? '' : `stroke="${c.p.ln}"`) + inner;

  // ---------------------------------------------------------------- each screen's own top
  const SCR = {
    schedule: { bg: c => c.p.bg, head: c => burger(18, 26, c.p.tx) + T(46, 36, 'Schedule', 18, c.p.tx, 'font-weight="500"') },
    check: {
      bg: c => c.p.bg,
      head: c => T(16, 36, 'Check today', 17, c.p.tx, 'font-weight="500"') + star4(281, 30, 7, c.night ? '#8FB4FF' : '#3B6FE0') + T(16, 62, 'Tue 22 Dec', 10, c.p.tx2),
    },
    night: {
      bg: c => c.night ? '#000' : c.p.bg,
      head: c => (c.night && !c.under ? R(0, 0, 300, 210, 0, c.lin([[0, '#123C43', 1], [1, '#123C43', 0]])) + stars(24, 8, 140) : '') + crescent(150, 29, 9, c.p.tx, true),
    },
    desk: {
      bg: c => c.night ? '#000' : '#F1F4F1',
      head: c => arrowL(16, 29, c.night ? '#E3ECE7' : '#1E2B26') + cam(52, 29, 0.75, c.night ? '#5F6F69' : '#9AA6A1'),
    },
    analytics: {
      bg: c => c.p.bg,
      head: c => bars(150, 16, c.p.tx2) + R(12, 38, 276, 30, 15, c.night ? '#0F1A18' : '#E7ECE8') + R(15, 41, 88, 24, 12, c.night ? '#1B2A26' : '#fff') +
        T(59, 57, 'Day', 11, c.p.tx, 'text-anchor="middle"') + T(150, 57, 'Week', 11, c.p.tx2, 'text-anchor="middle"') + T(240, 57, 'Month', 11, c.p.tx2, 'text-anchor="middle"') +
        T(150, 90, '‹    Tue, 22 Dec    ›', 11, c.p.tx, 'text-anchor="middle"'),
    },
  };
  function phone(screen, o) {
    const c = ctx(), s = SCR[screen];
    c.under = !!o.under;
    const body = (o.under ? o.under(c) : '') + (o.noHead ? '' : s.head(c)) + o.draw(c);
    return `<svg viewBox="0 0 300 625" xmlns="http://www.w3.org/2000/svg" font-family="system-ui,-apple-system,'Segoe UI',Roboto,sans-serif" role="img"><defs>${c.defs.join('')}</defs><rect width="300" height="625" fill="${s.bg(c)}"/>${body}</svg>`;
  }

  // ================================================================= SCHEDULE: nothing planned
  const yS = m => 100 + (m - 360) / 1020 * 440; // 6 am .. 11 pm
  const skel = (c, x, y, w, h = 7) => R(x, y, w, h, h / 2, c.p.tk, 'opacity=".75"');
  const schedule = {
    apps: [
      {
        id: 'u1', name: 'Ghost day', from: 'Google Calendar and Notion: skeleton rows',
        take: 'The day shows the shape of a usual plan, faint and dashed: a morning focus, a nap, the night\'s sleep. Tap one and it becomes real at that time.',
        draw: c => {
          const p = c.p, x = 86; let s = L(x, 82, x, 556, p.tk, 2);
          [[7 * 60, '7:00 AM', 92, 'sprout'], [14 * 60, '2:00 PM', 52, 'nap'], [22 * 60 + 30, '10:30 PM', 52, 'moon']].forEach(([m, lab, h, ic], i) => {
            const y = 120 + i * 140;
            s += T(16, y + 4, lab, 10, p.tx3) + C(x, y, 9, c.p.bg) + O(x, y, 9, p.tk, 1.5, 'stroke-dasharray="3 3"');
            s += R(106, y - 22, 180, h, 14, 'none', stroke(p.tk, 1.3, 'stroke-dasharray="5 5"'));
            s += ic === 'sprout' ? sprout(126, y + 6, 0.7, p.tx3) : crescent(126, y - 1, 6, p.tx3);
            s += skel(c, 142, y - 6, 70) + skel(c, 142, y + 8, 44, 6);
            if (i === 0) s += skel(c, 142, y + 30, 110, 6) + skel(c, 142, y + 44, 80, 6);
          });
          s += L(x - 12, yS(580), 290, yS(580), p.co, 1.2, 'opacity=".8"') + C(x, yS(580), 4, p.co);
          return s + fab(c);
        },
      },
      {
        id: 'u2', name: 'One lantern to add', from: 'Things 3 and Apple Reminders: one clear first action',
        take: 'A single empty lantern hangs from the branch with a + inside. Under it, three kinds in bubbles: focus, nap, sleep. Nothing else on the screen.',
        draw: c => {
          const p = c.p; let s = P('M-10 172Q150 78 310 172', 'none', stroke(p.tk, 2.2));
          s += lantern(c, 150, 196, 3.1, p.tx3, { ghost: true, fill: card(c), str: 22, strCol: p.tk });
          s += plus(150, 236, 1.6, p.em, 2.2);
          [[96, 'sprout'], [150, 'nap'], [204, 'moon']].forEach(([x, k]) => {
            s += C(x, 420, 22, card(c), c.night ? '' : `stroke="${p.ln}"`);
            s += k === 'sprout' ? sprout(x, 428, 0.8, p.em) : k === 'nap' ? crescent(x, 420, 7, SUB.moon) + C(x + 8, 412, 1.6, SUB.moon) : crescent(x, 420, 8, SUB.moon);
          });
          return s;
        },
      },
      {
        id: 'u3', name: 'Sun to moon', from: 'Structured: the empty day still shows where it starts and ends',
        take: 'The day as one line from the sun to the moon, with the hours on it and now pulsing. Tap anywhere on the line to put a block at that time.',
        draw: c => {
          const p = c.p, x = 150;
          let s = L(x, 118, x, 532, c.lin([[0, p.gd, .9], [.55, p.em, .7], [1, SUB.moon, .9]], 'gradientUnits="userSpaceOnUse" x1="0" y1="118" x2="0" y2="532"'), 3);
          s += sun(x, 94, 7, p.gd) + crescent(x, 556, 10, SUB.moon);
          [[360, '6'], [540, '9'], [720, '12'], [900, '3'], [1080, '6'], [1260, '9']].forEach(([m, l]) => {
            const y = 118 + (m - 360) / 1080 * 414; s += L(x - 6, y, x + 6, y, p.tx3, 1.2) + T(x - 14, y + 4, l, 10, p.tx3, 'text-anchor="end"');
          });
          const yn = 118 + (580 - 360) / 1080 * 414;
          s += C(x, yn, 14, c.rad([[0, p.co, .35], [1, p.co, 0]])) + C(x, yn, 5, p.co);
          s += C(x + 40, yn, 16, card(c), c.night ? '' : `stroke="${p.ln}"`) + plus(x + 40, yn, 0.9, p.em, 1.8) + L(x + 9, yn, x + 24, yn, p.tk, 1, 'stroke-dasharray="2 3"');
          return s;
        },
      },
      {
        id: 'u4', name: 'Pick a day shape', from: 'Notion templates and Forest presets',
        take: 'Three ready days to start from, each a bar of coloured blocks: early, split, late. Tap one and the plan fills; change it after. The + under them starts blank.',
        draw: c => {
          const p = c.p, x0 = 76, x1 = 272, X = m => x0 + (m - 360) / 1080 * (x1 - x0); let s = '';
          const days = [
            ['sun', [[420, 540, SUB.maths], [600, 720, SUB.polity], [840, 870, SUB.moon], [900, 1020, SUB.rev], [1320, 1440, SUB.moon]]],
            ['half', [[540, 660, SUB.polity], [840, 870, SUB.moon], [900, 1020, SUB.maths], [1140, 1230, SUB.dsa], [1380, 1440, SUB.moon]]],
            ['moon', [[660, 780, SUB.hist], [960, 1080, SUB.maths], [1260, 1410, SUB.dsa], [1420, 1440, SUB.moon]]],
          ];
          days.forEach(([ic, segs], i) => {
            const y = 104 + i * 122;
            s += R(14, y, 272, 104, 18, card(c), c.night ? '' : `stroke="${p.ln}"`);
            s += ic === 'sun' ? sun(44, y + 44, 5, p.gd) : ic === 'half' ? C(44, y + 44, 8, 'none', stroke(p.tx2, 1.4)) + P(`M44 ${y + 36}a8 8 0 0 1 0 16z`, p.tx2) : crescent(44, y + 44, 8, SUB.moon);
            s += R(x0, y + 40, x1 - x0, 8, 4, p.tk);
            segs.forEach(([a, b, col]) => { s += R(X(a), y + 40, Math.max(4, X(b) - X(a)), 8, 4, col); });
            [[360, '6'], [720, '12'], [1080, '6'], [1440, '12']].forEach(([m, l]) => { s += T(X(m), y + 66, l, 9, p.tx3, 'text-anchor="middle"'); });
          });
          s += C(150, 500, 20, 'none', stroke(p.tk, 1.4, 'stroke-dasharray="3 3"')) + plus(150, 500, 0.9, p.tx3, 1.6);
          return s;
        },
      },
      {
        id: 'u5', name: 'Same as yesterday', from: 'Google Calendar\'s duplicate and Fitbod\'s repeat last workout',
        take: 'Yesterday\'s plan shows faded behind, with one round ↻ button over it: tap it and today gets the same blocks. On the very first day it shows a usual day instead.',
        draw: c => {
          const p = c.p, x = 70; let s = L(x, 82, x, 556, p.tk, 2);
          [['9:00', 'Polity', SUB.polity, 'sprout'], ['11:00', 'Maths', SUB.maths, 'sprout'], ['2:00', 'Nap', SUB.moon, 'nap'], ['3:00', 'History', SUB.hist, 'sprout'], ['6:00', 'DSA', SUB.dsa, 'sprout'], ['11:00', 'Night sleep', '#2F4A5A', 'moon']].forEach(([t, n, col], i) => {
            const y = 112 + i * 76;
            s += G('opacity=".28"', T(14, y + 4, t, 10, p.tx2) + C(x, y, 9, col) + T(92, y + 4, n, 13, p.tx, 'font-weight="500"') + skel(c, 92, y + 12, 90, 6));
          });
          s += T(220, 96, 'Mon', 11, p.tx3) ;
          s += C(150, 330, 46, c.rad([[0, p.em, .22], [1, p.em, 0]])) + C(150, 330, 32, card(c), c.night ? '' : `stroke="${p.ln}"`) + redo(150, 330, 13, p.em);
          return s + fab(c);
        },
      },
    ],
    art: [
      {
        id: 'a1', name: 'Hours like pencil lines', from: 'Agnes Martin, "Friendship" (1963) and her pale band paintings',
        take: 'An hour is a faint pencil line across the screen, with soft bands between them. The empty day looks calm, not missing. Now is a thin warm line; tap a band to plan that hour.',
        under: c => {
          const p = c.p; let s = '';
          for (let h = 6; h < 23; h++) {
            const y0 = yS(h * 60), y1 = yS((h + 1) * 60);
            s += R(0, y0, 300, y1 - y0, 0, c.night ? (h % 2 ? '#0A100E' : '#050807') : (h % 2 ? '#F6F1EA' : '#EEF3F2'));
            s += L(14, y0, 286, y0 + 0.6, p.tx3, 0.5, 'opacity=".45"') + L(14, y0 + 1.2, 286, y0 + 0.8, p.tx3, 0.35, 'opacity=".25"');
            if (h % 3 === 0) s += T(16, y0 + 12, String(h > 12 ? h - 12 : h), 8.5, p.tx3);
          }
          return s;
        },
        draw: c => L(14, yS(580), 286, yS(580), c.p.co, 0.9, 'opacity=".85"'),
      },
      {
        id: 'a2', name: 'Stalk in the mist', from: 'Hasegawa Tōhaku, "Pine Trees" screens (c. 1595)',
        take: 'The day is a bamboo stalk that fades in and out of mist, with one far-off lantern. The emptiness reads as quiet space (ma), and the stalk waits for blocks to hang on it.',
        draw: c => {
          const p = c.p, ink = c.night ? '#9DB0A8' : '#55635D'; let s = '';
          const b = c.blur(16);
          [[90, 170, 120, 40], [200, 300, 140, 46], [80, 420, 150, 50], [220, 520, 120, 40]].forEach(([x, y, rx, ry], i) => { s += E2(x, y, rx, ry, c.night ? '#1C2A26' : '#DDE5E0', `filter="${b}" opacity="${.9 - i * .1}"`); });
          for (let i = 0; i < 10; i++) {
            const y = 96 + i * 48, a = 0.25 + 0.6 * Math.abs(Math.sin(i * 0.9 + 0.6));
            s += R(66, y, 8, 44, 3.5, ink, `opacity="${a.toFixed(2)}"`) + L(63, y + 45, 77, y + 45, ink, 1.4, `opacity="${(a * .9).toFixed(2)}"`);
          }
          [[74, 110, -40], [74, 126, -20], [74, 160, 30]].forEach(([x, y, r]) => { s += E2(x + 22, y, 22, 4, ink, `transform="rotate(${r} ${x} ${y})" opacity=".55"`); });
          s += lantern(c, 214, 214, 0.9, c.night ? '#3A4A45' : '#C9D3CD', { strCol: ink, a: .55 });
          return s;
        },
      },
      {
        id: 'a3', name: 'One horizon', from: 'Hiroshi Sugimoto, "Seascapes" (1980 onwards)',
        take: 'Sky above, sea below, one horizon line holding the whole day. The sun sits on the horizon where now is. Planned blocks will float on it as lanterns.',
        under: c => {
          const n = c.night;
          return R(0, 0, 300, 340, 0, c.lin(n ? [[0, '#03070A'], [1, '#0F1D22']] : [[0, '#DCE6E9'], [1, '#EEF2F0']])) +
            R(0, 340, 300, 285, 0, c.lin(n ? [[0, '#0B161A'], [1, '#010304']] : [[0, '#BCC9CA'], [1, '#8FA1A3']])) +
            R(0, 338, 300, 4, 0, n ? '#1E2E33' : '#D5DEDE', `filter="${c.blur(1.2)}"`);
        },
        draw: c => {
          const n = c.night, x = 20 + (580 - 360) / 1080 * 260; let s = '';
          for (let h = 6; h <= 24; h += 3) { const xx = 20 + (h * 60 - 360) / 1080 * 260; s += L(xx, 344, xx, 350, n ? '#3A4C52' : '#7D9093', 1); }
          s += C(x, 334, 22, c.rad([[0, n ? '#F3EFD8' : '#FFF4D6', .6], [1, n ? '#F3EFD8' : '#FFF4D6', 0]]));
          s += n ? crescent(x, 330, 7, '#F3EFD8') : C(x, 333, 7, '#FFF7E0');
          s += R(x - 1, 344, 2, 60, 1, n ? '#F3EFD8' : '#FFF7E0', `opacity=".25" filter="${c.blur(1.5)}"`);
          return s;
        },
      },
      {
        id: 'a4', name: 'Ensō, open at now', from: 'Zen ensō circles (Hakuin Ekaku, 18th c.)',
        take: 'The day as one brushed circle, midnight at the top, like the Schedule\'s dial. It is left open where now is, and the + sits in that gap. An unclosed circle asks to be finished.',
        draw: c => {
          const ink = c.ink, cx = 150, cy = 320, r = 104, nowA = 580 / 1440 * 360; let s = '';
          for (let h = 0; h < 24; h++) { const [x, y] = polar(cx, cy, r + 24, h * 15); s += C(x, y, h % 6 === 0 ? 1.8 : 1, c.p.tx3); }
          s += P(arc(cx, cy, r, nowA + 22, nowA + 330), 'none', stroke(ink, 15, 'opacity=".88"'));
          s += P(arc(cx, cy, r + 4, nowA + 40, nowA + 300), 'none', stroke(ink, 4, 'opacity=".35" stroke-dasharray="20 6 3 9"'));
          s += P(arc(cx, cy, r - 6, nowA + 30, nowA + 320), 'none', stroke(ink, 2, 'opacity=".25" stroke-dasharray="40 10"'));
          const [gx, gy] = polar(cx, cy, r, nowA + 6);
          s += C(gx, gy, 16, card(c), c.night ? '' : `stroke="${c.p.ln}"`) + plus(gx, gy, 0.85, c.p.em, 1.8);
          [[0, '12'], [90, '6'], [180, '12'], [270, '6']].forEach(([a, l]) => { const [x, y] = polar(cx, cy, r + 40, a); s += T(x, y + 4, l, 9, c.p.tx3, 'text-anchor="middle"'); });
          return s;
        },
      },
      {
        id: 'a5', name: 'Gold ground, two corners', from: 'Tawaraya Sōtatsu, "Wind God and Thunder God" screens (17th c.)',
        take: 'A wide, warm gold ground with the morning in one corner and the night in the other, and the middle left open. The + waits in the middle, where the day will go.',
        under: c => {
          const n = c.night; let s = R(0, 0, 300, 625, 0, c.lin(n ? [[0, '#16120A'], [1, '#0A0805']] : [[0, '#F1E5BF'], [1, '#E5D29C']]));
          for (let i = 1; i < 6; i++) s += L(i * 50, 0, i * 50, 625, n ? '#3A2F17' : '#D9C48A', 0.6, 'opacity=".5"');
          for (let j = 1; j < 13; j++) s += L(0, j * 50, 300, j * 50, n ? '#3A2F17' : '#D9C48A', 0.6, 'opacity=".5"');
          if (n) s += stars(60, 0, 625, 9, '#E5B84B', 0.8);
          return s;
        },
        draw: c => {
          const n = c.night, ink = n ? '#C7B37A' : '#6B5A2E'; let s = '';
          const cloud = (x, y, k) => [[0, 0, 26], [22, -8, 20], [40, 4, 18], [14, 12, 16]].map(([dx, dy, r]) => C(x + dx * k, y + dy * k, r * k, n ? '#2A2416' : '#F7EFD5', `stroke="${ink}" stroke-width=".8" opacity=".9"`)).join('');
          s += cloud(40, 130, 1) + sun(56, 110, 8, n ? '#E5B84B' : '#E0A03A');
          s += cloud(200, 520, 1.05) + crescent(258, 500, 11, n ? '#F3EFD8' : '#7D7A9A');
          s += C(150, 320, 22, 'none', stroke(ink, 1.2)) + plus(150, 320, 1, ink, 1.6);
          return s;
        },
      },
    ],
  };

  // ================================================================= CHECK TODAY: no check-ins yet
  function checkCard(c) {
    const p = c.p; let s = R(12, 74, 276, 54, 16, card(c), c.night ? '' : `stroke="${p.ln}"`);
    s += O(40, 101, 14, p.tk, 2.5) + T(40, 105, '0', 10, p.tx2, 'text-anchor="middle"');
    for (let i = 0; i < 32; i++) s += R(64 + i * 6.7, 90, 4.4, 14, 1.5, i === 3 ? 'none' : p.tk, i === 3 ? stroke(p.co, 1) : 'opacity=".7"');
    return s;
  }
  const check = {
    apps: [
      {
        id: 'u1', name: 'The next one, coming', from: 'Apple Fitness and Calm: show what\'s next',
        take: 'A ring fills as the first check-in comes closer, with that block\'s lantern and its time inside. Under it, what it will ask, as symbols in bubbles: voice, photo, ✓.',
        draw: c => {
          const p = c.p; let s = checkCard(c);
          s += O(150, 300, 74, p.tk, 6) + P(arc(150, 300, 74, 0, 230), 'none', stroke(SUB.polity, 6));
          s += lantern(c, 150, 252, 1.25, SUB.polity, { letter: 'P', str: 8, lit: .5 });
          s += T(150, 336, '9:00', 22, p.tx, 'text-anchor="middle" font-weight="300"');
          [[100, 'mic'], [150, 'cam'], [200, 'ok']].forEach(([x, k]) => {
            s += C(x, 430, 20, card(c), c.night ? '' : `stroke="${p.ln}"`);
            s += k === 'mic' ? mic(x, 430, 1, p.tx3) : k === 'cam' ? cam(x, 430, 0.9, p.tx3) : tick(x + 1, 431, 1, p.tx3);
          });
          return s;
        },
      },
      {
        id: 'u2', name: 'A chat, ready', from: 'WhatsApp and Telegram: a new chat is never blank',
        take: 'Today\'s first block, open like a chat: its name, its hours, and the plant typing. The voice and photo buttons wait, dim, until 9:00.',
        draw: c => {
          const p = c.p; let s = checkCard(c);
          s += R(12, 146, 276, 44, 18, card(c), c.night ? '' : `stroke="${p.ln}"`) + C(34, 168, 5, SUB.polity) + T(46, 172, 'Polity', 13, p.tx, 'font-weight="500"') + T(276, 172, '9:00 – 10:30', 10, p.tx2, 'text-anchor="end"');
          s += C(32, 236, 14, c.night ? '#0E2A21' : '#E6F4EC') + sprout(32, 244, 0.65, p.em);
          s += P('M52 222h70a16 16 0 0 1 16 16v0a16 16 0 0 1 -16 16h-70a4 4 0 0 1 -4 -4v-24a4 4 0 0 1 4 -4z', c.night ? '#0E2A21' : '#E6F4EC') + dots3(88, 238, p.em);
          s += R(12, 546, 276, 46, 23, card(c), c.night ? '' : `stroke="${p.ln}"`) + G('opacity=".4"', mic(40, 569, 1, p.tx2) + cam(76, 569, 0.9, p.tx2)) + T(268, 573, '9:00', 11, p.tx3, 'text-anchor="end"');
          return s;
        },
      },
      {
        id: 'u3', name: 'Bubbles to come', from: 'Slack and Instagram: skeleton placeholders',
        take: 'The day\'s check-ins as dashed bubbles at their times, each with a faint mic. The first one pulses softly. They fill with what you say as the day goes.',
        draw: c => {
          const p = c.p; let s = checkCard(c);
          ['9:00', '9:30', '10:00', '10:30'].forEach((t, i) => {
            const y = 178 + i * 92;
            s += T(150, y, t, 10, p.tx3, 'text-anchor="middle"');
            if (i === 0) s += R(44, y + 6, 212, 54, 22, 'none', stroke(SUB.polity, 1, 'opacity=".35"'));
            s += R(50, y + 12, 200, 42, 18, 'none', stroke(i === 0 ? SUB.polity : p.tk, 1.3, 'stroke-dasharray="5 5"'));
            s += mic(76, y + 33, 0.8, i === 0 ? SUB.polity : p.tx3) + [0, 1, 2, 3, 4, 5, 6, 7, 8].map(k => R(96 + k * 9, y + 33 - (3 + 5 * Math.abs(Math.sin(k * 1.3))) / 2, 3, 3 + 5 * Math.abs(Math.sin(k * 1.3)), 1.5, p.tk)).join('');
          });
          return s;
        },
      },
      {
        id: 'u4', name: 'Beads of the day', from: 'Streaks: empty circles that ask to be filled',
        take: 'Every half hour of the day is a bead, hollow until it is answered. Beads inside a planned block are ringed in its colour, and the next one breathes.',
        draw: c => {
          const p = c.p; let s = checkCard(c);
          const rows = ['7', '11', '3', '7'];
          for (let r = 0; r < 4; r++) {
            s += T(22, 190 + r * 92, rows[r], 10, p.tx3);
            for (let k = 0; k < 8; k++) {
              const i = r * 8 + k, x = 56 + k * 30, y = 186 + r * 92 + 10 * Math.sin(k * 0.8 + r);
              const m = 420 + i * 30, col = m >= 540 && m < 630 ? SUB.polity : m >= 660 && m < 750 ? SUB.maths : m >= 840 && m < 870 ? SUB.moon : m >= 900 && m < 990 ? SUB.hist : null;
              if (m === 540) s += C(x, y, 16, c.rad([[0, SUB.polity, .4], [1, SUB.polity, 0]])) + C(x, y, 8, SUB.polity, 'opacity=".55"');
              s += O(x, y, 8, col || p.tk, col ? 1.6 : 1.3);
            }
          }
          return s;
        },
      },
      {
        id: 'u5', name: 'The plant is napping', from: 'Duolingo\'s Duo and LINE stickers: a character makes empty feel meant',
        take: 'The little pot sleeps in a bubble, z z, until the first check-in. A chip under it says when that is, in the block\'s colour.',
        draw: c => {
          const p = c.p; let s = checkCard(c);
          s += P('M90 210h120a22 22 0 0 1 22 22v86a22 22 0 0 1 -22 22h-80l-16 16v-16h-24a22 22 0 0 1 -22 -22v-86a22 22 0 0 1 22 -22z', card(c), c.night ? '' : `stroke="${p.ln}"`);
          s += P('M128 290h44l-6 30h-32z', c.night ? '#5A4636' : '#B98A66') + sprout(150, 290, 1.1, p.em);
          s += P('M139 304q3 3 6 0M155 304q3 3 6 0', 'none', stroke(c.night ? '#2A201A' : '#6B4A34', 1.2));
          s += T(198, 246, 'z', 13, p.tx3) + T(208, 232, 'z', 10, p.tx3) + T(216, 220, 'z', 8, p.tx3);
          s += chip(c, 150, 398, 86, C(122, 398, 4, SUB.polity) + T(158, 402, '9:00', 12, p.tx, 'text-anchor="middle"'));
          return s;
        },
      },
    ],
    art: [
      {
        id: 'a1', name: 'Three quiet things', from: 'Giorgio Morandi, still lifes of bottles (1950s)',
        take: 'A mic, a camera and a cup with a ✓ stand on a shelf in soft dusty colours, waiting. The one the next check-in needs glows a little.',
        draw: c => {
          const n = c.night; let s = checkCard(c);
          const sh = c.blur(5), cols = n ? ['#4A4540', '#3C443E', '#4C4842'] : ['#CDBFAE', '#AEB8AA', '#DCD2C5'];
          s += R(0, 250, 300, 260, 0, c.lin(n ? [[0, '#0A0C0B', 0], [.45, '#0A0C0B', 1], [.62, '#0A0C0B', 1], [1, '#0A0C0B', 0]] : [[0, '#ECE9E2', 0], [.45, '#ECE9E2', 1], [.62, '#ECE9E2', 1], [1, '#ECE9E2', 0]]));
          s += L(20, 400, 280, 400, n ? '#2A2F2C' : '#C8C2B6', 1.2);
          s += E2(98, 401, 26, 5, '#000', `opacity=".18" filter="${sh}"`) + E2(160, 401, 30, 5, '#000', `opacity=".16" filter="${sh}"`) + E2(218, 401, 20, 4, '#000', `opacity=".16" filter="${sh}"`);
          s += C(98, 330, 40, c.rad([[0, '#FFE3A0', n ? .18 : .35], [1, '#FFE3A0', 0]]));
          s += R(84, 300, 28, 62, 14, cols[0]) + P('M76 352a22 22 0 0 0 44 0', 'none', stroke(cols[0], 4)) + R(96, 372, 4, 28, 2, cols[0]);
          s += R(132, 352, 56, 48, 8, cols[1]) + R(150, 344, 20, 10, 3, cols[1]) + O(160, 376, 12, n ? '#2E3530' : '#98A394', 3);
          s += P('M202 362h32l-4 38h-24z', cols[2]) + tick(218, 380, 0.9, n ? '#2E2B28' : '#B5AA9A', 1.8);
          return s;
        },
      },
      {
        id: 'a2', name: 'Morning light on the floor', from: 'Edward Hopper, "Morning Sun" (1952) and "Rooms by the Sea" (1951)',
        take: 'A patch of window light lies across the empty screen and creeps with the clock. Where it will reach at 9:00 there is a small mark: the first check-in.',
        draw: c => {
          const n = c.night; let s = checkCard(c);
          s += R(0, 430, 300, 195, 0, n ? '#060807' : '#E6EAE4');
          s += P('M70 190L160 176L246 470L118 506Z', n ? '#9FB7D8' : '#FFE6A3', `opacity="${n ? .14 : .32}" filter="${c.blur(4)}"`);
          s += L(116, 184, 182, 488, n ? '#000' : '#F6F7F2', 5, `opacity="${n ? .5 : .8}"`) + L(92, 352, 210, 322, n ? '#000' : '#F6F7F2', 5, `opacity="${n ? .5 : .8}"`);
          s += L(236, 470, 236, 484, c.p.tx3, 1.4) + T(236, 500, '9:00', 10, c.p.tx3, 'text-anchor="middle"');
          return s;
        },
      },
      {
        id: 'a3', name: 'Stars not yet lit', from: 'Joan Miró, "Constellations" (1940–41)',
        take: 'The day\'s check-ins as unlit stars joined by fine lines, with a few of Miró\'s small marks around them. Each answer lights a star; by night the day is a constellation.',
        draw: c => {
          const p = c.p; let s = checkCard(c);
          const pts = [[64, 190], [118, 236], [96, 312], [168, 288], [214, 352], [182, 430], [236, 486], [120, 470]];
          s += P('M' + pts.map(q => q.join(' ')).join('L'), 'none', stroke(p.tx3, 0.8, 'opacity=".6"'));
          pts.forEach(([x, y], i) => { if (i === 0) s += C(x, y, 16, c.rad([[0, p.gd, .45], [1, p.gd, 0]])); s += star4(x, y, i === 0 ? 7 : 5, 'none', stroke(i === 0 ? p.gd : p.tx3, 1)); });
          s += T(78, 186, '9:00', 9, p.tx3);
          s += C(250, 200, 6, p.co) + crescent(48, 540, 8, p.tx) + O(258, 300, 9, p.em, 1.6) + C(258, 300, 2.5, p.em) + L(30, 400, 46, 384, p.tx, 1.4) + L(30, 384, 46, 400, p.tx, 1.4);
          return s;
        },
      },
      {
        id: 'a4', name: 'Shoji of half hours', from: 'Katsura Imperial Villa\'s shoji screens',
        take: 'A paper screen of 32 panes, one per half hour from 7 to 11. Answered panes glow from behind; the next one has a faint outline in its block\'s colour.',
        draw: c => {
          const n = c.night, wood = n ? '#3B342B' : '#B9A68C', paper = n ? '#0B0C0A' : '#FBF8F1', p = c.p; let s = checkCard(c);
          const x0 = 40, y0 = 152, cw = 56, ch = 50;
          s += R(x0 - 6, y0 - 6, cw * 4 + 12, ch * 8 + 12, 3, wood);
          for (let r = 0; r < 8; r++) for (let k = 0; k < 4; k++) {
            const i = r * 4 + k; s += R(x0 + k * cw + 2, y0 + r * ch + 2, cw - 4, ch - 4, 1, paper);
            if (i === 4) s += R(x0 + k * cw + 5, y0 + r * ch + 5, cw - 10, ch - 10, 2, 'none', stroke(SUB.polity, 1.4, 'opacity=".8"'));
          }
          ['7', '9', '11', '1', '3', '5', '7', '9'].forEach((l, r) => { s += T(22, y0 + r * ch + 30, l, 9, p.tx3, 'text-anchor="middle"'); });
          return s;
        },
      },
      {
        id: 'a5', name: 'Two soft fields', from: 'Mark Rothko, "No. 61 (Rust and Blue)" (1953)',
        take: 'Two soft colour fields: what has passed today, small and pale, and the rest of the day, deep, in the next block\'s colour. The seam between them glows at now.',
        draw: c => {
          const n = c.night, b = c.blur(7); let s = checkCard(c);
          s += R(26, 156, 248, 96, 6, n ? '#141A18' : '#E3E7E1', `filter="${b}"`);
          s += R(26, 272, 248, 292, 6, n ? '#1B2B38' : '#9DB5C9', `filter="${b}"`);
          s += R(30, 260, 240, 3, 1.5, n ? '#F3EFD8' : '#FFFFFF', `opacity="${n ? .35 : .9}" filter="${c.blur(1.5)}"`);
          s += T(270, 254, '9:00', 10, c.p.tx3, 'text-anchor="end"');
          return s;
        },
      },
    ],
  };

  // ================================================================= NIGHT CHECK: nothing to answer
  const nightCol = c => c.night ? '#F3EFD8' : '#34B082';
  const night = {
    apps: [
      {
        id: 'u1', name: 'A resting moon', from: 'Headspace and Calm: the wind-down screen',
        take: 'The moon with closed eyes in place of the big ✓, so a day with nothing in it isn\'t marked "done". The day line stays, faint. Below, tomorrow\'s first lantern and its time.',
        draw: c => {
          const p = c.p, m = nightCol(c); let s = '';
          for (let i = 0; i < 26; i++) s += C(34, 110 + i * 16, 1.4, p.tk);
          s += C(160, 236, 80, c.rad([[0, m, c.night ? .22 : .14], [1, m, 0]])) + crescent(160, 236, 42, m);
          s += P('M150 236q6 5 12 0', 'none', stroke(c.night ? '#0B1412' : '#fff', 2.2));
          s += T(196, 196, 'z', 14, p.tx3) + T(208, 182, 'z', 11, p.tx3);
          s += lantern(c, 140, 448, 1, SUB.maths, { letter: 'M', str: 10, a: .85 }) + T(160, 468, '7:00', 13, p.tx2) + L(196, 464, 210, 464, p.tx3, 1.2) + sun(222, 464, 3.5, p.gd);
          return s;
        },
      },
      {
        id: 'u2', name: 'Tomorrow, first', from: 'Apple\'s Sleep schedule: bedtime, wake-up, tomorrow',
        take: 'The night turns to tomorrow: a small arc with its first lantern hanging, and the alarm time in a chip. Nothing to answer means nothing to show from today.',
        draw: c => {
          const p = c.p; let s = P('M16 250Q150 150 284 250', 'none', stroke(c.night ? '#2F3E3A' : '#D4DBD7', 2));
          [[7 * 60, SUB.maths, 'M'], [10 * 60, SUB.polity, 'P'], [14 * 60, SUB.moon, '']].forEach(([m, col, l], i) => {
            const x = 40 + (m - 360) / 1080 * 220, y = 250 - 100 * (1 - Math.pow((x - 150) / 134, 2)) * 0.75;
            s += lantern(c, x, y + 26, i === 0 ? 1.3 : 0.95, col, { letter: l, str: 26, a: i === 0 ? 1 : .55, lit: i === 0 ? .4 : 0 });
          });
          s += chip(c, 150, 412, 96, sun(124, 412, 3.5, p.gd) + T(160, 416, '6:30', 13, p.tx, 'text-anchor="middle"'));
          return s;
        },
      },
      {
        id: 'u3', name: 'A rest day, kept', from: 'Duolingo\'s streak freeze: a rest day keeps the streak',
        take: 'A day with no study shows a frosted lantern with a snowflake: a rest day, not a failure. The week\'s dots underneath keep going, with today\'s as a small snowflake.',
        draw: c => {
          const p = c.p, ice = c.night ? '#9CC7E8' : '#7FB2D9'; let s = '';
          s += C(150, 250, 90, c.rad([[0, ice, .25], [1, ice, 0]]));
          s += lantern(c, 150, 196, 3.2, c.night ? '#1C3446' : '#E4F0F8', { str: 30, strCol: p.tx3 }) + snow(150, 238, 18, ice, 1.6);
          ['M', 'T', 'W', 'T', 'F', 'S', 'S'].forEach((d, i) => {
            const x = 60 + i * 30; s += T(x, 470, d, 9, p.tx3, 'text-anchor="middle"');
            s += i === 1 ? snow(x, 446, 7, ice, 1.2) : i < 1 ? C(x, 446, 6, p.em) : O(x, 446, 6, p.tk, 1.3);
          });
          return s;
        },
      },
      {
        id: 'u4', name: 'The honest line', from: 'Apple Health: an empty day still shows as a day',
        take: 'The day line as it really was: every half hour grey, last night\'s sleep in moon blue at the end. A small "0 h" and a hollow moon replace the big ✓ that says "done".',
        draw: c => {
          const p = c.p; let s = '';
          for (let i = 0; i < 30; i++) {
            const y = 96 + i * 15; s += R(40, y, 6, 11, 3, i > 25 ? SUB.moon : p.tk, i > 25 ? '' : 'opacity=".8"');
            if (i % 4 === 0) s += T(28, y + 9, String([7, 9, 11, 1, 3, 5, 7, 9][i / 4]), 8.5, p.tx3, 'text-anchor="end"');
          }
          s += crescent(210, 190, 24, 'none', false, stroke(p.tx3, 1.6));
          s += chip(c, 210, 260, 64, T(210, 264, '0 h', 13, p.tx2, 'text-anchor="middle"'));
          return s;
        },
      },
      {
        id: 'u5', name: 'Three slow breaths', from: 'Calm\'s Breathe and Apple\'s Mindfulness rings',
        take: 'Soft rings grow and shrink round the moon, three times, then rest. A quiet minute to end a day with nothing to check. The dots count the breaths.',
        draw: c => {
          const p = c.p, m = nightCol(c); let s = '';
          [118, 92, 66].forEach((r, i) => { s += C(150, 290, r, m, `opacity="${[.06, .1, .16][i]}"`); });
          s += crescent(150, 290, 26, m) + dots3(150, 456, p.tx3, 3);
          return s;
        },
      },
    ],
    art: [
      {
        id: 'a1', name: 'A nocturne', from: 'James McNeill Whistler, "Nocturne: Blue and Silver – Chelsea" (1871)',
        take: 'Blue-grey fog, the shape of a pier, one warm light far away and its reflection. A night with almost nothing in it can still be beautiful.',
        under: c => {
          const n = c.night;
          return R(0, 0, 300, 625, 0, c.lin(n ? [[0, '#0A1520'], [.55, '#1A2A36'], [1, '#0C141A']] : [[0, '#D6DEE2'], [.55, '#B4C2C9'], [1, '#C9D3D7']])) +
            R(0, 380, 300, 3, 0, n ? '#2A3B47' : '#9FB0B8', `filter="${c.blur(2)}"`);
        },
        draw: c => {
          const n = c.night, sil = n ? '#06101A' : '#7C8E98'; let s = '';
          s += P('M150 300h12v80h-12zM120 300h72v8h-72z', sil, 'opacity=".75"') + P('M40 372h50l4 8h-58z', sil, 'opacity=".5"');
          s += C(232, 364, 10, c.rad([[0, '#FFC978', .7], [1, '#FFC978', 0]])) + C(232, 364, 2, '#FFD99A');
          s += R(231, 384, 2, 70, 1, '#FFC978', `opacity=".35" filter="${c.blur(1.4)}"`);
          return s;
        },
      },
      {
        id: 'a2', name: 'Looking at the moon', from: 'Caspar David Friedrich, "Two Men Contemplating the Moon" (1819–20)',
        take: 'Bamboo in silhouette, a small figure on a rock, a thin moon and one star. The day is over and there is nothing left to do but look.',
        under: c => R(0, 0, 300, 625, 0, c.lin(c.night ? [[0, '#071012'], [.6, '#18282A'], [1, '#2A3530']] : [[0, '#E7E3D5'], [.6, '#D9D9CA'], [1, '#B9C2B6']])),
        draw: c => {
          const n = c.night, sil = n ? '#020504' : '#3E4A42'; let s = '';
          s += crescent(196, 200, 13, n ? '#F3EFD8' : '#F8F4E4') + C(226, 176, 1.8, n ? '#F3EFD8' : '#FFFFFF');
          for (let i = 0; i < 3; i++) { const x = 28 + i * 18; s += R(x, 160 + i * 30, 5, 470, 2.5, sil); for (let j = 0; j < 8; j++) s += L(x - 1, 200 + j * 50, x + 6, 200 + j * 50, sil, 2); }
          [[50, 170, -30], [70, 200, 25], [40, 240, -50], [80, 260, 35]].forEach(([x, y, r]) => { s += E2(x + 16, y, 18, 3.5, sil, `transform="rotate(${r} ${x} ${y})"`); });
          s += P('M84 625Q112 566 176 556Q240 550 276 604L284 625Z', sil) + C(184, 538, 4.5, sil) + P('M179 543h10l4 13h-18z', sil);
          return s;
        },
      },
      {
        id: 'a3', name: 'A lantern in the snow', from: 'Kawase Hasui, "Snow at Zōjō-ji Temple" (1922)',
        take: 'A stone lantern glows in falling snow. The woodblock calm turns "nothing today" into a quiet winter night.',
        under: c => R(0, 0, 300, 625, 0, c.lin(c.night ? [[0, '#0B1422'], [1, '#1D2A3A']] : [[0, '#CBD3DA'], [1, '#E9EDF0']])),
        draw: c => {
          const n = c.night, stone = n ? '#3B4552' : '#6E7783'; let s = '';
          s += P('M0 470Q150 440 300 470V625H0Z', n ? '#C9D3DE' : '#FFFFFF', 'opacity=".92"');
          s += R(140, 380, 20, 90, 3, stone) + R(122, 360, 56, 12, 3, stone) + R(128, 318, 44, 42, 3, stone) + P('M108 318L150 290L192 318Z', stone);
          s += P('M112 314Q150 280 188 314Q150 300 112 314Z', n ? '#E6ECF2' : '#FFFFFF');
          s += R(138, 328, 24, 22, 2, '#FFCC80') + C(150, 339, 34, c.rad([[0, '#FFCC80', .5], [1, '#FFCC80', 0]]));
          s += stars(80, 80, 600, 21, n ? '#E6ECF2' : '#FFFFFF', 1.6);
          return s;
        },
      },
      {
        id: 'a4', name: 'A field of stars', from: 'Vija Celmins, "Night Sky" drawings (1990s)',
        take: 'A dense, patient field of stars, drawn as if in graphite. An empty night becomes something to look at. A small hollow moon at the top, no ✓.',
        under: c => R(0, 0, 300, 625, 0, c.night ? '#000' : '#E9ECE8'),
        noHead: true,
        draw: c => stars(420, 50, 625, 33, c.night ? '#FFFFFF' : '#3F4743', 0.8) + crescent(150, 29, 9, 'none', false, stroke(c.p.tx2, 1.3)),
      },
      {
        id: 'a5', name: 'A paper lamp', from: 'Isamu Noguchi, Akari light sculptures (1951 onwards)',
        take: 'One tall paper lamp glows softly in the middle of the dark. No list, no zero: just a lamp left on for the evening.',
        draw: c => {
          const n = c.night; let s = C(150, 300, 130, c.rad([[0, '#FFD9A0', n ? .35 : .5], [1, '#FFD9A0', 0]]));
          s += R(118, 200, 64, 190, 30, n ? '#F6E2C0' : '#FFF6E6') ;
          for (let i = 0; i < 9; i++) s += P(`M120 ${214 + i * 20}q30 ${8} 60 0`, 'none', stroke('#D9BE92', 0.9, 'opacity=".7"'));
          s += L(150, 390, 150, 430, n ? '#5A4A38' : '#8A7356', 1.6) + P('M132 436h36l-6 8h-24z', n ? '#5A4A38' : '#8A7356');
          return s;
        },
      },
    ],
  };
  // A card whose desk photo is missing: five tiles.
  const tiles = [
    { id: 't1', name: 'Its letter', from: 'Gmail\'s letter avatars', draw: c => R(0, 0, 160, 110, 12, c.lin([[0, SUB.polity], [1, c.night ? '#1C2E3D' : '#B9CEE0']], 'x1="0" y1="0" x2="1" y2="1"')) + T(80, 70, 'P', 46, '#fff', 'text-anchor="middle" font-family="Georgia,serif" opacity=".75"') + T(10, 100, '10:30', 10, '#fff', 'opacity=".85"') },
    { id: 't2', name: 'The sky at that time', from: 'Apple Music\'s generated covers', draw: c => R(0, 0, 160, 110, 12, c.lin([[0, '#9FD0E8'], [1, '#E8F4EA']])) + C(124, 30, 9, '#FFF4C8') + P('M0 86Q40 76 80 84T160 80V110H0Z', '#7FB89A', 'opacity=".7"') + [16, 28, 40].map(x => R(x, 56, 3, 40, 1.5, '#4E8A6C', 'opacity=".7"')).join('') + T(150, 100, '10:30', 10, '#2E4A3E', 'text-anchor="end" opacity=".8"') },
    { id: 't3', name: 'A soft blur of colour', from: 'BlurHash placeholders (Wolt, Mastodon)', draw: c => { const b = c.blur(12); return R(0, 0, 160, 110, 12, c.night ? '#14201E' : '#E6EEEA') + C(46, 40, 34, SUB.polity, `filter="${b}" opacity=".8"`) + C(110, 70, 38, c.p.em, `filter="${b}" opacity=".6"`) + C(130, 24, 20, c.p.gd, `filter="${b}" opacity=".5"`); } },
    { id: 't4', name: 'What you said, instead', from: 'Voice-note bubbles (WhatsApp)', draw: c => R(0, 0, 160, 110, 12, c.night ? '#0E2A21' : '#E6F4EC') + mic(26, 55, 1.1, c.p.em) + Array.from({ length: 16 }, (_, k) => { const h = 6 + 22 * Math.abs(Math.sin(k * 1.7 + 0.4)); return R(44 + k * 7, 55 - h / 2, 3.5, h, 1.75, c.p.em, 'opacity=".75"'); }).join('') },
    { id: 't5', name: 'That block\'s lantern', from: 'Our own lanterns', draw: c => R(0, 0, 160, 110, 12, c.night ? '#0B1412' : '#EEF3EF') + lantern(c, 80, 30, 1.6, SUB.polity, { letter: 'P', str: 22, lit: .6 }) },
  ];

  // ================================================================= DESK PHOTOS: none yet
  const deskInk = c => c.night ? '#5F6F69' : '#9AA6A1';
  const deskTop = c => cloudOff(278, 29, 0.8, deskInk(c));
  const desk = {
    apps: [
      {
        id: 'u1', name: 'Viewfinder', from: 'Camera apps and Google Lens: the frame says what will appear',
        take: 'Four corner marks frame a line drawing of a desk: a book, a lamp, a small plant. That\'s what the photos will show. The round button takes a test photo now.',
        draw: c => {
          const k = deskInk(c), x0 = 40, y0 = 150, x1 = 260, y1 = 440; let s = deskTop(c);
          [[x0, y0, 1, 1], [x1, y0, -1, 1], [x0, y1, 1, -1], [x1, y1, -1, -1]].forEach(([x, y, dx, dy]) => { s += P(`M${x} ${y + dy * 22}V${y}H${x + dx * 22}`, 'none', stroke(k, 2.2)); });
          s += L(64, 380, 236, 380, k, 1.4) + R(84, 352, 60, 28, 3, 'none', stroke(k, 1.2)) + L(92, 362, 136, 362, k, 1, 'opacity=".6"') + L(92, 370, 126, 370, k, 1, 'opacity=".6"');
          s += L(200, 380, 200, 300, k, 1.3) + L(200, 300, 220, 286, k, 1.3) + P('M206 280l28 0l-8 -16l-14 0z', 'none', stroke(k, 1.2)) + sprout(168, 378, 0.8, k);
          s += O(150, 540, 26, k, 2) + C(150, 540, 19, k, 'opacity=".25"');
          return s;
        },
      },
      {
        id: 'u2', name: 'Contact sheet', from: 'Lightroom and Google Photos: placeholders the size of the real photos',
        take: 'Today as a grid of soft tiles, one for each half hour a photo will be taken, with its time. The next tile has a small pulsing dot.',
        draw: c => {
          const k = deskInk(c), tile = c.night ? '#0F1614' : '#E2E8E3'; let s = deskTop(c) + T(16, 80, 'Today', 12, c.night ? '#8FA39B' : '#5B6B64');
          ['9:00', '9:30', '10:00', '11:00', '11:30', '12:00', '3:00', '3:30', '4:00'].forEach((t, i) => {
            const x = 12 + (i % 3) * 94, y = 94 + Math.floor(i / 3) * 94;
            s += R(x, y, 88, 88, 10, tile, i > 2 ? 'opacity=".6"' : '') + T(x + 8, y + 80, t, 9, k);
            if (i === 0) s += C(x + 76, y + 12, 9, c.rad([[0, c.p.em, .5], [1, c.p.em, 0]])) + C(x + 76, y + 12, 3, c.p.em);
          });
          return s;
        },
      },
      {
        id: 'u3', name: 'Developing', from: 'Polaroid\'s app: the waiting is part of the photo',
        take: 'One instant photo, still milky, as if developing. When the first desk photo comes in it clears into it. The time is written underneath.',
        draw: c => {
          let s = deskTop(c);
          s += G('transform="rotate(-4 150 300)"', R(70, 170, 160, 196, 4, c.night ? '#E8E6DF' : '#FFFFFF', `filter="drop-shadow(0 2px 4px rgba(0,0,0,.18))"`) +
            R(80, 180, 140, 140, 2, c.lin([[0, '#C9CFCB'], [.6, '#B5C4BB'], [1, '#9FB4A8']], 'x1="0" y1="0" x2="1" y2="1"')) +
            R(80, 180, 140, 140, 2, c.lin([[0, '#fff', 0], [.5, '#fff', .45], [1, '#fff', 0]], 'x1="0" y1="0" x2="1" y2="1"')) +
            T(150, 350, '9:30', 14, '#7A8580', 'text-anchor="middle" font-style="italic" font-family="Georgia,serif"'));
          return s;
        },
      },
      {
        id: 'u4', name: 'How to stand the phone', from: 'Instagram\'s "Share your first photo": one picture of what to do',
        take: 'A small drawing, no words: the phone on a stand at the edge of the desk, its camera looking at the book. A ✓ appears once it sees the desk.',
        draw: c => {
          const k = deskInk(c); let s = deskTop(c);
          s += L(30, 400, 270, 400, k, 1.6) + R(196, 372, 56, 28, 3, 'none', stroke(k, 1.3));
          s += G('transform="rotate(-12 70 330)"', R(56, 270, 34, 64, 6, 'none', stroke(k, 1.8)) + C(73, 280, 2.2, k)) + P('M64 400L84 352L96 400', 'none', stroke(k, 1.4));
          s += P('M82 284L250 360L250 396Z', k, 'opacity=".12"') + L(82, 284, 250, 360, k, 1, 'stroke-dasharray="3 4" opacity=".7"');
          s += C(150, 480, 18, c.night ? '#0E2A21' : '#E6F4EC') + tick(150, 481, 1.1, c.p.em, 2);
          return s;
        },
      },
      {
        id: 'u5', name: 'Kept on this phone', from: 'Apple\'s privacy labels: privacy as a symbol, not a sentence',
        take: 'The phone with a lock in it, three empty dashed frames, and the cloud crossed out. Instead of the long line of text, the picture says the photos stay here.',
        draw: c => {
          const k = deskInk(c); let s = '';
          s += R(118, 170, 64, 116, 12, 'none', stroke(k, 2)) + lock(150, 226, 1.4, k);
          [0, 1, 2].forEach(i => { s += R(66 + i * 58, 340, 50, 50, 8, 'none', stroke(k, 1.3, 'stroke-dasharray="4 4"')); });
          s += cloudOff(150, 452, 1.4, k);
          return s;
        },
      },
    ],
    art: [
      {
        id: 'a1', name: 'An empty room with light', from: 'Vilhelm Hammershøi, "Sunbeams" (1900)',
        take: 'A quiet grey-green room where window light falls across an empty desk. The room isn\'t empty; it\'s waiting for you to sit down.',
        under: c => R(0, 0, 300, 625, 0, c.night ? '#0D100E' : '#C9CCC2'),
        draw: c => {
          const n = c.night, line = n ? '#1E2420' : '#AEB2A6'; let s = deskTop(c);
          s += R(0, 470, 300, 155, 0, n ? '#080A09' : '#B7BAAF') + R(30, 110, 100, 170, 2, n ? '#1A2420' : '#E6E6DA') + L(80, 110, 80, 280, line, 4) + L(30, 195, 130, 195, line, 4);
          s += P('M40 286L130 286L250 520L110 520Z', n ? '#9FB7D8' : '#F4F1E2', `opacity="${n ? .1 : .55}" filter="${c.blur(2)}"`);
          s += R(150, 400, 120, 8, 2, n ? '#2A322D' : '#8E8A7C') + R(160, 408, 6, 70, 2, n ? '#2A322D' : '#8E8A7C') + R(256, 408, 6, 70, 2, n ? '#2A322D' : '#8E8A7C');
          s += L(250, 120, 250, 470, line, 2) + L(290, 120, 290, 470, line, 2);
          return s;
        },
      },
      {
        id: 'a2', name: 'The shape of the desk', from: 'Rachel Whiteread, "House" (1993) and her plaster casts',
        take: 'The desk, the lamp and a stack of books as soft solid casts, like plaster. Negative space with a shape. The photos will be taken of exactly this.',
        draw: c => {
          const n = c.night, a = n ? '#2A2D2B' : '#FAF9F5', b = n ? '#1C1F1D' : '#E2E0D9', e = n ? '#353936' : '#D4D1C8'; let s = deskTop(c);
          s += P('M50 360l200 0l20 -22l-200 0z', b) + R(50, 360, 200, 22, 0, a) + R(60, 382, 18, 90, 0, a) + R(222, 382, 18, 90, 0, a) + R(78, 382, 6, 90, 0, e) + R(240, 382, 6, 90, 0, e);
          s += R(96, 312, 70, 14, 1, a) + R(100, 298, 62, 14, 1, b) + R(94, 326, 74, 12, 1, a);
          s += R(208, 270, 8, 68, 0, a) + P('M190 270h44l-8 -30h-28z', a) + P('M226 240l8 30h-6l-6 -30z', e);
          return s;
        },
      },
      {
        id: 'a3', name: 'The bright screen', from: 'Hiroshi Sugimoto, "Theaters" (1978 onwards)',
        take: 'A dark room with one glowing white screen: Sugimoto\'s film-long exposures. The empty album is that white screen, and your desk photos will play on it.',
        under: c => R(0, 0, 300, 625, 0, c.night ? '#030303' : '#262725'),
        draw: c => {
          let s = cloudOff(278, 29, 0.8, '#5F6F69');
          s += C(150, 250, 170, c.rad([[0, '#F4F4EE', .2], [1, '#F4F4EE', 0]])) + R(46, 180, 208, 130, 2, '#F4F4EE');
          s += P('M20 170Q150 120 280 170', 'none', stroke('#5A5A55', 1, 'opacity=".6"'));
          for (let r = 0; r < 4; r++) for (let k = 0; k < 9; k++) s += P(`M${16 + k * 31 + (r % 2) * 14} ${460 + r * 34}q14 -16 28 0`, '#0C0C0B', 'opacity=".95"');
          return s;
        },
      },
      {
        id: 'a4', name: 'Squares within squares', from: 'Josef Albers, "Homage to the Square" (1950–76)',
        take: 'Three nested green squares, calm and still, with a faint camera at the centre. The first desk photo fills the inner square; the next ones step outwards.',
        draw: c => {
          const n = c.night, cols = n ? ['#0E1F18', '#173326', '#22503A'] : ['#D3E6D9', '#A9CDB8', '#7DB395']; let s = deskTop(c);
          s += R(40, 170, 220, 220, 0, cols[0]) + R(70, 216, 160, 160, 0, cols[1]) + R(100, 262, 100, 100, 0, cols[2]) + cam(150, 312, 1.2, n ? '#3E7A5C' : '#5E9A7C');
          return s;
        },
      },
      {
        id: 'a5', name: 'An alcove for one scroll', from: 'The tokonoma, the alcove of a Japanese tea room',
        take: 'An alcove made to show one thing at a time: a hanging scroll with a single stroke of bamboo, a small vase below. Each desk photo hangs here in turn.',
        draw: c => {
          const n = c.night, wall = n ? '#121614' : '#EAE6DC', inner = n ? '#0A0C0B' : '#DCD6C8', wood = n ? '#3A2E22' : '#8B6B4A'; let s = deskTop(c);
          s += R(40, 120, 220, 380, 0, wall) + R(62, 140, 176, 340, 0, inner) + R(40, 120, 14, 380, 0, wood) + R(40, 480, 220, 20, 0, wood);
          s += R(118, 160, 64, 210, 2, n ? '#D8D0BC' : '#F8F4EA') + R(114, 156, 72, 6, 2, wood) + R(114, 368, 72, 6, 2, wood);
          s += P('M150 350C146 300 152 240 150 190', 'none', stroke(n ? '#3A4A40' : '#2E3A35', 3)) + E2(160, 216, 14, 3, n ? '#3A4A40' : '#2E3A35', 'transform="rotate(-30 150 216)"');
          s += P('M196 478c-6 -14 -6 -26 0 -30h12c6 4 6 16 0 30z', n ? '#4A5248' : '#A8B2A0') + L(202, 448, 210, 410, n ? '#5FD1A0' : '#34B082', 1.4);
          return s;
        },
      },
    ],
  };

  // ================================================================= HABIT ANALYTICS: the first day
  const aCard = (c, y, h) => R(12, y, 276, h, 18, card(c), c.night ? '' : `stroke="${c.p.ln}"`);
  const analytics = {
    apps: [
      {
        id: 'u1', name: 'Sample, ghosted', from: 'Strava and Stripe: dashboards show sample data first',
        take: 'Every card shows what it will look like, drawn faint and dashed from a made-up week, with a small ◌ in the corner so it\'s clearly a sample. Your first block replaces it.',
        draw: c => {
          const p = c.p; let s = aCard(c, 108, 112) + aCard(c, 232, 96) + aCard(c, 340, 96) + aCard(c, 448, 96);
          s += G('opacity=".5"', O(62, 164, 30, p.tk, 6, 'stroke-dasharray="6 5"') + P(arc(62, 164, 30, 0, 200), 'none', stroke(p.em, 6, 'stroke-dasharray="6 5"')) +
            skel(c, 110, 150, 90, 14) + skel(c, 110, 174, 60, 8) +
            Array.from({ length: 30 }, (_, i) => R(24 + i * 8.6, 270, 6, 24, 2, [3, 4, 5, 9, 10, 15, 16, 17, 22, 23].includes(i) ? p.em : p.tk, 'stroke-dasharray="2 2"')).join('') +
            [[24, 120, SUB.polity], [144, 70, SUB.maths], [214, 50, SUB.hist]].map(([x, w, col]) => R(x, 384, w, 10, 5, col)).join('') +
            Array.from({ length: 7 }, (_, i) => R(30 + i * 36, 520 - [20, 34, 28, 40, 16, 30, 24][i], 18, [20, 34, 28, 40, 16, 30, 24][i], 3, p.em)).join(''));
          [[108], [232], [340], [448]].forEach(([y]) => { s += O(272, y + 14, 5, p.tx3, 1, 'stroke-dasharray="2 2"'); });
          return s;
        },
      },
      {
        id: 'u2', name: 'Getting to know you', from: 'Oura\'s "calibrating" for the first days',
        take: 'One ring fills over your first three days. The cards below wait as soft outlines with a small lock until there\'s enough to show.',
        draw: c => {
          const p = c.p; let s = O(150, 200, 56, p.tk, 7) + P(arc(150, 200, 56, 0, 120), 'none', stroke(p.em, 7));
          s += T(150, 206, '1 / 3', 16, p.tx, 'text-anchor="middle" font-weight="300"');
          s += C(132, 286, 4, p.em) + O(150, 286, 4, p.tk, 1.3) + O(168, 286, 4, p.tk, 1.3);
          [324, 404, 484].forEach(y => { s += R(12, y, 276, 68, 18, 'none', stroke(p.tk, 1.3, 'stroke-dasharray="6 6"')) + lock(150, y + 32, 1, p.tx3); });
          return s;
        },
      },
      {
        id: 'u3', name: 'Just today', from: 'Apple Health\'s summary: cards with nothing in them stay hidden',
        take: 'Only the Today card: the plant at zero and the next lantern with its time. The other cards appear once they have something to say. A soft hill line keeps the bottom from being bare.',
        draw: c => {
          const p = c.p; let s = aCard(c, 108, 150);
          s += O(70, 183, 36, p.tk, 6) + sprout(70, 194, 1.3, p.em) + T(130, 178, '0 h 00', 24, p.tx, 'font-weight="300"');
          s += lantern(c, 140, 204, 0.8, SUB.polity, { letter: 'P', str: 6 }) + T(158, 222, '9:00', 12, p.tx2);
          s += P('M0 560Q80 520 160 548T300 536V625H0Z', c.night ? '#0B1412' : '#E3ECE6');
          return s;
        },
      },
      {
        id: 'u4', name: 'A week of seeds', from: 'GitHub\'s contribution squares and Forest\'s tag stats',
        take: 'Seven seeds for the week, today\'s glowing. Each day that has study sprouts its seed. Under them, today\'s ring, waiting at zero.',
        draw: c => {
          const p = c.p; let s = aCard(c, 108, 96);
          ['M', 'T', 'W', 'T', 'F', 'S', 'S'].forEach((d, i) => {
            const x = 42 + i * 36;
            if (i === 1) s += C(x, 146, 15, c.rad([[0, p.em, .45], [1, p.em, 0]]));
            s += E2(x, 146, 6, 8, i === 1 ? p.em : 'none', i === 1 ? '' : stroke(p.tk, 1.4)) + T(x, 184, d, 9, i === 1 ? p.tx : p.tx3, 'text-anchor="middle"');
          });
          s += aCard(c, 220, 130) + O(70, 285, 34, p.tk, 6) + T(70, 290, '0', 13, p.tx2, 'text-anchor="middle"') + skel(c, 122, 274, 100, 12) + skel(c, 122, 294, 60, 8);
          return s;
        },
      },
      {
        id: 'u5', name: 'The plan as an outline', from: 'Apple Fitness rings: the goal is drawn before it is met',
        take: 'Today\'s planned blocks are drawn as dashed outlines in their colours, on the half-hour strip and as a dashed ring. What you study fills them in.',
        draw: c => {
          const p = c.p; let s = aCard(c, 108, 130) + aCard(c, 250, 110);
          s += O(70, 173, 38, p.tk, 6) + P(arc(70, 173, 38, 0, 260), 'none', stroke(p.em, 6, 'stroke-dasharray="5 5" opacity=".6"'));
          s += T(124, 170, '0', 24, p.tx, 'font-weight="300"') + T(142, 170, '/ 5 h', 13, p.tx3);
          for (let i = 0; i < 30; i++) {
            const m = 420 + i * 30, col = m >= 540 && m < 630 ? SUB.polity : m >= 660 && m < 750 ? SUB.maths : m >= 900 && m < 990 ? SUB.hist : null;
            s += R(24 + i * 8.6, 290, 6, 26, 2, 'none', stroke(col || p.tk, 1.1, col ? 'stroke-dasharray="2 1.5"' : ''));
          }
          return s;
        },
      },
    ],
    art: [
      {
        id: 'a1', name: 'A climber at the foot', from: 'Katsushika Hokusai, "Fine Wind, Clear Morning" (Red Fuji, c. 1830)',
        take: 'The whole mountain, and one tiny climber at its foot with a dotted path up. Day one is the start of a long view, and it links to the Mountain.',
        draw: c => {
          const n = c.night, m = n ? '#5A2E28' : '#C8644E', snowC = n ? '#D8DCE0' : '#FFFFFF'; let s = '';
          s += P('M150 520L30 520Q100 400 130 230Q150 200 170 230Q200 400 270 520Z', 'none') + P('M20 540Q100 420 132 236Q150 210 168 236Q200 420 280 540Z', m);
          s += P('M132 236Q150 210 168 236L178 290Q170 276 160 290Q150 270 140 288Q130 276 122 290Z', snowC);
          s += [[0, 150], [20, 135], [40, 160]].map(([d, y]) => P(`M${10 + d * 2} ${y}q30 -10 60 0t60 0`, 'none', stroke(n ? '#3A4A50' : '#D9E3E8', 3))).join('');
          s += P('M60 536Q90 470 118 420T150 300', 'none', stroke(snowC, 1.4, 'stroke-dasharray="1 5" opacity=".8"'));
          s += C(60, 528, 3, c.p.gd) + L(60, 531, 60, 538, c.p.gd, 2);
          return s;
        },
      },
      {
        id: 'a2', name: 'Colour cells by chance', from: 'Ellsworth Kelly, "Spectrum Colors Arranged by Chance" (1951–53)',
        take: 'A grid of small empty squares, one per day. Each day takes the colour of its main subject. Today, the first square has its colour.',
        draw: c => {
          const p = c.p; let s = '';
          for (let r = 0; r < 8; r++) for (let k = 0; k < 7; k++) { const i = r * 7 + k; s += R(30 + k * 35, 130 + r * 52, 30, 46, 2, i === 0 ? SUB.polity : p.tk, i === 0 ? '' : 'opacity=".55"'); }
          return s;
        },
      },
      {
        id: 'a3', name: 'Drawn in pencil first', from: 'Sol LeWitt, wall drawings made from written instructions (1968 onwards)',
        take: 'The charts appear first as faint pencil lines, arcs and bars, like LeWitt\'s drawings before they\'re filled. Your study inks them in.',
        draw: c => {
          const k = c.p.tx3; let s = '';
          for (let i = 1; i < 9; i++) s += P(arc(30, 520, i * 26, 0, 90), 'none', stroke(k, 0.6, 'opacity=".55"'));
          for (let i = 0; i < 10; i++) s += L(160 + i * 12, 300, 160 + i * 12, 520, k, 0.6, 'opacity=".5"');
          for (let i = 0; i < 12; i++) s += L(30, 120 + i * 13, 270, 120 + i * 13, k, 0.5, 'opacity=".45"');
          for (let i = 0; i < 10; i++) s += L(30 + i * 24, 300, 30 + i * 24 + 100, 200, k, 0.5, 'opacity=".35"');
          return s;
        },
      },
      {
        id: 'a4', name: 'One leaf laid down', from: 'Andy Goldsworthy, leaf lines and cairns (1980s onwards)',
        take: 'One real leaf on the ground, then faint outlines of the leaves to come, curving in a line. Each day of study lays one more.',
        draw: c => {
          const n = c.night, ground = n ? '#0B0F0D' : '#E7E4DA'; let s = R(0, 110, 300, 515, 0, ground);
          const pts = Array.from({ length: 12 }, (_, i) => { const t = i / 11; return [60 + 190 * t, 480 - 300 * t + 50 * Math.sin(t * 5)]; });
          pts.forEach(([x, y], i) => { const r = -40 + i * 8; s += E2(x, y, 16, 7, i === 0 ? (n ? '#C9763A' : '#D9822E') : 'none', `transform="rotate(${r} ${f(x)} ${f(y)})" ${i === 0 ? '' : stroke(c.p.tx3, 0.9, 'stroke-dasharray="2 3"')}`); });
          return s;
        },
      },
      {
        id: 'a5', name: 'One stalk of bamboo', from: 'Wu Zhen, "Bamboo" album leaves (Yuan dynasty, 14th c.)',
        take: 'A single bamboo stalk in ink, lots of empty paper, a small red seal. Each subject you study adds a stalk until the page is a grove.',
        draw: c => {
          const ink = c.ink; let s = '';
          for (let i = 0; i < 7; i++) s += P(`M${118 + i * 4} ${540 - i * 58}l2 -54`, 'none', stroke(ink, 7 - i * 0.5, 'opacity=".85"')) + L(112 + i * 4, 540 - i * 58 - 1, 128 + i * 4, 540 - i * 58 - 3, ink, 2);
          [[140, 220, -25], [146, 232, 15], [134, 300, -50], [150, 180, 30]].forEach(([x, y, r]) => { s += P(`M${x} ${y}q22 -6 46 -2q-22 8 -46 2z`, ink, `transform="rotate(${r} ${x} ${y})" opacity=".8"`); });
          s += R(236, 520, 18, 18, 2, c.p.co, 'opacity=".85"');
          return s;
        },
      },
    ],
  };

  const ALL = { schedule, check, night, desk, analytics };

  // ---------------------------------------------------------------- the page
  function cardHtml(screen, o, n, title) {
    return `<article class="opt" data-item="${screen}-${o.id}" data-title="${esc(title)} · ${n} · ${esc(o.name)}">
      <div class="phone ph" data-s="${screen}" data-o="${o.id}"></div>
      <h3>${n} · ${esc(o.name)}</h3>
      <p class="from">${esc(o.from)}</p>
      <p class="take">${esc(o.take)}</p>
      <div class="act"><button data-close>✓ This one</button><textarea data-comment placeholder="Change something…"></textarea></div>
    </article>`;
  }
  function paint() {
    document.querySelectorAll('.ph').forEach(el => {
      const s = ALL[el.dataset.s], o = [...s.apps, ...s.art].find(x => x.id === el.dataset.o);
      el.innerHTML = phone(el.dataset.s, o);
    });
    document.querySelectorAll('.tile').forEach(el => {
      const o = tiles.find(t => t.id === el.dataset.o), c = ctx();
      const body = o.draw(c);
      el.innerHTML = `<svg viewBox="0 0 160 110" xmlns="http://www.w3.org/2000/svg" font-family="system-ui,sans-serif"><defs>${c.defs.join('')}</defs>${body}</svg>`;
    });
    document.querySelectorAll('img[data-t]').forEach(i => { const s = i.dataset.t.replace('%', Kit.theme()); if (i.getAttribute('src') !== s) i.src = s; });
  }
  function mount(screen, title) {
    const s = ALL[screen];
    document.getElementById('apps').innerHTML = s.apps.map((o, i) => cardHtml(screen, o, i + 1, title)).join('');
    document.getElementById('art').innerHTML = s.art.map((o, i) => cardHtml(screen, o, i + 6, title)).join('');
    const tl = document.getElementById('tiles');
    if (tl) tl.innerHTML = tiles.map(o => `<article class="topt" data-item="tile-${o.id}" data-title="${esc(title)} · photo missing · ${esc(o.name)}"><div class="tile" data-o="${o.id}"></div><h3>${esc(o.name)}</h3><p class="from">${esc(o.from)}</p><div class="act"><button data-close>✓ This one</button></div></article>`).join('');
    paint();
    window.addEventListener('themechange', paint);
  }
  return { mount, ALL, phone, tiles };
})();
