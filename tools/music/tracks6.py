"""Batch 6: the Nether (placeholder name). Ten tracks written after the third faction was added, to shuffle with
the Hearth and Blight music. Usage: python3 tracks6.py <34-43>

What makes them Nether: Phrygian harmony (the flat second over the root, i - bII - i - bVII), a major chord on the
fifth for the hot "Phrygian dominant" colour, and one shared three-note cell (flat 9 -> root -> major 3rd over that
major chord, e.g. F-E-G# over E) that closes a phrase in every track. New colours from synth.py's batch-6 palette:
a buzzing plucked string, a breathy reed lead, deep frame drums, basalt clacks, magma rumble, ghast wails, portal hum.
What keeps them in the set: the felt piano carries the tunes, plus the same brass, choir, guitar, drums, tape and
master chain as batches 3-5. Serious and minor; no chimes or bells; all melodies original.

34 Brimstone    Nether, loud      war march: b2 guitar riff, frame drums, brass; buzzing-string ostinato
35 Basalt       Nether, heavy     half-time groove: stone clacks, sliding sub, buzz riff, piano, brass
36 Soul Valley  Nether / night    cold soul-fire: buzz drone, low choir, reed lead, felt piano, frame-drum pulse
37 Wail         Nether / night    distant ghasts over magma, piano, sub pulse; a slow heavy half-time middle
38 Gatecrash    Nether, loud/fast portals: breakbeat, growl bass, b2 riff, portal whooshes, reed in the break
39 Bastion      Nether, groove    swung boom-bap: crushed brass chops, buzz riff, clacks, piano tune
40 Tusk         Nether, loud      hoglin stampede in 12/8: galloping guitars, toms and frame drums, brass horns
41 Molten       Nether, layered   calm: piano, magma, buzz ostinato, choir | battle: drums, riff, reese, brass, lead
42 Turning      Nether / night    the piano drifts slowly out of tune as the piece goes on (zombification)
43 Lava Sea     Nether, mid       strider walk: lazy swung beat, electric piano, reed and brass
"""
import sys
import numpy as np
from synth import *
from tracks import finish, P
from tracks3 import sections, phrase, pn, br
from tracks5 import T

N = note


def phrase3(mx, bus, ph, start, fn):
    """Like phrase(), on a triplet grid: (bar, eighth-triplet 0-11, length in triplets, note)."""
    tr = mx.beat / 3
    for bo, k, ln, nm in ph:
        mx.add(bus, mx.bar(start + bo, k / 3), fn(N(nm), ln * tr), jitter=0.006)


def ny(vel, slide=1.0, transpose=0):
    return lambda m, d: ney(m + transpose, d * 0.97, vel, slide=slide)


def wails(mx, b, voic, seed, vol=0.3):
    """One or two far-off ghast cries in bar b, pitched from the chord."""
    r = np.random.default_rng(seed + b)
    for _ in range(1 + (b % 3 == 0)):
        m0 = voic[r.integers(0, len(voic))] + 12
        m1 = m0 + int(r.choice([3, 5, 7]))
        mx.add('wail', mx.bar(b, r.uniform(0, 2)), wail(m0, m1, r.uniform(2.2, 3.6), vol, r.choice(['oo', 'ah']),
                                                         p=r.uniform(-0.8, 0.8)))


def chord_at(S, CHA, CHB, b, last, bnames=('B', 'B2')):
    if b >= last:
        return CHA[0]
    return (CHB if S(b) in bnames else CHA)[b % 4]


# =====================================================================================================
def t34():
    """Brimstone. E Phrygian, 112 BPM: a war march."""
    BPM, BARS = 112, 76
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 24, 'A'), (24, 32, 'B'), (32, 40, 'brk'), (40, 56, 'A2'), (56, 68, 'B2'), (68, 76, 'out')])
    CHA = [(N('E1'), [N('G3'), N('B3'), N('E4')]), (N('F1'), [N('A3'), N('C4'), N('F4')]),
           (N('E1'), [N('G3'), N('B3'), N('E4')]), (N('D2'), [N('F3'), N('A3'), N('D4')])]
    CHB = [(N('C2'), [N('E3'), N('G3'), N('C4')]), (N('F1'), [N('F3'), N('A3'), N('C4')]),
           (N('A1'), [N('E3'), N('A3'), N('C4')]), (N('E1'), [N('E3'), N('G#3'), N('B3')])]
    MA = [(0, 0, 6, 'B4'), (0, 6, 2, 'C5'), (0, 8, 8, 'B4'), (1, 0, 4, 'A4'), (1, 4, 4, 'C5'), (1, 8, 8, 'F5'),
          (2, 0, 6, 'E5'), (2, 6, 2, 'F5'), (2, 8, 4, 'E5'), (2, 12, 4, 'D5'), (3, 0, 16, 'A4'),
          (4, 0, 6, 'B4'), (4, 6, 2, 'C5'), (4, 8, 4, 'B4'), (4, 12, 4, 'G4'), (5, 0, 8, 'A4'), (5, 8, 4, 'C5'), (5, 12, 4, 'A4'),
          (6, 0, 4, 'G4'), (6, 4, 4, 'F4'), (6, 8, 8, 'E4'), (7, 0, 16, 'F4')]
    MB = [(0, 0, 8, 'E5'), (0, 8, 8, 'G5'), (1, 0, 8, 'F5'), (1, 8, 8, 'C5'), (2, 0, 8, 'E5'), (2, 8, 4, 'D5'), (2, 12, 4, 'C5'),
          (3, 0, 6, 'F5'), (3, 6, 2, 'E5'), (3, 8, 8, 'G#4')]
    RIFF = [(0, 0, 0, 2), (2, 0, 1, 1), (3, 0, 1, 1), (4, 1, 0, 2), (6, 0, 1, 1), (7, 0, 1, 1), (8, 0, 0, 2),
            (10, 3, 0, 2), (12, 1, 0, 2), (14, 0, 1, 1), (15, 0, 1, 1)]
    OST = [0, 0, 1, 0, 3, 0, 1, 0, 0, 0, 1, 0, 5, 3, 1, 0]   # E E F E G E F E ... A G F E
    mx.add('magma', 0, magma(BARS * mx.beat * 4 + 6, vol=0.5, seed=341))
    for b in range(BARS):
        sec = S(b)
        root, voic = chord_at(S, CHA, CHB, b, BARS - 1)
        riff = sec in ('A', 'A2')
        bsec = sec in ('B', 'B2')
        if sec in ('intro', 'brk') or (riff and b % 2 == 0):
            for st in range(16):
                if sec == 'intro' and b < 2 and st % 4:
                    continue
                mx.add('buzz', mx.step(b, st), buzz_pluck(N('E3') + OST[st], s16 * 1.4, 0.5 if st % 4 == 0 else 0.33,
                                                          buzz=0.6, p=-0.35))
        if sec == 'intro' or sec == 'brk':
            for st, v in ((0, 0.9), (6, 0.55), (8, 0.75), (14, 0.5)):
                mx.add('frame', mx.step(b, st), frame_drum(v * (0.6 if sec == 'intro' and b < 4 else 1), p=-0.2 if st % 4 else 0.2))
        if riff or bsec or sec == 'out' and b < 72:
            for st in ([0, 6, 10] if b % 2 == 0 else [0, 3, 6, 10]):
                mx.add('kick', mx.step(b, st), kick(1.0 if st == 0 else 0.85))
            for st in (4, 12):
                mx.add('snare', mx.step(b, st), snare(1.0))
            for st in range(0, 16, 2):
                mx.add('hats', mx.step(b, st), hat(0.38 if st % 4 == 0 else 0.25))
            for st in (2, 14):
                mx.add('frame', mx.step(b, st), frame_drum(0.55, p=0.4, m=N('C2')))
            if b % 4 == 0:
                mx.add('kick', mx.bar(b), boom(0.7))
            if b % 8 == 7:
                for st in (8, 10, 12, 14):
                    mx.add('tom', mx.step(b, st), tom(N('E2') - (st - 8) // 2 * 2, 0.8))
        if riff:
            for st, iv, muted, ln in RIFF:
                for take in (0, 1):
                    mx.add('gtr', mx.step(b, st) + 0.004 * take,
                           guitar(root + 12 + iv, ln * s16 * 0.9, 0.75 if muted else 1.0, muted=bool(muted), take=take, drive=17))
            for st in range(0, 16, 2):
                mx.add('bass', mx.step(b, st), reese(root + 12 + (1 if st == 4 else 0), s16 * 1.7, 0.85, cutoff=900))
            if b % 4 == 1:
                mx.add('brass', mx.bar(b), brass([m + 12 for m in voic], mx.beat * 1.9, 0.55, attack=0.12))
        if bsec:
            for take in (0, 1):
                mx.add('gtr', mx.bar(b) + 0.004 * take, guitar(root + 12, mx.beat * 3.85, 0.9, take=take, drive=16))
            mx.add('bass', mx.bar(b), reese(root + 12, mx.beat * 3.9, 0.85, cutoff=700))
            mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.28, 'ah', attack=0.6, release=1.2))
            if sec == 'B2' and b % 2 == 0:
                mx.add('stab', mx.bar(b), stab([m + 12 for m in voic], 0.85))
        if sec == 'brk':
            mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1000, attack=0.8, voices=3))
            mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.24, 'oo', attack=1.0, release=1.4))
        if b in (6, 38):
            mx.add('fx', mx.bar(b), riser(mx.beat * 8, 0.3))
    phrase(mx, 'piano', MA, 0, pn(0.45))
    phrase(mx, 'brass', MA, 16, br(0.55, attack=0.1))
    for s_ in (24, 28):
        phrase(mx, 'brass', MB, s_, br(0.6, attack=0.1))
    phrase(mx, 'piano', MA, 32, pn(0.5), transpose=12)
    phrase(mx, 'reed', MA[:10], 36, ny(0.55))
    phrase(mx, 'lead', MA, 48, T)
    for s_ in (56, 60, 64):
        phrase(mx, 'brass', MB, s_, br(0.65, attack=0.1))
    phrase(mx, 'lead', MB, 64, T, transpose=12)
    phrase(mx, 'piano', MA[:10], 68, pn(0.45))
    for bt in (0, 0.75, 1.5, 3):
        mx.add('stab', mx.bar(72, bt), stab([N('E3'), N('B3'), N('F4')], 1.0, dur=0.5))
        mx.add('kick', mx.bar(72, bt), boom(1.0))
    finish(mx, '34', {
        'magma': {'rev': [('room', 0.2)]}, 'buzz': {'lp': 6000, 'delay': (0.75, 0.25, 0.15), 'rev': [('hall', 0.3)]},
        'frame': {'lp': 5000, 'rev': [('hall', 0.3)]}, 'kick': {'rev': [('room', 0.1)]}, 'snare': {'rev': [('room', 0.15)]},
        'hats': {}, 'tom': {'rev': [('hall', 0.3)]}, 'gtr': {'sc': 0.15}, 'bass': {'sc': 0.3}, 'brass': {'rev': [('hall', 0.3)]},
        'choir': {'rev': [('big', 0.4)]}, 'stab': {'rev': [('hall', 0.25)]}, 'pad': {'rev': [('big', 0.4)]},
        'fx': {'rev': [('hall', 0.3)]}, 'piano': {'lp': 4800, 'rev': [('big', 0.4)]},
        'reed': {'rev': [('big', 0.4)]}, 'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]},
    }, {'magma': -27, 'buzz': -22, 'frame': -19, 'kick': -15, 'snare': -17, 'hats': -29, 'tom': -20, 'gtr': -18,
        'bass': -18, 'brass': -19, 'choir': -24, 'stab': -21, 'pad': -27, 'fx': -27, 'piano': -18, 'reed': -19,
        'lead': -18}, dict(drive=1.9, wow=0.0006))


