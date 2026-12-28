#!/usr/bin/env python3
"""Composes the adaptive soundtrack of the game from nothing but mathematics: no samples, no
recordings and no third-party material. The five themes written here are original work for this project.

    pip install numpy && python3 tools/music/compose.py [theme ...]     (needs ffmpeg with libvorbis)

The match themes stay close to C minor, the key of music_match.ogg, so that a crossfade between any
two of them does not clash. The result themes are in D, like the fanfares they follow. Notes and echoes that pass the end are wrapped to the beginning, which
makes every file a seamless loop.
"""
import os, re, subprocess, sys
import numpy as np

SR = 44100
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../app/src/main/res/raw')
rng = np.random.default_rng(21)

def t(d): return np.arange(int(d * SR)) / SR
KEY = 0   # semitones above the written key
def hz(m): return 440 * 2 ** ((m + KEY - 69) / 12)
def noise(d): return rng.standard_normal(int(d * SR))
def band(x, lo=None, hi=None, order=2):
    spectrum = np.fft.rfft(x); f = np.fft.rfftfreq(len(x), 1 / SR) + 1e-9; g = np.ones_like(f)
    if hi: g /= np.sqrt(1 + (f / hi) ** (2 * order))
    if lo: g /= np.sqrt(1 + (lo / f) ** (2 * order))
    return np.fft.irfft(spectrum * g, len(x))

# ---------------------------------------------------------------- instruments
def env(n, d, attack, release): return np.sin(np.clip(n / attack, 0, 1) * np.pi / 2) ** 2 * np.clip((d - n) / release, 0, 1) ** 1.5

def strings(f, d, attack=.5, release=.9, bright=1500, players=5):
    n = t(d); x = np.zeros(len(n))
    for det in np.linspace(-.006, .006, players):
        ph = 2 * np.pi * f * (1 + det) * n + .22 * np.sin(2 * np.pi * rng.uniform(4.6, 5.6) * n + rng.random() * 6) * np.minimum(1, n / .6) + rng.random() * 6
        for k in range(1, 15):
            if f * k < 9000: x += np.sin(k * ph) / k
    return band(x, f * .8, bright) * env(n, d, attack, release) / players

def spiccato(f, d=.26, bright=2600):
    n = t(d); x = np.zeros(len(n))
    for det in (-.004, 0, .005):
        ph = 2 * np.pi * f * (1 + det) * n + rng.random() * 6
        for k in range(1, 18):
            if f * k < 9000: x += np.sin(k * ph) / k * np.exp(-n * (5 + k * 1.6))
    return (band(x, f * .8, bright) * .5 + band(noise(d), 1500, 6000) * np.exp(-n * 60) * .05) * np.minimum(1, n / .006) * np.clip((d - n) / .05, 0, 1)

def brass(f, d, attack=.07, release=.25, power=1.):
    """The louder the tone, the more overtones: that is what makes it sound like brass."""
    n = t(d); e = env(n, d, attack, release) * (.82 + .18 * np.exp(-n * 5)); x = np.zeros(len(n))
    for det in (-.0025, .0025):
        ph = 2 * np.pi * f * (1 + det) * n + .10 * np.sin(2 * np.pi * 5 * n) * np.minimum(1, n) + rng.random() * 6
        for k in range(1, 17):
            if f * k < 8000: x += np.sin(k * ph) * (np.maximum(e, 1e-6) * power) ** (.5 + k * .22) / k ** .55
    return band(x, 60, 3800) * .30

def choir(f, d, attack=.4, release=.8, vowel='a'):
    n = t(d); src = np.zeros(len(n))
    for det in (-.005, .001, .006):
        ph = 2 * np.pi * f * (1 + det) * n + .3 * np.sin(2 * np.pi * rng.uniform(4.7, 5.5) * n + rng.random() * 6) + rng.random() * 6
        for k in range(1, 26):
            if f * k < 7000: src += np.sin(k * ph) / k ** .75
    spectrum = np.fft.rfft(src); q = np.fft.rfftfreq(len(src), 1 / SR); x = 0
    for centre, width, gain in {'a': ((730, 120, 1), (1150, 140, .6), (2700, 260, .2)), 'o': ((430, 90, 1), (820, 110, .45), (2600, 250, .10))}[vowel]:
        x = x + np.fft.irfft(spectrum * np.exp(-((q - centre) / width) ** 2 / 2), len(src)) * gain
    return x * env(n, d, attack, release) * .25

