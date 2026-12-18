"""Six standalone sketches, C&C sounds with a C418 feel, spread from soft to loud and smooth to rough.
Usage: python3 tracks.py <1-6>
1 Ironworks       loud / rough    industrial march, chugging guitar, synth stabs, felt piano tune
2 Starfall Drift  mid / smooth    ambient breakbeat at 172, rolling sub, electric piano, slow piano tune
3 Copper Groove   mid / rough     funk breakbeat, wah guitar, slap-ish bass, electric piano
4 Night Watch     soft / rough    tension: ticking, pulsing sub, metal scrapes, gritty guitar swells
5 Overgrowth      loud / smooth   electro: four-on-the-floor, sequenced bass, square arp, lead
6 Briefing        soft / smooth   trip-hop: lazy beat, electric piano, clean guitar, heavy tape warmth
All melodies are original. No chimes or bells.
"""
import sys
import numpy as np
from scipy.io import wavfile
from synth import *

N = note
IR = {'hall': make_ir(3.0, 4500, 0.03, seed=41), 'room': make_ir(0.7, 7000, 0.006, seed=42),
      'big': make_ir(4.5, 3500, 0.05, seed=43)}


def mel(mx, bus, phrase, start, fn, transpose=0, **kw):
    s16 = mx.beat / 4
    for bo, st, ln, nm in phrase:
        mx.add(bus, mx.step(start + bo, st), fn(N(nm) + transpose, ln * s16, **kw), jitter=0.006)


def P(m, dur, vel=0.5):
    return piano(m, vel=vel, dur=dur + 0.5)


def finish(mx, name, procs, targets, tape_kw, fade=3.0, stems=None):
    beat = mx.beat
    buses = {}
    for bus, pr in procs.items():
        x = mx.get(bus)
        if np.abs(x).max() < 1e-7:
            continue
        if 'hp' in pr:
            x = hp(x, pr['hp'])
        if 'lp' in pr:
            x = lp(x, pr['lp'])
        if 'sc' in pr:
            x = sidechain(x, mx.get('kick'), pr['sc'])
        if 'delay' in pr:
            b, fb, wet = pr['delay']
            x = delay(x, b * beat, fb, wet)
        if 'clip' in pr:
            x = np.tanh(x / pr['clip']) * pr['clip']
        if 'rev' in pr:
            for irk, wet in pr['rev']:
                x = reverb(x, IR[irk], wet)
        buses[bus] = x
        if bus != 'kick':          # the raw bus is done with (the kick stays: later buses sidechain off it)
            mx.buses.pop(bus, None)
    parts = automix_parts(buses, targets)
    buses.clear()          # free the raw buses before the stems (layered tracks ran out of memory); output is unchanged
    mx.buses.clear()
    mix = sum(parts.values())
    mix = hp(mix, 28)
    mix = tape(mix, **tape_kw)
    n = len(mix)
    f = np.ones(n)
    fl = int(fade * SR)
    f[-fl:] = np.linspace(1, 0, fl) ** 2
    out = master(mix * f[:, None])
    wavfile.write(f'out/trk{name}.wav', SR, (out * 32767).astype(np.int16))
    if stems:
        # stems that add back up to the mix: same processing, one shared linear gain (no soft clip)
        peak = np.abs(hp(mix, 28) * f[:, None]).max() + 1e-9
        for stem, keys in stems.items():
            sx = sum(parts[k] for k in keys if k in parts)
            sx = tape(hp(sx, 28), **tape_kw) * f[:, None]
            sx = hp(sx, 28) / peak * 0.89
            wavfile.write(f'out/trk{name}_{stem}.wav', SR, (np.clip(sx, -1, 1) * 32767).astype(np.int16))
    print('done', name, file=sys.stderr)