# =====================================================================================================
def t35():
    """Basalt. A Phrygian, 88 BPM half-time."""
    BPM, BARS = 88, 60
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    SW = 0.03
    S = sections([(0, 4, 'intro'), (4, 20, 'A'), (20, 28, 'B'), (28, 32, 'brk'), (32, 48, 'A2'), (48, 56, 'B2'), (56, 60, 'out')])
    CHA = [(N('A1'), [N('E3'), N('A3'), N('C4')]), (N('Bb1'), [N('F3'), N('Bb3'), N('D4')]),
           (N('A1'), [N('E3'), N('A3'), N('C4')]), (N('G1'), [N('D3'), N('G3'), N('B3')])]
    CHB = [(N('F1'), [N('F3'), N('A3'), N('C4')]), (N('Bb1'), [N('F3'), N('Bb3'), N('D4')]),
           (N('D2'), [N('F3'), N('A3'), N('D4')]), (N('E1'), [N('E3'), N('G#3'), N('B3')])]
    MA = [(0, 0, 4, 'E5'), (0, 4, 2, 'F5'), (0, 6, 2, 'E5'), (0, 8, 8, 'C5'), (1, 0, 8, 'D5'), (1, 8, 4, 'F5'), (1, 12, 4, 'D5'),
          (2, 0, 4, 'C5'), (2, 4, 4, 'B4'), (2, 8, 8, 'A4'), (3, 0, 12, 'B4'), (3, 12, 4, 'D5')]
    MB = [(0, 0, 8, 'A4'), (0, 8, 8, 'C5'), (1, 0, 8, 'Bb4'), (1, 8, 8, 'D5'), (2, 0, 8, 'F5'), (2, 8, 8, 'D5'),
          (3, 0, 6, 'F5'), (3, 6, 2, 'E5'), (3, 8, 8, 'G#4')]
    RIFF = [(0, 0, 0.5), (4, 0, 0.3), (6, 1, 0.45), (8, 0, 0.4), (10, 3, 0.45), (12, 1, 0.35), (14, -2, 0.4)]

    def t(b, st):
        return mx.step(b, st) + (SW if st % 2 else 0)

    for b in range(BARS):
        sec = S(b)
        root, voic = chord_at(S, CHA, CHB, b, BARS - 1)
        bsec = sec in ('B', 'B2')
        beat = sec in ('A', 'A2') or bsec
        for st in range(0, 16, 2 if sec in ('intro', 'brk', 'out') else 1):
            if sec in ('A', 'A2', 'B', 'B2') or st % 4 == 0 or sec == 'brk':
                mx.add('clack', t(b, st), clack(0.5 if st % 4 == 0 else 0.25 + 0.1 * (st % 3 == 0), p=0.35 if st % 2 else -0.2))
        if beat:
            for st, v in ((0, 1.0), (7, 0.6), (10, 0.85)):
                mx.add('kick', t(b, st), kick(v, punch=0.7))
            mx.add('snare', t(b, 8), snare(0.9, gated=False))
            mx.add('snare', t(b, 8), soft_snare(0.5))
            for st in (3, 14):
                mx.add('frame', t(b, st), frame_drum(0.5, p=-0.3, m=N('G1')))
            mx.add('bass', t(b, 0), sub(root + 12, s16 * 6, 0.85))
            mx.add('bass', t(b, 7), sub(root + 12, s16 * 2, 0.6))
            mx.add('bass', t(b, 10), sub(root + 12 + (1 if b % 2 == 0 else 0), s16 * 5, 0.75))
        elif sec in ('intro', 'brk'):
            mx.add('frame', t(b, 0), frame_drum(0.8))
            mx.add('frame', t(b, 10), frame_drum(0.5))
        # the buzz riff: on the root in the A parts, following the chord in the B parts
        if sec != 'out' or b < 58:
            rr = (N('A2') if not bsec else root + 24 - (12 if root + 24 > N('C3') else 0))
            for st, iv, v in RIFF:
                if sec == 'intro' and st > 8:
                    continue
                mx.add('buzz', t(b, st), buzz_pluck(rr + 12 + iv, s16 * 1.8, v, buzz=0.55, p=0.3, bend=0.6 if iv == 1 else 0))
        # chopped piano chords answer the riff
        if beat:
            for st, ln, v in ((2, 3, 0.35), (11, 3, 0.3)):
                for m in voic:
                    mx.add('chop', t(b, st), P(m + 12, ln * s16, v))
        if bsec:
            mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.26, 'oo', attack=0.8, release=1.2))
            if b % 2 == 0:
                for take in (0, 1):
                    mx.add('gtr', mx.bar(b) + 0.01 * take, swell(root + 24, mx.beat * 7.5, 0.5, take, attack=mx.beat * 2))
            mx.add('growl', mx.bar(b), reese(root + 12, mx.beat * 3.9, 0.6, cutoff=500))
        if sec == 'B2':
            mx.add('brass', mx.bar(b), brass([m for m in voic], mx.beat * 3.9, 0.4, attack=0.5))
        if sec == 'brk':
            mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=900, attack=0.8, voices=3))
    for s_ in (12, 16):
        phrase(mx, 'piano', MA, s_, pn(0.55), swing=SW)
    for s_ in (20, 24):
        phrase(mx, 'piano', MB, s_, pn(0.55), swing=SW)
    phrase(mx, 'reed', MA, 28, ny(0.5), swing=SW)
    for s_ in (32, 36):
        phrase(mx, 'piano', MA, s_, pn(0.5), swing=SW)
    for s_ in (40, 44):
        phrase(mx, 'piano', MA, s_, pn(0.5), swing=SW, transpose=12)
        phrase(mx, 'lead', MA, s_, lambda m, d: brass([m - 12], d * 0.95, 0.45, attack=0.1), swing=SW)
    for s_ in (48, 52):
        phrase(mx, 'piano', MB, s_, pn(0.5), swing=SW)
        phrase(mx, 'lead', MB, s_, T, swing=SW)
    phrase(mx, 'piano', MA, 56, pn(0.45), swing=SW)
    finish(mx, '35', {
        'clack': {'lp': 8000, 'rev': [('room', 0.25)]}, 'kick': {'lp': 6000, 'rev': [('room', 0.12)]},
        'snare': {'lp': 6000, 'clip': 0.4, 'rev': [('room', 0.2), ('hall', 0.1)]}, 'frame': {'rev': [('hall', 0.3)]},
        'bass': {'lp': 400, 'sc': 0.2}, 'buzz': {'lp': 6000, 'rev': [('hall', 0.3)]}, 'chop': {'lp': 4000, 'rev': [('room', 0.25)]},
        'choir': {'rev': [('big', 0.45)]}, 'gtr': {'rev': [('big', 0.45)]}, 'growl': {'lp': 1200, 'sc': 0.3},
        'brass': {'rev': [('hall', 0.3)]}, 'pad': {'rev': [('big', 0.4)]}, 'piano': {'lp': 4600, 'rev': [('big', 0.4)]},
        'reed': {'rev': [('big', 0.4)]}, 'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]},
    }, {'clack': -27, 'kick': -16, 'snare': -19, 'frame': -21, 'bass': -18, 'buzz': -21, 'chop': -24, 'choir': -25,
        'gtr': -24, 'growl': -23, 'brass': -24, 'pad': -27, 'piano': -18, 'reed': -19, 'lead': -20},
        dict(drive=1.6, wow=0.0010, hiss_db=-58))


