"""Batch 7: the Nether, heavier. Written from the four direction sketches (sketches_nether.py) after Zac passed on
batch 6; he liked all four and found the doom one (C, Weight) the most fitting. Usage: python3 tracks7.py <44-48>

The common thread is weight: tuned-down guitars that hang in the air, slow and heavy drums in a big room, and the
felt piano carrying a lonely tune over the top (which keeps them in the same family as the Hearth and Blight tracks).

44 Weight     Nether, loud      doom: two slow riffs, a breakdown, a lead guitar answering the piano
45 Pyre       Nether, loud      doom + orchestra: string ostinato, timpani, chanting choir and horns over the guitars
46 Signal     Nether, loud      alien sequencer and chords a major third apart, with heavy guitars under it
47 Rite       Nether, loud      ritual techno (acid bass, four-on-the-floor) that turns into a guitar drop
48 Low Fire   Nether / night    slow and quiet doom: a drone, far-off guitar hits that ring out, piano
"""
import sys
import numpy as np
from synth import *
from tracks import finish, P
from tracks3 import sections, phrase, pn, br
from tracks5 import T

N = note


def chug(mx, bus, at, m, dur, vel=1.0, muted=False, drive=20):
    """Double-tracked guitar: two takes a few ms apart, like the rest of the score."""
    for take in (0, 1):
        mx.add(bus, at + 0.007 * take, guitar(m, dur, vel, muted=muted, take=take, drive=drive))


