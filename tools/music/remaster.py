"""Full-length remasters of the early keepers. Usage: python3 remaster.py <R1-R9>
Each keeps what Zac liked and grows to ~2:30-3:15 with a new B section (new chords and tune) and a second break.
R1 Sculkwake      (bells removed)
R2 Ironworks      (bounce removed: 110 BPM, straight kick, 8th hats, no pickups/open hats, brass lead instead of saw lead)
R3 Copper Groove
R4 Night Watch
R5 Briefing
R6 Supply Line    (no record scratches)
R7 Breach
R8 Dust Roads
R9 Last Stand
"""
import sys
import numpy as np
from synth import *
from tracks import finish, P
from tracks3 import sections, phrase, pn, br

N = note


def chop_hits(b):
    return ((0, 6, 0.55), (6, 4, 0.4), (10, 6, 0.45)) if b % 2 == 0 else ((0, 8, 0.5), (11, 5, 0.4))


# =====================================================================================================
def R1():
    BPM, BARS = 96, 72
    mx = Mix(BARS * 4 * 60 / BPM + 7, BPM)
    s16 = mx.beat / 4
    bar_s = mx.beat * 4
    S = sections([(0, 8, 'intro'), (8, 16, 'build'), (16, 32, 'A'), (32, 40, 'brk'), (40, 48, 'B'), (48, 64, 'A2'), (64, 72, 'out')])
    PROG = [(N('E2'), [N('E2'), N('B2')], [N('G3'), N('B3'), N('F#4')]),
            (N('E2'), [N('E2'), N('B2')], [N('F3'), N('A3'), N('C4'), N('E4')]),
            (N('C2'), [N('C2'), N('G2')], [N('E3'), N('B3'), N('G4')]),
            (N('B1'), [N('B1'), N('F#2')], [N('D#3'), N('A3'), N('C4')])]
    BPROG = [(N('A1'), [N('A1'), N('E2')], [N('C3'), N('E3'), N('G3'), N('B3')]),
             (N('F1'), [N('F1'), N('C2')], [N('A2'), N('C3'), N('E3')]),
             (N('D2'), [N('D2'), N('A2')], [N('F3'), N('A3'), N('C4'), N('E4')]),
             (N('B1'), [N('B1'), N('F#2')], [N('D#3'), N('A3'), N('C4')])]
    MOTIF = [(0, 0, 8, 'E4'), (0, 8, 4, 'F4'), (0, 12, 4, 'G4'), (1, 0, 8, 'B4'), (1, 8, 4, 'A4'), (1, 12, 4, 'F4'),
             (2, 0, 6, 'G4'), (2, 6, 2, 'E4'), (2, 8, 8, 'C5'), (3, 0, 12, 'B4'), (3, 12, 4, 'A#4'),
             (4, 0, 8, 'E5'), (4, 8, 4, 'D5'), (4, 12, 4, 'C5'), (5, 0, 8, 'B4'), (5, 8, 8, 'F5'),
             (6, 0, 6, 'E5'), (6, 6, 2, 'D5'), (6, 8, 8, 'C5'), (7, 0, 16, 'B4')]
    MB = [(0, 0, 8, 'C5'), (0, 8, 4, 'B4'), (0, 12, 4, 'A4'), (1, 0, 12, 'E4'), (1, 12, 4, 'F4'),
          (2, 0, 8, 'A4'), (2, 8, 8, 'D5'), (3, 0, 12, 'C5'), (3, 12, 4, 'B4')]
    RIFF = [(0, 0, 2, False), (2, 0, 1, True), (3, 0, 1, True), (4, 1, 2, False), (6, 0, 1, True), (7, 0, 1, True),
            (8, 0, 2, False), (10, 0, 1, True), (11, 6, 2, False), (13, 0, 1, True), (14, 3, 2, False)]
    total = BARS * bar_s + 7
    mx.add('drone', 0, drone(N('E1'), total, vol=0.5))
    mx.add('drone', mx.bar(16), drone(N('E1'), bar_s * 16, vol=0.3, grit=0.5))
    mx.add('drone', mx.bar(48), drone(N('E1'), bar_s * 16, vol=0.3, grit=0.5))
    for b in range(BARS):
        sec = S(b)
        root, lh, rh = (BPROG if sec == 'B' else PROG)[b % 4] if b < 71 else PROG[0]
        calm = sec in ('intro', 'build', 'brk', 'out', 'B')
        if b == 71:
            for i, m in enumerate(lh + rh):
                mx.add('piano', mx.bar(b) + i * 0.09, P(m - 0.08, 6.5, 0.4))
        elif calm:
            mx.add('piano', mx.bar(b), P(lh[0], bar_s, 0.45))
            mx.add('piano', mx.bar(b, 0.02), P(lh[1], bar_s, 0.35))
            picks = [(6, rh[-1]), (10, rh[0]), (12, rh[1])] if b % 2 == 0 else [(4, rh[1]), (8, rh[-1]), (14, rh[0])]
            for st, m in picks:
                mx.add('piano', mx.step(b, st), P(m + 12 - 0.1, bar_s - st * s16, 0.32 * rng.uniform(0.85, 1.1)))
        else:
            for st in (0, 6, 10):
                for m in (lh[0] + 12, lh[0] + 24):
                    mx.add('piano', mx.step(b, st), P(m, s16 * 3, 0.4))
        vol = 0.35 if calm else 0.22
        mx.add('pad', mx.bar(b), pad(rh, bar_s + 0.1, vol=vol, cutoff=800, attack=0.9, release=1.5, spread=0.03, voices=3))
        # heartbeat
        if (sec in ('intro', 'brk') and b >= 2) or sec == 'build' or (sec == 'out' and b < 70):
            v = 0.75 if sec == 'build' else 0.55
            mx.add('heart', mx.bar(b), soft_kick(v))
            mx.add('heart', mx.bar(b, 0.4), soft_kick(v * 0.7))
        # sculk clicks
        if sec == 'intro':
            for _ in range(3 + b // 2):
                mx.add('click', mx.step(b, int(rng.integers(0, 16))), sculk_click(rng.uniform(0.2, 0.45), p=rng.uniform(-0.8, 0.8)))
        elif sec != 'out':
            busy = sec in ('A', 'A2', 'B')
            for st in range(0, 16, 1 if busy else 2):
                if st % 4 == 2 or (busy and st % 2 == 1 and rng.random() < 0.5):
                    mx.add('click', mx.step(b, st), sculk_click(0.35 if st % 4 == 2 else 0.18, p=(-0.5 if st % 8 < 4 else 0.5)))
        if sec == 'build':
            mx.add('boom', mx.bar(b), boom(0.5 + 0.05 * (b - 8)))
            for st in range(0, 16, 2):
                mx.add('bass', mx.step(b, st), bass(root, s16 * 1.5, vel=0.75, bright=0.5))
            if b == 13:
                mx.add('fx', mx.bar(b), riser(bar_s * 3, 0.2))
            if b == 15:
                for st in range(8, 16):
                    mx.add('snare', mx.step(b, st), snare(0.3 + 0.08 * (st - 8)))
        if sec in ('A', 'A2'):
            double = sec == 'A2' and b >= 56
            kicks = [0, 2, 7, 10, 11] if not double else [0, 2, 3, 6, 8, 10, 11, 14]
            for st in kicks:
                mx.add('kick', mx.step(b, st), kick(1.0 if st in (0, 8) else 0.85, punch=0.9))
            for st in ((8,) if not double else (4, 12)):
                mx.add('snare', mx.step(b, st), snare(1.0))
            for st in range(0, 16, 2):
                mx.add('hats', mx.step(b, st), hat(0.4 if st % 4 == 0 else 0.25, p=-0.25))
            if b % 2 == 1:
                mx.add('metal', mx.step(b, 12), anvil(N('C#5'), 0.5, p=0.4))
            if b % 4 == 0:
                mx.add('boom', mx.bar(b), boom(0.8))
            if b in (23, 31, 55, 63):
                for st in range(8, 16):
                    mx.add('snare', mx.step(b, st), snare(0.4 + 0.07 * (st - 8), gated=False))
            for st, iv, ln, muted in RIFF:
                mx.add('bass', mx.step(b, st), bass(root + iv, s16 * ln * 0.85, vel=0.9, bright=0.9))
                for take in (0, 1):
                    mx.add('gtr', mx.step(b, st) + take * 0.005,
                           guitar(root + 12 + iv, s16 * ln * (0.9 if muted else 1.0), vel=0.75 if muted else 1.0,
                                  muted=muted, take=take, drive=18))
        if sec == 'B':
            for st in (0, 7, 10):
                mx.add('kick', mx.step(b, st), kick(1.0, punch=0.9))
            mx.add('snare', mx.step(b, 8), snare(1.0))
            for st in range(0, 16, 2):
                mx.add('hats', mx.step(b, st), hat(0.3, p=-0.25))
            mx.add('metal', mx.step(b, 12), anvil(N('C#5'), 0.4, p=0.4))
            for take in (0, 1):
                mx.add('gtr', mx.bar(b) + take * 0.005, guitar(root + 12, bar_s * 0.95, 0.85, take=take, drive=18))
            for st in range(0, 16, 2):
                mx.add('bass', mx.step(b, st), bass(root, s16 * 1.6, vel=0.8, bright=0.6))
            mx.add('brass', mx.bar(b), brass(rh, bar_s * 0.97, 0.5, attack=0.5))
        if sec == 'brk' and b >= 38:
            for st in range(0, 16, 2):
                mx.add('bass', mx.step(b, st), bass(root, s16 * 1.5, vel=0.75, bright=0.5))
            for st in range(0, 16, 4 if b == 38 else 2):
                mx.add('snare', mx.step(b, st), snare(0.2 + 0.03 * st + 0.2 * (b - 38), gated=False))
            if b == 38:
                mx.add('fx', mx.bar(b), riser(bar_s * 2, 0.22))
    mx.add('boom', mx.bar(64), boom(1.0))
    phrase(mx, 'piano', MOTIF[:11], 4, lambda m, d: P(m - 0.1, d + 0.1, 0.5))
    phrase(mx, 'piano', MOTIF, 8, lambda m, d: P(m - 0.1, d + 0.1, 0.55))
    for s_ in (16, 24):
        phrase(mx, 'lead', MOTIF, s_, lambda m, d: lead(m, d * 0.95, 0.55, p=-0.1, vib=0.1), transpose=-12)
    phrase(mx, 'lead', MOTIF, 24, lambda m, d: lead(m, d * 0.95, 0.3, p=0.1, vib=0.1))
    phrase(mx, 'piano', MOTIF, 32, lambda m, d: P(m - 0.12, d + 0.1, 0.5))
    for s_ in (40, 44):
        phrase(mx, 'piano', MB, s_, lambda m, d: P(m - 0.1, d + 0.1, 0.55))
    for s_ in (48, 56):
        phrase(mx, 'lead', MOTIF, s_, lambda m, d: lead(m, d * 0.95, 0.5, p=-0.1, vib=0.1))
        phrase(mx, 'lead', MOTIF, s_, lambda m, d: lead(m, d * 0.95, 0.5, p=0.1, vib=0.1), transpose=-12)
    phrase(mx, 'piano', MOTIF[:11], 64, lambda m, d: P(m - 0.1, d + 0.1, 0.45))
    finish(mx, 'R1', {
        'drone': {'lp': 800}, 'piano': {'lp': 4200, 'rev': [('big', 0.45)]}, 'pad': {'sc': 0.4, 'rev': [('big', 0.4)]},
        'heart': {'lp': 2500, 'rev': [('room', 0.1)]}, 'click': {'rev': [('big', 0.35)]}, 'boom': {'rev': [('room', 0.1)]},
        'kick': {'rev': [('room', 0.14)]}, 'snare': {'rev': [('room', 0.14)]}, 'hats': {'rev': [('room', 0.14)]},
        'metal': {'rev': [('big', 0.35)]}, 'bass': {'lp': 2500, 'sc': 0.35}, 'gtr': {'sc': 0.2},
        'brass': {'rev': [('big', 0.35)]}, 'lead': {'delay': (0.75, 0.4, 0.25), 'rev': [('big', 0.3)]},
        'fx': {'rev': [('big', 0.3)]},
    }, {'drone': -20, 'piano': -17, 'pad': -26, 'heart': -19, 'click': -26, 'boom': -21, 'kick': -15, 'snare': -17,
        'hats': -28, 'metal': -26, 'bass': -18, 'gtr': -17, 'brass': -23, 'lead': -19, 'fx': -28},
        dict(drive=1.15, wow=0.0003, flutter=0.0, hiss_db=-90),
        stems={'calm': ['drone', 'piano', 'pad', 'heart', 'click'],
               'drive': ['boom', 'kick', 'snare', 'hats', 'metal', 'bass', 'gtr', 'brass', 'lead', 'fx']})


# =====================================================================================================
def R2():
    BPM, BARS = 110, 72
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 24, 'A'), (24, 32, 'B'), (32, 40, 'brk'), (40, 56, 'A2'), (56, 64, 'B2'), (64, 72, 'end')])
    CH = [(N('E1'), N('E2'), [N('G3'), N('B3'), N('D4'), N('F#4')]), (N('C2'), N('C3'), [N('E3'), N('G3'), N('B3'), N('D4')]),
          (N('A1'), N('A2'), [N('C4'), N('E4'), N('G4'), N('B4')]), (N('B1'), N('B2'), [N('A3'), N('B3'), N('E4'), N('F#4')])]
    CHB = [(N('A1'), N('A2'), [N('C4'), N('E4'), N('G4'), N('B4')]), (N('F1'), N('F2'), [N('A3'), N('C4'), N('E4'), N('B4')]),
           (N('C2'), N('C3'), [N('E3'), N('G3'), N('B3'), N('D4')]), (N('B1'), N('B2'), [N('A3'), N('B3'), N('E4'), N('F#4')])]
    MEL = [(0, 0, 4, 'B4'), (0, 4, 2, 'G4'), (0, 6, 2, 'A4'), (0, 8, 4, 'B4'), (0, 12, 4, 'D5'),
           (1, 0, 8, 'E5'), (1, 8, 4, 'D5'), (1, 12, 4, 'B4'),
           (2, 0, 4, 'C5'), (2, 4, 2, 'B4'), (2, 6, 2, 'A4'), (2, 8, 4, 'G4'), (2, 12, 4, 'A4'), (3, 0, 12, 'F#4'),
           (4, 0, 4, 'B4'), (4, 4, 2, 'G4'), (4, 6, 2, 'A4'), (4, 8, 4, 'B4'), (4, 12, 4, 'E5'),
           (5, 0, 8, 'G5'), (5, 8, 4, 'F#5'), (5, 12, 4, 'E5'),
           (6, 0, 4, 'D5'), (6, 4, 2, 'C5'), (6, 6, 2, 'B4'), (6, 8, 4, 'A4'), (6, 12, 4, 'C5'), (7, 0, 16, 'B4')]
    MB = [(0, 0, 8, 'E5'), (0, 8, 4, 'D5'), (0, 12, 4, 'C5'), (1, 0, 8, 'B4'), (1, 8, 8, 'A4'),
          (2, 0, 6, 'G4'), (2, 6, 2, 'A4'), (2, 8, 8, 'B4'), (3, 0, 16, 'F#4'),
          (4, 0, 8, 'E5'), (4, 8, 4, 'G5'), (4, 12, 4, 'F#5'), (5, 0, 8, 'E5'), (5, 8, 8, 'C5'),
          (6, 0, 6, 'B4'), (6, 6, 2, 'C5'), (6, 8, 8, 'D5'), (7, 0, 16, 'B4')]
    GTR = [(0, 0, 2), (2, 1, 1), (3, 1, 1), (4, 1, 1), (5, 0, 1), (6, 1, 1), (7, 1, 1), (8, 0, 2),
           (10, 1, 1), (11, 0, 1), (12, 1, 1), (13, 1, 1), (14, 0, 2)]
    for b in range(BARS):
        sec = S(b)
        bsec = sec in ('B', 'B2')
        root, groot, voic = (CHB if bsec else CH)[b % 4] if b < 70 else CH[0]
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1500, attack=0.4, release=1.0, voices=3))
        if sec in ('intro', 'brk'):
            for st, m in ((0, 'E5'), (3, 'G5'), (6, 'E5'), (10, 'B5'), (13, 'E5')):
                mx.add('metal', mx.step(b, st), anvil(N(m) - 5, 0.5 if st else 0.8, p=0.4 if st % 2 else -0.4))
            for st in (0, 8):
                mx.add('kick', mx.step(b, st), kick(0.5 + 0.08 * (b % 4), punch=0.6))
            for st, i in ((2, 3), (7, 1), (11, 2)):
                mx.add('piano', mx.step(b, st), P(voic[i] + 12, (16 - st) * s16, 0.35))
            if sec == 'brk':
                for take in (0, 1):
                    mx.add('gtr', mx.bar(b) + 0.004 * take, guitar(groot, mx.beat * 4, 0.7, take=take))
            if b in (7, 39):
                mx.add('fx', mx.bar(b), riser(mx.beat * 4, 0.3))
                for st in range(8, 16):
                    mx.add('snare', mx.step(b, st), snare(0.3 + 0.08 * (st - 8), gated=False))
        if sec in ('A', 'A2'):
            for st in range(0, 16, 4):
                mx.add('kick', mx.step(b, st), kick(1.0))
            for st in (4, 12):
                mx.add('snare', mx.step(b, st), snare(1.0))
            if b % 8 == 7:
                for st in (13, 14, 15):
                    mx.add('snare', mx.step(b, st), snare(0.4, gated=False))
            for st in range(0, 16, 2):
                mx.add('hats', mx.step(b, st), hat(0.45 if st % 4 == 0 else 0.28))
            for st, muted, ln in GTR:
                for take in (0, 1):
                    mx.add('gtr', mx.step(b, st) + 0.004 * take,
                           guitar(groot, ln * s16 * 0.9, 0.75 if muted else 1.0, muted=bool(muted), take=take))
                mx.add('bass', mx.step(b, st), bass(root + 12, ln * s16 * 0.85, 0.9 if not muted else 0.7))
            if b % 2 == 0:
                mx.add('stab', mx.bar(b), stab([m + 12 for m in voic[:3]], 0.9))
            if b % 2 == 1:
                mx.add('metal', mx.step(b, 12), anvil(N('A5'), 0.55, p=0.3))
        if bsec:
            for st in (0, 10):
                mx.add('kick', mx.step(b, st), kick(1.0))
            mx.add('snare', mx.step(b, 8), snare(1.0))
            for st in range(0, 16, 2):
                mx.add('hats', mx.step(b, st), hat(0.35))
            for take in (0, 1):
                mx.add('gtr', mx.bar(b) + 0.004 * take, guitar(groot, mx.beat * 3.9, 0.9, take=take))
            for st in range(0, 16, 2):
                mx.add('bass', mx.step(b, st), bass(root + 12, s16 * 1.6, 0.8, bright=0.6))
            mx.add('brass_lo', mx.bar(b), brass(voic, mx.beat * 3.9, 0.5, attack=0.4))
            if sec == 'B2' and b % 2 == 0:
                mx.add('stab', mx.bar(b), stab([m + 12 for m in voic[:3]], 0.85))
            if b in (31, 63):
                for st in (12, 13, 14, 15):
                    mx.add('snare', mx.step(b, st), snare(0.6, gated=False))
    phrase(mx, 'piano', MEL, 16, pn(0.6))
    phrase(mx, 'piano', MB, 24, pn(0.6))
    phrase(mx, 'piano', MEL, 32, pn(0.5))
    phrase(mx, 'piano', MEL, 40, pn(0.55))
    phrase(mx, 'lead', MEL, 48, br(0.6))
    phrase(mx, 'piano', MEL, 48, pn(0.4))
    phrase(mx, 'lead', MB, 56, br(0.6))
    phrase(mx, 'piano', MB, 56, pn(0.4))
    for bt in (0, 0.75, 2):
        mx.add('stab', mx.bar(64, bt), stab([N('E3'), N('B3'), N('G4')], 1.0, dur=0.6))
        mx.add('kick', mx.bar(64, bt), boom(0.9))
    for take in (0, 1):
        mx.add('gtr', mx.bar(64, 2) + 0.004 * take, guitar(N('E2'), mx.beat * 6, 0.8, take=take))
    phrase(mx, 'piano', MEL[:14], 66, pn(0.45))
    finish(mx, 'R2', {
        'kick': {'rev': [('room', 0.1)]}, 'snare': {'rev': [('room', 0.15)]}, 'hats': {'lp': 10000},
        'metal': {'rev': [('hall', 0.35)]}, 'gtr': {'sc': 0.15}, 'bass': {'lp': 2500, 'sc': 0.3},
        'stab': {'rev': [('hall', 0.25)]}, 'pad': {'sc': 0.4, 'rev': [('hall', 0.3)]},
        'piano': {'lp': 5000, 'rev': [('hall', 0.35)]}, 'lead': {'rev': [('hall', 0.3)]},
        'brass_lo': {'sc': 0.25, 'rev': [('hall', 0.3)]}, 'fx': {'rev': [('hall', 0.3)]},
    }, {'kick': -15, 'snare': -18, 'hats': -30, 'metal': -25, 'gtr': -18, 'bass': -19, 'stab': -22,
        'pad': -26, 'piano': -18, 'lead': -20, 'brass_lo': -23, 'fx': -28}, dict(drive=1.8, wow=0.0006))


