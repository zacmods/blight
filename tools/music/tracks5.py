"""Batch 5: four night tracks, four day tracks (two of them layered: a calm part plus a battle layer that the game
fades in when fighting starts), and short cues. Usage: python3 tracks5.py <26-33 | cues>
26 Embers       Hearth night     felt piano, low cello-like brass, brushes, fireplace, soft choir
27 Hollow Moon  Blight night     drone, out-of-tune piano, ticking pluck ostinato, heartbeat, low choir and brass
28 Sentry       shared night     clock, low pulse, distant guitar; a slow beat and electric piano join later
29 Ashfall      shared night     dark trip-hop: electric piano, choir, guitar swell, low brass
30 Kiln         Hearth, layered  calm: piano, pad, far anvils, bellows | battle: drums, riff, bass, brass, lead guitar
31 Mycelium     Blight, layered  calm: detuned piano, drone, clicks, choir | battle: half-time drums, growl bass, stabs
32 Iron Rain    shared, loud     big-beat industrial: breaks, growl bass, guitar riff, brass, lead guitar
33 Cold Front   shared groove    dark funk: swung break, bass, wah guitar, electric piano, crushed brass stabs
cues            nightfall, daybreak, superweapon ready, enemy superweapon, under attack (3-7 s each)
"""
import sys
import numpy as np
from synth import *
from tracks import finish, P
from tracks3 import sections, phrase, pn, br

N = note
LAYER_CALM = None  # set per layered track


def T(m, d):
    return lead_gtr(m, d * 0.95, 0.6)


# =====================================================================================================
def t26():
    BPM, BARS = 70, 48
    mx = Mix(BARS * 4 * 60 / BPM + 7, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 24, 'A'), (24, 32, 'B'), (32, 36, 'brk'), (36, 44, 'A2'), (44, 48, 'out')])
    CHA = [(N('A1'), [N('C3'), N('E3'), N('G3'), N('B3')]), (N('F1'), [N('A2'), N('C3'), N('E3')]),
           (N('D2'), [N('F3'), N('A3'), N('C4'), N('E4')]), (N('E1'), [N('D3'), N('E3'), N('A3')])]
    CHB = [(N('C2'), [N('E3'), N('G3'), N('B3')]), (N('E1'), [N('D3'), N('G3'), N('B3')]),
           (N('F1'), [N('A2'), N('C3'), N('E3')]), (N('E1'), [N('D3'), N('G#3'), N('B3')])]
    MA = [(0, 0, 8, 'E5'), (0, 8, 4, 'D5'), (0, 12, 4, 'C5'), (1, 0, 8, 'A4'), (1, 8, 8, 'C5'),
          (2, 0, 6, 'D5'), (2, 6, 2, 'C5'), (2, 8, 8, 'A4'), (3, 0, 16, 'B4'),
          (4, 0, 8, 'E5'), (4, 8, 4, 'G5'), (4, 12, 4, 'E5'), (5, 0, 8, 'F5'), (5, 8, 8, 'C5'),
          (6, 0, 6, 'D5'), (6, 6, 2, 'E5'), (6, 8, 8, 'F5'), (7, 0, 16, 'E5')]
    MB = [(0, 0, 8, 'G4'), (0, 8, 8, 'B4'), (1, 0, 8, 'D5'), (1, 8, 8, 'B4'), (2, 0, 8, 'C5'), (2, 8, 8, 'A4'), (3, 0, 16, 'G#4')]
    mx.add('fire', 0, fire(BARS * mx.beat * 4 + 7, vol=0.5, rate=6, seed=101))
    for b in range(BARS):
        sec = S(b)
        root, voic = (CHB if sec == 'B' else CHA)[b % 4] if b < 47 else CHA[0]
        mx.add('piano', mx.bar(b), P(root + 12, mx.beat * 4, 0.42))
        picks = [(4, voic[-1]), (8, voic[0]), (12, voic[1])] if b % 2 == 0 else [(6, voic[1]), (10, voic[-1]), (14, voic[0])]
        for st, m in picks:
            mx.add('piano', mx.step(b, st), P(m + 12, (16 - st) * s16, 0.28))
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.28, cutoff=900, attack=1.0, release=1.5, voices=3))
        if sec in ('A', 'B', 'A2'):
            mx.add('cello', mx.bar(b), brass([root + 12], mx.beat * 3.9, 0.45, attack=0.5, bright=900))
        if (sec == 'A' and b >= 12) or sec in ('B', 'A2'):
            for st, v in ((0, 0.6), (10, 0.45)):
                mx.add('kick', mx.step(b, st), soft_kick(v))
            mx.add('snare', mx.step(b, 8), soft_snare(0.4))
            for st in range(0, 16, 2):
                mx.add('hats', mx.step(b, st), shaker(0.18 if st % 4 == 0 else 0.1, p=0.3))
        if sec == 'B':
            mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.26, 'oh', attack=1.0, release=1.3))
    phrase(mx, 'piano', MA[:9], 4, pn(0.45))
    phrase(mx, 'piano', MA, 12, pn(0.5))
    for s_ in (24, 28):
        phrase(mx, 'piano', MB, s_, pn(0.5))
    phrase(mx, 'piano', MA[:9], 32, pn(0.45), transpose=12)
    phrase(mx, 'piano', MA, 36, pn(0.5))
    phrase(mx, 'cello', MA, 36, lambda m, d: brass([m - 12], d * 0.95, 0.35, attack=0.3, bright=1100))
    phrase(mx, 'piano', MA[:9], 44, pn(0.42))
    finish(mx, '26', {
        'fire': {'lp': 4000, 'rev': [('room', 0.3)]}, 'piano': {'lp': 4500, 'rev': [('big', 0.4)]},
        'pad': {'rev': [('big', 0.4)]}, 'cello': {'rev': [('big', 0.35)]}, 'kick': {'lp': 3000, 'rev': [('room', 0.15)]},
        'snare': {'lp': 6000, 'rev': [('hall', 0.3)]}, 'hats': {'lp': 8000, 'rev': [('room', 0.2)]},
        'choir': {'rev': [('big', 0.45)]},
    }, {'fire': -34, 'piano': -18, 'pad': -27, 'cello': -22, 'kick': -22, 'snare': -25, 'hats': -31, 'choir': -25},
        dict(drive=1.3, wow=0.0016, hiss_db=-56))