# =====================================================================================================
def t44():
    """Weight. C# minor, 64 BPM."""
    BPM, BARS = 64, 44
    mx = Mix(BARS * 4 * 60 / BPM + 9, BPM)
    s16 = mx.beat / 4
    R = N('C#1')
    S = sections([(0, 2, 'in'), (2, 10, 'A'), (10, 18, 'A1'), (18, 22, 'brk'), (22, 30, 'B'), (30, 38, 'A2'),
                  (38, 42, 'B2'), (42, 44, 'end')])
    RA = [[(0, 0, 10), (10, 3, 3), (13, 2, 3)], [(0, 0, 6), (6, -2, 4), (10, -5, 6)],
          [(0, 0, 10), (10, 3, 3), (13, 5, 3)], [(0, 6, 8), (8, 5, 4), (12, 3, 4)]]
    RB = [[(0, 0, 16)], [(0, -2, 8), (8, -5, 8)], [(0, 0, 16)], [(0, 1, 8), (8, 3, 8)]]
    M = [(0, 0, 12, 'G#5'), (0, 12, 4, 'F#5'), (1, 0, 8, 'E5'), (1, 8, 8, 'B4'),
         (2, 0, 12, 'C#5'), (2, 12, 4, 'D#5'), (3, 0, 16, 'E5')]
    M2 = [(0, 0, 8, 'C#5'), (0, 8, 8, 'E5'), (1, 0, 16, 'D#5'), (2, 0, 8, 'E5'), (2, 8, 8, 'G#5'), (3, 0, 16, 'F#5')]
    for take in (0, 1):
        mx.add('gtr', 0.01 * take, swell(R + 12, mx.beat * 8, 0.6, take, attack=mx.beat * 5))
    mx.add('drone', 0, drone(R + 12, BARS * mx.beat * 4 + 8, vol=0.35, grit=0.3))
    for b in range(2, BARS):
        sec = S(b)
        k = (b - 2) % 4
        if sec == 'end':
            if b == 42:
                chug(mx, 'gtr', mx.bar(b), R + 12, mx.beat * 7.5, 1.0)
                mx.add('bass', mx.bar(b), sub(R + 12, mx.beat * 7.5, 0.9))
                mx.add('kick', mx.bar(b), boom(1.0))
                mx.add('cym', mx.bar(b), hat(1.0, open_=True))
            continue
        if sec == 'brk':
            # the floor drops out: swells, sub, toms far off
            if b % 2 == 0:
                for take in (0, 1):
                    mx.add('swell', mx.bar(b) + 0.01 * take, swell(R + 12 + (0 if b == 18 else -2), mx.beat * 7.5, 0.5, take,
                                                                   attack=mx.beat * 2))
            mx.add('bass', mx.bar(b), sub(R + 12, mx.beat * 3.9, 0.6))
            mx.add('kick', mx.step(b, 0), tom(R + 24, 0.6, decay=0.6))
            if b == 21:
                for st in range(8, 16):
                    mx.add('kick', mx.step(b, st), tom(R + 24 + 5 - (st - 8) // 2 * 2, 0.5 + 0.06 * (st - 8)))
            continue
        heavyB = sec in ('B', 'B2')
        riff = (RB if heavyB else RA)[k]
        for st, iv, ln in riff:
            chug(mx, 'gtr', mx.step(b, st), R + 12 + iv, ln * s16 * 0.97, 1.0, drive=22)
            mx.add('bass', mx.step(b, st), sub(R + 12 + iv, ln * s16 * 0.95, 0.85))
            mx.add('bass', mx.step(b, st), reese(R + 12 + iv, ln * s16 * 0.95, 0.5, cutoff=400))
        if heavyB:
            mx.add('kick', mx.step(b, 0), kick(1.0, punch=0.8))
            mx.add('kick', mx.step(b, 0), boom(0.6))
            mx.add('snare', mx.step(b, 8), snare(1.0, gated=False))
            mx.add('cym', mx.step(b, 0), hat(1.0, open_=True))
            mx.add('cym', mx.step(b, 8), hat(0.6, open_=True))
            mx.add('brass', mx.bar(b), brass([R + 24 + riff[0][1], R + 31 + riff[0][1]], mx.beat * 3.9, 0.5, attack=0.6))
        else:
            mx.add('kick', mx.step(b, 0), kick(1.0, punch=0.8))
            mx.add('kick', mx.step(b, 10), kick(0.85, punch=0.8))
            mx.add('snare', mx.step(b, 8), snare(1.0, gated=False))
            mx.add('cym', mx.step(b, 0), hat(0.9, open_=True))
            for st in (4, 12):
                mx.add('cym', mx.step(b, st), hat(0.45, open_=True))
            if k == 3:
                for st in (12, 13, 14, 15):
                    mx.add('kick', mx.step(b, st), tom(R + 24 - (st - 12) * 2, 0.9))
        if sec in ('A1', 'A2', 'B2'):
            mx.add('choir', mx.bar(b), choir([R + 36, R + 43], mx.beat * 4, 0.24, 'oo' if sec == 'A1' else 'ah',
                                             attack=1.0, release=1.5))
    for s_ in (10, 14):
        phrase(mx, 'piano', M, s_, pn(0.55))
    phrase(mx, 'piano', M2, 18, pn(0.5), transpose=-12)
    for s_ in (26,):
        phrase(mx, 'piano', M2, s_, pn(0.5))
    for s_ in (30, 34):
        phrase(mx, 'piano', M, s_, pn(0.55))
        phrase(mx, 'lead', M2, s_, T, transpose=-12)
    phrase(mx, 'piano', M[:4], 42, pn(0.5))
    finish(mx, '44', {
        'gtr': {'sc': 0.1, 'rev': [('hall', 0.15)]}, 'swell': {'rev': [('big', 0.45)]}, 'drone': {'lp': 700},
        'bass': {'lp': 600, 'sc': 0.15}, 'kick': {'rev': [('big', 0.25)]}, 'snare': {'rev': [('big', 0.45)]},
        'cym': {'lp': 9000, 'rev': [('big', 0.4)]}, 'brass': {'rev': [('hall', 0.35)]}, 'choir': {'rev': [('big', 0.5)]},
        'piano': {'lp': 4600, 'delay': (1.5, 0.3, 0.2), 'rev': [('big', 0.5)]},
        'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('big', 0.35)]},
    }, {'gtr': -16, 'swell': -21, 'drone': -26, 'bass': -18, 'kick': -16, 'snare': -17, 'cym': -26, 'brass': -23,
        'choir': -25, 'piano': -18, 'lead': -20}, dict(drive=1.8, wow=0.0008), fade=5.0)


# =====================================================================================================
def t45():
    """Pyre. D minor, 72 BPM: Dm - Bb - Gm - A."""
    BPM, BARS = 72, 48
    mx = Mix(BARS * 4 * 60 / BPM + 7, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 4, 'in'), (4, 12, 'gtr'), (12, 20, 'horns'), (20, 24, 'brk'), (24, 32, 'chant'),
                  (32, 44, 'full'), (44, 48, 'out')])
    CH = [(N('D2'), [N('D3'), N('F3'), N('A3')]), (N('Bb1'), [N('D3'), N('F3'), N('Bb3')]),
          (N('G1'), [N('D3'), N('G3'), N('Bb3')]), (N('A1'), [N('C#3'), N('E3'), N('A3')])]
    M = [(0, 0, 8, 'A4'), (0, 8, 4, 'D5'), (0, 12, 4, 'E5'), (1, 0, 12, 'F5'), (1, 12, 4, 'D5'),
         (2, 0, 8, 'G5'), (2, 8, 4, 'F5'), (2, 12, 4, 'E5'), (3, 0, 8, 'E5'), (3, 8, 8, 'C#5')]
    MB = [(0, 0, 12, 'D5'), (0, 12, 4, 'C5'), (1, 0, 8, 'Bb4'), (1, 8, 8, 'F4'), (2, 0, 8, 'G4'), (2, 8, 8, 'Bb4'),
          (3, 0, 16, 'A4')]
    OST = [0, 0, 12, 0, 0, 0, 12, 0, 3, 3, 15, 3, 5, 5, 7, 5]
    for b in range(BARS):
        sec = S(b)
        root, v = CH[b % 4] if b < BARS - 1 else CH[0]
        r = root                          # the guitar / bass octave (D2 for D)
        if b < BARS - 1:
            for st in range(16):
                if sec in ('in', 'out') and st % 2:
                    continue
                iv = OST[st] if root % 12 == N('D1') % 12 else OST[st % 8]
                mx.add('spic', mx.step(b, st), strings([r + 24 + iv], s16 * 0.9, 0.9 if st % 4 == 0 else 0.6, spic=True,
                                                        p=-0.3))
        mx.add('sus', mx.bar(b), strings(v, mx.beat * 4, 0.3 + 0.2 * (sec in ('full', 'brk')), bright=1800))
        mx.add('perc', mx.bar(b), timpani(r, 0.9))
        if b == BARS - 1:
            for bt in (0, 1, 2):
                mx.add('perc', mx.bar(b, bt), timpani(N('D2'), 1.0))
            chug(mx, 'gtr', mx.bar(b), N('D2'), mx.beat * 4, 1.0)
            mx.add('bass', mx.bar(b), sub(N('D2'), mx.beat * 4, 0.9))
            continue
        heavy = sec in ('gtr', 'horns', 'chant', 'full')
        if heavy:
            if sec == 'chant' or (sec == 'full' and b % 2):
                for st in range(0, 16, 2):
                    chug(mx, 'gtr', mx.step(b, st), r, s16 * (1.8 if st in (0, 6, 10) else 0.9), 1.0 if st in (0, 6, 10) else 0.7,
                         muted=st not in (0, 6, 10), drive=21)
            else:
                chug(mx, 'gtr', mx.bar(b), r, mx.beat * 2.6, 1.0, drive=22)
                chug(mx, 'gtr', mx.step(b, 10), r, mx.beat * 1.4, 0.9, drive=22)
            mx.add('bass', mx.bar(b), sub(r, mx.beat * 3.9, 0.8))
            mx.add('bass', mx.bar(b), reese(r, mx.beat * 3.9, 0.45, cutoff=450))
            mx.add('kick', mx.step(b, 0), kick(1.0, punch=0.8))
            mx.add('kick', mx.step(b, 10), kick(0.85, punch=0.8))
            mx.add('snare', mx.step(b, 8), snare(1.0, gated=False))
            mx.add('cym', mx.step(b, 0), hat(0.9 if b % 2 == 0 else 0.5, open_=True))
            for st in (4, 12):
                mx.add('cym', mx.step(b, st), hat(0.35, open_=True))
            mx.add('perc', mx.bar(b, 2), timpani(r, 0.7))
            for st in (3, 6):
                mx.add('taiko', mx.step(b, st), boom(0.5))
        else:
            mx.add('bass', mx.bar(b), sub(r, mx.beat * 3.9, 0.6))
        if sec in ('chant', 'full'):
            for st in (0, 3, 6, 8, 11, 14):
                mx.add('chant', mx.step(b, st), choir(v, s16 * 1.6, 0.4, 'oh' if st % 2 else 'ah', attack=0.02, release=0.15))
        if sec in ('horns', 'full', 'brk'):
            mx.add('choir', mx.bar(b), choir([m + 12 for m in v], mx.beat * 4, 0.24, 'ah' if sec != 'brk' else 'oo',
                                             attack=0.7, release=1.2))
        if b % 4 == 3 and heavy:
            for st in (8, 10, 12, 13, 14, 15):
                mx.add('taiko', mx.step(b, st), tom(N('D2') - (st - 8), 0.85))
    phrase(mx, 'piano', M, 0, pn(0.45))
    for s_ in (12, 16):
        phrase(mx, 'horns', M, s_, br(0.6, attack=0.12), transpose=-12)
    phrase(mx, 'piano', MB, 20, pn(0.55))
    for s_ in (24, 28):
        phrase(mx, 'horns', MB, s_, br(0.55, attack=0.15), transpose=-12)
    for s_ in (32, 36, 40):
        phrase(mx, 'horns', M, s_, br(0.7, attack=0.1))
        phrase(mx, 'horns', M, s_, br(0.5, attack=0.1), transpose=-12)
    phrase(mx, 'lead', M, 40, T)
    phrase(mx, 'piano', MB, 44, pn(0.5))
    finish(mx, '45', {
        'spic': {'rev': [('hall', 0.3)]}, 'sus': {'rev': [('big', 0.45)]}, 'perc': {'rev': [('hall', 0.35)]},
        'gtr': {'sc': 0.1, 'rev': [('hall', 0.15)]}, 'bass': {'lp': 600, 'sc': 0.15}, 'kick': {'rev': [('big', 0.25)]},
        'snare': {'rev': [('big', 0.4)]}, 'cym': {'lp': 9000, 'rev': [('big', 0.4)]}, 'taiko': {'rev': [('hall', 0.3)]},
        'chant': {'rev': [('hall', 0.35)]}, 'choir': {'rev': [('big', 0.45)]}, 'horns': {'rev': [('hall', 0.35)]},
        'piano': {'lp': 4800, 'rev': [('big', 0.45)]}, 'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]},
    }, {'spic': -20, 'sus': -24, 'perc': -18, 'gtr': -17, 'bass': -18, 'kick': -16, 'snare': -18, 'cym': -27,
        'taiko': -19, 'chant': -22, 'choir': -25, 'horns': -17, 'piano': -18, 'lead': -20}, dict(drive=1.7, wow=0.0007),
        fade=4.0)


