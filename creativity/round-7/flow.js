// Round 6: a phone that acts out a flow. Elements keep who they are (data-k) and glide between steps with CSS
// transitions, so a gap can open into a card and a calendar can fold into a line or a dial.
// spec = { html, steps: [{ d: ms shown, c: 'caption', s: { key: 'css overrides' }, h: { key: 'new inner html' }, f: gesture }] }
// Overrides add up from step to step. Gestures: ['tap', x, y] · ['drag', x1, y1, x2, y2] · ['pinch-in' | 'pinch-out', cx, cy].
// ?step=N shows every phone frozen at step N (for screenshots).
const Flow = (() => {
  const parse = css => {
    const m = {};
    (css || '').split(';').forEach(p => { const i = p.indexOf(':'); if (i > 0) m[p.slice(0, i).trim()] = p.slice(i + 1).trim(); });
    return m;
  };
  const str = m => Object.entries(m).map(([k, v]) => k + ':' + v).join(';');
  const FROZEN = new URLSearchParams(location.search).get('step');

  function mount(phone, spec, capEl, ctlEl) {
    const stage = document.createElement('div');
    stage.className = 'fl';
    stage.innerHTML = spec.html + '<i class="fg"></i><i class="fg"></i>';
    phone.appendChild(stage);
    const els = {};
    stage.querySelectorAll('[data-k]').forEach(e => { els[e.dataset.k] = { e, base: parse(e.getAttribute('style')), html0: e.innerHTML }; });
    const fingers = [...stage.querySelectorAll('.fg')];
    const steps = spec.steps;
    // Each step's full state: the overrides and inner html of every step up to it.
    const states = [];
    let acc = {}, hacc = {};
    steps.forEach(st => {
      acc = { ...acc }; hacc = { ...hacc, ...(st.h || {}) };
      for (const [k, css] of Object.entries(st.s || {})) acc[k] = { ...(acc[k] || {}), ...parse(css) };
      states.push({ css: acc, html: hacc });
    });
    let cur = -1, timer = 0, playing = !FROZEN, visible = false;

    function apply(i, instant) {
      const st = states[i];
      for (const [k, o] of Object.entries(els)) {
        const m = { ...o.base, ...(st.css[k] || {}) };
        if (instant) m.transition = 'none';
        o.e.setAttribute('style', str(m));
        const h = k in st.html ? st.html[k] : o.html0;
        if (o.e.innerHTML !== h) o.e.innerHTML = h;
      }
      if (instant) stage.offsetHeight; // let the instant styles land before transitions come back
    }
    function caption(i) {
      if (capEl) capEl.textContent = steps[i].c || '';
      if (ctlEl) ctlEl.querySelectorAll('i').forEach((d, j) => d.classList.toggle('on', j === i));
    }
    function gesture(f) {
      if (!f) return 0;
      const [kind, ...a] = f;
      const at = (el, x, y, o = 1) => ({ transform: `translate(${x}px,${y}px)`, opacity: o });
      const opt = d => ({ duration: d, easing: 'cubic-bezier(.3,.7,.3,1)', fill: 'forwards' });
      if (kind === 'tap') {
        fingers[0].animate([{ ...at(0, a[0], a[1], 0), transform: `translate(${a[0]}px,${a[1]}px) scale(1.6)` },
          { ...at(0, a[0], a[1], .95), offset: .35 }, { ...at(0, a[0], a[1], .95), offset: .7 }, at(0, a[0], a[1], 0)], opt(650));
        return 260;
      }
      if (kind === 'drag') {
        fingers[0].animate([at(0, a[0], a[1], 0), { ...at(0, a[0], a[1], .95), offset: .15 }, { ...at(0, a[2], a[3], .95), offset: .8 }, at(0, a[2], a[3], 0)], opt(700));
        return 420;
      }
      if (kind === 'pinch-in' || kind === 'pinch-out') {
        const [cx, cy] = a, far = 62, near = 14, out = kind === 'pinch-out';
        const r0 = out ? near : far, r1 = out ? far : near;
        [[-1, -1], [1, 1]].forEach(([sx, sy], j) => fingers[j].animate([
          at(0, cx + sx * r0, cy + sy * r0, 0), { ...at(0, cx + sx * r0, cy + sy * r0, .95), offset: .15 },
          { ...at(0, cx + sx * r1, cy + sy * r1, .95), offset: .8 }, at(0, cx + sx * r1, cy + sy * r1, 0)], opt(760)));
        return 460;
      }
      return 0;
    }
    function go(i, instant) {
      clearTimeout(timer);
      cur = i;
      const st = steps[i];
      caption(i);
      if (instant) { apply(i, true); return; }
      const wait = gesture(st.f);
      setTimeout(() => apply(i), wait);
    }
    function tick() {
      if (!playing || !visible) return;
      const d = steps[cur].d || 1600;
      timer = setTimeout(() => {
        if (!playing || !visible) return;
        if (cur + 1 < steps.length) { go(cur + 1); tick(); return; }
        // Loop: fade out, reset without transitions, fade back in.
        stage.classList.add('fade');
        timer = setTimeout(() => { go(0, true); stage.classList.remove('fade'); tick(); }, 380);
      }, d);
    }

    if (ctlEl) {
      ctlEl.innerHTML = `<button title="play / pause">${playing ? '❚❚' : '▶'}</button>` + steps.map(() => '<i></i>').join('');
      const btn = ctlEl.querySelector('button');
      btn.addEventListener('click', () => { playing = !playing; btn.textContent = playing ? '❚❚' : '▶'; if (playing) tick(); else clearTimeout(timer); });
      ctlEl.querySelectorAll('i').forEach((d, j) => d.addEventListener('click', () => {
        playing = false; btn.textContent = '▶'; go(j);
      }));
    }
    go(FROZEN ? Math.min(+FROZEN, steps.length - 1) : 0, true);
    new IntersectionObserver(es => {
      const was = visible; visible = es[0].isIntersecting;
      if (visible && !was) tick(); else if (!visible) clearTimeout(timer);
    }, { rootMargin: '60px' }).observe(phone);
  }
  return { mount };
})();