# =====================================================================================================
def R3():
    BPM, BARS = 96, 60
    mx = Mix(BARS * 4 * 60 / BPM + 5, BPM)
    s16 = mx.beat / 4
    SW = 0.028
    S = sections([(0, 4, 'intro'), (4, 20, 'A'), (20, 28, 'B'), (28, 32, 'brk'), (32, 48, 'A2'), (48, 56, 'B2'), (56, 60, 'out')])
    CH = [(N('A1'), [N('G3'), N('C4'), N('E4')]), (N('D2'), [N('F#3'), N('C4'), N('E4')]),
          (N('A1'), [N('G3'), N('C4'), N('E4')]), (N('D2'), [N('F#3'), N('C4'), N('E4')]),
          (N('F1'), [N('E3'), N('A3'), N('C4')]), (N('E2'), [N('D3'), N('G3'), N('B3')]),
          (N('D2'), [N('F3'), N('C4'), N('E4')]), (N('E2'), [N('G#3'), N('D4'), N('G4')])]
    CHB = [(N('D2'), [N('F3'), N('C4'), N('E4')]), (N('A1'), [N('G3'), N('C4'), N('E4')]),
           (N('D2'), [N('F3'), N('C4'), N('E4')]), (N('E2'), [N('G#3'), N('D4'), N('G4')])]
    MEL = [(0, 0, 4, 'E5'), (0, 4, 2, 'G5'), (0, 6, 2, 'E5'), (0, 8, 8, 'D5'),
           (1, 0, 6, 'C5'), (1, 6, 2, 'B4'), (1, 8, 8, 'A4'),
           (2, 0, 4, 'E5'), (2, 4, 2, 'G5'), (2, 6, 2, 'A5'), (2, 8, 8, 'G5'), (3, 0, 16, 'E5'),
           (4, 0, 4, 'C5'), (4, 4, 2, 'D5'), (4, 6, 2, 'E5'), (4, 8, 8, 'G5'), (5, 0, 8, 'E5'), (5, 8, 8, 'D5'),
           (6, 0, 6, 'C5'), (6, 6, 2, 'D5'), (6, 8, 8, 'A4'), (7, 0, 8, 'G#4'), (7, 8, 8, 'B4')]
    MB = [(0, 0, 8, 'F5'), (0, 8, 4, 'E5'), (0, 12, 4, 'D5'), (1, 0, 8, 'C5'), (1, 8, 8, 'E5'),
          (2, 0, 6, 'F5'), (2, 6, 2, 'G5'), (2, 8, 8, 'A5'), (3, 0, 8, 'G#5'), (3, 8, 8, 'E5')]
    BASS = [(0, 0, 2), (3, 12, 1), (4, 0, 1), (6, 7, 1), (7, 10, 1), (8, 0, 2), (11, 12, 1), (12, 0, 1), (14, 7, 1)]

    def t(b, st):
        return mx.step(b, st) + (SW if st % 2 else 0)

    def chord(b):
        sec = S(b)
        if b >= 59:
            return CH[0]
        return CHB[b % 4] if sec in ('B', 'B2') else CH[b % 8]

    for b in range(BARS):
        sec = S(b)
        root, voic = chord(b)
        nxt = chord(b + 1)[0]
        bsec = sec in ('B', 'B2')
        if sec in ('intro', 'A', 'A2', 'out') and b < 59:
            for st, v in ((0, 1.0), (3, 0.55), (10, 0.9), (11, 0.5) if b % 2 else (13, 0.5)):
                mx.add('kick', t(b, st), kick(v, punch=0.8))
            for st in (4, 12):
                mx.add('snare', t(b, st), snare(0.85, gated=False))
            for st in (7, 9, 15):
                mx.add('snare', t(b, st), soft_snare(0.2))
            for st in range(16):
                mx.add('hats', t(b, st), hat(0.45 if st % 2 == 0 else 0.22, open_=(st == 14 and b % 2 == 1)))
        if bsec:
            for st, v in ((0, 1.0), (10, 0.9)):
                mx.add('kick', t(b, st), kick(v, punch=0.8))
            mx.add('snare', t(b, 12), snare(0.9, gated=False))
            for st in (7, 15):
                mx.add('snare', t(b, st), soft_snare(0.18))
            for st in range(0, 16, 2):
                mx.add('hats', t(b, st), hat(0.4))
        # bass
        if sec == 'brk':
            pat = BASS[::2]
        elif bsec:
            pat = [(0, 0, 6), (8, 0, 4), (12, 7, 2)]
        else:
            pat = BASS
        if not (sec == 'out' and b == 59):
            for st, iv, ln in pat:
                mx.add('bass', t(b, st), bass(root + 12 + iv, ln * s16 * 0.8, 0.9, bright=1.2))
            if sec not in ('brk',):
                mx.add('bass', t(b, 15), bass(nxt + 12 - 1, s16 * 0.7, 0.7, bright=1.2))
        else:
            mx.add('bass', t(b, 0), bass(root + 12, mx.beat * 3, 0.9, bright=1.0))
        # wah guitar
        if sec in ('A', 'A2') or bsec:
            for st in range(16):
                chop = st in (2, 6, 10, 14)
                if bsec and not st in (6, 14):
                    continue
                wah = 500 + 1500 * ((st % 4) / 3)
                notes = voic if chop else voic[:1]
                g = sum(pluck(m + 12, s16 * (1.2 if chop else 0.35), 0.8 if chop else 0.25, bright=0.8, p=0.45) for m in notes)
                mx.add('gtr', t(b, st), bp(g, wah * 0.6, wah * 1.6))
        # electric piano
        hits = ((0, 16, 0.5),) if (sec == 'brk' or bsec) else ((0, 6, 0.5), (6, 2, 0.35), (11, 5, 0.4))
        for st, ln, v in hits:
            for i, m in enumerate(voic):
                mx.add('ep', t(b, st) + i * 0.008, epiano(m, v, ln * s16, p=-0.35))
        if bsec:
            mx.add('brass', mx.bar(b), brass(voic, mx.beat * 3.9, 0.4, attack=0.5))
        if (sec in ('A', 'A2') and b % 8 == 7) or b in (27, 55):
            for st in (0, 3):
                mx.add('stab', t(b, st), stab([N('E3'), N('G#3'), N('D4'), N('G4')], 0.9))
        if b == 59:
            mx.add('stab', t(b, 0), stab([N('A2'), N('E3'), N('G3'), N('C4')], 1.0, dur=0.8))
    phrase(mx, 'piano', MEL, 12, pn(0.55), swing=SW)
    for s_ in (20, 24):
        phrase(mx, 'piano', MB, s_, pn(0.55), swing=SW)
    phrase(mx, 'piano', MEL[:12], 28, pn(0.5), swing=SW)
    phrase(mx, 'piano', MEL, 32, pn(0.55), swing=SW)
    phrase(mx, 'piano', MEL, 40, pn(0.5), swing=SW)
    phrase(mx, 'lead', MEL, 40, lambda m, d: synth_pluck(m, d, 0.5, 0.6, 'saw', p=0.2), swing=SW)
    for s_ in (48, 52):
        phrase(mx, 'piano', MB, s_, pn(0.5), swing=SW)
        phrase(mx, 'lead', MB, s_, lambda m, d: synth_pluck(m, d, 0.5, 0.6, 'saw', p=0.2), swing=SW)
    finish(mx, 'R3', {
        'kick': {'rev': [('room', 0.12)]}, 'snare': {'rev': [('room', 0.2)]}, 'hats': {'lp': 11000},
        'bass': {'lp': 2200, 'sc': 0.2}, 'gtr': {'rev': [('room', 0.25)]}, 'ep': {'rev': [('hall', 0.25)]},
        'stab': {'rev': [('hall', 0.25)]}, 'piano': {'lp': 5000, 'rev': [('hall', 0.35)]},
        'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.25)]}, 'brass': {'rev': [('hall', 0.3)]},
    }, {'kick': -16, 'snare': -18, 'hats': -28, 'bass': -17, 'gtr': -23, 'ep': -22, 'stab': -21, 'piano': -18,
        'lead': -24, 'brass': -25}, dict(drive=1.6, wow=0.0009))


