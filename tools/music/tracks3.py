"""Batch 3: full-length tracks aimed at Zac's feedback (serious, minor, weighty; no chimes, no bounce, no airy breaks).
Usage: python3 tracks3.py <13-18 | vic | def | start>
13 Foundry        Hearth, loud/rough     heavy industrial, half-time riff, anvils and bellows, brass
14 Lantern Line   Hearth, mid-loud       Lanternlight reimagined in D minor: the march parts, heavier, no bells
15 Ore Run        shared groove          funk in E dorian, clav, bass, electric piano, guitar hits
16 Dead Reckoning shared groove, soft    dark trip-hop, chopped piano loop (no scratches), clean guitar
17 Hollow Heart   Blight, loud/rough     Sculkwake-style calm into big beat, reese riff, tritone stabs
18 Countdown      superweapon cue        exactly 4:00, four one-minute stages, the final hit lands on 4:00
vic / def / start  stingers
"""
import sys
import numpy as np
from synth import *
from tracks import finish, P

N = note


def sections(table):
    def f(b):
        for a, z, name in table:
            if a <= b < z:
                return name
        return table[-1][2]
    return f


def phrase(mx, bus, ph, start, fn, transpose=0, swing=0.0):
    s16 = mx.beat / 4
    for bo, st, ln, nm in ph:
        at = mx.step(start + bo, st) + (swing if st % 2 else 0)
        mx.add(bus, at, fn(N(nm) + transpose, ln * s16), jitter=0.006)


def pn(vel):
    return lambda m, d: P(m, d, vel)


def br(vel, attack=0.12, octave=True):
    return lambda m, d: brass([m, m - 12] if octave else [m], d * 0.96, vel, attack=attack)


# =====================================================================================================
def t13():
    BPM, BARS = 100, 76
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 24, 'A'), (24, 32, 'B'), (32, 40, 'brk'), (40, 56, 'A2'), (56, 68, 'B2'), (68, 76, 'out')])
    # (bass root, guitar root, voicing)
    CHA = [(N('C2'), N('C2'), [N('Eb3'), N('G3'), N('C4'), N('D4')]), (N('C2'), N('C2'), [N('Eb3'), N('G3'), N('Bb3'), N('D4')]),
           (N('Ab1'), N('Ab2'), [N('C3'), N('Eb3'), N('G3')]), (N('Bb1'), N('Bb2'), [N('D3'), N('F3'), N('Bb3'), N('C4')])]
    CHB = [(N('F1'), N('F2'), [N('Ab3'), N('C4'), N('Eb4')]), (N('Ab1'), N('Ab2'), [N('C3'), N('Eb3'), N('G3')]),
           (N('G1'), N('G2'), [N('Eb3'), N('G3'), N('Bb3')]), (N('G1'), N('G2'), [N('B2'), N('D3'), N('F3')])]
    MA = [(0, 0, 4, 'G4'), (0, 4, 4, 'C5'), (0, 8, 4, 'Eb5'), (0, 12, 4, 'D5'), (1, 0, 8, 'C5'), (1, 8, 8, 'G4'),
          (2, 0, 4, 'Ab4'), (2, 4, 4, 'C5'), (2, 8, 4, 'Eb5'), (2, 12, 4, 'F5'), (3, 0, 16, 'D5')]
    MB = [(0, 0, 8, 'F5'), (0, 8, 4, 'Eb5'), (0, 12, 4, 'C5'), (1, 0, 8, 'Eb5'), (1, 8, 8, 'C5'),
          (2, 0, 8, 'Bb4'), (2, 8, 8, 'G4'), (3, 0, 8, 'B4'), (3, 8, 8, 'D5')]
    RIFF = [(0, 0, 3), (3, 1, 1), (4, 1, 1), (6, 0, 2), (8, 1, 1), (9, 1, 1), (10, 0, 2), (12, 1, 1), (13, 1, 1), (14, 0, 2)]
    for b in range(BARS):
        sec = S(b)
        bsec = sec in ('B', 'B2')
        root, groot, voic = (CHB if bsec else CHA)[b % 4] if b < 74 else CHA[0]
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1300, attack=0.5, release=1.2, voices=3))
        if b % 4 == 0 and sec != 'out':
            mx.add('bellows', mx.bar(b), noise_sweep(mx.beat * 4, 0.35, 90, 700, rising=True))
        if sec in ('intro', 'brk'):
            for st, m, v in ((0, 'C5', 0.8), (3, 'Eb5', 0.45), (6, 'C5', 0.5), (10, 'G5', 0.5), (13, 'C5', 0.4)):
                mx.add('metal', mx.step(b, st), anvil(N(m) - 5, v, p=0.4 if st % 2 else -0.4))
            for st, i in ((2, -1), (7, 1), (11, 2)):
                mx.add('piano', mx.step(b, st), P(voic[i] + 12, (16 - st) * s16, 0.33))
            if b >= 4 or sec == 'brk':
                mx.add('kick', mx.bar(b), kick(0.7, punch=0.6))
            if sec == 'brk':
                for take in (0, 1):
                    mx.add('gtr', mx.bar(b) + 0.004 * take, guitar(groot, mx.beat * 3.8, 0.6, take=take, drive=10))
            if b in (7, 39):
                mx.add('fx', mx.bar(b), riser(mx.beat * 4, 0.3))
                for st in range(8, 16):
                    mx.add('snare', mx.step(b, st), snare(0.3 + 0.08 * (st - 8), gated=False))
        if sec in ('A', 'A2'):
            for st in [0, 6, 10] + ([14] if b % 2 else []):
                mx.add('kick', mx.step(b, st), kick(1.0 if st == 0 else 0.85))
            mx.add('snare', mx.step(b, 8), snare(1.0))
            for st in range(0, 16, 1 if sec == 'A2' else 2):
                mx.add('hats', mx.step(b, st), hat(0.45 if st % 4 == 0 else 0.25, p=0.25))
            for st, muted, ln in RIFF:
                for take in (0, 1):
                    mx.add('gtr', mx.step(b, st) + 0.004 * take,
                           guitar(groot, ln * s16 * 0.9, 0.75 if muted else 1.0, muted=bool(muted), take=take, drive=16))
                mx.add('bass', mx.step(b, st), bass(root, ln * s16 * 0.85, 0.85 if not muted else 0.65, bright=0.7))
            mx.add('metal', mx.step(b, 14), anvil(N('G5') if b % 2 else N('C6') - 2, 0.55, p=0.35))
        if bsec:
            for st in (0, 3, 8, 10):
                mx.add('kick', mx.step(b, st), kick(1.0 if st in (0, 8) else 0.8))
            for st in (4, 12):
                mx.add('snare', mx.step(b, st), snare(1.0))
            for st in range(16):
                mx.add('hats', mx.step(b, st), hat(0.45 if st % 2 == 0 else 0.25, open_=(st == 14)))
            for q in range(4):
                for take in (0, 1):
                    mx.add('gtr', mx.bar(b, q) + 0.004 * take, guitar(groot, mx.beat * 0.9, 0.9, take=take, drive=16))
                mx.add('bass', mx.bar(b, q), bass(root, mx.beat * 0.85, 0.85, bright=0.7))
            mx.add('brass_lo', mx.bar(b), brass(voic, mx.beat * 3.9, 0.5, attack=0.4))
            if sec == 'B2' and b % 2 == 0:
                mx.add('stab', mx.bar(b), stab([m + 12 for m in voic], 0.85))
            if b in (31, 67):
                for st in (12, 13, 14, 15):
                    mx.add('snare', mx.step(b, st), snare(0.6, gated=False))
    for s_ in (16, 20):
        phrase(mx, 'piano', MA, s_, pn(0.6))
    for s_ in (24, 28):
        phrase(mx, 'piano', MB, s_, pn(0.6))
    for s_ in (32, 36):
        phrase(mx, 'piano', MA, s_, pn(0.5))
    for s_ in (44, 48, 52):
        phrase(mx, 'lead', MA, s_, br(0.6))
        phrase(mx, 'piano', MA, s_, pn(0.4))
    for s_ in (56, 60, 64):
        phrase(mx, 'lead', MB, s_, br(0.6))
        phrase(mx, 'piano', MB, s_, pn(0.4))
    for bt in (0, 0.75, 2):
        mx.add('stab', mx.bar(68, bt), stab([N('C3'), N('G3'), N('Eb4')], 1.0, dur=0.6))
        mx.add('kick', mx.bar(68, bt), boom(0.9))
    for take in (0, 1):
        mx.add('gtr', mx.bar(68, 2) + 0.004 * take, guitar(N('C2'), mx.beat * 6, 0.8, take=take, drive=16))
    phrase(mx, 'piano', MA, 70, pn(0.45))
    finish(mx, '13', {
        'pad': {'sc': 0.35, 'rev': [('hall', 0.3)]}, 'bellows': {'lp': 1500, 'rev': [('hall', 0.3)]},
        'metal': {'rev': [('hall', 0.35)]}, 'piano': {'lp': 5000, 'rev': [('hall', 0.35)]},
        'kick': {'rev': [('room', 0.1)]}, 'snare': {'rev': [('room', 0.2), ('hall', 0.08)]}, 'hats': {'lp': 10000},
        'gtr': {'sc': 0.15}, 'bass': {'lp': 2000, 'sc': 0.3}, 'brass_lo': {'sc': 0.25, 'rev': [('hall', 0.3)]},
        'stab': {'rev': [('hall', 0.25)]}, 'lead': {'rev': [('hall', 0.3)]}, 'fx': {'rev': [('hall', 0.3)]},
    }, {'pad': -26, 'bellows': -29, 'metal': -24, 'piano': -18, 'kick': -15, 'snare': -17, 'hats': -29, 'gtr': -17,
        'bass': -19, 'brass_lo': -23, 'stab': -21, 'lead': -19, 'fx': -28}, dict(drive=1.8, wow=0.0006))


