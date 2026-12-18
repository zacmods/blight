"""Nether direction sketches (about a minute each), written after Zac passed on batch 6. Each one tries a
different idea of the faction, and none uses batch 6's buzzing-string / reed / frame-drum palette.
Usage: python3 sketches_nether.py <A|B|C|D>

A Signal   cold alien electronics (Scrin-like): a 16th-note sequencer, chords that step by major thirds, stiff beat
B Inferno  hellish orchestral: string ostinato, timpani and taiko, a chanting choir, big horns
C Weight   doom: slow, enormous guitars, a huge-room kit, a lonely piano above it
D Rite     ritual techno: distorted four-on-the-floor kick, acid bass, choir stabs, a break and a drop
"""
import sys
import numpy as np
from synth import *
from tracks import finish, P
from tracks3 import sections, phrase, pn, br

N = note


# acid(), strings() and dkick() now live in synth.py (batch 7 section).


# =====================================================================================================
def sA():
    """Signal. 110 BPM. Am - Fm - C#m - F: each chord a major third from the last, so it never feels like home."""
    BPM, BARS = 110, 32
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'in'), (8, 16, 'beat'), (16, 24, 'theme'), (24, 32, 'full')])
    CH = [(N('A1'), [N('A3'), N('C4'), N('E4')]), (N('F1'), [N('Ab3'), N('C4'), N('F4')]),
          (N('C#2'), [N('G#3'), N('C#4'), N('E4')]), (N('F1'), [N('A3'), N('C4'), N('F4')])]
    M = [(0, 0, 6, 'E5'), (0, 6, 2, 'D5'), (0, 8, 8, 'C5'), (1, 0, 6, 'C5'), (1, 6, 2, 'Db5'), (1, 8, 8, 'F5'),
         (2, 0, 6, 'E5'), (2, 6, 2, 'D#5'), (2, 8, 8, 'C#5'), (3, 0, 16, 'C5')]
    for b in range(BARS):
        sec = S(b)
        root, v = CH[b % 4] if b < BARS - 1 else CH[0]
        seq = [v[0], v[2], v[1] + 12, v[2], v[0] + 12, v[1], v[2] + 12, v[1]]
        bright = 0.25 + 0.75 * min(1, b / 24)
        for st in range(16):
            m = seq[st % 8] + (12 if sec == 'full' and st % 4 == 3 else 0)
            mx.add('arp', mx.step(b, st), synth_pluck(m, s16 * 0.9, 0.42 if st % 4 == 0 else 0.3, bright=bright,
                                                      wave='saw' if st % 2 else 'square', p=-0.4 if st % 2 else 0.4))
        mx.add('pad', mx.bar(b), pad(v, mx.beat * 4 + 0.1, vol=0.3, cutoff=900 + 900 * (b >= 16), attack=0.9, voices=5))
        for st in (0, 4, 8, 12):
            mx.add('bass', mx.step(b, st), sub(root + 12, s16 * 3, 0.8 if st == 0 else 0.55))
        if sec in ('beat', 'theme', 'full'):
            for st in (0, 6, 10) if b % 2 == 0 else (0, 3, 10):
                mx.add('kick', mx.step(b, st), kick(1.0))
            for st in (4, 12):
                mx.add('snare', mx.step(b, st), crush(snare(0.9), 2, 8))
            for st in range(16):
                mx.add('hats', mx.step(b, st), hat(0.3 if st % 4 == 2 else 0.14, p=0.3))
        if sec in ('theme', 'full'):
            mx.add('growl', mx.bar(b), reese(root + 12, mx.beat * 3.9, 0.55, cutoff=500 + 300 * (sec == 'full')))
            mx.add('choir', mx.bar(b), choir(v, mx.beat * 4, 0.25, 'oo', attack=0.8, release=1.2))
        if sec == 'full' and b % 2 == 0:
            mx.add('brass', mx.bar(b), brass([root + 24, root + 31], mx.beat * 7.8, 0.45, attack=1.0))
        if b in (6, 14, 22):
            mx.add('fx', mx.bar(b), noise_sweep(mx.beat * 8, 0.3, 300, 6000, rising=True))
    for s_ in (16, 20):
        phrase(mx, 'piano', M, s_, pn(0.55))
    for s_ in (24, 28):
        phrase(mx, 'lead', M, s_, lambda m, d: synth_pluck(m + 12, d * 0.95, 0.4, bright=0.6, wave='saw', p=0.1))
        phrase(mx, 'piano', M, s_, pn(0.5))
    finish(mx, 'NA', {
        'arp': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.25)], 'sc': 0.25}, 'pad': {'sc': 0.35, 'rev': [('big', 0.4)]},
        'bass': {'lp': 300}, 'kick': {'rev': [('room', 0.1)]}, 'snare': {'rev': [('room', 0.2), ('hall', 0.1)]},
        'hats': {'lp': 9000}, 'growl': {'lp': 1200, 'sc': 0.3}, 'choir': {'rev': [('big', 0.45)]},
        'brass': {'rev': [('hall', 0.35)]}, 'fx': {'rev': [('big', 0.4)]}, 'piano': {'lp': 4800, 'rev': [('big', 0.4)]},
        'lead': {'delay': (0.75, 0.35, 0.25), 'rev': [('hall', 0.3)]},
    }, {'arp': -20, 'pad': -25, 'bass': -19, 'kick': -16, 'snare': -19, 'hats': -29, 'growl': -23, 'choir': -25,
        'brass': -23, 'fx': -28, 'piano': -18, 'lead': -21}, dict(drive=1.6, wow=0.0007))


