#!/usr/bin/env python3
"""Generate Forgive's ORIGINAL synthesized sounds (no Mojang/C418 audio).

Writes .ogg files into src/main/resources/assets/forgive/sounds/ using ffmpeg.
Run: python tools/generate_sounds.py
"""
import math
import os
import random
import struct
import subprocess
import tempfile
import wave

SR = 22050
OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources",
                   "assets", "forgive", "sounds")


def render(duration, tone_fn):
    n = int(SR * duration)
    buf = [0.0] * n
    tone_fn(buf)
    peak = max(1e-6, max(abs(x) for x in buf))
    scale = 0.85 / peak
    frames = b"".join(struct.pack("<h", int(max(-1.0, min(1.0, x * scale)) * 32767)) for x in buf)
    return frames


def add_tone(buf, freq, start, dur, amp, decay=2.0, harmonics=(1.0, 0.4, 0.15)):
    s = int(start * SR)
    n = int(dur * SR)
    for i in range(n):
        idx = s + i
        if idx >= len(buf):
            break
        t = i / SR
        env = math.exp(-decay * t) * min(1.0, t * 40.0)
        v = 0.0
        for h, ha in enumerate(harmonics, start=1):
            v += ha * math.sin(2 * math.pi * freq * h * t)
        buf[idx] += amp * env * v


def ambience(buf):
    rng = random.Random(7)
    # Slow minor pad drone: A2, E3, C4 drifting in and out.
    for freq, start, dur in [(110.0, 0.0, 24.0), (164.8, 2.0, 20.0),
                             (130.8, 6.0, 16.0), (98.0, 12.0, 12.0)]:
        add_tone(buf, freq, start, dur, 0.16, decay=0.25, harmonics=(1.0, 0.5, 0.2, 0.08))
    # Sparse distant piano-ish notes.
    notes = [220.0, 261.6, 329.6, 392.0, 440.0, 523.3]
    t = 1.5
    while t < 22.0:
        add_tone(buf, rng.choice(notes), t, 3.0, 0.10, decay=1.1)
        t += rng.uniform(2.5, 5.0)


def music_box(buf):
    # Original music-box melody (random walk, A minor), slightly detuned.
    rng = random.Random(42)
    scale = [440.0, 523.25, 587.33, 659.25, 783.99, 880.0]
    idx = 2
    t = 0.5
    while t < 19.0:
        freq = scale[idx] * rng.choice([1.0, 1.0, 0.997])
        add_tone(buf, freq, t, 1.6, 0.16, decay=2.2, harmonics=(1.0, 0.25))
        add_tone(buf, freq * 2, t, 1.2, 0.05, decay=3.0, harmonics=(1.0,))
        idx = max(0, min(len(scale) - 1, idx + rng.choice([-2, -1, 0, 1, 2])))
        t += rng.choice([0.55, 0.8, 1.1, 1.6])


def error_blip(buf):
    # Short corrupted buzz when F3/F5 is refused.
    for i, x in enumerate(buf):
        t = i / SR
        if t > 0.22:
            break
        freq = 190.0 - 400.0 * t
        square = 1.0 if math.sin(2 * math.pi * freq * t) >= 0 else -1.0
        buf[i] = 0.35 * square * math.exp(-6.0 * t) + random.uniform(-0.05, 0.05) * math.exp(-10.0 * t)


def save(name, duration, fn):
    os.makedirs(OUT, exist_ok=True)
    frames = render(duration, fn)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        wav_path = tmp.name
    with wave.open(wav_path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(frames)
    ogg_path = os.path.join(OUT, name + ".ogg")
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", wav_path, ogg_path], check=True)
    os.remove(wav_path)
    print("wrote", ogg_path, os.path.getsize(ogg_path), "bytes")


if __name__ == "__main__":
    save("old_ambience", 24.0, ambience)
    save("old_music_box", 20.0, music_box)
    save("error_blip", 0.3, error_blip)