# =====================================================================================================
def t14():
    BPM, BARS = 92, 72
    mx = Mix(BARS * 4 * 60 / BPM + 7, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'calm'), (8, 16, 'build'), (16, 32, 'march'), (32, 40, 'brk'), (40, 56, 'heavy'),
                  (56, 64, 'peak'), (64, 72, 'out')])
    CH = [(N('D2'), [N('F3'), N('A3'), N('E4')]), (N('Bb1'), [N('D3'), N('F3'), N('A3')]),
          (N('G1'), [N('Bb2'), N('D3'), N('F3'), N('A3')]), (N('A1'), [N('D3'), N('E3'), N('G3')])]
    M = [(0, 0, 6, 'F5'), (0, 6, 2, 'E5'), (0, 8, 4, 'D5'), (0, 12, 4, 'A4'), (1, 0, 8, 'Bb4'), (1, 8, 4, 'C5'), (1, 12, 4, 'D5'),
         (2, 0, 6, 'C5'), (2, 6, 2, 'Bb4'), (2, 8, 8, 'G4'), (3, 0, 12, 'E5'),
         (4, 0, 6, 'F5'), (4, 6, 2, 'A5'), (4, 8, 4, 'G5'), (4, 12, 4, 'F5'), (5, 0, 8, 'D5'), (5, 8, 4, 'C5'), (5, 12, 4, 'Bb4'),
         (6, 0, 6, 'C5'), (6, 6, 2, 'D5'), (6, 8, 8, 'Bb4'), (7, 0, 8, 'A4'), (7, 8, 8, 'C#5')]
    TOM = N('D1') + 2
    FIG = [0, 3, 6, 8, 10, 13]
    mx.add('drone', 0, drone(N('D2'), BARS * mx.beat * 4 + 6, vol=0.35, grit=0.15))
    for b in range(BARS):
        sec = S(b)
        root, voic = CH[b % 4] if b < 71 else CH[0]
        lh = [root, root + 7]
        busy = sec in ('march', 'heavy', 'peak')
        # piano bed
        mx.add('piano', mx.bar(b), P(root + 12, mx.beat * 4, 0.45))
        if busy:
            tones = [root + 19] + voic + [voic[0] + 12]
            for k, st in enumerate(FIG):
                mx.add('piano', mx.step(b, st), P(tones[(k + b) % len(tones)], (16 - st) * s16, 0.3))
        else:
            picks = [(4, voic[-1]), (8, voic[0]), (12, voic[1])] if b % 2 == 0 else [(6, voic[1]), (10, voic[-1]), (14, voic[0])]
            for st, m in picks:
                mx.add('piano', mx.step(b, st), P(m + 12, (16 - st) * s16, 0.3))
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1000, attack=0.8, release=1.5, voices=3))
        if sec == 'build':
            v = 0.45 + 0.05 * (b - 8)
            mx.add('kick', mx.bar(b), soft_kick(v))
            for st, sv in ((0, 0.5), (4, 0.3), (6, 0.25), (8, 0.45), (12, 0.3), (14, 0.25)):
                mx.add('snare', mx.step(b, st), soft_snare(sv * v * 1.4, p=-0.15))
            if b >= 12:
                for take in (0, 1):
                    mx.add('gtr', mx.bar(b) + 0.01 * take, swell(root + 12, mx.beat * 3.8, 0.4, take, attack=mx.beat * 3))
        if busy:
            mx.add('tom', mx.step(b, 0), tom(TOM, 1.0, decay=0.6))
            mx.add('tom', mx.step(b, 6), tom(TOM, 0.6, decay=0.5))
            mx.add('tom', mx.step(b, 8), tom(TOM + 5, 0.85, p=-0.2, decay=0.45))
            mx.add('tom', mx.step(b, 12), tom(TOM + 12, 0.55, p=0.25, decay=0.35))
            if b % 4 == 3:
                for i, st in enumerate((12, 13, 14, 15)):
                    mx.add('tom', mx.step(b, st), tom(TOM + 17 - 3 * i, 0.45 + 0.1 * i, p=0.3 - 0.2 * i, decay=0.3))
            for st, sv in ((4, 0.4), (6, 0.22), (7, 0.18), (10, 0.3), (14, 0.35), (15, 0.22)):
                mx.add('snare', mx.step(b, st), soft_snare(sv, p=-0.15))
            if b % 2 == 1:
                mx.add('metal', mx.step(b, 12), anvil(N('A5'), 0.45, p=0.4))
            mx.add('kick', mx.bar(b), soft_kick(0.7))
            mx.add('bass', mx.bar(b), sub(root, mx.beat * 3.9, 0.8))
            for take in (0, 1):
                mx.add('gtr', mx.bar(b) + 0.01 * take, swell(root + 12, mx.beat * 3.8, 0.5, take, attack=mx.beat * 1.5))
        if sec in ('heavy', 'peak'):
            mx.add('kick', mx.step(b, 8), kick(0.8, punch=0.7))
            for st in (0, 3, 6, 8, 10, 13):
                for take in (0, 1):
                    mx.add('chug', mx.step(b, st) + 0.004 * take, guitar(root + 12, s16 * 0.8, 0.8, muted=True, take=take, drive=16))
        if sec == 'peak':
            for st in range(2, 16, 2):
                if st not in (6, 8, 12):
                    mx.add('tom', mx.step(b, st), tom(TOM, 0.35, decay=0.3))
            for st in (4, 12):
                mx.add('snare', mx.step(b, st), snare(0.8))
            if b % 2 == 0:
                mx.add('stab', mx.bar(b), stab([m + 12 for m in voic], 0.8))
    phrase(mx, 'piano', M, 16, pn(0.55))
    phrase(mx, 'lead', M, 24, br(0.55))
    phrase(mx, 'piano', M, 32, pn(0.5))
    phrase(mx, 'lead', M, 40, br(0.55))
    phrase(mx, 'lead', M, 48, br(0.6))
    phrase(mx, 'piano', M, 48, pn(0.4))
    phrase(mx, 'lead', M, 56, br(0.65))
    phrase(mx, 'piano', M, 56, pn(0.45))
    phrase(mx, 'piano', M[:12], 64, pn(0.45))
    mx.add('tom', mx.bar(64), boom(0.8))
    finish(mx, '14', {
        'drone': {'lp': 600}, 'piano': {'lp': 4800, 'rev': [('big', 0.4)]}, 'pad': {'rev': [('big', 0.4)]},
        'kick': {'lp': 3500, 'rev': [('hall', 0.15)]}, 'snare': {'lp': 7000, 'rev': [('hall', 0.22)]},
        'gtr': {'rev': [('big', 0.4)]}, 'tom': {'rev': [('hall', 0.25)]}, 'metal': {'lp': 5000, 'rev': [('hall', 0.5)]},
        'bass': {'lp': 500, 'sc': 0.2}, 'chug': {'rev': [('hall', 0.15)]}, 'stab': {'rev': [('hall', 0.3)]},
        'lead': {'rev': [('hall', 0.3)]},
    }, {'drone': -26, 'piano': -18, 'pad': -26, 'kick': -20, 'snare': -21, 'gtr': -22, 'tom': -18, 'metal': -33,
        'bass': -20, 'chug': -22, 'stab': -22, 'lead': -20}, dict(drive=1.6, wow=0.0010))


