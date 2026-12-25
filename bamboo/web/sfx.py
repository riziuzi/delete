"""Builds the app's sounds from Mixkit sound effects (https://mixkit.co, Sound Effects Free License: free to use inside
an app, no credit needed, but the single files may not be handed out). So no sound goes to the public repository: sync.py
puts them into bamboo/private (not in git), and only a build on this PC has them. The app gets one packed file: pack.ogg with all sounds behind each other, and pack.json that says where each one starts.

    python bamboo/web/sfx.py <round-20 folder>      downloads what is missing into sfx-src/, writes sfx/ and film/snd/

Each sound: the Mixkit number, from which second, how long, the low-pass in Hz (lower is softer), how loud its loudest
50 ms is in dB, and how fast it is played."""
import json, pathlib, subprocess, sys, time
import numpy as np
SR = 44100
APP = dict(
    tap=(1120, 0, .16, 4000, -30), tick=(2073, 0, .07, 1800, -36, .6), type=(2533, 0, .1, 3500, -36), snap=(1120, 0, .2, 3000, -24, .75),
    open=(2578, 0, .45, 3000, -24), close=(2575, 0, .5, 2600, -26), menu=(3005, 0, .18, 4000, -26), page=(1104, 0, .4, 5000, -30), pull=(1530, 0, .45, 4000, -30),
    lift=(1317, 0, .3, 4000, -25), drop=(3000, 0, .45, 4000, -21), bubble=(2925, 0, .25, 4000, -23), on=(2582, 0, .2, 2600, -26), off=(2579, 0, .15, 2600, -28),
    no=(2569, 0, .4, 3000, -19), yes=(2870, 0, .8, 3500, -20), rep=(2870, 0, .4, 3000, -20), done=(951, 0, 1.5, 3500, -19), ready=(2317, .3, 2.2, 4000, -20),
    coin=(2000, 0, .8, 4500, -24), gift=(2015, 0, 1.5, 4000, -20), grow=(691, 0, 1.7, 4000, -21), harvest=(2063, 0, 1.9, 4500, -19), win=(2820, 0, 1.9, 5000, -18),
    ring=(930, 0, 1.4, 4000, -20, 1.2), bell=(930, 0, 4.2, 3500, -18), lamp=(951, 0, 1.2, 1800, -24, .75), sleep=(2628, .5, 3.2, 4000, -21), wilt=(473, 0, 1.7, 3000, -21),
    undo=(2575, 0, .6, 2200, -25, .8), fly=(1469, .25, .85, 3500, -23), gust=(1168, 1.1, 1.8, 3500, -20), poof=(1489, .1, .8, 3000, -21), thud=(2151, 0, .4, 2500, -17),
    fire=(1329, 1, 2, 1800, -29), rain=(2393, 2, 2.6, 4000, -28), thunder=(1298, .2, 3.6, 3000, -17), water=(1311, .1, .8, 3500, -23), rumble=(2409, 1.6, 2.6, 2000, -18),
    buzz=(1926, .9, .5, 2500, -28), whistle=(608, .8, .6, 2500, -24), sea=(1195, 3, 12, 3000, -28),
    v_kuro=(91, 0, .55, 2600, -23), v_toki=(1772, .05, .45, 3500, -23), v_fuku=(2466, None, .7, 2500, -21), v_kon=(743, 0, .5, 3000, -23),
    v_poko=(2885, 0, .45, 2600, -24), v_yuzu=(10, .15, .4, 2800, -23), v_pan=(2359, 0, .4, 3500, -23))
# the film mixes its own levels (film/mix.py), so only the cut and the softness count here
FILM = dict(
    alert=(2870, 0, .6, 3500), bell=(930, 0, 3, 3500), bubble=(2925, 0, .25, 4000), chain=(2839, 0, .45, 3500), chatter=(743, 0, 1.4, 3500), cheer=(523, 0, 2, 4000),
    clack=(1120, 0, .2, 3500, 0, .8), coin=(2000, 0, .8, 4500), crow=(2470, .05, 1.95, 3500), ding=(951, 0, 1.2, 3500), grow=(691, 0, 1.2, 4000), knock=(197, 0, .6, 4000),
    lampon=(951, 0, 1.2, 2000, 0, .75), meow=(92, .1, .95, 3000), pop=(3005, 0, .18, 4500), poof=(1489, .1, .8, 3000), powerdown=(473, 0, 1.6, 2500, 0, .85), rattle=(3202, .1, .7, 3500),
    run=(37, 0, 1.5, 3500), scribble=(2369, 0, .6, 3500), snore=(2236, .1, 1.2, 1800, 0, .8), sparkle=(2015, 0, 1.3, 4500), switch=(2579, 0, .15, 3500), thud=(2151, 0, .4, 2500),
    tick=(2073, 0, .07, 1800, 0, .6), tub=(1180, 0, 1.6, 3500), water=(1311, .1, .8, 3500), whoosh_s=(1469, .3, .55, 3000), whoosh_m=(1489, .1, .9, 3000), whoosh_l=(1168, 1.1, 1.5, 3000),
    yawn=(2269, 1.4, 1.1, 2500), v_kuro=APP['v_kuro'], v_toki=APP['v_toki'], v_fuku=APP['v_fuku'], v_kon=APP['v_kon'], v_poko=APP['v_poko'], v_yuzu=APP['v_yuzu'], v_pan=APP['v_pan'])

