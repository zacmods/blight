"""'Sculkwake' - Blight theme demo. E Phrygian, 96 BPM, half-time industrial.
C418 side: detuned piano, drones, the Warden-ish heartbeat. Klepacki side: chugging Phrygian riff with tritone stabs.
Sections: A intro 0-7, B build 8-15, C drive 16-31, D break 32-39, E drive (double-time) 40-47, F outro 48-51.
"""
import sys
import numpy as np
from synth import *

BPM = 96
BARS = 52
mx = Mix((BARS * 4 * 60 / BPM) + 7, BPM)
beat = mx.beat
bar_s = beat * 4
s16 = beat / 4
N = note

# (root for bass/guitar, LH, RH)
PROG = [
    (N('E2'), [N('E2'), N('B2')], [N('G3'), N('B3'), N('F#4')]),          # Em(add9)
    (N('E2'), [N('E2'), N('B2')], [N('F3'), N('A3'), N('C4'), N('E4')]),   # Fmaj7/E
    (N('C2'), [N('C2'), N('G2')], [N('E3'), N('B3'), N('G4')]),            # Cmaj7
    (N('B1'), [N('B1'), N('F#2')], [N('D#3'), N('A3'), N('C4')]),          # B7b9
]


def chord_at(b):
    return PROG[b % 4] if b < 51 else PROG[0]


MOTIF = [
    (0, 0, 8, 'E4'), (0, 8, 4, 'F4'), (0, 12, 4, 'G4'),
    (1, 0, 8, 'B4'), (1, 8, 4, 'A4'), (1, 12, 4, 'F4'),
    (2, 0, 6, 'G4'), (2, 6, 2, 'E4'), (2, 8, 8, 'C5'),
    (3, 0, 12, 'B4'), (3, 12, 4, 'A#4'),
    (4, 0, 8, 'E5'), (4, 8, 4, 'D5'), (4, 12, 4, 'C5'),
    (5, 0, 8, 'B4'), (5, 8, 8, 'F5'),
    (6, 0, 6, 'E5'), (6, 6, 2, 'D5'), (6, 8, 8, 'C5'),
    (7, 0, 16, 'B4'),
]


def melody(start_bar, inst, bars=None, transpose=0, vel=0.5, detune=0.0):
    for bo, st, ln, nm in MOTIF:
        if bars is not None and bo >= bars:
            continue
        at = mx.step(start_bar + bo, st)
        dur = ln * s16
        m = N(nm) + transpose
        if inst == 'piano':
            mx.add('piano', at, piano(m + detune, vel=vel, dur=dur + 0.6), jitter=0.01)
        elif inst == 'lead':
            mx.add('lead', at, lead(m, dur * 0.95, vel=vel, p=-0.1, vib=0.1))
        elif inst == 'bell':
            mx.add('bell', at, bell(m - 0.12, vel=vel, p=0.4))
            mx.add('bell', at + 0.012, bell(m + 0.1, vel=vel * 0.7, p=-0.4))


def heartbeat(b, vel=0.8):
    for q in (0, 2) if b >= 40 else (0,):
        mx.add('kick', mx.bar(b, q), kick(vel, punch=0.25), gain=1.0)
        mx.add('kick', mx.bar(b, q + 0.4), kick(vel * 0.7, punch=0.2), gain=1.0)


# ------------------------------------------------------------- drone (whole piece, two long layers)
mx.add('drone', 0, drone(N('E1'), bar_s * 20, vol=0.5))
mx.add('drone', mx.bar(18), drone(N('E1'), bar_s * 16, vol=0.35, grit=0.5))
mx.add('drone', mx.bar(30), drone(N('E1'), bar_s * 22 + 5, vol=0.5))
mx.add('drone', mx.bar(32), drone(N('B1'), bar_s * 8, vol=0.25))