# =====================================================================================================
def t46():
    """Signal. 100 BPM: Am - Fm - C#m - F, with the guitars tuned down under the sequencer."""
    BPM, BARS = 100, 64
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'in'), (8, 16, 'beat'), (16, 24, 'theme'), (24, 32, 'heavy'), (32, 40, 'brk'),
                  (40, 56, 'full'), (56, 64, 'out')])
    CH = [(N('A1'), [N('A3'), N('C4'), N('E4')]), (N('F1'), [N('Ab3'), N('C4'), N('F4')]),
          (N('C#2'), [N('G#3'), N('C#4'), N('E4')]), (N('F1'), [N('A3'), N('C4'), N('F4')])]
    M = [(0, 0, 6, 'E5'), (0, 6, 2, 'D5'), (0, 8, 8, 'C5'), (1, 0, 6, 'C5'), (1, 6, 2, 'Db5'), (1, 8, 8, 'F5'),
         (2, 0, 6, 'E5'), (2, 6, 2, 'D#5'), (2, 8, 8, 'C#5'), (3, 0, 16, 'C5')]
    MB = [(0, 0, 8, 'A5'), (0, 8, 8, 'E5'), (1, 0, 8, 'F5'), (1, 8, 8, 'C5'), (2, 0, 8, 'G#5'), (2, 8, 8, 'E5'),
          (3, 0, 16, 'F5')]
    GTR = [(0, 0, 3), (3, 1, 1), (4, 1, 1), (6, 0, 2), (8, 1, 1), (9, 1, 1), (10, 0, 3), (13, 1, 1), (14, 0, 2)]  # (step, muted, len)
    for b in range(BARS):
        sec = S(b)
        root, v = CH[b % 4] if b < BARS - 1 else CH[0]
        last = b == BARS - 1
        seq = [v[0], v[2], v[1] + 12, v[2], v[0] + 12, v[1], v[2] + 12, v[1]]
        bright = 0.25 + 0.75 * min(1, b / 24) if sec != 'out' else 0.9 - 0.08 * (b - 56)
        if not last:
            for st in range(16):
                m = seq[st % 8] + (12 if sec in ('full',) and st % 4 == 3 else 0)
                mx.add('arp', mx.step(b, st), synth_pluck(m, s16 * 0.9, 0.42 if st % 4 == 0 else 0.3, bright=bright,
                                                          wave='saw' if st % 2 else 'square', p=-0.4 if st % 2 else 0.4))
        mx.add('pad', mx.bar(b), pad(v, mx.beat * 4 + 0.1, vol=0.3, cutoff=900 + 900 * (b >= 16), attack=0.9, voices=5))
        heavy = sec in ('heavy', 'full')
        if not heavy and not last:
            for st in (0, 4, 8, 12):
                mx.add('bass', mx.step(b, st), sub(root + 12, s16 * 3, 0.8 if st == 0 else 0.55))
        if sec in ('beat', 'theme', 'heavy', 'full'):
            for st in (0, 6, 10) if b % 2 == 0 else (0, 3, 10):
                mx.add('kick', mx.step(b, st), kick(1.0, punch=0.9 if heavy else 1.0))
            for st in (4, 12):
                mx.add('snare', mx.step(b, st), crush(snare(0.9), 2, 8) if not heavy else snare(1.0, gated=False))
            for st in range(16):
                mx.add('hats', mx.step(b, st), hat(0.3 if st % 4 == 2 else 0.14, p=0.3))
            if heavy:
                mx.add('cym', mx.step(b, 0), hat(0.8 if b % 2 == 0 else 0.4, open_=True))
        if heavy:
            for st, muted, ln in GTR:
                chug(mx, 'gtr', mx.step(b, st), root + 12, ln * s16 * 0.92, 0.7 if muted else 1.0, muted=bool(muted), drive=21)
            mx.add('bass', mx.bar(b), sub(root + 12, mx.beat * 3.9, 0.8))
            mx.add('growl', mx.bar(b), reese(root + 12, mx.beat * 3.9, 0.6, cutoff=600))
        if sec in ('theme', 'heavy', 'full'):
            mx.add('choir', mx.bar(b), choir(v, mx.beat * 4, 0.25, 'oo', attack=0.8, release=1.2))
        if sec == 'full' and b % 2 == 0:
            mx.add('brass', mx.bar(b), brass([root + 24, root + 31], mx.beat * 7.8, 0.45, attack=1.0))
        if b in (6, 22, 38):
            mx.add('fx', mx.bar(b), noise_sweep(mx.beat * 8, 0.3, 300, 6000, rising=True))
        if last:
            chug(mx, 'gtr', mx.bar(b), N('A2'), mx.beat * 4, 1.0)
            mx.add('bass', mx.bar(b), sub(N('A2'), mx.beat * 4, 0.9))
            mx.add('kick', mx.bar(b), boom(1.0))
    for s_ in (16, 20):
        phrase(mx, 'piano', M, s_, pn(0.55))
    for s_ in (24, 28):
        phrase(mx, 'lead', MB, s_, T, transpose=-12)
    for s_ in (32, 36):
        phrase(mx, 'piano', M, s_, pn(0.5), transpose=12 if s_ == 36 else 0)
    for s_ in (40, 44):
        phrase(mx, 'synth', M, s_, lambda m, d: synth_pluck(m + 12, d * 0.95, 0.4, bright=0.6, wave='saw', p=0.1))
        phrase(mx, 'piano', M, s_, pn(0.5))
    for s_ in (48, 52):
        phrase(mx, 'lead', MB, s_, T)
        phrase(mx, 'piano', MB, s_, pn(0.45), transpose=-12)
    phrase(mx, 'piano', M, 56, pn(0.5))
    phrase(mx, 'piano', M, 60, pn(0.42))
    finish(mx, '46', {
        'arp': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.25)], 'sc': 0.25}, 'pad': {'sc': 0.35, 'rev': [('big', 0.4)]},
        'bass': {'lp': 300}, 'kick': {'rev': [('room', 0.15)]}, 'snare': {'rev': [('room', 0.2), ('hall', 0.15)]},
        'hats': {'lp': 9000}, 'cym': {'lp': 9000, 'rev': [('big', 0.35)]}, 'gtr': {'sc': 0.15},
        'growl': {'lp': 1000, 'sc': 0.3}, 'choir': {'rev': [('big', 0.45)]}, 'brass': {'rev': [('hall', 0.35)]},
        'fx': {'rev': [('big', 0.4)]}, 'piano': {'lp': 4800, 'rev': [('big', 0.4)]},
        'synth': {'delay': (0.75, 0.35, 0.25), 'rev': [('hall', 0.3)]}, 'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]},
    }, {'arp': -21, 'pad': -26, 'bass': -19, 'kick': -16, 'snare': -18, 'hats': -29, 'cym': -27, 'gtr': -18,
        'growl': -24, 'choir': -25, 'brass': -23, 'fx': -28, 'piano': -18, 'synth': -21, 'lead': -19},
        dict(drive=1.7, wow=0.0007))


