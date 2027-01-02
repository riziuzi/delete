// A new student meets the rest of Bamboo piece by piece: each line comes once, never two in one visit, and never during
// study or sleep. A phone that was used before the first minutes existed gets none of them.
const MEET = { used: 0, story: 0, seen: 0,
  on: () => typeof BB !== 'undefined' && BB.live && !!BB.s.first && !BB.s.first.on,
  had: k => BB.s.first.said.includes(k),
  can: k => MEET.on() && !MEET.used && !MEET.had(k) && !BB.s.run && !BB.s.sleep,
  /** [quiet]: it only notes that somebody found the place alone. */
  did: (k, quiet) => { if (!MEET.on() || MEET.had(k)) return; if (!quiet) MEET.used = 1; BB.s.first.said.push(k); BB.act('met', { k }); },
  /** Back from the phone's settings is still the same visit. */
  visit: () => { if (Date.now() - MEET.seen > 120000) MEET.used = MEET.story = 0; },
};
// What stands around the Home screen: the sign that everything is quiet, the one offer of the small widget, and the
// weather outside. Nothing here covers the plant or a number.
const AROUND = S => {
  if (typeof BB === 'undefined' || !BB.live) return;
  const css = document.createElement('style'); css.textContent = `.aqt{position:absolute;left:50%;top:306px;transform:translateX(-50%);height:44px;padding:0 8px 0 16px!important;border-radius:22px!important;background:rgba(16,32,27,.62)!important;color:#fff!important;font:800 15.5px/1 Nunito!important;display:flex;align-items:center;gap:10px;white-space:nowrap;pointer-events:auto;z-index:4}.aqt i{font-style:normal;height:30px;display:flex;align-items:center;padding:0 13px;border-radius:15px;background:#2BB580}
  .aof{position:absolute;left:0;right:0;bottom:0;z-index:28;box-sizing:border-box;padding:30px 20px 24px;background:var(--cd);color:var(--tx);border-radius:32px 32px 0 0;text-align:center;pointer-events:auto;transform:translateY(105%);transition:transform .42s cubic-bezier(.25,1.15,.4,1)}.aof canvas{display:block;width:112px;height:112px;margin:0 auto 14px}.aof img{display:block;width:240px;margin:0 auto 20px}.aof h3{margin:0 0 6px;font:900 26px/1.15 Nunito;letter-spacing:-.4px}.aof p{margin:0 0 18px;font:700 17px/1.38 Nunito;color:var(--tx2)}.aof .b{width:100%;height:58px;font-size:19px!important}.aof .tl{display:block;width:100%;min-height:46px;margin-top:6px;background:none!important;color:var(--tx2)!important;font:800 16px/1 Nunito!important}`; document.head.appendChild(css);
  const H = () => S.D && S.D.H, clock = t => { const d = new Date(t), h = d.getHours(), m = d.getMinutes(); return `${h % 12 || 12}${m ? ':' + String(m).padStart(2, '0') : ''} ${h < 12 ? 'am' : 'pm'}`; };

  // Off on the widget: Home says so, and one touch ends it
  const q = document.createElement('button'); q.type = 'button'; q.className = 'aqt'; q.style.display = 'none'; S.ui.appendChild(q); q.onclick = () => { R20.sfx('on'); BB.act('rest', { on: 1 }); };
  function quiet() { const r = BB.s.rest, h = H(), free = h && ['ready', 'empty'].includes(h.mode) && !h.sheet; q.style.display = r && free ? '' : 'none'; p.style.setProperty('display', !r && free && !BB.s.onwidget ? 'grid' : 'none', 'important'); p.style.right = S.ui.querySelector('[data-coin]').offsetWidth + 28 + 'px'; if (r) { const t = r.until ? `Reminders off until ${new Date(r.until).toDateString() === new Date().toDateString() ? clock(r.until) : 'tomorrow'}` : 'All reminders off', k = t + r.alarm; if (q.k !== k) { q.k = k; q.innerHTML = `${t}<i>On</i>`; q.setAttribute('aria-label', `${t}. ${r.alarm ? 'The alarm still rings.' : 'The alarm is off too.'} Tap to turn everything on.`); } } }

  // without the widget Off is here: one touch, until tomorrow
  const p = document.createElement('button'); p.type = 'button'; p.className = 'round on-sky'; p.dataset.power = ''; p.style.cssText = 'top:20px;display:none;pointer-events:auto'; p.setAttribute('aria-label', 'Turn everything off until tomorrow'); p.innerHTML = '<svg class="i" viewBox="0 0 24 24" style="width:24px;height:24px"><path d="M12 3.500v8M7 6.500a7.500 7.500 0 1 0 10 0"/></svg>'; S.ui.appendChild(p); p.onclick = () => { R20.sfx('off'); BB.act('rest', {}); };

  // the widget is offered once, a while after the first finished block
  const o = document.createElement('div'); o.className = 'aof'; o.innerHTML = '<img src="art/widget.webp" alt="The widget: On with the share of today, and beside it the next block at 3 pm"><h3>Bamboo widget</h3><p>Right side: opens your next step. Left side: slide to turn reminders on or off.</p><button class="b" data-put>Add to home screen</button><button class="tl" data-late>Later</button>'; S.ui.appendChild(o); const WHAT = o.querySelector('p').textContent; let shown = 0, calm = 0, over = 0;
  function offer(on) { if (shown === on) return; shown = on; if (on) MEET.used = 1; const w = o.querySelector('p'); w.textContent = MEET.on() && !BB.s.mute ? 'Your next step, without opening me.' : BB.s.mute ? 'Notifications are off, so Bamboo cannot tell you when a block starts. The widget shows it on your home screen.' : WHAT; o.style.transform = on ? 'none' : ''; if (on) { R20.sfx('open'); S.say(null, ''); } }
  o.onclick = e => { if (e.target.closest('button')) over = 1; if (e.target.closest('[data-put]')) { offer(0); R20.sfx('done'); BB.act('widget', {}); } else if (e.target.closest('[data-late]')) { offer(0); R20.sfx('close'); BB.act('widget', { no: 1 }); } };

  // Kuro before the first study time, and Toki on the first evening: each asks once, on a card of Home
  const k = document.createElement('div'); k.className = 'aof'; k.innerHTML = '<canvas width="112" height="112"></canvas><h3></h3><p></p><button class="b" data-yes></button><button class="tl" data-no></button>'; S.ui.appendChild(k); let card = '', still = 0;
  const CARD = { kuro: () => ['kuro', 'Block other apps while you study?', 'Kuro covers the apps you block. Bamboo shows you which switches your phone needs.', 'Yes', 'Not now'], camera: () => ['toki', `${clockOf(BB.s.wake)}: ${BB.s.push} push-up${BB.s.push === 1 ? '' : 's'}`, 'Toki can count them with the camera, or you touch the screen.', 'Use the camera', 'Touch the screen'] }, clockOf = R20.clock;
  const face = (cv, who) => { const f = new Cast.Actor(who, 'idle'), c = cv.getContext('2d'), z = 112 / (f.K.w * .92) * .82; for (let i = 0; i < 20; i++) f.step(.03); c.clearRect(0, 0, 112, 112); c.save(); c.beginPath(); c.arc(56, 56, 55, 0, 7); c.fillStyle = R20.mix(f.K.tone, S.night ? '#101C19' : '#ffffff', .62); c.fill(); c.clip(); f.shadow = false; f.draw(c, 56, 56 - f.K.face * z, z, 1); c.restore(); };
  function ask(on) { if (card === on) return; card = on; k.style.transform = on ? 'none' : ''; if (!on) return; MEET.used = 1; const [w, h, p, y, n] = CARD[on](); face(k.querySelector('canvas'), w); k.querySelector('h3').textContent = h; k.querySelector('p').textContent = p; k.querySelector('[data-yes]').textContent = y; k.querySelector('[data-no]').textContent = n; R20.sfx('open'); S.say(null, ''); }
  const reply = yes => { const c = card; BB.s.first.card = ''; ask(''); R20.sfx(yes ? 'done' : 'close'); BB.act('card', { k: c, yes }); };
  k.onclick = e => { if (e.target.closest('[data-yes]')) reply(1); else if (e.target.closest('[data-no]')) reply(0); };
  const dot = document.createElement('i'); dot.style.cssText = 'position:absolute;left:50px;top:19px;width:13px;height:13px;border-radius:50%;background:#FFD23F;box-shadow:0 0 0 2.5px rgba(255,255,255,.9);pointer-events:none;display:none;z-index:3'; S.ui.appendChild(dot);
  // after the last of the first screens Home stays quiet for a while: nothing is asked there
  function meet(h) { const f = BB.s.first; dot.style.display = MEET.on() && !MEET.had('menu') && ['ready', 'empty'].includes(h.mode) && !h.sheet ? '' : 'none'; if (!MEET.on()) return; if (h.story >= 0) MEET.story = 1;
    still = h.mode === 'ready' && !h.sheet && !h.g && !h.sw && !h.yz && h.story < 0 && !BB.s.result && !BB.s.sleep && !BB.s.run && !shown && S.ui.offsetParent ? still + 1 : 0; if (card && (BB.s.run || BB.s.sleep)) ask('');
    if (still < (MEET.story ? 40 : 4) || MEET.used || card) return; if (f.card) { ask(f.card); return; } if (f.fin && MEET.can('else')) { MEET.did('else'); S.say(null, 'Everything else is here.', 4600, { firm: 1, x: 62, y: 0, below: 82 }); S.bubble && (S.bubble.style.zIndex = 9); } }
  setInterval(() => { if (document.hidden) return; MEET.seen = Date.now(); quiet(); if (shown && BB.s.run) offer(0); const h = H(); if (h) meet(h); calm = BB.s.widget && h && h.mode === 'ready' && !h.sheet && !h.g && h.story < 0 && !BB.s.result && !BB.s.run && !BB.s.sleep && S.ui.offsetParent ? calm + 1 : 0; if (calm > 8 && !shown && !over && !card && !(MEET.on() && (MEET.used || !MEET.had('else')))) offer(1); }, 500);

  // the weather outside: only for a person who named their town in Settings
  S.wxSync = () => { S.wx = S.wxTest || (BB.s.wx && BB.s.wx.k) || null; }; S.wxSync(); BB.on.push(() => { S.wxSync(); quiet(); });
  S.offerTest = () => offer(1); // from the Test page
  return { offer, quiet, shown: () => shown, close: () => { if (card) { reply(0); return true; } if (!shown) return false; over = 1; offer(0); BB.act('widget', { no: 1 }); return true; } };
};
