"""Batch 12: the Hearth's and the Blight's own stingers and cues, so every faction has a full set like the Gilded's
(tracks11.py). Usage: python3 tracks12.py <name|all>  (names below, e.g. start_hearth, cue_eclipse_ready)

Same lengths and shapes as the shared ones (tracks3.py stingers, tracks5.py cues) and the Gilded's, in each faction's
own sound. The shared start/victory/defeat stay as the fallback for an older music download.

The Hearth, D minor, strong and steady: march snare, anvils, bellows, brass, timpani, felt piano; it resolves to major
  stinger_start_hearth     a snare roll and anvils on the beat build to one hit, then a rising piano call A-D-E-F
  stinger_victory_hearth   timpani roll, Bb - C - D major, anvils ring out, the piano call climbs to F#
  stinger_defeat_hearth    the D minor chord sinks to G minor and a bare fifth; the piano falls; the bellows sigh out
  cue_lance_ready          the Beacon Lance is charged: a beam rises into two brass-and-anvil hits and a D major chord
  cue_enemy_lance          the enemy's Lance: a high rising whine over a timpani roll and a low brass clash
  cue_power_hearth         an enemy power hits a Hearth player (Portal Breach, Storm Call): snare roll, two alarm stabs
The Blight, B minor with tritones, cold and many: heartbeat, sculk clicks, out-of-tune piano, drone, growl, low choir
  stinger_start_blight     a heartbeat quickens under spreading clicks to one hit, then B - F - E on a detuned piano
  stinger_victory_blight   the choir swells over the heartbeat into a heavy chord; the piano climbs B - D - F# - B
  stinger_defeat_blight    the heartbeat slows and stops, the drone sinks, the piano falls apart
  cue_eclipse_ready        the Eclipse is ready: a low choir swell, a growl and a tritone stab under a burst of clicks
  cue_enemy_eclipse        the enemy's Eclipse: darkness gathering, two heartbeats, a low tritone in the brass
  cue_power_blight         an enemy power hits a Blight player (Rainstorm, Portal Breach): two tritone stabs, clicks
"""
import sys
import numpy as np
from synth import *
from tracks import finish, P

N = note
R = np.random.default_rng(1212)


def ch(names):
    return [N(x) for x in names.split()]


def gtr(mx, t, m, dur, vel=0.9):
    for take in (0, 1):
        mx.add('gtr', t + 0.006 * take, guitar(m, dur, vel, take=take, drive=18))


def dp(mx, t, name, dur, vel=0.5, spread=0.16):
    """The Blight's out-of-tune felt piano."""
    mx.add('piano', t, P(N(name) + R.uniform(-spread, spread), dur, vel))


def heart(mx, t, vel=0.6):
    mx.add('heart', t, soft_kick(vel))
    mx.add('heart', t + 0.28, soft_kick(vel * 0.7))


def clicks(mx, t0, t1, n, vol=0.3):
    for t in R.uniform(t0, t1, n):
        mx.add('click', float(t), sculk_click(R.uniform(0.6, 1.0) * vol, p=R.uniform(-0.8, 0.8)))


def done(mx, name, targets, kind):
    procs = {k: {'rev': [('hall' if kind == 'stinger' else 'big', 0.35)]} for k in targets}
    if 'piano' in procs:
        procs['piano']['lp'] = 5000
    for k in ('drone', 'growl'):
        if k in procs:
            procs[k] = {'lp': 900, 'rev': [('big', 0.3)]}
    finish(mx, name, procs, targets, dict(drive=1.5, wow=0.0007), fade=2.5 if kind == 'stinger' else 1.5)


# ------------------------------------------------------------------------------------------------- the Hearth

def start_hearth():
    mx = Mix(10.5, 90)
    for k in range(16):
        mx.add('field', 2.0 + k * 0.125, soft_snare(0.2 + 0.04 * k))
    for k in range(6):
        mx.add('anvil', k * 0.667, anvil(N('D4'), 0.25 + 0.06 * k, p=0.4 if k % 2 else -0.4))
    mx.add('bellows', 0.5, noise_sweep(3.5, 0.3, 90, 700, rising=True))
    mx.add('brass', 0.0, brass(ch('D2 A2'), 4.0, 0.4, attack=1.5))
    T = 4.0
    gtr(mx, T, N('D2'), 2.6, 1.0)
    mx.add('brass', T, brass(ch('D3 F3 A3 D4'), 2.2, 0.85, attack=0.05, bright=3000))
    mx.add('anvil', T, anvil(N('D4'), 0.9))
    mx.add('kick', T, boom(1.0))
    mx.add('timp', T, timpani(N('D2'), 1.0))
    mx.add('choir', T, choir(ch('D3 F3 A3'), 3.5, 0.3, 'ah', attack=0.1, release=2.0))
    for t0, m in ((4.6, 'A4'), (5.0, 'D5'), (5.4, 'E5'), (5.8, 'F5')):
        mx.add('piano', t0, P(N(m), 5.0, 0.5))
    done(mx, 'start_hearth', {'field': -24, 'anvil': -21, 'bellows': -28, 'brass': -17, 'gtr': -19, 'kick': -16,
                              'timp': -18, 'choir': -23, 'piano': -18}, 'stinger')