# =====================================================================================================
def t15():
    BPM, BARS = 94, 64
    mx = Mix(BARS * 4 * 60 / BPM + 5, BPM)
    s16 = mx.beat / 4
    SW = 0.03
    S = sections([(0, 8, 'intro'), (8, 24, 'A'), (24, 32, 'B'), (32, 48, 'A2'), (48, 56, 'brk'), (56, 64, 'B2')])
    CHA = [(N('E1'), [N('G3'), N('B3'), N('D4'), N('F#4')]), (N('A1'), [N('C#3'), N('G3'), N('B3')])] * 2
    CHB = [(N('C1'), [N('E3'), N('G3'), N('B3')]), (N('B0'), [N('D3'), N('F#3'), N('A3')]),
           (N('A0'), [N('C3'), N('E3'), N('G3'), N('B3')]), (N('B0'), [N('D#3'), N('A3'), N('D4')])]
    MA = [(0, 0, 4, 'B4'), (0, 4, 2, 'D5'), (0, 6, 2, 'E5'), (0, 8, 8, 'G5'), (1, 0, 6, 'F#5'), (1, 6, 2, 'E5'), (1, 8, 8, 'D5'),
          (2, 0, 4, 'B4'), (2, 4, 2, 'D5'), (2, 6, 2, 'B4'), (2, 8, 8, 'A4'), (3, 0, 16, 'B4')]
    MB = [(0, 0, 8, 'E5'), (0, 8, 8, 'G5'), (1, 0, 8, 'F#5'), (1, 8, 8, 'D5'), (2, 0, 8, 'C5'), (2, 8, 8, 'E5'),
          (3, 0, 8, 'D#5'), (3, 8, 8, 'F#5')]
    BASS = [(0, 0, 2), (3, 12, 1), (4, 0, 1), (6, 7, 1), (7, 10, 1), (8, 0, 2), (11, 12, 1), (12, 0, 1), (14, 7, 1)]

    def t(b, st):
        return mx.step(b, st) + (SW if st % 2 else 0)

    for b in range(BARS):
        sec = S(b)
        bsec = sec in ('B', 'B2')
        root, voic = (CHB if bsec else CHA)[b % 4]
        nxt = (CHB if S(b + 1) in ('B', 'B2') else CHA)[(b + 1) % 4][0]
        thin = sec == 'brk'
        for st, v in ((0, 1.0), (3, 0.5), (10, 0.9), (11, 0.5) if b % 2 else (13, 0.5)):
            if not thin or st == 0:
                mx.add('kick', t(b, st), kick(v, punch=0.75))
        for st in (4, 12) if not thin else (12,):
            mx.add('snare', t(b, st), snare(0.85, gated=False))
        if not thin:
            for st in (7, 9, 15):
                mx.add('snare', t(b, st), soft_snare(0.2))
            for st in range(16):
                mx.add('hats', t(b, st), hat(0.42 if st % 2 == 0 else 0.2, open_=(st == 14 and b % 4 == 3)))
        if b >= 4:
            for st, iv, ln in BASS:
                mx.add('bass', t(b, st), bass(root + 12 + iv, ln * s16 * 0.8, 0.9, bright=0.8))
            mx.add('bass', t(b, 15), bass(nxt + 12 - 1, s16 * 0.7, 0.7, bright=0.8))
        if sec in ('A', 'A2'):
            for st in (0, 3, 6, 8, 11, 14):
                w = 450 + 1300 * ((st % 4) / 3)
                g = sum(pluck(m + 12, s16 * 0.5, 0.7, bright=0.95, p=0.4) for m in voic[-2:])
                mx.add('clav', t(b, st), bp(g, w * 0.6, w * 1.7))
        for st, ln, v in ((0, 6, 0.5), (6, 2, 0.35), (11, 5, 0.4)) if not bsec else ((0, 14, 0.5),):
            if b >= 8 or sec == 'intro' and b >= 4:
                for i, m in enumerate(voic):
                    mx.add('ep', t(b, st) + i * 0.008, epiano(m, v, ln * s16, p=-0.35))
        if bsec:
            for st in (0, 6):
                for take in (0, 1):
                    mx.add('gtr', t(b, st) + 0.004 * take, guitar(root + 24, s16 * (5 if st == 0 else 3), 0.8, take=take, drive=12))
            if b % 8 == 7:
                for st in (0, 3, 10):
                    mx.add('stab', t(b, st), stab([N('B2'), N('D#3'), N('A3'), N('D4')], 0.9))
    for s_ in (16, 20):
        phrase(mx, 'piano', MA, s_, pn(0.55), swing=SW)
    for s_ in (24, 28):
        phrase(mx, 'piano', MB, s_, pn(0.55), swing=SW)
    for s_ in (32, 36, 40, 44):
        phrase(mx, 'piano', MA, s_, pn(0.5), swing=SW)
    for s_ in (40, 44):
        phrase(mx, 'lead', MA, s_, lambda m, d: synth_pluck(m, d, 0.5, 0.5, 'saw', p=0.2), swing=SW)
    phrase(mx, 'piano', MA, 52, pn(0.45), swing=SW)
    for s_ in (56, 60):
        phrase(mx, 'piano', MB, s_, pn(0.5), swing=SW)
        phrase(mx, 'lead', MB, s_, br(0.5, octave=False), swing=SW)
    finish(mx, '15', {
        'kick': {'rev': [('room', 0.12)]}, 'snare': {'lp': 8000, 'rev': [('room', 0.2)]}, 'hats': {'lp': 10000},
        'bass': {'lp': 1800, 'sc': 0.2}, 'clav': {'rev': [('room', 0.2)]}, 'ep': {'rev': [('hall', 0.25)]},
        'gtr': {'sc': 0.15, 'rev': [('room', 0.15)]}, 'stab': {'rev': [('hall', 0.25)]},
        'piano': {'lp': 5000, 'rev': [('hall', 0.35)]}, 'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.25)]},
    }, {'kick': -16, 'snare': -18, 'hats': -29, 'bass': -17, 'clav': -23, 'ep': -22, 'gtr': -21, 'stab': -21,
        'piano': -18, 'lead': -23}, dict(drive=1.6, wow=0.0009))


