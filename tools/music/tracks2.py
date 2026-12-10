"""Batch 2: six more sketches, each a style batch 1 didn't cover. Usage: python3 tracks2.py <7-12>
7  Supply Line   mid / rough     boom-bap: the felt piano chopped like an old sample, scratches, vinyl
8  Breach        loud / rough    big beat: hard breaks, growling reese bass, rock guitar, brass lead
9  Last Stand    mid -> loud     cinematic: timpani, synth brass, march snare, piano
10 Signal Fire   mid / smooth    80s synth: gated snare, sequenced bass, poly-synth chords
11 Dust Roads    mid / rough     desert groove: hand drums, plucked lute line, drone, guitar swells
12 Hearthstone   soft / smooth   3/4 waltz: fingerpicked guitar, piano, far-off industrial thuds
Original melodies, no chimes.
"""
import sys
import numpy as np
from synth import *
from tracks import finish, mel, P

N = note


# =====================================================================================================
def t7():
    BPM, BARS = 88, 28
    mx = Mix(BARS * 4 * 60 / BPM + 5, BPM)
    s16 = mx.beat / 4
    SW = 0.04
    CH = [(N('C2'), [N('Eb3'), N('G3'), N('Bb3'), N('D4')]), (N('Ab1'), [N('C3'), N('Eb3'), N('G3')]),
          (N('F1'), [N('Ab3'), N('C4'), N('Eb4'), N('G4')]), (N('G1'), [N('B2'), N('F3'), N('Ab3')])]
    MEL = [(0, 0, 4, 'G5'), (0, 4, 4, 'Eb5'), (0, 8, 8, 'D5'), (1, 0, 8, 'C5'), (1, 8, 8, 'Bb4'),
           (2, 0, 4, 'C5'), (2, 4, 4, 'Eb5'), (2, 8, 8, 'G5'), (3, 0, 12, 'F5'),
           (4, 0, 4, 'Ab5'), (4, 4, 4, 'G5'), (4, 8, 8, 'Eb5'), (5, 0, 8, 'C5'), (5, 8, 8, 'Eb5'),
           (6, 0, 6, 'D5'), (6, 6, 2, 'C5'), (6, 8, 8, 'B4'), (7, 0, 16, 'D5')]

    def t(b, st):
        return mx.step(b, st) + (SW if st % 2 else 0)

    for b in range(BARS):
        root, voic = CH[(b // 2) % 4]
        beat_on = 4 <= b < 20 or 24 <= b < 28
        # the 'sample': felt piano chords, chopped and crushed
        for st, ln, v in ((0, 6, 0.55), (6, 4, 0.4), (10, 6, 0.45)) if b % 2 == 0 else ((0, 8, 0.5), (11, 5, 0.4)):
            ch = sum(piano(m, vel=v, dur=ln * s16 * 0.95) for m in voic)
            mx.add('chop', t(b, st), crush(ch, 3, 9))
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
        if b in (7, 15, 23, 27):
            mx.add('scratch', mx.bar(b, 3), scratch(stab([N('C4'), N('G4'), N('Eb5')], 1.0), mx.beat, rate=3.0 + b % 3))
    mx.add('vinyl', 0, fire(BARS * mx.beat * 4 + 5, vol=0.5, rate=14, seed=71))
    mel(mx, 'piano', MEL, 12, P, vel=0.55)
    mel(mx, 'piano', MEL, 20, P, vel=0.45)
    mel(mx, 'brass', MEL[:9], 24, lambda m, d: brass([m - 12], d * 0.95, 0.5))
    finish(mx, '7', {
        'chop': {'lp': 3800, 'hp': 120, 'rev': [('room', 0.15)]}, 'kick': {'lp': 6000}, 'snare': {'lp': 4500, 'clip': 0.3, 'rev': [('room', 0.25)]},
        'hats': {'lp': 9000}, 'bass': {'lp': 450, 'sc': 0.2}, 'scratch': {'rev': [('room', 0.2)]},
        'vinyl': {'lp': 5000}, 'piano': {'lp': 5000, 'rev': [('hall', 0.35)]}, 'brass': {'rev': [('hall', 0.3)]},
    }, {'chop': -19, 'kick': -16, 'snare': -17, 'hats': -28, 'bass': -18, 'scratch': -22, 'vinyl': -38,
        'piano': -18, 'brass': -22}, dict(drive=1.7, wow=0.0016, hiss_db=-54))


# =====================================================================================================
def t8():
    BPM, BARS = 132, 40
    mx = Mix(BARS * 4 * 60 / BPM + 5, BPM)
    s16 = mx.beat / 4
    ROOTS = [N('D2'), N('D2'), N('Bb1'), N('C2')]
    VOIC = [[N('F3'), N('A3'), N('E4')], [N('F3'), N('A3'), N('E4')], [N('D4'), N('F4'), N('A4')], [N('E4'), N('G4'), N('D5')]]
    RIFF = [(0, 0, 3), (3, 0, 1), (4, 1, 1), (5, 1, 1), (6, 0, 2), (8, 1, 1), (9, 1, 1), (10, 0, 2), (12, 1, 1),
            (13, 1, 1), (14, 0, 2)]
    LEAD = [(0, 0, 6, 'A4'), (0, 6, 2, 'F4'), (0, 8, 8, 'D5'), (1, 0, 8, 'C5'), (1, 8, 8, 'A4'),
            (2, 0, 6, 'Bb4'), (2, 6, 2, 'C5'), (2, 8, 8, 'D5'), (3, 0, 16, 'E5')]
    ARP = [0, 1, 2, 1]
    for b in range(BARS):
        root, voic = ROOTS[b % 4], VOIC[b % 4]
        full = 4 <= b < 16 or 24 <= b < 36
        brk = 16 <= b < 24
        drums_bus = 'introdrums' if b < 4 else 'kick'
        if b < 16 or b >= 24 and b < 36:
            kk = [0, 10] if b % 2 == 0 else [0, 3, 10]
            for st in kk:
                mx.add(drums_bus, mx.step(b, st), kick(1.0))
            for st in (4, 12):
                mx.add('introdrums' if b < 4 else 'snare', mx.step(b, st), snare(1.0))
            for st in (7, 15):
                mx.add('introdrums' if b < 4 else 'snare', mx.step(b, st), snare(0.3, gated=False))
            for st in range(16):
                mx.add('introdrums' if b < 4 else 'hats', mx.step(b, st), hat(0.5 if st % 2 == 0 else 0.3, open_=(st == 6)))
            if b % 8 == 4:
                mx.add('hats', mx.bar(b), hat(0.8, open_=True))
                mx.add('kick', mx.bar(b), boom(0.7))
        # growling reese bass in 8ths, octave pops
        if not brk:
            for st in range(0, 16, 2):
                mx.add('bass', mx.step(b, st), reese(root + (12 if st in (6, 14) else 0), s16 * 1.7, 0.9,
                                                       cutoff=500 + (600 if full else 0)))
        else:
            if b % 2 == 0:
                mx.add('bass', mx.bar(b), reese(root, mx.beat * 7.8, 0.7, cutoff=400))
        if full:
            for st, muted, ln in RIFF:
                for take in (0, 1):
                    mx.add('gtr', mx.step(b, st) + 0.004 * take,
                           guitar(root + 12, ln * s16 * 0.9, 0.75 if muted else 1.0, muted=bool(muted), take=take, drive=16))
            if b % 4 == 0:
                mx.add('stab', mx.bar(b), stab([m + 12 for m in voic], 0.9))
        # C418 side: piano arpeggio counter-line in the break and second half, pad underneath
        if brk or b >= 24:
            for st in range(0, 16, 2):
                m = voic[ARP[(st // 2) % 4]] + 12
                mx.add('piano', mx.step(b, st), P(m, s16 * 3, 0.4 if brk else 0.3))
            mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1400, attack=0.5, voices=3))
        if b in (3, 23):
            mx.add('fx', mx.bar(b - 1), riser(mx.beat * 8, 0.3))
    for start in (28, 32):
        mel(mx, 'brass', LEAD, start, lambda m, d: brass([m, m - 12], d * 0.95, 0.6, attack=0.08))
    for bt in (0, 0.75, 1.5, 3):
        mx.add('stab', mx.bar(36, bt), stab([N('D3'), N('A3'), N('F4')], 1.0, dur=0.5))
        mx.add('kick', mx.bar(36, bt), boom(1.0))
    finish(mx, '8', {
        'introdrums': {'lp': 900, 'hp': 60}, 'kick': {'rev': [('room', 0.1)]}, 'snare': {'rev': [('room', 0.15)]},
        'hats': {}, 'bass': {'sc': 0.35}, 'gtr': {'sc': 0.15}, 'stab': {'rev': [('hall', 0.25)]},
        'piano': {'lp': 5000, 'rev': [('hall', 0.35)]}, 'pad': {'sc': 0.4, 'rev': [('hall', 0.3)]},
        'brass': {'rev': [('hall', 0.3)]}, 'fx': {'rev': [('hall', 0.3)]},
    }, {'introdrums': -19, 'kick': -14, 'snare': -17, 'hats': -27, 'bass': -17, 'gtr': -18, 'stab': -20,
        'piano': -20, 'pad': -26, 'brass': -19, 'fx': -27}, dict(drive=2.0, wow=0.0005))


# =====================================================================================================
def t9():
    BPM, BARS = 76, 28
    mx = Mix(BARS * 4 * 60 / BPM + 7, BPM)
    s16 = mx.beat / 4
    CH = [(N('A1'), [N('C3'), N('E3'), N('B3')]), (N('F1'), [N('A2'), N('C3'), N('E3')]),
          (N('C2'), [N('E3'), N('G3'), N('C4')]), (N('E1'), [N('D3'), N('E3'), N('G#3')])]
    MEL = [(0, 0, 8, 'E5'), (0, 8, 4, 'C5'), (0, 12, 4, 'B4'), (1, 0, 8, 'A4'), (1, 8, 8, 'C5'),
           (2, 0, 6, 'G4'), (2, 6, 2, 'A4'), (2, 8, 8, 'E5'), (3, 0, 16, 'D5'),
           (4, 0, 8, 'E5'), (4, 8, 4, 'F5'), (4, 12, 4, 'G5'), (5, 0, 8, 'A5'), (5, 8, 8, 'F5'),
           (6, 0, 6, 'E5'), (6, 6, 2, 'D5'), (6, 8, 8, 'C5'), (7, 0, 16, 'B4')]
    MARCH = [(0, 0.5), (3, 0.25), (4, 0.4), (6, 0.25), (7, 0.2), (8, 0.5), (11, 0.25), (12, 0.4), (14, 0.3), (15, 0.25)]
    for b in range(BARS):
        root, voic = CH[b % 4]
        mid = 8 <= b < 24
        full = 16 <= b < 24
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1100, attack=0.8, release=1.5, voices=3))
        mx.add('piano', mx.bar(b), P(root + 12, mx.beat * 4, 0.4))
        if mid:
            mx.add('timp', mx.step(b, 0), timpani(root + 12, 0.9))
            mx.add('timp', mx.step(b, 8), timpani(root + 12 + 7 if root + 19 < 60 else root + 12, 0.6))
            for st, v in MARCH:
                mx.add('snare', mx.step(b, st), soft_snare(v * (1.3 if full else 0.9), p=-0.2))
            mx.add('brass_lo', mx.bar(b), brass([root + 12, root + 19], mx.beat * 3.9, 0.5 if not full else 0.7, attack=0.5))
            if b % 4 == 3:
                for k in range(16):
                    mx.add('timp', mx.step(b, 8) + k * s16 / 2, timpani(root + 12, 0.2 + 0.03 * k))
        if full:
            mx.add('kick', mx.bar(b), boom(0.7))
            mx.add('brass_hi', mx.bar(b), brass([m + 12 for m in voic], mx.beat * 3.9, 0.35, attack=0.3))
    mel(mx, 'piano', MEL, 4, P, vel=0.5)
    mel(mx, 'piano', MEL, 8, P, vel=0.5)
    mel(mx, 'lead', MEL, 16, lambda m, d: brass([m, m - 12], d * 0.97, 0.7, attack=0.1, bright=3000))
    mel(mx, 'piano', MEL, 16, P, vel=0.4)
    mel(mx, 'piano', MEL[:9], 24, P, vel=0.45)
    for k in range(24):
        mx.add('timp', mx.bar(26, 2) + k * s16 / 2, timpani(N('A2'), 0.15 + 0.03 * k))
    mx.add('timp', mx.bar(27), timpani(N('A2'), 1.0))
    mx.add('kick', mx.bar(27), boom(1.0))
    finish(mx, '9', {
        'pad': {'rev': [('big', 0.4)]}, 'piano': {'lp': 5000, 'rev': [('big', 0.4)]},
        'timp': {'rev': [('big', 0.35)]}, 'snare': {'rev': [('hall', 0.3)]}, 'brass_lo': {'rev': [('big', 0.35)]},
        'brass_hi': {'rev': [('big', 0.4)]}, 'lead': {'rev': [('big', 0.35)]}, 'kick': {'rev': [('big', 0.3)]},
    }, {'pad': -25, 'piano': -18, 'timp': -17, 'snare': -24, 'brass_lo': -22, 'brass_hi': -24, 'lead': -18,
        'kick': -20}, dict(drive=1.3, wow=0.0008))


# =====================================================================================================
def t10():
    BPM, BARS = 112, 40
    mx = Mix(BARS * 4 * 60 / BPM + 5, BPM)
    s16 = mx.beat / 4
    CH = [(N('B1'), [N('D3'), N('F#3'), N('A3'), N('C#4')]), (N('G1'), [N('B2'), N('D3'), N('F#3')]),
          (N('D2'), [N('F#3'), N('A3'), N('E4')]), (N('A1'), [N('C#3'), N('E3'), N('B3')])]
    MEL = [(0, 0, 6, 'F#5'), (0, 6, 2, 'E5'), (0, 8, 8, 'D5'), (1, 0, 8, 'B4'), (1, 8, 4, 'D5'), (1, 12, 4, 'F#5'),
           (2, 0, 8, 'A5'), (2, 8, 8, 'F#5'), (3, 0, 12, 'E5'), (3, 12, 4, 'C#5'),
           (4, 0, 6, 'F#5'), (4, 6, 2, 'E5'), (4, 8, 8, 'D5'), (5, 0, 8, 'B4'), (5, 8, 4, 'D5'), (5, 12, 4, 'E5'),
           (6, 0, 8, 'F#5'), (6, 8, 8, 'A5'), (7, 0, 16, 'B5')]
    BASS = [0, 12, 0, 12, 0, 12, 7, 12]
    for b in range(BARS):
        root, voic = CH[b % 4]
        drums = 4 <= b < 20 or 24 <= b < 36
        # poly-synth chords: offbeat pulses (brass voice, short)
        if b >= 2 and b < 38:
            for bt in (0.5, 1.5, 2.5, 3.5) if drums else (0,):
                d = mx.beat * (0.4 if drums else 3.8)
                mx.add('poly', mx.bar(b, bt), brass([m + 12 for m in voic], d, 0.4, attack=0.01 if drums else 0.6, bright=3500))
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1500, attack=0.5, voices=3))
        if b >= 4 and b < 38:
            for i, iv in enumerate(BASS):
                mx.add('bass', mx.bar(b, i * 0.5), synth_pluck(root + 12 + iv, mx.beat * 0.45, 0.9, 0.7 if drums else 0.3, 'saw'))
        if drums:
            for q in range(4):
                mx.add('kick', mx.bar(b, q), kick(0.9, punch=0.8))
            for st in (4, 12):
                mx.add('snare', mx.step(b, st), snare(1.0))
            for st in range(0, 16, 2):
                mx.add('hats', mx.step(b, st), hat(0.35, p=0.3))
            if b % 4 == 3:
                for i, st in enumerate((12, 13, 14, 15)):
                    mx.add('snare', mx.step(b, st), tom(N('A3') - 4 * i, 0.6))
        # arp, 16ths, mid-section only
        if 12 <= b < 20 or 28 <= b < 36:
            arp = voic + [voic[0] + 12]
            for st in range(16):
                mx.add('arp', mx.step(b, st), synth_pluck(arp[st % len(arp)] + 24, s16 * 0.8, 0.35, 0.5, 'square',
                                                        p=-0.5 if st % 2 else 0.5))
    mel(mx, 'piano', MEL, 4, P, vel=0.5)
    mel(mx, 'lead', MEL, 12, lambda m, d: lead(m, d * 0.95, 0.5, vib=0.2))
    mel(mx, 'piano', MEL, 20, P, vel=0.5)
    mel(mx, 'lead', MEL, 28, lambda m, d: lead(m, d * 0.95, 0.5, vib=0.2))
    mel(mx, 'piano', MEL, 28, P, vel=0.4, transpose=-12)
    mel(mx, 'piano', MEL[:9], 36, P, vel=0.45)
    finish(mx, '10', {
        'poly': {'sc': 0.3, 'rev': [('hall', 0.3)]}, 'pad': {'sc': 0.4, 'rev': [('hall', 0.35)]},
        'bass': {'sc': 0.3}, 'kick': {}, 'snare': {'rev': [('room', 0.15)]}, 'hats': {'lp': 10000},
        'arp': {'delay': (0.75, 0.35, 0.3), 'rev': [('hall', 0.25)]}, 'lead': {'delay': (0.75, 0.3, 0.25), 'rev': [('hall', 0.3)]},
        'piano': {'lp': 5000, 'rev': [('hall', 0.4)]},
    }, {'poly': -23, 'pad': -26, 'bass': -19, 'kick': -16, 'snare': -17, 'hats': -29, 'arp': -26, 'lead': -20,
        'piano': -18}, dict(drive=1.4, wow=0.0010))