def vic_hearth():
    mx = Mix(14.5, 90)
    for k in range(24):
        mx.add('timp', k * 0.0625, timpani(N('D2'), 0.15 + 0.03 * k))
    for t0, c, g in ((1.5, 'Bb3 D4 F4', 'Bb1'), (2.1, 'C4 E4 G4', 'C2')):
        mx.add('brass', t0, brass(ch(c), 0.55, 0.8, attack=0.05, bright=3000))
        gtr(mx, t0, N(g), 0.5, 0.85)
        mx.add('kick', t0, kick(0.8))
    T = 2.7
    mx.add('brass', T, brass(ch('D3 F#3 A3 D4'), 4.5, 0.85, attack=0.08, bright=3000))
    mx.add('kick', T, boom(1.0))
    mx.add('timp', T, timpani(N('D2'), 1.0))
    gtr(mx, T, N('D2'), 4.0, 0.95)
    mx.add('choir', T, choir(ch('D3 F#3 A3 D4'), 5.0, 0.32, 'ah', attack=0.3, release=2.5))
    for k, t0 in enumerate((T, T + 0.667, T + 1.333)):
        mx.add('anvil', t0, anvil(N('A4' if k < 2 else 'D5'), 0.7 - 0.1 * k, p=-0.3 + 0.3 * k))
    for k in range(8):
        mx.add('field', T + 0.6 + k * 0.333, soft_snare(0.35 if k % 2 == 0 else 0.2))
    for t0, m in ((4.2, 'A4'), (4.8, 'D5'), (5.4, 'E5'), (6.0, 'F#5'), (7.0, 'A5')):
        mx.add('piano', t0, P(N(m), 6.0, 0.5))
    mx.add('pad', T, pad(ch('D3 A3 F#4'), 7.0, vol=0.3, cutoff=1200, attack=1.0, release=2.0, voices=3))
    done(mx, 'vic_hearth', {'timp': -16, 'brass': -16, 'gtr': -19, 'kick': -17, 'choir': -23, 'anvil': -21, 'field': -25,
                            'piano': -18, 'pad': -25}, 'stinger')


def def_hearth():
    mx = Mix(13.5, 90)
    mx.add('kick', 0.0, boom(0.9))
    gtr(mx, 0.0, N('D2'), 2.8, 0.85)
    mx.add('brass', 0.0, brass(ch('D2 A2 F3'), 3.0, 0.6, attack=0.4))
    mx.add('brass', 3.4, brass(ch('G2 D3 Bb3'), 2.6, 0.55, attack=0.5))
    mx.add('brass', 6.2, brass(ch('D2 A2'), 4.0, 0.5, attack=0.8))
    for i, m in enumerate(('D5', 'C5', 'Bb4', 'A4')):
        mx.add('piano', 0.6 + i * 0.95, P(N(m), 1.2, 0.5))
    mx.add('piano', 4.6, P(N('G4'), 3.0, 0.45))
    mx.add('piano', 6.2, P(N('D4'), 6.0, 0.5))
    for m in ('D2', 'A2', 'F3'):
        mx.add('piano', 6.2, P(N(m), 6.0, 0.42))
    mx.add('bellows', 5.5, noise_sweep(5.0, 0.3, 600, 90, rising=False))
    mx.add('anvil', 6.2, anvil(N('D4'), 0.35, p=0.5))
    mx.add('choir', 6.2, choir(ch('D3 A3'), 4.5, 0.26, 'oo', attack=1.0, release=2.5))
    mx.add('field', 0.0, soft_snare(0.3))
    done(mx, 'def_hearth', {'kick': -19, 'gtr': -20, 'brass': -18, 'piano': -17, 'bellows': -27, 'anvil': -26,
                            'choir': -25, 'field': -28}, 'stinger')


