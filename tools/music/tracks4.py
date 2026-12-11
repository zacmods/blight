"""Batch 4: filling the Hearth, Blight and night pools. Usage: python3 tracks4.py <19-25>
19 Watchfire    Hearth, mid       minor-key rock: clean guitar picking, distorted chorus, singing lead guitar
20 Plowshare    Hearth, groove    boom-bap with an anvil in the snare, chopped brass stabs, electric piano
21 Gatehouse    Hearth, heavy     slow war march: deep drums, timpani, wordless choir, brass, guitar
22 Rot Engine   Blight, loud      industrial machine loop, growling 16th bass, half-time drums, tritone stabs
23 Creeping     Blight, groove    dark trip-hop: out-of-tune chopped piano, sculk-click hats, growling sub
24 Deep Dark    Blight / night    heartbeat, low choir, scrapes; swells into a heavy half-time section
25 Lamplight    Hearth / night    fingerpicked guitar, felt piano, brushes, soft choir
No bells or chimes; all melodies original.
"""
import sys
import numpy as np
from synth import *
from tracks import finish, P
from tracks3 import sections, phrase, pn, br

N = note


def arp8(mx, bus, b, notes, vel=0.45, bright=0.4, p=0.3, start=0, every=2):
    s16 = mx.beat / 4
    pat = [0, 1, 2, 1, 3, 2, 1, 2]
    for k, st in enumerate(range(start, 16, every)):
        m = notes[pat[k % 8] % len(notes)]
        mx.add(bus, mx.step(b, st), pluck(m, s16 * every * 1.8, vel * (1.1 if st % 8 == 0 else 1), bright=bright,
                                          damp=0.997, p=p), jitter=0.006)


# =====================================================================================================
def t19():
    BPM, BARS = 100, 72
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 24, 'A'), (24, 32, 'B'), (32, 40, 'brk'), (40, 56, 'A2'), (56, 64, 'B2'), (64, 72, 'out')])
    CHA = [(N('G1'), [N('Bb3'), N('D4'), N('A4')]), (N('Eb2'), [N('G3'), N('Bb3'), N('D4')]),
           (N('Bb1'), [N('D4'), N('F4'), N('C5')]), (N('A1'), [N('A3'), N('C4'), N('F4')])]
    CHB = [(N('C2'), [N('Eb3'), N('G3'), N('C4')]), (N('Eb2'), [N('G3'), N('Bb3'), N('D4')]),
           (N('G1'), [N('Bb3'), N('D4'), N('G4')]), (N('D2'), [N('F#3'), N('A3'), N('D4')])]
    MA = [(0, 0, 6, 'D5'), (0, 6, 2, 'C5'), (0, 8, 8, 'Bb4'), (1, 0, 8, 'G4'), (1, 8, 4, 'Bb4'), (1, 12, 4, 'C5'),
          (2, 0, 8, 'D5'), (2, 8, 8, 'F5'), (3, 0, 12, 'C5'), (3, 12, 4, 'A4'),
          (4, 0, 6, 'D5'), (4, 6, 2, 'Eb5'), (4, 8, 8, 'F5'), (5, 0, 8, 'G5'), (5, 8, 8, 'D5'),
          (6, 0, 6, 'F5'), (6, 6, 2, 'Eb5'), (6, 8, 8, 'D5'), (7, 0, 16, 'C5')]
    MB = [(0, 0, 8, 'Eb5'), (0, 8, 8, 'G5'), (1, 0, 8, 'F5'), (1, 8, 8, 'Eb5'), (2, 0, 8, 'D5'), (2, 8, 8, 'Bb4'), (3, 0, 16, 'A4')]
    for b in range(BARS):
        sec = S(b)
        bsec = sec in ('B', 'B2')
        root, voic = (CHB if bsec else CHA)[b % 4] if b < 71 else CHA[0]
        notes = [root + 24] + voic
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1200, attack=0.6, release=1.2, voices=3))
        if b == 71:
            for i, m in enumerate(notes):
                mx.add('clean', mx.bar(b) + i * 0.07, pluck(m, 5.0, 0.5, bright=0.4, damp=0.998, p=0.3))
            mx.add('piano', mx.bar(b), P(N('G4'), 5.0, 0.45))
        elif sec in ('intro', 'A', 'brk', 'A2', 'out'):
            arp8(mx, 'clean', b, notes)
        if sec in ('A', 'A2') or bsec:
            for st in (0, 6, 8) + ((10,) if b % 2 else ()):
                mx.add('kick', mx.step(b, st), kick(1.0 if st in (0, 8) else 0.8, punch=0.8))
            for st in (4, 12):
                mx.add('snare', mx.step(b, st), snare(0.9, gated=False))
            for st in range(0, 16, 2):
                mx.add('hats', mx.step(b, st), hat(0.4 if st % 4 == 0 else 0.25))
            if bsec:
                mx.add('hats', mx.bar(b), hat(0.6, open_=True))
            if b % 8 == 7:
                for st in (12, 13, 14, 15):
                    mx.add('snare', mx.step(b, st), tom(N('A3') - 3 * (st - 12), 0.6))
            for st in range(0, 16, 2):
                mx.add('bass', mx.step(b, st), bass(root + 12, s16 * 1.7, 0.85, bright=0.6))
        if bsec:
            for st in range(0, 16, 2):
                for take in (0, 1):
                    mx.add('gtr', mx.step(b, st) + 0.004 * take, guitar(root + 12, s16 * 1.8, 0.9 if st % 4 == 0 else 0.75,
                                                                        take=take, drive=14))
            mx.add('brass', mx.bar(b), brass(voic, mx.beat * 3.9, 0.4, attack=0.5))
        if sec == 'brk':
            mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.3, 'ah', attack=0.8, release=1.0))
        if b in (7, 23, 39, 55):
            mx.add('fx', mx.bar(b), riser(mx.beat * 4, 0.25))
    lg = lambda m, d: lead_gtr(m, d * 0.95, 0.6)
    for s_ in (16,):
        phrase(mx, 'piano', MA, s_, pn(0.55))
    for s_ in (24, 28):
        phrase(mx, 'lead', MB, s_, lg)
    phrase(mx, 'piano', MA, 32, pn(0.5))
    phrase(mx, 'piano', MA, 40, pn(0.5))
    phrase(mx, 'lead', MA, 48, lg)
    phrase(mx, 'piano', MA, 48, pn(0.35))
    for s_ in (56, 60):
        phrase(mx, 'lead', MB, s_, lg, transpose=12 if s_ == 60 else 0)
    phrase(mx, 'piano', MA[:10], 64, pn(0.45))
    finish(mx, '19', {
        'pad': {'sc': 0.3, 'rev': [('hall', 0.3)]}, 'clean': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]},
        'kick': {'rev': [('room', 0.12)]}, 'snare': {'rev': [('room', 0.2), ('hall', 0.1)]}, 'hats': {'lp': 10000},
        'bass': {'lp': 1800, 'sc': 0.25}, 'gtr': {'sc': 0.15}, 'brass': {'rev': [('hall', 0.3)]},
        'choir': {'rev': [('big', 0.4)]}, 'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]},
        'piano': {'lp': 5000, 'rev': [('hall', 0.35)]}, 'fx': {'rev': [('hall', 0.3)]},
    }, {'pad': -26, 'clean': -21, 'kick': -16, 'snare': -18, 'hats': -29, 'bass': -19, 'gtr': -19, 'brass': -25,
        'choir': -24, 'lead': -18, 'piano': -18, 'fx': -28}, dict(drive=1.6, wow=0.0008))