# =====================================================================================================
def t27():
    BPM, BARS = 64, 40
    mx = Mix(BARS * 4 * 60 / BPM + 8, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 16, 'A'), (16, 24, 'B'), (24, 32, 'A2'), (32, 40, 'out')])
    CHA = [(N('F1'), [N('Ab3'), N('C4'), N('F4')]), (N('Gb1'), [N('Bb3'), N('Db4'), N('Gb4')]),
           (N('F1'), [N('Ab3'), N('C4'), N('F4')]), (N('Eb1'), [N('Gb3'), N('Bb3'), N('Eb4')])]
    CHB = [(N('Db1'), [N('F3'), N('Ab3'), N('Db4')]), (N('C1'), [N('E3'), N('G3'), N('C4')])] * 2
    MA = [(0, 0, 8, 'C5'), (0, 8, 8, 'Ab4'), (1, 0, 8, 'Gb4'), (1, 8, 8, 'F4'), (2, 0, 8, 'Ab4'), (2, 8, 8, 'C5'), (3, 0, 16, 'Bb4')]
    MB = [(0, 0, 8, 'F4'), (0, 8, 8, 'Ab4'), (1, 0, 16, 'G4'), (2, 0, 8, 'F4'), (2, 8, 8, 'Db5'), (3, 0, 16, 'E4')]
    mx.add('drone', 0, drone(N('F1'), BARS * mx.beat * 4 + 8, vol=0.5, grit=0.3))
    for b in range(BARS):
        sec = S(b)
        root, voic = (CHB if sec == 'B' else CHA)[b % 4] if b < 39 else CHA[0]
        mx.add('piano', mx.bar(b), P(root + 24 - 0.1, mx.beat * 4, 0.42))
        if sec in ('intro', 'out', 'A'):
            for st, m in ((6, voic[-1]), (12, voic[0])) if b % 2 == 0 else ((9, voic[1]),):
                mx.add('piano', mx.step(b, st), P(m + 12 - 0.12, (16 - st) * s16, 0.3))
        for _ in range(1 + b % 3):
            mx.add('click', mx.step(b, int(rng.integers(0, 16))), sculk_click(rng.uniform(0.15, 0.35), p=rng.uniform(-0.8, 0.8)))
        if sec in ('A', 'B', 'A2'):
            for st in range(0, 16, 2):   # the ticking ostinato
                m = voic[(st // 2) % len(voic)] - 12 - 0.1
                mx.add('tick', mx.step(b, st), pluck(m, s16 * 1.2, 0.4 if st % 8 == 0 else 0.28, bright=0.25, damp=0.99, p=0.35))
            mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.28, 'oo', attack=1.0, release=1.5))
            if b % 2 == 0:
                mx.add('heart', mx.bar(b), soft_kick(0.6))
                mx.add('heart', mx.bar(b, 0.4), soft_kick(0.42))
            mx.add('bass', mx.bar(b), sub(root + 12, mx.beat * 3.8, 0.7))
        if sec in ('B', 'A2'):
            mx.add('tom', mx.step(b, 0), tom(N('F1') + 2, 0.9, decay=0.7))
            mx.add('tom', mx.step(b, 8), tom(N('F1') + 2, 0.6, decay=0.6))
            mx.add('brass', mx.bar(b), brass([root + 12, root + 19], mx.beat * 3.9, 0.45, attack=0.6))
        if b % 8 == 4:
            mx.add('metal', mx.bar(b), noise_sweep(mx.beat * 4, 0.3, 150, 1500, rising=(b % 16 == 4)))
    phrase(mx, 'piano', MA, 4, lambda m, d: P(m - 0.1, d + 0.1, 0.5))
    for s_ in (8, 12):
        phrase(mx, 'piano', MA, s_, lambda m, d: P(m - 0.1, d + 0.1, 0.5))
    for s_ in (16, 20):
        phrase(mx, 'lead', MB, s_, br(0.55, attack=0.25))
    for s_ in (24, 28):
        phrase(mx, 'piano', MA, s_, lambda m, d: P(m - 0.12, d + 0.1, 0.5), transpose=12)
    phrase(mx, 'piano', MA, 32, lambda m, d: P(m - 0.12, d + 0.1, 0.42))
    finish(mx, '27', {
        'drone': {'lp': 600}, 'piano': {'lp': 4000, 'rev': [('big', 0.45)]}, 'click': {'rev': [('big', 0.4)]},
        'tick': {'lp': 3000, 'delay': (0.75, 0.3, 0.2), 'rev': [('big', 0.3)]}, 'choir': {'rev': [('big', 0.5)]},
        'heart': {'lp': 2500, 'rev': [('room', 0.1)]}, 'bass': {'lp': 400}, 'tom': {'lp': 2500, 'rev': [('big', 0.35)]},
        'brass': {'rev': [('big', 0.4)]}, 'metal': {'rev': [('big', 0.45)]}, 'lead': {'rev': [('big', 0.4)]},
    }, {'drone': -22, 'piano': -18, 'click': -27, 'tick': -24, 'choir': -23, 'heart': -20, 'bass': -21, 'tom': -20,
        'brass': -23, 'metal': -27, 'lead': -19}, dict(drive=1.5, wow=0.0010, hiss_db=-58))


