"""Batch 11: the Nether's own stingers and cues. Usage: python3 tracks11.py <start|vic|def|wither|enemy_wither|rain|all>

Everything in tracks3.py's stingers and tracks5.py's cues was written before the Nether. These are its versions, with
the same lengths and shapes as the shared ones so they sit in the same places, but in the Nether's sound: tuned-down
guitars, horns, choir, timpani and piano, in E Phrygian dominant, with the faction's three-note cell (F - E - G#:
flat 9, root, major 3rd) that closes a phrase in so many of the Nether tracks.

stinger_start_nether    10.5 s  palm-muted guitars and a field-drum roll build to one hit, then the cell on piano
stinger_victory_nether  14.5 s  timpani roll, F - G - E major (the Phrygian cadence) to a big chord, a piano line
stinger_defeat_nether   13.5 s  the flat-two chord sinks to a bare fifth, a falling piano line, the guitar dies away
cue_wither_ready         4.5 s  three hits, one for each of the Wither's heads, into a sustained chord
cue_enemy_wither         5.0 s  three distant booms, a dissonant low choir and horns, a far-off cry
cue_rainstorm            4.0 s  a rush of rain and thunder under two alarm stabs (rain burns the Nether)

MusicDirector plays the stingers when you are the Nether, the Wither cues for the Nether's superweapon (yours or the
enemy's), and the Rainstorm cue when one is called on you; each falls back to the shared sound if the download is older.
"""
import sys
from synth import *
from tracks import finish, P

N = note


def chord(names):
    return [N(x) for x in names.split()]


def gtr(mx, t, m, dur, vel=0.9, muted=False):
    for take in (0, 1):
        mx.add('gtr', t + 0.006 * take, guitar(m, dur, vel, muted=muted, take=take, drive=20))


def stinger(name):
    mx = Mix({'start': 10.5, 'vic': 14.5, 'def': 13.5}[name], 90)
    if name == 'start':
        # palm-muted eighths and a field-drum roll build for 4 s, then one hit
        for k in range(12):
            gtr(mx, k * 0.333, N('E2'), 0.25, 0.45 + 0.04 * k, muted=True)
        for k in range(16):
            mx.add('field', 2.0 + k * 0.125, soft_snare(0.2 + 0.04 * k))
        mx.add('fx', 0, riser(4.0, 0.3))
        mx.add('choir', 0, choir(chord('E3 B3'), 4.0, 0.3, 'oo', attack=1.5, release=0.6))
        T = 4.0
        gtr(mx, T, N('E2'), 2.6, 1.0)
        mx.add('brass', T, brass(chord('E3 G#3 B3 E4'), 2.2, 0.8, attack=0.05, bright=3000))
        mx.add('stab', T, stab(chord('E3 B3 G#4'), 1.0, dur=0.9))
        mx.add('kick', T, boom(1.0))
        mx.add('kick', T, kick(1.0))
        mx.add('timp', T, timpani(N('E2'), 1.0))
        mx.add('choir', T, choir(chord('E3 G#3 B3'), 3.5, 0.32, 'ah', attack=0.1, release=2.0))
        for t0, m in ((4.6, 'F5'), (5.1, 'E5'), (5.6, 'G#4')):
            mx.add('piano', t0, P(N(m), 5.0, 0.5))
        targets = {'gtr': -18, 'field': -24, 'fx': -26, 'choir': -23, 'brass': -17, 'stab': -19, 'kick': -16,
                   'timp': -18, 'piano': -18}
    elif name == 'vic':
        for k in range(24):
            mx.add('timp', k * 0.0625, timpani(N('E2'), 0.15 + 0.03 * k))
        for t0, ch, g in ((1.5, 'F3 A3 C4 F4', 'F2'), (2.1, 'G3 B3 D4 G4', 'G2')):
            mx.add('brass', t0, brass(chord(ch), 0.55, 0.8, attack=0.05, bright=3000))
            gtr(mx, t0, N(g), 0.5, 0.9)
            mx.add('kick', t0, kick(0.8))
        T = 2.7
        mx.add('brass', T, brass(chord('E3 G#3 B3 E4'), 4.5, 0.85, attack=0.08, bright=3000))
        mx.add('stab', T, stab(chord('E3 B3 E4'), 1.0, dur=1.0))
        mx.add('kick', T, boom(1.0))
        mx.add('timp', T, timpani(N('E2'), 1.0))
        gtr(mx, T, N('E2'), 4.0, 0.95)
        mx.add('choir', T, choir(chord('E3 G#3 B3 E4'), 5.0, 0.32, 'ah', attack=0.3, release=2.5))
        for k in range(8):
            mx.add('field', T + 0.6 + k * 0.333, soft_snare(0.35 if k % 2 == 0 else 0.2))
        for t0, m in ((4.2, 'B4'), (4.9, 'E5'), (5.6, 'F5'), (6.2, 'E5'), (7.2, 'G#5')):
            mx.add('piano', t0, P(N(m), 6.0, 0.5))
        mx.add('pad', T, pad(chord('E3 B3 G#4'), 7.0, vol=0.3, cutoff=1200, attack=1.0, release=2.0, voices=3))
        targets = {'timp': -16, 'brass': -16, 'gtr': -19, 'stab': -19, 'kick': -17, 'choir': -23, 'field': -25,
                   'piano': -18, 'pad': -25}
    else:
        mx.add('kick', 0.0, boom(0.9))
        gtr(mx, 0.0, N('F2'), 2.8, 0.85)
        for take in (0, 1):
            mx.add('swell', 3.2 + 0.01 * take, swell(N('E2'), 5.0, 0.4, take, attack=0.4))
        mx.add('brass', 0.0, brass(chord('F2 C3 F3'), 3.0, 0.6, attack=0.5))
        mx.add('brass', 3.6, brass(chord('E2 B2 E3'), 2.8, 0.55, attack=0.5))
        for i, m in enumerate(('B4', 'A4', 'G4', 'F4')):
            mx.add('piano', 0.6 + i * 0.95, P(N(m), 1.2, 0.5))
        mx.add('piano', 4.6, P(N('E4'), 6.0, 0.5))
        for m in ('E2', 'B2', 'G3'):
            mx.add('piano', 6.4, P(N(m), 6.0, 0.45))
        mx.add('choir', 6.4, choir(chord('E3 G3 B3'), 4.5, 0.28, 'oo', attack=1.0, release=2.5))
        for t0 in (7.2, 8.6):
            mx.add('kick', t0, soft_kick(0.55))
            mx.add('kick', t0 + 0.3, soft_kick(0.38))
        mx.add('drone', 0, drone(N('E2'), 13, vol=0.4, grit=0.25))
        targets = {'kick': -19, 'gtr': -20, 'swell': -24, 'brass': -19, 'piano': -17, 'choir': -25, 'drone': -25}
    procs = {k: {'rev': [('hall', 0.35)]} for k in targets}
    procs['piano']['lp'] = 5000
    if 'drone' in procs:
        procs['drone'] = {'lp': 600}
    finish(mx, name + '_nether', procs, targets, dict(drive=1.5, wow=0.0007), fade=2.5)