# =====================================================================================================
def t36():
    """Soul Valley. G Phrygian, 64 BPM, night: soul fire burns cold."""
    BPM, BARS = 64, 40
    mx = Mix(BARS * 4 * 60 / BPM + 8, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 16, 'A'), (16, 24, 'B'), (24, 32, 'A2'), (32, 40, 'out')])
    CHA = [(N('G1'), [N('Bb3'), N('D4'), N('G4')]), (N('Ab1'), [N('C4'), N('Eb4'), N('Ab4')]),
           (N('G1'), [N('Bb3'), N('D4'), N('G4')]), (N('F1'), [N('A3'), N('C4'), N('F4')])]
    CHB = [(N('Eb2'), [N('G3'), N('Bb3'), N('Eb4')]), (N('Ab1'), [N('Ab3'), N('C4'), N('Eb4')]),
           (N('C2'), [N('G3'), N('C4'), N('Eb4')]), (N('D2'), [N('F#3'), N('A3'), N('D4')])]
    MA = [(0, 0, 8, 'D5'), (0, 8, 4, 'Eb5'), (0, 12, 4, 'D5'), (1, 0, 8, 'C5'), (1, 8, 8, 'Eb5'),
          (2, 0, 6, 'D5'), (2, 6, 2, 'C5'), (2, 8, 8, 'Bb4'), (3, 0, 16, 'A4')]
    MB = [(0, 0, 8, 'G4'), (0, 8, 8, 'Bb4'), (1, 0, 8, 'C5'), (1, 8, 8, 'Eb5'), (2, 0, 8, 'G5'), (2, 8, 8, 'Eb5'),
          (3, 0, 6, 'Eb5'), (3, 6, 2, 'D5'), (3, 8, 8, 'F#4')]
    mx.add('wind', 0, magma(BARS * mx.beat * 4 + 8, vol=0.4, seed=361, bubbles=0.0))
    for b in range(BARS):
        sec = S(b)
        root, voic = (CHB if sec == 'B' else CHA)[b % 4] if b < 39 else CHA[0]
        # tanpura-like drone on the buzzing string: G D G G, always on G whatever the chord
        if b < 39:
            for bt, m in enumerate(('G2', 'D3', 'G3', 'G2')):
                fade_in = min(1.0, 0.45 + b * 0.09)
                mx.add('drone', mx.bar(b, bt), buzz_pluck(N(m), mx.beat * 1.6, (0.45 if bt == 0 else 0.35) * fade_in,
                                                          bright=0.35, buzz=0.6, p=-0.4 + 0.25 * bt))
        mx.add('piano', mx.bar(b), P(root + 12, mx.beat * 4, 0.4))
        if sec in ('intro', 'out'):
            picks = [(6, voic[-1]), (12, voic[0])] if b % 2 == 0 else [(9, voic[1])]
            for st, m in picks:
                mx.add('piano', mx.step(b, st), P(m, (16 - st) * s16, 0.3))
        mx.add('choir', mx.bar(b), choir([m - 12 for m in voic], mx.beat * 4, 0.24 if sec != 'B' else 0.3, 'oo',
                                         attack=1.2, release=1.6))
        if sec in ('A', 'B', 'A2'):
            mx.add('frame', mx.bar(b), frame_drum(0.6, m=N('G1'), decay=0.6))
            mx.add('frame', mx.step(b, 6), frame_drum(0.35, m=N('G1'), decay=0.5, slap=0.15))
            if b % 2 == 1:
                mx.add('frame', mx.step(b, 12), frame_drum(0.4, m=N('D2'), decay=0.4, slap=0.25, p=0.3))
            mx.add('bass', mx.bar(b), sub(root + 12, mx.beat * 3.8, 0.65))
        if sec == 'B':
            mx.add('brass', mx.bar(b), brass([root + 12, root + 19], mx.beat * 3.9, 0.4, attack=0.6))
        if b % 8 == 4:
            mx.add('scrape', mx.bar(b), noise_sweep(mx.beat * 4, 0.3, 300, 2500, rising=(b % 16 == 4)))
    phrase(mx, 'piano', MA, 4, pn(0.45))
    for s_ in (8, 12):
        phrase(mx, 'reed', MA, s_, ny(0.5))
    phrase(mx, 'piano', MA, 12, pn(0.35), transpose=-12)
    for s_ in (16, 20):
        phrase(mx, 'piano', MB, s_, pn(0.5))
    phrase(mx, 'piano', MA, 24, pn(0.5), transpose=12)
    phrase(mx, 'reed', MA, 28, ny(0.5, transpose=12))
    phrase(mx, 'piano', MA, 28, pn(0.45))
    phrase(mx, 'piano', MA, 32, pn(0.4))
    finish(mx, '36', {
        'wind': {'lp': 1200, 'rev': [('big', 0.3)]}, 'drone': {'lp': 3200, 'rev': [('big', 0.35)]},
        'piano': {'lp': 4200, 'rev': [('big', 0.45)]}, 'choir': {'rev': [('big', 0.5)]},
        'frame': {'lp': 4000, 'rev': [('big', 0.35)]}, 'bass': {'lp': 400}, 'brass': {'rev': [('big', 0.4)]},
        'scrape': {'rev': [('big', 0.45)]}, 'reed': {'delay': (1.5, 0.3, 0.2), 'rev': [('big', 0.45)]},
    }, {'wind': -30, 'drone': -24, 'piano': -18, 'choir': -23, 'frame': -21, 'bass': -22, 'brass': -24,
        'scrape': -28, 'reed': -19}, dict(drive=1.4, wow=0.0014, hiss_db=-57))


# =====================================================================================================
def t37():
    """Wail. B Phrygian, 70 BPM, night: ghasts far off over a lava sea."""
    BPM, BARS = 70, 44
    mx = Mix(BARS * 4 * 60 / BPM + 8, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 20, 'A'), (20, 28, 'B'), (28, 36, 'A2'), (36, 44, 'out')])
    CHA = [(N('B1'), [N('D3'), N('F#3'), N('B3')]), (N('C2'), [N('E3'), N('G3'), N('C4')]),
           (N('B1'), [N('D3'), N('F#3'), N('B3')]), (N('A1'), [N('C3'), N('E3'), N('A3')])]
    CHB = [(N('G1'), [N('D3'), N('G3'), N('B3')]), (N('C2'), [N('E3'), N('G3'), N('C4')]),
           (N('E1'), [N('E3'), N('G3'), N('B3')]), (N('F#1'), [N('F#3'), N('A#3'), N('C#4')])]
    MA = [(0, 0, 6, 'F#4'), (0, 6, 2, 'G4'), (0, 8, 8, 'F#4'), (1, 0, 8, 'E4'), (1, 8, 8, 'G4'),
          (2, 0, 4, 'B4'), (2, 4, 4, 'C5'), (2, 8, 8, 'B4'), (3, 0, 16, 'A4')]
    MB = [(0, 0, 8, 'D5'), (0, 8, 8, 'B4'), (1, 0, 8, 'C5'), (1, 8, 8, 'E5'), (2, 0, 8, 'B4'), (2, 8, 8, 'G4'),
          (3, 0, 6, 'G4'), (3, 6, 2, 'F#4'), (3, 8, 8, 'A#4')]
    mx.add('magma', 0, magma(BARS * mx.beat * 4 + 8, vol=0.5, seed=371, bubbles=1.0))
    for b in range(BARS):
        sec = S(b)
        root, voic = (CHB if sec == 'B' else CHA)[b % 4] if b < 43 else CHA[0]
        mx.add('piano', mx.bar(b), P(root + 12, mx.beat * 4, 0.4))
        if sec in ('intro', 'A', 'out'):
            picks = [(4, voic[-1]), (8, voic[0]), (12, voic[1])] if b % 2 == 0 else [(6, voic[1]), (14, voic[0])]
            for st, m in picks:
                mx.add('piano', mx.step(b, st), P(m + 12, (16 - st) * s16, 0.28))
        if b % 4 == 1 and b < 41:
            wails(mx, b, voic, 3700, vol=0.32)
        if sec in ('A', 'B', 'A2'):
            for st in range(0, 16, 4):
                mx.add('bass', mx.step(b, st), sub(root + 12, s16 * 3, 0.75 if st == 0 else 0.5))
            mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.28, cutoff=800, attack=1.0, release=1.5, voices=3))
            for _ in range(1 + b % 2):
                mx.add('clack', mx.step(b, int(rng.integers(0, 16))), clack(rng.uniform(0.15, 0.35), p=rng.uniform(-0.7, 0.7)))
        if sec == 'B':
            for st, v in ((0, 1.0), (10, 0.8)):
                mx.add('kick', mx.step(b, st), kick(v, punch=0.6))
            mx.add('snare', mx.step(b, 8), snare(0.85, gated=False))
            mx.add('snare', mx.step(b, 8), soft_snare(0.5))
            mx.add('frame', mx.step(b, 14), frame_drum(0.5, m=N('B1')))
            if b % 2 == 0:
                for take in (0, 1):
                    mx.add('gtr', mx.bar(b) + 0.01 * take, swell(root + 24, mx.beat * 7.5, 0.55, take, attack=mx.beat * 2))
            mx.add('brass', mx.bar(b), brass([root + 12, root + 19], mx.beat * 3.9, 0.45, attack=0.5))
            mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.26, 'ah', attack=0.8, release=1.2))
        if sec == 'A2':
            mx.add('frame', mx.bar(b), frame_drum(0.6, m=N('B1'), decay=0.6))
            mx.add('frame', mx.step(b, 10), frame_drum(0.4, m=N('B1'), decay=0.5))
    phrase(mx, 'piano', MA, 4, pn(0.45))
    for s_ in (12, 16):
        phrase(mx, 'piano', MA, s_, pn(0.5))
    for s_ in (20, 24):
        phrase(mx, 'lead', MB, s_, br(0.55, attack=0.25))
        phrase(mx, 'piano', MB, s_, pn(0.45))
    for s_ in (28, 32):
        phrase(mx, 'piano', MA, s_, pn(0.5), transpose=12)
    phrase(mx, 'reed', MA, 32, ny(0.45))
    phrase(mx, 'piano', MA, 36, pn(0.42))
    finish(mx, '37', {
        'magma': {'rev': [('room', 0.2)]}, 'piano': {'lp': 4200, 'rev': [('big', 0.45)]},
        'wail': {'lp': 3500, 'delay': (1.5, 0.35, 0.25), 'rev': [('big', 0.6)]}, 'bass': {'lp': 400},
        'pad': {'rev': [('big', 0.4)]}, 'clack': {'rev': [('big', 0.4)]}, 'kick': {'lp': 4000, 'rev': [('room', 0.12)]},
        'snare': {'lp': 5000, 'clip': 0.4, 'rev': [('room', 0.2), ('hall', 0.15)]}, 'frame': {'rev': [('big', 0.35)]},
        'gtr': {'rev': [('big', 0.45)]}, 'brass': {'rev': [('big', 0.4)]}, 'choir': {'rev': [('big', 0.45)]},
        'lead': {'rev': [('big', 0.4)]}, 'reed': {'rev': [('big', 0.45)]},
    }, {'magma': -26, 'piano': -18, 'wail': -26, 'bass': -21, 'pad': -27, 'clack': -29, 'kick': -18, 'snare': -21,
        'frame': -21, 'gtr': -23, 'brass': -24, 'choir': -25, 'lead': -20, 'reed': -20},
        dict(drive=1.5, wow=0.0012, hiss_db=-57))