# =====================================================================================================
def t28():
    BPM, BARS = 76, 48
    mx = Mix(BARS * 4 * 60 / BPM + 7, BPM)
    s16 = mx.beat / 4
    SW = 0.035
    S = sections([(0, 8, 'intro'), (8, 16, 'A'), (16, 32, 'A1'), (32, 40, 'B'), (40, 48, 'out')])
    CHA = [(N('C#2'), [N('E3'), N('G#3'), N('B3'), N('D#4')]), (N('A1'), [N('E3'), N('G#3'), N('C#4')]),
           (N('F#1'), [N('A3'), N('C#4'), N('E4'), N('G#4')]), (N('G#1'), [N('C#4'), N('D#4'), N('F#4')])]
    CHB = [(N('A1'), [N('C#4'), N('E4'), N('G#4')]), (N('G#1'), [N('B3'), N('D#4'), N('F#4')]),
           (N('F#1'), [N('A3'), N('C#4'), N('E4')]), (N('G#1'), [N('C4'), N('D#4'), N('F#4')])]
    MA = [(0, 0, 6, 'G#4'), (0, 6, 2, 'B4'), (0, 8, 8, 'C#5'), (1, 0, 8, 'E5'), (1, 8, 8, 'C#5'),
          (2, 0, 6, 'A4'), (2, 6, 2, 'B4'), (2, 8, 8, 'C#5'), (3, 0, 12, 'D#5'), (3, 12, 4, 'C#5')]
    MB = [(0, 0, 8, 'E5'), (0, 8, 8, 'C#5'), (1, 0, 8, 'D#5'), (1, 8, 8, 'B4'), (2, 0, 8, 'C#5'), (2, 8, 8, 'A4'), (3, 0, 16, 'C5')]

    def t(b, st):
        return mx.step(b, st) + (SW if st % 2 else 0)

    for b in range(BARS):
        sec = S(b)
        root, voic = (CHB if sec == 'B' else CHA)[b % 4] if b < 47 else CHA[0]
        beat_on = sec in ('A1', 'B')
        for st in range(16):
            mx.add('tick', mx.step(b, st), hat(0.22 if st % 4 == 0 else 0.1, p=0.5 if st % 2 else -0.5))
        mx.add('piano', mx.bar(b), P(root + 12, mx.beat * 4, 0.4))
        if b >= 4 and b < 46:
            for st in range(0, 16, 4):
                mx.add('bass', mx.step(b, st), sub(root + 12, s16 * 3, 0.75 if st == 0 else 0.55))
        if sec in ('A', 'A1', 'B') and b % 2 == 0:
            for take in (0, 1):
                mx.add('gtr', mx.bar(b) + 0.01 * take, swell(root + 24, mx.beat * 7.5, 0.5, take, attack=mx.beat * 3))
        if beat_on:
            for st, v in ((0, 0.9), (7, 0.55), (10, 0.8)):
                mx.add('kick', t(b, st), soft_kick(v))
            for st in (4, 12):
                mx.add('snare', t(b, st), snare(0.55, gated=False))
                mx.add('snare', t(b, st), soft_snare(0.45))
            for st, ln in ((0, 10), (10, 6)):
                for i, m in enumerate(voic):
                    mx.add('ep', t(b, st) + i * 0.012, epiano(m, 0.4 if st == 0 else 0.3, ln * s16, p=-0.25 + 0.15 * i))
        if sec == 'B':
            mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.28, 'ah', attack=0.8, release=1.2))
    phrase(mx, 'piano', MA, 4, pn(0.5))
    phrase(mx, 'piano', MA, 12, pn(0.5))
    for s_ in (20, 24, 28):
        phrase(mx, 'piano', MA, s_, pn(0.5), swing=SW)
    for s_ in (32, 36):
        phrase(mx, 'piano', MB, s_, pn(0.5), swing=SW)
    phrase(mx, 'piano', MA, 40, pn(0.45))
    finish(mx, '28', {
        'tick': {'lp': 9000, 'rev': [('room', 0.2)]}, 'piano': {'lp': 4500, 'rev': [('big', 0.4)]},
        'bass': {'lp': 400}, 'gtr': {'rev': [('big', 0.45)]}, 'kick': {'lp': 4000, 'rev': [('room', 0.12)]},
        'snare': {'lp': 6000, 'clip': 0.4, 'rev': [('room', 0.2), ('hall', 0.1)]}, 'ep': {'rev': [('hall', 0.3)]},
        'choir': {'rev': [('big', 0.45)]},
    }, {'tick': -33, 'piano': -18, 'bass': -20, 'gtr': -23, 'kick': -18, 'snare': -21, 'ep': -22, 'choir': -25},
        dict(drive=1.5, wow=0.0014, hiss_db=-56))