# =====================================================================================================
def t11():
    BPM, BARS = 100, 32
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    CH = [(N('E1'), [N('E3'), N('G#3'), N('B3')]), (N('F1'), [N('F3'), N('A3'), N('C4')]),
          (N('D2'), [N('F3'), N('A3'), N('D4')]), (N('E1'), [N('E3'), N('G#3'), N('D4')])]
    MOT = [(0, 0, 2, 'E4'), (0, 2, 2, 'F4'), (0, 4, 4, 'G#4'), (0, 8, 2, 'A4'), (0, 10, 2, 'G#4'), (0, 12, 4, 'F4'),
           (1, 0, 8, 'E4'), (1, 8, 2, 'B4'), (1, 10, 2, 'C5'), (1, 12, 4, 'B4'),
           (2, 0, 4, 'A4'), (2, 4, 4, 'G#4'), (2, 8, 4, 'F4'), (2, 12, 4, 'G#4'), (3, 0, 16, 'E4')]
    HAND = [(0, 'D', 0.9), (3, 'T', 0.5), (4, 'T', 0.6), (6, 'D', 0.7), (8, 'T', 0.6), (10, 'D', 0.8), (12, 'T', 0.6),
            (14, 'T', 0.4), (15, 'T', 0.3)]
    mx.add('drone', 0, drone(N('E2'), BARS * mx.beat * 4 + 5, vol=0.4, grit=0.2))
    for b in range(BARS):
        root, voic = CH[b % 4]
        hands = b >= 4
        back = 12 <= b < 24 or b >= 28
        if hands:
            for st, kind, v in HAND:
                mx.add('hand', mx.step(b, st), doum(v, p=-0.2) if kind == 'D' else tek(v, p=0.3))
            for st in range(16):
                mx.add('hand', mx.step(b, st), shaker(0.2 if st % 2 else 0.3, p=-0.4))
        if b >= 4 and not (24 <= b < 28):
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
    oud = lambda m, d: pluck(m, d + 0.2, 0.8, bright=0.75, damp=0.993, p=-0.25)
    for start in (0, 8, 16, 20, 28):
        mel(mx, 'oud', MOT, start, oud)
        mel(mx, 'oud', MOT, start + 4, oud, transpose=12 if start >= 16 else 0)
    mel(mx, 'lead', MOT, 16, lambda m, d: lead(m + 12, d * 0.95, 0.45, vib=0.08))
    mel(mx, 'lead', MOT, 20, lambda m, d: lead(m + 12, d * 0.95, 0.45, vib=0.08))
    mel(mx, 'piano', MOT, 24, P, vel=0.5, transpose=12)
    finish(mx, '11', {
        'drone': {'lp': 900}, 'hand': {'rev': [('room', 0.2), ('hall', 0.1)]}, 'piano': {'lp': 5000, 'rev': [('hall', 0.35)]},
        'kick': {'rev': [('room', 0.1)]}, 'snare': {'rev': [('room', 0.2)]}, 'bass': {'sc': 0.3},
        'gtr': {'rev': [('big', 0.4)]}, 'oud': {'rev': [('hall', 0.25)]}, 'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]},
    }, {'drone': -24, 'hand': -19, 'piano': -21, 'kick': -16, 'snare': -18, 'bass': -19, 'gtr': -23, 'oud': -18,
        'lead': -22}, dict(drive=1.6, wow=0.0010))