# =====================================================================================================
def R4():
    BPM, BARS = 80, 52
    mx = Mix(BARS * 4 * 60 / BPM + 7, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'calm'), (8, 16, 'tense'), (16, 24, 'loud'), (24, 28, 'brk'), (28, 36, 'tense2'),
                  (36, 44, 'loud2'), (44, 52, 'down')])
    CH = [(N('D1'), [N('F3'), N('A3'), N('D4')]), (N('D1'), [N('F3'), N('Bb3'), N('D4')]),
          (N('D1'), [N('G3'), N('Bb3'), N('D4')]), (N('C#1'), [N('E3'), N('G3'), N('A3')])]
    CHB = [(N('Bb0'), [N('D3'), N('F3'), N('Bb3')]), (N('G0'), [N('D3'), N('G3'), N('Bb3')]),
           (N('Eb1'), [N('Eb3'), N('G3'), N('Bb3')]), (N('A0'), [N('C#3'), N('G3'), N('A3')])]
    MOT = [(0, 0, 6, 'A4'), (0, 6, 2, 'Bb4'), (0, 8, 8, 'A4'), (1, 0, 8, 'F4'), (1, 8, 8, 'D4'),
           (2, 0, 6, 'G4'), (2, 6, 2, 'A4'), (2, 8, 8, 'Bb4'), (3, 0, 12, 'A4'), (3, 12, 4, 'C#5')]
    MB = [(0, 0, 8, 'F4'), (0, 8, 8, 'D4'), (1, 0, 6, 'G4'), (1, 6, 2, 'F4'), (1, 8, 8, 'D4'),
          (2, 0, 8, 'Eb4'), (2, 8, 8, 'G4'), (3, 0, 12, 'A4'), (3, 12, 4, 'C#5')]
    mx.add('drone', 0, drone(N('D2'), BARS * mx.beat * 4 + 6, vol=0.4, grit=0.3))
    for b in range(BARS):
        sec = S(b)
        root, voic = (CHB if sec == 'tense2' else CH)[b % 4] if b < 51 else CH[0]
        tense = sec in ('tense', 'loud', 'tense2', 'loud2')
        loud = sec in ('loud', 'loud2')
        for st in range(16):
            mx.add('tick', mx.step(b, st), hat(0.25 if st % 4 == 0 else 0.12, p=0.5 if st % 2 else -0.5))
        if 4 <= b < 50 and sec != 'brk':
            for st in range(0, 16, 2):
                mx.add('bass', mx.step(b, st), sub(root + 12, s16 * 1.4, 0.85 if st % 8 == 0 else 0.6))
        elif sec == 'brk':
            mx.add('bass', mx.bar(b), sub(root + 12, mx.beat * 3.8, 0.6))
        if tense:
            mx.add('tom', mx.step(b, 0), tom(N('D2'), 0.9, decay=0.5))
            mx.add('tom', mx.step(b, 10), tom(N('D2'), 0.6, decay=0.4))
            if b % 4 == 0:
                mx.add('metal', mx.bar(b), noise_sweep(mx.beat * 4, 0.3, 300, 3000, rising=(b % 8 == 0)))
            if b % 2 == 0:
                for take in (0, 1):
                    mx.add('gtr', mx.bar(b) + 0.01 * take, swell(root + 24, mx.beat * 7.5, 0.6, take, attack=mx.beat * 3))
        if loud:
            mx.add('snare', mx.step(b, 8), snare(0.9))
            for st in (3, 6, 14):
                for take in (0, 1):
                    mx.add('chug', mx.step(b, st) + 0.004 * take, guitar(root + 24, s16 * 0.8, 0.8, muted=True, take=take, drive=20))
            if b % 4 == 0:
                mx.add('stab', mx.bar(b), stab([N('D3'), N('A3'), N('F4')], 0.8, dur=0.5, cutoff=2500))
                mx.add('metal', mx.step(b, 12), anvil(N('C#5'), 0.5))
            if sec == 'loud2':
                mx.add('brass', mx.bar(b), brass(voic, mx.beat * 3.9, 0.45, attack=0.6))
        mx.add('piano', mx.bar(b), P(voic[0], mx.beat * 4, 0.4))
    for s_ in (4, 12, 20):
        phrase(mx, 'piano', MOT, s_, pn(0.55))
    phrase(mx, 'piano', MOT, 24, pn(0.5), transpose=12)
    for s_ in (28, 32):
        phrase(mx, 'piano', MB, s_, pn(0.55))
    for s_ in (36, 40):
        phrase(mx, 'piano', MOT, s_, pn(0.55))
    phrase(mx, 'lead', MOT, 40, br(0.5, attack=0.3))
    phrase(mx, 'piano', MOT, 44, pn(0.45), transpose=-12)
    phrase(mx, 'piano', MB, 48, pn(0.4))
    mx.add('tom', mx.bar(44), boom(1.0))
    finish(mx, 'R4', {
        'tick': {'lp': 9000, 'rev': [('room', 0.2)]}, 'bass': {'lp': 400}, 'tom': {'rev': [('big', 0.3)]},
        'metal': {'rev': [('big', 0.4)]}, 'gtr': {'rev': [('big', 0.45)]}, 'snare': {'rev': [('big', 0.25)]},
        'chug': {'rev': [('hall', 0.2)]}, 'stab': {'rev': [('big', 0.4)]}, 'drone': {'lp': 600},
        'piano': {'lp': 4500, 'rev': [('big', 0.45)]}, 'brass': {'rev': [('big', 0.4)]}, 'lead': {'rev': [('big', 0.35)]},
    }, {'tick': -33, 'bass': -19, 'tom': -19, 'metal': -25, 'gtr': -23, 'snare': -19, 'chug': -22, 'stab': -22,
        'drone': -24, 'piano': -18, 'brass': -25, 'lead': -21}, dict(drive=1.7, wow=0.0012, hiss_db=-56))