# =====================================================================================================
def t20():
    BPM, BARS = 90, 60
    mx = Mix(BARS * 4 * 60 / BPM + 5, BPM)
    s16 = mx.beat / 4
    SW = 0.035
    S = sections([(0, 4, 'intro'), (4, 20, 'A'), (20, 28, 'B'), (28, 32, 'brk'), (32, 48, 'A2'), (48, 56, 'B2'), (56, 60, 'out')])
    CHA = [(N('F1'), [N('Ab3'), N('C4'), N('Eb4'), N('G4')]), (N('Db2'), [N('F3'), N('Ab3'), N('C4')]),
           (N('Bb1'), [N('Db3'), N('F3'), N('Ab3'), N('C4')]), (N('C2'), [N('E3'), N('Bb3'), N('Db4')])]
    CHB = [(N('Bb1'), [N('Db3'), N('F3'), N('Ab3'), N('C4')]), (N('Eb2'), [N('G3'), N('Db4'), N('F4')]),
           (N('Ab1'), [N('C4'), N('Eb4'), N('G4')]), (N('C2'), [N('E3'), N('Bb3'), N('Db4')])]
    MA = [(0, 0, 4, 'C5'), (0, 4, 4, 'Eb5'), (0, 8, 8, 'F5'), (1, 0, 8, 'G5'), (1, 8, 8, 'Eb5'),
          (2, 0, 8, 'F5'), (2, 8, 8, 'C5'), (3, 0, 16, 'Ab4'), (4, 0, 4, 'Bb4'), (4, 4, 4, 'Db5'), (4, 8, 8, 'F5'),
          (5, 0, 8, 'Ab5'), (5, 8, 8, 'F5'), (6, 0, 8, 'E5'), (6, 8, 8, 'G5'), (7, 0, 16, 'Db5')]
    MB = [(0, 0, 8, 'F5'), (0, 8, 8, 'Db5'), (1, 0, 16, 'C5'), (2, 0, 8, 'Db5'), (2, 8, 8, 'Eb5'), (3, 0, 16, 'G4'),
          (4, 0, 8, 'Eb5'), (4, 8, 8, 'C5'), (5, 0, 16, 'G5'), (6, 0, 8, 'E5'), (6, 8, 8, 'Db5'), (7, 0, 16, 'C5')]

    def t(b, st):
        return mx.step(b, st) + (SW if st % 2 else 0)

    for b in range(BARS):
        sec = S(b)
        bsec = sec in ('B', 'B2')
        root, voic = (CHB if bsec else CHA)[(b // 2) % 4] if b < 59 else CHA[0]
        beat_on = sec in ('A', 'B', 'A2', 'B2')
        for st, ln, v in ((0, 10, 0.45), (10, 6, 0.32)) if b < 59 else ((0, 16, 0.45),):
            for i, m in enumerate(voic):
                mx.add('ep', t(b, st) + i * 0.012, epiano(m, v, ln * s16, p=-0.3 + 0.15 * i))
        if sec in ('A', 'A2', 'brk'):
            for st in (0, 10) if b % 2 == 0 else (6, 14):
                ch = brass([m + 12 for m in voic[:3]], mx.beat * 0.35, 0.8, attack=0.02, bright=3500)
                mx.add('chopf' if sec == 'brk' else 'chop', t(b, st), crush(ch, 3, 8))
        if bsec:
            mx.add('brass_lo', mx.bar(b), brass(voic, mx.beat * 3.9, 0.4, attack=0.6))
        if beat_on:
            for st, v in ((0, 1.0), (7, 0.55), (10, 0.9)) + (((14, 0.6),) if b % 2 else ()):
                mx.add('kick', t(b, st), kick(v, punch=0.7))
            for st in (4, 12):
                mx.add('snare', t(b, st), snare(0.85, gated=False))
                mx.add('metal', t(b, st), anvil(N('E4'), 0.5, p=0.1))
            for st in range(0, 16, 2):
                mx.add('hats', t(b, st), hat(0.38 if st % 4 == 0 else 0.22, p=0.25))
            mx.add('hats', t(b, 15), hat(0.15, p=0.25))
            for st, ln in ((0, 6), (7, 3), (10, 6)):
                mx.add('bass', t(b, st), sub(root + 12, ln * s16 * 0.9, 0.85))
            if b % 4 == 3:
                for st in (13, 14, 15):
                    for take in (0, 1):
                        mx.add('gtr', t(b, st) + 0.004 * take, guitar(root + 12, s16 * 0.8, 0.8, muted=True, take=take, drive=16))
        elif sec in ('brk', 'out'):
            mx.add('bass', mx.bar(b), sub(root + 12, mx.beat * 3.8, 0.6))
    mx.add('vinyl', 0, fire(BARS * mx.beat * 4 + 5, vol=0.5, rate=12, seed=91))
    phrase(mx, 'piano', MA, 12, pn(0.55), swing=SW)
    phrase(mx, 'piano', MB, 20, pn(0.55), swing=SW)
    phrase(mx, 'piano', MA, 32, pn(0.5), swing=SW)
    phrase(mx, 'piano', MA, 40, pn(0.45), swing=SW)
    phrase(mx, 'brass', MA, 40, lambda m, d: brass([m - 12], d * 0.95, 0.5), swing=SW)
    phrase(mx, 'piano', MB, 48, pn(0.5), swing=SW)
    phrase(mx, 'brass', MB, 48, lambda m, d: brass([m - 12], d * 0.95, 0.5), swing=SW)
    finish(mx, '20', {
        'ep': {'rev': [('hall', 0.25)]}, 'chop': {'lp': 4000, 'hp': 150, 'rev': [('room', 0.15)]},
        'chopf': {'lp': 1200, 'hp': 150, 'rev': [('hall', 0.3)]}, 'brass_lo': {'rev': [('hall', 0.3)]},
        'kick': {'lp': 6000}, 'snare': {'lp': 4500, 'clip': 0.3, 'rev': [('room', 0.25)]},
        'metal': {'lp': 6000, 'rev': [('room', 0.3)]}, 'hats': {'lp': 9000}, 'bass': {'lp': 450, 'sc': 0.2},
        'gtr': {'rev': [('room', 0.1)]}, 'vinyl': {'lp': 5000}, 'piano': {'lp': 5000, 'rev': [('hall', 0.35)]},
        'brass': {'rev': [('hall', 0.3)]},
    }, {'ep': -22, 'chop': -21, 'chopf': -24, 'brass_lo': -25, 'kick': -16, 'snare': -18, 'metal': -27, 'hats': -29,
        'bass': -18, 'gtr': -23, 'vinyl': -38, 'piano': -18, 'brass': -22}, dict(drive=1.7, wow=0.0015, hiss_db=-54))


# =====================================================================================================
def t21():
    BPM, BARS = 72, 48
    mx = Mix(BARS * 4 * 60 / BPM + 7, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 16, 'A'), (16, 24, 'A1'), (24, 32, 'B'), (32, 36, 'brk'), (36, 44, 'A2'), (44, 48, 'out')])
    CHA = [(N('C2'), [N('Eb3'), N('G3'), N('C4')]), (N('Ab1'), [N('Eb3'), N('Ab3'), N('C4')]),
           (N('F1'), [N('F3'), N('Ab3'), N('C4')]), (N('G1'), [N('D3'), N('G3'), N('B3')])]
    CHB = [(N('Ab1'), [N('Eb3'), N('Ab3'), N('C4')]), (N('Bb1'), [N('D3'), N('F3'), N('Bb3')]),
           (N('G1'), [N('Eb3'), N('G3'), N('Bb3')]), (N('G1'), [N('D3'), N('F3'), N('B3')])]
    MA = [(0, 0, 8, 'G4'), (0, 8, 8, 'C5'), (1, 0, 8, 'Eb5'), (1, 8, 8, 'C5'), (2, 0, 8, 'F5'), (2, 8, 8, 'Ab4'), (3, 0, 16, 'G4'),
          (4, 0, 8, 'Eb5'), (4, 8, 8, 'D5'), (5, 0, 8, 'C5'), (5, 8, 8, 'Eb5'), (6, 0, 8, 'F5'), (6, 8, 8, 'Ab5'), (7, 0, 16, 'G5')]
    MB = [(0, 0, 8, 'C5'), (0, 8, 8, 'Eb5'), (1, 0, 8, 'D5'), (1, 8, 8, 'F5'), (2, 0, 8, 'Eb5'), (2, 8, 8, 'G5'), (3, 0, 16, 'D5')]
    MARCH = [(0, 0.5), (3, 0.25), (4, 0.4), (6, 0.25), (7, 0.2), (8, 0.5), (11, 0.25), (12, 0.4), (14, 0.3), (15, 0.25)]
    for b in range(BARS):
        sec = S(b)
        root, voic = (CHB if sec == 'B' else CHA)[b % 4] if b < 47 else CHA[0]
        heavy = sec in ('A1', 'B', 'A2')
        mx.add('piano', mx.bar(b), P(root + 12, mx.beat * 4, 0.42))
        mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.3 if sec in ('intro', 'A', 'brk', 'out') else 0.38,
                                         'oh' if sec in ('intro', 'brk') else 'ah', attack=0.7, release=1.2))
        if sec in ('intro', 'brk', 'out'):
            mx.add('drum', mx.bar(b), tom(N('C1') + 2, 0.7, decay=0.9))
        if sec in ('A',) or heavy:
            mx.add('timp', mx.step(b, 0), timpani(root + 12, 0.9))
            mx.add('timp', mx.step(b, 8), timpani(root + 12, 0.65))
            for st, v in MARCH:
                mx.add('snare', mx.step(b, st), soft_snare(v * (1.4 if heavy else 1.0), p=-0.2))
            mx.add('brass_lo', mx.bar(b), brass([root + 12, root + 19], mx.beat * 3.9, 0.5 + 0.2 * heavy, attack=0.5))
        if heavy:
            for st, m, v in ((0, N('C1') + 2, 1.0), (6, N('C1') + 2, 0.6), (8, N('C1') + 7, 0.85), (12, N('C1') + 14, 0.55)):
                mx.add('drum', mx.step(b, st), tom(m, v, decay=0.6))
            mx.add('drum', mx.bar(b), boom(0.6))
            for take in (0, 1):
                mx.add('gtr', mx.bar(b) + 0.006 * take, swell(root + 12, mx.beat * 3.9, 0.55, take, attack=mx.beat * 1.2))
            if b % 4 == 3:
                for k in range(16):
                    mx.add('timp', mx.step(b, 8) + k * s16 / 2, timpani(root + 12, 0.2 + 0.03 * k))
    phrase(mx, 'piano', MA, 4, pn(0.5))
    phrase(mx, 'piano', MA, 16, pn(0.45))
    phrase(mx, 'lead', MA, 16, br(0.55, attack=0.15))
    for s_ in (24, 28):
        phrase(mx, 'lead', MB, s_, br(0.65, attack=0.12))
    phrase(mx, 'piano', MA[:7], 32, pn(0.45))
    phrase(mx, 'lead', MA, 36, br(0.7, attack=0.1))
    phrase(mx, 'piano', MA, 36, pn(0.4), transpose=12)
    for k in range(24):
        mx.add('timp', mx.bar(46, 2) + k * s16 / 2, timpani(N('C2'), 0.15 + 0.03 * k))
    mx.add('timp', mx.bar(47), timpani(N('C2'), 1.0))
    mx.add('drum', mx.bar(47), boom(1.0))
    finish(mx, '21', {
        'piano': {'lp': 4800, 'rev': [('big', 0.4)]}, 'choir': {'rev': [('big', 0.45)]},
        'drum': {'lp': 2500, 'rev': [('big', 0.35)]}, 'timp': {'rev': [('big', 0.35)]},
        'snare': {'rev': [('hall', 0.3)]}, 'brass_lo': {'rev': [('big', 0.35)]}, 'gtr': {'rev': [('big', 0.4)]},
        'lead': {'rev': [('big', 0.35)]},
    }, {'piano': -18, 'choir': -22, 'drum': -17, 'timp': -18, 'snare': -24, 'brass_lo': -22, 'gtr': -22, 'lead': -18},
        dict(drive=1.4, wow=0.0008))