# =====================================================================================================
def t12():
    BPM, BARS = 132, 48           # 3/4 time
    mx = Mix(BARS * 3 * 60 / BPM + 7, BPM)
    beat = mx.beat
    s16 = beat / 4

    def T(b, st):                 # 12 sixteenths per bar
        return (b * 3) * beat + st * s16

    CH = [(N('G2'), [N('B3'), N('D4')]), (N('E2'), [N('G3'), N('D4')]), (N('C3'), [N('E3'), N('B3')]), (N('D2'), [N('F#3'), N('A3')])]
    MEL = [(0, 0, 4, 'B4'), (0, 4, 4, 'D5'), (0, 8, 4, 'G5'), (1, 0, 8, 'F#5'), (1, 8, 4, 'E5'),
           (2, 0, 4, 'D5'), (2, 4, 4, 'E5'), (2, 8, 4, 'B4'), (3, 0, 12, 'A4'),
           (4, 0, 4, 'B4'), (4, 4, 4, 'D5'), (4, 8, 4, 'A5'), (5, 0, 8, 'G5'), (5, 8, 4, 'E5'),
           (6, 0, 4, 'E5'), (6, 4, 4, 'F#5'), (6, 8, 4, 'D5'), (7, 0, 12, 'D5')]

    def melody(start, bus, fn, transpose=0):
        for bo, st, ln, nm in MEL:
            mx.add(bus, T(start + bo, st), fn(N(nm) + transpose, ln * s16), jitter=0.006)

    for b in range(BARS):
        root, (a, c) = CH[(b // 2) % 4] if b < 47 else CH[0]
        # fingerpicking: bass on 1, chord tones on the 8ths
        pattern = [(0, root), (2, a), (4, c), (6, a + 12), (8, c), (10, a)]
        for st, m in pattern:
            mx.add('gtr', T(b, st), pluck(m, s16 * 6, 0.7 if st == 0 else 0.45, bright=0.45, damp=0.997,
                                          p=-0.3 if st == 0 else 0.3), jitter=0.008)
        if b >= 8:
            mx.add('pad', T(b, 0), pad([a, c, root + 12], beat * 3 + 0.1, vol=0.25, cutoff=1000, attack=0.6, voices=3))
        if 16 <= b < 40:
            mx.add('perc', T(b, 4), soft_snare(0.25, p=0.2))
            mx.add('perc', T(b, 8), soft_snare(0.2, p=0.2))
            mx.add('kick', T(b, 0), soft_kick(0.6))
            mx.add('bass', T(b, 0), sub(root, beat * 2.8, 0.7))
        # the far-off war: thuds and clanks from over the hills
        if b % 4 == 0 and 8 <= b < 44:
            mx.add('far', T(b, 0), tom(N('D1'), 1.0, decay=0.8))
            mx.add('far', T(b, 0) + 0.02, boom(0.6))
            mx.add('far', T(b, 6), anvil(N('A4'), 0.4, p=0.6))
    melody(8, 'piano', lambda m, d: P(m, d, 0.5))
    melody(16, 'piano', lambda m, d: P(m, d, 0.5))
    melody(24, 'piano', lambda m, d: P(m, d, 0.5))
    melody(24, 'brass', lambda m, d: brass([m - 12], d * 0.95, 0.4, attack=0.25))
    melody(32, 'piano', lambda m, d: P(m, d, 0.45), transpose=12)
    melody(40, 'piano', lambda m, d: P(m, d, 0.45))
    finish(mx, '12', {
        'gtr': {'rev': [('hall', 0.3)]}, 'pad': {'rev': [('big', 0.4)]}, 'perc': {'rev': [('hall', 0.25)]},
        'kick': {'lp': 3000}, 'bass': {'lp': 400}, 'far': {'lp': 1200, 'rev': [('big', 0.7)]},
        'piano': {'lp': 5000, 'rev': [('big', 0.4)]}, 'brass': {'rev': [('big', 0.35)]},
    }, {'gtr': -19, 'pad': -27, 'perc': -27, 'kick': -22, 'bass': -21, 'far': -24, 'piano': -18, 'brass': -24},
        dict(drive=1.3, wow=0.0014, hiss_db=-56))


if __name__ == '__main__':
    {'7': t7, '8': t8, '9': t9, '10': t10, '11': t11, '12': t12}[sys.argv[1]]()
