"""Makes the app's sound effects. Usage: python bamboo/web/sfx.py <folder>
Bamboo, wood, water and small kalimba notes, all in G major pentatonic, the key of the bowl that starts a block. Every
sound is short, soft at the start and silent at the end; loudness is set per sound, taps far below the rewards."""
import pathlib, subprocess, sys
import numpy as np
SR = 44100
rng = np.random.default_rng(7)
N = {n: 440 * 2 ** ((m - 69) / 12) for n, m in dict(G3=55, A3=57, B3=59, D4=62, E4=64, G4=67, A4=69, B4=71, D5=74, E5=76, G5=79, A5=81, B5=83, D6=86, E6=88, G6=91).items()}
T = lambda s: np.arange(int(s * SR)) / SR
def put(out, x, at, g=1.0):
    i = int(at * SR); n = i + len(x)
    if n > len(out): out = np.pad(out, (0, n - len(out)))
    out[i:n] += x * g
    return out
def mix(*l):
    o = np.zeros(1)
    for x, at, g in l: o = put(o, x, at, g)
    return o
def band(x, lo, hi):
    X = np.fft.rfft(x); f = np.fft.rfftfreq(len(x), 1 / SR)
    return np.fft.irfft(X * (1 / (1 + (f / hi) ** 6)) * (1 - 1 / (1 + (f / lo) ** 4)), len(x))
def noise(s, lo, hi): return band(rng.standard_normal(int(s * SR)), lo, hi)
def modes(f, parts, s, att=.0012):
    t = T(s); o = sum(a * np.sin(2 * np.pi * f * r * t + p) * np.exp(-t / d) for r, a, d, p in parts)
    return o * np.minimum(1, t / att)
def knock(s, d=.004, lo=300, hi=5000):
    t = T(s); return noise(s, lo, hi) * np.exp(-t / d) * np.minimum(1, t / .0004)
def kalimba(f, s=1.1, soft=1.0):  # a thumb on a metal tongue over a wooden box
    x = modes(f, [(1, 1, .34, 0), (2.0, .13 * soft, .16, .4), (5.4, .07 * soft, .05, 1), (1.003, .35, .5, .7)], s)
    return x + .09 * soft * np.pad(knock(.03, .003, 500, 3500), (0, len(x) - int(.03 * SR))) + .12 * modes(f / 2, [(1, 1, .09, 0)], s)
def marimba(f, s=.5, bright=1.0):  # a soft mallet on a bamboo bar
    x = modes(f, [(1, 1, .13, 0), (3.98, .16 * bright, .035, .5), (9.7, .05 * bright, .012, 1)], s)
    return x + .16 * np.pad(knock(.03, .0035, 250, 3000), (0, len(x) - int(.03 * SR)))
def wood(f, s=.16, d=.022):  # two pieces of bamboo that touch
    return modes(f, [(1, 1, d, 0), (1.52, .5, d * .7, .3), (2.71, .28, d * .45, .9), (4.4, .1, d * .3, .2)], s, .0006) + .3 * knock(s, .003, 700, 6000)
def drop(f0, f1, s=.16):  # a drop into water: the bubble's note climbs as it closes
    t = T(s); f = f0 + (f1 - f0) * (t / s) ** 1.6; return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / (s * .34)) * np.minimum(1, t / .003)
def air(s, a, b, peak=.45, q=.5):  # a brush of air whose colour moves from a to b
    t = T(s); u = t / s; w = rng.standard_normal(len(t)); n = 2048; hop = 512; win = np.hanning(n); o = np.zeros(len(t) + n); fr = np.fft.rfftfreq(n, 1 / SR); w = np.pad(w, (0, n))
    for i in range(0, len(t), hop):
        c = a * (b / a) ** (i / len(t)); o[i:i + n] += np.fft.irfft(np.fft.rfft(w[i:i + n] * win) * np.exp(-(np.log(np.maximum(fr, 1) / c) / q) ** 2), n) * win
    e = np.where(u < peak, np.sin(u / peak * np.pi / 2) ** 2, np.cos((u - peak) / (1 - peak) * np.pi / 2) ** 2); x = o[:len(t)] * e; return x / np.abs(x).max()