# =====================================================================================================
def t22():
    BPM, BARS = 112, 76
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 16, 'build'), (16, 32, 'A'), (32, 40, 'B'), (40, 48, 'brk'), (48, 68, 'A2'), (68, 76, 'out')])
    CHA = [(N('C#1'), [N('E3'), N('G#3'), N('C#4')]), (N('D1'), [N('F#3'), N('A3'), N('D4')]),
           (N('C#1'), [N('E3'), N('G#3'), N('C#4')]), (N('B0'), [N('F#3'), N('B3'), N('E4')])]
    CHB = [(N('A0'), [N('E3'), N('A3'), N('C#4')]), (N('G#0'), [N('F#3'), N('C4'), N('D#4')]),
           (N('F#1'), [N('F#3'), N('A3'), N('C#4')]), (N('G#0'), [N('G#3'), N('C4'), N('D#4')])]
    MA = [(0, 0, 8, 'G#4'), (0, 8, 4, 'A4'), (0, 12, 4, 'G#4'), (1, 0, 8, 'F#4'), (1, 8, 8, 'E4'),
          (2, 0, 6, 'D4'), (2, 6, 2, 'E4'), (2, 8, 8, 'G#4'), (3, 0, 16, 'C#4')]
    MB = [(0, 0, 8, 'E5'), (0, 8, 8, 'C#5'), (1, 0, 8, 'D#5'), (1, 8, 8, 'C5'), (2, 0, 8, 'C#5'), (2, 8, 8, 'A4'), (3, 0, 16, 'G#4')]
    BASS = [0, 0, 0, 1, 0, 0, 12, 0, 0, 0, 1, 0, 6, 0, 12, 0]
    mx.add('drone', 0, drone(N('C#2'), BARS * mx.beat * 4 + 6, vol=0.4, grit=0.5))
    for b in range(BARS):
        sec = S(b)
        bsec = sec == 'B'
        root, voic = (CHB if bsec else CHA)[b % 4] if b < 75 else CHA[0]
        # the machine: a metal loop that runs under almost everything
        if sec != 'B':
            for st, m, v in ((0, 'C#4', 0.7), (3, 'G4', 0.4), (6, 'C#4', 0.5), (10, 'D4', 0.45), (13, 'G4', 0.35)):
                mx.add('machine', mx.step(b, st), anvil(N(m), v, p=0.5 if st % 2 else -0.5))
            for st in (2, 9, 14):
                mx.add('machine', mx.step(b, st), sculk_click(0.4, p=0.3))
        if sec in ('intro', 'brk', 'out'):
            mx.add('piano', mx.bar(b), P(root + 24 - 0.1, mx.beat * 4, 0.45))
            for st, m in ((6, voic[-1]), (10, voic[0])):
                mx.add('piano', mx.step(b, st), P(m + 12 - 0.1, (16 - st) * s16, 0.32))
            if sec == 'brk' or (sec == 'out' and b < 74):
                mx.add('kick', mx.bar(b), soft_kick(0.6))
                mx.add('kick', mx.bar(b, 0.4), soft_kick(0.42))
        if sec == 'build':
            mx.add('kick', mx.bar(b), kick(0.8))
            for st in range(0, 16, 2):
                mx.add('bass', mx.step(b, st), reese(root + 12 + BASS[st], s16 * 1.7, 0.75, cutoff=450 + 40 * (b - 8)))
            if b >= 14:
                mx.add('fx', mx.bar(b), riser(mx.beat * 4, 0.25))
        if sec in ('A', 'A2'):
            for st in (0, 6, 10) + ((14,) if b % 2 else ()):
                mx.add('kick', mx.step(b, st), kick(1.0 if st == 0 else 0.85))
            mx.add('snare', mx.step(b, 8), snare(1.0))
            for st in range(16):
                mx.add('hats', mx.step(b, st), hat(0.4 if st % 4 == 0 else 0.2))
            for st in range(16):
                mx.add('bass', mx.step(b, st), reese(root + 12 + BASS[st], s16 * 0.85, 0.85, cutoff=900))
            for st, iv in ((0, 0), (10, 6)):
                for take in (0, 1):
                    mx.add('gtr', mx.step(b, st) + 0.004 * take, guitar(root + 24 + iv, s16 * 3, 1.0, take=take, drive=18))
            if b % 8 == 0:
                mx.add('metal', mx.bar(b), noise_sweep(mx.beat * 8, 0.3, 300, 3000, rising=(b % 16 == 0)))
            if b % 4 == 0:
                mx.add('stab', mx.bar(b), stab([root + 24, root + 31, root + 36], 0.85, cutoff=3000))
        if bsec:
            mx.add('kick', mx.bar(b), kick(1.0))
            mx.add('kick', mx.step(b, 10), kick(0.8))
            mx.add('snare', mx.step(b, 8), snare(1.0))
            mx.add('bass', mx.bar(b), reese(root + 12, mx.beat * 3.9, 0.85, cutoff=600))
            for take in (0, 1):
                mx.add('gtr', mx.bar(b) + 0.004 * take, guitar(root + 24, mx.beat * 3.8, 0.85, take=take, drive=18))
            mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.35, 'oo', attack=0.6, release=1.0))
            mx.add('brass', mx.bar(b), brass([root + 12, root + 19], mx.beat * 3.9, 0.45, attack=0.5))
    for s_ in (24, 28):
        phrase(mx, 'piano', MA, s_, lambda m, d: P(m - 0.1, d + 0.1, 0.5))
    for s_ in (32, 36):
        phrase(mx, 'piano', MB, s_, lambda m, d: P(m - 0.1, d + 0.1, 0.55))
    phrase(mx, 'piano', MA, 44, lambda m, d: P(m - 0.12, d + 0.1, 0.5), transpose=12)
    for s_ in (52, 56, 60, 64):
        phrase(mx, 'lead', MA if s_ < 60 else MB, s_, lambda m, d: lead_gtr(m, d * 0.95, 0.6, p=-0.1),
               transpose=12 if s_ < 60 else 0)
    finish(mx, '22', {
        'drone': {'lp': 700}, 'machine': {'lp': 7000, 'rev': [('room', 0.2), ('big', 0.15)]},
        'piano': {'lp': 4200, 'rev': [('big', 0.45)]}, 'kick': {'rev': [('room', 0.1)]}, 'snare': {'rev': [('room', 0.15)]},
        'hats': {'lp': 10000}, 'bass': {'sc': 0.35}, 'gtr': {'sc': 0.15}, 'metal': {'rev': [('big', 0.4)]},
        'stab': {'rev': [('hall', 0.3)]}, 'choir': {'rev': [('big', 0.45)]}, 'brass': {'rev': [('hall', 0.3)]},
        'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]}, 'fx': {'rev': [('hall', 0.3)]},
    }, {'drone': -25, 'machine': -23, 'piano': -18, 'kick': -15, 'snare': -17, 'hats': -29, 'bass': -17, 'gtr': -18,
        'metal': -26, 'stab': -22, 'choir': -23, 'brass': -24, 'lead': -18, 'fx': -28}, dict(drive=1.9, wow=0.0006))