# =====================================================================================================
def t1():
    """Ironworks. E minor, 118 BPM."""
    BPM, BARS = 118, 40
    mx = Mix(BARS * 4 * 60 / BPM + 5, BPM)
    s16 = mx.beat / 4
    CH = [  # root (bass), guitar root, pad voicing
        (N('E1'), N('E2'), [N('G3'), N('B3'), N('D4'), N('F#4')]),
        (N('C2'), N('C3'), [N('E3'), N('G3'), N('B3'), N('D4')]),
        (N('A1'), N('A2'), [N('C4'), N('E4'), N('G4'), N('B4')]),
        (N('B1'), N('B2'), [N('A3'), N('B3'), N('E4'), N('F#4')]),
    ]
    MEL = [(0, 0, 4, 'B4'), (0, 4, 2, 'G4'), (0, 6, 2, 'A4'), (0, 8, 4, 'B4'), (0, 12, 4, 'D5'),
           (1, 0, 8, 'E5'), (1, 8, 4, 'D5'), (1, 12, 4, 'B4'),
           (2, 0, 4, 'C5'), (2, 4, 2, 'B4'), (2, 6, 2, 'A4'), (2, 8, 4, 'G4'), (2, 12, 4, 'A4'),
           (3, 0, 12, 'F#4'),
           (4, 0, 4, 'B4'), (4, 4, 2, 'G4'), (4, 6, 2, 'A4'), (4, 8, 4, 'B4'), (4, 12, 4, 'E5'),
           (5, 0, 8, 'G5'), (5, 8, 4, 'F#5'), (5, 12, 4, 'E5'),
           (6, 0, 4, 'D5'), (6, 4, 2, 'C5'), (6, 6, 2, 'B4'), (6, 8, 4, 'A4'), (6, 12, 4, 'C5'),
           (7, 0, 16, 'B4')]
    GTR = [(0, 0, 2), (2, 1, 1), (3, 1, 1), (4, 1, 1), (5, 0, 1), (6, 1, 1), (7, 1, 1), (8, 0, 2),
           (10, 1, 1), (11, 0, 1), (12, 1, 1), (13, 1, 1), (14, 0, 2)]   # (step, muted, len)
    for b in range(BARS):
        root, groot, voic = CH[b % 4] if b < 36 else CH[0]
        riff = 4 <= b < 20 or 24 <= b < 36
        # pad all the way, louder in the quiet parts
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1600, attack=0.4, release=1.0, voices=3))
        # industrial metal loop in the intro and breakdown
        if b < 4 or 20 <= b < 24:
            for st, m in ((0, 'E5'), (3, 'G5'), (6, 'E5'), (10, 'B5'), (13, 'E5')):
                mx.add('metal', mx.step(b, st), anvil(N(m) - 5, 0.5 if st else 0.8, p=0.4 if st % 2 else -0.4))
            for st in (0, 8):
                mx.add('kick', mx.step(b, st), kick(0.5 + 0.1 * (b % 4), punch=0.6))
            if b in (3, 23):
                mx.add('fx', mx.bar(b), riser(mx.beat * 4, 0.3))
                for st in range(8, 16):
                    mx.add('snare', mx.step(b, st), snare(0.3 + 0.08 * (st - 8), gated=False))
            # piano: sparse chord tones (C418 colour over the factory)
            for st, i in ((2, 3), (7, 1), (11, 2)):
                mx.add('piano', mx.step(b, st), P(voic[i] + 12, (16 - st) * s16, 0.35))
            if 20 <= b < 24:
                for take in (0, 1):
                    mx.add('gtr', mx.bar(b) + 0.004 * take, guitar(groot, mx.beat * 4, 0.7, take=take))
        if riff:
            for st in range(0, 16, 4):
                mx.add('kick', mx.step(b, st), kick(1.0))
            mx.add('kick', mx.step(b, 14), kick(0.7))
            for st in (4, 12):
                mx.add('snare', mx.step(b, st), snare(1.0))
            if b % 4 == 3:
                for st in (13, 14, 15):
                    mx.add('snare', mx.step(b, st), snare(0.4, gated=False))
            for st in range(16):
                mx.add('hats', mx.step(b, st), hat(0.5 if st % 2 == 0 else 0.3, open_=(st == 14)))
            for st, muted, ln in GTR:
                for take in (0, 1):
                    mx.add('gtr', mx.step(b, st) + 0.004 * take,
                           guitar(groot, ln * s16 * 0.9, 0.75 if muted else 1.0, muted=bool(muted), take=take))
                mx.add('bass', mx.step(b, st), bass(root + 12, ln * s16 * 0.85, 0.9 if not muted else 0.7))
            mx.add('stab', mx.bar(b), stab([m + 12 for m in voic[:3]], 0.9))
            if b % 2 == 1:
                mx.add('metal', mx.step(b, 10), anvil(N('A5'), 0.6, p=0.3))
    mel(mx, 'piano', MEL, 12, P, vel=0.6)
    mel(mx, 'piano', MEL, 24, P, vel=0.6)
    mel(mx, 'piano', MEL[:13], 20, P, vel=0.45)                # breakdown: piano alone
    mel(mx, 'lead', MEL, 28, lambda m, d: lead(m, d * 0.95, 0.5), transpose=12)
    for k, beat_ in enumerate((0, 0.75, 2)):                    # ending hits
        mx.add('stab', mx.bar(36, beat_), stab([N('E3'), N('B3'), N('G4')], 1.0, dur=0.6))
        mx.add('kick', mx.bar(36, beat_), boom(0.9))
    mel(mx, 'piano', MEL[-6:], 34, P, vel=0.5)
    finish(mx, '1', {
        'kick': {'rev': [('room', 0.1)]}, 'snare': {'rev': [('room', 0.15)]}, 'hats': {},
        'metal': {'rev': [('hall', 0.35)]}, 'gtr': {'sc': 0.15}, 'bass': {'lp': 2500, 'sc': 0.3},
        'stab': {'rev': [('hall', 0.25)]}, 'pad': {'sc': 0.4, 'rev': [('hall', 0.3)]},
        'piano': {'lp': 5000, 'rev': [('hall', 0.35)]}, 'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.25)]},
        'fx': {'rev': [('hall', 0.3)]},
    }, {'kick': -15, 'snare': -18, 'hats': -29, 'metal': -24, 'gtr': -18, 'bass': -19, 'stab': -21,
        'pad': -26, 'piano': -18, 'lead': -21, 'fx': -28}, dict(drive=1.8, wow=0.0006))