# =====================================================================================================
def t38():
    """Gatecrash. D Phrygian, 132 BPM: the portal network, units arriving where they shouldn't."""
    BPM, BARS = 132, 88
    mx = Mix(BARS * 4 * 60 / BPM + 5, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 24, 'A'), (24, 32, 'A1'), (32, 40, 'brk'), (40, 48, 'B'), (48, 64, 'A2'),
                  (64, 72, 'B2'), (72, 84, 'A3'), (84, 88, 'out')])
    CHA = [(N('D2'), [N('F3'), N('A3'), N('D4')]), (N('Eb2'), [N('G3'), N('Bb3'), N('Eb4')]),
           (N('D2'), [N('F3'), N('A3'), N('D4')]), (N('C2'), [N('E3'), N('G3'), N('C4')])]
    CHB = [(N('Bb1'), [N('F3'), N('Bb3'), N('D4')]), (N('Eb2'), [N('G3'), N('Bb3'), N('Eb4')]),
           (N('G1'), [N('G3'), N('Bb3'), N('D4')]), (N('A1'), [N('A3'), N('C#4'), N('E4')])]
    RIFF = [(0, 0, 0, 2), (2, 0, 1, 1), (3, 1, 0, 1), (4, 0, 1, 1), (6, 0, 0, 2), (8, 0, 1, 1), (9, 1, 0, 1),
            (10, 0, 1, 1), (11, 3, 0, 2), (14, 1, 0, 2)]
    LEAD = [(0, 0, 6, 'A4'), (0, 6, 2, 'Bb4'), (0, 8, 8, 'A4'), (1, 0, 4, 'G4'), (1, 4, 4, 'Bb4'), (1, 8, 8, 'Eb5'),
            (2, 0, 6, 'D5'), (2, 6, 2, 'Eb5'), (2, 8, 8, 'D5'), (3, 0, 16, 'G4')]
    MB = [(0, 0, 8, 'D5'), (0, 8, 8, 'F5'), (1, 0, 8, 'Eb5'), (1, 8, 8, 'Bb4'), (2, 0, 8, 'D5'), (2, 8, 8, 'G4'),
          (3, 0, 6, 'Bb4'), (3, 6, 2, 'A4'), (3, 8, 8, 'C#5')]
    for b in range(BARS):
        sec = S(b)
        bsec = sec in ('B', 'B2')
        root, voic = (CHB if bsec else CHA)[b % 4]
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
            for st in range(0, 16, 2):
                mx.add('bass', mx.step(b, st), reese(root + (12 if st in (6, 14) else 0) + (1 if st == 10 else 0),
                                                     s16 * 1.7, 0.9, cutoff=600 + (500 if riff else 0)))
        if riff:
            for st, iv, muted, ln in RIFF:
                for take in (0, 1):
                    mx.add('gtr', mx.step(b, st) + 0.004 * take,
                           guitar(root + 12 + iv, ln * s16 * 0.9, 0.75 if muted else 1.0, muted=bool(muted), take=take, drive=17))
            if b % 4 == 0:
                mx.add('stab', mx.bar(b), stab([m + 12 for m in voic], 0.9))
            if b % 8 == 0 and b >= 8:
                mx.add('kick', mx.bar(b), boom(0.7))
        if sec in ('A1', 'brk', 'A3'):
            for st in range(0, 16, 2):
                mx.add('buzz', mx.step(b, st), buzz_pluck(voic[[0, 1, 2, 1][(st // 2) % 4]], s16 * 2.5,
                                                          0.45 if sec == 'brk' else 0.35, buzz=0.5, p=0.3))
            mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1300, attack=0.5, voices=3))
        if sec == 'brk':
            for st, v in ((0, 0.9), (3, 0.5), (6, 0.7), (8, 0.6), (11, 0.5), (14, 0.7)):
                mx.add('frame', mx.step(b, st), frame_drum(v, p=-0.3 if st % 2 else 0.3, m=N('D2')))
            if b % 2 == 0:
                mx.add('bass', mx.bar(b), reese(root, mx.beat * 7.8, 0.7, cutoff=400))
        if bsec:
            for st in (0, 7, 10):
                mx.add('kick', mx.step(b, st), kick(1.0))
            mx.add('snare', mx.step(b, 8), snare(1.0))
            for st in range(0, 16, 2):
                mx.add('hats', mx.step(b, st), hat(0.4))
            for st in (4, 12, 14):
                mx.add('frame', mx.step(b, st), frame_drum(0.6, p=0.3, m=N('D2')))
            mx.add('bass', mx.bar(b), reese(root, mx.beat * 3.9, 0.85, cutoff=700))
            for take in (0, 1):
                mx.add('gtr', mx.bar(b) + 0.004 * take, guitar(root + 12, mx.beat * 3.8, 0.9, take=take, drive=16))
            mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1400, attack=0.5, voices=3))
            if sec == 'B2' and b % 2 == 0:
                mx.add('stab', mx.bar(b), stab([m + 12 for m in voic], 0.85))
        if b in (6, 30, 38, 62, 70, 82):
            mx.add('portal', mx.bar(b), portal(mx.beat * 8, 0.45, m=N('D2')))
    phrase(mx, 'reed', LEAD, 32, ny(0.55))
    phrase(mx, 'reed', LEAD, 36, ny(0.55, transpose=12))
    for s_ in (40, 44):
        phrase(mx, 'brass', MB, s_, br(0.6, attack=0.1))
    for s_ in (52, 56, 60):
        phrase(mx, 'lead', LEAD, s_, T)
    for s_ in (64, 68):
        phrase(mx, 'brass', MB, s_, br(0.65, attack=0.1))
    for s_ in (76, 80):
        phrase(mx, 'lead', LEAD, s_, T, transpose=12 if s_ == 80 else 0)
    for bt in (0, 0.75, 1.5, 3):
        mx.add('stab', mx.bar(84, bt), stab([N('D3'), N('A3'), N('Eb4')], 1.0, dur=0.5))
        mx.add('kick', mx.bar(84, bt), boom(1.0))
    finish(mx, '38', {
        'introdrums': {'lp': 900, 'hp': 60}, 'kick': {'rev': [('room', 0.1)]}, 'snare': {'rev': [('room', 0.15)]},
        'hats': {}, 'bass': {'sc': 0.35}, 'gtr': {'sc': 0.15}, 'stab': {'rev': [('hall', 0.25)]},
        'buzz': {'lp': 6500, 'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]}, 'pad': {'sc': 0.4, 'rev': [('hall', 0.3)]},
        'frame': {'rev': [('hall', 0.25)]}, 'portal': {'rev': [('big', 0.4)]}, 'reed': {'delay': (0.75, 0.3, 0.2), 'rev': [('big', 0.4)]},
        'brass': {'rev': [('hall', 0.3)]}, 'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]},
    }, {'introdrums': -19, 'kick': -14, 'snare': -17, 'hats': -27, 'bass': -17, 'gtr': -18, 'stab': -20,
        'buzz': -21, 'pad': -26, 'frame': -19, 'portal': -23, 'reed': -18, 'brass': -19, 'lead': -18},
        dict(drive=2.0, wow=0.0005))


# =====================================================================================================
def t39():
    """Bastion. C Phrygian, 94 BPM swung: the gold vaults."""
    BPM, BARS = 94, 60
    mx = Mix(BARS * 4 * 60 / BPM + 5, BPM)
    s16 = mx.beat / 4
    SW = 0.035
    S = sections([(0, 4, 'intro'), (4, 20, 'A'), (20, 28, 'B'), (28, 32, 'brk'), (32, 48, 'A2'), (48, 56, 'B2'), (56, 60, 'out')])
    CHA = [(N('C2'), [N('Eb3'), N('G3'), N('C4')]), (N('Db2'), [N('F3'), N('Ab3'), N('Db4')]),
           (N('C2'), [N('Eb3'), N('G3'), N('C4')]), (N('Bb1'), [N('Db3'), N('F3'), N('Bb3')])]
    CHB = [(N('Ab1'), [N('Eb3'), N('Ab3'), N('C4')]), (N('Db2'), [N('F3'), N('Ab3'), N('Db4')]),
           (N('F1'), [N('F3'), N('Ab3'), N('C4')]), (N('G1'), [N('G3'), N('B3'), N('D4')])]
    MA = [(0, 0, 4, 'G4'), (0, 4, 4, 'Ab4'), (0, 8, 8, 'G4'), (1, 0, 4, 'F4'), (1, 4, 4, 'Ab4'), (1, 8, 8, 'Db5'),
          (2, 0, 6, 'C5'), (2, 6, 2, 'Db5'), (2, 8, 8, 'C5'), (3, 0, 8, 'Bb4'), (3, 8, 8, 'F4')]
    MB = [(0, 0, 8, 'C5'), (0, 8, 8, 'Eb5'), (1, 0, 8, 'F5'), (1, 8, 8, 'Db5'), (2, 0, 8, 'C5'), (2, 8, 8, 'Ab4'),
          (3, 0, 6, 'Ab4'), (3, 6, 2, 'G4'), (3, 8, 8, 'B4')]
    BASS = [(0, 0, 3), (3, 0, 1), (6, 1, 2), (8, 0, 2), (10, 12, 1), (11, 0, 1), (14, -2, 2)]

    def t(b, st):
        return mx.step(b, st) + (SW if st % 2 else 0)

    for b in range(BARS):
        sec = S(b)
        bsec = sec in ('B', 'B2')
        root, voic = chord_at(S, CHA, CHB, b, BARS - 1)
        groove = sec in ('A', 'A2') or bsec or (sec == 'out' and b < 59)
        if groove or sec == 'intro':
            for st, v in ((0, 1.0), (3, 0.5), (10, 0.9)) if not bsec else ((0, 1.0), (10, 0.9)):
                mx.add('kick', t(b, st), kick(v, punch=0.8))
            for st in (4, 12):
                mx.add('snare', t(b, st), snare(0.85, gated=False))
                mx.add('snare', t(b, st), clap(0.4))
            for st in range(0, 16, 2):
                mx.add('clack', t(b, st), clack(0.45 if st % 4 == 0 else 0.3, p=0.3))
            for st in (7, 15):
                mx.add('frame', t(b, st), frame_drum(0.4, m=N('C2'), p=-0.3, decay=0.3))
        if sec == 'brk':
            mx.add('frame', t(b, 0), frame_drum(0.8, m=N('C2')))
            mx.add('frame', t(b, 10), frame_drum(0.55, m=N('C2')))
        if b < BARS - 1 and sec not in ('intro',):
            pat = BASS[::2] if sec == 'brk' else ([(0, 0, 6), (8, 0, 4), (14, -2, 2)] if bsec else BASS)
            for st, iv, ln in pat:
                mx.add('bass', t(b, st), bass(root + 12 + iv, ln * s16 * 0.8, 0.9, bright=0.8))
        if b == BARS - 1:
            mx.add('bass', t(b, 0), bass(root + 12, mx.beat * 3, 0.9))
            mx.add('stab', t(b, 0), stab([N('C3'), N('G3'), N('Db4')], 1.0, dur=0.8))
        # the gold: crushed brass chops, piglin swagger
        if sec in ('A', 'A2') and b % 2 == 1:
            ch = brass([m + 12 for m in voic], mx.beat * 0.35, 0.8, attack=0.02, bright=3500)
            for st in (6, 10):
                mx.add('chop', t(b, st), crush(ch, 3, 8))
        if sec in ('A', 'A2', 'brk', 'intro') and b < BARS - 1:
            for st, iv in ((0, 0), (2, 1), (5, 0), (8, 3), (9, 1), (12, 0)) if b % 2 == 0 else ((0, 0), (3, 1), (8, -2)):
                mx.add('buzz', t(b, st), buzz_pluck(N('C3') + iv, s16 * 1.6, 0.45, buzz=0.55, p=-0.35))
        if bsec:
            mx.add('brass', mx.bar(b), brass(voic, mx.beat * 3.9, 0.4, attack=0.5))
            mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.24, 'ah', attack=0.8, release=1.2))
        if sec in ('A', 'A2', 'brk') and b < BARS - 1:
            for st, ln, v in ((0, 6, 0.42), (11, 5, 0.32)):
                for i, m in enumerate(voic):
                    mx.add('ep', t(b, st) + i * 0.008, epiano(m, v, ln * s16, p=-0.3))
    for s_ in (12, 16):
        phrase(mx, 'piano', MA, s_, pn(0.55), swing=SW, transpose=12)
    for s_ in (20, 24):
        phrase(mx, 'piano', MB, s_, pn(0.55), swing=SW)
    phrase(mx, 'reed', MA, 28, ny(0.5, transpose=12), swing=SW)
    for s_ in (32, 36, 40, 44):
        phrase(mx, 'piano', MA, s_, pn(0.5), swing=SW, transpose=12)
    for s_ in (40, 44):
        phrase(mx, 'lead', MA, s_, lambda m, d: brass([m], d * 0.95, 0.45, attack=0.08), swing=SW)
    for s_ in (48, 52):
        phrase(mx, 'piano', MB, s_, pn(0.5), swing=SW)
        phrase(mx, 'lead', MB, s_, lambda m, d: brass([m - 12], d * 0.95, 0.45, attack=0.08), swing=SW)
    finish(mx, '39', {
        'kick': {'rev': [('room', 0.12)]}, 'snare': {'lp': 8000, 'rev': [('room', 0.2)]}, 'clack': {'lp': 8000, 'rev': [('room', 0.2)]},
        'frame': {'rev': [('hall', 0.25)]}, 'bass': {'lp': 1800, 'sc': 0.2}, 'stab': {'rev': [('hall', 0.25)]},
        'chop': {'lp': 4000, 'hp': 150, 'rev': [('room', 0.2)]}, 'buzz': {'lp': 6000, 'rev': [('room', 0.3)]},
        'brass': {'rev': [('hall', 0.3)]}, 'choir': {'rev': [('big', 0.4)]}, 'ep': {'rev': [('hall', 0.25)]},
        'piano': {'lp': 5000, 'rev': [('hall', 0.35)]}, 'reed': {'rev': [('big', 0.4)]}, 'lead': {'rev': [('hall', 0.3)]},
    }, {'kick': -16, 'snare': -18, 'clack': -27, 'frame': -22, 'bass': -17, 'stab': -21, 'chop': -21, 'buzz': -22,
        'brass': -25, 'choir': -26, 'ep': -23, 'piano': -18, 'reed': -19, 'lead': -22}, dict(drive=1.6, wow=0.0009))