# =====================================================================================================
def t47():
    """Rite. F minor, 124 BPM: a pedal acid line under Fm - Db - Bbm - C, then the guitars come down on it."""
    BPM, BARS = 124, 80
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'in'), (8, 24, 'groove'), (24, 32, 'rise'), (32, 40, 'break'), (40, 56, 'drop'),
                  (56, 72, 'drop2'), (72, 80, 'out')])
    CH = [(N('F1'), [N('Ab3'), N('C4'), N('F4')]), (N('Db2'), [N('Ab3'), N('Db4'), N('F4')]),
          (N('Bb1'), [N('Bb3'), N('Db4'), N('F4')]), (N('C2'), [N('G3'), N('C4'), N('E4')])]
    ACID = [0, 0, 12, 0, 3, 0, 1, 0, 0, 12, 0, 7, 0, 3, 0, 10]
    ACC = {0, 6, 9, 14}
    GTR = [(0, 0, 3), (3, 1, 1), (6, 0, 2), (8, 1, 1), (9, 0, 2), (12, 1, 1), (14, 0, 2)]
    M = [(0, 0, 8, 'C5'), (0, 8, 8, 'Ab4'), (2, 0, 8, 'Db5'), (2, 8, 8, 'F5'), (4, 0, 8, 'F5'), (4, 8, 8, 'Db5'),
         (6, 0, 8, 'E5'), (6, 8, 8, 'G5')]
    M2 = [(0, 0, 4, 'F5'), (0, 4, 4, 'Ab5'), (0, 8, 8, 'G5'), (1, 0, 16, 'C5'), (2, 0, 4, 'Db5'), (2, 4, 4, 'F5'),
          (2, 8, 8, 'Ab5'), (3, 0, 16, 'F5'), (4, 0, 4, 'Db5'), (4, 4, 4, 'C5'), (4, 8, 8, 'Bb4'), (5, 0, 16, 'F5'),
          (6, 0, 8, 'E5'), (6, 8, 8, 'G5'), (7, 0, 16, 'C5')]
    for b in range(BARS):
        sec = S(b)
        root, v = CH[(b // 2) % 4]
        last = b == BARS - 1
        drop = sec in ('drop', 'drop2')
        four = sec != 'break' and not (sec == 'in' and b < 2) and not (sec == 'out' and b >= 76) and not last
        if four:
            for bt in range(4):
                mx.add('kick', mx.bar(b, bt), dkick(1.0))
            for st in (2, 6, 10, 14):
                mx.add('hats', mx.step(b, st), hat(0.45, open_=True))
            if sec not in ('in', 'out'):
                for st in range(0, 16, 2):
                    mx.add('hats', mx.step(b, st + 1), hat(0.18))
                mx.add('clap', mx.step(b, 4), clap(0.7))
                mx.add('clap', mx.step(b, 12), clap(0.7))
            for st in (3, 11) if b % 2 else (7,):
                mx.add('perc', mx.step(b, st), tom(N('F2') + (7 if st == 11 else 0), 0.45, decay=0.2, p=0.4))
            if drop:
                mx.add('cym', mx.bar(b), hat(0.7 if b % 4 == 0 else 0.35, open_=True))
        open_ = {'in': 0.25, 'groove': 0.3 + 0.3 * (b - 8) / 16, 'rise': 0.6 + 0.4 * (b - 24) / 8, 'break': 1.0,
                 'drop': 0.8, 'drop2': 1.0, 'out': max(0.1, 0.8 - 0.1 * (b - 72))}[sec]
        if 4 <= b < BARS - 1:
            for st in range(16):
                if sec == 'in' and st % 2:
                    continue
                acc = st in ACC
                mx.add('acid', mx.step(b, st), acid(N('F2') + ACID[st], s16 * (1.6 if acc else 0.85), 0.9 if acc else 0.6,
                                                    peak=(1200 + 3500 * open_) * (1.3 if acc else 0.8), decay=0.08 + 0.08 * open_))
        if sec in ('groove', 'rise') or (drop and not four):
            mx.add('sub', mx.bar(b), sub(N('F2'), mx.beat * 3.9, 0.6))
        if drop:
            for st, muted, ln in GTR:
                chug(mx, 'gtr', mx.step(b, st), root + 12, ln * s16 * 0.92, 0.7 if muted else 1.0, muted=bool(muted), drive=21)
            mx.add('sub', mx.bar(b), sub(root + 12, mx.beat * 3.9, 0.7))
        if sec in ('rise', 'drop', 'drop2'):
            for st in (3, 10) if b % 2 == 0 else (6,):
                mx.add('stab', mx.step(b, st), choir(v, s16 * 1.8, 0.45, 'ah', attack=0.01, release=0.2))
        if sec == 'break':
            mx.add('choir', mx.bar(b), choir(v, mx.beat * 4, 0.35, 'oo', attack=0.8, release=1.5))
            mx.add('pad', mx.bar(b), pad(v, mx.beat * 4 + 0.1, vol=0.3, cutoff=1400, attack=0.6, voices=5))
            if b % 2 == 0:
                for take in (0, 1):
                    mx.add('swell', mx.bar(b) + 0.01 * take, swell(root + 12, mx.beat * 7.5, 0.5, take, attack=mx.beat * 3))
        if sec == 'drop2':
            if b % 2 == 0:
                mx.add('brass', mx.bar(b), brass(v, mx.beat * 7.8, 0.45, attack=0.4))
            mx.add('pad', mx.bar(b), pad(v, mx.beat * 4 + 0.1, vol=0.25, cutoff=1800, attack=0.3, voices=5))
        if b in (30, 38):
            mx.add('fx', mx.bar(b), riser(mx.beat * 8, 0.35))
        if last:
            mx.add('kick', mx.bar(b), boom(1.0))
            chug(mx, 'gtr', mx.bar(b), N('F2'), mx.beat * 4, 1.0)
            mx.add('stab', mx.bar(b), choir(CH[0][1], mx.beat * 2, 0.5, 'ah', attack=0.01, release=1.0))
    phrase(mx, 'piano', M, 32, pn(0.55))
    for s_ in (56, 64):
        phrase(mx, 'piano', M2, s_, pn(0.55))
    phrase(mx, 'lead', M2, 64, T, transpose=-12)
    phrase(mx, 'piano', M, 72, pn(0.45))
    finish(mx, '47', {
        'kick': {'rev': [('room', 0.08)]}, 'hats': {'lp': 10000, 'rev': [('room', 0.15)]}, 'cym': {'lp': 9000, 'rev': [('big', 0.3)]},
        'clap': {'rev': [('hall', 0.25)]}, 'perc': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.2)]},
        'acid': {'sc': 0.35, 'delay': (0.75, 0.25, 0.12), 'rev': [('room', 0.15)]}, 'sub': {'lp': 250, 'sc': 0.6},
        'gtr': {'sc': 0.3}, 'stab': {'delay': (0.75, 0.35, 0.25), 'rev': [('hall', 0.35)]}, 'choir': {'rev': [('big', 0.5)]},
        'pad': {'sc': 0.5, 'rev': [('big', 0.4)]}, 'swell': {'rev': [('big', 0.45)]}, 'brass': {'sc': 0.3, 'rev': [('hall', 0.3)]},
        'fx': {'rev': [('big', 0.4)]}, 'piano': {'lp': 4800, 'rev': [('big', 0.45)]},
        'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]},
    }, {'kick': -15, 'hats': -26, 'cym': -28, 'clap': -21, 'perc': -25, 'acid': -17, 'sub': -22, 'gtr': -19,
        'stab': -21, 'choir': -23, 'pad': -26, 'swell': -23, 'brass': -23, 'fx': -28, 'piano': -19, 'lead': -20},
        dict(drive=1.8, wow=0.0005))