# =====================================================================================================
def sB():
    """Inferno. 92 BPM, D minor: Dm - Bb - Gm - A."""
    BPM, BARS = 92, 28
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 4, 'in'), (4, 12, 'build'), (12, 20, 'horns'), (20, 28, 'full')])
    CH = [(N('D2'), [N('D3'), N('F3'), N('A3')]), (N('Bb1'), [N('D3'), N('F3'), N('Bb3')]),
          (N('G1'), [N('D3'), N('G3'), N('Bb3')]), (N('A1'), [N('C#3'), N('E3'), N('A3')])]
    M = [(0, 0, 8, 'A4'), (0, 8, 4, 'D5'), (0, 12, 4, 'E5'), (1, 0, 12, 'F5'), (1, 12, 4, 'D5'),
         (2, 0, 8, 'G5'), (2, 8, 4, 'F5'), (2, 12, 4, 'E5'), (3, 0, 8, 'E5'), (3, 8, 8, 'C#5')]
    OST = [0, 0, 12, 0, 0, 0, 12, 0, 3, 3, 15, 3, 5, 5, 7, 5]
    for b in range(BARS):
        sec = S(b)
        root, v = CH[b % 4] if b < BARS - 1 else CH[0]
        r2 = root + 12
        for st in range(16):
            if sec == 'in' and st % 2:
                continue
            iv = OST[st] if root % 12 == N('D2') % 12 or st < 8 else OST[st % 8]
            mx.add('spic', mx.step(b, st), strings([r2 + 12 + iv], s16 * 0.9, 0.9 if st % 4 == 0 else 0.6, spic=True,
                                                    p=-0.3))
        mx.add('sus', mx.bar(b), strings(v, mx.beat * 4, 0.35 + 0.2 * (sec == 'full'), bright=1800))
        mx.add('bass', mx.bar(b), sub(r2, mx.beat * 3.9, 0.7))
        mx.add('perc', mx.bar(b), timpani(r2, 0.9))
        if sec != 'in':
            mx.add('perc', mx.bar(b, 2), timpani(r2, 0.7))
            for st in (0, 3, 6, 10):
                mx.add('taiko', mx.step(b, st), boom(0.55 if st else 0.8))
            mx.add('snare', mx.step(b, 4), snare(0.6, gated=False))
            mx.add('snare', mx.step(b, 12), snare(0.8, gated=False))
        if sec in ('build', 'full'):
            for st in (0, 3, 6, 8, 11, 14):
                mx.add('chant', mx.step(b, st), choir(v, s16 * 1.6, 0.4, 'oh' if st % 2 else 'ah', attack=0.02, release=0.15))
        if sec in ('horns', 'full'):
            mx.add('choir', mx.bar(b), choir([m + 12 for m in v], mx.beat * 4, 0.24, 'ah', attack=0.7, release=1.2))
        if b % 4 == 3 and sec != 'in':
            for st in (8, 10, 12, 13, 14, 15):
                mx.add('taiko', mx.step(b, st), tom(N('D2') - (st - 8), 0.85))
    for s_ in (12, 16):
        phrase(mx, 'horns', M, s_, br(0.6, attack=0.12), transpose=-12)
    for s_ in (20, 24):
        phrase(mx, 'horns', M, s_, br(0.7, attack=0.1))
        phrase(mx, 'horns', M, s_, br(0.5, attack=0.1), transpose=-12)
    phrase(mx, 'piano', M, 4, pn(0.45))
    for bt in (0, 1, 2):
        mx.add('perc', mx.bar(BARS - 1, bt), timpani(N('D2'), 1.0))
    finish(mx, 'NB', {
        'spic': {'rev': [('hall', 0.3)]}, 'sus': {'rev': [('big', 0.45)]}, 'bass': {'lp': 300},
        'perc': {'rev': [('hall', 0.35)]}, 'taiko': {'rev': [('hall', 0.3)]}, 'snare': {'rev': [('hall', 0.35)]},
        'chant': {'rev': [('hall', 0.35)]}, 'choir': {'rev': [('big', 0.45)]}, 'horns': {'rev': [('hall', 0.35)]},
        'piano': {'lp': 4800, 'rev': [('big', 0.45)]},
    }, {'spic': -19, 'sus': -23, 'bass': -21, 'perc': -18, 'taiko': -18, 'snare': -22, 'chant': -22, 'choir': -24,
        'horns': -17, 'piano': -19}, dict(drive=1.6, wow=0.0007))