# =====================================================================================================
def t40():
    """Tusk. F# Phrygian, 12/8 at 96 (dotted beats): a hoglin stampede."""
    BPM, BARS = 96, 64
    mx = Mix(BARS * 4 * 60 / BPM + 5, BPM)
    tr = mx.beat / 3
    S = sections([(0, 8, 'intro'), (8, 24, 'A'), (24, 32, 'B'), (32, 40, 'brk'), (40, 52, 'A2'), (52, 60, 'B2'), (60, 64, 'out')])
    CHA = [(N('F#1'), [N('A3'), N('C#4'), N('F#4')]), (N('G1'), [N('G3'), N('B3'), N('D4')]),
           (N('F#1'), [N('A3'), N('C#4'), N('F#4')]), (N('E1'), [N('G3'), N('B3'), N('E4')])]
    CHB = [(N('D2'), [N('F#3'), N('A3'), N('D4')]), (N('G1'), [N('G3'), N('B3'), N('D4')]),
           (N('B1'), [N('F#3'), N('B3'), N('D4')]), (N('C#2'), [N('G#3'), N('C#4'), N('F4')])]
    MA = [(0, 0, 3, 'C#5'), (0, 3, 2, 'D5'), (0, 5, 1, 'C#5'), (0, 6, 6, 'A4'), (1, 0, 3, 'B4'), (1, 3, 3, 'D5'), (1, 6, 6, 'G4'),
          (2, 0, 3, 'F#4'), (2, 3, 3, 'A4'), (2, 6, 3, 'C#5'), (2, 9, 3, 'D5'), (3, 0, 12, 'B4')]
    MB = [(0, 0, 6, 'F#5'), (0, 6, 6, 'D5'), (1, 0, 6, 'B4'), (1, 6, 6, 'D5'), (2, 0, 6, 'F#5'), (2, 6, 6, 'B4'),
          (3, 0, 4, 'D5'), (3, 4, 2, 'C#5'), (3, 6, 6, 'F4')]

    def at(b, k):
        return mx.bar(b, k / 3)

    for b in range(BARS):
        sec = S(b)
        bsec = sec in ('B', 'B2')
        root, voic = chord_at(S, CHA, CHB, b, BARS - 1)
        run = sec in ('A', 'A2') or bsec
        # war drums on the triplet grid
        if sec == 'intro':
            for k in range(0, 12, 3 if b < 4 else 1):
                mx.add('frame', at(b, k), frame_drum(0.8 if k % 3 == 0 else 0.4, m=N('F#1'), p=-0.3 if k % 2 else 0.3))
            if b >= 4:
                for k in (0, 6):
                    mx.add('tom', at(b, k), tom(N('F#2'), 0.8))
            # a low horn and choir under the drums, so the opening isn't just percussion
            mx.add('brass', mx.bar(b), brass([root + 12, root + 19], mx.beat * 3.9, 0.35 + 0.03 * b, attack=0.8))
            if b >= 2:
                mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.24, 'oo', attack=1.0, release=1.3))
        if run:
            for k in (0, 2, 3, 8, 9) if not bsec else (0, 3, 6, 9):
                mx.add('kick', at(b, k), kick(1.0 if k % 3 == 0 else 0.75))
            mx.add('snare', at(b, 6), snare(1.0))
            for k in range(0, 12, 1 if bsec else 3):
                mx.add('hats', at(b, k), hat(0.35 if k % 3 == 0 else 0.2))
            if bsec:
                for k in range(12):
                    mx.add('tom', at(b, k), tom(N('F#2') - 5 * (k % 3 == 2), 0.5 + 0.25 * (k % 3 == 0), p=-0.4 + 0.08 * k))
            if b % 4 == 0:
                mx.add('kick', mx.bar(b), boom(0.8))
        if sec == 'brk':
            for k in range(12):
                mx.add('frame', at(b, k), frame_drum(0.7 if k % 3 == 0 else 0.35, m=N('F#1'), p=-0.3 if k % 2 else 0.3))
            mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1000, attack=0.8, voices=3))
            mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.25, 'oo', attack=1.0, release=1.3))
        # the gallop: open, muted, muted on every beat; the third beat leans on the flat second
        if sec in ('A', 'A2'):
            for beat in range(4):
                iv = 1 if beat == 2 else 0
                for k, muted in ((0, 0), (1, 1), (2, 1)):
                    for take in (0, 1):
                        mx.add('gtr', at(b, beat * 3 + k) + 0.004 * take,
                               guitar(root + 12 + iv, tr * (0.9 if muted else 1.5), 0.7 if muted else 1.0, muted=bool(muted),
                                      take=take, drive=17))
                mx.add('bass', at(b, beat * 3), reese(root + 12 + iv, tr * 2.6, 0.85, cutoff=900))
            if b % 4 == 3:
                mx.add('stab', at(b, 9), stab([m + 12 for m in voic], 0.85))
        if bsec:
            for take in (0, 1):
                mx.add('gtr', mx.bar(b) + 0.004 * take, guitar(root + 12, mx.beat * 3.85, 0.9, take=take, drive=16))
            mx.add('bass', mx.bar(b), reese(root + 12, mx.beat * 3.9, 0.85, cutoff=700))
            mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.26, 'ah', attack=0.6, release=1.2))
    phrase3(mx, 'brass', MA, 16, br(0.55, attack=0.1))
    phrase3(mx, 'brass', MA, 20, br(0.55, attack=0.1))
    for s_ in (24, 28):
        phrase3(mx, 'brass', MB, s_, br(0.65, attack=0.1))
    for s_ in (32, 36):
        phrase3(mx, 'piano', MA, s_, pn(0.5))
        phrase3(mx, 'buzz', MA, s_, lambda m, d: buzz_pluck(m - 12, d, 0.4, buzz=0.5, p=0.35))
    phrase3(mx, 'reed', MA, 36, ny(0.5))
    for s_ in (44, 48):
        phrase3(mx, 'lead', MA, s_, T)
    for s_ in (52, 56):
        phrase3(mx, 'brass', MB, s_, br(0.65, attack=0.1))
        phrase3(mx, 'lead', MB, s_, T)
    for k in (0, 3, 6, 9):
        mx.add('stab', at(60, k), stab([N('F#3'), N('C#4'), N('G4')], 1.0 if k == 9 else 0.8, dur=0.5))
        mx.add('kick', at(60, k), boom(1.0))
    phrase3(mx, 'piano', MA, 60, pn(0.45))
    finish(mx, '40', {
        'frame': {'rev': [('hall', 0.3)]}, 'tom': {'rev': [('hall', 0.25)]}, 'kick': {'rev': [('room', 0.1)]},
        'snare': {'rev': [('room', 0.15)]}, 'hats': {}, 'gtr': {'sc': 0.15}, 'bass': {'sc': 0.3},
        'stab': {'rev': [('hall', 0.25)]}, 'pad': {'rev': [('big', 0.4)]}, 'choir': {'rev': [('big', 0.4)]},
        'brass': {'rev': [('hall', 0.3)]}, 'piano': {'lp': 4800, 'rev': [('big', 0.4)]},
        'buzz': {'lp': 6000, 'rev': [('hall', 0.3)]}, 'reed': {'rev': [('big', 0.4)]},
        'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]},
    }, {'frame': -18, 'tom': -20, 'kick': -15, 'snare': -17, 'hats': -29, 'gtr': -18, 'bass': -18, 'stab': -21,
        'pad': -27, 'choir': -24, 'brass': -19, 'piano': -18, 'buzz': -22, 'reed': -19, 'lead': -18},
        dict(drive=1.9, wow=0.0006))


