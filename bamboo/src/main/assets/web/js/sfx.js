// Every small sound of the app. The phone plays them (it knows the silent switch and answers at once); in a browser the
// page plays them. Nothing sounds while the app is not on the screen.
const SFX = (() => {
  const N = window.Droid && window.Droid.sfx ? window.Droid : null, last = {}, buf = {}; let ac = null, any = 0, touch = -9e9, sea = null, seaOn = 0;
  const on = () => !(typeof BB !== 'undefined' && BB.live && BB.s && BB.s.set && BB.s.set.sfx === 0), now = () => performance.now();
  let pack = null; const get = k => buf[k] || (buf[k] = (pack = pack || Promise.all([fetch('sfx/pack.json').then(r => r.json()), fetch('sfx/pack.ogg').then(r => r.arrayBuffer())])).then(([at, b]) => ac.decodeAudioData(b.slice(at[k][0], at[k][0] + at[k][1]))).catch(() => null));
  const A = { log: [] };
  // k: which sound; v: how loud (1 is its own level); r: how fast, which is also how high; gap: not again within so many ms
  A.play = (k, o = {}) => { const t = now(); if (!on() || document.hidden || t - (last[k] || -9e9) < (o.gap == null ? 28 : o.gap)) return; last[k] = any = t; A.log.push(k); if (A.log.length > 60) A.log.shift(); const v = o.v == null ? 1 : o.v, r = o.r || 1; if (N) { N.sfx(k, v, r); return; } if (!ac) return; get(k).then(b => { if (!b) return; const s = ac.createBufferSource(), g = ac.createGain(); s.buffer = b; s.playbackRate.value = r; g.gain.value = v; s.connect(g).connect(ac.destination); s.start(); }); };
  // a friend says something: only when somebody has just touched the screen, so that no phone talks on a quiet desk
  A.voice = (who, o = {}) => { if (!o.always && now() - touch > 2600) return; A.play('v_' + who, { gap: 90, r: 1 + (Math.random() - .5) * .1, ...o }); };
  A.sea = v => { seaOn = v ? 1 : 0; const q = seaOn && on() && !document.hidden; if (N) { N.sea(q ? 1 : 0); return; } if (!ac) return; if (!q) { if (sea) { try { sea.stop(); } catch (e) {} sea = null; } return; } if (sea) return; const s = sea = ac.createBufferSource(); get('sea').then(b => { if (sea !== s || !b) return; s.buffer = b; s.loop = true; s.connect(ac.destination); s.start(); }); };
  document.addEventListener('visibilitychange', () => { if (seaOn) A.sea(1); });
  addEventListener('pointerdown', () => { touch = now(); if (!N && !ac) { try { ac = new (window.AudioContext || window.webkitAudioContext)(); } catch (e) {} } if (ac) ac.resume(); }, true);
  // every button knocks softly, unless it made a sound of its own
  addEventListener('click', e => { const b = e.target.closest && e.target.closest('button'); if (!b) return; const t = now(); setTimeout(() => { if (any < t) A.play('tap', { r: .96 + Math.random() * .08 }); }, 0); }, true);
  A.touched = () => now() - touch; return A;
})();