# =====================================================================================================
def t16():
    BPM, BARS = 80, 52
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    SW = 0.04
    S = sections([(0, 4, 'intro'), (4, 20, 'A'), (20, 28, 'B'), (28, 32, 'brk'), (32, 44, 'A2'), (44, 48, 'B2'), (48, 52, 'out')])
    CHA = [(N('D1'), [N('F3'), N('A3'), N('C4'), N('E4')]), (N('Bb0'), [N('D3'), N('F3'), N('A3')]),
           (N('G0'), [N('Bb2'), N('D3'), N('F3'), N('A3')]), (N('A0'), [N('C#3'), N('G3'), N('Bb3')])]
    CHB = [(N('Eb1'), [N('G3'), N('Bb3'), N('D4')]), (N('D1'), [N('F3'), N('A3'), N('C4'), N('E4')]),
           (N('C1'), [N('Eb3'), N('G3'), N('Bb3')]), (N('A0'), [N('C#3'), N('G3'), N('Bb3')])]
    MA = [(0, 0, 4, 'A4'), (0, 4, 4, 'D5'), (0, 8, 8, 'E5'), (1, 0, 8, 'F5'), (1, 8, 4, 'E5'), (1, 12, 4, 'D5'),
          (2, 0, 6, 'Bb4'), (2, 6, 2, 'A4'), (2, 8, 8, 'G4'), (3, 0, 12, 'A4'), (3, 12, 4, 'C#5')]
    MB = [(0, 0, 8, 'G5'), (0, 8, 8, 'F5'), (1, 0, 8, 'E5'), (1, 8, 8, 'D5'), (2, 0, 8, 'Eb5'), (2, 8, 8, 'C5'), (3, 0, 16, 'C#5')]

    def t(b, st):
        return mx.step(b, st) + (SW if st % 2 else 0)

    for b in range(BARS):
        sec = S(b)
        bsec = sec in ('B', 'B2')
        root, voic = (CHB if bsec else CHA)[b % 4] if b < 51 else CHA[0]
        beat_on = sec in ('A', 'B', 'A2', 'B2')
        if sec in ('intro', 'A', 'brk', 'A2', 'out'):
            bus = 'chopf' if sec == 'brk' else 'chop'
            for st, ln, v in ((0, 6, 0.55), (6, 4, 0.4), (10, 6, 0.45)) if b % 2 == 0 else ((0, 8, 0.5), (11, 5, 0.4)):
                ch = sum(piano(m, vel=v, dur=ln * s16 * 0.95) for m in voic)
                mx.add(bus, t(b, st), crush(ch, 3, 9))
        if sec in ('B', 'A2', 'B2'):
            for st, ln, v in ((0, 10, 0.45), (10, 6, 0.32)):
                for i, m in enumerate(voic):
                    mx.add('ep', t(b, st) + i * 0.012, epiano(m, v, ln * s16, p=-0.25 + 0.15 * i))
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=900, attack=0.8, release=1.5, voices=3))
        if beat_on:
            for st, v in ((0, 0.95), (7, 0.6), (10, 0.85)):
                mx.add('kick', t(b, st), kick(v, punch=0.6))
            for st in (4, 12):
                mx.add('snare', t(b, st), snare(0.6, gated=False))
                mx.add('snare', t(b, st), soft_snare(0.5))
            for st in range(0, 16, 2):
                mx.add('hats', t(b, st), hat(0.25, p=0.3))
            mx.add('hats', t(b, 9), shaker(0.15))
            mx.add('bass', t(b, 0), sub(root + 12, mx.beat * 1.7, 0.8))
            mx.add('bass', t(b, 7), sub(root + 12, mx.beat * 0.4, 0.55))
            mx.add('bass', t(b, 10), sub(root + 12 + (7 if b % 2 else 12), mx.beat * 1.4, 0.65))
        if sec in ('B', 'A2', 'B2'):
            for st, m in ((2, voic[-1] + 12), (10, voic[1] + 12)):
                mx.add('gtr', t(b, st), pluck(m, 6 * s16, 0.55, bright=0.35, damp=0.998, p=0.35))
    mx.add('vinyl', 0, fire(BARS * mx.beat * 4 + 6, vol=0.5, rate=12, seed=81))
    for s_ in (12, 16):
        phrase(mx, 'piano', MA, s_, pn(0.5), swing=SW)
    for s_ in (20, 24):
        phrase(mx, 'piano', MB, s_, pn(0.5), swing=SW)
    for s_ in (32, 36, 40):
        phrase(mx, 'piano', MA, s_, pn(0.5), swing=SW)
    phrase(mx, 'piano', MB, 44, pn(0.5), swing=SW)
    mx.add('piano', mx.bar(51), P(N('D4'), mx.beat * 4, 0.45))
    finish(mx, '16', {
        'chop': {'lp': 3800, 'hp': 120, 'rev': [('room', 0.15)]}, 'chopf': {'lp': 1200, 'hp': 120, 'rev': [('hall', 0.3)]},
        'ep': {'rev': [('hall', 0.3)]}, 'pad': {'rev': [('big', 0.4)]}, 'kick': {'lp': 5000, 'rev': [('room', 0.12)]},
        'snare': {'lp': 5000, 'clip': 0.35, 'rev': [('room', 0.2), ('hall', 0.1)]}, 'hats': {'lp': 8000},
        'bass': {'lp': 500, 'sc': 0.2}, 'gtr': {'delay': (0.75, 0.4, 0.35), 'rev': [('hall', 0.4)]},
        'vinyl': {'lp': 5000}, 'piano': {'lp': 4500, 'rev': [('big', 0.4)]},
    }, {'chop': -20, 'chopf': -22, 'ep': -21, 'pad': -27, 'kick': -16, 'snare': -19, 'hats': -30, 'bass': -18,
        'gtr': -22, 'vinyl': -38, 'piano': -18}, dict(drive=1.5, wow=0.0016, flutter=0.0003, hiss_db=-54))