# ------------------------------------------------------------- piano: sparse, slightly out of tune
for b in range(BARS):
    _, lh, rh = chord_at(b)
    calm = b < 16 or 32 <= b < 40 or b >= 48
    if b == 51:
        for i, m in enumerate(lh + rh):
            mx.add('piano', mx.bar(b) + i * 0.09, piano(m - 0.08, vel=0.4, dur=6.5))
        continue
    if calm:
        # low fifth on the 1, then a few lonely chord tones
        mx.add('piano', mx.bar(b), piano(lh[0], vel=0.45, dur=bar_s), jitter=0.01)
        mx.add('piano', mx.bar(b, 0.02), piano(lh[1], vel=0.35, dur=bar_s), jitter=0.01)
        picks = [(6, rh[-1]), (10, rh[0]), (12, rh[1])] if b % 2 == 0 else [(4, rh[1]), (8, rh[-1]), (14, rh[0])]
        for st, m in picks:
            mx.add('piano', mx.step(b, st), piano(m + 12 - 0.1, vel=0.32 * rng.uniform(0.85, 1.1), dur=bar_s - st * s16), jitter=0.015)
    else:
        # drive: octave stabs on 1 and the and-of-2
        for st in (0, 6, 10):
            for m in (lh[0] + 12, lh[0] + 24):
                mx.add('piano', mx.step(b, st), piano(m, vel=0.4, dur=s16 * 3))

melody(4, 'piano', bars=4, vel=0.5, detune=-0.1)
melody(8, 'piano', vel=0.55, detune=-0.1)
melody(8, 'bell', transpose=12, vel=0.1)
melody(16, 'lead', transpose=-12, vel=0.55)
melody(24, 'lead', transpose=-12, vel=0.55)
melody(24, 'lead', vel=0.3)
melody(32, 'piano', vel=0.5, detune=-0.12)
melody(32, 'bell', transpose=12, vel=0.14)
melody(40, 'lead', vel=0.5)
melody(40, 'lead', transpose=-12, vel=0.5)
melody(40, 'bell', transpose=12, vel=0.18)

# ------------------------------------------------------------- pad (dark, low cutoff)
for b in range(BARS):
    _, lh, rh = chord_at(b)
    vol = 0.35 if (b < 16 or 32 <= b < 40 or b >= 48) else 0.22
    mx.add('pad', mx.bar(b), pad(rh, bar_s + 0.1, vol=vol, cutoff=800, attack=0.9, release=1.5, spread=0.03))

# ------------------------------------------------------------- percussion
for b in range(0, 40):
    if b >= 2 and not (16 <= b < 32):
        heartbeat(b, 0.55 + (0.2 if 8 <= b < 16 else 0))
for b in range(48, 51):
    heartbeat(b, 0.5 - 0.1 * (b - 48))

