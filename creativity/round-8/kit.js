// Shared helpers for the round-8 pages: canvas loops, noise, real app plates, picks and comments.
const Kit = (() => {
  function hash(n) { const s = Math.sin(n * 127.1 + 311.7) * 43758.5453; return s - Math.floor(s); }
  function noise(x) { const i = Math.floor(x), f = x - i, u = f * f * (3 - 2 * f); return hash(i) * (1 - u) + hash(i + 1) * u; }
  function rng(seed) { let s = seed >>> 0 || 1; return () => ((s = (s * 1664525 + 1013904223) >>> 0) / 4294967296); }
  const clamp = (v, a = 0, b = 1) => Math.max(a, Math.min(b, v));
  const ease = t => t < .5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
  const easeOut = t => 1 - Math.pow(1 - t, 3);
  const lerp = (a, b, t) => a + (b - a) * t;
  const smooth = (a, b, dt, k) => a + (b - a) * (1 - Math.exp(-dt * k));

  // A canvas that animates only while on screen. ?t=8 starts it 8 s in (for screenshots).
  function loop(canvas, draw) {
    const ctx = canvas.getContext('2d');
    const T0 = parseFloat(new URLSearchParams(location.search).get('t')) || 0;
    let visible = false, start = performance.now() - T0 * 1000, last = performance.now(), raf = 0;
    const st = { t: 0, dt: 0, w: 0, h: 0, u: 1, ctx, canvas };
    function size() {
      const r = canvas.getBoundingClientRect(), d = Math.min(window.devicePixelRatio || 1, 2.5);
      if (!r.width) return;
      canvas.width = Math.round(r.width * d); canvas.height = Math.round(r.height * d);
      ctx.setTransform(d, 0, 0, d, 0, 0); st.w = r.width; st.h = r.height; st.u = r.width / 300;
    }
    function frame(now) {
      raf = 0; if (!visible) return;
      st.dt = Math.min(0.05, (now - last) / 1000); last = now; st.t = (now - start) / 1000;
      ctx.save(); draw(st); ctx.restore();
      raf = requestAnimationFrame(frame);
    }
    new IntersectionObserver(es => { visible = es[0].isIntersecting; if (visible && !raf) { size(); last = performance.now(); raf = requestAnimationFrame(frame); } }, { rootMargin: '120px' }).observe(canvas);
    window.addEventListener('resize', size);
    st.restart = () => { start = performance.now(); };
    return st;
  }

  // ---------- real app plates (frames rendered from the app's own Compose code)
  const imgs = {};
  function img(src) {
    if (!imgs[src]) { const i = new Image(); i.src = src; imgs[src] = i; }
    return imgs[src];
  }
  // Draw a plate to fill the phone.
  function plate(ctx, src, w, h) { const i = img(src); if (i.complete && i.naturalWidth) ctx.drawImage(i, 0, 0, w, h); return i; }
  // Paint over rows y0..y1 (phone px) with the plate's own background: one pixel column, stretched across.
  function patch(ctx, src, w, h, y0, y1, sx = 6) {
    const i = img(src); if (!i.complete || !i.naturalWidth) return;
    const k = i.naturalHeight / h;
    ctx.drawImage(i, sx, y0 * k, 1, (y1 - y0) * k, 0, y0, w, y1 - y0);
  }

  // ---------- picks + comments (kept in this browser; copied to paste in chat)
  const KEY = 'bamboo-r8-picks', CKEY = 'bamboo-r8-comments';
  const load = k => { try { return JSON.parse(localStorage.getItem(k) || '{}'); } catch (e) { return {}; } };
  // Picks also go to the gallery server, so they reach Claude without a paste (a chat paste is cut at 2000 characters).
  let syncT = 0;
  function sync(now) {
    clearTimeout(syncT);
    syncT = setTimeout(() => {
      fetch('/picks?round=' + KEY.split('-')[1], { method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ at: new Date().toISOString(), picks: load(KEY), comments: load(CKEY) }) })
        .then(r => { if (r.ok) document.querySelectorAll('[data-sent]').forEach(e => e.classList.add('on')); }).catch(() => {});
    }, now ? 0 : 700);
  }
  function setPick(page, q, v) { const p = load(KEY); (p[page] = p[page] || {})[q] = v; localStorage.setItem(KEY, JSON.stringify(p)); sync(); }
  function bind(page) {
    const saved = load(KEY)[page] || {};
    document.querySelectorAll('[data-q]').forEach(group => {
      const q = group.dataset.q, multi = group.hasAttribute('data-multi');
      const btns = [...group.querySelectorAll('button')];
      const name = b => (b.dataset.v || b.textContent).trim();
      const cur = saved[q];
      btns.forEach(b => {
        if (multi ? (cur || []).includes(name(b)) : cur === name(b)) b.classList.add('on');
        b.addEventListener('click', () => {
          if (multi) b.classList.toggle('on'); else { btns.forEach(x => x.classList.remove('on')); b.classList.add('on'); }
          setPick(page, q, multi ? btns.filter(x => x.classList.contains('on')).map(name) : name(b));
        });
      });
    });
    // Comment boxes: one per section, saved as you type.
    const cs = load(CKEY);
    document.querySelectorAll('textarea[data-c]').forEach(ta => {
      const id = page + ' › ' + ta.dataset.c;
      ta.value = cs[id] || '';
      ta.addEventListener('input', () => { const c = load(CKEY); if (ta.value.trim()) c[id] = ta.value; else delete c[id]; localStorage.setItem(CKEY, JSON.stringify(c)); sync(); });
    });
    document.querySelectorAll('[data-copy]').forEach(b => b.addEventListener('click', copy));
    sync(true);
  }
  function summary() {
    const p = load(KEY), c = load(CKEY), lines = [];
    const pages = new Set([...Object.keys(p), ...Object.keys(c).map(k => k.split(' › ')[0])]);
    for (const page of pages) {
      lines.push('# ' + page);
      for (const [q, v] of Object.entries(p[page] || {})) lines.push('- ' + q + ': ' + (Array.isArray(v) ? v.join(', ') : v));
      for (const [k, v] of Object.entries(c)) if (k.startsWith(page + ' › ')) lines.push('- comment (' + k.split(' › ')[1] + '): ' + v.trim());
    }
    return lines.join('\n');
  }
  function toast(msg) {
    let t = document.querySelector('.toast');
    if (!t) { t = document.createElement('div'); t.className = 'toast'; document.body.appendChild(t); }
    t.textContent = msg; t.classList.add('show'); setTimeout(() => t.classList.remove('show'), 1800);
  }
  async function copy() {
    const text = summary() || '(nothing picked yet)';
    try { await navigator.clipboard.writeText(text); toast('Copied. Paste it in the chat.'); }
    catch (e) { prompt('Copy this and paste it in the chat:', text); }
  }

  // For pages that lay out their own pick buttons: read and write one answer.
  const saved = (page, q) => (load(KEY)[page] || {})[q];
  return { hash, noise, rng, clamp, ease, easeOut, lerp, smooth, loop, img, plate, patch, bind, summary, copy, toast, pick: setPick, saved };
})();