# =====================================================================================================
def t17():
    BPM, BARS = 116, 80
    mx = Mix(BARS * 4 * 60 / BPM + 7, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'calm'), (8, 16, 'build'), (16, 32, 'A'), (32, 40, 'B'), (40, 48, 'brk'), (48, 64, 'A2'),
                  (64, 72, 'B2'), (72, 80, 'out')])
    CHA = [(N('F#1'), [N('A3'), N('C#4'), N('G#4')]), (N('G1'), [N('B3'), N('D4'), N('F#4')]),
           (N('F#1'), [N('A3'), N('C#4'), N('E4')]), (N('E1'), [N('G#3'), N('B3'), N('D4')])]
    CHB = [(N('D1'), [N('F#3'), N('A3'), N('C#4')]), (N('E1'), [N('G#3'), N('B3'), N('D4')]),
           (N('F#1'), [N('A3'), N('C#4'), N('E4')]), (N('G1'), [N('B3'), N('D4'), N('F#4')])]
    M = [(0, 0, 8, 'C#5'), (0, 8, 4, 'D5'), (0, 12, 4, 'C#5'), (1, 0, 8, 'B4'), (1, 8, 8, 'A4'),
         (2, 0, 6, 'G4'), (2, 6, 2, 'A4'), (2, 8, 8, 'C#5'), (3, 0, 16, 'F#4')]
    REESE = [0, 0, 1, 0, 0, 12, 6, 0]
    mx.add('drone', 0, drone(N('F#1'), BARS * mx.beat * 4 + 7, vol=0.45, grit=0.4))
    for b in range(BARS):
        sec = S(b)
        bsec = sec in ('B', 'B2')
        root, voic = (CHB if bsec else CHA)[b % 4] if b < 78 else CHA[0]
        calm = sec in ('calm', 'build', 'brk', 'out')
        if calm:
            mx.add('piano', mx.bar(b), P(root + 12 - 0.1, mx.beat * 4, 0.45))
            picks = [(6, voic[-1]), (10, voic[0]), (12, voic[1])] if b % 2 == 0 else [(4, voic[1]), (8, voic[-1]), (14, voic[0])]
            for st, m in picks:
                mx.add('piano', mx.step(b, st), P(m + 12 - 0.1, (16 - st) * s16, 0.3))
            nclick = 3 + (b % 8) // 2
            for _ in range(nclick):
                mx.add('click', mx.step(b, int(rng.integers(0, 16))), sculk_click(rng.uniform(0.2, 0.45), p=rng.uniform(-0.8, 0.8)))
            if b >= 4 and sec != 'out' or sec == 'out' and b < 76:
                mx.add('kick', mx.bar(b), soft_kick(0.6))
                mx.add('kick', mx.bar(b, 0.4), soft_kick(0.42))
        else:
            for st in (0, 6, 10):
                for m in (root + 24, root + 36):
                    mx.add('piano', mx.step(b, st), P(m - 0.1, s16 * 3, 0.35))
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=800, attack=0.8, release=1.5, spread=0.03, voices=3))
        if sec == 'build':
            if b % 2 == 0:
                mx.add('bass', mx.bar(b), reese(root + 12, mx.beat * 7.8, 0.7, cutoff=400))
            if b >= 14:
                mx.add('fx', mx.bar(b), riser(mx.beat * 4, 0.25))
            if b == 15:
                for st in range(16):
                    mx.add('snare', mx.step(b, st), snare(0.2 + 0.05 * st, gated=False))
        if sec in ('A', 'A2'):
            kk = [0, 10] if b % 2 == 0 else [0, 3, 10]
            for st in kk:
                mx.add('kick', mx.step(b, st), kick(1.0))
            for st in (4, 12):
                mx.add('snare', mx.step(b, st), snare(1.0))
            for st in (7, 15):
                mx.add('snare', mx.step(b, st), snare(0.28, gated=False))
            for st in range(16):
                mx.add('hats', mx.step(b, st), hat(0.45 if st % 2 == 0 else 0.25))
            for i, iv in enumerate(REESE):
                mx.add('bass', mx.bar(b, i * 0.5), reese(root + 12 + iv, mx.beat * 0.45, 0.9, cutoff=900))
            for st, iv, ln in ((0, 0, 3), (6, 1, 2), (10, 6, 2)):
                for take in (0, 1):
                    mx.add('gtr', mx.step(b, st) + 0.004 * take, guitar(root + 12 + iv, ln * s16 * 0.9, 1.0, take=take, drive=18))
            if b % 8 == 0:
                mx.add('metal', mx.bar(b), noise_sweep(mx.beat * 8, 0.3, 300, 3000, rising=(b % 16 == 0)))
        if bsec:
            for st in (0, 7, 10):
                mx.add('kick', mx.step(b, st), kick(1.0))
            mx.add('snare', mx.step(b, 8), snare(1.0))
            for st in range(0, 16, 2):
                mx.add('hats', mx.step(b, st), hat(0.35))
            mx.add('bass', mx.bar(b), reese(root + 12, mx.beat * 3.9, 0.85, cutoff=700))
            for take in (0, 1):
                mx.add('gtr', mx.bar(b) + 0.004 * take, guitar(root + 12, mx.beat * 3.8, 0.85, take=take, drive=18))
            mx.add('brass_lo', mx.bar(b), brass(voic, mx.beat * 3.9, 0.5, attack=0.5))
            mx.add('click', mx.step(b, 12), anvil(N('C#5'), 0.4, p=0.4))
    for s_ in (24, 28):
        phrase(mx, 'lead', M, s_, lambda m, d: lead(m, d * 0.95, 0.5, p=-0.1, vib=0.1), transpose=-12)
    for s_ in (32, 36):
        phrase(mx, 'piano', M, s_, pn(0.55), transpose=-0.1)
    for s_ in (40, 44):
        phrase(mx, 'piano', M, s_, pn(0.5), transpose=-0.1)
    for s_ in (56, 60):
        phrase(mx, 'lead', M, s_, lambda m, d: lead(m, d * 0.95, 0.5, p=-0.1, vib=0.1))
        phrase(mx, 'lead', M, s_, lambda m, d: lead(m, d * 0.95, 0.5, p=-0.1, vib=0.1), transpose=-12)
    for s_ in (64, 68):
        phrase(mx, 'brass', M, s_, br(0.6, octave=True))
    for bt in (0, 0.75, 2):
        mx.add('stab', mx.bar(72, bt), stab([N('F#2'), N('C#3'), N('A3')], 1.0, dur=0.6))
        mx.add('kick', mx.bar(72, bt), boom(0.9))
    finish(mx, '17', {
        'drone': {'lp': 800}, 'piano': {'lp': 4200, 'rev': [('big', 0.45)]}, 'click': {'rev': [('big', 0.35)]},
        'pad': {'sc': 0.35, 'rev': [('big', 0.4)]}, 'kick': {'rev': [('room', 0.1)]}, 'snare': {'rev': [('room', 0.15)]},
        'hats': {'lp': 10000}, 'bass': {'sc': 0.35}, 'gtr': {'sc': 0.15}, 'metal': {'rev': [('big', 0.4)]},
        'brass_lo': {'rev': [('hall', 0.3)]}, 'lead': {'delay': (0.75, 0.35, 0.25), 'rev': [('hall', 0.3)]},
        'brass': {'rev': [('hall', 0.3)]}, 'stab': {'rev': [('hall', 0.3)]}, 'fx': {'rev': [('hall', 0.3)]},
    }, {'drone': -25, 'piano': -18, 'click': -26, 'pad': -26, 'kick': -15, 'snare': -17, 'hats': -28, 'bass': -17,
        'gtr': -18, 'metal': -25, 'brass_lo': -23, 'lead': -20, 'brass': -19, 'stab': -21, 'fx': -28},
        dict(drive=1.8, wow=0.0008))


