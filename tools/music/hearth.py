"""'Hearthlight' - Hearth theme demo. Felt piano (C418 side) over industrial rock drive (Klepacki side).

D minor, 112 BPM. Sections (bars): A intro 0-7, B build 8-15, C drive 16-31, D break 32-39,
E drive 40-47, F outro 48-51.
"""
import sys
import numpy as np
from synth import *

BPM = 112
BARS = 52
mx = Mix((BARS * 4 * 60 / BPM) + 6, BPM)
beat = mx.beat
bar_s = beat * 4
s16 = beat / 4

N = note
# chord = (riff root midi for bass, piano LH, piano RH)
MAIN = [
    (N('D2'), [N('D3'), N('A3')], [N('E4'), N('F4'), N('A4'), N('C5')]),   # Dm9
    (N('Bb1'), [N('Bb2'), N('F3')], [N('D4'), N('E4'), N('A4')]),          # Bbmaj7#11
    (N('F2'), [N('A2'), N('F3')], [N('C4'), N('G4'), N('A4')]),            # Fadd9/A
    (N('C2'), [N('C3'), N('G3')], [N('D4'), N('G4'), N('C5')]),            # Csus2
]
BREAK = [
    (N('Bb1'), [N('Bb2'), N('F3')], [N('D4'), N('A4'), N('C5')]),          # Bbmaj9-ish
    (N('F2'), [N('A2'), N('F3')], [N('C4'), N('E4'), N('A4')]),            # Fmaj7/A
    (N('G2'), [N('G2'), N('D3')], [N('Bb3'), N('F4'), N('A4')]),           # Gm9
    (N('A1'), [N('A2'), N('E3')], [N('D4'), N('E4'), N('G4')]),            # A7sus4
]
GUITAR_ROOT = {N('D2'): N('D3'), N('Bb1'): N('Bb2'), N('F2'): N('F2'), N('C2'): N('C3'),
               N('G2'): N('G2'), N('A1'): N('A2')}


def chord_at(b):
    if 32 <= b < 40:
        return BREAK[(b - 32) % 4]
    if b == 51:
        return MAIN[0]
    return MAIN[b % 4]


# melody: (bar offset, step, length in steps, note)
PHRASE = [
    (0, 0, 6, 'A4'), (0, 6, 2, 'D5'), (0, 8, 4, 'E5'), (0, 12, 4, 'F5'),
    (1, 0, 6, 'E5'), (1, 6, 2, 'D5'), (1, 8, 8, 'A4'),
    (2, 0, 4, 'C5'), (2, 4, 4, 'F5'), (2, 8, 6, 'G5'), (2, 14, 2, 'F5'),
    (3, 0, 8, 'E5'), (3, 8, 4, 'D5'), (3, 12, 4, 'C5'),
    (4, 0, 6, 'A4'), (4, 6, 2, 'D5'), (4, 8, 4, 'F5'), (4, 12, 4, 'A5'),
    (5, 0, 6, 'G5'), (5, 6, 2, 'F5'), (5, 8, 8, 'D5'),
    (6, 0, 4, 'C5'), (6, 4, 4, 'A4'), (6, 8, 6, 'F5'), (6, 14, 2, 'E5'),
    (7, 0, 12, 'D5'),
]
BREAK_MEL = [
    (0, 0, 8, 'F5'), (0, 8, 8, 'E5'),
    (1, 0, 12, 'C5'), (1, 12, 4, 'A4'),
    (2, 0, 8, 'D5'), (2, 8, 8, 'Bb4'),
    (3, 0, 16, 'A4'),
    (4, 0, 6, 'F5'), (4, 6, 2, 'G5'), (4, 8, 8, 'A5'),
    (5, 0, 8, 'G5'), (5, 8, 8, 'E5'),
    (6, 0, 6, 'F5'), (6, 6, 2, 'E5'), (6, 8, 8, 'D5'),
    (7, 0, 8, 'E5'), (7, 8, 8, 'C#5'),
]


def play_melody(phrase, start_bar, inst, bars=None, transpose=0, **kw):
    for (bo, st, ln, nm) in phrase:
        if bars is not None and bo >= bars:
            continue
        at = mx.step(start_bar + bo, st)
        dur = ln * s16
        m = N(nm) + transpose
        if inst == 'piano':
            mx.add('piano', at, piano(m, vel=kw.get('vel', 0.55), dur=dur + 0.4), jitter=0.006)
        elif inst == 'lead':
            mx.add('lead', at, lead(m, dur * 0.92, vel=kw.get('vel', 0.55)))
        elif inst == 'bell':
            mx.add('bell', at, bell(m, vel=kw.get('vel', 0.3), p=0.3))