def harp(f, d=1.8):
    n = t(d); return sum(np.sin(2 * np.pi * f * k * n) * np.exp(-n * (2.4 + k * 1.5)) / k ** 1.35 for k in range(1, 9)) * np.minimum(1, n / .004) * np.clip((d - n) / .1, 0, 1)
def piano(f, d=3.):
    n = t(d); x = sum(np.sin(2 * np.pi * f * k * np.sqrt(1 + .0004 * k * k) * n) * np.exp(-n * (.9 + k * .55)) / k ** 1.5 for k in range(1, 12) if f * k < 9000)
    return (x + band(noise(d), 200, 1500) * np.exp(-n * 60) * .12) * np.minimum(1, n / .003) * np.clip((d - n) / .2, 0, 1)
def bell(f, d):
    n = t(d); return sum(a * np.sin(2 * np.pi * f * r * n + p) * np.exp(-n * k * 3.2 / d) for r, a, k, p in ((1, 1, 1, 0), (2, .4, 1.6, 1), (2.76, .3, 2.2, 2), (5.4, .12, 3.6, .5))) * np.clip((d - n) / .1, 0, 1)
def drum(high=92, low=46, d=.9, slap=.35):
    n = t(d); body = np.sin(2 * np.pi * np.cumsum(low + (high - low) * np.exp(-n * 26)) / SR) * np.exp(-n * 6.5)
    return (body + band(noise(d), 120, 1400) * np.exp(-n * 34) * slap) * np.clip((d - n) / .05, 0, 1)
def timpani(m, d=1.6):
    n = t(d); f = hz(m); return sum(a * np.sin(2 * np.pi * f * r * n) * np.exp(-n * k) for r, a, k in ((1, 1, 3), (1.5, .55, 4), (1.99, .35, 5), (2.44, .2, 7))) * np.minimum(1, n / .003) + band(noise(d), 80, 900) * np.exp(-n * 40) * .3
def snare(d=.22): n = t(d); return band(noise(d), 900, 7000) * np.exp(-n * 24) * .5 + np.sin(2 * np.pi * 185 * n) * np.exp(-n * 30) * .5
def tick(high): n = t(.06); return (np.sin(2 * np.pi * (2350 if high else 1750) * n) + .5 * np.sin(2 * np.pi * (4100 if high else 3300) * n)) * np.exp(-n * 95) * np.minimum(1, n / .0008)
def swell(d): n = t(d); return band(noise(d), 2500, 9000) * (n / d) ** 3 * np.clip((d - n) / .04, 0, 1)
def crash(d=2.6): n = t(d); return band(noise(d), 2800, 11000) * np.exp(-n * 2.2) * np.minimum(1, n / .003) * np.clip((d - n) / .2, 0, 1)

# ---------------------------------------------------------------- mixing on a circular timeline
class Song:
    def __init__(self, bpm, bars, beats=4):
        self.beat = 60 / bpm; self.x = np.zeros((2, round(bars * beats * self.beat * SR)))
    def add(self, sound, beat, gain, pan=0.):
        i = np.arange(len(sound)) + int(beat * self.beat * SR); i %= self.x.shape[1]
        np.add.at(self.x[0], i, sound * gain * np.cos((pan + 1) * np.pi / 4) * 1.2)
        np.add.at(self.x[1], i, sound * gain * np.sin((pan + 1) * np.pi / 4) * 1.2)
    def hall(self, d, wet, bright=3200):
        n = self.x.shape[1]; k = t(d); out = []
        for c in (0, 1):
            r = band(noise(d) * np.exp(-k * 6 / d), 140, bright); r /= np.sqrt((r ** 2).sum())
            out.append(self.x[c] + wet * np.fft.irfft(np.fft.rfft(self.x[c]) * np.fft.rfft(np.pad(r, (0, n - len(r)))), n))
        return np.array(out)