# =====================================================================================================
def t48():
    """Low Fire. B minor, 58 BPM, night: doom heard from a long way off."""
    BPM, BARS = 58, 36
    mx = Mix(BARS * 4 * 60 / BPM + 10, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'in'), (8, 16, 'A'), (16, 24, 'B'), (24, 32, 'A2'), (32, 36, 'out')])
    CH = [(N('B1'), [N('D4'), N('F#4'), N('B4')]), (N('G1'), [N('D4'), N('G4'), N('B4')]),
          (N('B1'), [N('D4'), N('F#4'), N('B4')]), (N('F#1'), [N('C#4'), N('F#4'), N('A#4')])]
    M = [(0, 0, 8, 'F#5'), (0, 8, 8, 'D5'), (1, 0, 12, 'B4'), (1, 12, 4, 'D5'), (2, 0, 8, 'C#5'), (2, 8, 8, 'D5'),
         (3, 0, 16, 'C#5')]
    MB = [(0, 0, 8, 'B4'), (0, 8, 8, 'D5'), (1, 0, 8, 'G5'), (1, 8, 8, 'F#5'), (2, 0, 8, 'F#5'), (2, 8, 8, 'B4'),
          (3, 0, 16, 'A#4')]
    mx.add('drone', 0, drone(N('B1'), BARS * mx.beat * 4 + 9, vol=0.35, grit=0.25))
    for b in range(BARS):
        sec = S(b)
        root, v = CH[b % 4] if b < BARS - 1 else CH[0]
        mx.add('piano', mx.bar(b), P(root + 12, mx.beat * 4, 0.42))
        picks = [(4, v[-1]), (8, v[0]), (12, v[1])] if b % 2 == 0 else [(6, v[1]), (14, v[0])]
        for st, m in picks:
            mx.add('piano', mx.step(b, st), P(m, (16 - st) * s16, 0.26))
        mx.add('pad', mx.bar(b), pad([m - 12 for m in v], mx.beat * 4 + 0.1, vol=0.26, cutoff=700, attack=1.2, release=1.8, voices=3))
        if sec in ('A', 'A2') and b % 2 == 0:
            # one far-off chord every two bars, left to ring
            chug(mx, 'gtr', mx.bar(b), root + 12, mx.beat * 7.5, 0.9, drive=20)
            mx.add('kick', mx.bar(b), boom(0.7))
            mx.add('cym', mx.bar(b), hat(0.7, open_=True))
        if sec == 'B':
            chug(mx, 'gtr', mx.bar(b), root + 12, mx.beat * 2.5, 0.9, drive=20)
            chug(mx, 'gtr', mx.step(b, 10), root + 12 + (-2 if b % 4 == 3 else 3), mx.beat * 1.4, 0.8, drive=20)
            mx.add('kick', mx.step(b, 0), kick(0.8, punch=0.6))
            mx.add('kick', mx.step(b, 10), kick(0.6, punch=0.6))
            mx.add('snare', mx.step(b, 8), snare(0.75, gated=False))
            mx.add('cym', mx.step(b, 0), hat(0.6, open_=True))
            mx.add('bass', mx.bar(b), sub(root + 12, mx.beat * 3.9, 0.7))
            mx.add('choir', mx.bar(b), choir(v, mx.beat * 4, 0.26, 'oo', attack=1.0, release=1.5))
        elif sec in ('A', 'A2'):
            mx.add('bass', mx.bar(b), sub(root + 12, mx.beat * 3.9, 0.55))
        if sec == 'A2':
            mx.add('choir', mx.bar(b), choir([m - 12 for m in v], mx.beat * 4, 0.22, 'oo', attack=1.2, release=1.6))
    for take in (0, 1):
        mx.add('swell', mx.bar(4) + 0.01 * take, swell(N('B2'), mx.beat * 14, 0.45, take, attack=mx.beat * 6))
    phrase(mx, 'piano', M, 4, pn(0.45))
    for s_ in (8, 12):
        phrase(mx, 'piano', M, s_, pn(0.5))
    for s_ in (16, 20):
        phrase(mx, 'piano', MB, s_, pn(0.5))
    for s_ in (24, 28):
        phrase(mx, 'piano', M, s_, pn(0.5), transpose=12 if s_ == 28 else 0)
    phrase(mx, 'lead', MB, 28, T, transpose=-12)
    phrase(mx, 'piano', M, 32, pn(0.4))
    finish(mx, '48', {
        'drone': {'lp': 600}, 'piano': {'lp': 4200, 'delay': (1.5, 0.3, 0.2), 'rev': [('big', 0.5)]},
        'pad': {'rev': [('big', 0.45)]}, 'gtr': {'lp': 3500, 'rev': [('big', 0.4)]}, 'swell': {'rev': [('big', 0.5)]},
        'kick': {'lp': 4000, 'rev': [('big', 0.35)]}, 'snare': {'lp': 5000, 'rev': [('big', 0.5)]},
        'cym': {'lp': 7000, 'rev': [('big', 0.5)]}, 'bass': {'lp': 400}, 'choir': {'rev': [('big', 0.5)]},
        'lead': {'delay': (1.5, 0.3, 0.2), 'rev': [('big', 0.45)]},
    }, {'drone': -26, 'piano': -18, 'pad': -27, 'gtr': -21, 'swell': -24, 'kick': -20, 'snare': -22, 'cym': -28,
        'bass': -22, 'choir': -25, 'lead': -22}, dict(drive=1.4, wow=0.0013, hiss_db=-57), fade=5.0)


if __name__ == '__main__':
    {'44': t44, '45': t45, '46': t46, '47': t47, '48': t48}[sys.argv[1]]()
