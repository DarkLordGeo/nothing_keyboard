#!/usr/bin/env python3
"""Synthesizes Dotboard's original key click sounds (no third-party samples).

Each click is the sum of:
  * a very short band-passed noise transient (the crisp "tick" of the key cap),
  * one or two exponentially damped sine resonances (the soft "body" of the click),
  * a gentle low thump with a slight pitch drop.

Everything is generated deterministically from the parameters below and written as
48 kHz / 16-bit mono WAV, peak-normalised to -7 dBFS so playback never clips.
The resulting files are original works released under CC0 as part of this project.

Usage: python3 tools/generate_sounds.py  (writes into app/src/main/res/raw)
"""
import math
import os
import random
import struct
import wave

RATE = 48_000
OUT_DIR = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw")


def biquad_bandpass(samples, centre, q):
    w0 = 2 * math.pi * centre / RATE
    alpha = math.sin(w0) / (2 * q)
    b0, b1, b2 = alpha, 0.0, -alpha
    a0, a1, a2 = 1 + alpha, -2 * math.cos(w0), 1 - alpha
    b0, b1, b2, a1, a2 = b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0
    out, x1, x2, y1, y2 = [], 0.0, 0.0, 0.0, 0.0
    for x in samples:
        y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        out.append(y)
        x2, x1, y2, y1 = x1, x, y1, y
    return out


def click(seed, length_ms, tick_centre, tick_q, tick_tau_ms, tick_gain,
          bodies, thump_hz, thump_tau_ms, thump_gain, glide=0.35, body_glide=0.0):
    rnd = random.Random(seed)
    n = int(RATE * length_ms / 1000)
    noise = [rnd.uniform(-1, 1) for _ in range(n)]
    tick = biquad_bandpass(noise, tick_centre, tick_q)
    out = []
    phase_thump = 0.0
    phases = [0.0] * len(bodies)
    for i in range(n):
        t = i / RATE
        attack = min(1.0, t / 0.0004)  # 0.4 ms attack avoids a DC click
        s = tick_gain * tick[i] * math.exp(-t / (tick_tau_ms / 1000))
        for j, (freq, tau_ms, gain) in enumerate(bodies):
            # body_glide > 0 bends the resonance upwards (a "pop"), < 0 downwards.
            f = freq * (1.0 + body_glide * (1 - math.exp(-t / 0.006)))
            phases[j] += 2 * math.pi * f / RATE
            s += gain * math.sin(phases[j]) * math.exp(-t / (tau_ms / 1000))
        f = thump_hz * (1.0 + glide * math.exp(-t / 0.004))  # slight downward pitch glide
        phase_thump += 2 * math.pi * f / RATE
        s += thump_gain * math.sin(phase_thump) * math.exp(-t / (thump_tau_ms / 1000))
        out.append(s * attack)
    # 3 ms raised-cosine fade-out so the tail ends exactly at zero.
    fade = int(RATE * 0.003)
    for i in range(fade):
        out[n - fade + i] *= 0.5 * (1 + math.cos(math.pi * i / fade))
    peak = max(abs(v) for v in out) or 1.0
    target = 10 ** (-7 / 20)
    return [v / peak * target for v in out]


def write(name, data):
    path = os.path.join(OUT_DIR, name)
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, v)) * 32767)) for v in data))
    print(f"wrote {path} ({len(data) / RATE * 1000:.0f} ms)")