def save(name, x, lufs):
    """Soft peaks, a common loudness, and never more than -4 dBFS, which leaves room for a crossfade."""
    x = x - x.mean(axis=1, keepdims=True)
    def write(y, path=None):
        raw = (np.clip(y, -1, 1).T * 32767).astype('<i2').tobytes(); src = ['ffmpeg', '-y', '-hide_banner', '-f', 's16le', '-ar', str(SR), '-ac', '2', '-i', '-']
        if path: subprocess.run(src + ['-loglevel', 'error', '-map_metadata', '-1', '-fflags', '+bitexact', '-c:a', 'libvorbis', '-q:a', '3', path], input=raw, check=True)
        else: return float(re.findall(r'I:\s+(-?[\d.]+) LUFS', subprocess.run(src + ['-af', 'ebur128', '-f', 'null', '-'], input=raw, capture_output=True).stderr.decode())[-1])
    limit = 10 ** (-4.6 / 20); x = x / np.abs(x).max() * limit
    for _ in range(6):
        gain = 10 ** ((lufs - write(x)) / 20)
        if abs(gain - 1) < .02: break
        x = x * gain; knee = limit * .6; a = np.abs(x)
        x = np.where(a > knee, np.sign(x) * (knee + (limit - knee) * np.tanh((a - knee) / (limit - knee))), x)
    write(x, os.path.join(OUT, name + '.ogg'))
    print(f'{name}: {x.shape[1] / SR:.1f} s, {write(x):.1f} LUFS, peak {20 * np.log10(np.abs(x).max()):.1f} dBFS')

# ---------------------------------------------------------------- the themes
def opening():
    """Cinematic: strings in motion, horns call, the choir answers."""
    s = Song(92, 16); bars = [(36, (48, 55, 60, 63)), (36, (48, 55, 60, 63)), (32, (48, 56, 60, 63)), (32, (48, 56, 60, 63)), (39, (46, 55, 58, 63)), (34, (46, 53, 58, 62)), (41, (48, 53, 56, 60)), (31, (47, 50, 55, 59)),
        (36, (48, 55, 60, 63)), (32, (48, 56, 60, 63)), (39, (46, 55, 58, 63)), (34, (46, 53, 58, 65)), (41, (48, 56, 60, 65)), (32, (48, 56, 60, 63)), (31, (48, 50, 55, 60)), (31, (47, 50, 55, 59))]
    pattern = (0, 2, 1, 2, 3, 2, 1, 2)
    for b, (root, tones) in enumerate(bars):
        at = b * 4; full = b >= 8
        for i, m in enumerate(tones): s.add(strings(hz(m), 4 * s.beat + .8, .35, .9, 1700), at, .16, -.6 + i * .4)
        s.add(strings(hz(root), 4 * s.beat + .5, .15, .6, 600), at, .34); s.add(strings(hz(root + 12), 4 * s.beat + .5, .15, .6, 700), at, .16)
        for i in range(8): s.add(spiccato(hz(tones[pattern[i]] + 12)), at + i / 2, .30 if i % 4 == 0 else .20, .35 - .1 * (i % 3))
        if full:
            for i, m in enumerate(tones[1:]): s.add(choir(hz(m + 12), 4 * s.beat + .6), at, .13, -.3 + i * .3)
            for i in range(8): s.add(spiccato(hz(root + 12), .24, 1500), at + i / 2, .24, -.4)
        s.add(timpani(root + 12 if root < 36 else root), at, .42); s.add(drum(), at, .30)
        if b % 2: s.add(drum(80, 42), at + 2.5, .20); s.add(timpani(43), at + 3, .24); s.add(timpani(43), at + 3.5, .28)
    horn = [(2, 55, 1), (3, 60, 1), (4, 63, 3), (7, 62, 1), (8, 60, 3), (11, 63, 1), (12, 68, 4), (16, 67, 2), (18, 65, 2), (20, 62, 3), (24, 65, 2), (26, 63, 2), (28, 62, 3)]
    for at, m, l in horn: s.add(brass(hz(m), l * s.beat + .15, .09, .3, .85), at, .30, -.25)
    high = [(32, 67, 3), (35, 72, 1), (36, 75, 3), (39, 74, 1), (40, 70, 4), (44, 74, 2), (46, 77, 2), (48, 80, 3), (51, 79, 1), (52, 75, 4), (56, 74, 3), (59, 72, 1), (60, 71, 3)]
    for at, m, l in high: s.add(brass(hz(m - 12), l * s.beat + .15, .08, .3, .95), at, .28, -.25); s.add(strings(hz(m), l * s.beat + .4, .12, .4, 3200), at, .20, .3)
    s.add(swell(2 * s.beat), 30, .18); s.add(crash(), 32, .12); s.add(crash(), 0, .07)
    save('music_opening', s.hall(2.8, .5), -14.5)

