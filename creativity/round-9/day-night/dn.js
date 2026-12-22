// Round 9 · day and night: side by side or one at a time (the toggle on top picks which), and a tap opens a screen big.
(() => {
  const VKEY = 'bamboo-dn-view';
  const body = document.body;
  const setView = v => {
    body.classList.toggle('single', v === 'single');
    localStorage.setItem(VKEY, v);
    document.querySelectorAll('.view button').forEach(b => b.classList.toggle('on', b.dataset.v === v));
  };
  const showTheme = () => { const t = Kit.theme(); body.classList.toggle('show-day', t === 'day'); body.classList.toggle('show-night', t === 'night'); };
  document.querySelectorAll('.view button').forEach(b => b.addEventListener('click', () => setView(b.dataset.v)));
  setView(localStorage.getItem(VKEY) || 'pair');
  showTheme(); window.addEventListener('themechange', showTheme);
  // the big view
  const lb = document.createElement('div'); lb.className = 'lb';
  lb.innerHTML = '<img alt=""><div class="row"><button data-m="day">☀ Day</button><button data-m="night">☾ Night</button></div><div class="x">tap the picture to close</div>';
  body.appendChild(lb);
  const big = lb.querySelector('img'); let name = '';
  const show = m => { big.src = `img/${name}-${m}.webp`; lb.querySelectorAll('button').forEach(b => b.classList.toggle('on', b.dataset.m === m)); };
  document.querySelectorAll('.pair img').forEach(im => im.addEventListener('click', () => { name = im.dataset.name; show(im.dataset.m); lb.classList.add('on'); }));
  lb.querySelectorAll('button').forEach(b => b.addEventListener('click', e => { e.stopPropagation(); show(b.dataset.m); }));
  lb.addEventListener('click', () => lb.classList.remove('on'));
  document.addEventListener('keydown', e => { if (e.key === 'Escape') lb.classList.remove('on'); });
})();