def cue_lance_ready():
    mx = Mix(4.5, 90)
    mx.add('beam', 0.0, riser(1.0, 0.5))
    mx.add('beam', 0.0, noise_sweep(1.0, 0.3, 400, 6000, rising=True))
    for t0, c in ((0.95, 'D3 A3 D4'), (1.3, 'D3 A3 D4')):
        mx.add('brass', t0, brass(ch(c), 0.3, 0.8, attack=0.02, bright=3200))
        mx.add('anvil', t0, anvil(N('D5'), 0.8))
        gtr(mx, t0, N('D2'), 0.3, 1.0)
    T = 1.65
    mx.add('brass', T, brass(ch('D3 F#3 A3 D4'), 2.4, 0.85, attack=0.05, bright=3000))
    mx.add('kick', T, boom(1.0))
    mx.add('kick', T, timpani(N('D2'), 1.0))
    gtr(mx, T, N('D2'), 2.4, 1.0)
    mx.add('choir', T, choir(ch('D3 F#3 A3'), 2.6, 0.35, 'ah', attack=0.05, release=1.2))
    done(mx, 'cue_lance_ready', {'beam': -22, 'brass': -16, 'anvil': -20, 'gtr': -18, 'kick': -15, 'choir': -22}, 'cue')


def cue_enemy_lance():
    mx = Mix(5.0, 90)
    mx.add('beam', 0.0, noise_sweep(3.0, 0.35, 1500, 9000, rising=True))
    mx.add('beam', 0.3, swell(N('D5'), 2.8, 0.3, 0, attack=2.0))
    for k in range(20):
        mx.add('timp', 0.4 + k * 0.08, timpani(N('D2'), 0.2 + 0.03 * k))
    mx.add('brass', 1.2, brass(ch('D2 Eb2 A2'), 2.8, 0.6, attack=0.5))
    mx.add('kick', 2.0, boom(0.8))
    mx.add('anvil', 2.0, anvil(N('D4'), 0.4, p=0.5))
    done(mx, 'cue_enemy_lance', {'beam': -22, 'timp': -18, 'brass': -17, 'kick': -18, 'anvil': -26}, 'cue')


def cue_power_hearth():
    mx = Mix(4.0, 90)
    for k in range(10):
        mx.add('field', k * 0.06, soft_snare(0.25 + 0.05 * k))
    mx.add('kick', 0.0, boom(0.7))
    for t0, c, g in ((0.6, 'D3 F3 A3', 'D2'), (0.95, 'Eb3 G3 Bb3', 'Eb2')):
        mx.add('stab', t0, stab(ch(c), 0.9, dur=0.45))
        mx.add('anvil', t0, anvil(N('D5'), 0.6))
        gtr(mx, t0, N(g), 0.35, 0.9)
    mx.add('field', 0.95, snare(0.8))
    done(mx, 'cue_power_hearth', {'field': -21, 'kick': -18, 'stab': -17, 'anvil': -21, 'gtr': -19}, 'cue')


# ------------------------------------------------------------------------------------------------- the Blight

def start_blight():
    mx = Mix(10.5, 90)
    t, gap = 0.0, 1.1
    while t < 3.7:
        heart(mx, t, 0.4 + 0.1 * t)
        t += gap
        gap = max(0.55, gap * 0.85)
    clicks(mx, 0.3, 3.9, 28, 0.35)
    mx.add('drone', 0.0, drone(N('B1'), 5.0, vol=0.4, grit=0.3))
    T = 4.0
    mx.add('growl', T, reese(N('B1'), 2.6, 0.9, cutoff=600))
    mx.add('stab', T, stab(ch('B2 F3 B3'), 1.0, dur=0.9))
    mx.add('kick', T, boom(1.0))
    mx.add('choir', T, choir(ch('B2 F#3 D4'), 3.5, 0.32, 'oo', attack=0.1, release=2.0))
    for t0, m in ((4.6, 'B4'), (5.1, 'F5'), (5.6, 'E5')):
        dp(mx, t0, m, 5.0)
    done(mx, 'start_blight', {'heart': -19, 'click': -24, 'drone': -25, 'growl': -19, 'stab': -18, 'kick': -16,
                              'choir': -22, 'piano': -18}, 'stinger')


def vic_blight():
    mx = Mix(14.5, 90)
    for k in range(3):
        heart(mx, k * 0.6, 0.5 + 0.1 * k)
    mx.add('choir', 0.0, choir(ch('B2 D3 F#3'), 2.6, 0.32, 'oo', attack=2.0, release=0.6))
    clicks(mx, 0.0, 2.6, 20, 0.3)
    for t0, c in ((1.6, 'G2 D3 G3'), (2.15, 'F#2 C#3 A#3')):
        mx.add('brass', t0, brass(ch(c), 0.5, 0.7, attack=0.05))
        mx.add('growl', t0, reese(N(c.split()[0]), 0.5, 0.8, cutoff=700))
    T = 2.7
    mx.add('brass', T, brass(ch('B2 F#3 B3 D4'), 4.5, 0.8, attack=0.1))
    mx.add('growl', T, reese(N('B1'), 4.0, 0.9, cutoff=650))
    mx.add('kick', T, boom(1.0))
    mx.add('stab', T, stab(ch('B2 F#3 D4'), 1.0, dur=1.0))
    mx.add('choir', T, choir(ch('B2 D3 F#3 B3'), 5.0, 0.34, 'ah', attack=0.3, release=2.5))
    heart(mx, T + 1.4, 0.55)
    heart(mx, T + 2.8, 0.45)
    for t0, m in ((4.2, 'B4'), (4.9, 'D5'), (5.6, 'F#5'), (6.6, 'B5')):
        dp(mx, t0, m, 6.0, spread=0.12)
    mx.add('drone', T, drone(N('B1'), 8.0, vol=0.35, grit=0.25))
    done(mx, 'vic_blight', {'heart': -19, 'choir': -22, 'click': -25, 'brass': -17, 'growl': -19, 'kick': -16,
                            'stab': -19, 'piano': -18, 'drone': -26}, 'stinger')