# =====================================================================================================
def t18():
    """Countdown: 120 BPM, 120 bars = exactly 240 s. Final hit at 4:00."""
    BPM, BARS = 120, 120
    mx = Mix(240 + 4.5, BPM)
    s16 = mx.beat / 4
    CH = [(N('G1'), [N('Bb3'), N('D4'), N('G4')]), (N('Eb1'), [N('G3'), N('Bb3'), N('D4')]),
          (N('C1'), [N('Eb3'), N('G3'), N('C4')]), (N('D1'), [N('F#3'), N('A3'), N('D4')])]
    MA = [(0, 0, 8, 'D5'), (0, 8, 8, 'Bb4'), (1, 0, 8, 'G4'), (1, 8, 8, 'Bb4'), (2, 0, 8, 'C5'), (2, 8, 8, 'Eb5'), (3, 0, 16, 'D5')]
    MB = [(0, 0, 8, 'G5'), (0, 8, 8, 'F5'), (1, 0, 8, 'Eb5'), (1, 8, 8, 'D5'), (2, 0, 8, 'C5'), (2, 8, 8, 'Eb5'),
          (3, 0, 8, 'D5'), (3, 8, 8, 'F#5')]
    TOM = N('G1')
    mx.add('drone', 0, drone(N('G1'), 244, vol=0.45, grit=0.3))
    for b in range(BARS):
        stage = b // 30          # 0..3, one minute each
        root, voic = CH[b % 4]
        # the clock: 8ths, then 16ths in the last stage, faster still in the last 15 s
        step = 2 if stage < 3 else 1
        for st in range(0, 16, step):
            mx.add('tick', mx.step(b, st), hat(0.28 if st % 4 == 0 else 0.14, p=0.5 if st % 2 else -0.5))
        if b >= 113:
            for st in range(1, 16, 2):
                mx.add('tick', mx.step(b, st) + s16 / 2, hat(0.1, p=0.0))
        mx.add('piano', mx.bar(b), P(root + 24, mx.beat * 4, 0.42))
        if stage == 0:
            for st, m in ((6, voic[-1]), (12, voic[0])) if b % 2 == 0 else ((10, voic[1]),):
                mx.add('piano', mx.step(b, st), P(m + 12, (16 - st) * s16, 0.3))
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.25 + 0.04 * stage, cutoff=800 + 300 * stage,
                                     attack=0.5, release=1.2, voices=3))
        if b >= 15:
            for q in range(4) if stage == 0 else range(8):
                mx.add('bass', mx.bar(b, q * (1 if stage == 0 else 0.5)), sub(root + 12, mx.beat * (0.8 if stage == 0 else 0.4), 0.8))
        if stage >= 1:
            mx.add('tom', mx.step(b, 0), tom(TOM + 12, 0.9, decay=0.5))
            mx.add('tom', mx.step(b, 10), tom(TOM + 12, 0.6, decay=0.4))
            if b % 2 == 0:
                for take in (0, 1):
                    mx.add('gtr', mx.bar(b) + 0.01 * take, swell(root + 24, mx.beat * 7.5, 0.5, take, attack=mx.beat * 3))
            if b % 8 == 0:
                mx.add('metal', mx.bar(b), noise_sweep(mx.beat * 8, 0.3, 300, 3000, rising=True))
        if stage >= 2:
            for q in range(4):
                mx.add('kick', mx.bar(b, q), kick(0.85 if stage == 2 else 1.0, punch=0.8))
            mx.add('snare', mx.step(b, 8 if stage == 2 else 4), snare(0.9))
            if stage == 2:
                for st in (0, 3, 6, 10, 13):
                    for take in (0, 1):
                        mx.add('chug', mx.step(b, st) + 0.004 * take, guitar(root + 24, s16 * 0.8, 0.8, muted=True, take=take, drive=16))
            mx.add('brass_lo', mx.bar(b), brass(voic, mx.beat * 3.9, 0.45 + 0.1 * (stage - 2), attack=0.4))
        if stage == 3:
            mx.add('snare', mx.step(b, 12), snare(0.9))
            for st in range(16):
                mx.add('hats', mx.step(b, st), hat(0.4 if st % 2 == 0 else 0.22))
            for st, muted, ln in ((0, 0, 3), (3, 1, 1), (4, 1, 1), (6, 0, 2), (8, 1, 1), (9, 1, 1), (10, 0, 2), (12, 1, 1),
                                  (13, 1, 1), (14, 0, 2)):
                for take in (0, 1):
                    mx.add('chug', mx.step(b, st) + 0.004 * take,
                           guitar(root + 24, ln * s16 * 0.9, 0.75 if muted else 1.0, muted=bool(muted), take=take, drive=16))
            if b % 4 == 0:
                mx.add('stab', mx.bar(b), stab([m + 12 for m in voic], 0.85))
        if b >= 118:
            for st in range(16):
                mx.add('snare', mx.step(b, st), snare(0.3 + 0.025 * (st + 16 * (b - 118)), gated=False))
    mx.add('fx', mx.bar(112), riser(mx.beat * 32, 0.3))
    for s_ in (40, 44, 48, 52):
        phrase(mx, 'piano', MA, s_, pn(0.5))
    for s_ in (64, 68, 72, 76):
        phrase(mx, 'piano', MB, s_, pn(0.5))
    for s_ in (80, 84):
        phrase(mx, 'lead', MA, s_, br(0.55))
    for s_ in (96, 100, 104, 108):
        phrase(mx, 'lead', MA if s_ < 104 else MB, s_, br(0.65))
        phrase(mx, 'piano', MA if s_ < 104 else MB, s_, pn(0.4))
    # the hit at exactly 240.0 s
    T = 240.0
    mx.add('final', T, stab([N('G2'), N('D3'), N('G3'), N('Bb3')], 1.0, dur=1.5))
    mx.add('final', T, boom(1.0))
    mx.add('final', T, timpani(N('G2'), 1.0))
    for take in (0, 1):
        mx.add('final', T + 0.004 * take, guitar(N('G2'), 3.0, 0.8, take=take, drive=16))
    finish(mx, '18', {
        'drone': {'lp': 700}, 'tick': {'lp': 9000, 'rev': [('room', 0.2)]}, 'piano': {'lp': 4800, 'rev': [('big', 0.4)]},
        'pad': {'sc': 0.3, 'rev': [('big', 0.4)]}, 'bass': {'lp': 450, 'sc': 0.25}, 'tom': {'rev': [('big', 0.3)]},
        'gtr': {'rev': [('big', 0.4)]}, 'metal': {'rev': [('big', 0.4)]}, 'kick': {'rev': [('room', 0.1)]},
        'snare': {'rev': [('room', 0.15), ('hall', 0.08)]}, 'chug': {'sc': 0.15, 'rev': [('room', 0.1)]},
        'brass_lo': {'rev': [('hall', 0.3)]}, 'hats': {'lp': 10000}, 'stab': {'rev': [('hall', 0.3)]},
        'lead': {'rev': [('hall', 0.3)]}, 'fx': {'rev': [('hall', 0.3)]}, 'final': {'rev': [('hall', 0.3)]},
    }, {'final': -11, 'drone': -25, 'tick': -30, 'piano': -18, 'pad': -26, 'bass': -19, 'tom': -18, 'gtr': -23, 'metal': -26,
        'kick': -16, 'snare': -18, 'chug': -19, 'brass_lo': -23, 'hats': -29, 'stab': -20, 'lead': -19, 'fx': -28},
        dict(drive=1.6, wow=0.0007), fade=2.0)


