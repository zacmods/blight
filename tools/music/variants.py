"""Three new drive layers for Sculkwake, each added on top of the unchanged calm layer.

Rules the layers follow so they gel with the calm music:
- calm stems are reused exactly as Zac heard them (same gains), nothing in them changes;
- every drive part follows the calm layer's chord roots and adds no new harmony;
- the drive parts go through the same hall reverb as the calm parts, lowpassed, with soft transients;
- each drive stem is auto-levelled to sit a few dB under the calm piano in the drive sections.
Usage: python3 variants.py A|B|C
"""
import sys
import numpy as np
from scipy.io import wavfile
from synth import *

V = sys.argv[1]
SONG = sys.argv[2] if len(sys.argv) > 2 else 'sculk'
N = note
SWING = 0.022
if SONG == 'sculk':
    BPM = 96
    PROG = [
        (N('E2'), [N('E2'), N('B2')], [N('G3'), N('B3'), N('F#4')]),
        (N('E2'), [N('E2'), N('B2')], [N('F3'), N('A3'), N('C4'), N('E4')]),
        (N('C2'), [N('C2'), N('G2')], [N('E3'), N('B3'), N('G4')]),
        (N('B1'), [N('B1'), N('F#2')], [N('D#3'), N('A3'), N('C4')]),
    ]
    BREAKP = PROG
    MOTIF = [
        (0, 0, 8, 'E4'), (0, 8, 4, 'F4'), (0, 12, 4, 'G4'), (1, 0, 8, 'B4'), (1, 8, 4, 'A4'), (1, 12, 4, 'F4'),
        (2, 0, 6, 'G4'), (2, 6, 2, 'E4'), (2, 8, 8, 'C5'), (3, 0, 12, 'B4'), (3, 12, 4, 'A#4'),
        (4, 0, 8, 'E5'), (4, 8, 4, 'D5'), (4, 12, 4, 'C5'), (5, 0, 8, 'B4'), (5, 8, 8, 'F5'),
        (6, 0, 6, 'E5'), (6, 6, 2, 'D5'), (6, 8, 8, 'C5'), (7, 0, 16, 'B4'),
    ]
    LEAD_T = 0
    TOM = N('E1') + 2
    STEMS, CALM_GAINS = 'out/blight_stems.npz', {'piano': 0.47, 'pad': 1.8, 'drone': 0.45, 'bell': 0.75, 'click': 1.5}
else:
    import importlib.util
    BPM = 92
    PROG = [
        (N('D2'), [N('D2'), N('A2')], [N('F#3'), N('C#4'), N('E4')]),
        (N('G1'), [N('G1'), N('D2')], [N('B3'), N('C#4'), N('F#4')]),
        (N('B1'), [N('B1'), N('F#2')], [N('D3'), N('A3'), N('C#4')]),
        (N('A1'), [N('A1'), N('E2')], [N('D3'), N('E3'), N('B3')]),
    ]
    BREAKP = [
        (N('E2'), [N('E2'), N('B2')], [N('G3'), N('D4'), N('F#4')]),
        (N('G1'), [N('G1'), N('D2')], [N('B3'), N('D4'), N('F#4')]),
        (N('F#2'), [N('F#2'), N('C#3')], [N('A3'), N('E4'), N('C#4')]),
        (N('A1'), [N('A1'), N('E2')], [N('D3'), N('E3'), N('G3')]),
    ]
    MOTIF = [
        (0, 0, 6, 'F#5'), (0, 6, 2, 'E5'), (0, 8, 4, 'D5'), (0, 12, 4, 'A4'),
        (1, 0, 8, 'B4'), (1, 8, 4, 'C#5'), (1, 12, 4, 'D5'),
        (2, 0, 6, 'C#5'), (2, 6, 2, 'B4'), (2, 8, 8, 'F#4'), (3, 0, 12, 'E5'),
        (4, 0, 6, 'F#5'), (4, 6, 2, 'A5'), (4, 8, 4, 'G5'), (4, 12, 4, 'F#5'),
        (5, 0, 8, 'E5'), (5, 8, 4, 'D5'), (5, 12, 4, 'B4'),
        (6, 0, 6, 'C#5'), (6, 6, 2, 'D5'), (6, 8, 8, 'E5'), (7, 0, 8, 'E5'), (7, 8, 8, 'C#5'),
    ]
    LEAD_T = -12
    TOM = N('D1') + 2
    STEMS, CALM_GAINS = 'out/lantern_stems.npz', {'piano': 1.0, 'pad': 3.0, 'drone': 0.8, 'bell': 1.9, 'fire': 6.3}
BARS = 52
mx = Mix((BARS * 4 * 60 / BPM) + 7, BPM)
beat, bar_s = mx.beat, mx.beat * 4
s16 = beat / 4