# =====================================================================================================
def sC():
    """Weight. 64 BPM, C# minor, tuned way down."""
    BPM, BARS = 64, 18
    mx = Mix(BARS * 4 * 60 / BPM + 8, BPM)
    s16 = mx.beat / 4
    RIFF = [[(0, 0, 10), (10, 3, 3), (13, 2, 3)], [(0, 0, 6), (6, -2, 4), (10, -5, 6)],
            [(0, 0, 10), (10, 3, 3), (13, 5, 3)], [(0, 6, 8), (8, 5, 4), (12, 3, 4)]]
    M = [(0, 0, 12, 'G#5'), (0, 12, 4, 'F#5'), (1, 0, 8, 'E5'), (1, 8, 8, 'B4'),
         (2, 0, 12, 'C#5'), (2, 12, 4, 'D#5'), (3, 0, 16, 'E5')]
    R = N('C#1')
    for take in (0, 1):
        mx.add('gtr', mx.bar(0) + 0.01 * take, swell(R + 12, mx.beat * 8, 0.6, take, attack=mx.beat * 5))
    mx.add('drone', 0, drone(R + 12, BARS * mx.beat * 4 + 6, vol=0.35, grit=0.3))
    for b in range(2, BARS):
        last = b == BARS - 1
        riff = [(0, 0, 16)] if last else RIFF[(b - 2) % 4]
        for st, iv, ln in riff:
            for take in (0, 1):
                mx.add('gtr', mx.step(b, st) + 0.008 * take, guitar(R + 12 + iv, ln * s16 * 0.97, 1.0, take=take, drive=22))
            mx.add('bass', mx.step(b, st), sub(R + 12 + iv, ln * s16 * 0.95, 0.85))
            mx.add('bass', mx.step(b, st), reese(R + 12 + iv, ln * s16 * 0.95, 0.5, cutoff=400))
        if not last:
            mx.add('kick', mx.step(b, 0), kick(1.0, punch=0.8))
            mx.add('kick', mx.step(b, 10), kick(0.85, punch=0.8))
            mx.add('snare', mx.step(b, 8), snare(1.0, gated=False))
            mx.add('cym', mx.step(b, 0), hat(0.9, open_=True))
            for st in (4, 12):
                mx.add('cym', mx.step(b, st), hat(0.45, open_=True))
            if b % 4 == 1:
                for st in (12, 13, 14, 15):
                    mx.add('kick', mx.step(b, st), tom(R + 24 - (st - 12) * 2, 0.9))
        else:
            mx.add('kick', mx.step(b, 0), boom(1.0))
            mx.add('cym', mx.step(b, 0), hat(1.0, open_=True))
        if b >= 10:
            mx.add('choir', mx.bar(b), choir([R + 36, R + 43], mx.beat * 4, 0.24, 'oo', attack=1.0, release=1.5))
    for s_ in (6, 10, 14):
        phrase(mx, 'piano', M, s_, pn(0.55))
    finish(mx, 'NC', {
        'gtr': {'sc': 0.1, 'rev': [('hall', 0.15)]}, 'drone': {'lp': 700}, 'bass': {'lp': 600, 'sc': 0.15},
        'kick': {'rev': [('big', 0.25)]}, 'snare': {'rev': [('big', 0.45)]}, 'cym': {'lp': 9000, 'rev': [('big', 0.4)]},
        'choir': {'rev': [('big', 0.5)]}, 'piano': {'lp': 4600, 'delay': (1.5, 0.3, 0.2), 'rev': [('big', 0.5)]},
    }, {'gtr': -16, 'drone': -26, 'bass': -18, 'kick': -16, 'snare': -17, 'cym': -26, 'choir': -25, 'piano': -18},
        dict(drive=1.8, wow=0.0008))