def glide(f0, f1, s, d, vib=0): t = T(s); f = f0 * (f1 / f0) ** (t / s) * (1 + vib * np.sin(2 * np.pi * 6 * t)); return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / d) * np.minimum(1, t / .008)
def room(x, wet=.12, s=.5):  # a small wooden room
    n = int(s * SR); t = np.arange(n) / SR; ir = band(rng.standard_normal(n), 250, 4200) * np.exp(-t / (s * .22)); ir[:int(.008 * SR)] = 0; ir /= np.sqrt((ir ** 2).sum())
    L = len(x) + n; y = np.fft.irfft(np.fft.rfft(x, L) * np.fft.rfft(ir, L), L); o = np.pad(x, (0, n)); return o + wet * y
def voice(syl, base, bright, s=.085, gap=.012, wob=.0):  # a friend's small voice: a few soft vowels, no words
    o = np.zeros(1); at = 0
    for k, (r, v) in enumerate(syl):
        t = T(s); f = base * r * (1 + .06 * np.sin(np.pi * t / s) + wob * np.sin(2 * np.pi * 24 * t)); ph = 2 * np.pi * np.cumsum(f) / SR; F = {'a': (820, 1250), 'o': (480, 860), 'u': (340, 720), 'e': (520, 1850), 'i': (320, 2250)}[v]
        x = sum(np.sin(h * ph) / h ** (1.25 - .25 * bright) * (.12 + sum(np.exp(-((h * base * r - q) / 260) ** 2) for q in F)) for h in range(1, 14)); x *= np.sin(np.pi * np.minimum(1, t / s)) ** .7; o = put(o, x, at); at += s + gap
    return o
G, A, B, D, E = 'G', 'A', 'B', 'D', 'E'
def seq(ins, notes, step, g=None, **k): return mix(*[(ins(N[n], **k), i * step, (g[i] if g else 1)) for i, n in enumerate(notes)])
def rain_noise(s): x = noise(s, 900, 7000) * .5; o = x.copy(); [(o.__iadd__(np.pad(drop(1200 + rng.random() * 1500, 2600, .03), (i, len(o) - i - int(.03 * SR))) * rng.random() * 1.2)) for i in rng.integers(0, len(o) - 2000, int(90 * s))]; return o
def env(x, a, r): n = len(x); t = np.arange(n) / SR; return x * np.minimum(1, t / a) * np.minimum(1, (n / SR - t) / r)
def loop(x, f=1.5):  # the end is folded into the start, so that it goes round without a seam
    k = int(f * SR); u = np.linspace(0, 1, k); h = x[:-k].copy(); h[:k] = h[:k] * np.sin(u * np.pi / 2) + x[-k:] * np.cos(u * np.pi / 2); return h
def sea(s=13.5):
    t = T(s); w = lambda p, ph: (.5 + .5 * np.sin(2 * np.pi * t / p + ph)) ** 2.4; x = noise(s, 120, 900) * (.35 + w(6, 0)) + .5 * noise(s, 900, 4200) * w(6, -.9) + .22 * noise(s, 300, 1200) * w(4, 2)
    for at in (2.1, 2.45, 7.4, 10.2, 10.5): x = put(x, glide(2500 + rng.random() * 500, 3300, .12, .06), at, .16)[:len(t)]
    return x