# =====================================================================================================
def t23():
    BPM, BARS = 78, 52
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    SW = 0.04
    S = sections([(0, 4, 'intro'), (4, 20, 'A'), (20, 28, 'B'), (28, 32, 'brk'), (32, 48, 'A2'), (48, 52, 'out')])
    CHA = [(N('F#1'), [N('A3'), N('C#4'), N('E4'), N('G#4')]), (N('D1'), [N('F#3'), N('A3'), N('C#4')]),
           (N('B0'), [N('D3'), N('F#3'), N('A3'), N('C#4')]), (N('C#1'), [N('F3'), N('B3'), N('D4')])]
    CHB = [(N('G1'), [N('B3'), N('D4'), N('F#4')]), (N('F#1'), [N('A3'), N('C#4'), N('F#4')]),
           (N('E1'), [N('G3'), N('B3'), N('D4'), N('F#4')]), (N('C#1'), [N('F3'), N('B3'), N('D4')])]
    MA = [(0, 0, 4, 'C#5'), (0, 4, 4, 'E5'), (0, 8, 8, 'F#5'), (1, 0, 8, 'E5'), (1, 8, 8, 'C#5'),
          (2, 0, 8, 'D5'), (2, 8, 8, 'A4'), (3, 0, 16, 'F#4'), (4, 0, 4, 'B4'), (4, 4, 4, 'D5'), (4, 8, 8, 'F#5'),
          (5, 0, 8, 'E5'), (5, 8, 8, 'C#5'), (6, 0, 8, 'D5'), (6, 8, 8, 'B4'), (7, 0, 16, 'F4')]
    MB = [(0, 0, 8, 'B4'), (0, 8, 8, 'D5'), (1, 0, 16, 'C#5'), (2, 0, 8, 'G4'), (2, 8, 8, 'B4'), (3, 0, 16, 'A4'),
          (4, 0, 8, 'D5'), (4, 8, 8, 'F#5'), (5, 0, 16, 'E5'), (6, 0, 8, 'D5'), (6, 8, 8, 'B4'), (7, 0, 16, 'C#5')]

    def t(b, st):
        return mx.step(b, st) + (SW if st % 2 else 0)

    mx.add('drone', 0, drone(N('F#1'), BARS * mx.beat * 4 + 6, vol=0.4, grit=0.3))
    for b in range(BARS):
        sec = S(b)
        bsec = sec == 'B'
        root, voic = (CHB if bsec else CHA)[(b // 2) % 4] if b < 51 else CHA[0]
        beat_on = sec in ('A', 'B', 'A2')
        if sec in ('intro', 'A', 'brk', 'A2', 'out'):
            bus = 'chopf' if sec == 'brk' else 'chop'
            hits = ((0, 6, 0.55), (6, 4, 0.4), (10, 6, 0.45)) if b % 2 == 0 else ((0, 8, 0.5), (11, 5, 0.4))
            if b == 51:
                hits = ((0, 16, 0.5),)
            for st, ln, v in hits:
                ch = sum(piano(m - 0.12, vel=v, dur=ln * s16 * 0.95) for m in voic)
                mx.add(bus, t(b, st), crush(ch, 3, 9))
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=800, attack=0.8, release=1.5, spread=0.03, voices=3))
        if beat_on:
            for st, v in ((0, 1.0), (7, 0.55), (10, 0.9)):
                mx.add('kick', t(b, st), kick(v, punch=0.6))
            for st in (4, 12):
                mx.add('snare', t(b, st), snare(0.7, gated=False))
                mx.add('snare', t(b, st), sculk_click(0.6))
            for st in range(0, 16, 2):
                mx.add('click', t(b, st), sculk_click(0.35 if st % 4 == 0 else 0.22, p=0.4 if st % 4 else -0.3))
            for st, ln in ((0, 6), (7, 3), (10, 6)):
                mx.add('bass', t(b, st), reese(root + 12, ln * s16 * 0.9, 0.8, cutoff=350))
        if bsec:
            if b % 2 == 0:
                for take in (0, 1):
                    mx.add('gtr', mx.bar(b) + 0.01 * take, swell(root + 24, mx.beat * 7.5, 0.55, take, attack=mx.beat * 2))
        if sec == 'brk':
            mx.add('choir', mx.bar(b), choir(voic[:3], mx.beat * 4, 0.3, 'oo', attack=0.8, release=1.2))
    for s_ in (12,):
        phrase(mx, 'piano', MA, s_, lambda m, d: P(m - 0.1, d + 0.1, 0.55), swing=SW)
    phrase(mx, 'piano', MB, 20, lambda m, d: P(m - 0.1, d + 0.1, 0.55), swing=SW)
    phrase(mx, 'piano', MA, 32, lambda m, d: P(m - 0.1, d + 0.1, 0.5), swing=SW)
    phrase(mx, 'lead', MA, 40, lambda m, d: lead(m, d * 0.95, 0.45, p=-0.1, vib=0.1), swing=SW, transpose=-12)
    phrase(mx, 'piano', MA, 40, lambda m, d: P(m - 0.1, d + 0.1, 0.45), swing=SW)
    finish(mx, '23', {
        'drone': {'lp': 700}, 'chop': {'lp': 3800, 'hp': 120, 'rev': [('room', 0.15), ('big', 0.1)]},
        'chopf': {'lp': 1200, 'hp': 120, 'rev': [('big', 0.3)]}, 'pad': {'rev': [('big', 0.4)]},
        'kick': {'lp': 5000, 'rev': [('room', 0.12)]}, 'snare': {'lp': 5000, 'clip': 0.35, 'rev': [('room', 0.2), ('big', 0.1)]},
        'click': {'rev': [('big', 0.3)]}, 'bass': {'sc': 0.2}, 'gtr': {'rev': [('big', 0.45)]},
        'choir': {'rev': [('big', 0.45)]}, 'piano': {'lp': 4200, 'rev': [('big', 0.45)]},
        'lead': {'delay': (0.75, 0.35, 0.25), 'rev': [('big', 0.3)]},
    }, {'drone': -25, 'chop': -20, 'chopf': -23, 'pad': -27, 'kick': -16, 'snare': -19, 'click': -26, 'bass': -18,
        'gtr': -23, 'choir': -24, 'piano': -18, 'lead': -21}, dict(drive=1.6, wow=0.0016, hiss_db=-56))


