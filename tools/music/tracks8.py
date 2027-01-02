"""Batch 8: batch 6 re-scored. Zac kept batch 7 and asked to revisit batch 6: "there was some good material in there.
The sound was a little off and all of the songs were too repetitive." Usage: python3 tracks8.py <49-58>

What carries over from batch 6: the melodies, chords and riffs (read straight out of tracks6.py) and the ideas
(Turning drifts out of tune, Wail has ghasts, Gatecrash has portals, Molten is layered).
What changes:
  * the sound: batch 7's palette instead of the buzzing string, reed and frame drums. Tuned-down double-tracked
    guitars, big-room drums, string ostinatos, timpani, horns, choir, sequencer, acid bass; the piano still sings.
  * the repetition: every track now has a third progression with its own new tune (C), a key change for the last
    stretch, fills and crashes between sections, risers into the loud parts, a different last bar for every riff
    section, and melodies handed between piano, horns, lead guitar, strings and synth.

The arranging is done by song(): each track is a list of sections, and each section says which progression it
plays, how far it is transposed, and which style each layer plays in. The styles are defined once, below.
"""
import ast
import sys
import numpy as np
from synth import *
from tracks import finish, P
from tracks3 import pn, br
from tracks5 import T

N = note


# ---------------------------------------------------------------- batch 6 material, read from tracks6.py

def _batch6():
    src = open(__file__.replace('tracks8.py', 'tracks6.py')).read()
    out = {}
    for fn in ast.parse(src).body:
        if isinstance(fn, ast.FunctionDef):
            d = {}
            for st in fn.body:
                if isinstance(st, ast.Assign) and isinstance(st.targets[0], ast.Name):
                    try:
                        d[st.targets[0].id] = eval(compile(ast.Expression(st.value), 'tracks6', 'eval'), {'N': N})
                    except Exception:
                        pass
            out[fn.name] = d
    return out


B6 = _batch6()

LOUD = {'march', 'doom', 'doomhit', 'half', 'drive', 'four', 'gallop', 'doomT', 'ind', 'indx'}
PACE = {'riff16', 'chug16', 'stop'}   # guitar styles that bring a sequenced synth bass with them


def groot(root):
    """Guitar / bass register for a chord root: C2..B2, so the guitars sit low like Weight."""
    return 36 + (root - 36) % 12


# ---------------------------------------------------------------- the engine

def fit(iv, rel):
    """A string-ostinato step fitted to the chord (rel: the chord's notes above its root): its own third, and its own
    fifth when it has no perfect one. Without this a minor third runs under every major chord."""
    pc = iv % 12
    if pc == 3 and 4 in rel and 3 not in rel:
        return iv + 1
    if pc == 4 and 3 in rel and 4 not in rel:
        return iv - 1
    if pc == 7 and 7 not in rel:
        if 6 in rel:
            return iv - 1
        if 8 in rel:
            return iv + 1
    return iv