def def_blight():
    mx = Mix(13.5, 90)
    t, gap = 0.0, 0.7
    while t < 7.5:
        heart(mx, t, max(0.2, 0.6 - 0.06 * t))
        t += gap
        gap *= 1.25
    for k, m in enumerate(('B1', 'A#1', 'A1', 'G#1')):
        mx.add('drone', k * 2.2, drone(N(m), 2.6, vol=0.4 - 0.05 * k, grit=0.3))
    for i, m in enumerate(('F5', 'E5', 'D5', 'C#5', 'B4')):
        dp(mx, 0.5 + i * 0.9, m, 1.4, 0.48, spread=0.15 + 0.05 * i)
    dp(mx, 5.6, 'F4', 6.0, 0.45, 0.3)
    dp(mx, 5.6, 'B2', 6.0, 0.4, 0.3)
    mx.add('choir', 4.0, choir(ch('B2 F3'), 5.0, 0.26, 'oo', attack=1.5, release=2.5))
    clicks(mx, 0.0, 4.0, 10, 0.25)
    mx.add('kick', 0.0, boom(0.8))
    done(mx, 'def_blight', {'heart': -18, 'drone': -24, 'piano': -17, 'choir': -25, 'click': -27, 'kick': -20}, 'stinger')


def cue_eclipse_ready():
    mx = Mix(4.5, 90)
    mx.add('choir', 0.0, choir(ch('B2 D3 F3'), 2.0, 0.38, 'oo', attack=1.2, release=0.4))
    clicks(mx, 0.6, 1.6, 18, 0.35)
    T = 1.3
    mx.add('growl', T, reese(N('B1'), 2.6, 0.95, cutoff=650))
    mx.add('stab', T, stab(ch('B2 F3 B3'), 1.0, dur=0.9))
    mx.add('kick', T, boom(1.0))
    mx.add('choir', T, choir(ch('B2 F#3 D4'), 2.6, 0.36, 'ah', attack=0.05, release=1.2))
    heart(mx, T + 1.0, 0.5)
    done(mx, 'cue_eclipse_ready', {'choir': -21, 'click': -22, 'growl': -17, 'stab': -17, 'kick': -15, 'heart': -21}, 'cue')


def cue_enemy_eclipse():
    mx = Mix(5.0, 90)
    mx.add('dark', 0.0, noise_sweep(2.6, 0.35, 3000, 200, rising=False))
    mx.add('choir', 0.0, choir(ch('B2 C3'), 3.4, 0.38, 'oo', attack=1.2, release=1.2))
    heart(mx, 0.6, 0.55)
    heart(mx, 1.6, 0.6)
    mx.add('brass', 1.8, brass(ch('B1 F2'), 2.6, 0.6, attack=0.6))
    clicks(mx, 1.0, 3.0, 10, 0.25)
    done(mx, 'cue_enemy_eclipse', {'dark': -23, 'choir': -21, 'heart': -19, 'brass': -18, 'click': -26}, 'cue')


def cue_power_blight():
    mx = Mix(4.0, 90)
    clicks(mx, 0.0, 0.6, 14, 0.4)
    mx.add('kick', 0.0, boom(0.7))
    for t0, c in ((0.3, 'B2 F3 B3'), (0.65, 'C3 F#3 C4')):
        mx.add('stab', t0, stab(ch(c), 0.9, dur=0.45))
        mx.add('growl', t0, reese(N(c.split()[0]) - 12, 0.4, 0.8, cutoff=700))
    heart(mx, 1.2, 0.5)
    done(mx, 'cue_power_blight', {'click': -21, 'kick': -18, 'stab': -17, 'growl': -19, 'heart': -21}, 'cue')


JOBS = {f.__name__: f for f in (start_hearth, vic_hearth, def_hearth, cue_lance_ready, cue_enemy_lance, cue_power_hearth,
                                start_blight, vic_blight, def_blight, cue_eclipse_ready, cue_enemy_eclipse, cue_power_blight)}

if __name__ == '__main__':
    for j in (JOBS if sys.argv[1] == 'all' else [sys.argv[1]]):
        JOBS[j]()