def cues(which):
    def make(name, length, body, targets):
        mx = Mix(length, 90)
        body(mx)
        procs = {k: {'rev': [('big', 0.4)]} for k in targets}
        if 'piano' in procs:
            procs['piano']['lp'] = 5000
        finish(mx, 'cue_' + name, procs, targets, dict(drive=1.4, wow=0.0006), fade=1.5)

    if which == 'wither':
        def body(mx):
            # one hit for each of the Wither's three heads, then the chord holds
            for t0, g, ch in ((0.0, 'E2', 'E3 B3'), (0.35, 'F2', 'F3 C4'), (0.7, 'E2', 'E3 B3')):
                gtr(mx, t0, N(g), 0.3, 1.0)
                mx.add('hit', t0, boom(0.8))
                mx.add('brass', t0, brass(chord(ch), 0.28, 0.75, attack=0.02, bright=3200))
            T = 1.05
            gtr(mx, T, N('E2'), 2.6, 1.0)
            mx.add('brass', T, brass(chord('E3 G#3 B3 E4'), 2.4, 0.8, attack=0.05, bright=3000))
            mx.add('hit', T, timpani(N('E2'), 1.0))
            mx.add('hit', T, boom(1.0))
            mx.add('choir', T, choir(chord('E3 G#3 B3'), 2.6, 0.35, 'ah', attack=0.05, release=1.2))
        make('wither_ready', 4.5, body, {'gtr': -17, 'hit': -15, 'brass': -16, 'choir': -22})
    elif which == 'enemy_wither':
        def body(mx):
            mx.add('choir', 0.0, choir(chord('E3 F3'), 3.4, 0.4, 'oo', attack=1.4, release=1.2))
            for t0 in (0.4, 1.0, 1.6):
                mx.add('hit', t0, boom(0.55))
                mx.add('hit', t0, tom(N('E2'), 0.5, decay=0.5))
            mx.add('brass', 1.8, brass(chord('E2 Bb2'), 2.6, 0.6, attack=0.6))
            mx.add('cry', 0.6, wail(N('E4'), N('B4'), 2.6, 0.25, 'oo', p=0.4))
        make('enemy_wither', 5.0, body, {'choir': -21, 'hit': -18, 'brass': -18, 'cry': -24})
    else:
        def body(mx):
            mx.add('rain', 0.0, noise_sweep(3.2, 0.45, 1500, 8000, rising=True))
            mx.add('hit', 0.0, boom(0.7))
            for t0, ch, g in ((0.3, 'E3 G#3 B3', 'E2'), (0.65, 'F3 A3 C4', 'F2')):
                mx.add('stab', t0, stab(chord(ch), 0.9, dur=0.45))
                gtr(mx, t0, N(g), 0.35, 0.9)
            mx.add('hit', 0.65, snare(0.8))
        make('rainstorm', 4.0, body, {'rain': -22, 'hit': -18, 'stab': -17, 'gtr': -19})


if __name__ == '__main__':
    arg = sys.argv[1]
    jobs = ['start', 'vic', 'def', 'wither', 'enemy_wither', 'rain'] if arg == 'all' else [arg]
    for j in jobs:
        if j in ('start', 'vic', 'def'):
            stinger(j)
        else:
            cues(j)