# =====================================================================================================
def R5():
    BPM, BARS = 84, 52
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    SW = 0.035
    S = sections([(0, 4, 'intro'), (4, 20, 'A'), (20, 28, 'B'), (28, 32, 'brk'), (32, 44, 'A2'), (44, 48, 'B2'), (48, 52, 'out')])
    CH = [(N('Bb1'), [N('D3'), N('F3'), N('A3'), N('C4')]), (N('G1'), [N('Bb2'), N('D3'), N('F3'), N('A3')]),
          (N('Eb2'), [N('G3'), N('Bb3'), N('D4'), N('A4')]), (N('F1'), [N('A3'), N('D4'), N('G4')])]
    CHB = [(N('Eb2'), [N('G3'), N('Bb3'), N('D4')]), (N('D2'), [N('F3'), N('A3'), N('C4')]),
           (N('C2'), [N('Eb3'), N('G3'), N('Bb3'), N('D4')]), (N('F1'), [N('Bb3'), N('C4'), N('Eb4')])]
    MEL = [(0, 0, 4, 'D5'), (0, 4, 4, 'F5'), (0, 8, 8, 'C5'), (1, 0, 8, 'Bb4'), (1, 8, 4, 'A4'), (1, 12, 4, 'F4'),
           (2, 0, 6, 'G4'), (2, 6, 2, 'Bb4'), (2, 8, 8, 'D5'), (3, 0, 12, 'C5'), (3, 12, 4, 'A4'),
           (4, 0, 4, 'D5'), (4, 4, 4, 'F5'), (4, 8, 8, 'G5'), (5, 0, 8, 'F5'), (5, 8, 8, 'D5'),
           (6, 0, 6, 'Eb5'), (6, 6, 2, 'D5'), (6, 8, 8, 'Bb4'), (7, 0, 16, 'C5')]
    MB = [(0, 0, 8, 'G5'), (0, 8, 4, 'F5'), (0, 12, 4, 'D5'), (1, 0, 8, 'C5'), (1, 8, 8, 'A4'),
          (2, 0, 6, 'Bb4'), (2, 6, 2, 'C5'), (2, 8, 8, 'D5'), (3, 0, 16, 'C5')]
    GTRL = [(0, 2, 6, 'F4'), (0, 10, 6, 'A4'), (1, 6, 10, 'D4'), (2, 2, 6, 'G4'), (2, 10, 6, 'Bb4'), (3, 4, 12, 'A4')]
    GTRB = [(0, 2, 6, 'D5'), (1, 6, 10, 'A4'), (2, 2, 6, 'G4'), (3, 4, 12, 'F4')]

    def t(b, st):
        return mx.step(b, st) + (SW if st % 2 else 0)

    for b in range(BARS):
        sec = S(b)
        bsec = sec in ('B', 'B2')
        root, voic = (CHB if bsec else CH)[b % 4] if b < 51 else CH[0]
        beat_on = sec in ('A', 'B', 'A2', 'B2')
        for st, ln in ((0, 10), (10, 6)) if b < 51 else ((0, 16),):
            for i, m in enumerate(voic):
                mx.add('ep', t(b, st) + i * 0.012, epiano(m, 0.45 if st == 0 else 0.32, ln * s16, p=-0.25 + 0.15 * i))
        if b >= 2:
            mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1000, attack=0.8, release=1.5, voices=3))
        if beat_on:
            for st, v in ((0, 0.9), (7, 0.6), (10, 0.8)):
                mx.add('kick', t(b, st), soft_kick(v))
            for st in (4, 12):
                mx.add('snare', t(b, st), snare(0.6, gated=False))
                mx.add('snare', t(b, st), soft_snare(0.5))
            for st in range(0, 16, 2):
                mx.add('hats', t(b, st), hat(0.25, p=0.3))
            for st in (1, 9):
                mx.add('hats', t(b, st), shaker(0.15))
            mx.add('bass', t(b, 0), sub(root + 12, mx.beat * 1.7, 0.8))
            mx.add('bass', t(b, 7), sub(root + 12, mx.beat * 0.4, 0.55))
            mx.add('bass', t(b, 10), sub(root + 12 + (7 if b % 2 else 12), mx.beat * 1.4, 0.65))
        elif sec in ('brk', 'out'):
            mx.add('bass', mx.bar(b), sub(root + 12, mx.beat * 3.8, 0.6))
    phrase(mx, 'piano', MEL, 12, pn(0.5))
    for s_ in (20, 24):
        phrase(mx, 'piano', MB, s_, pn(0.5))
        phrase(mx, 'gtr', GTRB, s_, lambda m, d: pluck(m, d, 0.6, bright=0.35, damp=0.998, p=0.35))
    phrase(mx, 'gtr', GTRL, 16, lambda m, d: pluck(m, d, 0.6, bright=0.35, damp=0.998, p=0.35))
    phrase(mx, 'gtr', GTRL, 28, lambda m, d: pluck(m, d, 0.6, bright=0.35, damp=0.998, p=0.35))
    phrase(mx, 'piano', MEL, 32, pn(0.5))
    phrase(mx, 'piano', MEL[:11], 40, pn(0.45))
    for s_ in (36, 40):
        phrase(mx, 'gtr', GTRL, s_, lambda m, d: pluck(m, d, 0.6, bright=0.35, damp=0.998, p=0.35))
    phrase(mx, 'piano', MB, 44, pn(0.5))
    phrase(mx, 'gtr', GTRB, 44, lambda m, d: pluck(m, d, 0.6, bright=0.35, damp=0.998, p=0.35))
    mx.add('piano', mx.bar(51), P(N('C5'), mx.beat * 4, 0.4))
    finish(mx, 'R5', {
        'kick': {'lp': 4000, 'rev': [('room', 0.12)]}, 'snare': {'lp': 6000, 'rev': [('room', 0.2), ('hall', 0.1)]},
        'hats': {'lp': 8000}, 'bass': {'lp': 500, 'sc': 0.2}, 'ep': {'rev': [('hall', 0.3)]},
        'pad': {'rev': [('big', 0.4)]}, 'piano': {'lp': 4500, 'rev': [('big', 0.4)]},
        'gtr': {'delay': (0.75, 0.4, 0.35), 'rev': [('hall', 0.4)]},
    }, {'kick': -17, 'snare': -20, 'hats': -30, 'bass': -18, 'ep': -20, 'pad': -26, 'piano': -18, 'gtr': -22},
        dict(drive=1.4, wow=0.0018, flutter=0.0003, hiss_db=-52))