def read(p): return np.frombuffer(subprocess.run(['ffmpeg', '-v', 'error', '-i', str(p), '-ac', '1', '-ar', str(SR), '-f', 'f32le', '-'], capture_output=True, check=True).stdout, '<f4').astype(float)
def loud(x, w=2205): s = np.concatenate([[0], np.cumsum(x * x)]); w = min(w, len(x)); return np.sqrt(((s[w:] - s[:-w]) / w).max()) + 1e-12
def lowpass(x, hz): n = len(x); X = np.fft.rfft(x, n + 4096); f = np.fft.rfftfreq(n + 4096, 1 / SR); return np.fft.irfft(X * (f / 45) ** 2 / (1 + (f / 45) ** 2) / np.sqrt(1 + (f / hz) ** 8), n + 4096)[:n]
def hoot(x):  # the call of the owl inside a night in the forest: the loudest 0.7 s below 900 Hz
    b = lowpass(x, 700); s = np.concatenate([[0], np.cumsum(b * b)]); w = int(.7 * SR); return max(0, int(np.argmax(s[w:] - s[:-w])) - int(.05 * SR)) / SR
def build(raw, k, i, at, long, hz, db=-14, rate=1.0):
    x = read(raw / f'{i}.wav')
    if at is None: at = hoot(x)
    x = x[int(at * SR):]
    if rate != 1: x = np.interp(np.arange(0, len(x) - 1, rate), np.arange(len(x)), x)
    if k != 'sea': x = x[max(0, int(np.argmax(np.abs(x) > .08 * np.abs(x[:int(long * SR)]).max())) - int(.004 * SR)):]
    n = int(long * SR); x = lowpass(x, hz)
    if k == 'sea':  # a loop: the end fades into what comes before the start
        m = 2 * SR; u = np.linspace(0, 1, m); y = x[m:m + n].copy(); y[-m:] = y[-m:] * np.sqrt(1 - u) + x[:m] * np.sqrt(u); x = y
    else:
        x = x[:n]; a = min(int(.004 * SR), len(x)); b = min(len(x) // 2, int(.35 * SR) if long > 1 else int(.08 * SR)); x[:a] *= np.linspace(0, 1, a); x[-b:] *= np.cos(np.linspace(0, np.pi / 2, b)) ** 2
    x = x * 10 ** (db / 20) / loud(x); return x * min(1, .7 / np.abs(x).max())
def ogg(x, p): subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'f32le', '-ar', str(SR), '-ac', '1', '-i', '-', '-c:a', 'libvorbis', '-q:a', '4', '-map_metadata', '-1', str(p)], input=x.astype('<f4').tobytes(), check=True)

def main():
    home = pathlib.Path(sys.argv[1]).resolve(); raw = home / 'sfx-src'; raw.mkdir(exist_ok=True); one = home / 'sfx-one'; one.mkdir(exist_ok=True)
    for i in sorted({v[0] for v in [*APP.values(), *FILM.values()]}):
        p = raw / f'{i}.wav'
        if not p.exists(): subprocess.run(['curl', '-s', '-f', '-A', 'Mozilla/5.0', f'https://assets.mixkit.co/active_storage/sfx/{i}/{i}.wav', '-o', str(p)], check=True); time.sleep(.3)
    out = home / 'sfx'; out.mkdir(exist_ok=True); blob = b''; at = {}
    for k, v in APP.items():
        ogg(build(raw, k, *v), one / f'{k}.ogg'); b = (one / f'{k}.ogg').read_bytes(); at[k] = [len(blob), len(b)]; blob += b
    for f in out.glob('*.ogg'): f.unlink()
    (out / 'pack.ogg').write_bytes(blob); (out / 'pack.json').write_text(json.dumps(at, separators=(',', ':')))
    for k, v in FILM.items(): ogg(build(raw, k, *v), home / f'film/snd/{k}.ogg')
    print(len(APP), 'sounds', len(blob) // 1024, 'KB;', len(FILM), 'for the film')

if __name__ == '__main__': main()