# ------------------------------------------------------------- piano bed (all the way through)
ARP = [0, 1, 2, 3, 4, 5, 4, 3]   # index into LH+RH notes
for b in range(BARS):
    _, lh, rh = chord_at(b)
    notes = lh + rh
    if b == 51:
        # final: rolled chord, held
        for i, m in enumerate(notes + [N('D5')]):
            mx.add('piano', mx.bar(b) + i * 0.07, piano(m, vel=0.45, dur=6.0), jitter=0.004)
        continue
    calm = b < 8 or 32 <= b < 40 or b >= 48
    vel = 0.42 if calm else 0.30
    dense = 16 <= b < 32 or 40 <= b < 48   # 16ths in the drive sections
    steps = range(0, 16, 1 if dense else 2)
    for k, st in enumerate(steps):
        idx = ARP[k % 8] % len(notes)
        m = notes[idx] + (12 if dense and idx >= 2 else 0)
        remain = bar_s - st * s16
        v = vel * (1.0 if st % 4 == 0 else 0.8) * rng.uniform(0.9, 1.05)
        mx.add('piano', mx.step(b, st), piano(m, vel=v, dur=remain + 0.05 if not dense else s16 * 3), jitter=0.007)

# melodies
play_melody(PHRASE, 4, 'piano', bars=4, vel=0.5)             # A: first half of the tune
play_melody(PHRASE, 8, 'piano', vel=0.58)                    # B: full tune on piano
play_melody(PHRASE, 16, 'lead', vel=0.5)                     # C: lead takes it
play_melody(PHRASE, 24, 'lead', vel=0.55)
play_melody(PHRASE, 24, 'bell', transpose=12, vel=0.22)
play_melody(BREAK_MEL, 32, 'piano', vel=0.55)                # D: piano alone sings
play_melody(BREAK_MEL, 36, 'bell', bars=8, transpose=12, vel=0.12)
play_melody(PHRASE, 40, 'lead', vel=0.58)                    # E
play_melody(PHRASE, 40, 'bell', transpose=12, vel=0.25)
play_melody(PHRASE, 40, 'piano', transpose=12, vel=0.35)

# ------------------------------------------------------------- pad
for b in range(BARS):
    _, lh, rh = chord_at(b)
    vol = 0.30 if (b < 16 or 32 <= b < 40 or b >= 48) else 0.20
    if b < 2:
        vol *= (b + 1) / 2
    mx.add('pad', mx.bar(b), pad(lh + rh, bar_s + 0.1, vol=vol, attack=0.6 if b else 2.0, release=1.2))

# ------------------------------------------------------------- drums
def drive_drums(b, fill=False, big=False):
    kicks = [0, 3, 8, 10] if b % 2 == 0 else [0, 3, 8, 11, 14]
    for st in kicks:
        mx.add('kick', mx.step(b, st), kick(1.0 if st in (0, 8) else 0.85))
    for st in (4, 12):
        mx.add('snare', mx.step(b, st), snare(1.0))
    mx.add('snare', mx.step(b, 7), snare(0.22, gated=False))
    if b % 4 == 3:
        mx.add('snare', mx.step(b, 15), snare(0.3, gated=False))
    for st in range(16):
        if st == 14:
            mx.add('hats', mx.step(b, st), hat(0.5, open_=True))
        elif st != 15:
            mx.add('hats', mx.step(b, st), hat(0.55 if st % 2 == 0 else 0.3, p=0.3 if st % 2 else 0.2), jitter=0.003)
    if b % 2 == 1:
        mx.add('anvil', mx.step(b, 6), anvil(N('G5'), 0.7, p=-0.35))
    if b % 4 == 3:
        mx.add('anvil', mx.step(b, 14), anvil(N('D6'), 0.55, p=0.35))
    if fill:
        for st in range(8, 16):
            mx.add('snare', mx.step(b, st), snare(0.35 + 0.08 * (st - 8), gated=False))
        mx.add('snare', mx.step(b, 15), snare(0.9))


for b in range(8, 16):                    # B: build
    for q in range(4):
        mx.add('kick', mx.bar(b, q), kick(0.55 + 0.04 * (b - 8), punch=0.8))
    for st in range(0, 16, 2):
        mx.add('hats', mx.step(b, st + 1 if st % 4 == 0 else st), hat(0.25 + 0.02 * (b - 8)))
    if b >= 12:
        for st in (4, 12):
            mx.add('snare', mx.step(b, st), snare(0.5 + 0.05 * (b - 12)))
    if b % 4 == 3:
        mx.add('anvil', mx.step(b, 12), anvil(N('G5'), 0.4))
for st in range(16):                       # snare roll into the drop
    mx.add('snare', mx.step(15, st), snare(0.25 + 0.045 * st, gated=False))
mx.add('fx', mx.bar(13), riser(bar_s * 3, 0.18))