# =====================================================================================================
def R6():
    BPM, BARS = 88, 56
    mx = Mix(BARS * 4 * 60 / BPM + 5, BPM)
    s16 = mx.beat / 4
    SW = 0.04
    S = sections([(0, 4, 'intro'), (4, 20, 'A'), (20, 28, 'B'), (28, 32, 'brk'), (32, 48, 'A2'), (48, 52, 'B2'), (52, 56, 'out')])
    CH = [(N('C2'), [N('Eb3'), N('G3'), N('Bb3'), N('D4')]), (N('Ab1'), [N('C3'), N('Eb3'), N('G3')]),
          (N('F1'), [N('Ab3'), N('C4'), N('Eb4'), N('G4')]), (N('G1'), [N('B2'), N('F3'), N('Ab3')])]
    CHB = [(N('Eb2'), [N('G3'), N('Bb3'), N('D4')]), (N('D2'), [N('F3'), N('Ab3'), N('C4')]),
           (N('C2'), [N('Eb3'), N('G3'), N('Bb3'), N('D4')]), (N('G1'), [N('B2'), N('F3'), N('Ab3')])]
    MEL = [(0, 0, 4, 'G5'), (0, 4, 4, 'Eb5'), (0, 8, 8, 'D5'), (1, 0, 8, 'C5'), (1, 8, 8, 'Bb4'),
           (2, 0, 4, 'C5'), (2, 4, 4, 'Eb5'), (2, 8, 8, 'G5'), (3, 0, 12, 'F5'),
           (4, 0, 4, 'Ab5'), (4, 4, 4, 'G5'), (4, 8, 8, 'Eb5'), (5, 0, 8, 'C5'), (5, 8, 8, 'Eb5'),
           (6, 0, 6, 'D5'), (6, 6, 2, 'C5'), (6, 8, 8, 'B4'), (7, 0, 16, 'D5')]
    MB = [(0, 0, 8, 'G5'), (0, 8, 8, 'F5'), (1, 0, 16, 'D5'), (2, 0, 8, 'Eb5'), (2, 8, 8, 'C5'), (3, 0, 16, 'Ab4'),
          (4, 0, 8, 'G4'), (4, 8, 8, 'Bb4'), (5, 0, 16, 'Eb5'), (6, 0, 8, 'D5'), (6, 8, 8, 'F5'), (7, 0, 16, 'B4')]

    def t(b, st):
        return mx.step(b, st) + (SW if st % 2 else 0)

    for b in range(BARS):
        sec = S(b)
        bsec = sec in ('B', 'B2')
        root, voic = (CHB if bsec else CH)[(b // 2) % 4] if b < 55 else CH[0]
        beat_on = sec in ('A', 'B', 'A2', 'B2')
        bus = 'chopf' if sec == 'brk' else 'chop'
        for st, ln, v in chop_hits(b) if b < 55 else ((0, 16, 0.5),):
            ch = sum(piano(m, vel=v, dur=ln * s16 * 0.95) for m in voic)
            mx.add(bus, t(b, st), crush(ch, 3, 9))
        if bsec:
            mx.add('brass_lo', mx.bar(b), brass(voic, mx.beat * 3.9, 0.4, attack=0.6))
        if beat_on:
            for st, v in ((0, 1.0), (7, 0.55), (10, 0.9)) + (((14, 0.6),) if b % 2 else ()):
                mx.add('kick', t(b, st), kick(v, punch=0.7))
            for st in (4, 12):
                mx.add('snare', t(b, st), snare(0.9, gated=False))
            for st in range(0, 16, 2):
                mx.add('hats', t(b, st), hat(0.4 if st % 4 == 0 else 0.25, p=0.25))
            mx.add('hats', t(b, 15), hat(0.15, p=0.25))
            for st, ln in ((0, 6), (7, 3), (10, 6)):
                mx.add('bass', t(b, st), sub(root + 12, ln * s16 * 0.9, 0.85))
    mx.add('vinyl', 0, fire(BARS * mx.beat * 4 + 5, vol=0.5, rate=14, seed=71))
    phrase(mx, 'piano', MEL, 12, pn(0.55))
    phrase(mx, 'piano', MB, 20, pn(0.55))
    phrase(mx, 'piano', MEL, 32, pn(0.55))
    phrase(mx, 'piano', MEL, 40, pn(0.45))
    phrase(mx, 'brass', MEL, 40, lambda m, d: brass([m - 12], d * 0.95, 0.5))
    phrase(mx, 'piano', MB[:6], 48, pn(0.5))
    phrase(mx, 'brass', MB[:6], 48, lambda m, d: brass([m - 12], d * 0.95, 0.5))
    finish(mx, 'R6', {
        'chop': {'lp': 3800, 'hp': 120, 'rev': [('room', 0.15)]}, 'chopf': {'lp': 1200, 'hp': 120, 'rev': [('hall', 0.3)]},
        'kick': {'lp': 6000}, 'snare': {'lp': 4500, 'clip': 0.3, 'rev': [('room', 0.25)]},
        'hats': {'lp': 9000}, 'bass': {'lp': 450, 'sc': 0.2}, 'vinyl': {'lp': 5000},
        'piano': {'lp': 5000, 'rev': [('hall', 0.35)]}, 'brass': {'rev': [('hall', 0.3)]}, 'brass_lo': {'rev': [('hall', 0.3)]},
    }, {'chop': -19, 'chopf': -22, 'kick': -16, 'snare': -17, 'hats': -28, 'bass': -18, 'vinyl': -38,
        'piano': -18, 'brass': -22, 'brass_lo': -25}, dict(drive=1.7, wow=0.0016, hiss_db=-54))


# =====================================================================================================
def R7():
    BPM, BARS = 132, 84
    mx = Mix(BARS * 4 * 60 / BPM + 5, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 24, 'A'), (24, 32, 'A1'), (32, 40, 'brk'), (40, 48, 'B'), (48, 64, 'A2'),
                  (64, 72, 'B2'), (72, 80, 'A3'), (80, 84, 'out')])
    ROOTS = [N('D2'), N('D2'), N('Bb1'), N('C2')]
    VOIC = [[N('F3'), N('A3'), N('E4')], [N('F3'), N('A3'), N('E4')], [N('D4'), N('F4'), N('A4')], [N('E4'), N('G4'), N('D5')]]
    BROOTS = [N('G1'), N('Bb1'), N('F1'), N('A1')]
    BVOIC = [[N('Bb3'), N('D4'), N('F4')], [N('D4'), N('F4'), N('A4')], [N('C4'), N('F4'), N('G4')], [N('D4'), N('E4'), N('G4')]]
    RIFF = [(0, 0, 3), (3, 0, 1), (4, 1, 1), (5, 1, 1), (6, 0, 2), (8, 1, 1), (9, 1, 1), (10, 0, 2), (12, 1, 1),
            (13, 1, 1), (14, 0, 2)]
    LEAD = [(0, 0, 6, 'A4'), (0, 6, 2, 'F4'), (0, 8, 8, 'D5'), (1, 0, 8, 'C5'), (1, 8, 8, 'A4'),
            (2, 0, 6, 'Bb4'), (2, 6, 2, 'C5'), (2, 8, 8, 'D5'), (3, 0, 16, 'E5')]
    MB = [(0, 0, 8, 'D5'), (0, 8, 8, 'Bb4'), (1, 0, 8, 'F5'), (1, 8, 8, 'D5'), (2, 0, 8, 'C5'), (2, 8, 8, 'A4'), (3, 0, 16, 'E5')]
    ARP = [0, 1, 2, 1]
    for b in range(BARS):
        sec = S(b)
        bsec = sec in ('B', 'B2')
        root, voic = (BROOTS[b % 4], BVOIC[b % 4]) if bsec else (ROOTS[b % 4], VOIC[b % 4])
        riff = sec in ('A', 'A1', 'A2', 'A3')
        if sec == 'intro' or riff:
            dbus = 'introdrums' if b < 4 else None
            kk = [0, 10] if b % 2 == 0 else [0, 3, 10]
            for st in kk:
                mx.add(dbus or 'kick', mx.step(b, st), kick(1.0))
            for st in (4, 12):
                mx.add(dbus or 'snare', mx.step(b, st), snare(1.0))
            for st in (7, 15):
                mx.add(dbus or 'snare', mx.step(b, st), snare(0.3, gated=False))
            for st in range(16):
                mx.add(dbus or 'hats', mx.step(b, st), hat(0.5 if st % 2 == 0 else 0.3, open_=(st == 6)))
            if b % 8 == 0 and b >= 8:
                mx.add('hats', mx.bar(b), hat(0.8, open_=True))
                mx.add('kick', mx.bar(b), boom(0.7))
            for st in range(0, 16, 2):
                mx.add('bass', mx.step(b, st), reese(root + (12 if st in (6, 14) else 0), s16 * 1.7, 0.9,
                                                       cutoff=500 + (600 if riff else 0)))
        if riff:
            for st, muted, ln in RIFF:
                for take in (0, 1):
                    mx.add('gtr', mx.step(b, st) + 0.004 * take,
                           guitar(root + 12, ln * s16 * 0.9, 0.75 if muted else 1.0, muted=bool(muted), take=take, drive=16))
            if b % 4 == 0:
                mx.add('stab', mx.bar(b), stab([m + 12 for m in voic], 0.9))
        if sec in ('A1', 'brk', 'A3'):
            for st in range(0, 16, 2):
                mx.add('piano', mx.step(b, st), P(voic[ARP[(st // 2) % 4]] + 12, s16 * 3, 0.4 if sec == 'brk' else 0.3))
            mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1400, attack=0.5, voices=3))
        if sec == 'brk' and b % 2 == 0:
            mx.add('bass', mx.bar(b), reese(root, mx.beat * 7.8, 0.7, cutoff=400))
        if bsec:
            for st in (0, 7, 10):
                mx.add('kick', mx.step(b, st), kick(1.0))
            mx.add('snare', mx.step(b, 8), snare(1.0))
            for st in range(0, 16, 2):
                mx.add('hats', mx.step(b, st), hat(0.4))
            mx.add('bass', mx.bar(b), reese(root, mx.beat * 3.9, 0.85, cutoff=700))
            for take in (0, 1):
                mx.add('gtr', mx.bar(b) + 0.004 * take, guitar(root + 12, mx.beat * 3.8, 0.9, take=take, drive=16))
            mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1400, attack=0.5, voices=3))
            if sec == 'B2' and b % 2 == 0:
                mx.add('stab', mx.bar(b), stab([m + 12 for m in voic], 0.85))
        if b in (6, 38, 46, 70):
            mx.add('fx', mx.bar(b), riser(mx.beat * 8, 0.3))
    for s_ in (40, 44):
        phrase(mx, 'brass', MB, s_, br(0.6, attack=0.1))
    for s_ in (52, 56, 60):
        phrase(mx, 'brass', LEAD, s_, br(0.6, attack=0.08))
    for s_ in (64, 68):
        phrase(mx, 'brass', MB, s_, br(0.65, attack=0.1))
    for s_ in (72, 76):
        phrase(mx, 'brass', LEAD, s_, br(0.65, attack=0.08))
    for bt in (0, 0.75, 1.5, 3):
        mx.add('stab', mx.bar(80, bt), stab([N('D3'), N('A3'), N('F4')], 1.0, dur=0.5))
        mx.add('kick', mx.bar(80, bt), boom(1.0))
    finish(mx, 'R7', {
        'introdrums': {'lp': 900, 'hp': 60}, 'kick': {'rev': [('room', 0.1)]}, 'snare': {'rev': [('room', 0.15)]},
        'hats': {}, 'bass': {'sc': 0.35}, 'gtr': {'sc': 0.15}, 'stab': {'rev': [('hall', 0.25)]},
        'piano': {'lp': 5000, 'rev': [('hall', 0.35)]}, 'pad': {'sc': 0.4, 'rev': [('hall', 0.3)]},
        'brass': {'rev': [('hall', 0.3)]}, 'fx': {'rev': [('hall', 0.3)]},
    }, {'introdrums': -19, 'kick': -14, 'snare': -17, 'hats': -27, 'bass': -17, 'gtr': -18, 'stab': -20,
        'piano': -20, 'pad': -26, 'brass': -19, 'fx': -27}, dict(drive=2.0, wow=0.0005))


# =====================================================================================================
def R8():
    BPM, BARS = 100, 64
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 4, 'intro'), (4, 12, 'A'), (12, 24, 'A1'), (24, 28, 'brk'), (28, 36, 'B'), (36, 56, 'A2'), (56, 64, 'out')])
    CH = [(N('E1'), [N('E3'), N('G#3'), N('B3')]), (N('F1'), [N('F3'), N('A3'), N('C4')]),
          (N('D2'), [N('F3'), N('A3'), N('D4')]), (N('E1'), [N('E3'), N('G#3'), N('D4')])]
    CHB = [(N('A1'), [N('A3'), N('C4'), N('E4')]), (N('D2'), [N('F3'), N('A3'), N('D4')]),
           (N('F1'), [N('F3'), N('A3'), N('C4')]), (N('E1'), [N('E3'), N('G#3'), N('B3')])]
    MOT = [(0, 0, 2, 'E4'), (0, 2, 2, 'F4'), (0, 4, 4, 'G#4'), (0, 8, 2, 'A4'), (0, 10, 2, 'G#4'), (0, 12, 4, 'F4'),
           (1, 0, 8, 'E4'), (1, 8, 2, 'B4'), (1, 10, 2, 'C5'), (1, 12, 4, 'B4'),
           (2, 0, 4, 'A4'), (2, 4, 4, 'G#4'), (2, 8, 4, 'F4'), (2, 12, 4, 'G#4'), (3, 0, 16, 'E4')]
    MB = [(0, 0, 4, 'C5'), (0, 4, 4, 'B4'), (0, 8, 4, 'A4'), (0, 12, 4, 'G#4'), (1, 0, 8, 'A4'), (1, 8, 4, 'F4'), (1, 12, 4, 'D4'),
          (2, 0, 4, 'F4'), (2, 4, 4, 'G#4'), (2, 8, 4, 'A4'), (2, 12, 4, 'C5'), (3, 0, 12, 'B4'), (3, 12, 4, 'G#4')]
    HAND = [(0, 'D', 0.9), (3, 'T', 0.5), (4, 'T', 0.6), (6, 'D', 0.7), (8, 'T', 0.6), (10, 'D', 0.8), (12, 'T', 0.6),
            (14, 'T', 0.4), (15, 'T', 0.3)]
    mx.add('drone', 0, drone(N('E2'), BARS * mx.beat * 4 + 6, vol=0.4, grit=0.2))
    for b in range(BARS):
        sec = S(b)
        root, voic = (CHB if sec == 'B' else CH)[b % 4] if b < 63 else CH[0]
        hands = sec != 'intro' and not (sec == 'out' and b >= 60)
        back = sec in ('A1', 'A2')
        if hands:
            for st, kind, v in HAND:
                mx.add('hand', mx.step(b, st), doum(v, p=-0.2) if kind == 'D' else tek(v, p=0.3))
            for st in range(16):
                mx.add('hand', mx.step(b, st), shaker(0.2 if st % 2 else 0.3, p=-0.4))
        if sec != 'intro' and sec != 'brk':
            mx.add('piano', mx.bar(b), P(voic[0] - 12, mx.beat * 4, 0.4))
            for i, m in enumerate(voic):
                mx.add('piano', mx.bar(b, 2) + i * 0.03, P(m, mx.beat * 2, 0.3))
        if back:
            for st in (0, 10):
                mx.add('kick', mx.step(b, st), kick(0.9, punch=0.8))
            for st in (4, 12):
                mx.add('snare', mx.step(b, st), clap(0.6))
                mx.add('snare', mx.step(b, st), snare(0.6, gated=True))
            for st in (0, 6, 10):
                mx.add('bass', mx.step(b, st), reese(root + 12, s16 * (6 if st == 0 else 3.5), 0.8, cutoff=600))
            if b % 2 == 0:
                for take in (0, 1):
                    mx.add('gtr', mx.bar(b) + 0.01 * take, swell(root + 24, mx.beat * 7.5, 0.6, take, attack=mx.beat * 2))
        if sec == 'B':
            for st in (0, 10):
                mx.add('kick', mx.step(b, st), kick(0.85, punch=0.8))
            mx.add('snare', mx.step(b, 12), clap(0.55))
            mx.add('snare', mx.step(b, 12), snare(0.55, gated=True))
            mx.add('bass', mx.bar(b), reese(root + 12, mx.beat * 3.8, 0.7, cutoff=500))
            mx.add('brass', mx.bar(b), brass(voic, mx.beat * 3.9, 0.4, attack=0.5))
        if b in (35, 55):
            mx.add('fx', mx.bar(b - 1), riser(mx.beat * 8, 0.25))
    oud = lambda m, d: pluck(m, d + 0.2, 0.8, bright=0.75, damp=0.993, p=-0.25)
    for s_, tr in ((0, 0), (4, 0), (8, 0), (12, 0), (16, 12), (20, 12), (36, 0), (40, 12), (44, 0), (48, 12), (52, 0), (56, 0)):
        phrase(mx, 'oud', MOT, s_, oud, transpose=tr)
    for s_ in (28, 32):
        phrase(mx, 'oud', MB, s_, oud)
        phrase(mx, 'piano', MB, s_, pn(0.45), transpose=12)
    for s_ in (16, 20, 44, 48):
        phrase(mx, 'lead', MOT, s_, lambda m, d: lead(m + 12, d * 0.95, 0.45, vib=0.08))
    phrase(mx, 'piano', MOT, 24, pn(0.5), transpose=12)
    phrase(mx, 'piano', MOT, 60, pn(0.45), transpose=12)
    finish(mx, 'R8', {
        'drone': {'lp': 900}, 'hand': {'rev': [('room', 0.2), ('hall', 0.1)]}, 'piano': {'lp': 5000, 'rev': [('hall', 0.35)]},
        'kick': {'rev': [('room', 0.1)]}, 'snare': {'rev': [('room', 0.2)]}, 'bass': {'sc': 0.3},
        'gtr': {'rev': [('big', 0.4)]}, 'oud': {'rev': [('hall', 0.25)]}, 'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]},
        'brass': {'rev': [('hall', 0.3)]}, 'fx': {'rev': [('hall', 0.3)]},
    }, {'drone': -24, 'hand': -19, 'piano': -21, 'kick': -16, 'snare': -18, 'bass': -19, 'gtr': -23, 'oud': -18,
        'lead': -22, 'brass': -24, 'fx': -28}, dict(drive=1.6, wow=0.0010))