# =====================================================================================================
def t41():
    """Molten. C# Phrygian, 100 BPM, layered like Kiln and Mycelium: a calm piece plus a battle layer in sync."""
    BPM, BARS = 100, 72
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 24, 'A'), (24, 32, 'B'), (32, 40, 'brk'), (40, 56, 'A2'), (56, 64, 'B2'), (64, 72, 'out')])
    CHA = [(N('C#2'), [N('E3'), N('G#3'), N('C#4')]), (N('D2'), [N('F#3'), N('A3'), N('D4')]),
           (N('C#2'), [N('E3'), N('G#3'), N('C#4')]), (N('B1'), [N('D3'), N('F#3'), N('B3')])]
    CHB = [(N('A1'), [N('E3'), N('A3'), N('C#4')]), (N('D2'), [N('F#3'), N('A3'), N('D4')]),
           (N('F#1'), [N('F#3'), N('A3'), N('C#4')]), (N('G#1'), [N('G#3'), N('C4'), N('D#4')])]
    MA = [(0, 0, 8, 'G#4'), (0, 8, 4, 'A4'), (0, 12, 4, 'G#4'), (1, 0, 8, 'F#4'), (1, 8, 8, 'A4'),
          (2, 0, 8, 'C#5'), (2, 8, 4, 'D5'), (2, 12, 4, 'C#5'), (3, 0, 16, 'B4'),
          (4, 0, 8, 'G#4'), (4, 8, 4, 'A4'), (4, 12, 4, 'G#4'), (5, 0, 8, 'F#4'), (5, 8, 8, 'D5'),
          (6, 0, 8, 'E5'), (6, 8, 4, 'D5'), (6, 12, 4, 'C#5'), (7, 0, 16, 'D5')]
    MB = [(0, 0, 8, 'E5'), (0, 8, 8, 'C#5'), (1, 0, 8, 'F#5'), (1, 8, 8, 'D5'), (2, 0, 8, 'C#5'), (2, 8, 8, 'A4'),
          (3, 0, 6, 'A4'), (3, 6, 2, 'G#4'), (3, 8, 8, 'C5')]
    RIFF = [(0, 0, 0, 2), (2, 0, 1, 1), (3, 0, 1, 1), (4, 1, 0, 2), (6, 0, 1, 1), (7, 0, 1, 1), (8, 0, 0, 2),
            (10, 1, 0, 1), (11, 0, 1, 1), (12, 3, 0, 2), (14, 1, 0, 2)]
    OST = [0, 7, 12, 7, 1, 7, 12, 7]   # C# G# C# G# D ...: the buzz ostinato in 8ths, on the chord's root
    mx.add('magma', 0, magma(BARS * mx.beat * 4 + 6, vol=0.45, seed=411))
    for b in range(BARS):
        sec = S(b)
        bsec = sec in ('B', 'B2')
        root, voic = chord_at(S, CHA, CHB, b, BARS - 1)
        busy = sec in ('A', 'A2') or bsec
        # ---------------- calm part (always playing)
        mx.add('piano', mx.bar(b), P(root + 12, mx.beat * 4, 0.42))
        picks = [(4, voic[-1]), (8, voic[0]), (12, voic[1])] if b % 2 == 0 else [(6, voic[1]), (10, voic[-1]), (14, voic[0])]
        for st, m in picks:
            mx.add('piano', mx.step(b, st), P(m + 12, (16 - st) * s16, 0.28))
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1000, attack=0.7, release=1.3, voices=3))
        if busy or sec == 'brk':
            base = N('C3') + (root - N('C3')) % 12          # the chord root, between C3 and B3
            for i, iv in enumerate(OST):
                if sec == 'brk' and i % 2:
                    continue
                if iv == 1 and root % 12 != N('C#2') % 12:
                    iv = 0                                   # the flat second only over the home chord
                mx.add('buzz', mx.step(b, i * 2), buzz_pluck(base + iv, s16 * 2.2, 0.4 if i % 4 == 0 else 0.3,
                                                             buzz=0.5, p=-0.3))
        if bsec or sec == 'brk':
            mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.27, 'oo' if sec == 'brk' else 'ah', attack=0.8, release=1.2))
        if not busy and b >= 2 and b < 70:
            mx.add('frame', mx.bar(b), frame_drum(0.55, m=N('C#2'), decay=0.55))
            mx.add('frame', mx.step(b, 10), frame_drum(0.35, m=N('C#2'), decay=0.45, slap=0.15))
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
                for st in (4, 12, 14):
                    mx.add('wardrum', mx.step(b, st), frame_drum(0.6, m=N('C#2'), p=0.3))
                if sec == 'B2' and b % 2 == 0:
                    mx.add('stab', mx.bar(b), stab([m + 12 for m in voic], 0.85, cutoff=3000))
            else:
                for st in (0, 6, 10) if b % 2 == 0 else (0, 3, 6, 10):
                    mx.add('kick', mx.step(b, st), kick(1.0 if st == 0 else 0.85))
                for st in (4, 12):
                    mx.add('snare', mx.step(b, st), snare(1.0))
                for st in range(0, 16, 2):
                    mx.add('hats', mx.step(b, st), hat(0.4 if st % 4 == 0 else 0.25))
                for st, iv, muted, ln in RIFF:
                    for take in (0, 1):
                        mx.add('gtr', mx.step(b, st) + 0.004 * take,
                               guitar(root + 12 + iv, ln * s16 * 0.9, 0.75 if muted else 1.0, muted=bool(muted), take=take, drive=16))
                for st in range(0, 16, 2):
                    mx.add('bass', mx.step(b, st), reese(root + 12 + (1 if st == 4 else 0), s16 * 1.7, 0.85, cutoff=850))
                for st in (2, 14):
                    mx.add('wardrum', mx.step(b, st), frame_drum(0.5, m=N('C#2'), p=-0.3))
                if b % 4 == 1:
                    mx.add('stab', mx.bar(b), stab([m + 12 for m in voic], 0.85))
                if b % 8 == 7:
                    for st in (12, 13, 14, 15):
                        mx.add('snare', mx.step(b, st), snare(0.4 + 0.1 * (st - 12), gated=False))
        else:
            # the battle layer keeps a low pulse in the quiet sections
            mx.add('tom', mx.step(b, 0), tom(root + 12, 0.8, decay=0.5))
            mx.add('tom', mx.step(b, 10), tom(root + 12, 0.5, decay=0.4))
            for st in range(0, 16, 4):
                for take in (0, 1):
                    mx.add('gtr', mx.step(b, st) + 0.004 * take, guitar(root + 12, s16 * 0.8, 0.6, muted=True, take=take, drive=15))
    phrase(mx, 'piano', MA, 16, pn(0.55))
    for s_ in (24, 28):
        phrase(mx, 'piano', MB, s_, pn(0.55))
    phrase(mx, 'piano', MA, 32, pn(0.55), transpose=12)
    phrase(mx, 'reed', MA, 32, ny(0.45))
    phrase(mx, 'piano', MA, 40, pn(0.55))
    phrase(mx, 'piano', MA, 48, pn(0.55))
    phrase(mx, 'lead', MA, 48, T)
    for s_ in (56, 60):
        phrase(mx, 'piano', MB, s_, pn(0.55))
        phrase(mx, 'lead', MB, s_, T)
    phrase(mx, 'piano', MA[:len(MA) // 2], 64, pn(0.5))
    calm = ['piano', 'pad', 'choir', 'buzz', 'magma', 'frame', 'reed']
    battle = ['kick', 'snare', 'hats', 'gtr', 'brass_lo', 'stab', 'bass', 'wardrum', 'tom', 'lead']
    procs = {
        'piano': {'lp': 4600, 'rev': [('big', 0.42)]}, 'pad': {'rev': [('big', 0.4)]}, 'choir': {'rev': [('big', 0.45)]},
        'buzz': {'lp': 6000, 'delay': (0.75, 0.25, 0.15), 'rev': [('hall', 0.3)]}, 'magma': {'rev': [('room', 0.2)]},
        'frame': {'lp': 4000, 'rev': [('big', 0.35)]}, 'reed': {'rev': [('big', 0.4)]},
        'kick': {'rev': [('room', 0.1)]}, 'snare': {'rev': [('room', 0.15), ('hall', 0.08)]}, 'hats': {'lp': 10000},
        'gtr': {'sc': 0.15}, 'brass_lo': {'rev': [('hall', 0.3)]}, 'stab': {'rev': [('hall', 0.3)]},
        'bass': {'lp': 2000, 'sc': 0.3}, 'wardrum': {'rev': [('hall', 0.25)]}, 'tom': {'rev': [('hall', 0.25)]},
        'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]},
    }
    targets = {'piano': -17, 'pad': -26, 'choir': -24, 'buzz': -23, 'magma': -28, 'frame': -21, 'reed': -19,
               'kick': -15, 'snare': -17, 'hats': -29, 'gtr': -18, 'brass_lo': -23, 'stab': -21, 'bass': -18,
               'wardrum': -21, 'tom': -20, 'lead': -18}
    finish(mx, '41', procs, targets, dict(drive=1.6, wow=0.0008), stems={'calm': calm, 'battle': battle})


# =====================================================================================================
def t42():
    """Turning. A Phrygian, 72 BPM, night: a piglin far from the netherrack. The piano slides out of tune as it goes."""
    BPM, BARS = 72, 44
    mx = Mix(BARS * 4 * 60 / BPM + 8, BPM)
    s16 = mx.beat / 4
    S = sections([(0, 8, 'intro'), (8, 20, 'A'), (20, 28, 'B'), (28, 36, 'A2'), (36, 44, 'out')])
    CHA = [(N('A1'), [N('C4'), N('E4'), N('A4')]), (N('Bb1'), [N('D4'), N('F4'), N('Bb4')]),
           (N('A1'), [N('C4'), N('E4'), N('A4')]), (N('G1'), [N('Bb3'), N('D4'), N('G4')])]
    CHB = [(N('F1'), [N('A3'), N('C4'), N('F4')]), (N('Bb1'), [N('Bb3'), N('D4'), N('F4')]),
           (N('D2'), [N('A3'), N('D4'), N('F4')]), (N('E1'), [N('G#3'), N('B3'), N('E4')])]
    MA = [(0, 0, 8, 'E5'), (0, 8, 4, 'F5'), (0, 12, 4, 'E5'), (1, 0, 8, 'D5'), (1, 8, 8, 'F5'),
          (2, 0, 6, 'E5'), (2, 6, 2, 'D5'), (2, 8, 8, 'C5'), (3, 0, 16, 'D5')]
    MB = [(0, 0, 8, 'C5'), (0, 8, 8, 'A4'), (1, 0, 8, 'D5'), (1, 8, 8, 'F5'), (2, 0, 8, 'A5'), (2, 8, 8, 'F5'),
          (3, 0, 6, 'F5'), (3, 6, 2, 'E5'), (3, 8, 8, 'G#4')]

    def drift(b):
        """How far flat the 'turning' instruments are by bar b (semitones): nothing at first, a third of a tone by the end."""
        return -0.32 * min(1.0, max(0.0, (b - 6) / 34)) ** 1.6

    def dp(vel):
        return lambda m, d: P(m, d, vel)

    for b in range(BARS):
        sec = S(b)
        root, voic = (CHB if sec == 'B' else CHA)[b % 4] if b < 43 else CHA[0]
        d = drift(b)
        mx.add('piano', mx.bar(b), P(root + 12 + d, mx.beat * 4, 0.42))
        picks = [(4, voic[-1]), (8, voic[0]), (12, voic[1])] if b % 2 == 0 else [(6, voic[1]), (10, voic[-1]), (14, voic[0])]
        for st, m in picks:
            mx.add('piano', mx.step(b, st), P(m + d, (16 - st) * s16, 0.28))
        # an in-tune pad stays put, so the drift is heard against it
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.26, cutoff=900, attack=1.0, release=1.5, voices=3))
        # the buzzing string: bright and in tune at the start, dulls and goes flat with the piano
        if b < 43 and b % 2 == 0:
            for bt, iv in ((0, 0), (1.5, 7), (2, 12), (3, 1)):
                mx.add('buzz', mx.bar(b, bt), buzz_pluck(N('A2') + iv + d, mx.beat * 1.4, 0.4,
                                                         buzz=max(0.05, 0.65 - b * 0.015), bright=max(0.15, 0.6 - b * 0.01), p=-0.35))
        if sec in ('A', 'B', 'A2'):
            for st, v in ((0, 0.6), (10, 0.45)):
                mx.add('kick', mx.step(b, st), soft_kick(v))
            mx.add('snare', mx.step(b, 8), soft_snare(0.45))
            for st in range(0, 16, 2):
                mx.add('hats', mx.step(b, st), shaker(0.16 if st % 4 == 0 else 0.1, p=0.3))
            mx.add('bass', mx.bar(b), sub(root + 12, mx.beat * 3.8, 0.65))
            if b % 2 == 1:
                mx.add('frame', mx.step(b, 14), frame_drum(0.35, m=N('A1'), decay=0.4, slap=0.15))
        if sec == 'B':
            mx.add('choir', mx.bar(b), choir(voic, mx.beat * 4, 0.26, 'oo', attack=1.0, release=1.3))
            mx.add('brass', mx.bar(b), brass([root + 12], mx.beat * 3.9, 0.4, attack=0.6, bright=1000))
        # late on, the Blight-ish things creep in: a low drone, the odd clicking tick
        if b >= 28:
            for _ in range(b % 3):
                mx.add('click', mx.step(b, int(rng.integers(0, 16))), sculk_click(rng.uniform(0.1, 0.25), p=rng.uniform(-0.8, 0.8)))
    mx.add('drone', mx.bar(26), drone(N('A1') - 0.3, (BARS - 26) * mx.beat * 4 + 6, vol=0.4, grit=0.25))
    phrase(mx, 'reed', MA, 4, ny(0.5))
    for s_ in (8, 12, 16):
        phrase(mx, 'piano', MA, s_, lambda m, dd, s_=s_: P(m + drift(s_), dd, 0.5))
    phrase(mx, 'reed', MA, 16, ny(0.4, transpose=-12))
    for s_ in (20, 24):
        phrase(mx, 'piano', MB, s_, lambda m, dd, s_=s_: P(m + drift(s_ + 2), dd, 0.5))
    for s_ in (28, 32):
        phrase(mx, 'piano', MA, s_, lambda m, dd, s_=s_: P(m + 12 + drift(s_ + 2), dd, 0.5))
    phrase(mx, 'piano', MA, 36, lambda m, dd: P(m + drift(38), dd, 0.42))
    finish(mx, '42', {
        'piano': {'lp': 4400, 'rev': [('big', 0.45)]}, 'pad': {'rev': [('big', 0.4)]},
        'buzz': {'lp': 5500, 'delay': (1.5, 0.3, 0.2), 'rev': [('big', 0.35)]}, 'kick': {'lp': 3000, 'rev': [('room', 0.15)]},
        'snare': {'lp': 6000, 'rev': [('hall', 0.3)]}, 'hats': {'lp': 8000, 'rev': [('room', 0.2)]}, 'bass': {'lp': 400},
        'frame': {'rev': [('big', 0.35)]}, 'choir': {'rev': [('big', 0.45)]}, 'brass': {'rev': [('big', 0.35)]},
        'click': {'rev': [('big', 0.4)]}, 'drone': {'lp': 600}, 'reed': {'rev': [('big', 0.45)]},
    }, {'piano': -18, 'pad': -27, 'buzz': -24, 'kick': -22, 'snare': -25, 'hats': -31, 'bass': -22, 'frame': -24,
        'choir': -25, 'brass': -24, 'click': -29, 'drone': -26, 'reed': -19}, dict(drive=1.4, wow=0.0016, hiss_db=-56))