# =====================================================================================================
def t29():
    BPM, BARS = 82, 52
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    SW = 0.04
    S = sections([(0, 4, 'intro'), (4, 20, 'A'), (20, 28, 'B'), (28, 32, 'brk'), (32, 48, 'A2'), (48, 52, 'out')])
    CHA = [(N('Bb0'), [N('Db3'), N('F3'), N('Ab3'), N('C4')]), (N('Gb1'), [N('F3'), N('Bb3'), N('Db4')]),
           (N('Eb1'), [N('Gb3'), N('Bb3'), N('Db4'), N('F4')]), (N('F1'), [N('A3'), N('Eb4'), N('Gb4')])]
    CHB = [(N('Db1'), [N('F3'), N('Ab3'), N('C4')]), (N('C1'), [N('Eb3'), N('Gb3'), N('Bb3')]),
           (N('Gb1'), [N('F3'), N('Bb3'), N('Db4')]), (N('F1'), [N('A3'), N('Eb4')])]
    MA = [(0, 0, 4, 'F5'), (0, 4, 4, 'Db5'), (0, 8, 8, 'C5'), (1, 0, 8, 'Bb4'), (1, 8, 8, 'F4'),
          (2, 0, 8, 'Gb4'), (2, 8, 8, 'Bb4'), (3, 0, 16, 'A4'), (4, 0, 4, 'F5'), (4, 4, 4, 'Ab5'), (4, 8, 8, 'Gb5'),
          (5, 0, 8, 'F5'), (5, 8, 8, 'Db5'), (6, 0, 8, 'Eb5'), (6, 8, 8, 'Gb5'), (7, 0, 16, 'F5')]
    MB = [(0, 0, 8, 'Ab4'), (0, 8, 8, 'C5'), (1, 0, 8, 'Bb4'), (1, 8, 8, 'Gb4'), (2, 0, 8, 'F4'), (2, 8, 8, 'Db5'), (3, 0, 16, 'C5')]

    def t(b, st):
        return mx.step(b, st) + (SW if st % 2 else 0)

    for b in range(BARS):
        sec = S(b)
        root, voic = (CHB if sec == 'B' else CHA)[b % 4] if b < 51 else CHA[0]
        beat_on = sec in ('A', 'B', 'A2')
        for st, ln in ((0, 10), (10, 6)) if b < 51 else ((0, 16),):
            for i, m in enumerate(voic):
                mx.add('ep', t(b, st) + i * 0.012, epiano(m, 0.42 if st == 0 else 0.3, ln * s16, p=-0.25 + 0.15 * i))
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.28, cutoff=850, attack=0.8, release=1.5, voices=3))
        if beat_on:
            for st, v in ((0, 0.95), (7, 0.6), (10, 0.85)):
                mx.add('kick', t(b, st), kick(v, punch=0.6))
            for st in (4, 12):
                mx.add('snare', t(b, st), snare(0.6, gated=False))
                mx.add('snare', t(b, st), soft_snare(0.45))
            for st in range(0, 16, 2):
                mx.add('hats', t(b, st), hat(0.22, p=0.3))
            mx.add('bass', t(b, 0), sub(root + 12, mx.beat * 1.7, 0.8))
            mx.add('bass', t(b, 7), sub(root + 12, mx.beat * 0.4, 0.55))
            mx.add('bass', t(b, 10), sub(root + 12 + (7 if b % 2 else 12), mx.beat * 1.4, 0.65))
        if sec in ('B', 'brk'):
            mx.add('choir', mx.bar(b), choir(voic[:3], mx.beat * 4, 0.28, 'oo', attack=0.8, release=1.2))
        if sec == 'B' and b % 2 == 0:
            for take in (0, 1):
                mx.add('gtr', mx.bar(b) + 0.01 * take, swell(root + 24, mx.beat * 7.5, 0.5, take, attack=mx.beat * 2))
    mx.add('vinyl', 0, fire(BARS * mx.beat * 4 + 6, vol=0.5, rate=10, seed=111))
    phrase(mx, 'piano', MA, 12, pn(0.5), swing=SW)
    for s_ in (20, 24):
        phrase(mx, 'piano', MB, s_, pn(0.5), swing=SW)
    phrase(mx, 'piano', MA, 32, pn(0.5), swing=SW)
    phrase(mx, 'piano', MA, 40, pn(0.45), swing=SW)
    phrase(mx, 'brass', MA, 40, lambda m, d: brass([m - 12], d * 0.95, 0.45, attack=0.2), swing=SW)
    finish(mx, '29', {
        'ep': {'rev': [('hall', 0.3)]}, 'pad': {'rev': [('big', 0.4)]}, 'kick': {'lp': 5000, 'rev': [('room', 0.12)]},
        'snare': {'lp': 5000, 'clip': 0.35, 'rev': [('room', 0.2), ('hall', 0.1)]}, 'hats': {'lp': 8000},
        'bass': {'lp': 450, 'sc': 0.2}, 'choir': {'rev': [('big', 0.45)]}, 'gtr': {'rev': [('big', 0.45)]},
        'vinyl': {'lp': 5000}, 'piano': {'lp': 4500, 'rev': [('big', 0.4)]}, 'brass': {'rev': [('hall', 0.3)]},
    }, {'ep': -20, 'pad': -27, 'kick': -16, 'snare': -19, 'hats': -30, 'bass': -18, 'choir': -24, 'gtr': -23,
        'vinyl': -38, 'piano': -18, 'brass': -23}, dict(drive=1.5, wow=0.0016, hiss_db=-55))