for b in range(16, 32):
    drive_drums(b, fill=(b in (23, 31)))
for b in range(40, 48):
    drive_drums(b, fill=(b == 47))
for b in (16, 24, 40):
    mx.add('kick', mx.bar(b), boom(1.0), gain=0.9)
    mx.add('anvil', mx.bar(b), anvil(N('D5'), 0.9, p=0))

for b in range(36, 40):                    # break: heartbeat comes back
    mx.add('kick', mx.bar(b), kick(0.45, punch=0.6))
    mx.add('kick', mx.bar(b, 0.75), kick(0.35, punch=0.6))
    if b >= 38:
        mx.add('kick', mx.bar(b, 2), kick(0.45, punch=0.6))
        mx.add('kick', mx.bar(b, 2.75), kick(0.35, punch=0.6))
for st in range(16):
    mx.add('snare', mx.step(39, st), snare(0.15 + 0.05 * st, gated=False))
mx.add('fx', mx.bar(37), riser(bar_s * 3, 0.2))
mx.add('kick', mx.bar(48), boom(0.9))

# ------------------------------------------------------------- bass
RIFF = [(0, 0, 2), (2, 0, 1), (3, 12, 1), (4, 0, 2), (6, 0, 1), (7, 12, 1), (8, 0, 2),
        (10, 0, 1), (11, 0, 1), (12, 12, 1), (13, 0, 1), (14, 10, 1), (15, 12, 1)]
for b in range(8, 48):
    root = chord_at(b)[0]
    if 32 <= b < 36:
        continue
    if b < 12 or 36 <= b < 40:
        if b < 12 and b < 10:
            continue
        for st in range(0, 16, 2):
            mx.add('bass', mx.step(b, st), bass(root, s16 * 1.6, vel=0.7, bright=0.6))
    elif b < 16:
        for st in range(0, 16, 2):
            mx.add('bass', mx.step(b, st), bass(root, s16 * 1.4, vel=0.8, bright=0.8))
            mx.add('bass', mx.step(b, st + 1), bass(root, s16 * 0.8, vel=0.55, bright=0.6))
    else:
        for st, iv, ln in RIFF:
            mx.add('bass', mx.step(b, st), bass(root + iv, s16 * ln * 0.85, vel=0.9 if iv == 0 else 0.75))

# ------------------------------------------------------------- guitars (drive sections only)
STABS = [(0, 3, False), (3, 1, True), (4, 1, True), (6, 2, False), (8, 1, True), (9, 1, True),
         (10, 2, False), (12, 1, True), (13, 1, True), (14, 2, False)]
for b in list(range(16, 32)) + list(range(40, 48)):
    root = GUITAR_ROOT[chord_at(b)[0]]
    for take in (0, 1):
        for st, ln, muted in STABS:
            mx.add('gtr', mx.step(b, st) + take * 0.004,
                   guitar(root, s16 * ln * (0.9 if muted else 1.0), vel=0.75 if muted else 1.0, muted=muted, take=take))
# a held power chord under the break return
for take in (0, 1):
    mx.add('gtr', mx.bar(39, 2), guitar(N('A2'), beat * 2, vel=0.6, take=take))

# ------------------------------------------------------------- mix
print('rendered notes, mixing', file=sys.stderr)
ir_hall = make_ir(3.2, 5000, 0.03)
ir_room = make_ir(0.7, 7000, 0.005, seed=5)

kick_bus = mx.get('kick')
pianob = lp(mx.get('piano'), 5200, 2)
pianob = reverb(pianob, ir_hall, 0.38)
padb = reverb(sidechain(mx.get('pad'), kick_bus, 0.45), ir_hall, 0.35)
drums = kick_bus * 1.0 + mx.get('snare') * 0.55 + mx.get('hats') * 0.35
drums = reverb(drums, ir_room, 0.12)
anv = reverb(mx.get('anvil') * 0.35, ir_hall, 0.3)
bassb = sidechain(lp(mx.get('bass'), 3000), kick_bus, 0.35)
gtr = sidechain(mx.get('gtr'), kick_bus, 0.2)
leadb = reverb(delay(mx.get('lead'), beat * 0.75, fb=0.35, wet=0.22), ir_hall, 0.25)
bellb = reverb(mx.get('bell'), ir_hall, 0.5)
fx = reverb(mx.get('fx'), ir_hall, 0.3)

stems = {
    'piano': pianob * 0.55, 'pad': padb * 0.7, 'drums': drums * 0.75, 'anvil': anv,
    'bass': bassb * 0.5, 'gtr': gtr * 0.17, 'lead': leadb * 0.32, 'bell': bellb * 0.25, 'fx': fx,
}
np.savez('out/hearth_stems.npz', **{k: v.astype(np.float32) for k, v in stems.items()})
print('done', file=sys.stderr)
