// Shared helpers for the round-2 test pages: canvas loops, a pretend voice, noise, and "my picks".
const Kit = (() => {
  // ---------- noise
  function hash(n) { const s = Math.sin(n * 127.1 + 311.7) * 43758.5453; return s - Math.floor(s); }
  function noise(x) { const i = Math.floor(x), f = x - i, u = f * f * (3 - 2 * f); return hash(i) * (1 - u) + hash(i + 1) * u; }
  function noise2(x, y) { return noise(x + noise(y * 1.7 + 13.1) * 9.3); }
  function rng(seed) { let s = seed >>> 0 || 1; return () => ((s = (s * 1664525 + 1013904223) >>> 0) / 4294967296); }
  const clamp = (v, a = 0, b = 1) => Math.max(a, Math.min(b, v));
  const ease = t => t < .5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
  const easeOut = t => 1 - Math.pow(1 - t, 3);
  const lerp = (a, b, t) => a + (b - a) * t;

  // ---------- a canvas that only animates while on screen
  function loop(canvas, draw, opts = {}) {
    const ctx = canvas.getContext('2d');
    // ?t=8 starts every animation 8 s in (for screenshots).
    const T0 = parseFloat(new URLSearchParams(location.search).get('t')) || 0;
    let visible = false, start = performance.now() - T0 * 1000, last = performance.now(), raf = 0;
    const st = { t: 0, dt: 0, w: 0, h: 0, u: 1, ctx, canvas };
    function size() {
      const r = canvas.getBoundingClientRect(), d = Math.min(window.devicePixelRatio || 1, 2);
      if (!r.width) return;
      canvas.width = Math.round(r.width * d); canvas.height = Math.round(r.height * d);
      ctx.setTransform(d, 0, 0, d, 0, 0);
      st.w = r.width; st.h = r.height; st.u = r.width / 300;
    }
    function frame(now) {
      raf = 0;
      if (!visible) return;
      st.dt = Math.min(0.05, (now - last) / 1000); last = now; st.t = (now - start) / 1000;
      ctx.save(); draw(st); ctx.restore();
      raf = requestAnimationFrame(frame);
    }
    new IntersectionObserver(es => {
      visible = es[0].isIntersecting;
      if (visible && !raf) { size(); last = performance.now(); raf = requestAnimationFrame(frame); }
    }, { rootMargin: '120px' }).observe(canvas);
    window.addEventListener('resize', size);
    st.restart = () => { start = performance.now(); };
    return st;
  }

  // ---------- a pretend voice: speech in bursts with syllables, then silence
  const SAID = {
    polity: { verb: 'I studied', words: 'polity, fundamental rights and the preamble'.split(' ') },
    code: { verb: 'I built', words: 'the login screen and fixed the token bug'.split(' ') },
    reading: { verb: 'I read', words: 'two chapters of a history of India'.split(' ') },
  };
  function voice() {
    // Bursts of speech (start, length) inside one 16 s listening window.
    const bursts = [[1.6, 2.2], [4.5, 1.5], [6.8, 2.6], [10.2, 1.4]];
    const talk = bursts.reduce((a, b) => a + b[1], 0);
    let mode = 'sim', analyser = null, data = null, micLevel = 0;
    function simLevel(t) {
      for (const [s, l] of bursts) if (t >= s && t < s + l) {
        const k = (t - s) / l, env = Math.sin(Math.PI * Math.min(1, k * 1.15)) ** 0.5;
        const syl = 0.55 + 0.45 * Math.abs(Math.sin(t * 13.5 + Math.sin(t * 3.1) * 2));
        return clamp(env * syl * (0.75 + 0.35 * noise(t * 7)));
      }
      return 0.02 * noise(t * 3);
    }
    // How much of the talking is done at t (0..1): drives the words shown.
    function spoken(t) {
      let d = 0;
      for (const [s, l] of bursts) d += clamp(t - s, 0, l);
      return d / talk;
    }
    return {
      LEN: 14.5,
      get mode() { return mode; },
      async setMode(m) {
        mode = m;
        if (m === 'mic' && !analyser) {
          try {
            const s = await navigator.mediaDevices.getUserMedia({ audio: true });
            const ac = new AudioContext(); analyser = ac.createAnalyser(); analyser.fftSize = 512;
            ac.createMediaStreamSource(s).connect(analyser); data = new Uint8Array(analyser.fftSize);
          } catch (e) { mode = 'sim'; return false; }
        }
        return true;
      },
      level(t) {
        if (mode === 'silent') return 0.01;
        if (mode === 'mic' && analyser) {
          analyser.getByteTimeDomainData(data);
          let s = 0; for (const v of data) { const x = (v - 128) / 128; s += x * x; }
          micLevel = micLevel * 0.6 + clamp(Math.sqrt(s / data.length) * 6) * 0.4;
          return micLevel;
        }
        return simLevel(t);
      },
      spoken(t) { return mode === 'sim' ? spoken(t) : 0; },
    };
  }

  // One check-in cycle: rise from black, listen, done, fade, repeat. Returns the state for time t.
  function cycle(t, v, tag) {
    const LEN = v.LEN, DONE = 3.2, PERIOD = LEN + DONE + 0.8;
    const c = t % PERIOD;
    const s = SAID[tag] || SAID.polity;
    const listen = clamp((c - 0.4) / LEN);
    const lt = c - 0.4;
    const n = Math.round(v.spoken(lt) * s.words.length);
    return {
      enter: easeOut(clamp(c / 1.4)),               // 1.4 s rise from black
      exit: clamp((c - (LEN + DONE)) / 0.8),          // fade out before it loops
      listen, lt,
      done: easeOut(clamp((c - LEN) / 1.6)),
      prompt: s.verb, said: s.words.slice(0, n).join(' '), words: n, total: s.words.length,
      level: c < LEN ? v.level(lt) : 0,
    };
  }

  // Wrap text into lines that fit maxW.
  function wrap(ctx, text, maxW) {
    const out = []; let line = '';
    for (const w of text.split(' ')) {
      const tryL = line ? line + ' ' + w : w;
      if (ctx.measureText(tryL).width > maxW && line) { out.push(line); line = w; } else line = tryL;
    }
    if (line) out.push(line);
    return out;
  }

  // ---------- my picks (kept in this browser; copied to paste in chat)
  const KEY = 'bamboo-r2-picks';
  function picks() { try { return JSON.parse(localStorage.getItem(KEY) || '{}'); } catch (e) { return {}; } }
  function setPick(page, q, v) { const p = picks(); (p[page] = p[page] || {})[q] = v; localStorage.setItem(KEY, JSON.stringify(p)); }
  function bindPicks(page) {
    const saved = picks()[page] || {};
    document.querySelectorAll('[data-q]').forEach(group => {
      const q = group.dataset.q, multi = group.hasAttribute('data-multi');
      const btns = [...group.querySelectorAll('button')];
      const name = b => (b.dataset.v || (b.querySelector('b') ? b.querySelector('b').textContent : b.textContent)).trim();
      const cur = saved[q];
      btns.forEach(b => {
        if (multi ? (cur || []).includes(name(b)) : cur === name(b)) b.classList.add('on');
        b.addEventListener('click', () => {
          if (multi) b.classList.toggle('on');
          else { btns.forEach(x => x.classList.remove('on')); b.classList.add('on'); }
          const val = multi ? btns.filter(x => x.classList.contains('on')).map(name) : name(b);
          setPick(page, q, val);
        });
      });
    });
  }
  function summary() {
    const p = picks(); const lines = [];
    for (const [page, qs] of Object.entries(p)) {
      lines.push('# ' + page);
      for (const [q, v] of Object.entries(qs)) lines.push('- ' + q + ': ' + (Array.isArray(v) ? v.join(', ') : v));
    }
    return lines.join('\n');
  }
  function toast(msg) {
    let t = document.querySelector('.toast');
    if (!t) { t = document.createElement('div'); t.className = 'toast'; document.body.appendChild(t); }
    t.textContent = msg; t.classList.add('show'); setTimeout(() => t.classList.remove('show'), 1800);
  }
  async function copyPicks(extra) {
    const text = summary() + (extra ? '\n' + extra : '');
    try { await navigator.clipboard.writeText(text); toast('Copied. Paste it in the chat.'); }
    catch (e) { prompt('Copy this and paste it in the chat:', text); }
  }

  return { hash, noise, noise2, rng, clamp, ease, easeOut, lerp, loop, voice, cycle, wrap, SAID, bindPicks, setPick, picks, summary, copyPicks, toast };
})();
