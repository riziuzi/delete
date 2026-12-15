"""Makes Bamboo's "Soft rain" focus sound (res/raw/focus_rain.ogg): a 24-second seamless loop.

Soft pink-ish noise (the steady hiss of rain on leaves), a low rumble, and scattered drops: short, filtered clicks
of random pitch, quieter in the distance. The loop's end is crossfaded into its start, so it repeats with no seam.

    python make_rain.py <out.ogg>        (needs numpy and ffmpeg on PATH)
"""
import os
import subprocess
import sys
import tempfile
import wave

import numpy as np

RATE = 44100
SECONDS = 24
FADE = 2.0  # crossfade for the seamless loop


def lowpass_fft(x, cutoff, slope=2.0):
    f = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(len(x), 1 / RATE)
    f *= 1 / (1 + (freqs / cutoff) ** (2 * slope)) ** 0.5
    return np.fft.irfft(f, len(x))


def bandpass_fft(x, lo, hi):
    f = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(len(x), 1 / RATE)
    f *= 1 / (1 + (freqs / hi) ** 4) ** 0.5
    f *= 1 / (1 + (lo / np.maximum(freqs, 1)) ** 4) ** 0.5
    return np.fft.irfft(f, len(x))


def main(out):
    rng = np.random.default_rng(7)
    n = int(RATE * (SECONDS + FADE))
    # Pink-ish hiss: white noise tilted down, band-limited (rain on leaves).
    white = rng.standard_normal(n)
    f = np.fft.rfft(white)
    freqs = np.fft.rfftfreq(n, 1 / RATE)
    f /= np.maximum(freqs, 20) ** 0.5
    hiss = np.fft.irfft(f, n)
    hiss = bandpass_fft(hiss, 250, 6500)
    hiss /= np.abs(hiss).max()
    # A slow swell, so it breathes.
    t = np.arange(n) / RATE
    swell = 0.82 + 0.12 * np.sin(2 * np.pi * t / 11.0) + 0.06 * np.sin(2 * np.pi * t / 4.7 + 1)
    hiss *= swell * 0.33

    # A low, distant rumble.
    rumble = lowpass_fft(rng.standard_normal(n), 120)
    rumble /= np.abs(rumble).max()
    rumble *= 0.10

    # Drops: short decaying clicks through a resonant band, random pitch and loudness.
    drops = np.zeros(n)
    count = int((SECONDS + FADE) * 38)
    for _ in range(count):
        at = rng.integers(0, n - 4000)
        length = rng.integers(500, 2600)
        pitch = rng.uniform(1400, 4800)
        env = np.exp(-np.arange(length) / (length / 5.0))
        tone = np.sin(2 * np.pi * pitch * np.arange(length) / RATE * (1 - 0.25 * np.arange(length) / length))
        noise = rng.standard_normal(length) * 0.6
        drop = (tone * 0.5 + noise * 0.5) * env
        loud = rng.uniform(0.02, 0.16) ** 1.4 * 3.0
        drops[at:at + length] += drop * loud
    drops = bandpass_fft(drops, 600, 7000)

    mix = hiss + rumble + drops
    # Seamless loop: crossfade the tail into the head.
    fade_n = int(RATE * FADE)
    body = mix[:int(RATE * SECONDS)].copy()
    tail = mix[int(RATE * SECONDS):int(RATE * SECONDS) + fade_n]
    ramp = np.linspace(0, 1, fade_n)
    body[:fade_n] = body[:fade_n] * ramp + tail * (1 - ramp)
    body /= np.abs(body).max()
    body *= 0.7

    # Slight stereo width: the right channel a few ms later, with its own drops mixed lower.
    delay = int(0.011 * RATE)
    right = np.roll(body, delay)
    stereo = np.stack([body, right], axis=1)
    pcm = (stereo * 32767).astype(np.int16)

    with tempfile.TemporaryDirectory() as d:
        wav = os.path.join(d, "rain.wav")
        with wave.open(wav, "wb") as w:
            w.setnchannels(2)
            w.setsampwidth(2)
            w.setframerate(RATE)
            w.writeframes(pcm.tobytes())
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-c:a", "libvorbis", "-q:a", "3", out], check=True)
    print("wrote", out, os.path.getsize(out), "bytes")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "focus_rain.ogg")