def tension():
    """Critical moment: a clock ticks, the basses pulse and close dissonances keep rising."""
    s = Song(116, 16); pedal = [36, 36, 36, 36, 37, 37, 36, 36, 39, 39, 38, 38, 37, 37, 35, 35]
    for b, root in enumerate(pedal):
        at = b * 4; heat = b / 15
        for i in range(8): s.add(spiccato(hz(root + (12 if i in (3, 6) else 0)), .22, 1100), at + i / 2, .52 if i % 2 == 0 else .36, -.1)
        s.add(strings(hz(root), 4 * s.beat + .3, .1, .3, 420), at, .34)
        for i in range(4): s.add(tick(i % 2 == 0), at + i, .15, .5); s.add(tick(False), at + i + .5, .05, .5)
        s.add(drum(70, 38, 1.1, .15), at, .50); s.add(drum(66, 38, .9, .1), at + .38, .32)                      # heartbeat
        if b % 4 == 3:
            for i in range(8): s.add(snare(), at + 2 + i / 4, .05 + .02 * i, .15)
    clusters = [(60, 63, 67, 68), (60, 63, 67, 68), (61, 65, 67, 68), (60, 63, 66, 67), (63, 66, 69, 70), (62, 65, 68, 69), (61, 65, 68, 72), (59, 62, 65, 68)]
    for i, tones in enumerate(clusters):
        n = t(8 * s.beat + .5); shake = .62 + .38 * np.sin(2 * np.pi * 11 * n)                                     # bowed tremolo
        for j, m in enumerate(tones): s.add(strings(hz(m + (12 if i >= 4 else 0)), len(n) / SR, 1.6, .7, 2400) * shake, i * 8, .22, -.6 + j * .4)
        s.add(choir(hz(tones[0]), 8 * s.beat + .4, 1.8, .7, 'o'), i * 8, .16 + .02 * i)
    for at, m, l in [(6, 68, 1), (7, 67, 1), (14, 68, 1), (15, 67, 1), (22, 73, 1), (23, 72, 1), (30, 72, 1), (31, 70, 1), (36, 75, 2), (38, 74, 2), (44, 74, 2), (46, 72, 2), (52, 73, 2), (54, 72, 2), (60, 71, 3)]:
        s.add(brass(hz(m - 12), l * s.beat + .1, .05, .15, .8), at, .26, -.35); s.add(piano(hz(m + 12), 2.2), at, .14, .3)
    s.add(swell(4 * s.beat), 28, .16); s.add(swell(4 * s.beat), 60, .13)
    save('music_tension', s.hall(1.8, .32), -14.5)