def chord(b):
    return BREAKP[(b - 32) % 4] if 32 <= b < 40 else PROG[b % 4]


def st(b, s, swing=False):
    return mx.step(b, s) + (SWING if swing and s % 2 == 1 else 0)


DRIVE = list(range(16, 32)) + list(range(40, 48))


# =============================================================== A: atmospheric breakbeat
def variant_a():
    for b in range(8, 48):
        if 32 <= b < 38:
            continue
        root = chord(b)[0]
        drive = b in DRIVE
        peak = b >= 40
        ramp = min(1, (b - 7) / 8) if b < 16 else 1.0
        # shaker 16ths, swung, accents on the 8ths
        for s in range(16):
            v = (0.32 if s % 2 == 0 else 0.18) * ramp
            mx.add('perc', st(b, s, True), shaker(v, p=0.35 if s % 2 else 0.2))
        if b < 10 or (36 <= b < 38):
            continue
        kicks = [0, 10] if not drive else ([0, 10] if b % 2 == 0 else [0, 7, 10])
        if peak and b % 2 == 1:
            kicks = [0, 3, 7, 10]
        for s in kicks:
            mx.add('kick', st(b, s), soft_kick(0.85 if s == 0 else 0.7))
        # sub follows the kicks, held until the next hit
        hits = kicks + [16]
        if b >= 12:
            for i, s in enumerate(kicks):
                mx.add('bass', st(b, s), sub(root - 12 + 12, (hits[i + 1] - s) * s16 * 0.9, 0.8))
        if drive or b >= 13:
            for s in (4, 12):
                mx.add('snare', st(b, s), soft_snare(0.7 if drive else 0.45))
        if drive:
            for s in (6, 14) if b % 2 else (14,):
                mx.add('snare', st(b, s, True), soft_snare(0.15, p=-0.1))
            if b % 4 == 3:
                for s in (13, 15):
                    mx.add('snare', st(b, s, True), soft_snare(0.22))
        if peak:
            for s in (2, 6, 10, 14):
                mx.add('perc', st(b, s), hat(0.12, open_=True, p=-0.3))


# =============================================================== B: iron march (taiko, heartbeat, guitar swells)
def variant_b():
    for b in range(8, 49):
        root = chord(b)[0]
        drive = b in DRIVE
        if b == 48:
            mx.add('tom', mx.bar(b), tom(TOM - 2, 1.0, decay=0.9))
            mx.add('tom', mx.bar(b), boom(0.6))
            break
        if 32 <= b < 38:
            continue
        if not drive:
            # build: the Warden-ish heartbeat grows, swells creep in
            v = 0.45 + 0.04 * (b - 8) if b < 16 else 0.55
            if SONG == 'sculk':
                mx.add('kick', mx.bar(b), soft_kick(v))
                mx.add('kick', mx.bar(b, 0.4), soft_kick(v * 0.7))
            else:
                mx.add('kick', mx.bar(b), soft_kick(v * 0.8))
                for s_, sv in ((0, 0.5), (4, 0.3), (6, 0.25), (8, 0.45), (12, 0.3), (14, 0.25)):
                    mx.add('snare', st(b, s_), soft_snare(sv * v * 1.3, p=-0.15))
            if b >= 12 or b >= 38:
                for take in (0, 1):
                    mx.add('tonal', mx.bar(b) + take * 0.01, swell(root + 12, bar_s * 0.95, 0.35, take, attack=bar_s * 0.8))
            continue
        # taiko pattern, half time
        mx.add('tom', st(b, 0), tom(TOM, 1.0, decay=0.6))
        mx.add('tom', st(b, 6), tom(TOM, 0.6, decay=0.5))
        mx.add('tom', st(b, 8), tom(TOM + 5, 0.85, p=-0.2, decay=0.45))
        mx.add('tom', st(b, 12), tom(TOM + 12, 0.55, p=0.25, decay=0.35))
        if b % 4 == 3:
            for i, s in enumerate((12, 13, 14, 15)):
                mx.add('tom', st(b, s), tom(TOM + 17 - 3 * i, 0.45 + 0.1 * i, p=0.3 - 0.2 * i, decay=0.3))
        if b % 2 == 1:
            mx.add('perc', st(b, 12), anvil(N('C#5') if SONG == 'sculk' else N('A5'), 0.35, p=0.4))
        if SONG != 'sculk':
            for s_, sv in ((4, 0.35), (6, 0.2), (7, 0.15), (10, 0.25), (14, 0.3), (15, 0.2)):
                mx.add('snare', st(b, s_), soft_snare(sv, p=-0.15))
        if b >= 40:
            for s in range(2, 16, 2):
                if s not in (6, 8, 12):
                    mx.add('tom', st(b, s), tom(TOM, 0.32, decay=0.3))
            mx.add('snare', st(b, 12), soft_snare(0.55))
        mx.add('kick', mx.bar(b), soft_kick(0.6))
        # long sub and guitar swell on the chord root
        mx.add('bass', mx.bar(b), sub(root, bar_s * 0.97, 0.75))
        for take in (0, 1):
            mx.add('tonal', mx.bar(b) + take * 0.01,
                   swell(root + 12, bar_s * 0.95, 0.55 if b >= 40 else 0.45, take, attack=bar_s * 0.5))


