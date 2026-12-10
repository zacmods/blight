"""'Lanternlight' - Hearth calm layer, written first, to stand on its own (the way Sculkwake's calm layer does).
D major, 92 BPM. Same section map as Sculkwake so the drive layers line up:
A intro 0-7, B build 8-15, C 'drive' 16-31, D break 32-39, E 'drive' 40-47, F outro 48-51.
In the drive sections the calm layer itself just gets a bit more active (a syncopated broken-chord figure on the piano),
which gives the drive layers something to lock onto.
"""
import sys
import numpy as np
from synth import *

BPM = 92
BARS = 52
mx = Mix((BARS * 4 * 60 / BPM) + 7, BPM)
beat = mx.beat
bar_s = beat * 4
s16 = beat / 4
N = note

# (root for bass layers, piano LH, piano RH)
PROG = [
    (N('D2'), [N('D2'), N('A2')], [N('F#3'), N('C#4'), N('E4')]),            # Dmaj9
    (N('G1'), [N('G1'), N('D2')], [N('B3'), N('C#4'), N('F#4')]),            # Gmaj7#11
    (N('B1'), [N('B1'), N('F#2')], [N('D3'), N('A3'), N('C#4')]),            # Bm9
    (N('A1'), [N('A1'), N('E2')], [N('D3'), N('E3'), N('B3')]),              # Asus4(add9)
]
BREAK = [
    (N('E2'), [N('E2'), N('B2')], [N('G3'), N('D4'), N('F#4')]),             # Em9
    (N('G1'), [N('G1'), N('D2')], [N('B3'), N('D4'), N('F#4')]),             # Gmaj7
    (N('F#2'), [N('F#2'), N('C#3')], [N('A3'), N('E4'), N('C#4')]),          # F#m7
    (N('A1'), [N('A1'), N('E2')], [N('D3'), N('E3'), N('G3')]),              # A7sus4
]


def chord_at(b):
    if 32 <= b < 40:
        return BREAK[(b - 32) % 4]
    return PROG[b % 4] if b < 51 else PROG[0]


MOTIF = [
    (0, 0, 6, 'F#5'), (0, 6, 2, 'E5'), (0, 8, 4, 'D5'), (0, 12, 4, 'A4'),
    (1, 0, 8, 'B4'), (1, 8, 4, 'C#5'), (1, 12, 4, 'D5'),
    (2, 0, 6, 'C#5'), (2, 6, 2, 'B4'), (2, 8, 8, 'F#4'),
    (3, 0, 12, 'E5'),
    (4, 0, 6, 'F#5'), (4, 6, 2, 'A5'), (4, 8, 4, 'G5'), (4, 12, 4, 'F#5'),
    (5, 0, 8, 'E5'), (5, 8, 4, 'D5'), (5, 12, 4, 'B4'),
    (6, 0, 6, 'C#5'), (6, 6, 2, 'D5'), (6, 8, 8, 'E5'),
    (7, 0, 8, 'E5'), (7, 8, 8, 'C#5'),
]
BREAK_MEL = [
    (0, 0, 8, 'B4'), (0, 8, 8, 'D5'), (1, 0, 12, 'F#5'), (1, 12, 4, 'E5'),
    (2, 0, 8, 'C#5'), (2, 8, 8, 'A4'), (3, 0, 12, 'B4'), (3, 12, 4, 'A4'),
    (4, 0, 8, 'E5'), (4, 8, 8, 'F#5'), (5, 0, 12, 'A5'), (5, 12, 4, 'G5'),
    (6, 0, 8, 'F#5'), (6, 8, 8, 'E5'), (7, 0, 16, 'E5'),
]


def melody(phrase, start, inst, bars=None, transpose=0, vel=0.5):
    for bo, st, ln, nm in phrase:
        if bars is not None and bo >= bars:
            continue
        at = mx.step(start + bo, st)
        m = N(nm) + transpose
        if inst == 'piano':
            mx.add('piano', at, piano(m, vel=vel, dur=ln * s16 + 0.6), jitter=0.01)
        else:
            mx.add('bell', at, bell(m, vel=vel, p=0.35))