# =====================================================================================================
def R9():
    BPM, BARS = 76, 48
    mx = Mix(BARS * 4 * 60 / BPM + 7, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 16, 'mid'), (16, 24, 'full'), (24, 28, 'brk'), (28, 36, 'B'), (36, 44, 'full2'), (44, 48, 'end')])
    CH = [(N('A1'), [N('C3'), N('E3'), N('B3')]), (N('F1'), [N('A2'), N('C3'), N('E3')]),
          (N('C2'), [N('E3'), N('G3'), N('C4')]), (N('E1'), [N('D3'), N('E3'), N('G#3')])]
    CHB = [(N('D1'), [N('D3'), N('F3'), N('A3')]), (N('F1'), [N('A2'), N('C3'), N('F3')]),
           (N('G1'), [N('B2'), N('D3'), N('G3')]), (N('E1'), [N('D3'), N('E3'), N('G#3')])]
    MEL = [(0, 0, 8, 'E5'), (0, 8, 4, 'C5'), (0, 12, 4, 'B4'), (1, 0, 8, 'A4'), (1, 8, 8, 'C5'),
           (2, 0, 6, 'G4'), (2, 6, 2, 'A4'), (2, 8, 8, 'E5'), (3, 0, 16, 'D5'),
           (4, 0, 8, 'E5'), (4, 8, 4, 'F5'), (4, 12, 4, 'G5'), (5, 0, 8, 'A5'), (5, 8, 8, 'F5'),
           (6, 0, 6, 'E5'), (6, 6, 2, 'D5'), (6, 8, 8, 'C5'), (7, 0, 16, 'B4')]
    MB = [(0, 0, 8, 'A4'), (0, 8, 8, 'D5'), (1, 0, 8, 'C5'), (1, 8, 8, 'A4'), (2, 0, 8, 'B4'), (2, 8, 8, 'D5'),
          (3, 0, 12, 'E5'), (3, 12, 4, 'G#4'), (4, 0, 8, 'A4'), (4, 8, 8, 'F5'), (5, 0, 8, 'E5'), (5, 8, 8, 'C5'),
          (6, 0, 8, 'D5'), (6, 8, 8, 'B4'), (7, 0, 16, 'E5')]
    MARCH = [(0, 0.5), (3, 0.25), (4, 0.4), (6, 0.25), (7, 0.2), (8, 0.5), (11, 0.25), (12, 0.4), (14, 0.3), (15, 0.25)]
    for b in range(BARS):
        sec = S(b)
        root, voic = (CHB if sec == 'B' else CH)[b % 4] if b < 47 else CH[0]
        drums = sec in ('mid', 'full', 'B', 'full2')
        full = sec in ('full', 'full2')
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1100, attack=0.8, release=1.5, voices=3))
        mx.add('piano', mx.bar(b), P(root + 12, mx.beat * 4, 0.4))
        if drums:
            mx.add('timp', mx.step(b, 0), timpani(root + 12, 0.9))
            mx.add('timp', mx.step(b, 8), timpani(root + 12 + 7 if root + 19 < 60 else root + 12, 0.6))
            for st, v in MARCH:
                mx.add('snare', mx.step(b, st), soft_snare(v * (1.3 if full or sec == 'B' else 0.9), p=-0.2))
            mx.add('brass_lo', mx.bar(b), brass([root + 12, root + 19], mx.beat * 3.9, 0.5 if not full else 0.7, attack=0.5))
            if b % 4 == 3:
                for k in range(16):
                    mx.add('timp', mx.step(b, 8) + k * s16 / 2, timpani(root + 12, 0.2 + 0.03 * k))
        if full:
            mx.add('kick', mx.bar(b), boom(0.7))
            mx.add('brass_hi', mx.bar(b), brass([m + 12 for m in voic], mx.beat * 3.9, 0.35, attack=0.3))
        if sec == 'brk' and b == 27:
            for k in range(16):
                mx.add('timp', mx.step(b, 8) + k * s16 / 2, timpani(N('D2'), 0.1 + 0.02 * k))
    phrase(mx, 'piano', MEL[:9], 4, pn(0.5))
    phrase(mx, 'piano', MEL, 8, pn(0.5))
    phrase(mx, 'lead', MEL, 16, lambda m, d: brass([m, m - 12], d * 0.97, 0.7, attack=0.1, bright=3000))
    phrase(mx, 'piano', MEL, 16, pn(0.4))
    phrase(mx, 'piano', MEL[:9], 24, pn(0.45))
    phrase(mx, 'lead', MB, 28, lambda m, d: brass([m, m - 12], d * 0.97, 0.6, attack=0.15, bright=2600))
    phrase(mx, 'piano', MB, 28, pn(0.4))
    phrase(mx, 'lead', MEL, 36, lambda m, d: brass([m, m - 12], d * 0.97, 0.75, attack=0.1, bright=3000))
    phrase(mx, 'piano', MEL, 36, pn(0.4), transpose=12)
    phrase(mx, 'piano', MEL[:9], 44, pn(0.45))
    for k in range(24):
        mx.add('timp', mx.bar(46, 2) + k * s16 / 2, timpani(N('A2'), 0.15 + 0.03 * k))
    mx.add('timp', mx.bar(47), timpani(N('A2'), 1.0))
    mx.add('kick', mx.bar(47), boom(1.0))
    finish(mx, 'R9', {
        'pad': {'rev': [('big', 0.4)]}, 'piano': {'lp': 5000, 'rev': [('big', 0.4)]},
        'timp': {'rev': [('big', 0.35)]}, 'snare': {'rev': [('hall', 0.3)]}, 'brass_lo': {'rev': [('big', 0.35)]},
        'brass_hi': {'rev': [('big', 0.4)]}, 'lead': {'rev': [('big', 0.35)]}, 'kick': {'rev': [('big', 0.3)]},
    }, {'pad': -25, 'piano': -18, 'timp': -17, 'snare': -24, 'brass_lo': -22, 'brass_hi': -24, 'lead': -18,
        'kick': -20}, dict(drive=1.3, wow=0.0008))


if __name__ == '__main__':
    {'R1': R1, 'R2': R2, 'R3': R3, 'R4': R4, 'R5': R5, 'R6': R6, 'R7': R7, 'R8': R8, 'R9': R9}[sys.argv[1]]()