# =====================================================================================================
def layered(name, BPM, CHA, CHB, MA, MB, blight):
    """Shared body for the two layered tracks: a complete calm piece, plus a battle layer in sync."""
    BARS = 72
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 24, 'A'), (24, 32, 'B'), (32, 40, 'brk'), (40, 56, 'A2'), (56, 64, 'B2'), (64, 72, 'out')])
    det = -0.1 if blight else 0.0
    FIG = [0, 3, 6, 8, 10, 13]
    if blight:
        mx.add('drone', 0, drone(N('B1'), BARS * mx.beat * 4 + 6, vol=0.45, grit=0.3))
    for b in range(BARS):
        sec = S(b)
        bsec = sec in ('B', 'B2')
        root, voic = (CHB if bsec else CHA)[b % 4] if b < 71 else CHA[0]
        busy = sec in ('A', 'A2') or bsec
        # ---------------- calm part (always playing)
        mx.add('piano', mx.bar(b), P(root + 12 + det, mx.beat * 4, 0.42))
        if busy:
            tones = [root + 19] + voic + [voic[0] + 12]
            for k, st in enumerate(FIG):
                mx.add('piano', mx.step(b, st), P(tones[(k + b) % len(tones)] + det, (16 - st) * s16, 0.28))
        else:
            picks = [(4, voic[-1]), (8, voic[0]), (12, voic[1])] if b % 2 == 0 else [(6, voic[1]), (10, voic[-1]), (14, voic[0])]
            for st, m in picks:
                mx.add('piano', mx.step(b, st), P(m + 12 + det, (16 - st) * s16, 0.3))
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=900 if blight else 1200, attack=0.7,
                                     release=1.3, spread=0.03 if blight else 0.012, voices=3))
        if bsec:
            mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.28, 'oo' if blight else 'ah', attack=0.8, release=1.2))
        if blight:
            for _ in range(2 + b % 3):
                mx.add('click', mx.step(b, int(rng.integers(0, 16))), sculk_click(rng.uniform(0.15, 0.4), p=rng.uniform(-0.8, 0.8)))
            if not busy and b >= 2:
                mx.add('heart', mx.bar(b), soft_kick(0.55))
                mx.add('heart', mx.bar(b, 0.4), soft_kick(0.38))
        else:
            if b % 4 == 0:
                mx.add('bellows', mx.bar(b), noise_sweep(mx.beat * 4, 0.3, 90, 600, rising=True))
            if busy and b % 2 == 1:
                mx.add('farmetal', mx.step(b, 12), anvil(N('G4'), 0.4, p=0.5))
        # ---------------- battle layer
        if busy:
            if bsec:
                for st in (0, 7, 10):
                    mx.add('kick', mx.step(b, st), kick(1.0))
                mx.add('snare', mx.step(b, 8), snare(1.0))
                for st in range(0, 16, 2):
                    mx.add('hats', mx.step(b, st), hat(0.35))
                for take in (0, 1):
                    mx.add('gtr', mx.bar(b) + 0.004 * take, guitar(root + 12, mx.beat * 3.85, 0.85, take=take, drive=17))
                mx.add('brass_lo', mx.bar(b), brass([root + 12, root + 19], mx.beat * 3.9, 0.5, attack=0.4))
                if sec == 'B2' and b % 2 == 0:
                    mx.add('stab', mx.bar(b), stab([m + 12 for m in voic], 0.85, cutoff=3000))
            else:
                kicks = [0, 6, 10] if blight else [0, 4, 8, 12]
                for st in kicks:
                    mx.add('kick', mx.step(b, st), kick(1.0 if st == 0 else 0.85))
                for st in ((8,) if blight else (4, 12)):
                    mx.add('snare', mx.step(b, st), snare(1.0))
                for st in range(0, 16, 2):
                    mx.add('hats', mx.step(b, st), hat(0.4 if st % 4 == 0 else 0.25))
                if blight:
                    for st, iv in ((0, 0), (2, 0), (4, 1), (6, 0), (8, 0), (10, 0), (11, 6), (14, 0)):
                        mx.add('bass', mx.step(b, st), reese(root + 12 + iv, s16 * 1.7, 0.85, cutoff=850))
                    for st, iv in ((0, 0), (11, 6)):
                        for take in (0, 1):
                            mx.add('gtr', mx.step(b, st) + 0.004 * take, guitar(root + 24 + iv, s16 * 3, 1.0, take=take, drive=18))
                    for st in (3, 9, 13):
                        mx.add('machine', mx.step(b, st), anvil(N('C#4'), 0.4, p=0.4 if st % 2 else -0.4))
                else:
                    for st, muted, ln in ((0, 0, 3), (3, 1, 1), (4, 1, 1), (6, 0, 2), (8, 1, 1), (9, 1, 1), (10, 0, 2),
                                          (12, 1, 1), (13, 1, 1), (14, 0, 2)):
                        for take in (0, 1):
                            mx.add('gtr', mx.step(b, st) + 0.004 * take,
                                   guitar(root + 12, ln * s16 * 0.9, 0.75 if muted else 1.0, muted=bool(muted), take=take, drive=15))
                        mx.add('bass', mx.step(b, st), bass(root + 12, ln * s16 * 0.85, 0.85 if not muted else 0.65, bright=0.7))
                    if b % 2 == 0:
                        mx.add('stab', mx.bar(b), stab([m + 12 for m in voic[:3]], 0.85))
                if b % 8 == 7:
                    for st in (12, 13, 14, 15):
                        mx.add('snare', mx.step(b, st), snare(0.4 + 0.1 * (st - 12), gated=False))
        else:
            # the battle layer still has something in the quiet sections: a low pulse and a few toms
            mx.add('tom', mx.step(b, 0), tom(root + 12, 0.8, decay=0.5))
            mx.add('tom', mx.step(b, 10), tom(root + 12, 0.5, decay=0.4))
            for st in range(0, 16, 4):
                for take in (0, 1):
                    mx.add('gtr', mx.step(b, st) + 0.004 * take, guitar(root + 12, s16 * 0.8, 0.6, muted=True, take=take, drive=15))
    pc = (lambda m, d: P(m - 0.1, d + 0.1, 0.55)) if blight else pn(0.55)
    phrase(mx, 'piano', MA, 16, pc)
    for s_ in (24, 28):
        phrase(mx, 'piano', MB, s_, pc)
    phrase(mx, 'piano', MA, 32, pc, transpose=12)
    phrase(mx, 'piano', MA, 40, pc)
    phrase(mx, 'piano', MA, 48, pc)
    phrase(mx, 'lead', MA, 48, T)
    for s_ in (56, 60):
        phrase(mx, 'piano', MB, s_, pc)
        phrase(mx, 'lead', MB, s_, T)
    phrase(mx, 'piano', MA[:len(MA) // 2], 64, pc)
    calm = ['piano', 'pad', 'choir', 'click', 'heart', 'bellows', 'farmetal', 'drone']
    battle = ['kick', 'snare', 'hats', 'gtr', 'brass_lo', 'stab', 'bass', 'machine', 'tom', 'lead']
    procs = {
        'piano': {'lp': 4200 if blight else 4800, 'rev': [('big', 0.42)]}, 'pad': {'rev': [('big', 0.4)]},
        'choir': {'rev': [('big', 0.45)]}, 'click': {'rev': [('big', 0.35)]}, 'heart': {'lp': 2500, 'rev': [('room', 0.1)]},
        'bellows': {'lp': 1500, 'rev': [('hall', 0.3)]}, 'farmetal': {'lp': 5000, 'rev': [('big', 0.5)]}, 'drone': {'lp': 700},
        'kick': {'rev': [('room', 0.1)]}, 'snare': {'rev': [('room', 0.15), ('hall', 0.08)]}, 'hats': {'lp': 10000},
        'gtr': {'sc': 0.15}, 'brass_lo': {'rev': [('hall', 0.3)]}, 'stab': {'rev': [('hall', 0.3)]},
        'bass': {'lp': 2000, 'sc': 0.3}, 'machine': {'lp': 7000, 'rev': [('room', 0.2)]}, 'tom': {'rev': [('hall', 0.25)]},
        'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]},
    }
    targets = {'piano': -17, 'pad': -26, 'choir': -24, 'click': -27, 'heart': -20, 'bellows': -29, 'farmetal': -30,
               'drone': -24, 'kick': -15, 'snare': -17, 'hats': -29, 'gtr': -18, 'brass_lo': -23, 'stab': -21,
               'bass': -18, 'machine': -25, 'tom': -20, 'lead': -18}
    finish(mx, name, procs, targets, dict(drive=1.6, wow=0.0008), stems={'calm': calm, 'battle': battle})


def t30():
    CHA = [(N('G1'), [N('Bb3'), N('D4'), N('G4')]), (N('Eb2'), [N('G3'), N('Bb3'), N('Eb4')]),
           (N('C2'), [N('C4'), N('Eb4'), N('G4')]), (N('D2'), [N('F#3'), N('A3'), N('D4')])]
    CHB = [(N('Bb1'), [N('D4'), N('F4'), N('Bb4')]), (N('F1'), [N('C4'), N('F4'), N('A4')]),
           (N('G1'), [N('Bb3'), N('D4'), N('G4')]), (N('D2'), [N('F#3'), N('C4'), N('D4')])]
    MA = [(0, 0, 8, 'D5'), (0, 8, 4, 'Bb4'), (0, 12, 4, 'A4'), (1, 0, 8, 'G4'), (1, 8, 8, 'Bb4'),
          (2, 0, 8, 'C5'), (2, 8, 4, 'Eb5'), (2, 12, 4, 'D5'), (3, 0, 16, 'A4'),
          (4, 0, 8, 'D5'), (4, 8, 4, 'F5'), (4, 12, 4, 'Eb5'), (5, 0, 8, 'D5'), (5, 8, 8, 'Bb4'),
          (6, 0, 8, 'C5'), (6, 8, 8, 'Eb5'), (7, 0, 16, 'F#4')]
    MB = [(0, 0, 8, 'F5'), (0, 8, 8, 'D5'), (1, 0, 8, 'C5'), (1, 8, 8, 'A4'), (2, 0, 8, 'Bb4'), (2, 8, 8, 'D5'), (3, 0, 16, 'C5')]
    layered('30', 100, CHA, CHB, MA, MB, blight=False)


def t31():
    CHA = [(N('B1'), [N('D3'), N('F#3'), N('B3')]), (N('C2'), [N('E3'), N('G3'), N('C4')]),
           (N('B1'), [N('D3'), N('F#3'), N('B3')]), (N('A1'), [N('E3'), N('A3'), N('C#4')])]
    CHB = [(N('G1'), [N('D3'), N('G3'), N('B3')]), (N('E1'), [N('E3'), N('G3'), N('B3')]),
           (N('C2'), [N('E3'), N('G3'), N('C4')]), (N('F#1'), [N('F#3'), N('A#3'), N('C#4')])]
    MA = [(0, 0, 8, 'F#4'), (0, 8, 4, 'G4'), (0, 12, 4, 'F#4'), (1, 0, 8, 'E4'), (1, 8, 8, 'C5'),
          (2, 0, 8, 'B4'), (2, 8, 8, 'D5'), (3, 0, 16, 'C#5')]
    MB = [(0, 0, 8, 'D5'), (0, 8, 8, 'B4'), (1, 0, 8, 'G4'), (1, 8, 8, 'E4'), (2, 0, 8, 'G4'), (2, 8, 8, 'C5'), (3, 0, 16, 'A#4')]
    layered('31', 104, CHA, CHB, MA, MB, blight=True)


# =====================================================================================================
def t32():
    BPM, BARS = 128, 84
    mx = Mix(BARS * 4 * 60 / BPM + 5, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 24, 'A'), (24, 32, 'A1'), (32, 40, 'brk'), (40, 48, 'B'), (48, 64, 'A2'),
                  (64, 72, 'B2'), (72, 80, 'A3'), (80, 84, 'out')])
    ROOTS = [N('E2'), N('C2'), N('A1'), N('B1')]
    VOIC = [[N('G3'), N('B3'), N('E4')], [N('G3'), N('C4'), N('E4')], [N('A3'), N('C4'), N('E4')], [N('F#3'), N('B3'), N('D#4')]]
    BROOTS = [N('G1'), N('D2'), N('E2'), N('B1')]
    BVOIC = [[N('G3'), N('B3'), N('D4')], [N('F#3'), N('A3'), N('D4')], [N('G3'), N('B3'), N('E4')], [N('F#3'), N('A3'), N('D#4')]]
    RIFF = [(0, 0, 0, 2), (2, 0, 1, 1), (3, 12, 0, 1), (4, 0, 1, 1), (6, 0, 0, 2), (8, 0, 1, 1), (9, 0, 1, 1),
            (10, 3, 0, 2), (12, 0, 1, 1), (13, 0, 1, 1), (14, 5, 0, 2)]
    LEAD = [(0, 0, 6, 'B4'), (0, 6, 2, 'G4'), (0, 8, 8, 'E5'), (1, 0, 8, 'D5'), (1, 8, 8, 'B4'),
            (2, 0, 6, 'C5'), (2, 6, 2, 'D5'), (2, 8, 8, 'E5'), (3, 0, 16, 'F#5')]
    MB = [(0, 0, 8, 'B4'), (0, 8, 8, 'D5'), (1, 0, 8, 'A4'), (1, 8, 8, 'F#4'), (2, 0, 8, 'G4'), (2, 8, 8, 'B4'), (3, 0, 16, 'D#5')]
    for b in range(BARS):
        sec = S(b)
        bsec = sec in ('B', 'B2')
        root, voic = (BROOTS[b % 4], BVOIC[b % 4]) if bsec else (ROOTS[b % 4], VOIC[b % 4])
        riff = sec in ('A', 'A1', 'A2', 'A3')
        if sec == 'intro' or riff:
            dbus = 'introdrums' if b < 4 else None
            for st in ([0, 10] if b % 2 == 0 else [0, 3, 10]):
                mx.add(dbus or 'kick', mx.step(b, st), kick(1.0))
            for st in (4, 12):
                mx.add(dbus or 'snare', mx.step(b, st), snare(1.0))
            for st in (7, 15):
                mx.add(dbus or 'snare', mx.step(b, st), snare(0.3, gated=False))
            for st in range(16):
                mx.add(dbus or 'hats', mx.step(b, st), hat(0.5 if st % 2 == 0 else 0.3, open_=(st == 6)))
            if b % 8 == 0 and b >= 8:
                mx.add('kick', mx.bar(b), boom(0.7))
            for st in range(0, 16, 2):
                mx.add('bass', mx.step(b, st), reese(root + (12 if st in (6, 14) else 0), s16 * 1.7, 0.9, cutoff=600 + (500 if riff else 0)))
        if riff:
            for st, iv, muted, ln in RIFF:
                for take in (0, 1):
                    mx.add('gtr', mx.step(b, st) + 0.004 * take,
                           guitar(root + 12 + iv, ln * s16 * 0.9, 0.75 if muted else 1.0, muted=bool(muted), take=take, drive=17))
            if b % 4 == 0:
                mx.add('stab', mx.bar(b), stab([m + 12 for m in voic], 0.9))
        if sec in ('A1', 'brk', 'A3'):
            for st in range(0, 16, 2):
                mx.add('piano', mx.step(b, st), P(voic[[0, 1, 2, 1][(st // 2) % 4]] + 12, s16 * 3, 0.4 if sec == 'brk' else 0.3))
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
        phrase(mx, 'lead', LEAD, s_, T)
    for s_ in (64, 68):
        phrase(mx, 'brass', MB, s_, br(0.65, attack=0.1))
    for s_ in (72, 76):
        phrase(mx, 'lead', LEAD, s_, T, transpose=12 if s_ == 76 else 0)
    for bt in (0, 0.75, 1.5, 3):
        mx.add('stab', mx.bar(80, bt), stab([N('E3'), N('B3'), N('G4')], 1.0, dur=0.5))
        mx.add('kick', mx.bar(80, bt), boom(1.0))
    finish(mx, '32', {
        'introdrums': {'lp': 900, 'hp': 60}, 'kick': {'rev': [('room', 0.1)]}, 'snare': {'rev': [('room', 0.15)]},
        'hats': {}, 'bass': {'sc': 0.35}, 'gtr': {'sc': 0.15}, 'stab': {'rev': [('hall', 0.25)]},
        'piano': {'lp': 5000, 'rev': [('hall', 0.35)]}, 'pad': {'sc': 0.4, 'rev': [('hall', 0.3)]},
        'brass': {'rev': [('hall', 0.3)]}, 'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]}, 'fx': {'rev': [('hall', 0.3)]},
    }, {'introdrums': -19, 'kick': -14, 'snare': -17, 'hats': -27, 'bass': -17, 'gtr': -18, 'stab': -20,
        'piano': -20, 'pad': -26, 'brass': -19, 'lead': -18, 'fx': -27}, dict(drive=2.0, wow=0.0005))


# =====================================================================================================
def t33():
    BPM, BARS = 92, 60
    mx = Mix(BARS * 4 * 60 / BPM + 5, BPM)
    s16 = mx.beat / 4
    SW = 0.03
    S = sections([(0, 4, 'intro'), (4, 20, 'A'), (20, 28, 'B'), (28, 32, 'brk'), (32, 48, 'A2'), (48, 56, 'B2'), (56, 60, 'out')])
    CHA = [(N('C2'), [N('Eb3'), N('Bb3'), N('D4')]), (N('F1'), [N('Ab3'), N('Eb4'), N('G4')]),
           (N('C2'), [N('Eb3'), N('Bb3'), N('D4')]), (N('G1'), [N('B2'), N('F3'), N('Bb3')])]
    CHB = [(N('Ab1'), [N('C4'), N('Eb4'), N('G4')]), (N('G1'), [N('Bb3'), N('D4'), N('F4')]),
           (N('F1'), [N('Ab3'), N('Eb4'), N('G4')]), (N('G1'), [N('B2'), N('F3'), N('Bb3')])]
    MA = [(0, 0, 4, 'G4'), (0, 4, 2, 'Bb4'), (0, 6, 2, 'G4'), (0, 8, 8, 'F4'), (1, 0, 6, 'Eb4'), (1, 6, 2, 'D4'), (1, 8, 8, 'C4'),
          (2, 0, 4, 'G4'), (2, 4, 2, 'Bb4'), (2, 6, 2, 'C5'), (2, 8, 8, 'Bb4'), (3, 0, 16, 'G4')]
    MB = [(0, 0, 8, 'Eb5'), (0, 8, 8, 'C5'), (1, 0, 8, 'D5'), (1, 8, 8, 'Bb4'), (2, 0, 8, 'C5'), (2, 8, 8, 'Ab4'),
          (3, 0, 8, 'B4'), (3, 8, 8, 'D5')]
    BASS = [(0, 0, 2), (3, 12, 1), (4, 0, 1), (6, 7, 1), (7, 10, 1), (8, 0, 2), (11, 12, 1), (12, 0, 1), (14, 7, 1)]

    def t(b, st):
        return mx.step(b, st) + (SW if st % 2 else 0)

    def chord(b):
        if b >= 59:
            return CHA[0]
        return (CHB if S(b) in ('B', 'B2') else CHA)[b % 4]

    for b in range(BARS):
        sec = S(b)
        root, voic = chord(b)
        nxt = chord(b + 1)[0]
        bsec = sec in ('B', 'B2')
        if sec in ('intro', 'A', 'A2') or (sec == 'out' and b < 59):
            for st, v in ((0, 1.0), (3, 0.55), (10, 0.9), (11, 0.5) if b % 2 else (13, 0.5)):
                mx.add('kick', t(b, st), kick(v, punch=0.8))
            for st in (4, 12):
                mx.add('snare', t(b, st), snare(0.85, gated=False))
            for st in (7, 9, 15):
                mx.add('snare', t(b, st), soft_snare(0.2))
            for st in range(16):
                mx.add('hats', t(b, st), hat(0.42 if st % 2 == 0 else 0.2, open_=(st == 14 and b % 2 == 1)))
        if bsec:
            for st, v in ((0, 1.0), (10, 0.9)):
                mx.add('kick', t(b, st), kick(v, punch=0.8))
            mx.add('snare', t(b, 12), snare(0.9, gated=False))
            for st in range(0, 16, 2):
                mx.add('hats', t(b, st), hat(0.38))
            mx.add('brass', mx.bar(b), brass(voic, mx.beat * 3.9, 0.4, attack=0.5))
        if b == 59:
            mx.add('bass', t(b, 0), bass(root + 12, mx.beat * 3, 0.9, bright=1.0))
            mx.add('stab', t(b, 0), stab([N('C3'), N('G3'), N('Eb4')], 1.0, dur=0.8))
        else:
            pat = BASS[::2] if sec == 'brk' else ([(0, 0, 6), (8, 0, 4), (12, 7, 2)] if bsec else BASS)
            for st, iv, ln in pat:
                mx.add('bass', t(b, st), bass(root + 12 + iv, ln * s16 * 0.8, 0.9, bright=0.9))
            if sec != 'brk':
                mx.add('bass', t(b, 15), bass(nxt + 12 - 1, s16 * 0.7, 0.7, bright=0.9))
        if sec in ('A', 'A2') or bsec:
            for st in (2, 6, 10, 14) if not bsec else (6, 14):
                w = 500 + 1300 * ((st % 4) / 3)
                g = sum(pluck(m + 12, s16 * 1.2, 0.8, bright=0.7, p=0.45) for m in voic)
                mx.add('gtr', t(b, st), bp(g, w * 0.6, w * 1.6))
            for st in (0, 4, 8, 12) if not bsec else ():
                g = pluck(voic[0] + 12, s16 * 0.35, 0.25, bright=0.7, p=0.45)
                mx.add('gtr', t(b, st), g)
        hits = ((0, 16, 0.5),) if (sec == 'brk' or bsec) else ((0, 6, 0.5), (6, 2, 0.35), (11, 5, 0.4))
        if b < 59:
            for st, ln, v in hits:
                for i, m in enumerate(voic):
                    mx.add('ep', t(b, st) + i * 0.008, epiano(m, v, ln * s16, p=-0.35))
        if sec in ('A', 'A2') and b % 4 == 3:
            ch = brass([m + 12 for m in voic], mx.beat * 0.35, 0.8, attack=0.02, bright=3500)
            for st in (10, 14):
                mx.add('chop', t(b, st), crush(ch, 3, 8))
    for s_ in (12, 16):
        phrase(mx, 'piano', MA, s_, pn(0.55), swing=SW, transpose=12)
    for s_ in (20, 24):
        phrase(mx, 'piano', MB, s_, pn(0.55), swing=SW)
    phrase(mx, 'piano', MA, 28, pn(0.5), swing=SW, transpose=12)
    for s_ in (32, 36, 40, 44):
        phrase(mx, 'piano', MA, s_, pn(0.5), swing=SW, transpose=12)
    for s_ in (40, 44):
        phrase(mx, 'lead', MA, s_, lambda m, d: brass([m], d * 0.95, 0.45, attack=0.08), swing=SW)
    for s_ in (48, 52):
        phrase(mx, 'piano', MB, s_, pn(0.5), swing=SW)
        phrase(mx, 'lead', MB, s_, lambda m, d: brass([m - 12], d * 0.95, 0.45, attack=0.08), swing=SW)
    finish(mx, '33', {
        'kick': {'rev': [('room', 0.12)]}, 'snare': {'lp': 8000, 'rev': [('room', 0.2)]}, 'hats': {'lp': 10000},
        'bass': {'lp': 1800, 'sc': 0.2}, 'gtr': {'rev': [('room', 0.25)]}, 'ep': {'rev': [('hall', 0.25)]},
        'stab': {'rev': [('hall', 0.25)]}, 'chop': {'lp': 4000, 'hp': 150, 'rev': [('room', 0.2)]},
        'piano': {'lp': 5000, 'rev': [('hall', 0.35)]}, 'lead': {'rev': [('hall', 0.3)]}, 'brass': {'rev': [('hall', 0.3)]},
    }, {'kick': -16, 'snare': -18, 'hats': -29, 'bass': -17, 'gtr': -23, 'ep': -22, 'stab': -21, 'chop': -22,
        'piano': -18, 'lead': -22, 'brass': -25}, dict(drive=1.6, wow=0.0009))


# =====================================================================================================
def cues():
    """Short musical cues that sit on top of the music (the game would duck the track a little under them)."""
    def make(name, length, body, targets):
        mx = Mix(length, 90)
        body(mx)
        procs = {k: {'rev': [('big', 0.4)]} for k in targets}
        if 'piano' in procs:
            procs['piano']['lp'] = 5000
        finish(mx, 'cue_' + name, procs, targets, dict(drive=1.3, wow=0.0006), fade=1.5)

    def nightfall(mx):
        mx.add('choir', 0.0, choir([N('D3'), N('F3'), N('A3')], 3.0, 0.4, 'oo', attack=1.2, release=2.0))
        for i, m in enumerate(('A4', 'F4', 'D4')):
            mx.add('piano', 0.6 + i * 0.7, P(N(m), 3.0, 0.5))
        mx.add('boom', 2.4, boom(0.6))
    make('nightfall', 7.0, nightfall, {'choir': -20, 'piano': -17, 'boom': -22})

    def daybreak(mx):
        mx.add('pad', 0.0, pad([N('D3'), N('A3'), N('E4')], 3.5, vol=0.35, cutoff=1300, attack=1.5, release=2.0, voices=3))
        for i, m in enumerate(('D4', 'A4', 'E5')):
            mx.add('piano', 0.5 + i * 0.6, P(N(m), 3.0, 0.5))
        mx.add('brass', 1.7, brass([N('D3'), N('A3')], 2.5, 0.4, attack=0.6))
    make('daybreak', 7.0, daybreak, {'pad': -22, 'piano': -17, 'brass': -21})

    def ready(mx):
        for k in range(12):
            mx.add('timp', k * 0.06, timpani(N('D2'), 0.2 + 0.05 * k))
        mx.add('brass', 0.75, brass([N('D3'), N('A3'), N('D4')], 1.6, 0.8, attack=0.05, bright=3000))
        mx.add('timp', 0.75, timpani(N('D2'), 1.0))
        mx.add('timp', 0.75, boom(0.8))
    make('superweapon_ready', 4.5, ready, {'timp': -15, 'brass': -16})

    def enemy(mx):
        mx.add('brass', 0.0, brass([N('D2'), N('Ab2')], 2.6, 0.6, attack=0.4))
        for t0 in (0.2, 1.4):
            mx.add('heart', t0, soft_kick(0.8))
            mx.add('heart', t0 + 0.3, soft_kick(0.55))
        mx.add('metal', 0.5, noise_sweep(2.5, 0.35, 200, 2500, rising=True))
    make('enemy_superweapon', 5.0, enemy, {'brass': -17, 'heart': -18, 'metal': -24})

    def attack(mx):
        for t0, v in ((0.0, 1.0), (0.32, 0.8)):
            mx.add('hit', t0, snare(v))
            mx.add('hit', t0, tom(N('D2'), v, decay=0.4))
        mx.add('stab', 0.0, stab([N('D3'), N('F3'), N('A3')], 0.9, dur=0.4))
        mx.add('stab', 0.32, stab([N('C#3'), N('E3'), N('A3')], 0.8, dur=0.7))
    make('under_attack', 3.0, attack, {'hit': -16, 'stab': -17})


if __name__ == '__main__':
    a = sys.argv[1]
    if a == 'cues':
        cues()
    else:
        {'26': t26, '27': t27, '28': t28, '29': t29, '30': t30, '31': t31, '32': t32, '33': t33}[a]()