# =====================================================================================================
def t43():
    """Lava Sea. F Phrygian, 84 BPM: a strider's slow walk across the lava."""
    BPM, BARS = 84, 56
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    SW = 0.04
    S = sections([(0, 4, 'intro'), (4, 20, 'A'), (20, 28, 'B'), (28, 32, 'brk'), (32, 48, 'A2'), (48, 56, 'out')])
    CHA = [(N('F1'), [N('Ab3'), N('C4'), N('Eb4')]), (N('Gb1'), [N('Bb3'), N('Db4'), N('F4')]),
           (N('F1'), [N('Ab3'), N('C4'), N('Eb4')]), (N('Eb1'), [N('Gb3'), N('Bb3'), N('Db4')])]
    CHB = [(N('Db2'), [N('F3'), N('Ab3'), N('C4')]), (N('Gb1'), [N('F3'), N('Bb3'), N('Db4')]),
           (N('Bb1'), [N('F3'), N('Bb3'), N('Db4')]), (N('C2'), [N('E3'), N('G3'), N('Bb3')])]
    MA = [(0, 0, 4, 'C5'), (0, 4, 4, 'Db5'), (0, 8, 8, 'C5'), (1, 0, 8, 'Bb4'), (1, 8, 8, 'Db5'),
          (2, 0, 6, 'Ab4'), (2, 6, 2, 'Bb4'), (2, 8, 8, 'C5'), (3, 0, 16, 'Bb4'),
          (4, 0, 4, 'C5'), (4, 4, 4, 'Db5'), (4, 8, 8, 'F5'), (5, 0, 8, 'Eb5'), (5, 8, 8, 'Db5'),
          (6, 0, 6, 'C5'), (6, 6, 2, 'Bb4'), (6, 8, 8, 'Ab4'), (7, 0, 16, 'Gb4')]
    MB = [(0, 0, 8, 'Ab4'), (0, 8, 8, 'C5'), (1, 0, 8, 'Bb4'), (1, 8, 8, 'Db5'), (2, 0, 8, 'F5'), (2, 8, 8, 'Db5'),
          (3, 0, 6, 'Db5'), (3, 6, 2, 'C5'), (3, 8, 8, 'E5')]

    def t(b, st):
        return mx.step(b, st) + (SW if st % 2 else 0)

    mx.add('magma', 0, magma(BARS * mx.beat * 4 + 6, vol=0.45, seed=431, bubbles=2.0))
    for b in range(BARS):
        sec = S(b)
        root, voic = (CHB if sec == 'B' else CHA)[b % 4] if b < 55 else CHA[0]
        beat_on = sec in ('A', 'B', 'A2')
        for st, ln in ((0, 10), (10, 6)) if b < 55 else ((0, 16),):
            for i, m in enumerate(voic):
                mx.add('ep', t(b, st) + i * 0.012, epiano(m, 0.42 if st == 0 else 0.3, ln * s16, p=-0.25 + 0.15 * i))
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.28, cutoff=850, attack=0.8, release=1.5, voices=3))
        if beat_on:
            # a strider's gait: heavy step, drag, heavy step
            for st, v in ((0, 0.95), (6, 0.55), (10, 0.85)):
                mx.add('kick', t(b, st), kick(v, punch=0.6))
            for st in (4, 12):
                mx.add('snare', t(b, st), snare(0.6, gated=False))
                mx.add('snare', t(b, st), soft_snare(0.45))
            for st in range(0, 16, 2):
                mx.add('clack', t(b, st), clack(0.3 if st % 4 == 0 else 0.18, p=0.35))
            mx.add('frame', t(b, 14), frame_drum(0.35, m=N('F1'), decay=0.4))
            mx.add('bass', t(b, 0), sub(root + 12, mx.beat * 1.7, 0.8))
            mx.add('bass', t(b, 6), sub(root + 13, mx.beat * 0.4, 0.5))
            mx.add('bass', t(b, 10), sub(root + 12 + (7 if b % 2 else 12), mx.beat * 1.4, 0.65))
        if sec in ('A', 'A2') and b % 2 == 1:
            for st, iv in ((8, 0), (10, 1), (11, 0), (14, -2)):
                mx.add('buzz', t(b, st), buzz_pluck(N('F3') + iv, s16 * 1.8, 0.4, buzz=0.5, p=0.35, bend=0.5 if iv == 1 else 0))
        if sec in ('B', 'brk'):
            mx.add('choir', mx.bar(b), choir(voic[:3], mx.beat * 4, 0.26, 'oo', attack=0.8, release=1.2))
        if sec == 'B' and b % 2 == 0:
            for take in (0, 1):
                mx.add('gtr', mx.bar(b) + 0.01 * take, swell(root + 24, mx.beat * 7.5, 0.5, take, attack=mx.beat * 2))
    phrase(mx, 'piano', MA, 12, pn(0.5), swing=SW)
    for s_ in (20, 24):
        phrase(mx, 'piano', MB, s_, pn(0.5), swing=SW)
        phrase(mx, 'brass', MB, s_, lambda m, d: brass([m - 12], d * 0.95, 0.4, attack=0.25), swing=SW)
    phrase(mx, 'reed', MA[:9], 28, ny(0.5), swing=SW)
    phrase(mx, 'piano', MA, 32, pn(0.5), swing=SW)
    phrase(mx, 'reed', MA, 40, ny(0.5), swing=SW)
    phrase(mx, 'piano', MA, 40, pn(0.42), swing=SW, transpose=-12)
    phrase(mx, 'piano', MA, 48, pn(0.45), swing=SW)
    finish(mx, '43', {
        'magma': {'rev': [('room', 0.2)]}, 'ep': {'rev': [('hall', 0.3)]}, 'pad': {'rev': [('big', 0.4)]},
        'kick': {'lp': 5000, 'rev': [('room', 0.12)]}, 'snare': {'lp': 5000, 'clip': 0.35, 'rev': [('room', 0.2), ('hall', 0.1)]},
        'clack': {'lp': 8000, 'rev': [('room', 0.25)]}, 'frame': {'rev': [('hall', 0.3)]}, 'bass': {'lp': 450, 'sc': 0.2},
        'buzz': {'lp': 6000, 'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]}, 'choir': {'rev': [('big', 0.45)]},
        'gtr': {'rev': [('big', 0.45)]}, 'piano': {'lp': 4500, 'rev': [('big', 0.4)]}, 'brass': {'rev': [('hall', 0.3)]},
        'reed': {'delay': (0.75, 0.25, 0.15), 'rev': [('big', 0.4)]},
    }, {'magma': -29, 'ep': -21, 'pad': -27, 'kick': -16, 'snare': -19, 'clack': -29, 'frame': -23, 'bass': -18,
        'buzz': -22, 'choir': -24, 'gtr': -23, 'piano': -18, 'brass': -24, 'reed': -19}, dict(drive=1.5, wow=0.0016, hiss_db=-55))


if __name__ == '__main__':
    {'34': t34, '35': t35, '36': t36, '37': t37, '38': t38, '39': t39, '40': t40, '41': t41, '42': t42, '43': t43}[sys.argv[1]]()
