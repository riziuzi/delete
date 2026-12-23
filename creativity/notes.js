// Edit a design page in place: ✎ Edit at the top makes every text on the page editable, adds a "note" button
// under every heading, and binds the Close buttons of [data-item] blocks. Everything is saved as you type: to the
// gallery server (POST /notes?page=…, one file per page in _gallery/notes/, every save also logged) and to this
// browser. Opening the page again shows your changes in yellow and your notes where you left them.
(() => {
  if (window.Notes) return;
  const PAGE = location.pathname;
  const LKEY = 'bamboo-notes:' + PAGE;
  const API = '/notes?page=' + encodeURIComponent(PAGE);
  const SKIP = '.nt-ui,.dn,button,textarea,input,select,script,style,svg,canvas,[data-q],.toast,.lb,[data-item-ui]';
  const OUTER = 'html,body,main,section,article,header,footer,nav,.sec,.step';
  let st = { edits: {}, notes: {}, items: {}, at: 0 };
  let editing = false, server = false, saveT = 0;

  // ---------------------------------------------------------------- style
  const css = document.createElement('style');
  css.textContent = `
  .dn .nt-ctl { display: inline-flex; align-items: center; gap: 6px; margin-left: 10px; }
  .dn .nt-ctl button { border-radius: 99px !important; border-left: 1px solid var(--line, #d9e2dc) !important; min-width: 0 !important; padding: 8px 14px !important; margin: 0 !important; }
  .nt-on .dn .nt-ctl button { background: #E5B84B !important; color: #231a02 !important; border-color: #E5B84B !important; }
  .nt-st { font-size: 12px; color: var(--faint, #7d8b85); min-width: 14px; }
  .nt-st.ok { color: var(--acc, #1f8a5e); } .nt-st.warn { color: var(--warn, #b3392e); }
  .nt-bar { position: sticky; top: 0; z-index: 100; display: flex; justify-content: center; padding: 8px 0; background: var(--bg, #fff); border-bottom: 1px solid var(--line, #ddd); }
  html.nt-on .nt-t { outline: 1.5px dashed rgba(214,160,40,.8); outline-offset: 3px; border-radius: 4px; cursor: text; }
  html.nt-on .nt-t:focus { outline: 2px solid #E5B84B; background: rgba(229,184,75,.10); }
  .nt-changed { background: rgba(255,214,90,.30); box-shadow: inset 0 -2px 0 #E5B84B; border-radius: 3px; }
  html[data-theme="night"] .nt-changed { background: rgba(229,184,75,.20); }
  .nt-note { position: relative; margin: 8px 0 14px; padding: 10px 12px 10px 36px; background: #FFF4CC; color: #3d3214; border: 1px solid #E9CF7E;
    border-radius: 12px; font: 15px/1.45 system-ui, sans-serif; white-space: pre-wrap; max-width: 720px; }
  html[data-theme="night"] .nt-note { background: #2a2310; color: #f5e6b8; border-color: #5a4a1a; }
  .nt-note .nt-pin { position: absolute; left: 12px; top: 9px; }
  .nt-note .nt-body { min-height: 1.4em; outline: none; }
  html.nt-on .nt-note .nt-body:empty::before { content: 'Write here…'; opacity: .55; }
  .nt-add { display: none; margin: 2px 0 8px; }
  html.nt-on .nt-add { display: block; }
  .nt-add button { font-size: 13px; padding: 4px 12px; border-radius: 99px; border: 1px dashed #D6A028; background: transparent; color: #B8860B; cursor: pointer; }
  html[data-theme="night"] .nt-add button { color: #F2C46B; }
  .nt-lost { margin: 30px 0; }
  .nt-tip { display: none; font-size: 13px; color: #8a6a12; text-align: center; padding: 6px 12px; background: #FFF4CC; border-bottom: 1px solid #E9CF7E; }
  html[data-theme="night"] .nt-tip { background: #2a2310; color: #f5e6b8; border-color: #5a4a1a; }
  html.nt-on .nt-tip { display: block; }
  `;
  document.head.appendChild(css);

  // ---------------------------------------------------------------- where things are: a path of child numbers from the nearest id
  const kids = p => [...p.children].filter(c => !c.matches('.nt-ui,.dn,.nt-bar,.nt-tip,.toast,script,style,link'));
  function pathOf(el) {
    const parts = [];
    for (let e = el; e && e !== document.body; e = e.parentElement) {
      if (e.id && !/^nt-/.test(e.id)) { parts.unshift('#' + e.id); return parts.join('/'); }
      parts.unshift(kids(e.parentElement).indexOf(e));
    }
    return parts.join('/');
  }
  function find(path) {
    let el = document.body;
    for (const p of String(path).split('/')) {
      if (p === '') continue;
      el = p[0] === '#' ? document.getElementById(p.slice(1)) : (el && kids(el)[+p]);
      if (!el) return null;
    }
    return el;
  }
  // Pasted or saved text goes back in without scripts, frames or event handlers.
  function clean(html) {
    const d = new DOMParser().parseFromString('<div>' + (html || '') + '</div>', 'text/html').body.firstChild;
    d.querySelectorAll('script,style,iframe,object,embed,link,meta,form').forEach(x => x.remove());
    d.querySelectorAll('*').forEach(x => [...x.attributes].forEach(a => { if (/^on/i.test(a.name) || /javascript:/i.test(a.value)) x.removeAttribute(a.name); }));
    return d.innerHTML;
  }

  // Every block of text on the page: an element with its own words (inline bits count for their block), outermost only.
  function texts() {
    const set = new Set();
    const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
    for (let n = walker.nextNode(); n; n = walker.nextNode()) {
      if (!n.nodeValue.trim()) continue;
      let e = n.parentElement;
      while (e && e !== document.body && getComputedStyle(e).display.startsWith('inline') && e.parentElement) e = e.parentElement;
      if (!e || e.matches(OUTER) || e.closest(SKIP) || e.closest('.nt-note')) continue;
      if (e.querySelector('canvas,img,button,textarea,input,select,svg,video,audio,.phone')) continue;
      set.add(e);
    }
    const all = [...set];
    return all.filter(e => !all.some(o => o !== e && o.contains(e)));
  }

  // ---------------------------------------------------------------- the bar
  let btn, stEl;
  function status(s) {
    if (!stEl) return;
    stEl.className = 'nt-st' + (s === 'saved' ? ' ok' : s === 'offline' ? ' warn' : '');
    stEl.textContent = s === 'saved' ? '✓ saved' : s === 'saving' ? 'saving…' : s === 'offline' ? 'kept in this browser, not sent' : '';
  }
  function mountBar() {
    let bar = document.querySelector('.dn');
    if (!bar) { bar = document.createElement('div'); bar.className = 'nt-bar'; document.body.prepend(bar); }
    const ctl = document.createElement('span'); ctl.className = 'nt-ui nt-ctl';
    ctl.innerHTML = '<button type="button">✎ Edit</button><span class="nt-st"></span>';
    bar.appendChild(ctl);
    btn = ctl.querySelector('button'); stEl = ctl.querySelector('.nt-st');
    btn.addEventListener('click', () => setEditing(!editing));
    const tip = document.createElement('div'); tip.className = 'nt-ui nt-tip';
    tip.textContent = 'Tap any text and change it, or tap "＋ note" under a heading. It saves by itself.';
    bar.after(tip);
  }

  // ---------------------------------------------------------------- edit mode
  function hookText(el) {
    if (el.__nt) return; el.__nt = 1;
    if (el.__origHtml == null) { el.__origHtml = el.innerHTML; el.__origText = el.innerText; }
    el.addEventListener('input', () => {
      const p = pathOf(el);
      if (el.innerHTML === el.__origHtml) delete st.edits[p];
      else st.edits[p] = { was: el.__origText, now: el.innerText, wasHtml: el.__origHtml, html: el.innerHTML };
      el.classList.toggle('nt-changed', !!st.edits[p]);
      el.title = st.edits[p] ? 'Was: ' + el.__origText : '';
      changed();
    });
  }
  function heads() { return [...document.querySelectorAll('h1,h2,h3')].filter(h => !h.closest(SKIP) && !h.closest('.nt-note')); }
  function setEditing(on) {
    editing = on;
    document.documentElement.classList.toggle('nt-on', on);
    btn.textContent = on ? '✓ Done' : '✎ Edit';
    if (on) {
      texts().forEach(el => { hookText(el); el.contentEditable = 'true'; el.classList.add('nt-t'); });
      heads().forEach(h => {
        const nx = h.nextElementSibling;
        if (nx && (nx.classList.contains('nt-note') || nx.classList.contains('nt-add'))) return;
        const a = document.createElement('div'); a.className = 'nt-ui nt-add';
        a.innerHTML = '<button type="button">＋ note</button>';
        a.querySelector('button').addEventListener('click', () => { const n = noteBox(h, pathOf(h)); a.remove(); n.querySelector('.nt-body').focus(); });
        h.after(a);
      });
      document.querySelectorAll('.nt-note .nt-body').forEach(b => { b.contentEditable = 'true'; });
    } else {
      document.querySelectorAll('.nt-t').forEach(el => { el.removeAttribute('contenteditable'); el.classList.remove('nt-t'); });
      document.querySelectorAll('.nt-add').forEach(a => a.remove());
      document.querySelectorAll('.nt-note').forEach(n => { const b = n.querySelector('.nt-body'); b.removeAttribute('contenteditable'); if (!b.innerText.trim()) n.remove(); });
      clearTimeout(saveT); save();
    }
  }
  // In edit mode a tap on text only places the cursor: no lightbox, no link.
  document.addEventListener('click', e => { if (editing && e.target.closest && e.target.closest('.nt-t,.nt-note')) { e.stopPropagation(); if (e.target.closest('a')) e.preventDefault(); } }, true);

  function noteBox(h, path) {
    let n = h.nextElementSibling;
    if (n && n.classList.contains('nt-note')) return n;
    n = document.createElement('div'); n.className = 'nt-ui nt-note';
    n.innerHTML = '<span class="nt-pin">✎</span><div class="nt-body"></div>';
    const b = n.querySelector('.nt-body');
    if (editing) b.contentEditable = 'true';
    b.addEventListener('input', () => {
      const t = b.innerText.trim();
      if (t) st.notes[path] = { on: h.innerText.trim(), text: b.innerText }; else delete st.notes[path];
      changed();
    });
    h.after(n);
    return n;
  }

  // ---------------------------------------------------------------- items: a Close button and a comment box
  function bindItems() {
    document.querySelectorAll('[data-item]').forEach(it => {
      const id = it.dataset.item;
      const title = it.dataset.title || (it.querySelector('h3,h2') || {}).innerText || id;
      const b = it.querySelector('[data-close]'), ta = it.querySelector('textarea[data-comment]');
      const v = () => st.items[id] || (st.items[id] = { title });
      const paint = () => {
        const c = !!(st.items[id] || {}).closed;
        it.classList.toggle('closed', c);
        if (b) { b.dataset.label = b.dataset.label || b.textContent; b.textContent = c ? '✓ Closed · tap to reopen' : b.dataset.label; b.classList.toggle('on', c); }
      };
      if (b) b.addEventListener('click', () => { const x = v(); x.closed = !x.closed; x.title = title; x.when = new Date().toISOString(); paint(); changed(); fire(); });
      if (ta) {
        ta.value = (st.items[id] || {}).comment || '';
        ta.addEventListener('input', () => { const x = v(); x.title = title; if (ta.value.trim()) x.comment = ta.value; else delete x.comment; if (!x.closed && !x.comment && !x.vote) delete st.items[id]; changed(); });
      }
      // optional like / dislike buttons: <button data-vote="like">, <button data-vote="dislike">
      const votes = it.querySelectorAll('[data-vote]');
      const paintV = () => { const vv = (st.items[id] || {}).vote || ''; votes.forEach(x => x.classList.toggle('on', x.dataset.vote === vv)); it.dataset.voted = vv; };
      votes.forEach(btn => btn.addEventListener('click', () => {
        const x = v(); x.title = title;
        if (x.vote === btn.dataset.vote) delete x.vote; else x.vote = btn.dataset.vote;
        x.when = new Date().toISOString();
        if (!x.closed && !x.comment && !x.vote) delete st.items[id];
        paintV(); changed(); fire();
      }));
      paintV();
      paint();
    });
  }
  const fire = () => window.dispatchEvent(new CustomEvent('noteschange', { detail: st }));

  // ---------------------------------------------------------------- load, apply, save
  function apply() {
    const lost = [];
    for (const [p, e] of Object.entries(st.edits)) {
      const el = find(p);
      if (!el || el.closest('.nt-ui')) { lost.push(e.now); continue; }
      el.__origHtml = e.wasHtml != null ? e.wasHtml : el.innerHTML; el.__origText = e.was != null ? e.was : el.innerText;
      el.innerHTML = clean(e.html); el.classList.add('nt-changed'); el.title = 'Was: ' + (e.was || '');
    }
    for (const [p, n] of Object.entries(st.notes)) {
      const h = find(p);
      if (!h) { lost.push((n.on ? n.on + ': ' : '') + n.text); continue; }
      noteBox(h, p).querySelector('.nt-body').innerText = n.text;
    }
    if (lost.length) {
      const box = document.createElement('div'); box.className = 'nt-ui nt-note nt-lost';
      box.innerHTML = '<span class="nt-pin">✎</span><div class="nt-body"></div>';
      box.querySelector('.nt-body').innerText = 'Written on an older copy of this page:\n' + lost.join('\n');
      (document.querySelector('main') || document.body).appendChild(box);
    }
  }
  function changed() {
    st.at = Date.now();
    try { localStorage.setItem(LKEY, JSON.stringify(st)); } catch (e) {}
    status('saving'); clearTimeout(saveT); saveT = setTimeout(save, 700);
  }
  async function save() {
    const body = { page: PAGE, title: document.title, at: new Date(st.at || Date.now()).toISOString(), atMs: st.at, edits: st.edits, notes: st.notes, items: st.items };
    try {
      const r = await fetch(API, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
      server = r.ok; status(r.ok ? 'saved' : 'offline');
    } catch (e) { status('offline'); }
  }
  async function load() {
    let local = null, remote = null;
    try { local = JSON.parse(localStorage.getItem(LKEY) || 'null'); } catch (e) {}
    try { const r = await fetch(API, { cache: 'no-store' }); if (r.ok) { remote = await r.json(); server = true; } } catch (e) {}
    const rAt = (remote && remote.atMs) || 0, lAt = (local && local.at) || 0;
    const src = lAt > rAt ? local : remote;
    if (src) st = { edits: src.edits || {}, notes: src.notes || {}, items: src.items || {}, at: src.atMs || src.at || 0 };
    apply(); bindItems(); fire();
    if (server && lAt > rAt) save(); else status(server ? (rAt ? 'saved' : '') : 'offline');
  }

  window.Notes = { state: () => st, find, pathOf };
  const start = () => { mountBar(); load(); };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', () => setTimeout(start, 0)); else setTimeout(start, 0);
})();