# =====================================================================================================
def t2():
    """Starfall Drift. F major / Lydian, 172 BPM half-time breakbeat."""
    BPM, BARS = 172, 64
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    CH = [(N('F1'), [N('A3'), N('C4'), N('E4'), N('G4')]), (N('E2'), [N('G3'), N('B3'), N('D4')]),
          (N('D2'), [N('F3'), N('A3'), N('C4'), N('E4')]), (N('Bb1'), [N('D4'), N('E4'), N('A4')])]
    MEL = [(0, 0, 8, 'A4'), (0, 8, 8, 'C5'), (1, 0, 16, 'E5'), (2, 0, 8, 'D5'), (2, 8, 8, 'B4'), (3, 0, 16, 'G4'),
           (4, 0, 8, 'F4'), (4, 8, 8, 'A4'), (5, 0, 16, 'C5'), (6, 0, 12, 'D5'), (6, 12, 4, 'E5'), (7, 0, 16, 'E5')]
    for b in range(BARS):
        root, voic = CH[(b // 2) % 4]
        drums = 8 <= b < 24 or 32 <= b < 56
        if b % 2 == 0:
            mx.add('pad', mx.bar(b), pad(voic, mx.beat * 8 + 0.1, vol=0.3, cutoff=1300, attack=1.0, release=1.5, voices=3))
            for i, m in enumerate(voic):
                mx.add('ep', mx.bar(b) + i * 0.02, epiano(m, 0.45, mx.beat * 3.5, p=-0.2 + 0.15 * i))
            mx.add('ep', mx.bar(b + 1, 1.5), epiano(voic[-1] + 12, 0.3, mx.beat * 2, p=0.3))
        if b >= 4 and b < 60:
            # rolling sub: long root, an octave pop on the 'and' of 3
            mx.add('bass', mx.bar(b), sub(root + 12, mx.beat * 2.8, 0.8))
            mx.add('bass', mx.bar(b, 3), sub(root + 12 + (12 if b % 4 == 3 else 7), mx.beat * 0.9, 0.6))
        if drums:
            k = [0, 10] if b % 2 == 0 else [0, 6, 10]
            for st in k:
                mx.add('kick', mx.step(b, st), soft_kick(0.9))
            for st in (4, 12):
                mx.add('snare', mx.step(b, st), snare(0.75, gated=False))
            for st in (7, 9, 15) if b % 2 else (9, 14):
                mx.add('snare', mx.step(b, st), soft_snare(0.22, p=-0.15))
            for st in range(16):
                mx.add('hats', mx.step(b, st), shaker(0.3 if st % 2 == 0 else 0.18, p=0.3))
                if st % 4 == 2:
                    mx.add('hats', mx.step(b, st), hat(0.2, p=-0.2))
        if b in (7, 31):
            mx.add('fx', mx.bar(b - 1), riser(mx.beat * 8, 0.2))
    mel(mx, 'piano', MEL, 24, P, vel=0.55)
    mel(mx, 'piano', MEL, 40, P, vel=0.55)
    mel(mx, 'piano', MEL, 48, P, transpose=12, vel=0.42)
    finish(mx, '2', {
        'kick': {'rev': [('room', 0.1)]}, 'snare': {'lp': 9000, 'rev': [('room', 0.12), ('hall', 0.12)]},
        'hats': {'rev': [('hall', 0.1)]}, 'bass': {'lp': 600, 'sc': 0.25},
        'pad': {'sc': 0.3, 'rev': [('big', 0.4)]}, 'ep': {'delay': (1.5, 0.35, 0.25), 'rev': [('hall', 0.35)]},
        'piano': {'lp': 5000, 'rev': [('big', 0.4)]}, 'fx': {'rev': [('hall', 0.3)]},
    }, {'kick': -17, 'snare': -20, 'hats': -28, 'bass': -18, 'pad': -23, 'ep': -21, 'piano': -18, 'fx': -29},
        dict(drive=1.2, wow=0.0010))


# =====================================================================================================
def t3():
    """Copper Groove. A dorian, 96 BPM funk breakbeat."""
    BPM, BARS = 96, 32
    mx = Mix(BARS * 4 * 60 / BPM + 5, BPM)
    s16 = mx.beat / 4
    SW = 0.028
    CH = [(N('A1'), [N('G3'), N('C4'), N('E4')]), (N('D2'), [N('F#3'), N('C4'), N('E4')]),
          (N('A1'), [N('G3'), N('C4'), N('E4')]), (N('D2'), [N('F#3'), N('C4'), N('E4')]),
          (N('F1'), [N('E3'), N('A3'), N('C4')]), (N('E2'), [N('D3'), N('G3'), N('B3')]),
          (N('D2'), [N('F3'), N('C4'), N('E4')]), (N('E2'), [N('G#3'), N('D4'), N('G4')])]   # last: E7#9
    MEL = [(0, 0, 4, 'E5'), (0, 4, 2, 'G5'), (0, 6, 2, 'E5'), (0, 8, 8, 'D5'),
           (1, 0, 6, 'C5'), (1, 6, 2, 'B4'), (1, 8, 8, 'A4'),
           (2, 0, 4, 'E5'), (2, 4, 2, 'G5'), (2, 6, 2, 'A5'), (2, 8, 8, 'G5'), (3, 0, 16, 'E5'),
           (4, 0, 4, 'C5'), (4, 4, 2, 'D5'), (4, 6, 2, 'E5'), (4, 8, 8, 'G5'), (5, 0, 8, 'E5'), (5, 8, 8, 'D5'),
           (6, 0, 6, 'C5'), (6, 6, 2, 'D5'), (6, 8, 8, 'A4'), (7, 0, 8, 'G#4'), (7, 8, 8, 'B4')]
    BASS = [(0, 0, 2), (3, 12, 1), (4, 0, 1), (6, 7, 1), (7, 10, 1), (8, 0, 2), (11, 12, 1), (12, 0, 1), (14, 7, 1)]

    def t(b, st):
        return mx.step(b, st) + (SW if st % 2 else 0)

    for b in range(BARS):
        root, voic = CH[b % 8]
        nxt = CH[(b + 1) % 8][0]
        brk = 20 <= b < 24
        if not brk:
            for st, v in ((0, 1.0), (3, 0.55), (10, 0.9), (11, 0.5) if b % 2 else (13, 0.5)):
                mx.add('kick', t(b, st), kick(v, punch=0.8))
            for st in (4, 12):
                mx.add('snare', t(b, st), snare(0.85, gated=False))
            for st in (7, 9, 15):
                mx.add('snare', t(b, st), soft_snare(0.2))
            for st in range(16):
                mx.add('hats', t(b, st), hat(0.45 if st % 2 == 0 else 0.22, open_=(st == 14 and b % 2 == 1)))
        # bass: root/octave/fifth/flat seven, chromatic walk into the next chord
        for st, iv, ln in BASS if not brk else BASS[::2]:
            mx.add('bass', t(b, st), bass(root + 12 + iv, ln * s16 * 0.8, 0.9, bright=1.2))
        if not brk:
            mx.add('bass', t(b, 15), bass(nxt + 12 - 1, s16 * 0.7, 0.7, bright=1.2))
        # wah guitar from bar 4: 16th scratches and offbeat chord chops
        if b >= 4 and not brk:
            for st in range(16):
                chop = st in (2, 6, 10, 14)
                wah = 500 + 1500 * ((st % 4) / 3)
                notes = voic if chop else voic[:1]
                g = sum(pluck(m + 12, s16 * (1.2 if chop else 0.35), 0.8 if chop else 0.25, bright=0.8, p=0.45) for m in notes)
                mx.add('gtr', t(b, st), bp(g, wah * 0.6, wah * 1.6))
        # electric piano comping
        for st, ln, v in ((0, 6, 0.5), (6, 2, 0.35), (11, 5, 0.4)) if not brk else ((0, 16, 0.5),):
            for i, m in enumerate(voic):
                mx.add('ep', t(b, st) + i * 0.008, epiano(m, v, ln * s16, p=-0.35))
        if b % 8 == 7 and b >= 8:
            for st in (0, 3):
                mx.add('stab', t(b, st), stab([N('E3'), N('G#3'), N('D4'), N('G4')], 0.9))
    mel(mx, 'piano', MEL, 12, P, vel=0.55)
    mel(mx, 'piano', MEL[:12], 20, P, vel=0.5)
    mel(mx, 'piano', MEL, 24, P, vel=0.55)
    mel(mx, 'lead', MEL, 24, lambda m, d: synth_pluck(m, d, 0.5, 0.6, 'saw', p=0.2))
    finish(mx, '3', {
        'kick': {'rev': [('room', 0.12)]}, 'snare': {'rev': [('room', 0.2)]}, 'hats': {'lp': 11000},
        'bass': {'lp': 2200, 'sc': 0.2}, 'gtr': {'rev': [('room', 0.25)]}, 'ep': {'rev': [('hall', 0.25)]},
        'stab': {'rev': [('hall', 0.25)]}, 'piano': {'lp': 5000, 'rev': [('hall', 0.35)]},
        'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.25)]},
    }, {'kick': -16, 'snare': -18, 'hats': -28, 'bass': -17, 'gtr': -23, 'ep': -22, 'stab': -21, 'piano': -18,
        'lead': -24}, dict(drive=1.6, wow=0.0009))


# =====================================================================================================
def t4():
    """Night Watch. D minor, 80 BPM, tension."""
    BPM, BARS = 80, 30
    mx = Mix(BARS * 4 * 60 / BPM + 7, BPM)
    s16 = mx.beat / 4
    CH = [(N('D1'), [N('F3'), N('A3'), N('D4')]), (N('D1'), [N('F3'), N('Bb3'), N('D4')]),
          (N('D1'), [N('G3'), N('Bb3'), N('D4')]), (N('C#1'), [N('E3'), N('G3'), N('A3')])]
    MOT = [(0, 0, 6, 'A4'), (0, 6, 2, 'Bb4'), (0, 8, 8, 'A4'), (1, 0, 8, 'F4'), (1, 8, 8, 'D4'),
           (2, 0, 6, 'G4'), (2, 6, 2, 'A4'), (2, 8, 8, 'Bb4'), (3, 0, 12, 'A4'), (3, 12, 4, 'C#5')]
    mx.add('drone', 0, drone(N('D2'), BARS * mx.beat * 4 + 5, vol=0.4, grit=0.3))
    for b in range(BARS):
        root, voic = CH[b % 4]
        tense = 8 <= b < 24
        loud = 16 <= b < 24
        for st in range(16):    # clock ticks
            mx.add('tick', mx.step(b, st), hat(0.25 if st % 4 == 0 else 0.12, p=0.5 if st % 2 else -0.5))
        if 4 <= b < 26:
            for st in range(0, 16, 2):
                mx.add('bass', mx.step(b, st), sub(root + 12, s16 * 1.4, 0.85 if st % 8 == 0 else 0.6))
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
        # piano: low lonely notes, and the motif
        mx.add('piano', mx.bar(b), P(voic[0], mx.beat * 4, 0.4))
    for start in (4, 12, 20):
        mel(mx, 'piano', MOT, start, P, vel=0.55)
    mel(mx, 'piano', MOT, 24, P, vel=0.45, transpose=-12)
    mx.add('tom', mx.bar(26), boom(1.0))
    finish(mx, '4', {
        'tick': {'lp': 9000, 'rev': [('room', 0.2)]}, 'bass': {'lp': 400}, 'tom': {'rev': [('big', 0.3)]},
        'metal': {'rev': [('big', 0.4)]}, 'gtr': {'rev': [('big', 0.45)]}, 'snare': {'rev': [('big', 0.25)]},
        'chug': {'rev': [('hall', 0.2)]}, 'stab': {'rev': [('big', 0.4)]}, 'drone': {'lp': 600},
        'piano': {'lp': 4500, 'rev': [('big', 0.45)]},
    }, {'tick': -33, 'bass': -19, 'tom': -19, 'metal': -25, 'gtr': -23, 'snare': -19, 'chug': -22, 'stab': -22,
        'drone': -24, 'piano': -18}, dict(drive=1.7, wow=0.0012, hiss_db=-56))


# =====================================================================================================
def t5():
    """Overgrowth. G minor, 126 BPM electro."""
    BPM, BARS = 126, 44
    mx = Mix(BARS * 4 * 60 / BPM + 5, BPM)
    s16 = mx.beat / 4
    CH = [(N('G1'), [N('Bb3'), N('D4'), N('F4'), N('A4')]), (N('Eb2'), [N('G3'), N('Bb3'), N('D4')]),
          (N('Bb1'), [N('D4'), N('F4'), N('C5')]), (N('A1'), [N('C4'), N('F4'), N('A4')])]
    SEQ = [0, 0, 12, 0, 0, 10, 0, 12, 0, 0, 7, 0, 12, 0, 10, 7]
    LEAD = [(0, 0, 6, 'D5'), (0, 6, 2, 'C5'), (0, 8, 8, 'Bb4'), (1, 0, 4, 'G4'), (1, 4, 4, 'Bb4'), (1, 8, 8, 'D5'),
            (2, 0, 6, 'F5'), (2, 6, 2, 'D5'), (2, 8, 8, 'C5'), (3, 0, 16, 'A4'),
            (4, 0, 6, 'D5'), (4, 6, 2, 'F5'), (4, 8, 8, 'G5'), (5, 0, 8, 'F5'), (5, 8, 8, 'D5'),
            (6, 0, 6, 'C5'), (6, 6, 2, 'D5'), (6, 8, 8, 'F5'), (7, 0, 16, 'G5')]
    for b in range(BARS):
        root, voic = CH[b % 4]
        beat_on = 4 <= b < 20 or 28 <= b < 40
        full = 12 <= b < 20 or 28 <= b < 40
        brk = 20 <= b < 28
        mx.add('pad', mx.bar(b), pad(voic, mx.beat * 4 + 0.1, vol=0.3, cutoff=1500 if not brk else 900,
                                     attack=0.3, release=1.0, voices=3))
        # square arp (all the way through, filter breathes)
        arp = voic + [voic[0] + 12, voic[1] + 12]
        bright = 0.4 + 0.4 * np.sin(2 * np.pi * b / 16) ** 2
        for st in range(0, 16, 2):
            m = arp[(st // 2 + b) % len(arp)] + 12
            mx.add('arp', mx.step(b, st), synth_pluck(m, s16 * 1.6, 0.5, bright * (0.5 if brk else 1), 'square',
                                                    p=-0.4 if st % 4 else 0.4))
        if beat_on:
            for q in range(4):
                mx.add('kick', mx.bar(b, q), kick(1.0, punch=0.9))
            sb = 0.3 + 0.7 * ((b % 8) / 7)
            for st in range(16):
                mx.add('bass', mx.step(b, st), synth_pluck(root + 12 + SEQ[st], s16 * 0.85, 0.9, sb, 'saw'))
        if full:
            for st in (4, 12):
                mx.add('clap', mx.step(b, st), clap(0.8))
            for st in range(16):
                mx.add('hats', mx.step(b, st), hat(0.45 if st % 4 == 2 else 0.18, open_=(st % 4 == 2)))
            if b % 4 == 0:
                mx.add('stab', mx.bar(b), stab([m + 12 for m in voic[:3]], 0.7))
        if b in (11, 27):
            mx.add('fx', mx.bar(b - 1), riser(mx.beat * 8, 0.25))
    mel(mx, 'lead', LEAD, 12, lambda m, d: lead(m, d * 0.95, 0.5, vib=0.25))
    mel(mx, 'lead', LEAD, 32, lambda m, d: lead(m, d * 0.95, 0.5, vib=0.25))
    mel(mx, 'piano', LEAD, 20, P, vel=0.5)
    mel(mx, 'piano', LEAD, 32, P, vel=0.4, transpose=-12)
    finish(mx, '5', {
        'kick': {}, 'clap': {'rev': [('room', 0.2)]}, 'hats': {'lp': 12000}, 'bass': {'sc': 0.45},
        'arp': {'sc': 0.3, 'delay': (0.75, 0.4, 0.3), 'rev': [('hall', 0.25)]}, 'pad': {'sc': 0.5, 'rev': [('hall', 0.35)]},
        'stab': {'rev': [('hall', 0.3)]}, 'lead': {'delay': (0.75, 0.35, 0.25), 'rev': [('hall', 0.3)]},
        'piano': {'lp': 5000, 'rev': [('big', 0.4)]}, 'fx': {'rev': [('hall', 0.3)]},
    }, {'kick': -15, 'clap': -20, 'hats': -28, 'bass': -19, 'arp': -23, 'pad': -25, 'stab': -22, 'lead': -20,
        'piano': -19, 'fx': -28}, dict(drive=1.3, wow=0.0005))


# =====================================================================================================
def t6():
    """Briefing. Bb major, 84 BPM trip-hop."""
    BPM, BARS = 84, 28
    mx = Mix(BARS * 4 * 60 / BPM + 6, BPM)
    s16 = mx.beat / 4
    SW = 0.035
    CH = [(N('Bb1'), [N('D3'), N('F3'), N('A3'), N('C4')]), (N('G1'), [N('Bb2'), N('D3'), N('F3'), N('A3')]),
          (N('Eb2'), [N('G3'), N('Bb3'), N('D4'), N('A4')]), (N('F1'), [N('A3'), N('D4'), N('G4')])]
    MEL = [(0, 0, 4, 'D5'), (0, 4, 4, 'F5'), (0, 8, 8, 'C5'), (1, 0, 8, 'Bb4'), (1, 8, 4, 'A4'), (1, 12, 4, 'F4'),
           (2, 0, 6, 'G4'), (2, 6, 2, 'Bb4'), (2, 8, 8, 'D5'), (3, 0, 12, 'C5'), (3, 12, 4, 'A4'),
           (4, 0, 4, 'D5'), (4, 4, 4, 'F5'), (4, 8, 8, 'G5'), (5, 0, 8, 'F5'), (5, 8, 8, 'D5'),
           (6, 0, 6, 'Eb5'), (6, 6, 2, 'D5'), (6, 8, 8, 'Bb4'), (7, 0, 16, 'C5')]
    GTRL = [(0, 2, 6, 'F4'), (0, 10, 6, 'A4'), (1, 6, 10, 'D4'), (2, 2, 6, 'G4'), (2, 10, 6, 'Bb4'), (3, 4, 12, 'A4')]

    def t(b, st):
        return mx.step(b, st) + (SW if st % 2 else 0)

    for b in range(BARS):
        root, voic = CH[b % 4]
        beat_on = 4 <= b < 20 or 24 <= b < 28
        for st, ln in ((0, 10), (10, 6)):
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
        elif b >= 20:
            mx.add('bass', mx.bar(b), sub(root + 12, mx.beat * 3.8, 0.6))
    mel(mx, 'piano', MEL, 12, P, vel=0.5)
    mel(mx, 'piano', MEL, 20, P, vel=0.45)
    for start in (16, 20, 24):
        for bo, st, ln, nm in GTRL:
            mx.add('gtr', mx.step(start + bo, st), pluck(N(nm), ln * s16, 0.6, bright=0.35, damp=0.998, p=0.35))
    finish(mx, '6', {
        'kick': {'lp': 4000, 'rev': [('room', 0.12)]}, 'snare': {'lp': 6000, 'rev': [('room', 0.2), ('hall', 0.1)]},
        'hats': {'lp': 8000}, 'bass': {'lp': 500, 'sc': 0.2}, 'ep': {'rev': [('hall', 0.3)]},
        'pad': {'rev': [('big', 0.4)]}, 'piano': {'lp': 4500, 'rev': [('big', 0.4)]},
        'gtr': {'delay': (0.75, 0.4, 0.35), 'rev': [('hall', 0.4)]},
    }, {'kick': -17, 'snare': -20, 'hats': -30, 'bass': -18, 'ep': -20, 'pad': -26, 'piano': -18, 'gtr': -22},
        dict(drive=1.4, wow=0.0018, flutter=0.0003, hiss_db=-52))


if __name__ == '__main__':
    {'1': t1, '2': t2, '3': t3, '4': t4, '5': t5, '6': t6}[sys.argv[1]]()