def song(num, bpm, secs, progs, mels, tape, riffs=None, ost=None, swing=0.0, trip=False, drift=None, tex=(),
         procs=None, targets=None, layered=None, fade=4.0, ost_fit=False, arp_style='run', outname=None):
    """secs: list of (name, bars, cfg). progs: {'A': [(root, voicing), ...]}. mels: {'MA': phrase, ...}.
    cfg keys (all optional): prog, tr, dr (drums), gt (guitar), rf (riff name), bs (bass), st (strings),
    ch (choir), br (brass), arp (brightness), acid, pb (piano bed), pad, mel [(name, inst, transpose)], tex."""
    total = sum(n for _, n, _ in secs)
    mx = Mix(total * 4 * 60 / bpm + 8, bpm)
    beat = mx.beat
    s16 = beat / 4
    grid = 12 if trip else 16
    unit = beat * 4 / grid
    rng_ = np.random.default_rng(num)

    def at(b, k):
        return mx.bar(b) + k * unit + (swing if (not trip and k % 2) else 0)

    if 'magma' in tex:
        mx.add('magma', 0, magma(total * beat * 4 + 6, vol=0.45, seed=num * 7))
    if 'drone' in tex:
        mx.add('drone', 0, drone(groot(progs['A'][0][0]), total * beat * 4 + 6, vol=0.35, grit=0.3))

    start = 0
    plan = []
    for i, (name, n, cfg) in enumerate(secs):
        plan.append((start, n, name, cfg))
        start += n
    for si, (s0, n, name, cfg) in enumerate(plan):
        nxt = plan[si + 1][3] if si + 1 < len(plan) else None
        prog = progs[cfg.get('prog', 'A')]
        tr = cfg.get('tr', 0)
        dr, gt, bs = cfg.get('dr'), cfg.get('gt'), cfg.get('bs', 'auto')
        loud = dr in LOUD
        next_loud = nxt is not None and nxt.get('dr') in LOUD
        for i in range(n):
            b = s0 + i
            root, voic = prog[i % len(prog)]
            root += tr
            voic = [m + tr for m in voic]
            g = groot(root)
            d = drift(b) if drift else 0.0
            first, last = i == 0, i == n - 1
            # ---------------- drums
            if dr:
                drums(mx, at, b, i, dr, trip, root)
                if first and loud:
                    mx.add('cym', at(b, 0), hat(1.0, open_=True))
                    mx.add('perc', at(b, 0), boom(0.8))
                if last and next_loud and n >= 4 and dr != 'four':
                    for k in (range(12, 16) if not trip else range(9, 12)):
                        mx.add('perc', at(b, k), tom(g + 12 - (k % 4) * 2, 0.75 + 0.05 * (k % 4)))
            if last and next_loud and not loud and n >= 2:
                mx.add('fx', mx.bar(b - 1), riser(beat * 8, 0.3))
            # ---------------- guitars and bass
            if gt:
                guitars(mx, at, b, i, n, gt, g, cfg, riffs, trip, beat, unit, bs)
            if bs == 'seq' or (bs == 'auto' and gt in PACE):
                home = (root - progs['A'][0][0] - tr) % 12 == 0
                for k in range(0, grid, 2 if not trip else 1):
                    iv = (0, 0, 12, 0, 0, 12, 0, 1 if home else 0)[(k // (2 if not trip else 1)) % 8]
                    mx.add('seq', at(b, k), bass(g + iv, unit * (1.7 if not trip else 0.9), 0.85 if k % 4 == 0 else 0.7,
                                                 bright=0.8))
                mx.add('bass', mx.bar(b), sub(g, beat * 3.9, 0.55))
            elif bs == 'auto':
                if gt in ('hold', 'half', 'ring', 'swell', 'mute4') or (gt is None and dr):
                    mx.add('bass', mx.bar(b), sub(g, beat * 3.9, 0.75 if loud else 0.55))
                    if loud:
                        mx.add('growl', mx.bar(b), reese(g, beat * 3.9, 0.45, cutoff=450))
                elif gt == 'chug':
                    mx.add('bass', mx.bar(b), sub(g, beat * 3.9, 0.8))
                    for k in range(0, grid, 2):
                        mx.add('growl', at(b, k), reese(g, unit * 1.7, 0.6, cutoff=700))
            elif bs == 'acid':
                pat = [0, 0, 12, 0, 3, 0, 1, 0, 0, 12, 0, 7, 0, 3, 0, 10]
                op = cfg.get('acid_open', 0.7)
                for k in range(16):
                    acc = k in (0, 6, 9, 14)
                    mx.add('acid', at(b, k), acid(g + pat[k], unit * (1.6 if acc else 0.85), 0.9 if acc else 0.6,
                                                  peak=(1200 + 3500 * op) * (1.3 if acc else 0.8), decay=0.08 + 0.08 * op))
                mx.add('bass', mx.bar(b), sub(g, beat * 3.9, 0.55))
            elif bs == 'sub':
                mx.add('bass', mx.bar(b), sub(g, beat * 3.9, 0.6))
            # ---------------- strings
            stv = cfg.get('st')
            if stv in ('spic', 'both') and not (last and nxt is None):
                o = ost or [0, 0, 12, 0, 0, 0, 12, 0, 3, 3, 15, 3, 5, 5, 7, 5]
                base = 55 + (root - 55) % 12
                rel = {(m - root) % 12 for m in voic}
                for k in range(grid):
                    iv = o[k % len(o)]
                    if iv in (1, 13) and (root - progs['A'][0][0] - tr) % 12:
                        iv -= 1        # the flat second only over the home chord
                    if ost_fit:        # (batch 13 on; the earlier tracks keep the sound Zac approved)
                        iv = fit(iv, rel)
                    mx.add('spic', at(b, k), strings([base + iv], unit * 0.9, 0.9 if k % (grid // 4) == 0 else 0.6,
                                                     spic=True, p=-0.3))
            if stv in ('sus', 'both'):
                mx.add('sus', mx.bar(b), strings(voic, beat * 4, 0.4, bright=1800))
            # ---------------- choir, brass, synths, piano bed
            chv = cfg.get('ch')
            if chv in ('oo', 'ah'):
                mx.add('choir', mx.bar(b), choir(voic, beat * 4, 0.25, chv, attack=0.8, release=1.3))
            elif chv == 'chant':
                for k in ((0, 3, 6, 8, 11, 14) if not trip else (0, 3, 5, 6, 9, 11)):
                    mx.add('chant', at(b, k), choir(voic, unit * 1.6, 0.4, 'oh' if k % 2 else 'ah', attack=0.02, release=0.15))
            brv = cfg.get('br')
            if brv == 'hold':
                mx.add('brass', mx.bar(b), brass([g + 12, g + 19], beat * 3.9, 0.5, attack=0.6))
            elif brv == 'chord' and i % 2 == 0:
                mx.add('brass', mx.bar(b), brass(voic, beat * 7.8 if i < n - 1 else beat * 3.9, 0.45, attack=0.5))
            arp = cfg.get('arp')
            if arp and not (last and nxt is None):
                if arp_style == 'wave':    # 8ths rising and falling through the chord, once a bar (batch 13 on)
                    seq = [voic[0], voic[1], voic[2], voic[0] + 12, voic[2] + 12, voic[0] + 12, voic[2], voic[1]]
                    for j, k in enumerate(range(0, grid, 2)):
                        mx.add('arp', at(b, k), synth_pluck(seq[j % 8], unit * 1.9, 0.38 if j % 4 == 0 else 0.3,
                                                            bright=arp * 0.8, wave='saw', p=-0.3 if j % 2 else 0.3))
                    seq = []
                else:
                    seq = [voic[0], voic[2], voic[1] + 12, voic[2], voic[0] + 12, voic[1], voic[2] + 12, voic[1]]
                for k in (range(grid) if seq else ()):
                    mx.add('arp', at(b, k), synth_pluck(seq[k % 8], unit * 0.9, 0.42 if k % 4 == 0 else 0.3, bright=arp,
                                                        wave='saw' if k % 2 else 'square', p=-0.4 if k % 2 else 0.4))
            if cfg.get('pad'):
                mx.add('pad', mx.bar(b), pad(voic, beat * 4 + 0.1, vol=0.3, cutoff=1100, attack=0.8, voices=5))
            if cfg.get('pb'):
                mx.add('pbed', mx.bar(b), P(g + d, beat * 4, 0.42))
                picks = [(4, voic[-1]), (8, voic[0]), (12, voic[1])] if i % 2 == 0 else [(6, voic[1]), (10, voic[-1]), (14, voic[0])]
                for k, m in picks:
                    kk = k if not trip else k * 3 // 4
                    mx.add('pbed', at(b, kk), P(m + 12 + d, (16 - k) * s16, 0.27))
            # ---------------- marching boots, shouts, orchestra hits, metal (batch 9)
            if cfg.get('boots'):
                for k in (range(0, 16, 4) if not trip else range(0, 12, 3)):
                    mx.add('boots', at(b, k), boots(0.8 if k == 0 else 0.7, p=0.1))
            if cfg.get('shout'):
                sk = [] if i % 4 != 3 else ([12] if i % 8 != 7 else [10, 12, 14])
                if trip:
                    sk = [k * 3 // 4 for k in sk]
                for k in sk:
                    mx.add('shout', at(b, k), shout([g + 12, g + 19], 0.7))
            if cfg.get('hits') and (i % 4 == 0):
                mx.add('ohit', at(b, 0), stab([m + 12 for m in voic], 0.9))
            if cfg.get('metal') and i % 2 == 1:    # Zac dislikes this sound (a cowbell to him): don't use it
                for k in ((6, 14) if not trip else (4, 10)):
                    mx.add('metal', at(b, k), metal(0.6, p=-0.4 if k < 8 else 0.4))
            # ---------------- textures
            for tx in cfg.get('tex', ()):
                if tx == 'wail' and i % 4 == 1:
                    for _ in range(1 + (i % 8 == 1)):
                        m0 = voic[rng_.integers(0, 3)] + 12
                        mx.add('wail', mx.bar(b, rng_.uniform(0, 2)),
                               wail(m0, m0 + int(rng_.choice([3, 5, 7])), rng_.uniform(2.2, 3.6), 0.3,
                                    str(rng_.choice(['oo', 'ah'])), p=rng_.uniform(-0.8, 0.8)))
                if tx == 'portal' and first:
                    mx.add('portal', mx.bar(b), portal(beat * 8, 0.45, m=g))
                # the Hearth's forge and the Blight's pulse (batch 13)
                if tx == 'anvil' and i % 2 == 1:
                    for k in ((4, 12) if not trip else (3, 9)):
                        mx.add('anvil', at(b, k), anvil(groot(root) + 36, 0.42 if k < 8 else 0.34, p=-0.4 if k < 8 else 0.4))
                if tx == 'bellows' and i % 4 == 0:
                    mx.add('bellows', mx.bar(b), noise_sweep(beat * 4, 0.3, 150, 1500, rising=(i % 8 == 0)))
                if tx == 'heartbeat':
                    for k, v in (((0, 0.6), (3, 0.42)) if not trip else ((0, 0.6), (2, 0.42))):
                        mx.add('heart', at(b, k), soft_kick(v))
                if tx == 'clicks':
                    for _ in range(i % 3):
                        mx.add('click', at(b, int(rng_.integers(0, grid))), sculk_click(rng_.uniform(0.1, 0.25),
                                                                                         p=rng_.uniform(-0.8, 0.8)))
        # ---------------- melodies, looped over the section
        for entry in cfg.get('mel', ()):
            mname, inst, mtr = entry[0], entry[1], entry[2]
            ph = mels[mname]
            ln = max(e[0] for e in ph) + 1
            ln = 4 if ln <= 4 else 8
            fn, bus = INSTS[inst]
            for rep in range(0, n, ln):
                for bo, k, dur, nm in ph:
                    if rep + bo >= n:
                        continue
                    bb = s0 + rep + bo
                    m = N(nm) + tr + mtr + (drift(bb) if drift and inst == 'piano' else 0)
                    mx.add(bus, at(bb, k), fn(m, dur * unit), jitter=0.006)
    # ---------------- final chord on the bar after the last section
    s0, n, name, cfg = plan[-1]
    endroot = progs[cfg.get('prog', 'A')][0][0] + cfg.get('tr', 0)
    if cfg.get('end', True):
        g = groot(endroot)
        mx.add('pbed', mx.bar(total), P(g + 12, beat * 4, 0.5))
        if any(c.get('gt') for _, _, c in secs):
            chug(mx, 'gtr', mx.bar(total), g, beat * 4, 0.9)
            mx.add('perc', mx.bar(total), boom(0.9))
    pr = dict(PROCS)
    pr.update(procs or {})
    tg = dict(TARGETS)
    tg.update(targets or {})
    used = {k: v for k, v in pr.items() if k in mx.buses}
    stems = None
    if layered:
        stems = {'calm': [k for k in used if k in layered], 'battle': [k for k in used if k not in layered]}
    finish(mx, outname or str(num), used, {k: tg[k] for k in used}, tape, fade=fade, stems=stems)


def chug(mx, bus, t, m, dur, vel=1.0, muted=False, drive=20):
    for take in (0, 1):
        mx.add(bus, t + 0.007 * take, guitar(m, dur, vel, muted=muted, take=take, drive=drive))


RIFF_END = [(0, 0, 0, 6), (6, 0, 1, 1), (7, 0, 1, 1), (8, 1, 0, 4), (12, 3, 0, 4)]


def guitars(mx, at, b, i, n, gt, g, cfg, riffs, trip, beat, unit, bs):
    last = i == n - 1
    if gt == 'riff':
        pats = riffs[cfg.get('rf', 'A')]
        pat = RIFF_END if (last and n >= 4 and not cfg.get('noend')) else pats[i % len(pats)]
        for k, iv, muted, ln in pat:
            chug(mx, 'gtr', at(b, k), g + iv, ln * unit * 0.95, 0.7 if muted else 1.0, muted=bool(muted), drive=21)
            if bs == 'auto' and not muted:
                mx.add('bass', at(b, k), sub(g + iv, ln * unit * 0.95, 0.85))
                mx.add('growl', at(b, k), reese(g + iv, ln * unit * 0.95, 0.5, cutoff=450))
    elif gt == 'riff16':
        # the riff, with muted 16th chugs filling every gap: the batch-6 riffs at pace
        pats = riffs[cfg.get('rf', 'A')]
        pat = RIFF_END if (last and n >= 4 and not cfg.get('noend')) else pats[i % len(pats)]
        busy = set()
        for k, iv, muted, ln in pat:
            chug(mx, 'gtr', at(b, k), g + iv, ln * unit * 0.95, 0.7 if muted else 1.0, muted=bool(muted), drive=21)
            busy.update(range(k, k + max(1, ln)))
        for k in range(16):
            if k not in busy:
                chug(mx, 'gtr', at(b, k), g, unit * 0.85, 0.6, muted=True, drive=21)
    elif gt == 'chug16':
        grid = 16 if not trip else 12
        acc = (0, 8) if not trip else (0, 6)
        for k in range(grid):
            if last and k >= grid // 2:
                if k in (grid // 2, grid // 2 + (4 if not trip else 3)):
                    chug(mx, 'gtr', at(b, k), g + (1 if k == grid // 2 else 3), unit * 3.6, 1.0)
                continue
            op = k in acc
            chug(mx, 'gtr', at(b, k), g, unit * (1.8 if op else 0.85), 1.0 if op else 0.62, muted=not op, drive=21)
    elif gt == 'stop':
        # stop-start: hard hits with air between them, an orchestra hit doubling each
        hits = cfg.get('hit_steps', (0, 3, 6, 10)) if not trip else (0, 2, 6, 9)
        for j, k in enumerate(hits):
            iv = 1 if (j == len(hits) - 1 and i % 2 == 1) else 0
            chug(mx, 'gtr', at(b, k), g + iv, unit * 1.8, 1.0, drive=22)
    elif gt == 'hold':
        chug(mx, 'gtr', mx.bar(b), g, beat * 3.85, 0.95, drive=22)
    elif gt == 'half':
        chug(mx, 'gtr', at(b, 0), g, beat * 2.6, 1.0, drive=22)
        chug(mx, 'gtr', at(b, 10 if not trip else 8), g + (3 if last else 0), beat * 1.4, 0.9, drive=22)
    elif gt == 'chug':
        accents = (0, 6, 10) if not trip else (0, 3, 6, 9)
        step = 2 if not trip else 1
        grid = 16 if not trip else 12
        for k in range(0, grid, step):
            if last and k >= grid // 2:
                if k % 4 == 0:
                    chug(mx, 'gtr', at(b, k), g + (1 if k == grid // 2 else 3), unit * 3.6, 1.0)
                continue
            op = k in accents
            chug(mx, 'gtr', at(b, k), g, unit * (1.8 if op else 0.9), 1.0 if op else 0.7, muted=not op, drive=21)
    elif gt == 'gallop':
        for bt in range(4):
            iv = 1 if (bt == 2 and i % 2 == 0) else 0
            for k, muted in ((0, 0), (1, 1), (2, 1)):
                chug(mx, 'gtr', at(b, bt * 3 + k), g + iv, unit * (0.9 if muted else 1.5), 0.7 if muted else 1.0,
                     muted=bool(muted), drive=20)
            mx.add('growl', at(b, bt * 3), reese(g + iv, unit * 2.6, 0.8, cutoff=900))
        mx.add('bass', mx.bar(b), sub(g, beat * 3.9, 0.7))
    elif gt == 'ring' and i % 2 == 0:
        chug(mx, 'gtr', mx.bar(b), g, beat * 7.5, 0.85, drive=20)
    elif gt == 'swell' and i % 2 == 0:
        for take in (0, 1):
            mx.add('swell', mx.bar(b) + 0.01 * take, swell(g, beat * 7.5, 0.5, take, attack=beat * 2))
    elif gt == 'mute4':
        for k in (0, 4, 8, 12) if not trip else (0, 3, 6, 9):
            chug(mx, 'gtr', at(b, k), g, unit * 0.9, 0.55, muted=True, drive=15)


def drums(mx, at, b, i, dr, trip, root):
    alt = i % 2
    if dr == 'march':
        for k in ((0, 6, 10) if not alt else (0, 3, 6, 10)):
            mx.add('kick', at(b, k), kick(1.0 if k == 0 else 0.85))
        for k in (4, 12):
            mx.add('snare', at(b, k), snare(1.0, gated=False))
        for k in range(0, 16, 2):
            mx.add('hats', at(b, k), hat(0.38 if k % 4 == 0 else 0.25))
        for k in (2, 14):
            mx.add('perc', at(b, k), boom(0.4))
        if i % 4 == 0:
            mx.add('perc', at(b, 0), timpani(groot(root), 0.9))
    elif dr == 'doom':
        mx.add('kick', at(b, 0), kick(1.0, punch=0.8))
        mx.add('kick', at(b, 10), kick(0.85, punch=0.8))
        mx.add('snare', at(b, 8), snare(1.0, gated=False))
        mx.add('cym', at(b, 0), hat(0.9 if not alt else 0.6, open_=True))
        for k in (4, 12):
            mx.add('cym', at(b, k), hat(0.4, open_=True))
    elif dr == 'doomhit':
        mx.add('kick', at(b, 0), kick(1.0, punch=0.8))
        mx.add('perc', at(b, 0), boom(0.6))
        mx.add('snare', at(b, 8), snare(1.0, gated=False))
        mx.add('cym', at(b, 0), hat(1.0, open_=True))
        mx.add('cym', at(b, 8), hat(0.6, open_=True))
    elif dr == 'half':
        for k, v in ((0, 1.0), (7, 0.6), (10, 0.85)):
            mx.add('kick', at(b, k), kick(v, punch=0.7))
        mx.add('snare', at(b, 8), snare(0.95, gated=False))
        mx.add('snare', at(b, 8), soft_snare(0.5))
        for k in range(0, 16, 2):
            mx.add('hats', at(b, k), hat(0.35 if k % 4 == 0 else 0.22))
        mx.add('cym', at(b, 0), hat(0.5, open_=True))
    elif dr == 'drive':
        for k in ((0, 10) if not alt else (0, 3, 10)):
            mx.add('kick', at(b, k), kick(1.0))
        for k in (4, 12):
            mx.add('snare', at(b, k), snare(1.0))
        for k in (7, 15):
            mx.add('snare', at(b, k), snare(0.3, gated=False))
        for k in range(16):
            mx.add('hats', at(b, k), hat(0.5 if k % 2 == 0 else 0.3, open_=(k == 6)))
    elif dr == 'four':
        for bt in range(4):
            mx.add('kick', at(b, bt * 4), dkick(1.0))
        for k in (2, 6, 10, 14):
            mx.add('hats', at(b, k), hat(0.45, open_=True))
        for k in range(1, 16, 2):
            mx.add('hats', at(b, k), hat(0.16))
        for k in (4, 12):
            mx.add('snare', at(b, k), clap(0.7))
    elif dr == 'ind':
        for k in ((0, 8, 11) if not alt else (0, 6, 8, 10)):
            mx.add('kick', at(b, k), kick(1.0 if k in (0, 8) else 0.8))
        for k in (4, 12):
            mx.add('snare', at(b, k), snare(1.0))
            mx.add('snare', at(b, k), clap(0.35))
        for k in range(0, 16, 2):
            mx.add('hats', at(b, k), hat(0.38 if k % 4 == 0 else 0.24, open_=(alt and k == 14)))
    elif dr == 'indx':
        for k in ((0, 2, 8, 10) if not alt else (0, 2, 8, 10, 11)):
            mx.add('kick', at(b, k), kick(1.0 if k in (0, 8) else 0.75))
        for k in (4, 12):
            mx.add('snare', at(b, k), snare(1.0))
            mx.add('snare', at(b, k), clap(0.35))
        for k in range(16):
            mx.add('hats', at(b, k), hat(0.4 if k % 2 == 0 else 0.22))
    elif dr == 'tick':
        mx.add('kick', at(b, 0), soft_kick(0.6))
        mx.add('kick', at(b, 8), soft_kick(0.45))
        for k in range(16):
            mx.add('hats', at(b, k), hat(0.16 if k % 4 == 0 else 0.09, p=0.3))
        for k in (4, 12):      # (was the metal hit; Zac hears it as a cowbell)
            mx.add('perc', at(b, k), soft_snare(0.22 if k == 12 else 0.15))
    elif dr == 'field':
        # a military field-drum cadence over a plain kick: accents on the beats, ghost notes between, a roll every 4th bar
        mx.add('kick', at(b, 0), kick(1.0, punch=0.8))
        mx.add('kick', at(b, 8), kick(0.85, punch=0.8))
        roll = i % 4 == 3
        for k in range(16):
            if k in (4, 12):
                mx.add('snare', at(b, k), snare(0.95, gated=False))
            elif roll and k >= 12:
                mx.add('field', at(b, k), soft_snare(0.35 + 0.08 * (k - 12)))
            elif k in (0, 8):
                mx.add('field', at(b, k), soft_snare(0.45))
            elif k % 2 == 0 or k in (3, 11):
                mx.add('field', at(b, k), soft_snare(0.18 if k % 2 else 0.24))
        mx.add('cym', at(b, 0), hat(0.5 if i % 2 == 0 else 0.3, open_=True))
    elif dr == 'milT':
        # field drum in 12/8: kick on 1 and 3, snare accents on 2 and 4, triplet ghosts, a roll into every 4th bar
        mx.add('kick', at(b, 0), kick(1.0, punch=0.8))
        mx.add('kick', at(b, 6), kick(0.85, punch=0.8))
        for k in range(12):
            if k in (3, 9):
                mx.add('snare', at(b, k), snare(0.95, gated=False))
            elif i % 4 == 3 and k >= 9:
                mx.add('field', at(b, k), soft_snare(0.4 + 0.1 * (k - 9)))
            else:
                mx.add('field', at(b, k), soft_snare(0.3 if k % 3 == 0 else 0.16))
        mx.add('cym', at(b, 0), hat(0.5 if i % 2 == 0 else 0.3, open_=True))
    elif dr == 'brkbeat':
        # a syncopated breakbeat (Tiberian Sun territory): moves without pounding
        for k, v in ((0, 1.0), (7, 0.6), (10, 0.85)) if not alt else ((0, 1.0), (3, 0.5), (10, 0.85), (13, 0.5)):
            mx.add('kick', at(b, k), kick(v, punch=0.7))
        for k in (4, 12):
            mx.add('snare', at(b, k), snare(0.9, gated=False))
        for k in (9, 15):
            mx.add('snare', at(b, k), soft_snare(0.3))
        for k in range(16):
            mx.add('hats', at(b, k), hat(0.3 if k % 4 == 2 else 0.14, open_=(k == 14 and alt), p=0.3))
    elif dr == 'pulse':
        mx.add('kick', at(b, 0), soft_kick(0.6))
        mx.add('kick', at(b, 10), soft_kick(0.45))
        mx.add('snare', at(b, 8), soft_snare(0.45))
        for k in range(0, 16, 2):
            mx.add('hats', at(b, k), shaker(0.15 if k % 4 == 0 else 0.1, p=0.3))
    elif dr == 'taiko':
        for k, v in ((0, 0.8), (3, 0.5), (6, 0.6), (10, 0.55)):
            mx.add('perc', at(b, k), boom(v))
        mx.add('perc', at(b, 0), timpani(groot(root), 0.9))
        mx.add('perc', at(b, 8), timpani(groot(root), 0.6))
    elif dr == 'heart':
        mx.add('perc', at(b, 0), boom(0.55))
        mx.add('perc', at(b, 6 if not trip else 4), tom(groot(root) + 12, 0.4, decay=0.5))
    elif dr == 'gallop':
        for k in (0, 2, 3, 8, 9):
            mx.add('kick', at(b, k), kick(1.0 if k % 3 == 0 else 0.75))
        mx.add('snare', at(b, 6), snare(1.0, gated=False))
        for k in range(0, 12, 3):
            mx.add('hats', at(b, k), hat(0.35))
        if i % 4 == 0:
            mx.add('perc', at(b, 0), boom(0.8))
    elif dr == 'doomT':
        mx.add('kick', at(b, 0), kick(1.0, punch=0.8))
        mx.add('kick', at(b, 8), kick(0.8, punch=0.8))
        mx.add('snare', at(b, 6), snare(1.0, gated=False))
        mx.add('cym', at(b, 0), hat(0.9, open_=True))
        for k in range(0, 12):
            mx.add('perc', at(b, k), tom(groot(root) + 12 - 5 * (k % 3 == 2), 0.35 + 0.2 * (k % 3 == 0), p=-0.4 + 0.07 * k))
    elif dr == 'taikoT':
        for k in range(12):
            mx.add('perc', at(b, k), boom(0.55 if k % 3 == 0 else 0.25))
        mx.add('perc', at(b, 0), timpani(groot(root), 0.9))


def _strline(m, d):
    return strings([m], d, 0.55, bright=2400)


INSTS = {
    'piano': (pn(0.55), 'piano'),
    'pianos': (pn(0.45), 'piano'),
    'horns': (br(0.62, attack=0.1), 'horns'),
    'lead': (T, 'lead'),
    'synth': (lambda m, d: synth_pluck(m, d * 0.95, 0.4, bright=0.6, wave='saw', p=0.1), 'synth'),
    'strings': (_strline, 'sline'),
    'choir': (lambda m, d: choir([m], d, 0.32, 'ah', attack=0.15, release=0.6), 'cline'),
    'ep': (lambda m, d: epiano(m, 0.5, max(d * 1.2, 0.3)), 'ep'),
}

PROCS = {
    'magma': {'rev': [('room', 0.2)]}, 'drone': {'lp': 700},
    'kick': {'rev': [('room', 0.15)]}, 'snare': {'rev': [('big', 0.35)]}, 'cym': {'lp': 9000, 'rev': [('big', 0.35)]},
    'hats': {'lp': 10000}, 'perc': {'rev': [('hall', 0.3)]}, 'fx': {'rev': [('big', 0.4)]},
    'gtr': {'sc': 0.12, 'rev': [('hall', 0.15)]}, 'swell': {'rev': [('big', 0.45)]},
    'bass': {'lp': 500, 'sc': 0.2}, 'growl': {'lp': 1100, 'sc': 0.3}, 'acid': {'sc': 0.35, 'delay': (0.75, 0.25, 0.12)},
    'spic': {'rev': [('hall', 0.3)]}, 'sus': {'rev': [('big', 0.45)]}, 'choir': {'rev': [('big', 0.45)]},
    'chant': {'rev': [('hall', 0.35)]}, 'brass': {'rev': [('hall', 0.35)]}, 'arp': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.25)]},
    'pad': {'rev': [('big', 0.4)]}, 'pbed': {'lp': 4400, 'rev': [('big', 0.45)]},
    'wail': {'lp': 3500, 'delay': (1.5, 0.35, 0.25), 'rev': [('big', 0.6)]}, 'portal': {'rev': [('big', 0.4)]},
    'click': {'rev': [('big', 0.4)]},
    'piano': {'lp': 4800, 'delay': (1.5, 0.25, 0.15), 'rev': [('big', 0.45)]}, 'horns': {'rev': [('hall', 0.35)]},
    'lead': {'delay': (0.75, 0.3, 0.2), 'rev': [('hall', 0.3)]}, 'synth': {'delay': (0.75, 0.35, 0.25), 'rev': [('hall', 0.3)]},
    'sline': {'rev': [('big', 0.4)]}, 'cline': {'rev': [('big', 0.45)]},
    'seq': {'lp': 2200, 'sc': 0.25}, 'field': {'lp': 6000, 'rev': [('hall', 0.25)]}, 'boots': {'rev': [('room', 0.2), ('hall', 0.1)]},
    'shout': {'rev': [('hall', 0.35)]}, 'ohit': {'rev': [('hall', 0.3)]}, 'metal': {'rev': [('hall', 0.25)]},
    'anvil': {'rev': [('hall', 0.3)]}, 'bellows': {'lp': 3000, 'rev': [('big', 0.3)]}, 'heart': {'lp': 2000, 'rev': [('room', 0.2)]},
    'ep': {'lp': 5000, 'delay': (0.75, 0.25, 0.18), 'rev': [('big', 0.35)]},
}
TARGETS = {
    'magma': -28, 'drone': -26, 'kick': -16, 'snare': -18, 'cym': -27, 'hats': -28, 'perc': -19, 'fx': -28,
    'gtr': -17, 'swell': -22, 'bass': -18, 'growl': -23, 'acid': -18, 'spic': -21, 'sus': -24, 'choir': -25,
    'chant': -22, 'brass': -23, 'arp': -22, 'pad': -26, 'pbed': -21, 'wail': -26, 'portal': -24, 'click': -29,
    'piano': -18, 'horns': -18, 'lead': -19, 'synth': -21, 'sline': -20, 'cline': -21,
    'seq': -19, 'field': -27, 'boots': -20, 'shout': -21, 'ohit': -21, 'metal': -24,
    'anvil': -26, 'bellows': -29, 'heart': -22, 'ep': -20,
}
NIGHT_T = {'gtr': -21, 'kick': -20, 'snare': -22, 'cym': -28, 'perc': -21, 'bass': -21, 'pbed': -20}
NIGHT_P = {'gtr': {'lp': 3500, 'rev': [('big', 0.4)]}, 'kick': {'lp': 4000, 'rev': [('big', 0.3)]},
           'snare': {'lp': 5000, 'rev': [('big', 0.5)]}}


def C(*pairs):
    """Chord list from ('E1', 'G3 B3 E4') pairs."""
    return [(N(r), [N(x) for x in v.split()]) for r, v in pairs]


# =====================================================================================================
def t49():
    """Brimstone, re-scored: an orchestral doom march. E Phrygian, 100 BPM, up a tone for the last third."""
    m = B6['t34']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('A1', 'E3 A3 C4'), ('Bb1', 'F3 Bb3 D4'), ('C2', 'E3 G3 C4'), ('E1', 'E3 G#3 B3'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'C5'), (0, 8, 8, 'E5'), (1, 0, 8, 'D5'), (1, 8, 4, 'F5'), (1, 12, 4, 'D5'), (2, 0, 8, 'E5'),
                   (2, 8, 8, 'G5'), (3, 0, 6, 'F5'), (3, 6, 2, 'E5'), (3, 8, 8, 'G#4')]}
    secs = [
        ('in', 4, dict(dr='taiko', st='spic', br='hold')),
        ('A', 8, dict(dr='march', gt='riff', st='spic', mel=[('MA', 'horns', -12)])),
        ('B', 8, dict(prog='B', dr='doom', gt='hold', st='sus', ch='ah', mel=[('MB', 'horns', 0)])),
        ('C', 8, dict(prog='C', dr='doomhit', gt='half', ch='chant', br='hold', mel=[('MC', 'piano', 0)])),
        ('brk', 8, dict(st='both', pb=True, mel=[('MA', 'piano', 12)])),
        ('A2', 8, dict(tr=2, dr='march', gt='riff', st='spic', mel=[('MA', 'lead', 0)])),
        ('C2', 8, dict(prog='C', tr=2, dr='doomhit', gt='half', ch='chant', st='sus', mel=[('MC', 'horns', 0), ('MC', 'lead', -12)])),
        ('B2', 8, dict(prog='B', tr=2, dr='march', gt='chug', ch='ah', br='chord', mel=[('MB', 'horns', 12), ('MB', 'strings', 0)])),
        ('out', 4, dict(tr=2, dr='taiko', st='spic', pb=True, mel=[('MB', 'piano', 0)])),
    ]
    song(49, 100, secs, progs, mels, dict(drive=1.8, wow=0.0007), riffs={'A': [m['RIFF']]}, ost=m['OST'], tex=('magma',))


def t50():
    """Basalt, re-scored: a slow doom groove. A Phrygian, 76 BPM; the last part goes up a half step."""
    m = B6['t35']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('D2', 'F3 A3 D4'), ('C2', 'E3 G3 C4'), ('Bb1', 'F3 Bb3 D4'), ('A1', 'E3 A3 C#4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'A4'), (0, 8, 8, 'D5'), (1, 0, 8, 'C5'), (1, 8, 8, 'G4'), (2, 0, 8, 'F4'), (2, 8, 8, 'Bb4'),
                   (3, 0, 6, 'Bb4'), (3, 6, 2, 'A4'), (3, 8, 8, 'C#5')]}
    riffs = {'A': [[(0, 0, 0, 6), (7, 0, 1, 1), (8, 1, 0, 2), (10, 0, 0, 4), (14, -2, 0, 2)],
                   [(0, 0, 0, 6), (7, 0, 1, 1), (8, 3, 0, 2), (10, 1, 0, 4), (14, 0, 1, 2)]]}
    secs = [
        ('in', 4, dict(pb=True, gt='swell', mel=[('MA', 'piano', 0)])),
        ('A', 8, dict(dr='half', gt='riff', mel=[('MA', 'piano', 12)])),
        ('B', 8, dict(prog='B', dr='doom', gt='hold', ch='oo', mel=[('MB', 'piano', 0), ('MB', 'strings', -12)])),
        ('brk', 4, dict(prog='C', gt='swell', st='sus', pb=True, mel=[('MC', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='doomhit', gt='half', br='hold', ch='ah', mel=[('MC', 'lead', 0)])),
        ('A2', 8, dict(dr='half', gt='riff', st='sus', mel=[('MA', 'lead', 0), ('MA', 'pianos', 12)])),
        ('B2', 8, dict(prog='B', tr=1, dr='doom', gt='chug', ch='ah', br='chord', mel=[('MB', 'horns', 0)])),
        ('out', 4, dict(tr=1, gt='ring', pb=True, mel=[('MA', 'piano', 0)])),
    ]
    song(50, 76, secs, progs, mels, dict(drive=1.7, wow=0.0009), riffs=riffs, swing=0.03, tex=('drone',))


def t51():
    """Soul Valley, re-scored for night: far-off doom, cold strings. G Phrygian, 60 BPM."""
    m = B6['t36']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('C2', 'G3 C4 Eb4'), ('Bb1', 'F3 Bb3 D4'), ('Ab1', 'Eb3 Ab3 C4'), ('G1', 'G3 B3 D4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'Eb5'), (0, 8, 8, 'C5'), (1, 0, 8, 'D5'), (1, 8, 8, 'Bb4'), (2, 0, 8, 'C5'), (2, 8, 8, 'Eb5'),
                   (3, 0, 6, 'Ab4'), (3, 6, 2, 'G4'), (3, 8, 8, 'B4')]}
    secs = [
        ('in', 4, dict(pb=True, gt='swell')),
        ('A', 8, dict(pb=True, gt='ring', ch='oo', dr='heart', mel=[('MA', 'piano', 0)])),
        ('B', 8, dict(prog='B', pb=True, st='sus', dr='pulse', bs='sub', mel=[('MB', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='doom', gt='hold', ch='oo', mel=[('MC', 'lead', -12), ('MC', 'pianos', 0)])),
        ('A2', 8, dict(pb=True, st='sus', gt='ring', dr='heart', mel=[('MA', 'piano', 12), ('MA', 'strings', -12)])),
        ('out', 4, dict(pb=True, mel=[('MA', 'pianos', 0)])),
    ]
    song(51, 60, secs, progs, mels, dict(drive=1.4, wow=0.0013, hiss_db=-57), tex=('drone',),
         procs=NIGHT_P, targets=NIGHT_T, fade=6.0)


def t52():
    """Wail, re-scored for night: ghasts over a slow, heavy middle. B Phrygian, 66 BPM."""
    m = B6['t37']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('E1', 'E3 G3 B3'), ('D2', 'D3 F#3 A3'), ('C2', 'E3 G3 C4'), ('F#1', 'F#3 A#3 C#4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'B4'), (0, 8, 8, 'G4'), (1, 0, 8, 'A4'), (1, 8, 8, 'F#4'), (2, 0, 8, 'G4'), (2, 8, 8, 'E4'),
                   (3, 0, 6, 'G4'), (3, 6, 2, 'F#4'), (3, 8, 8, 'A#4')]}
    secs = [
        ('in', 4, dict(pb=True, tex=('wail',))),
        ('A', 8, dict(pb=True, bs='sub', gt='ring', tex=('wail',), mel=[('MA', 'piano', 12)])),
        ('B', 8, dict(prog='B', dr='doomhit', gt='hold', br='hold', ch='ah', mel=[('MB', 'lead', 0)])),
        ('C', 8, dict(prog='C', st='sus', pb=True, dr='heart', ch='oo', mel=[('MC', 'piano', 12), ('MC', 'strings', 0)])),
        ('A2', 8, dict(pb=True, gt='ring', bs='sub', tex=('wail',), mel=[('MA', 'piano', 24)])),
        ('out', 4, dict(pb=True, tex=('wail',), mel=[('MA', 'pianos', 12)])),
    ]
    song(52, 66, secs, progs, mels, dict(drive=1.5, wow=0.0012, hiss_db=-57), tex=('magma',),
         procs=NIGHT_P, targets=NIGHT_T, fade=6.0)


def t53():
    """Gatecrash, re-scored: portals, a sequencer, acid and a guitar riff. D Phrygian, 128 BPM."""
    m = B6['t38']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('G1', 'G3 Bb3 D4'), ('F1', 'F3 A3 C4'), ('Eb2', 'G3 Bb3 Eb4'), ('A1', 'A3 C#4 E4'))}
    mels = {'LEAD': m['LEAD'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'D5'), (0, 8, 8, 'Bb4'), (1, 0, 8, 'C5'), (1, 8, 8, 'A4'), (2, 0, 8, 'Bb4'), (2, 8, 8, 'G4'),
                   (3, 0, 6, 'Bb4'), (3, 6, 2, 'A4'), (3, 8, 8, 'C#5')]}
    secs = [
        ('in', 8, dict(arp=0.3, pad=True, bs='sub', tex=('portal',))),
        ('A', 16, dict(dr='drive', gt='riff', arp=0.6, tex=('portal',), mel=[])),
        ('B', 8, dict(prog='B', dr='four', bs='acid', ch='ah', mel=[('MB', 'horns', 0)])),
        ('brk', 8, dict(arp=0.9, st='sus', pad=True, tex=('portal',), mel=[('LEAD', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='doomhit', gt='hold', br='chord', ch='chant', mel=[('MC', 'lead', 0)])),
        ('A2', 8, dict(dr='drive', gt='riff', arp=0.8, mel=[('LEAD', 'lead', 0)])),
        ('A3', 8, dict(tr=2, dr='drive', gt='riff', arp=0.9, ch='ah', tex=('portal',), mel=[('LEAD', 'lead', 12), ('LEAD', 'synth', 0)])),
        ('B2', 8, dict(prog='B', tr=2, dr='four', bs='acid', acid_open=1.0, br='chord', mel=[('MB', 'horns', 12)])),
    ]
    song(53, 128, secs, progs, mels, dict(drive=2.0, wow=0.0005), riffs={'A': [m['RIFF']]}, tex=())


def t54():
    """Tusk, re-scored: the hoglin stampede, now orchestral doom in 12/8. F# Phrygian, 96 BPM (dotted beats)."""
    m = B6['t40']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('B1', 'F#3 B3 D4'), ('A1', 'E3 A3 C#4'), ('G1', 'G3 B3 D4'), ('C#2', 'G#3 C#4 F4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 6, 'D5'), (0, 6, 6, 'B4'), (1, 0, 6, 'C#5'), (1, 6, 6, 'A4'), (2, 0, 6, 'B4'), (2, 6, 6, 'G4'),
                   (3, 0, 4, 'D5'), (3, 4, 2, 'C#5'), (3, 6, 6, 'F5')]}
    ost = [0, 0, 12, 0, 3, 0, 1, 0, 0, 7, 5, 3]
    secs = [
        ('in', 4, dict(dr='taikoT', br='hold', st='spic')),
        ('A', 8, dict(dr='gallop', gt='gallop', mel=[('MA', 'horns', 0)])),
        ('B', 8, dict(prog='B', dr='doomT', gt='hold', ch='ah', st='sus', mel=[('MB', 'horns', 0)])),
        ('brk', 8, dict(dr='taikoT', st='spic', pb=True, mel=[('MA', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='doomT', gt='half', ch='chant', br='hold', mel=[('MC', 'lead', 0)])),
        ('A2', 8, dict(tr=1, dr='gallop', gt='gallop', st='spic', mel=[('MA', 'lead', 0), ('MA', 'horns', -12)])),
        ('B2', 8, dict(prog='B', tr=1, dr='doomT', gt='chug', ch='chant', br='chord', mel=[('MB', 'horns', 12), ('MB', 'strings', 0)])),
        ('out', 4, dict(tr=1, dr='taikoT', pb=True, mel=[('MA', 'piano', 0)])),
    ]
    song(54, 96, secs, progs, mels, dict(drive=1.8, wow=0.0006), ost=ost, trip=True)


def t55():
    """Molten, re-scored and layered: the calm part is piano, strings, choir and drone; the battle part brings the
    doom on top in sync. C# Phrygian, 96 BPM."""
    m = B6['t41']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('F#1', 'F#3 A3 C#4'), ('E1', 'E3 G#3 B3'), ('D2', 'F#3 A3 D4'), ('G#1', 'G#3 C4 D#4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'C#5'), (0, 8, 8, 'A4'), (1, 0, 8, 'B4'), (1, 8, 8, 'G#4'), (2, 0, 8, 'A4'), (2, 8, 8, 'F#4'),
                   (3, 0, 6, 'A4'), (3, 6, 2, 'G#4'), (3, 8, 8, 'C5')]}
    riffs = {'A': [m['RIFF']]}
    secs = [
        ('in', 8, dict(pb=True, dr='heart', gt='mute4', mel=[])),
        ('A', 16, dict(pb=True, st='sus', dr='doom', gt='riff', mel=[('MA', 'piano', 0)])),
        ('B', 8, dict(prog='B', pb=True, ch='ah', dr='doomhit', gt='hold', br='hold', mel=[('MB', 'piano', 0), ('MB', 'horns', -12)])),
        # Zac: "a spot around 1:30-2:00 that got a little slow". The break is now 4 bars with a pulse under it,
        # and the C section chugs in eighths instead of holding half-bar chords.
        ('brk', 4, dict(prog='C', pb=True, st='sus', dr='tick', bs='seq', gt='mute4', mel=[('MC', 'piano', 12)])),
        ('C', 8, dict(prog='C', pb=True, ch='oo', dr='doom', gt='chug', st='spic', mel=[('MC', 'piano', 0), ('MC', 'lead', 0)])),
        ('A2', 16, dict(tr=2, pb=True, st='sus', dr='march', gt='riff', mel=[('MA', 'piano', 12), ('MA', 'lead', 0)])),
        ('out', 8, dict(tr=2, pb=True, ch='oo', dr='heart', gt='mute4', mel=[('MB', 'piano', 0)])),
    ]
    calm = ['pbed', 'piano', 'sus', 'choir', 'drone', 'magma', 'sline', 'cline']
    song(55, 96, secs, progs, mels, dict(drive=1.6, wow=0.0008), riffs=riffs, tex=('drone',), layered=calm)


def t56():
    """Turning, re-scored for night: a piglin far from the netherrack. The piano slides out of tune as it goes,
    and the Blight creeps in. A Phrygian, 70 BPM."""
    m = B6['t42']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('D2', 'A3 D4 F4'), ('C2', 'G3 C4 E4'), ('Bb1', 'Bb3 D4 F4'), ('E1', 'G#3 B3 E4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'F5'), (0, 8, 8, 'D5'), (1, 0, 8, 'E5'), (1, 8, 8, 'C5'), (2, 0, 8, 'D5'), (2, 8, 8, 'Bb4'),
                   (3, 0, 6, 'F5'), (3, 6, 2, 'E5'), (3, 8, 8, 'G#4')]}

    def drift(b):
        return -0.34 * min(1.0, max(0.0, (b - 6) / 34)) ** 1.6

    secs = [
        ('in', 4, dict(pb=True, gt='swell', mel=[('MA', 'strings', 0)])),
        ('A', 8, dict(pb=True, dr='pulse', gt='ring', bs='sub', mel=[('MA', 'piano', 0)])),
        ('B', 8, dict(prog='B', pb=True, st='sus', dr='pulse', bs='sub', ch='oo', mel=[('MB', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='doom', gt='hold', ch='oo', tex=('clicks',), mel=[('MC', 'lead', -12), ('MC', 'piano', 0)])),
        ('A2', 8, dict(pb=True, gt='ring', dr='heart', bs='sub', tex=('clicks',), mel=[('MA', 'piano', 12)])),
        ('out', 6, dict(pb=True, tex=('clicks',), mel=[('MA', 'pianos', 0)])),
    ]
    song(56, 70, secs, progs, mels, dict(drive=1.4, wow=0.0016, hiss_db=-56), drift=drift, tex=('drone',),
         procs=NIGHT_P, targets=NIGHT_T, fade=6.0)


def t57():
    """Bastion, re-scored: a swung, heavy groove with brass. C Phrygian, 90 BPM."""
    m = B6['t39']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('F1', 'F3 Ab3 C4'), ('Eb2', 'Eb3 G3 Bb3'), ('Db2', 'F3 Ab3 Db4'), ('G1', 'G3 B3 D4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'C5'), (0, 8, 8, 'Ab4'), (1, 0, 8, 'Bb4'), (1, 8, 8, 'G4'), (2, 0, 8, 'Ab4'), (2, 8, 8, 'F4'),
                   (3, 0, 6, 'Ab4'), (3, 6, 2, 'G4'), (3, 8, 8, 'B4')]}
    riffs = {'A': [[(0, 0, 0, 3), (3, 0, 1, 1), (6, 1, 0, 2), (8, 0, 0, 2), (10, 0, 1, 1), (11, 0, 0, 2), (14, -2, 0, 2)],
                   [(0, 0, 0, 3), (3, 0, 1, 1), (6, 3, 0, 2), (8, 1, 0, 2), (10, 0, 1, 1), (11, 0, 0, 3), (14, 0, 1, 1)]]}
    secs = [
        ('in', 4, dict(pb=True, dr='pulse', bs='sub', mel=[('MA', 'piano', 12)])),
        ('A', 8, dict(dr='half', gt='riff', br='chord', mel=[('MA', 'piano', 12)])),
        ('B', 8, dict(prog='B', dr='doom', gt='hold', ch='ah', mel=[('MB', 'horns', 0)])),
        ('brk', 4, dict(prog='C', pb=True, st='sus', mel=[('MC', 'piano', 12)])),
        ('C', 8, dict(prog='C', dr='four', bs='acid', ch='chant', mel=[('MC', 'lead', 0)])),
        ('A2', 8, dict(tr=1, dr='half', gt='riff', st='sus', mel=[('MA', 'horns', 0), ('MA', 'piano', 12)])),
        ('B2', 8, dict(prog='B', tr=1, dr='doomhit', gt='chug', ch='ah', br='chord', mel=[('MB', 'lead', 12)])),
        ('out', 4, dict(tr=1, pb=True, gt='ring', mel=[('MA', 'piano', 12)])),
    ]
    # Zac tried a steadier version and preferred this original one (with its changeups).
    song(57, 90, secs, progs, mels, dict(drive=1.7, wow=0.0008), riffs=riffs, swing=0.035)


def t58():
    """Lava Sea, re-scored: a strider's walk, now on a sequencer, with the guitars coming down in the middle.
    F Phrygian, 92 BPM."""
    m = B6['t43']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('Bb1', 'F3 Bb3 Db4'), ('Ab1', 'Eb3 Ab3 C4'), ('Gb1', 'Gb3 Bb3 Db4'), ('C2', 'G3 C4 E4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'F5'), (0, 8, 8, 'Db5'), (1, 0, 8, 'Eb5'), (1, 8, 8, 'C5'), (2, 0, 8, 'Db5'), (2, 8, 8, 'Bb4'),
                   (3, 0, 6, 'Db5'), (3, 6, 2, 'C5'), (3, 8, 8, 'E5')]}
    secs = [
        ('in', 4, dict(arp=0.3, pad=True, bs='sub')),
        ('A', 8, dict(arp=0.5, pad=True, dr='pulse', bs='sub', mel=[('MA', 'piano', 0)])),
        ('A1', 8, dict(arp=0.7, dr='half', bs='sub', st='sus', mel=[('MA', 'synth', 0), ('MA', 'pianos', -12)])),
        ('B', 8, dict(prog='B', dr='doom', gt='hold', ch='oo', mel=[('MB', 'horns', 0)])),
        ('brk', 4, dict(prog='C', arp=0.9, pad=True, mel=[('MC', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='half', bs='acid', acid_open=0.6, arp=0.6, ch='ah', mel=[('MC', 'lead', 0)])),
        ('A2', 8, dict(tr=2, dr='doom', gt='chug', arp=0.8, mel=[('MA', 'lead', 0), ('MA', 'piano', 12)])),
        ('out', 4, dict(tr=2, arp=0.4, pad=True, mel=[('MA', 'piano', 0)])),
    ]
    song(58, 92, secs, progs, mels, dict(drive=1.6, wow=0.0012), swing=0.03, tex=('magma',))


if __name__ == '__main__':
    {str(n): f for n, f in ((49, t49), (50, t50), (51, t51), (52, t52), (53, t53), (54, t54), (55, t55), (56, t56),
                            (57, t57), (58, t58))}[sys.argv[1]]()