# Each profile: (standard key, delete key, space/return/modifier key) parameter sets.
PROFILES = {
    # Soft: light, slightly woody click (the default).
    "soft": (
        dict(seed=11, length_ms=42, tick_centre=3400, tick_q=1.4, tick_tau_ms=1.6, tick_gain=1.0,
             bodies=[(1850, 4.5, 0.32), (2900, 2.2, 0.16)], thump_hz=260, thump_tau_ms=5.0, thump_gain=0.22),
        dict(seed=23, length_ms=38, tick_centre=3900, tick_q=1.6, tick_tau_ms=1.3, tick_gain=1.0,
             bodies=[(2150, 3.6, 0.30), (3300, 1.8, 0.12)], thump_hz=300, thump_tau_ms=4.0, thump_gain=0.16),
        dict(seed=37, length_ms=55, tick_centre=2600, tick_q=1.2, tick_tau_ms=1.9, tick_gain=0.85,
             bodies=[(1250, 6.0, 0.36), (2100, 2.8, 0.12)], thump_hz=190, thump_tau_ms=8.0, thump_gain=0.34),
    ),
    # Crisp: short, bright glassy tick, closest to a phone's classic keyboard tick.
    "crisp": (
        dict(seed=41, length_ms=30, tick_centre=5200, tick_q=2.2, tick_tau_ms=0.9, tick_gain=1.0,
             bodies=[(3100, 2.4, 0.42), (4700, 1.2, 0.18)], thump_hz=420, thump_tau_ms=2.0, thump_gain=0.08),
        dict(seed=43, length_ms=30, tick_centre=5800, tick_q=2.4, tick_tau_ms=0.8, tick_gain=1.0,
             bodies=[(3500, 2.0, 0.40), (5100, 1.0, 0.15)], thump_hz=460, thump_tau_ms=1.8, thump_gain=0.06),
        dict(seed=47, length_ms=38, tick_centre=4200, tick_q=1.8, tick_tau_ms=1.1, tick_gain=0.9,
             bodies=[(2300, 3.2, 0.44), (3800, 1.6, 0.14)], thump_hz=330, thump_tau_ms=3.0, thump_gain=0.12),
    ),
    # Thock: deep, rounded mechanical-keyboard bottom-out.
    "thock": (
        dict(seed=53, length_ms=70, tick_centre=1900, tick_q=1.0, tick_tau_ms=2.4, tick_gain=0.55,
             bodies=[(620, 9.0, 0.40), (1150, 4.5, 0.20)], thump_hz=150, thump_tau_ms=13.0, thump_gain=0.55),
        dict(seed=59, length_ms=62, tick_centre=2200, tick_q=1.1, tick_tau_ms=2.0, tick_gain=0.6,
             bodies=[(720, 7.5, 0.38), (1300, 3.8, 0.18)], thump_hz=170, thump_tau_ms=11.0, thump_gain=0.5),
        dict(seed=61, length_ms=85, tick_centre=1500, tick_q=0.9, tick_tau_ms=2.8, tick_gain=0.5,
             bodies=[(480, 11.0, 0.42), (900, 5.5, 0.18)], thump_hz=120, thump_tau_ms=17.0, thump_gain=0.6),
    ),
    # Typewriter: sharp metallic clack with a short ring.
    "typewriter": (
        dict(seed=67, length_ms=60, tick_centre=4600, tick_q=3.0, tick_tau_ms=1.4, tick_gain=1.0,
             bodies=[(2650, 12.0, 0.20), (5300, 6.0, 0.08), (1150, 3.0, 0.25)], thump_hz=230, thump_tau_ms=4.0, thump_gain=0.2),
        dict(seed=71, length_ms=55, tick_centre=5000, tick_q=3.0, tick_tau_ms=1.2, tick_gain=1.0,
             bodies=[(2900, 10.0, 0.18), (5800, 5.0, 0.07), (1300, 2.6, 0.22)], thump_hz=250, thump_tau_ms=3.5, thump_gain=0.18),
        dict(seed=73, length_ms=80, tick_centre=3600, tick_q=2.4, tick_tau_ms=1.8, tick_gain=0.9,
             bodies=[(2100, 16.0, 0.20), (4200, 8.0, 0.07), (900, 4.0, 0.28)], thump_hz=180, thump_tau_ms=6.0, thump_gain=0.3),
    ),
    # Bubble: soft, round pop with an upward pitch bend.
    "bubble": (
        dict(seed=79, length_ms=48, tick_centre=2400, tick_q=1.0, tick_tau_ms=0.6, tick_gain=0.25,
             bodies=[(900, 9.0, 0.9)], thump_hz=300, thump_tau_ms=3.0, thump_gain=0.1, body_glide=0.55),
        dict(seed=83, length_ms=44, tick_centre=2600, tick_q=1.0, tick_tau_ms=0.6, tick_gain=0.25,
             bodies=[(780, 8.0, 0.9)], thump_hz=280, thump_tau_ms=3.0, thump_gain=0.1, body_glide=-0.3),
        dict(seed=89, length_ms=58, tick_centre=2000, tick_q=1.0, tick_tau_ms=0.7, tick_gain=0.25,
             bodies=[(620, 11.0, 0.9)], thump_hz=240, thump_tau_ms=4.0, thump_gain=0.12, body_glide=0.45),
    ),
    # Wood: dry knock on a small wooden block.
    "wood": (
        dict(seed=97, length_ms=45, tick_centre=2800, tick_q=1.3, tick_tau_ms=1.0, tick_gain=0.7,
             bodies=[(1050, 5.5, 0.55), (2350, 2.5, 0.25)], thump_hz=330, thump_tau_ms=3.5, thump_gain=0.2),
        dict(seed=101, length_ms=42, tick_centre=3100, tick_q=1.4, tick_tau_ms=0.9, tick_gain=0.7,
             bodies=[(1250, 4.8, 0.55), (2650, 2.2, 0.22)], thump_hz=360, thump_tau_ms=3.0, thump_gain=0.18),
        dict(seed=103, length_ms=55, tick_centre=2300, tick_q=1.2, tick_tau_ms=1.2, tick_gain=0.7,
             bodies=[(820, 7.0, 0.58), (1900, 3.0, 0.22)], thump_hz=260, thump_tau_ms=5.0, thump_gain=0.25),
    ),
}


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    for old in os.listdir(OUT_DIR):
        if old.startswith("click_") and old.endswith(".wav"):
            os.remove(os.path.join(OUT_DIR, old))
    for name, (standard, delete, space) in PROFILES.items():
        write(f"click_{name}_standard.wav", click(**standard))
        write(f"click_{name}_delete.wav", click(**delete))
        write(f"click_{name}_space.wav", click(**space))


if __name__ == "__main__":
    main()
