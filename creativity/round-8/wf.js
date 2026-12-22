// Round 6: a page of ten designs for one screen, five from UI designers and five carried over from painting and art.
// Each design is { kind: 'ui' | 'art', name, from, idea, learn, dark, draw(state) -> html, flow(state) -> Flow spec }.
// A design with a flow acts it out in its phone; draw() is for a still picture (or the layer under the flow).
const WF = (() => {
  const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;');
  function phone(inner, dark, lg) {
    return `<div class="wf${dark ? ' dk' : ''}${lg ? ' lg' : ''}"><div class="sb"><span>9:41</span><span>▾ ▴ ▮</span></div>${inner}<div class="nav"></div></div>`;
  }

  function page(o) {
    const app = document.getElementById('app');
    let state = o.states ? o.states[0][0] : null;
    const names = o.designs.map((d, i) => `${i + 1} · ${d.name}`);
    app.innerHTML = `
      <a class="back" href="index.html">← round 8</a>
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
        <p class="muted" style="margin-top:10px">Your picks reach me by themselves <span data-sent class="sent">✓</span></p>
      </div>`;
    const gal = document.getElementById('gal');
    function render() {
      const card = (d, i) => `<div class="dz" data-i="${i}">${phone(d.draw ? d.draw(state) : '', typeof d.dark === 'function' ? d.dark(state) : d.dark, o.large)}
        ${d.flow && d.flow(state) ? '<div class="cap"></div><div class="ctl"></div>' : ''}
        <div class="nm">${i + 1} · ${esc(d.name)}</div><div class="from">${d.from}</div>
        <div class="idea">${d.idea}</div>${d.learn ? `<div class="learn">${d.learn}</div>` : ''}</div>`;
      const group = (kind, title, sub) => `<div class="group"><h3>${title} <span>${sub}</span></h3><div class="grid5${o.large ? ' lg' : ''}">${
        o.designs.map((d, i) => d.kind === kind ? card(d, i) : '').join('')}</div></div>`;
      gal.innerHTML = group('ui', 'From UI designers', 'how good apps solve it') + group('art', 'From painting and art', 'what a painter would do with it');
      gal.querySelectorAll('.dz').forEach(el => {
        const d = o.designs[+el.dataset.i], spec = d.flow && d.flow(state);
        if (spec) Flow.mount(el.querySelector('.wf'), spec, el.querySelector('.cap'), el.querySelector('.ctl'));
      });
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
    search: (s = 12, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 14 14"><circle cx="6" cy="6" r="4.3" fill="none" stroke="${c}" stroke-width="1.6"/><path d="m9.3 9.3 3.2 3.2" stroke="${c}" stroke-width="1.6" stroke-linecap="round"/></svg>`,
    moon: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><path d="M13.5 2.5a8 8 0 1 0 4 11.5 6.5 6.5 0 0 1-4-11.5Z" fill="${c}"/></svg>`,
    sun: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><circle cx="10" cy="10" r="4" fill="${c}"/>${[0, 45, 90, 135, 180, 225, 270, 315].map(a => `<path d="M10 2.2v2" stroke="${c}" stroke-width="1.5" stroke-linecap="round" transform="rotate(${a} 10 10)"/>`).join('')}</svg>`,
    rise: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><path d="M4 14a6 6 0 0 1 12 0Z" fill="${c}"/><path d="M2 16.5h16" stroke="${c}" stroke-width="1.5" stroke-linecap="round"/>${[-60, -30, 0, 30, 60].map(a => `<path d="M10 3.5v1.8" stroke="${c}" stroke-width="1.4" stroke-linecap="round" transform="rotate(${a} 10 14)"/>`).join('')}</svg>`,
    leaf: (s = 16, c = '#2f9e73') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><path d="M10 18V9M10 10C10 6 13 3.5 17 3.5c0 3.6-2.8 6.5-7 6.5ZM10 13c0-3.4-2.8-6-7-6 0 3.4 2.8 6 7 6Z" fill="${c}"/></svg>`,
    cam: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><rect x="2.5" y="6" width="15" height="10.5" rx="2.5" fill="none" stroke="${c}" stroke-width="1.5"/><path d="M7 6l1.3-2h3.4L13 6" stroke="${c}" stroke-width="1.5" fill="none"/><circle cx="10" cy="11.2" r="2.8" fill="none" stroke="${c}" stroke-width="1.5"/></svg>`,
    mic: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><rect x="7" y="2.5" width="6" height="10" rx="3" fill="${c}"/><path d="M4.5 10a5.5 5.5 0 0 0 11 0M10 15.5V18" stroke="${c}" stroke-width="1.5" fill="none" stroke-linecap="round"/></svg>`,
    bell: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><path d="M5 14V9a5 5 0 0 1 10 0v5l1.5 1.5h-13Z" fill="${c}"/><circle cx="10" cy="17" r="1.6" fill="${c}"/></svg>`,
    note: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><path d="M8 15V4.5l8-2V13" stroke="${c}" stroke-width="1.6" fill="none"/><circle cx="6" cy="15" r="2.3" fill="${c}"/><circle cx="14" cy="13" r="2.3" fill="${c}"/></svg>`,
    push: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><circle cx="15.5" cy="6" r="2" fill="${c}"/><path d="M2 14.5h16M4 13l9-4 2 4" stroke="${c}" stroke-width="1.7" fill="none" stroke-linecap="round" stroke-linejoin="round"/></svg>`,
    hush: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><path d="M3 8h3l4-3.5v11L6 12H3Z" fill="${c}"/><path d="m13 8 4 4m0-4-4 4" stroke="${c}" stroke-width="1.6" stroke-linecap="round"/></svg>`,
    chat: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><path d="M3 5.5A2.5 2.5 0 0 1 5.5 3h9A2.5 2.5 0 0 1 17 5.5v6a2.5 2.5 0 0 1-2.5 2.5H9l-4 3v-3h0.5A2.5 2.5 0 0 1 3 11.5Z" fill="${c}"/></svg>`,
    home: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><path d="M3 9.5 10 3.5l7 6V17H3Z" fill="none" stroke="${c}" stroke-width="1.6" stroke-linejoin="round"/></svg>`,
    key: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><path d="M10 2.5 16 5v4.5c0 4-2.7 6.8-6 8-3.3-1.2-6-4-6-8V5Z" fill="none" stroke="${c}" stroke-width="1.6" stroke-linejoin="round"/></svg>`,
    flask: (s = 16, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><path d="M8 2.5h4M8.7 2.5v5L4 16a1.2 1.2 0 0 0 1 1.5h10a1.2 1.2 0 0 0 1-1.5l-4.7-8.5v-5" stroke="${c}" stroke-width="1.6" fill="none" stroke-linejoin="round"/></svg>`,
    coin: (s = 14) => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><circle cx="10" cy="10" r="8" fill="#e0b23d"/><circle cx="10" cy="10" r="5.2" fill="none" stroke="#fff3c4" stroke-width="1.3"/></svg>`,
    check: (s = 12, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 12 12"><path d="M2 6.5 5 9.2 10 3" stroke="${c}" stroke-width="1.8" fill="none" stroke-linecap="round" stroke-linejoin="round"/></svg>`,
    cross: (s = 12, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 12 12"><path d="M3 3l6 6M9 3 3 9" stroke="${c}" stroke-width="1.8" stroke-linecap="round"/></svg>`,
    play: (s = 10, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 10 10"><path d="M2.5 1.5v7l6-3.5Z" fill="${c}"/></svg>`,
    star: (s = 10, c = 'currentColor') => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><path d="m10 1.8 2.5 5.3 5.8.7-4.3 4 1.1 5.7L10 14.7l-5.1 2.8 1.1-5.7-4.3-4 5.8-.7Z" fill="${c}"/></svg>`,
  };
  // The app's subjects and their colours, used in every sample.
  const SUBJ = { Polity: '#5b8fb9', Maths: '#e0b23d', History: '#c9776b', DSA: '#2f9e73', English: '#8a7bd1' };
  return { phone, page, icon, SUBJ, esc };
})();