# =============================================================== C: pulse (sequencer whose filter opens)
def variant_c():
    order = [0, 2, 1, 3, 2, 4, 3, 1]
    for b in range(8, 48):
        if 32 <= b < 36:
            continue
        root, lh, rh = chord(b)
        tones = [lh[0] + 12, lh[1] + 12] + rh
        drive = b in DRIVE
        # filter opens across each section
        if b < 16:
            bright = 0.3 + 0.03 * (b - 8)
        elif b < 32:
            bright = 0.55 + 0.03 * (b - 16)
        elif b < 40:
            bright = 0.35 + 0.05 * (b - 36)
        else:
            bright = 1.0 + 0.04 * (b - 40)
        for s in range(16):
            m = tones[order[s % 8] % len(tones)] + (12 if s >= 8 and b >= 40 else 0)
            v = (0.55 if s % 4 == 0 else 0.4)
            mx.add('tonal', st(b, s), pan(bass(m, s16 * 0.8, v, bright)[:, 0], -0.3 if s % 2 else 0.3))
        if not drive:
            continue
        for q in range(4):
            mx.add('kick', mx.bar(b, q), soft_kick(0.75))
        for s in (2, 6, 10, 14):
            mx.add('perc', st(b, s), shaker(0.35, p=0.25))
            mx.add('bass', st(b, s), sub(root, s16 * 1.6, 0.7))
        if b >= 24:
            mx.add('snare', st(b, 12), soft_snare(0.55))
    for start in (24, 40):
        for bo, s, ln, nm in MOTIF:
            mx.add('lead', mx.step(start + bo, s), lead(N(nm) + LEAD_T, ln * s16 * 0.95, 0.4, p=-0.1, vib=0.25))


{'A': variant_a, 'B': variant_b, 'C': variant_c}[V]()
print('notes done', file=sys.stderr)

# =============================================================== mix with the untouched calm layer
f = np.load(STEMS)
calm = {k: f[k] * g for k, g in CALM_GAINS.items()}

ir_hall = make_ir(4.0, 3500, 0.04, seed=11)
ir_room = make_ir(0.8, 6000, 0.006, seed=12)
kick_bus = mx.get('kick')
drums = lp(kick_bus + mx.get('snare') + mx.get('perc') + mx.get('tom'), 7000)
drums = reverb(reverb(drums, ir_room, 0.10), ir_hall, 0.22)
bassb = sidechain(lp(mx.get('bass'), 900), kick_bus + mx.get('tom'), 0.3)
tonal = reverb(delay(mx.get('tonal'), beat * 0.75, 0.3, 0.2), ir_hall, 0.35)
leadb = reverb(delay(lp(mx.get('lead'), 2000), beat * 0.75, 0.35, 0.25), ir_hall, 0.45)
drive = {'drums': drums, 'bass': bassb, 'tonal': tonal, 'lead': leadb}

# auto-level each drive stem against the calm piano over the drive bars
SR_ = 44100
w = slice(int(mx.bar(16) * SR_), int(mx.bar(32) * SR_))
w2 = slice(int(mx.bar(40) * SR_), int(mx.bar(48) * SR_))


def rms(x):
    return np.sqrt(np.mean(np.concatenate([x[w], x[w2]]) ** 2)) + 1e-12


ref = rms(calm['piano'])
TARGET = {'drums': -1.5, 'bass': -3.0, 'tonal': -4.5, 'lead': -6.0}   # dB relative to the calm piano
for k, x in drive.items():
    if np.abs(x).max() < 1e-6:
        continue
    g = ref * 10 ** (TARGET[k] / 20) / rms(x)
    drive[k] = x * g
    print(f'{k}: gain {20*np.log10(g):+.1f} dB', file=sys.stderr)

# round off drum peaks so hits sit inside the music instead of poking out of it
drive['drums'] = np.tanh(drive['drums'] / 0.6) * 0.6
mixd = sum(calm.values()) + sum(drive.values())
n = len(mixd)
fade = np.ones(n)
fl = int(2.5 * SR_)
fade[-fl:] = np.linspace(1, 0, fl) ** 2
out = master(mixd * fade[:, None])
wavfile.write(f'out/{SONG}_{V}.wav', SR_, (out * 32767).astype(np.int16))
np.savez(f'out/{SONG}_{V}_drive.npz', **{k: v.astype(np.float32) for k, v in drive.items()})
print('done', file=sys.stderr)