def boss():
    """The last battle: heavy drums, a brass riff and a chanting choir."""
    s = Song(132, 24); prog = [(36, (60, 63, 67)), (36, (60, 63, 67)), (32, (60, 63, 68)), (31, (59, 62, 67)), (36, (60, 63, 67)), (39, (58, 63, 67)), (41, (60, 65, 68)), (31, (59, 62, 67))]
    riff = [(0, 0), (.75, 0), (1.5, 12), (2, 0), (2.75, 3), (3.25, 1)]
    for b in range(24):
        root, tones = prog[b % 8]; at = b * 4; part = b // 8
        for beat, step in riff:
            s.add(brass(hz(root + step), .30, .02, .10, 1.), at + beat, .40, -.2); s.add(spiccato(hz(root + 12 + step), .24, 2200), at + beat, .34, .2)
        for beat, v in ((0, 1), (.75, .55), (1.5, .8), (2, .45), (2.5, .9), (3.25, .6), (3.5, .7)): s.add(drum(105, 44, .8, .5), at + beat, .46 * v, .15 * (-1 if beat % 1 else 1))
        for beat in (1, 3): s.add(snare(), at + beat, .20, .1)
        for i in range(16): s.add(tick(False), at + i / 4, .025 + .02 * (i % 4 == 0), -.4)
        s.add(strings(hz(root), 4 * s.beat + .2, .04, .2, 520), at, .30)
        for i, m in enumerate(tones): s.add(strings(hz(m), 4 * s.beat + .3, .08, .35, 2100), at, .15, -.5 + i * .5)
        if part >= 1:                                                                                             # chant
            for beat, l in ((0, .9), (1, .4), (1.5, .4), (2, 1.8)):
                for i, m in enumerate(tones): s.add(choir(hz(m), l * s.beat + .15, .05, .15), at + beat, .24, -.4 + i * .4)
        if part == 2:
            for i in range(8): s.add(spiccato(hz(tones[(0, 1, 2, 1, 2, 1, 2, 1)[i]] + 12), .2, 3600), at + i / 2, .24, .45)
        if b % 8 == 7:
            for i in range(8): s.add(drum(130 - i * 6, 60 - i * 2, .5, .5), at + 2 + i / 4, .20 + .035 * i, -.5 + i / 7)
    lead = [(32, 72, 2), (34, 75, 1), (35, 74, 1), (36, 72, 3), (39, 70, 1), (40, 68, 2), (42, 72, 2), (44, 71, 3), (48, 72, 2), (50, 79, 2), (52, 77, 1), (53, 75, 1), (54, 74, 2), (56, 77, 2), (58, 80, 2), (60, 79, 3)]
    for at, m, l in lead + [(a + 32, m, l) for a, m, l in lead]:
        s.add(brass(hz(m - 12), l * s.beat + .1, .04, .18, 1.), at, .36, -.3)
        if at >= 64: s.add(strings(hz(m + 12), l * s.beat + .2, .06, .25, 4200), at, .15, .35)
    for at in (0, 32, 64): s.add(crash(), at, .13, .3)
    s.add(swell(4 * s.beat), 28, .15); s.add(swell(4 * s.beat), 60, .18); s.add(swell(3 * s.beat), 92.5, .13)
    save('music_boss', s.hall(1.6, .28, 4000), -14)

def victory():
    """The crown is won: a major key, open horns, harp and bells."""
    s = Song(96, 12); bars = [(36, (52, 55, 60, 64)), (41, (53, 57, 60, 65)), (43, (50, 55, 59, 62)), (36, (52, 55, 60, 64)), (45, (52, 57, 60, 64)), (41, (53, 57, 60, 65)), (38, (53, 57, 62, 65)), (43, (50, 55, 59, 65)),
        (44, (51, 56, 60, 63)), (46, (50, 53, 58, 65)), (36, (52, 55, 60, 67)), (36, (52, 55, 60, 64))]
    for b, (root, tones) in enumerate(bars):
        at = b * 4
        for i, m in enumerate(tones): s.add(strings(hz(m), 4 * s.beat + .9, .3, .9, 2100), at, .18, -.6 + i * .4); s.add(choir(hz(m + 12), 4 * s.beat + .7), at, .08, .5 - i * .3)
        s.add(strings(hz(root), 4 * s.beat + .5, .12, .6, 620), at, .30)
        for i in range(8): s.add(harp(hz((tones + tuple(m + 12 for m in tones))[(0, 1, 2, 3, 4, 3, 2, 1)[i]] + 12)), at + i / 2, .15, .5 * np.sin(i * 1.3))
        s.add(timpani(root if root >= 36 else root + 12), at, .34)
        if b % 4 == 3: [s.add(timpani(43), at + 2 + i / 2, .16 + .05 * i) for i in range(4)]
    tune = [(0, 67, 1.5), (1.5, 72, .5), (2, 76, 2), (4, 77, 1.5), (5.5, 76, .5), (6, 72, 2), (8, 74, 1.5), (9.5, 76, .5), (10, 79, 2), (12, 76, 3), (16, 76, 1.5), (17.5, 74, .5), (18, 72, 2), (20, 69, 2), (22, 72, 2), (24, 74, 1.5), (25.5, 77, .5), (26, 81, 2), (28, 79, 3),
        (32, 80, 2), (34, 75, 2), (36, 77, 2), (38, 82, 2), (40, 79, 4), (44, 76, 1), (45, 72, 2)]
    for at, m, l in tune: s.add(brass(hz(m - 12), l * s.beat + .12, .06, .3, .9), at, .34, -.2); s.add(bell(hz(m + 12), 1.8), at, .07, .4)
    s.add(crash(), 0, .10); s.add(swell(2 * s.beat), 30, .12); s.add(crash(), 32, .10)
    save('music_victory', s.hall(2.8, .5, 4000), -15)