# sculk clicks: random at first, then a pattern
for b in range(0, 8):
    for _ in range(3 + b // 2):
        mx.add('click', mx.step(b, rng.integers(0, 16)), sculk_click(rng.uniform(0.2, 0.45), p=rng.uniform(-0.8, 0.8)))
for b in range(8, 48):
    if 32 <= b < 36:
        continue
    for st in range(0, 16, 2 if b < 16 or 32 <= b < 40 else 1):
        if st % 4 == 2 or (b >= 16 and st % 2 == 1 and rng.random() < 0.5):
            mx.add('click', mx.step(b, st), sculk_click(0.35 if st % 4 == 2 else 0.18, p=(-0.5 if st % 8 < 4 else 0.5)))

for b in range(8, 16):
    mx.add('kick', mx.bar(b), boom(0.5 + 0.05 * (b - 8)), gain=0.8)
for st in range(8, 16):
    mx.add('snare', mx.step(15, st), snare(0.3 + 0.08 * (st - 8)))
mx.add('fx', mx.bar(13), riser(bar_s * 3, 0.2))


def drive_drums(b, double=False, fill=False):
    kicks = [0, 2, 7, 10, 11] if not double else [0, 2, 3, 6, 8, 10, 11, 14]
    for st in kicks:
        mx.add('kick', mx.step(b, st), kick(1.0 if st in (0, 8) else 0.85, punch=0.9))
    snares = (8,) if not double else (4, 12)
    for st in snares:
        mx.add('snare', mx.step(b, st), snare(1.0))
    for st in range(0, 16, 2):
        mx.add('hats', mx.step(b, st), hat(0.4 if st % 4 == 0 else 0.25, p=-0.25))
    if b % 2 == 1:
        mx.add('anvil', mx.step(b, 12), anvil(N('C#5'), 0.5, p=0.4))   # metal clank, darker pitch
    if b % 4 == 0:
        mx.add('kick', mx.bar(b), boom(0.8), gain=0.7)
    if fill:
        for st in range(8, 16):
            mx.add('snare', mx.step(b, st), snare(0.4 + 0.07 * (st - 8), gated=False))


for b in range(16, 32):
    drive_drums(b, fill=(b in (23, 31)))
for b in range(40, 48):
    drive_drums(b, double=True, fill=(b == 47))
for b in range(38, 40):
    for st in range(0, 16, 4 if b == 38 else 2):
        mx.add('snare', mx.step(b, st), snare(0.2 + 0.03 * st + 0.2 * (b - 38), gated=False))
mx.add('fx', mx.bar(37), riser(bar_s * 3, 0.22))
mx.add('kick', mx.bar(48), boom(1.0))

# ------------------------------------------------------------- bass + guitar riff
RIFF = [(0, 0, 2, False), (2, 0, 1, True), (3, 0, 1, True), (4, 1, 2, False), (6, 0, 1, True), (7, 0, 1, True),
        (8, 0, 2, False), (10, 0, 1, True), (11, 6, 2, False), (13, 0, 1, True), (14, 3, 2, False)]
for b in range(8, 48):
    root = chord_at(b)[0]
    if 32 <= b < 38:
        continue
    if b < 16 or b >= 38 and b < 40:
        for st in range(0, 16, 2):
            mx.add('bass', mx.step(b, st), bass(root, s16 * 1.5, vel=0.75, bright=0.5))
        continue
    for st, iv, ln, muted in RIFF:
        mx.add('bass', mx.step(b, st), bass(root + iv, s16 * ln * 0.85, vel=0.9, bright=0.9))
        for take in (0, 1):
            mx.add('gtr', mx.step(b, st) + take * 0.005,
                   guitar(root + 12 + iv, s16 * ln * (0.9 if muted else 1.0), vel=0.75 if muted else 1.0,
                          muted=muted, take=take, drive=18))

# ------------------------------------------------------------- mix
print('rendered notes, mixing', file=sys.stderr)
ir_hall = make_ir(4.0, 3500, 0.04, seed=11)
ir_room = make_ir(0.8, 6000, 0.006, seed=12)
kick_bus = mx.get('kick')
stems = {
    'piano': reverb(lp(mx.get('piano'), 4200), ir_hall, 0.45),
    'pad': reverb(sidechain(mx.get('pad'), kick_bus, 0.4), ir_hall, 0.4),
    'drone': mx.get('drone'),
    'drums': reverb(kick_bus + mx.get('snare') * 0.55 + mx.get('hats') * 0.3, ir_room, 0.14),
    'click': reverb(mx.get('click'), ir_hall, 0.35),
    'anvil': reverb(mx.get('anvil'), ir_hall, 0.35),
    'bass': sidechain(lp(mx.get('bass'), 2500), kick_bus, 0.35),
    'gtr': sidechain(mx.get('gtr'), kick_bus, 0.2),
    'lead': reverb(delay(mx.get('lead'), beat * 0.75, 0.4, 0.25), ir_hall, 0.3),
    'bell': reverb(mx.get('bell'), ir_hall, 0.6),
    'fx': reverb(mx.get('fx'), ir_hall, 0.3),
}
np.savez('out/blight_stems.npz', **{k: v.astype(np.float32) for k, v in stems.items()})
print('done', file=sys.stderr)
