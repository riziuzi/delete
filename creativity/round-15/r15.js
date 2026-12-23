// Round 15: shared drawing helpers: the home's sky at any minute (the app's own colours and keys, round 14's
// smoother evening), paper grain, a phone frame, the desk photos, and the small glyphs the mocks use.
const R15 = (() => {
  const f = n => +(+n).toFixed(1);
  const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;');
  const hex = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16));
  const toHex = c => '#' + c.map(v => Math.round(Math.max(0, Math.min(255, v))).toString(16).padStart(2, '0')).join('');
  const mix = (a, b, t) => { const A = hex(a), B = hex(b); return toHex(A.map((v, i) => v + (B[i] - v) * t)); };
  const lum = h => { const [r, g, b] = hex(h).map(v => v / 255); return 0.2126 * r + 0.7152 * g + 0.0722 * b; };

  // ---------------------------------------------------------------- the home's sky (LanternSky.kt, round 14)
  const IdleTop = '#3FB888', IdleBottom = '#2BA379', NightTop = '#1F4A52', NightBottom = '#14323A';
  const DawnTop = mix(IdleTop, '#FFC7A0', .38), DawnBottom = mix(IdleBottom, '#FFE2B5', .18);
  const GoldTop = mix(IdleTop, '#FFB061', .42), GoldBottom = mix(IdleBottom, '#FF9D66', .2);
  const DuskTop = mix(NightTop, '#8A78B8', .45), DuskBottom = mix(NightBottom, '#5B4E7A', .3);
  const RoseTop = mix(GoldTop, DuskTop, .45), RoseBottom = mix(GoldBottom, DuskBottom, .4);
  const KEYS = [
    [0, NightTop, NightBottom], [270, NightTop, NightBottom],
    [330, mix(NightTop, DuskTop, .55), mix(NightBottom, DuskBottom, .55)], [390, DawnTop, DawnBottom],
    [450, mix(DawnTop, IdleTop, .6), mix(DawnBottom, IdleBottom, .6)], [540, IdleTop, IdleBottom], [960, IdleTop, IdleBottom],
    [1050, mix(IdleTop, GoldTop, .5), mix(IdleBottom, GoldBottom, .5)], [1110, GoldTop, GoldBottom], [1160, RoseTop, RoseBottom],
    [1210, DuskTop, DuskBottom], [1260, mix(DuskTop, NightTop, .55), mix(DuskBottom, NightBottom, .55)],
    [1320, NightTop, NightBottom], [1440, NightTop, NightBottom],
  ];
  function raw(m) {
    m = ((m % 1440) + 1440) % 1440;
    let i = 0; while (i < KEYS.length - 2 && KEYS[i + 1][0] <= m) i++;
    const [m0, t0, b0] = KEYS[i], [m1, t1, b1] = KEYS[i + 1], t = (m - m0) / (m1 - m0);
    return [hex(mix(t0, t1, t)), hex(mix(b0, b1, t))];
  }
  // Softened over 50 minutes, like the app's table.
  function sky(m) {
    const acc = [[0, 0, 0], [0, 0, 0]]; let n = 0;
    for (let d = -25; d <= 25; d += 5) { const [a, b] = raw(m + d); a.forEach((v, i) => acc[0][i] += v); b.forEach((v, i) => acc[1][i] += v); n++; }
    return [toHex(acc[0].map(v => v / n)), toHex(acc[1].map(v => v / n))];
  }
  const nightness = m => { m = ((m % 1440) + 1440) % 1440; const e = x => { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); };
    return m < 285 ? 1 : m < 435 ? 1 - e((m - 285) / 150) : m < 1110 ? 0 : m < 1290 ? e((m - 1110) / 180) : 1; };
  const clock = m => { m = Math.round(((m % 1440) + 1440) % 1440); const h = Math.floor(m / 60), mm = m % 60; return `${(h % 12) || 12}:${String(mm).padStart(2, '0')} ${h < 12 ? 'am' : 'pm'}`; };

  // ---------------------------------------------------------------- an SVG under construction
  let N = 0;
  function ctx(p) {
    const n = ++N, defs = []; let k = 0;
    const id = () => `r${n}_${k++}`;
    const stops = s => s.map(([o, col, a]) => `<stop offset="${o}" stop-color="${col}" stop-opacity="${a ?? 1}"/>`).join('');
    return {
      p, night: p.night, defs, id,
      lin(s, at = 'x1="0" y1="0" x2="0" y2="1"') { const i = id(); defs.push(`<linearGradient id="${i}" ${at}>${stops(s)}</linearGradient>`); return `url(#${i})`; },
      rad(s, at = 'cx="50%" cy="50%" r="50%"') { const i = id(); defs.push(`<radialGradient id="${i}" ${at}>${stops(s)}</radialGradient>`); return `url(#${i})`; },
      blur(sd) { const i = id(); defs.push(`<filter id="${i}" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="${sd}"/></filter>`); return `url(#${i})`; },
      // Film grain: grey noise at [a] opacity, [fq] fine or coarse.
      grain(a = .08, fq = .9, seed = 3) { const i = id(); defs.push(`<filter id="${i}" x="0" y="0" width="100%" height="100%"><feTurbulence type="fractalNoise" baseFrequency="${fq}" numOctaves="2" seed="${seed}" stitchTiles="stitch"/><feColorMatrix type="saturate" values="0"/><feComponentTransfer><feFuncA type="table" tableValues="0 ${a}"/></feComponentTransfer></filter>`); return `url(#${i})`; },
      // Rough edges: a shape pushed about by noise (watercolour, paper cut, print).
      rough(scale = 3, fq = .04, seed = 2) { const i = id(); defs.push(`<filter id="${i}" x="-10%" y="-10%" width="120%" height="120%"><feTurbulence type="fractalNoise" baseFrequency="${fq}" numOctaves="3" seed="${seed}"/><feDisplacementMap in="SourceGraphic" scale="${scale}" xChannelSelector="R" yChannelSelector="G"/></filter>`); return `url(#${i})`; },
    };
  }

  // ---------------------------------------------------------------- primitives
  const T = (x, y, s, size, fill, a = '') => `<text x="${f(x)}" y="${f(y)}" font-size="${size}" fill="${fill}" ${a}>${esc(s)}</text>`;
  const L = (x1, y1, x2, y2, st, w = 1, a = '') => `<line x1="${f(x1)}" y1="${f(y1)}" x2="${f(x2)}" y2="${f(y2)}" stroke="${st}" stroke-width="${f(w)}" stroke-linecap="round" ${a}/>`;
  const C = (cx, cy, r, fill, a = '') => `<circle cx="${f(cx)}" cy="${f(cy)}" r="${f(r)}" fill="${fill}" ${a}/>`;
  const Rr = (x, y, w, h, rx, fill, a = '') => `<rect x="${f(x)}" y="${f(y)}" width="${f(w)}" height="${f(h)}" rx="${f(rx)}" fill="${fill}" ${a}/>`;
  const P = (d, fill, a = '') => `<path d="${d}" fill="${fill}" ${a}/>`;
  const G = (a, inner) => `<g ${a}>${inner}</g>`;
  const O = (cx, cy, r, st, w = 1, a = '') => C(cx, cy, r, 'none', `stroke="${st}" stroke-width="${f(w)}" ${a}`);
  const E2 = (cx, cy, rx, ry, fill, a = '') => `<ellipse cx="${f(cx)}" cy="${f(cy)}" rx="${f(rx)}" ry="${f(ry)}" fill="${fill}" ${a}/>`;
  const stroke = (col, w, extra = '') => `stroke="${col}" stroke-width="${f(w)}" stroke-linecap="round" stroke-linejoin="round" ${extra}`;

  const burger = (x, y, col) => [0, 5.5, 11].map(d => L(x, y + d, x + 16, y + d, col, 1.8)).join('');
  const plus = (x, y, s, col, w = 1.6) => L(x - 5 * s, y, x + 5 * s, y, col, w * s) + L(x, y - 5 * s, x, y + 5 * s, col, w * s);
  const tick = (x, y, s, col, w = 1.6) => P(`M${f(x - 5 * s)} ${f(y)}l${f(3.5 * s)} ${f(3.5 * s)}l${f(6.5 * s)} ${f(-7 * s)}`, 'none', stroke(col, w * s));
  const cross = (x, y, s, col, w = 1.6) => L(x - 4 * s, y - 4 * s, x + 4 * s, y + 4 * s, col, w * s) + L(x + 4 * s, y - 4 * s, x - 4 * s, y + 4 * s, col, w * s);
  const crescent = (cx, cy, r, col, a = '') =>
    P(`M${f(cx)} ${f(cy - r)}A${f(r)} ${f(r)} 0 0 0 ${f(cx)} ${f(cy + r)}A${f(r * 1.25)} ${f(r * 1.25)} 0 0 1 ${f(cx)} ${f(cy - r)}Z`, col, `transform="rotate(-25 ${f(cx)} ${f(cy)})" ${a}`);
  const sprout = (x, y, s, col, a = '') => G(a,
    P(`M${f(x)} ${f(y)}q${f(-1 * s)} ${f(-9 * s)} 0 ${f(-16 * s)}`, 'none', stroke(col, 1.6 * s)) +
    P(`M${f(x)} ${f(y - 10 * s)}c${f(-3 * s)} ${f(-6 * s)} ${f(-10 * s)} ${f(-6 * s)} ${f(-12 * s)} ${f(-3 * s)}c${f(4 * s)} ${f(4 * s)} ${f(9 * s)} ${f(5 * s)} ${f(12 * s)} ${f(3 * s)}z`, col) +
    P(`M${f(x)} ${f(y - 15 * s)}c${f(3 * s)} ${f(-6 * s)} ${f(9 * s)} ${f(-7 * s)} ${f(12 * s)} ${f(-5 * s)}c${f(-3 * s)} ${f(5 * s)} ${f(-8 * s)} ${f(7 * s)} ${f(-12 * s)} ${f(5 * s)}z`, col));
  const cam = (x, y, s, col, w = 1.4) => Rr(x - 8 * s, y - 5 * s, 16 * s, 11 * s, 2.5 * s, 'none', stroke(col, w * s)) + O(x, y + 0.5 * s, 3.2 * s, col, w * s) + Rr(x - 3.5 * s, y - 7.5 * s, 7 * s, 2.5 * s, 1 * s, col);
  const mic = (x, y, s, col, w = 1.4) => Rr(x - 3 * s, y - 7 * s, 6 * s, 10 * s, 3 * s, 'none', stroke(col, w * s)) +
    P(`M${f(x - 5.5 * s)} ${f(y)}a${f(5.5 * s)} ${f(5.5 * s)} 0 0 0 ${f(11 * s)} 0`, 'none', stroke(col, w * s)) + L(x, y + 5.5 * s, x, y + 8.5 * s, col, w * s);
  const coin = (x, y, r, col = '#E5B84B') => C(x, y, r, col) + O(x, y, r * 0.66, 'rgba(0,0,0,.18)', r * 0.18);

  // A paper lantern; y = the top of its body.
  function lantern(c, x, y, s, col, o = {}) {
    const w = 20 * s, h = 26 * s, cy = y + h / 2, lac = o.lacquer || '#7A4A3A';
    let g = '';
    if (o.str !== 0) g += L(x, y - (o.str ?? 14) * s, x, y, o.strCol || 'rgba(255,255,255,.6)', 0.8 * s);
    if (o.lit) g += C(x, cy, w * 1.8, c.rad([[0, o.glow || '#FFD98A', 0.55 * o.lit], [1, o.glow || '#FFD98A', 0]]));
    g += Rr(x - w * 0.27, y - 1.5 * s, w * 0.54, 3 * s, s, lac);
    if (o.ghost) g += E2(x, cy, w / 2, h / 2, o.fill || 'none', stroke(col, 1.1 * s, `stroke-dasharray="${f(2.6 * s)} ${f(2.8 * s)}"`));
    else {
      g += E2(x, cy, w / 2, h / 2, col) + E2(x, cy, w * 0.22, h / 2, 'none', `stroke="rgba(0,0,0,.14)" stroke-width="${f(0.8 * s)}"`);
      g += E2(x - w * 0.17, cy - h * 0.12, w * 0.11, h * 0.25, '#fff', `opacity="${o.lit ? .45 : .22}"`);
    }
    g += Rr(x - w * 0.22, y + h - 1.5 * s, w * 0.44, 3 * s, s, lac);
    if (o.letter) g += T(x, cy + 3.2 * s, o.letter, 9 * s, 'rgba(0,0,0,.42)', 'text-anchor="middle" font-family="Georgia,serif"');
    return g;
  }

  // ---------------------------------------------------------------- a desk photo (round 11), seeded
  function rnd(seed) { let s = (seed * 9301 + 49297) % 233280; return () => (s = (s * 9301 + 49297) % 233280) / 233280; }
  let pid = 0;
  function photo(seed, kind = 'yes', w = 54, h = 72, extra = '') {
    const r = rnd(seed + 7), id = 'ph' + (pid++);
    const walls = [['#d8d2c4', '#b9b1a0'], ['#cdd6d2', '#a9b6b0'], ['#d6cfc8', '#b3a79d'], ['#c9d0d9', '#a4adb9']];
    const [w1, w2] = walls[Math.floor(r() * walls.length)];
    const shirts = ['#5b6f8a', '#7a5c4f', '#4f6b5a', '#8a8f96', '#6b5b7a', '#3f5566'];
    const skins = ['#c99b7a', '#a57a5c', '#e0b896', '#8c6248'];
    const shirt = shirts[Math.floor(r() * shirts.length)], skin = skins[Math.floor(r() * skins.length)];
    const dx = (r() - .5) * 10, tilt = (r() - .5) * 8;
    const win = r() > .5 ? `<rect x="${f(6 + r() * 10)}" y="${f(6 + r() * 6)}" width="${f(16 + r() * 8)}" height="${f(20 + r() * 6)}" rx="1.5" fill="#f4f1ea" opacity=".75"/><rect x="0" y="0" width="60" height="80" fill="url(#lt${id})"/>`
      : `<rect x="${f(34 + r() * 8)}" y="10" width="20" height="3" fill="#8b7a66" opacity=".55"/><rect x="${f(36 + r() * 8)}" y="4" width="4" height="6" fill="#6f8f7a" opacity=".6"/><rect x="${f(41 + r() * 8)}" y="5" width="3" height="5" fill="#b0705a" opacity=".6"/>`;
    const person = `<g transform="translate(${f(dx)} 0) rotate(${f(tilt)} 30 60)"><path d="M6 84 C8 62 18 56 30 56 C42 56 52 62 54 84 Z" fill="${shirt}"/><rect x="26.5" y="46" width="7" height="12" rx="3" fill="${skin}" opacity=".92"/><ellipse cx="30" cy="38" rx="10.5" ry="12.5" fill="${skin}"/><path d="M19.4 37 C18 24 24 22.5 30 22.5 C37 22.5 42 25 40.6 37 C39 30 35 28.5 30 28.5 C25 28.5 21 30 19.4 37 Z" fill="#2b2420"/><ellipse cx="26" cy="39" rx="1.1" ry=".8" fill="#2b2420" opacity=".6"/><ellipse cx="34" cy="39" rx="1.1" ry=".8" fill="#2b2420" opacity=".6"/></g>`;
    const chair = `<rect x="${f(17 + dx)}" y="44" width="26" height="40" rx="7" fill="#3b3f42" opacity=".85"/><rect x="${f(20 + dx)}" y="47" width="20" height="30" rx="5" fill="#4a5054" opacity=".6"/>`;
    const dark = kind === 'dark' ? `<rect width="60" height="80" fill="#05080a" opacity=".86"/>` : '';
    return `<svg width="${w}" height="${h}" viewBox="0 0 60 80" preserveAspectRatio="xMidYMid slice" ${extra}><defs><linearGradient id="wl${id}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${w1}"/><stop offset="1" stop-color="${w2}"/></linearGradient><radialGradient id="lt${id}" cx=".2" cy=".15" r=".8"><stop offset="0" stop-color="#fff8e6" stop-opacity=".45"/><stop offset="1" stop-color="#fff8e6" stop-opacity="0"/></radialGradient></defs><rect width="60" height="80" fill="url(#wl${id})"/>${win}${kind === 'no' ? chair : person}<rect x="-2" y="74" width="64" height="8" fill="#000" opacity=".12"/>${dark}</svg>`;
  }

  // A phone-sized SVG (300 × 625).
  const svg = (c, bg, body) => `<svg viewBox="0 0 300 625" xmlns="http://www.w3.org/2000/svg" font-family="system-ui,-apple-system,'Segoe UI',Roboto,sans-serif" role="img"><defs>${c.defs.join('')}</defs><rect width="300" height="625" fill="${bg}"/>${body}</svg>`;

  return { f, esc, hex, toHex, mix, lum, sky, nightness, clock, ctx, T, L, C, Rr, P, G, O, E2, stroke, burger, plus, tick, cross, crescent, sprout, cam, mic, coin, lantern, photo, rnd, svg };
})();
