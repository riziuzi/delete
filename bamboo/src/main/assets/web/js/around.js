// What stands around the Home screen: the sign that everything is quiet, the one offer of the small widget, and the
// weather outside. Nothing here covers the plant or a number.
const AROUND = S => {
  if (typeof BB === 'undefined' || !BB.live) return;
  const css = document.createElement('style'); css.textContent = `.aqt{position:absolute;left:50%;top:306px;transform:translateX(-50%);height:44px;padding:0 8px 0 16px!important;border-radius:22px!important;background:rgba(16,32,27,.62)!important;color:#fff!important;font:800 15.5px/1 Nunito!important;display:flex;align-items:center;gap:10px;white-space:nowrap;pointer-events:auto;z-index:4}.aqt i{font-style:normal;height:30px;display:flex;align-items:center;padding:0 13px;border-radius:15px;background:#2BB580}
  .aof{position:absolute;left:0;right:0;bottom:0;z-index:28;box-sizing:border-box;padding:30px 20px 24px;background:var(--cd);color:var(--tx);border-radius:32px 32px 0 0;text-align:center;pointer-events:auto;transform:translateY(105%);transition:transform .42s cubic-bezier(.25,1.15,.4,1)}.aof img{display:block;width:240px;margin:0 auto 20px}.aof h3{margin:0 0 6px;font:900 26px/1.15 Nunito;letter-spacing:-.4px}.aof p{margin:0 0 18px;font:700 17px/1.38 Nunito;color:var(--tx2)}.aof .b{width:100%;height:58px;font-size:19px!important}.aof .tl{display:block;width:100%;min-height:46px;margin-top:6px;background:none!important;color:var(--tx2)!important;font:800 16px/1 Nunito!important}`; document.head.appendChild(css);
  const H = () => S.D && S.D.H, clock = t => { const d = new Date(t), h = d.getHours(), m = d.getMinutes(); return `${h % 12 || 12}${m ? ':' + String(m).padStart(2, '0') : ''} ${h < 12 ? 'am' : 'pm'}`; };

  // Off on the widget: Home says so, and one touch ends it
  const q = document.createElement('button'); q.type = 'button'; q.className = 'aqt'; q.style.display = 'none'; S.ui.appendChild(q); q.onclick = () => { R20.sfx('on'); BB.act('rest', { on: 1 }); };
  function quiet() { const r = BB.s.rest, h = H(), free = h && ['ready', 'empty'].includes(h.mode) && !h.sheet; q.style.display = r && free ? '' : 'none'; p.style.setProperty('display', !r && free && !BB.s.onwidget ? 'grid' : 'none', 'important'); p.style.right = S.ui.querySelector('[data-coin]').offsetWidth + 28 + 'px'; if (r) { const t = r.until ? `Reminders off until ${new Date(r.until).toDateString() === new Date().toDateString() ? clock(r.until) : 'tomorrow'}` : 'All reminders off', k = t + r.alarm; if (q.k !== k) { q.k = k; q.innerHTML = `${t}<i>On</i>`; q.setAttribute('aria-label', `${t}. ${r.alarm ? 'The alarm still rings.' : 'The alarm is off too.'} Tap to turn everything on.`); } } }

  // without the widget Off is here: one touch, until tomorrow
  const p = document.createElement('button'); p.type = 'button'; p.className = 'round on-sky'; p.dataset.power = ''; p.style.cssText = 'top:20px;display:none;pointer-events:auto'; p.setAttribute('aria-label', 'Turn everything off until tomorrow'); p.innerHTML = '<svg class="i" viewBox="0 0 24 24" style="width:24px;height:24px"><path d="M12 3.500v8M7 6.500a7.500 7.500 0 1 0 10 0"/></svg>'; S.ui.appendChild(p); p.onclick = () => { R20.sfx('off'); BB.act('rest', {}); };

  // the widget is offered once, a while after the first finished block
  const o = document.createElement('div'); o.className = 'aof'; o.innerHTML = '<img src="art/widget.webp" alt="The widget: On with the share of today, and beside it the next block at 3 pm"><h3>Bamboo widget</h3><p>Right side: opens your next step. Left side: slide to turn reminders on or off.</p><button class="b" data-put>Add to home screen</button><button class="tl" data-late>Later</button>'; S.ui.appendChild(o); const WHAT = o.querySelector('p').textContent; let shown = 0, calm = 0, over = 0;
  function offer(on) { if (shown === on) return; shown = on; const w = o.querySelector('p'); w.textContent = BB.s.mute ? 'Notifications are off, so Bamboo cannot tell you when a block starts. The widget shows it on your home screen.' : WHAT; o.style.transform = on ? 'none' : ''; if (on) { R20.sfx('open'); S.say(null, ''); } }
  o.onclick = e => { if (e.target.closest('button')) over = 1; if (e.target.closest('[data-put]')) { offer(0); R20.sfx('done'); BB.act('widget', {}); } else if (e.target.closest('[data-late]')) { offer(0); R20.sfx('close'); BB.act('widget', { no: 1 }); } };
  setInterval(() => { if (document.hidden) return; quiet(); const h = H(); calm = BB.s.widget && h && h.mode === 'ready' && !h.sheet && !h.g && h.story < 0 && !BB.s.result && !BB.s.sleep && S.ui.offsetParent ? calm + 1 : 0; if (calm > 8 && !shown && !over) offer(1); }, 500);

  // the weather outside: only for a person who named their town in Settings
  S.wxSync = () => { S.wx = S.wxTest || (BB.s.wx && BB.s.wx.k) || null; }; S.wxSync(); BB.on.push(() => { S.wxSync(); quiet(); });
  S.offerTest = () => offer(1); // from the Test page
  return { offer, quiet, shown: () => shown, close: () => { if (!shown) return false; over = 1; offer(0); BB.act('widget', { no: 1 }); return true; } };
};