# ------------------------------------------------------------- piano
FIG = [0, 3, 6, 8, 10, 13]          # the syncopated broken-chord figure for the busier sections
for b in range(BARS):
    _, lh, rh = chord_at(b)
    if b == 51:
        for i, m in enumerate(lh + rh + [N('F#4')]):
            mx.add('piano', mx.bar(b) + i * 0.08, piano(m, vel=0.4, dur=6.5))
        continue
    busy = 16 <= b < 32 or 40 <= b < 48
    mx.add('piano', mx.bar(b), piano(lh[0], vel=0.45, dur=bar_s), jitter=0.008)
    mx.add('piano', mx.bar(b, 0.02), piano(lh[1], vel=0.33, dur=bar_s), jitter=0.008)
    if busy:
        tones = [lh[1] + 12] + rh + [rh[0] + 12]
        for k, st in enumerate(FIG):
            m = tones[(k + b) % len(tones)]
            mx.add('piano', mx.step(b, st), piano(m, vel=0.32 * (1.1 if st in (0, 8) else 0.9), dur=bar_s - st * s16), jitter=0.008)
    else:
        picks = [(4, rh[-1]), (8, rh[0]), (12, rh[1])] if b % 2 == 0 else [(6, rh[1]), (10, rh[-1]), (14, rh[0])]
        for st, m in picks:
            mx.add('piano', mx.step(b, st), piano(m + 12, vel=0.3 * rng.uniform(0.85, 1.1), dur=bar_s - st * s16), jitter=0.012)

melody(MOTIF, 4, 'piano', bars=4, vel=0.48)
melody(MOTIF, 8, 'piano', vel=0.52)
melody(MOTIF, 8, 'bell', transpose=12, vel=0.08)
melody(BREAK_MEL, 32, 'piano', vel=0.5)
melody(BREAK_MEL, 32, 'bell', transpose=12, vel=0.12)
melody(MOTIF, 48, 'piano', bars=3, vel=0.42)

# ------------------------------------------------------------- pad, drone, fire
for b in range(BARS):
    _, lh, rh = chord_at(b)
    vol = 0.34 if (b < 16 or 32 <= b < 40 or b >= 48) else 0.26
    if b < 2:
        vol *= (b + 1) / 2
    mx.add('pad', mx.bar(b), pad(rh, bar_s + 0.1, vol=vol, cutoff=1100, attack=0.9, release=1.6, spread=0.015))
mx.add('drone', 0, drone(N('D2'), bar_s * 32, vol=0.3))
mx.add('drone', mx.bar(31), drone(N('A1'), bar_s * 10, vol=0.22))
mx.add('drone', mx.bar(39), drone(N('D2'), bar_s * 13 + 6, vol=0.3))
mx.add('fire', 0, fire(BARS * bar_s + 6, vol=0.5))

# a few wind-chime bell notes floating in the quiet sections
for b in list(range(2, 8)) + list(range(34, 40)) + [48, 49, 50]:
    if rng.random() < 0.6:
        _, lh, rh = chord_at(b)
        mx.add('bell', mx.step(b, int(rng.integers(0, 16))), bell(rh[int(rng.integers(0, len(rh)))] + 24, vel=0.06, p=rng.uniform(-0.7, 0.7)))

print('rendered, mixing', file=sys.stderr)
ir_hall = make_ir(3.6, 4200, 0.035, seed=31)
stems = {
    'piano': reverb(lp(mx.get('piano'), 4800), ir_hall, 0.42),
    'pad': reverb(mx.get('pad'), ir_hall, 0.4),
    'drone': lp(mx.get('drone'), 700),
    'bell': reverb(mx.get('bell'), ir_hall, 0.55),
    'fire': mx.get('fire'),
}
np.savez('out/lantern_stems.npz', **{k: v.astype(np.float32) for k, v in stems.items()})
print('done', file=sys.stderr)