# name: (sound, peak level)
R = {
 'tap': (wood(N['G5'] * 1.02, .09, .012), .30), 'tick': (wood(N['D6'] * 1.2, .05, .006), .16), 'type': (wood(N['B5'], .04, .005), .10),
 'on': (seq(marimba, ['D5', 'G5'], .07, [.7, 1]), .34), 'off': (seq(marimba, ['G5', 'D5'], .07, [.7, 1], bright=.5), .30),
 'open': (room(mix((air(.22, 500, 1900, .6), 0, .35), (marimba(N['D5'], .3), .09, .55)), .08), .26), 'close': (room(mix((air(.18, 1700, 480, .3), 0, .35), (marimba(N['G4'], .3, .5), .03, .5)), .08), .22),
 'page': (air(.24, 420, 1500, .5, .6), .16), 'menu': (mix((air(.26, 380, 1300, .55), 0, .5), (wood(N['D5'], .12), .15, .5)), .24),
 'lift': (mix((wood(N['D5'], .12, .02), 0, .8), (glide(N['G4'], N['D5'], .14, .08), .01, .3)), .30), 'drop': (room(mix((wood(N['G4'], .22, .04), 0, 1), (knock(.2, .02, 90, 500), 0, .8), (wood(N['D5'], .12, .014), .055, .28)), .12), .46),
 'pull': (wood(N['E5'], .06, .008) * .7, .14), 'ready': (room(seq(kalimba, ['D5', 'B5'], .06, [.6, 1], s=.9), .2), .36), 'snap': (mix((glide(260, 150, .2, .06, .03), 0, 1), (wood(N['A4'], .1), 0, .4)), .28),
 'fly': (room(mix((air(.55, 500, 3200, .35), 0, .7), (glide(N['D5'], N['D6'], .32, .16), .02, .22)), .16), .30), 'undo': (room(mix((air(.3, 2600, 600, .6), 0, .4), (marimba(N['G5']), .2, .8)), .1), .30),
 'coin': (mix((modes(N['B5'], [(1, 1, .05, 0), (2.76, .5, .08, 0), (5.4, .25, .05, 0)], .3), 0, .6), (modes(N['E6'], [(1, 1, .16, 0), (2.76, .35, .09, 0), (5.4, .14, .05, 0)], .5), .055, 1)), .26),
 'win': (room(mix((seq(kalimba, ['G4', 'B4', 'D5', 'G5', 'B5'], .085, [.7, .75, .8, .9, 1], s=1.4), 0, 1), (seq(marimba, ['G3', 'D4'], .17, s=.7), 0, .6), (kalimba(N['D6'], 1.4), .5, .5), (kalimba(N['G5'], 1.6), .5, .6)), .24, .9), .55),
 'gift': (room(mix((seq(kalimba, ['D5', 'E5', 'G5', 'A5', 'B5', 'D6', 'G6'], .06, s=1.2, soft=.7), 0, 1), (kalimba(N['G4'], 1.6), .42, .8), (air(.7, 1200, 5000, .5), .05, .16)), .28, 1.0), .50),
 'wilt': (room(mix((seq(kalimba, ['D5', 'B4', 'G4'], .19, [1, .85, .8], s=1.1, soft=.4), 0, 1), (air(.6, 900, 300, .4), .1, .15)), .2, .8), .36),
 'no': (seq(marimba, ['B3', 'B3'], .1, [1, .7], bright=.3), .34), 'yes': (room(seq(kalimba, ['G5', 'D6'], .075, [.8, 1], s=.9), .16), .36), 'done': (room(seq(marimba, ['D5', 'G5', 'B5'], .07, [.7, .8, 1]), .16), .40),
 'grow': (room(mix((glide(N['G3'], N['D5'], .5, .5), 0, .35), (seq(kalimba, ['G4', 'D5', 'G5'], .13, [.5, .7, 1], s=.9, soft=.5), .08, .9), (air(.5, 300, 1400, .7), 0, .22)), .18), .38),
 'poof': (mix((air(.26, 1500, 260, .15), 0, .8), (knock(.2, .025, 80, 400), 0, .8)), .34), 'bubble': (drop(420, 1150, .13), .26), 'water': (room(mix((drop(500, 1300, .15), 0, 1), (drop(700, 1700, .1), .11, .5)), .2), .30),
 'thud': (room(mix((glide(150, 58, .32, .12), 0, 1), (knock(.25, .03, 60, 380), 0, 1), (wood(N['G3'], .2, .03), 0, .35)), .1), .60), 'whistle': (room(mix((glide(1500, 2250, .13, .3, .012), 0, 1), (glide(2250, 1900, .3, .4, .016), .15, 1)) , .14), .24),
 'ring': (room(mix(*[(marimba(N[n], .5), i * .16, 1) for i, n in enumerate(['D5', 'G5', 'D5', 'G5'])]), .16), .42), 'buzz': (env(np.sign(np.sin(2 * np.pi * 148 * T(.3))) * .4 + noise(.3, 120, 700) * .4, .01, .05) * (.6 + .4 * np.sin(2 * np.pi * 26 * T(.3))), .12),
 'rep': (mix((wood(N['G4'], .14, .024), 0, 1), (kalimba(N['D5'], .5, .5), .012, .45)), .46), 'lamp': (room(mix((kalimba(N['G4'], 1.6, .4), 0, 1), (kalimba(N['D5'], 1.6, .5), .09, .7), (air(.5, 700, 2400, .3), 0, .14)), .26, .9), .38),
 'sleep': (room(mix(*[(kalimba(N[n], 1.8, .25), i * .34, g) for i, (n, g) in enumerate([('B4', .9), ('A4', .75), ('G4', .8)])]), .3, 1.1), .30), 'bell': (room(modes(N['G3'], [(1, 1, 1.6, 0), (2.0, .55, 1.1, .3), (2.99, .4, .8, .8), (4.2, .22, .45, .2), (5.4, .14, .3, .5), (1.004, .6, 1.8, 1)], 3.6, .004), .22, 1.2), .46),
 'thunder': (env(room(noise(2.6, 40, 420) * np.exp(-T(2.6) / .7) * (1 + .7 * np.sin(2 * np.pi * 3.1 * T(2.6))), .5, 1.2), .01, .6), .62), 'gust': (env(mix((air(1.9, 260, 700, .5, .7), 0, 1), (air(1.5, 700, 420, .4, .5), .3, .5)), .1, .3), .34), 'rumble': (env(noise(2.4, 35, 160) * (1 + .4 * np.sin(2 * np.pi * 7 * T(2.4))), .3, .9), .55),
 'fire': (env(mix((noise(2.0, 200, 1100), 0, .22), *[(knock(.03, .003, 900, 6500), .05 + 1.85 * rng.random(), .3 + rng.random()) for _ in range(46)]), .15, .5), .30), 'rain': (env(rain_noise(2.6), .5, .9), .26), 'harvest': (room(seq(kalimba, ['G4', 'A4', 'B4', 'D5', 'E5', 'G5'], .1, s=1.2), .22, .9), .42),
 'sea': (loop(sea()), .16),
 'v_pan': (voice([(1, 'a'), (1.12, 'o')], 262, .4), .26), 'v_kon': (voice([(1, 'e'), (1.2, 'i')], 330, .7), .22), 'v_fuku': (voice([(1, 'u'), (.94, 'u')], 233, .1, .13), .28), 'v_toki': (voice([(1, 'a'), (1.33, 'i')], 440, .9, .07), .20), 'v_yuzu': (voice([(1, 'o'), (.9, 'u')], 220, .2, .12), .28), 'v_kuro': (voice([(1, 'o')], 131, .3, .16), .32), 'v_poko': (voice([(1, 'i'), (1.12, 'o'), (1.25, 'i')], 392, .5, .055), .20),
}
if __name__ == '__main__':
    out = pathlib.Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True)
    for k, (x, p) in R.items():
        x = np.asarray(x, float); x = x - x.mean()
        if k != 'sea':
            q = np.abs(x) > np.abs(x).max() * .002; x = x[:len(x) - int(q[::-1].argmax())]; n = min(len(x) // 3, int(.012 * SR)); x[-n:] *= np.linspace(1, 0, n)
        x *= p / np.abs(x).max()
        r = 22050 if k == 'sea' else SR
        subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'f32le', '-ar', str(SR), '-ac', '1', '-i', '-', '-ar', str(r), '-c:a', 'libvorbis', '-q:a', '4', str(out / f'{k}.ogg')], input=x.astype('f4').tobytes(), check=True)
        print(f'{k:8s} {len(x) / SR:5.2f}s peak {p:.2f} rms {np.sqrt((x ** 2).mean()):.3f}')