# =====================================================================================================
def t24():
    BPM, BARS = 68, 44
    mx = Mix(BARS * 4 * 60 / BPM + 8, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'calm'), (8, 16, 'deep'), (16, 28, 'heavy'), (28, 32, 'brk'), (32, 40, 'heavy2'), (40, 44, 'out')])
    CH = [(N('Eb1'), [N('Gb3'), N('Bb3'), N('Eb4')]), (N('B0'), [N('Eb3'), N('Gb3'), N('Bb3')]),
          (N('Ab0'), [N('B2'), N('Eb3'), N('Ab3')]), (N('D1'), [N('D3'), N('F#3'), N('A3')])]
    MA = [(0, 0, 8, 'Bb4'), (0, 8, 8, 'Gb4'), (1, 0, 16, 'F4'), (2, 0, 8, 'Eb4'), (2, 8, 8, 'Gb4'), (3, 0, 12, 'A4'), (3, 12, 4, 'Bb4')]
    MB = [(0, 0, 8, 'Eb5'), (0, 8, 8, 'Db5'), (1, 0, 8, 'Bb4'), (1, 8, 8, 'Gb4'), (2, 0, 8, 'Ab4'), (2, 8, 8, 'Cb5'), (3, 0, 16, 'A4')]
    total = BARS * mx.beat * 4 + 8
    mx.add('drone', 0, drone(N('Eb1'), total, vol=0.5, grit=0.3))
    for b in range(BARS):
        sec = S(b)
        root, voic = CH[b % 4] if b < 43 else CH[0]
        heavy = sec in ('heavy', 'heavy2')
        # warden-ish heartbeat
        if b >= 2 and not (heavy and b % 2) and b < 43:
            v = 0.7 if sec == 'deep' else 0.55
            mx.add('heart', mx.bar(b), soft_kick(v))
            mx.add('heart', mx.bar(b, 0.4), soft_kick(v * 0.7))
        mx.add('piano', mx.bar(b), P(root + 24 - 0.1, mx.beat * 4, 0.42))
        if not heavy:
            for st, m in ((6, voic[-1]), (12, voic[0])) if b % 2 == 0 else ((9, voic[1]),):
                mx.add('piano', mx.step(b, st), P(m + 12 - 0.12, (16 - st) * s16, 0.3))
        for _ in range(2 + (b % 4)):
            mx.add('click', mx.step(b, int(rng.integers(0, 16))), sculk_click(rng.uniform(0.15, 0.4), p=rng.uniform(-0.8, 0.8)))
        if sec != 'calm':
            mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.3 + 0.08 * heavy, 'oo', attack=1.0, release=1.5))
            if b % 4 == 0:
                mx.add('metal', mx.bar(b), noise_sweep(mx.beat * 4, 0.3, 150, 1800, rising=(b % 8 == 0)))
            mx.add('bass', mx.bar(b), sub(root + 12, mx.beat * 3.8, 0.7))
        if heavy:
            for st in (0, 10):
                mx.add('kick', mx.step(b, st), kick(1.0, punch=0.7))
            mx.add('snare', mx.step(b, 8), snare(1.0))
            for st in range(0, 16, 2):
                mx.add('hats', mx.step(b, st), hat(0.3))
            for take in (0, 1):
                mx.add('gtr', mx.bar(b) + 0.006 * take, guitar(root + 24, mx.beat * 3.85, 0.85, take=take, drive=18))
            mx.add('boom', mx.bar(b), boom(0.6))
            if b % 4 == 3:
                for st in (12, 13, 14, 15):
                    mx.add('snare', mx.step(b, st), snare(0.4 + 0.1 * (st - 12), gated=False))
    for s_ in (4,):
        phrase(mx, 'piano', MA, s_, lambda m, d: P(m - 0.1, d + 0.1, 0.5))
    for s_ in (8, 12):
        phrase(mx, 'piano', MA if s_ == 8 else MB, s_, lambda m, d: P(m - 0.1, d + 0.1, 0.5))
    for s_ in (16, 20, 24):
        phrase(mx, 'lead', MA if s_ != 20 else MB, s_, br(0.6, attack=0.2))
    phrase(mx, 'piano', MB, 28, lambda m, d: P(m - 0.12, d + 0.1, 0.5), transpose=12)
    for s_ in (32, 36):
        phrase(mx, 'lead', MB if s_ == 32 else MA, s_, br(0.65, attack=0.15))
        phrase(mx, 'piano', MB if s_ == 32 else MA, s_, lambda m, d: P(m - 0.1, d + 0.1, 0.4), transpose=12)
    phrase(mx, 'piano', MA, 40, lambda m, d: P(m - 0.12, d + 0.1, 0.45))
    mx.add('boom', mx.bar(40), boom(1.0))
    finish(mx, '24', {
        'drone': {'lp': 600}, 'heart': {'lp': 2500, 'rev': [('room', 0.1)]}, 'piano': {'lp': 4000, 'rev': [('big', 0.45)]},
        'click': {'rev': [('big', 0.4)]}, 'choir': {'rev': [('big', 0.5)]}, 'metal': {'rev': [('big', 0.45)]},
        'bass': {'lp': 400}, 'kick': {'rev': [('room', 0.12), ('big', 0.1)]}, 'snare': {'rev': [('big', 0.25)]},
        'hats': {'lp': 8000}, 'gtr': {'sc': 0.15, 'rev': [('big', 0.2)]}, 'boom': {'rev': [('big', 0.3)]},
        'lead': {'rev': [('big', 0.4)]},
    }, {'drone': -22, 'heart': -19, 'piano': -18, 'click': -27, 'choir': -22, 'metal': -26, 'bass': -20, 'kick': -16,
        'snare': -18, 'hats': -30, 'gtr': -19, 'boom': -21, 'lead': -19}, dict(drive=1.6, wow=0.0010, hiss_db=-58))