def defeat():
    """The hall is empty: a slow piano, one low voice and distant choir."""
    s = Song(58, 8); bars = [(36, (48, 55, 60, 63)), (32, (48, 56, 60, 63)), (41, (48, 53, 56, 60)), (31, (47, 50, 55, 59)), (36, (48, 55, 60, 63)), (39, (46, 55, 58, 63)), (37, (49, 53, 56, 61)), (31, (47, 50, 55, 59))]
    for b, (root, tones) in enumerate(bars):
        at = b * 4
        for i, m in enumerate(tones): s.add(strings(hz(m), 4 * s.beat + 1.4, 1.2, 1.5, 850), at, .16, -.6 + i * .4)
        s.add(strings(hz(root), 4 * s.beat + .8, .6, .9, 380), at, .30)
        for i, k in enumerate((0, 1, 2, 3, 2, 1)): s.add(piano(hz(tones[k] + 12)), at + i * .5 + (.5 if i else 0), .20 if i == 0 else .13, .25)
        if b >= 4: [s.add(choir(hz(m), 4 * s.beat + 1, 1.4, 1.2, 'o'), at, .14, -.3 + i * .3) for i, m in enumerate(tones[1:])]
        s.add(drum(60, 34, 1.6, .05), at, .32)
    for at, m, l in [(1, 63, 1), (2, 62, 1), (3, 60, 1), (4, 63, 3), (8, 65, 2), (10, 63, 1), (11, 60, 1), (12, 62, 3), (16, 67, 2), (18, 63, 2), (20, 70, 2), (22, 67, 2), (24, 68, 2), (26, 65, 2), (28, 62, 2), (30, 59, 1.6)]:
        s.add(strings(hz(m - 12), l * s.beat + .5, .25, .5, 1500, 2), at, .42, -.25)
    save('music_defeat', s.hall(3.6, .6, 2400), -17)

def clock():
    """One tick of an old tower clock for the last ten seconds (an effect, not a loop)."""
    n = t(.16); x = tick(True); body = np.sin(2 * np.pi * 620 * n) * np.exp(-n * 60) * .5; body[:len(x)] += x
    x = np.vstack([body, body]) * np.clip((.16 - n) / .02, 0, 1); x = x / np.abs(x).max() * .5
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 's16le', '-ar', str(SR), '-ac', '2', '-i', '-', '-map_metadata', '-1', '-fflags', '+bitexact', '-c:a', 'libvorbis', '-q:a', '3', os.path.join(OUT, 'tick.ogg')],
        input=(x.T * 32767).astype('<i2').tobytes(), check=True)
    print('tick: 0.16 s')

# The short victory and defeat fanfares (victory.ogg, defeat.ogg) are in D, so the themes that follow them are too.
THEMES = {'opening': (opening, 0), 'tension': (tension, 0), 'boss': (boss, 0), 'victory': (victory, 2), 'defeat': (defeat, 2), 'clock': (clock, 0)}
if __name__ == '__main__':
    for name in sys.argv[1:] or THEMES:
        theme, KEY = THEMES[name]
        theme()