# =====================================================================================================
def stinger(name):
    mx = Mix({'vic': 14.5, 'def': 13.5, 'start': 10.5}[name], 90)
    if name == 'vic':
        # timpani roll, then bVI - bVII - I to a power chord: heroic, not cheerful
        for k in range(24):
            mx.add('timp', k * 0.0625, timpani(N('D2'), 0.15 + 0.03 * k))
        for t0, ch in ((1.5, ['Bb2', 'F3', 'Bb3', 'D4']), (2.1, ['C3', 'G3', 'C4', 'E4'])):
            mx.add('brass', t0, brass([N(x) for x in ch], 0.55, 0.8, attack=0.05, bright=3000))
            mx.add('kick', t0, kick(0.8))
        mx.add('brass', 2.7, brass([N('D3'), N('A3'), N('D4'), N('A4')], 4.5, 0.85, attack=0.08, bright=3000))
        mx.add('stab', 2.7, stab([N('D3'), N('A3'), N('D4')], 1.0, dur=1.0))
        mx.add('kick', 2.7, boom(1.0))
        mx.add('timp', 2.7, timpani(N('D2'), 1.0))
        for take in (0, 1):
            mx.add('gtr', 2.7 + 0.004 * take, guitar(N('D2'), 4.0, 0.8, take=take, drive=12))
        for i, (t0, m) in enumerate(((4.2, 'D5'), (4.9, 'A4'), (5.6, 'E5'), (6.6, 'F5'), (7.6, 'D5'))):
            mx.add('piano', t0, P(N(m), 6.0, 0.5))
        mx.add('pad', 2.7, pad([N('D3'), N('A3'), N('E4')], 7.0, vol=0.3, cutoff=1200, attack=1.0, release=2.0, voices=3))
        targets = {'timp': -16, 'brass': -16, 'stab': -19, 'kick': -17, 'gtr': -20, 'piano': -18, 'pad': -25}
    elif name == 'def':
        mx.add('kick', 0.0, boom(0.9))
        mx.add('brass', 0.0, brass([N('Bb1'), N('F2'), N('D3')], 3.0, 0.6, attack=0.6))
        for i, m in enumerate(('A4', 'G4', 'F4', 'E4')):
            mx.add('piano', 0.6 + i * 0.95, P(N(m), 1.2, 0.5))
        mx.add('brass', 3.6, brass([N('A1'), N('E2'), N('C#3')], 2.5, 0.55, attack=0.5))
        mx.add('piano', 4.6, P(N('D4'), 6.0, 0.5))
        for m in ('D2', 'A2', 'F3'):
            mx.add('piano', 6.4, P(N(m), 6.0, 0.45))
        mx.add('pad', 6.4, pad([N('D3'), N('F3'), N('A3')], 5.0, vol=0.3, cutoff=700, attack=1.0, release=2.5, voices=3))
        for t0 in (7.2, 8.6):
            mx.add('kick', t0, soft_kick(0.55))
            mx.add('kick', t0 + 0.3, soft_kick(0.38))
        mx.add('drone', 0, drone(N('D2'), 13, vol=0.4, grit=0.2))
        targets = {'kick': -19, 'brass': -19, 'piano': -17, 'pad': -26, 'drone': -25}
    else:
        bt = 0.5
        for k in range(8):
            mx.add('tick', k * bt, hat(0.3 if k % 2 == 0 else 0.18, p=0.4 if k % 2 else -0.4))
        mx.add('fx', 0, riser(4.0, 0.3))
        for k in range(16):
            mx.add('timp', 2.0 + k * 0.125, tom(N('D2'), 0.2 + 0.04 * k, decay=0.3))
        T = 4.0
        mx.add('stab', T, stab([N('D3'), N('A3'), N('F4')], 1.0, dur=0.9))
        mx.add('kick', T, boom(1.0))
        mx.add('kick', T, kick(1.0))
        for take in (0, 1):
            mx.add('gtr', T + 0.004 * take, guitar(N('D2'), 2.5, 0.9, take=take, drive=14))
        for t0, m in ((4.6, 'D4'), (5.1, 'A4'), (5.6, 'E5')):
            mx.add('piano', t0, P(N(m), 5.0, 0.5))
        targets = {'tick': -26, 'fx': -26, 'timp': -18, 'stab': -18, 'kick': -16, 'gtr': -20, 'piano': -18}
    procs = {k: {'rev': [('hall', 0.35)]} for k in targets}
    procs.get('piano', {})['lp'] = 5000
    if 'drone' in procs:
        procs['drone'] = {'lp': 600}
    finish(mx, name, procs, targets, dict(drive=1.4, wow=0.0007), fade=2.5)


if __name__ == '__main__':
    a = sys.argv[1]
    if a in ('vic', 'def', 'start'):
        stinger(a)
    else:
        {'13': t13, '14': t14, '15': t15, '16': t16, '17': t17, '18': t18}[a]()
