#!/usr/bin/env python3
"""Makes the live launch's own assets from nothing: the vapour sprites and its three sounds.

Usage: nix shell nixpkgs#ffmpeg -c python3 tools/launch/gen_assets.py
Everything is synthesised here from fixed seeds, so the project owns it and can remake it. Needs numpy, Pillow, ffmpeg.
"""
import pathlib
import subprocess

import numpy as np
from PIL import Image

ASSETS = pathlib.Path(__file__).resolve().parents[2] / "src/main/resources/assets/arffornia"
RATE = 44100
SPRITE = 16
SPRITES = 4


def puffs() -> Image.Image:
    """Four 16 px puffs: a cluster of discs, lit from the upper left, three flat tones and a stepped edge."""
    rng = np.random.default_rng(33)
    sheet = np.zeros((SPRITE, SPRITE * SPRITES, 4), np.uint8)
    yy, xx = np.mgrid[0:SPRITE, 0:SPRITE] + 0.5
    for index in range(SPRITES):
        height = np.zeros((SPRITE, SPRITE))
        for _ in range(9):
            angle, reach, radius = rng.uniform(0, 2 * np.pi), rng.uniform(0, 3.6), rng.uniform(2.4, 4.3)
            cx, cy = 8 + reach * np.cos(angle), 8 + reach * np.sin(angle)
            height = np.maximum(height, np.sqrt(np.clip(radius**2 - (xx - cx) ** 2 - (yy - cy) ** 2, 0, None)))
        dy, dx = np.gradient(height)
        lit = (dx + dy) * 0.5 + height * 0.09
        tone = np.select([lit > 0.42, lit > 0.05], [255, 236], 206)
        alpha = np.select([height > 1.7, height > 0.9, height > 0], [235, 160, 80], 0)
        cell = sheet[:, index * SPRITE:(index + 1) * SPRITE]
        cell[..., :3] = tone[..., None]
        cell[..., 3] = alpha
    return Image.fromarray(sheet)


def noise(seconds: float, low: float, high: float, seed: int) -> np.ndarray:
    """Noise between two frequencies, with soft shoulders so it does not ring."""
    count = int(seconds * RATE)
    spectrum = np.fft.rfft(np.random.default_rng(seed).standard_normal(count))
    frequency = np.maximum(np.fft.rfftfreq(count, 1 / RATE), 1e-3)
    band = 1 / (1 + (low / frequency) ** 4) / (1 + (frequency / high) ** 4)
    out = np.fft.irfft(spectrum * band, count)
    return out / np.std(out)


def ramp(seconds: float, *points: tuple[float, float]) -> np.ndarray:
    t = np.arange(int(seconds * RATE)) / RATE
    return np.interp(t, [p[0] for p in points], [p[1] for p in points])


def slow(seconds: float, rate: float, depth: float, seed: int) -> np.ndarray:
    """A slow uneven swell, what makes a far rumble roll."""
    count = int(seconds * rate) + 2
    knots = np.random.default_rng(seed).uniform(1 - depth, 1, count)
    return np.interp(np.arange(int(seconds * RATE)) / RATE, np.arange(count) / rate, knots)


def tone(seconds: float, frequency: np.ndarray) -> np.ndarray:
    return np.sin(2 * np.pi * np.cumsum(frequency) / RATE)


def capsule() -> np.ndarray:
    s = 14.0
    body = noise(s, 45, 150, 1) * slow(s, 5, 0.45, 2) * ramp(s, (0, 0), (1.6, 1), (5, 0.8), (12, 0.12), (s, 0))
    air = noise(s, 250, 900, 3) * slow(s, 9, 0.6, 4) * ramp(s, (0, 0), (1.2, 0.35), (4, 0.16), (9, 0), (s, 0))
    return body + air


def cable() -> np.ndarray:
    s = 17.0
    pitch = ramp(s, (0, 74), (2.5, 55), (3.2, 55), (14.5, 82), (s, 104))
    motor = sum(tone(s, pitch * k) * a for k, a in ((1, 1.0), (2.01, 0.5), (3.02, 0.22), (5.03, 0.08)))
    motor *= ramp(s, (0, 0), (0.8, 0.5), (2.4, 0.9), (2.6, 0.35), (3.4, 0.9), (10, 0.5), (14, 0.35), (16, 0.2), (s, 0)) * slow(s, 6, 0.25, 5)
    low = noise(s, 40, 120, 6) * ramp(s, (0, 0), (2, 0.35), (3, 0.6), (9, 0.25), (s, 0))
    out = motor + low
    t = np.arange(len(out)) / RATE
    for at, strength in ((2.5, 1.6), (14.5, 0.8)):
        since = np.clip(t - at, 0, None)
        strike = sum(np.sin(2 * np.pi * f * since) * np.exp(-since * d) for f, d in ((61, 2.2), (147, 3.1), (233, 4.0), (391, 6.0)))
        out += strike * strength * (t >= at) * np.clip(since / 0.012, 0, 1)
    return out


def streak() -> np.ndarray:
    s = 14.0
    body = noise(s, 50, 210, 7) * slow(s, 8, 0.5, 8) * ramp(s, (0, 0), (0.9, 1), (5.3, 0.6), (5.6, 0.25), (6.2, 0.7), (12, 0.1), (s, 0))
    grains = np.random.default_rng(9)
    crackle = np.zeros(int(s * RATE))
    for at in grains.uniform(0.6, 10, 420):
        start, length = int(at * RATE), int(grains.uniform(0.004, 0.02) * RATE)
        crackle[start:start + length] += grains.standard_normal(length) * np.linspace(1, 0, length) ** 2 * grains.uniform(0.3, 1)
    spectrum = np.fft.rfft(crackle)
    spectrum /= 1 + (np.fft.rfftfreq(len(crackle), 1 / RATE) / 1400) ** 4
    crackle = np.fft.irfft(spectrum, len(crackle))
    return body + crackle * 1.6 * ramp(s, (0, 0), (1, 1), (10, 0.1), (s, 0))


def write_sound(name: str, wave: np.ndarray) -> None:
    fade = int(0.5 * RATE)
    wave[:fade] *= np.linspace(0, 1, fade)
    wave[-fade:] *= np.linspace(1, 0, fade)
    wave = np.tanh(wave / np.max(np.abs(wave)) * 1.4)
    wave = wave / np.max(np.abs(wave)) * 0.8
    target = ASSETS / "sounds/launch" / f"{name}.ogg"
    target.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "-",
                    "-c:a", "libvorbis", "-q:a", "3", "-fflags", "+bitexact", "-flags:a", "+bitexact", str(target)],
                   input=(wave * 32767).astype("<i2").tobytes(), check=True)


def main() -> None:
    texture = ASSETS / "textures/environment/launch_puffs.png"
    texture.parent.mkdir(parents=True, exist_ok=True)
    puffs().save(texture)
    write_sound("capsule", capsule())
    write_sound("cable", cable())
    write_sound("streak", streak())


if __name__ == "__main__":
    main()