// ---------- round 8: every page has a day | night toggle at the very top; designs read the app's own palette.
// The choice is kept in this browser; ?theme=night or ?theme=day forces one (for screenshots).
Kit.PAL = {
  day: { bg: '#F4F7F2', cd: '#FFFFFF', tx: '#1E2B26', tx2: '#5B6B64', tx3: '#9AA6A1', ln: '#E3E8E5', tk: '#D4DBD7', em: '#34B082', emBg: '#E6F4EC',
    gd: '#E5B84B', co: '#E0675C', mo: '#F3EFD8', sk1: '#BFE3EF', sk2: '#EAF5EE', mint: '#34B082', glow: 'rgba(52,176,130,', night: false },
  night: { bg: '#000000', cd: '#0F1A18', tx: '#E3ECE7', tx2: '#8FA39B', tx3: '#5F6F69', ln: '#1B2622', tk: '#24332F', em: '#5FD1A0', emBg: '#0E2A21',
    gd: '#E5B84B', co: '#FF7468', mo: '#F3EFD8', sk1: '#123C43', sk2: '#04171C', mint: '#9BE8A8', glow: 'rgba(155,232,168,', night: true },
};
Kit.theme = () => document.documentElement.dataset.theme || 'day';
Kit.pal = () => Kit.PAL[Kit.theme()];
(() => {
  const TKEY = 'bamboo-r8-theme';
  const forced = new URLSearchParams(location.search).get('theme');
  const set = t => {
    document.documentElement.dataset.theme = t;
    localStorage.setItem(TKEY, t);
    document.querySelectorAll('.dn button').forEach(b => b.classList.toggle('on', b.dataset.t === t));
    window.dispatchEvent(new CustomEvent('themechange', { detail: t }));
  };
  document.documentElement.dataset.theme = forced || localStorage.getItem(TKEY) || 'day';
  const css = document.createElement('link'); css.rel = 'stylesheet'; css.href = 'theme.css'; document.head.appendChild(css);
  const mount = () => {
    const bar = document.createElement('div'); bar.className = 'dn';
    bar.innerHTML = '<button data-t="day">☀ Day</button><button data-t="night">☾ Night</button>';
    document.body.prepend(bar);
    bar.querySelectorAll('button').forEach(b => b.addEventListener('click', () => set(b.dataset.t)));
    set(Kit.theme());
  };
  if (document.body) mount(); else document.addEventListener('DOMContentLoaded', mount);
})();
