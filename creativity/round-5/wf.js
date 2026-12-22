// Round 5: a page of ten designs for one screen, five from UI designers and five carried over from painting and art.
// Each design is { kind: 'ui' | 'art', name, from, idea, learn, draw(state) -> html inside the phone, dark? }.
const WF = (() => {
  const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;');
  function phone(inner, dark) {
    return `<div class="wf${dark ? ' dk' : ''}"><div class="sb"><span>9:41</span><span>▾ ▴ ▮</span></div>${inner}<div class="nav"></div></div>`;
  }

  function page(o) {
    const app = document.getElementById('app');
    let state = o.states ? o.states[0][0] : null;
    const names = o.designs.map((d, i) => `${i + 1} · ${d.name}`);
    app.innerHTML = `
      <a class="back" href="index.html">← round 5</a>
      <h1>${o.title}</h1>
      <p class="lead">${o.lead}</p>
      ${o.before || ''}
      ${o.states ? `<div class="tabs" id="st">${o.states.map(([k, l], i) => `<button data-k="${k}" class="${i ? '' : 'on'}">${l}</button>`).join('')}</div>` : ''}
      <div id="gal"></div>
      ${o.after || ''}
      <div class="decide">
        <h3>Your picks · ${o.title}</h3>
        <div class="q">Which ones do you like? (pick as many as you want)</div>
        <div class="picks" data-q="liked" data-multi>${names.map(n => `<button>${esc(n)}</button>`).join('')}</div>
        <div class="q">If only one</div>
        <div class="picks" data-q="favourite">${names.map(n => `<button>${esc(n)}</button>`).join('')}</div>
        ${o.extraQs || ''}
        <div class="note"><label>Comments · ${o.title}</label><textarea data-c="${esc(o.page)}" placeholder="Mix two together, change something, anything…"></textarea></div>
        <p style="margin-top:12px"><button class="copy" data-copy>Copy my picks and comments</button></p>
      </div>`;
    const gal = document.getElementById('gal');
    function render() {
      const card = (d, i) => `<div class="dz">${phone(d.draw(state), typeof d.dark === 'function' ? d.dark(state) : d.dark)}
        <div class="nm">${i + 1} · ${esc(d.name)}</div><div class="from">${d.from}</div>
        <div class="idea">${d.idea}</div>${d.learn ? `<div class="learn">${d.learn}</div>` : ''}</div>`;
      const group = (kind, title, sub) => `<div class="group"><h3>${title} <span>${sub}</span></h3><div class="grid5">${
        o.designs.map((d, i) => d.kind === kind ? card(d, i) : '').join('')}</div></div>`;
      gal.innerHTML = group('ui', 'From UI designers', 'how good apps solve it') + group('art', 'From painting and art', 'what a painter would do with it');
      if (o.after_render) o.after_render(state);
    }
    render();
    if (o.states) document.querySelectorAll('#st button').forEach(b => b.addEventListener('click', () => {
      document.querySelectorAll('#st button').forEach(x => x.classList.remove('on')); b.classList.add('on'); state = b.dataset.k; render();
    }));
    Kit.bind(o.page);
  }

  // ---------- small shared drawings (inline SVG)
  const icon = {
    menu: '<svg width="14" height="12" viewBox="0 0 14 12"><path d="M1 1h12M1 6h12M1 11h12" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"/></svg>',
    back: '<svg width="12" height="12" viewBox="0 0 12 12"><path d="M8 1 3 6l5 5" stroke="currentColor" stroke-width="1.6" fill="none" stroke-linecap="round"/></svg>',
    moon: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><path d="M13.5 2.5a8 8 0 1 0 4 11.5 6.5 6.5 0 0 1-4-11.5Z" fill="${c}"/></svg>`,
    sun: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><circle cx="10" cy="10" r="4" fill="${c}"/>${[0, 45, 90, 135, 180, 225, 270, 315].map(a => `<path d="M10 2.2v2" stroke="${c}" stroke-width="1.5" stroke-linecap="round" transform="rotate(${a} 10 10)"/>`).join('')}</svg>`,
    leaf: (s = 16, c = '#2f9e73') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><path d="M10 18V9M10 10C10 6 13 3.5 17 3.5c0 3.6-2.8 6.5-7 6.5ZM10 13c0-3.4-2.8-6-7-6 0 3.4 2.8 6 7 6Z" fill="${c}"/></svg>`,
    cam: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><rect x="2.5" y="6" width="15" height="10.5" rx="2.5" fill="none" stroke="${c}" stroke-width="1.5"/><path d="M7 6l1.3-2h3.4L13 6" stroke="${c}" stroke-width="1.5" fill="none"/><circle cx="10" cy="11.2" r="2.8" fill="none" stroke="${c}" stroke-width="1.5"/></svg>`,
    mic: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><rect x="7" y="2.5" width="6" height="10" rx="3" fill="${c}"/><path d="M4.5 10a5.5 5.5 0 0 0 11 0M10 15.5V18" stroke="${c}" stroke-width="1.5" fill="none" stroke-linecap="round"/></svg>`,
    coin: (s = 14) => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><circle cx="10" cy="10" r="8" fill="#e0b23d"/><circle cx="10" cy="10" r="5.2" fill="none" stroke="#fff3c4" stroke-width="1.3"/></svg>`,
    check: (s = 12, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 12 12"><path d="M2 6.5 5 9.2 10 3" stroke="${c}" stroke-width="1.8" fill="none" stroke-linecap="round" stroke-linejoin="round"/></svg>`,
    cross: (s = 12, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 12 12"><path d="M3 3l6 6M9 3 3 9" stroke="${c}" stroke-width="1.8" stroke-linecap="round"/></svg>`,
  };
  // The app's subjects and their colours, used in every sample.
  const SUBJ = { Polity: '#5b8fb9', Maths: '#e0b23d', History: '#c9776b', DSA: '#2f9e73', English: '#8a7bd1' };
  return { phone, page, icon, SUBJ, esc };
})();