# =====================================================================================================
def t25():
    BPM, BARS = 74, 48
    mx = Mix(BARS * 4 * 60 / BPM + 7, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 24, 'A'), (24, 32, 'B'), (32, 36, 'brk'), (36, 44, 'A2'), (44, 48, 'out')])
    CHA = [(N('D2'), [N('F3'), N('A3'), N('C4'), N('E4')]), (N('Bb1'), [N('D3'), N('F3'), N('A3')]),
           (N('G1'), [N('Bb2'), N('D3'), N('F3'), N('A3')]), (N('A1'), [N('D3'), N('E3'), N('G3')])]
    CHB = [(N('Bb1'), [N('D3'), N('F3'), N('A3')]), (N('A1'), [N('G3'), N('C4'), N('E4')]),
           (N('G1'), [N('Bb2'), N('D3'), N('F3'), N('A3')]), (N('A1'), [N('C#3'), N('G3'), N('A3')])]
    MA = [(0, 0, 6, 'A4'), (0, 6, 2, 'G4'), (0, 8, 8, 'F4'), (1, 0, 8, 'D4'), (1, 8, 4, 'F4'), (1, 12, 4, 'A4'),
          (2, 0, 8, 'Bb4'), (2, 8, 8, 'A4'), (3, 0, 16, 'E4'), (4, 0, 6, 'A4'), (4, 6, 2, 'C5'), (4, 8, 8, 'D5'),
          (5, 0, 8, 'C5'), (5, 8, 8, 'A4'), (6, 0, 6, 'Bb4'), (6, 6, 2, 'A4'), (6, 8, 8, 'G4'), (7, 0, 16, 'A4')]
    MB = [(0, 0, 8, 'D5'), (0, 8, 8, 'C5'), (1, 0, 8, 'E5'), (1, 8, 8, 'C5'), (2, 0, 8, 'D5'), (2, 8, 8, 'Bb4'), (3, 0, 16, 'C#5')]
    for b in range(BARS):
        sec = S(b)
        bsec = sec == 'B'
        root, voic = (CHB if bsec else CHA)[b % 4] if b < 47 else CHA[0]
        beat_on = sec in ('A', 'B', 'A2')
        if b < 47:
            # fingerpicking in 4/4: bass on 1 and 3, chord tones between
            pat = [(0, root + 12), (2, voic[0] + 12), (4, voic[1] + 12), (6, voic[2] + 12),
                   (8, root + 19), (10, voic[1] + 12), (12, voic[0] + 12), (14, voic[2] + 12)]
            for st, m in pat:
                mx.add('gtr', mx.step(b, st), pluck(m, s16 * 5, 0.55 if st in (0, 8) else 0.4, bright=0.35, damp=0.997,
                                                   p=-0.3 if st in (0, 8) else 0.3), jitter=0.008)
        else:
            for i, m in enumerate([root + 12] + [v + 12 for v in voic]):
                mx.add('gtr', mx.bar(b) + i * 0.08, pluck(m, 5.0, 0.5, bright=0.35, damp=0.998, p=0.2))
        if b >= 4:
            mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.25, cutoff=900, attack=1.0, release=1.5, voices=3))
        if beat_on:
            for st, v in ((0, 0.75), (10, 0.6)):
                mx.add('kick', mx.step(b, st), soft_kick(v))
            for st in (4, 12):
                mx.add('snare', mx.step(b, st), soft_snare(0.45))
            for st in range(0, 16, 2):
                mx.add('hats', mx.step(b, st), shaker(0.22 if st % 4 == 0 else 0.14, p=0.3))
            mx.add('bass', mx.bar(b), sub(root + 12, mx.beat * 1.8, 0.7))
            mx.add('bass', mx.bar(b, 2.5), sub(root + 12, mx.beat * 1.3, 0.55))
        if bsec:
            mx.add('choir', mx.bar(b), choir(voic[:3], mx.beat * 4, 0.28, 'ah', attack=1.0, release=1.2))
    phrase(mx, 'piano', MA[:10], 4, pn(0.45))
    phrase(mx, 'piano', MA, 12, pn(0.5))
    for s_ in (24, 28):
        phrase(mx, 'piano', MB, s_, pn(0.5))
    phrase(mx, 'piano', MA[:10], 32, pn(0.45), transpose=12)
    phrase(mx, 'piano', MA, 36, pn(0.5))
    phrase(mx, 'ep', MA, 36, lambda m, d: epiano(m - 12, 0.35, d, p=-0.2))
    phrase(mx, 'piano', MA[:10], 44, pn(0.42))
    finish(mx, '25', {
        'gtr': {'rev': [('hall', 0.35)]}, 'pad': {'rev': [('big', 0.4)]}, 'kick': {'lp': 3000, 'rev': [('room', 0.15)]},
        'snare': {'lp': 6000, 'rev': [('hall', 0.25)]}, 'hats': {'lp': 8000, 'rev': [('room', 0.2)]},
        'bass': {'lp': 400}, 'choir': {'rev': [('big', 0.45)]}, 'piano': {'lp': 4500, 'rev': [('big', 0.4)]},
        'ep': {'rev': [('hall', 0.35)]},
    }, {'gtr': -20, 'pad': -27, 'kick': -21, 'snare': -24, 'hats': -30, 'bass': -21, 'choir': -25, 'piano': -18, 'ep': -25},
        dict(drive=1.3, wow=0.0016, flutter=0.0002, hiss_db=-56))


if __name__ == '__main__':
    {'19': t19, '20': t20, '21': t21, '22': t22, '23': t23, '24': t24, '25': t25}[sys.argv[1]]()