# =====================================================================================================
def sD():
    """Rite. 124 BPM, F minor: a pedal acid line under Fm - Db - Bbm - C."""
    BPM, BARS = 124, 36
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'in'), (8, 16, 'groove'), (16, 24, 'rise'), (24, 28, 'break'), (28, 36, 'drop')])
    CH = [[N('Ab3'), N('C4'), N('F4')], [N('Ab3'), N('Db4'), N('F4')], [N('Bb3'), N('Db4'), N('F4')],
          [N('G3'), N('C4'), N('E4')]]
    ACID = [0, 0, 12, 0, 3, 0, 1, 0, 0, 12, 0, 7, 0, 3, 0, 10]
    ACC = {0, 6, 9, 14}
    for b in range(BARS):
        sec = S(b)
        v = CH[(b // 2) % 4]
        four = sec in ('in', 'groove', 'rise', 'drop') and not (sec == 'in' and b < 2)
        if four and b < BARS - 1:
            for bt in range(4):
                mx.add('kick', mx.bar(b, bt), dkick(1.0))
            for st in (2, 6, 10, 14):
                mx.add('hats', mx.step(b, st), hat(0.45, open_=True))
            if sec != 'in':
                for st in range(0, 16, 2):
                    mx.add('hats', mx.step(b, st + 1), hat(0.18))
                mx.add('clap', mx.step(b, 4), clap(0.7))
                mx.add('clap', mx.step(b, 12), clap(0.7))
            for st in (3, 11) if b % 2 else (7,):
                mx.add('perc', mx.step(b, st), tom(N('F2') + (7 if st == 11 else 0), 0.45, decay=0.2, p=0.4))
        open_ = {'in': 0.25, 'groove': 0.5, 'rise': 0.5 + 0.5 * (b - 16) / 8, 'break': 1.0, 'drop': 1.1}[sec]
        if b >= 4 and b < BARS - 1:
            for st in range(16):
                if sec == 'in' and st % 2:
                    continue
                acc = st in ACC
                mx.add('acid', mx.step(b, st), acid(N('F2') + ACID[st], s16 * (1.6 if acc else 0.85), 0.9 if acc else 0.6,
                                                    peak=(1200 + 3500 * open_) * (1.3 if acc else 0.8), decay=0.08 + 0.08 * open_))
        if sec in ('groove', 'rise', 'drop'):
            mx.add('sub', mx.bar(b), sub(N('F2'), mx.beat * 3.9, 0.6))
        if sec in ('rise', 'drop'):
            for st in (3, 10) if b % 2 == 0 else (6,):
                mx.add('stab', mx.step(b, st), choir(v, s16 * 1.8, 0.45, 'ah', attack=0.01, release=0.2))
        if sec == 'break':
            mx.add('choir', mx.bar(b), choir(v, mx.beat * 4, 0.35, 'oo', attack=0.8, release=1.5))
            mx.add('pad', mx.bar(b), pad(v, mx.beat * 4 + 0.1, vol=0.3, cutoff=1400, attack=0.6, voices=5))
        if sec == 'drop':
            if b % 2 == 0:
                mx.add('brass', mx.bar(b), brass([m for m in v], mx.beat * 7.8, 0.45, attack=0.4))
            mx.add('pad', mx.bar(b), pad(v, mx.beat * 4 + 0.1, vol=0.25, cutoff=1800, attack=0.3, voices=5))
        if b in (22, 26):
            mx.add('fx', mx.bar(b), riser(mx.beat * 8, 0.35))
    mx.add('kick', mx.bar(BARS - 1), boom(1.0))
    mx.add('stab', mx.bar(BARS - 1), choir(CH[0], mx.beat * 2, 0.5, 'ah', attack=0.01, release=1.0))
    M = [(0, 0, 8, 'C5'), (0, 8, 8, 'Ab4'), (2, 0, 8, 'Db5'), (2, 8, 8, 'F5'), (4, 0, 8, 'F5'), (4, 8, 8, 'Db5'),
         (6, 0, 8, 'E5'), (6, 8, 8, 'G5')]
    phrase(mx, 'piano', M, 24, pn(0.55))
    phrase(mx, 'piano', M, 28, pn(0.5), transpose=12)
    finish(mx, 'ND', {
        'kick': {'rev': [('room', 0.08)]}, 'hats': {'lp': 10000, 'rev': [('room', 0.15)]},
        'clap': {'rev': [('hall', 0.25)]}, 'perc': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.2)]},
        'acid': {'sc': 0.35, 'delay': (0.75, 0.25, 0.12), 'rev': [('room', 0.15)]}, 'sub': {'lp': 250, 'sc': 0.6},
        'stab': {'delay': (0.75, 0.35, 0.25), 'rev': [('hall', 0.35)]}, 'choir': {'rev': [('big', 0.5)]},
        'pad': {'sc': 0.5, 'rev': [('big', 0.4)]}, 'brass': {'sc': 0.3, 'rev': [('hall', 0.3)]},
        'fx': {'rev': [('big', 0.4)]}, 'piano': {'lp': 4800, 'rev': [('big', 0.45)]},
    }, {'kick': -15, 'hats': -26, 'clap': -21, 'perc': -25, 'acid': -16.5, 'sub': -22, 'stab': -21, 'choir': -23,
        'pad': -26, 'brass': -23, 'fx': -28, 'piano': -19}, dict(drive=1.8, wow=0.0005))


if __name__ == '__main__':
    {'A': sA, 'B': sB, 'C': sC, 'D': sD}[sys.argv[1]]()
