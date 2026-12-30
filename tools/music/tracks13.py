"""Batch 13 (Dec 2026): nine more tracks so long games don't run out. Zac: "mostly shared with a little extra in the
hearth and blight categories... the whole thing has a sound... it's varied, but complimentary." Usage:
python3 tracks13.py <71-79>

Built with the batch-8 arranging engine (song() in tracks8.py), so they sit with the Gilded tracks, but each leans on
what the older Hearth and Blight tracks are made of: the Hearth's anvils, bellows, brass, field drum and felt piano in
D and G minor resolving up to major; the Blight's heartbeat, sculk clicks, out-of-tune piano, drone and tritones.
The shared ones mix the three: a piano tune, guitars, strings, horns, and a Phrygian turn now and then.
One groove per track; no boots, shouts or orchestra hits; no metal hit.

Shared  71 Shardfall      E minor, 104   the game's theme: piano tune, guitar riff, horns; a Phrygian turn for the C part
        72 Motherlode     A minor, 112   a breakbeat groove: sequenced bass, synth arpeggio, the tune on a synth and horns
        73 Fault Line     G minor, 116   machine-room: industrial kit, tight riff, a string ostinato
        74 Fog of War     C minor, 102   night: a soft pulse, piano bed, ringing guitar, choir
        75 Hold the Line  B minor, 92    12/8 cavalry: field drum in triplets, galloping guitars, strings, brass
Hearth  76 Beacon         D minor, 100   march: horns, anvils, bellows, timpani; lifts to F major and up a tone to end
        77 Windmill       G minor, 108   field drum and felt piano 16ths over muted guitars; a Bb major lift
Blight  78 Taproot        B minor, 100   heartbeat and clicks under an out-of-tune piano; tritone chords; heavy C part
        79 Long Night     C# minor, 104  night: clicks, drone, out-of-tune piano bed, low choir, a heartbeat
"""
import sys
import numpy as np
from tracks8 import song, C, NIGHT_P, NIGHT_T


def tx(*secs_tex):
    return list(secs_tex)


def wobble(amount):
    """The Blight's piano: every bar drifts a little out of tune, a different way each bar."""
    return lambda b: amount * (np.sin(b * 1.7) + 0.6 * np.sin(b * 0.61 + 1.0))


# ======================================================================================================== shared

def t71():
    """Shardfall: the theme. E minor, 104."""
    progs = {'A': C(('E1', 'E3 G3 B3'), ('C2', 'E3 G3 C4'), ('G1', 'D3 G3 B3'), ('D2', 'D3 F#3 A3'),
                   ('C2', 'E3 G3 C4'), ('A1', 'E3 A3 C4'), ('B1', 'D#3 F#3 B3'), ('E1', 'E3 G3 B3')),
             'B': C(('A1', 'E3 A3 C4'), ('C2', 'E3 G3 C4'), ('D2', 'D3 F#3 A3'), ('B1', 'D#3 F#3 B3')),
             'C': C(('C2', 'E3 G3 C4'), ('F1', 'F3 A3 C4'), ('E1', 'E3 G3 B3'), ('E1', 'E3 G#3 B3'))}
    mels = {'MA': [(0, 0, 6, 'B4'), (0, 6, 2, 'A4'), (0, 8, 8, 'G4'), (1, 0, 4, 'E4'), (1, 4, 4, 'G4'), (1, 8, 8, 'E4'),
                   (2, 0, 6, 'B4'), (2, 6, 2, 'C5'), (2, 8, 8, 'D5'), (3, 0, 8, 'A4'), (3, 8, 8, 'F#4'),
                   (4, 0, 6, 'E5'), (4, 6, 2, 'D5'), (4, 8, 8, 'C5'), (5, 0, 4, 'B4'), (5, 4, 4, 'C5'), (5, 8, 8, 'A4'),
                   (6, 0, 6, 'F#4'), (6, 6, 2, 'A4'), (6, 8, 8, 'D#5'), (7, 0, 16, 'E5')],
            'MB': [(0, 0, 8, 'E5'), (0, 8, 8, 'C5'), (1, 0, 8, 'G5'), (1, 8, 8, 'E5'), (2, 0, 8, 'F#5'), (2, 8, 4, 'A5'),
                   (2, 12, 4, 'F#5'), (3, 0, 16, 'D#5')],
            'MC': [(0, 0, 8, 'G5'), (0, 8, 8, 'E5'), (1, 0, 8, 'F5'), (1, 8, 8, 'A5'), (2, 0, 8, 'G5'), (2, 8, 4, 'F5'),
                   (2, 12, 4, 'E5'), (3, 0, 16, 'G#5')]}
    riffs = {'A': [[(0, 0, 0, 3), (3, 0, 1, 1), (4, 0, 0, 2), (6, 3, 0, 2), (8, 0, 0, 3), (11, 0, 1, 1), (12, 5, 0, 2),
                    (14, 3, 0, 2)],
                   [(0, 0, 0, 3), (3, 0, 1, 1), (4, 0, 0, 2), (6, 3, 0, 2), (8, 0, 0, 3), (11, 0, 1, 1), (12, 7, 0, 2),
                    (14, 1, 0, 2)]]}
    secs = [
        ('in', 8, dict(pb=True, st='sus', mel=[('MA', 'piano', 0)])),
        ('A', 8, dict(dr='half', gt='riff', st='spic', mel=[('MA', 'piano', 0)])),
        ('A2', 8, dict(dr='drive', gt='riff', st='spic', ch='ah', mel=[('MA', 'horns', -12), ('MA', 'pianos', 12)])),
        ('B', 8, dict(prog='B', dr='half', gt='hold', st='sus', br='chord', mel=[('MB', 'lead', -12)])),
        ('C', 8, dict(prog='C', dr='doomhit', gt='half', ch='ah', br='hold', mel=[('MC', 'horns', -12)])),
        ('brk', 4, dict(pb=True, st='sus', mel=[('MB', 'piano', -12)])),
        ('A3', 8, dict(tr=2, dr='drive', gt='riff', st='spic', ch='ah', mel=[('MA', 'lead', 0), ('MA', 'strings', -12)])),
        ('B2', 8, dict(prog='B', tr=2, dr='drive', gt='chug', st='both', br='chord', mel=[('MB', 'horns', -12)])),
        ('out', 4, dict(tr=2, st='sus', pb=True, mel=[('MA', 'piano', 0)])),
    ]
    song(71, 104, secs, progs, mels, dict(drive=1.7, wow=0.0007), riffs=riffs, ost=[0, 0, 12, 0, 7, 0, 12, 0, 3, 3, 15, 3, 7, 5, 3, 2])


def t72():
    """Motherlode: a breakbeat groove. A minor, 112."""
    progs = {'A': C(('A1', 'E3 A3 C4'), ('A1', 'E3 A3 C4'), ('F1', 'F3 A3 C4'), ('G1', 'D3 G3 B3')),
             'B': C(('D2', 'D3 F3 A3'), ('E1', 'E3 G#3 B3'), ('F1', 'F3 A3 C4'), ('E1', 'E3 G#3 B3')),
             'C': C(('C2', 'E3 G3 C4'), ('G1', 'D3 G3 B3'), ('A1', 'E3 A3 C4'), ('E1', 'E3 G3 B3'))}
    mels = {'MA': [(0, 0, 3, 'A4'), (0, 3, 3, 'C5'), (0, 6, 2, 'E5'), (0, 10, 6, 'D5'), (1, 0, 3, 'C5'), (1, 3, 3, 'B4'),
                   (1, 6, 10, 'A4'), (2, 0, 3, 'A4'), (2, 3, 3, 'C5'), (2, 6, 2, 'F5'), (2, 10, 6, 'E5'), (3, 0, 4, 'D5'),
                   (3, 4, 4, 'B4'), (3, 8, 8, 'G4')],
            'MB': [(0, 0, 8, 'F5'), (0, 8, 8, 'A5'), (1, 0, 16, 'G#5'), (2, 0, 8, 'A5'), (2, 8, 4, 'C6'), (2, 12, 4, 'A5'),
                   (3, 0, 16, 'B5')],
            'MC': [(0, 0, 6, 'G5'), (0, 6, 2, 'E5'), (0, 8, 8, 'C5'), (1, 0, 6, 'D5'), (1, 6, 2, 'B4'), (1, 8, 8, 'G4'),
                   (2, 0, 6, 'A4'), (2, 6, 2, 'C5'), (2, 8, 8, 'E5'), (3, 0, 16, 'B4')]}
    riffs = {'A': [[(0, 0, 0, 2), (3, 0, 1, 1), (6, 0, 0, 2), (10, 0, 0, 2), (14, 3, 1, 1)],
                   [(0, 0, 0, 2), (3, 0, 1, 1), (6, 0, 0, 2), (10, 7, 0, 2), (13, 5, 0, 3)]]}
    secs = [
        ('in', 4, dict(dr='brkbeat', bs='seq')),
        ('A', 8, dict(dr='brkbeat', bs='seq', arp=0.5, mel=[('MA', 'synth', 0)])),
        ('A2', 8, dict(dr='brkbeat', gt='riff', bs='seq', arp=0.6, mel=[('MA', 'horns', -12), ('MA', 'synth', 0)])),
        ('B', 8, dict(prog='B', dr='brkbeat', gt='mute4', bs='seq', st='sus', mel=[('MB', 'strings', -12)])),
        ('C', 8, dict(prog='C', dr='brkbeat', bs='sub', pb=True, pad=True, mel=[('MC', 'piano', 0)])),
        ('C2', 8, dict(prog='C', dr='brkbeat', gt='riff', bs='seq', arp=0.7, mel=[('MC', 'lead', 0), ('MC', 'piano', 12)])),
        ('A3', 8, dict(tr=-2, dr='brkbeat', gt='riff', bs='seq', arp=0.6, br='chord', mel=[('MA', 'lead', 0)])),
        ('B2', 8, dict(prog='B', tr=-2, dr='brkbeat', gt='half', bs='seq', st='sus', ch='ah', mel=[('MB', 'horns', -12)])),
        ('out', 4, dict(tr=-2, dr='pulse', bs='sub', pb=True, mel=[('MA', 'synth', 0)])),
    ]
    song(72, 112, secs, progs, mels, dict(drive=1.6, wow=0.0007), riffs=riffs, swing=0.012)


def t73():
    """Fault Line: machine-room. G minor, 116."""
    progs = {'A': C(('G1', 'D3 G3 Bb3'), ('G1', 'D3 G3 Bb3'), ('Eb2', 'Eb3 G3 Bb3'), ('F1', 'F3 A3 C4')),
             'B': C(('C2', 'Eb3 G3 C4'), ('D2', 'D3 F#3 A3'), ('Eb2', 'Eb3 G3 Bb3'), ('D2', 'D3 F#3 A3')),
             'C': C(('Bb1', 'D3 F3 Bb3'), ('F1', 'F3 A3 C4'), ('G1', 'D3 G3 Bb3'), ('D2', 'D3 F#3 A3'))}
    mels = {'MA': [(0, 0, 4, 'G4'), (0, 4, 4, 'Bb4'), (0, 8, 8, 'D5'), (1, 0, 4, 'C5'), (1, 4, 4, 'Bb4'), (1, 8, 8, 'A4'),
                   (2, 0, 4, 'Bb4'), (2, 4, 4, 'G4'), (2, 8, 8, 'Eb5'), (3, 0, 8, 'D5'), (3, 8, 8, 'C5')],
            'MB': [(0, 0, 8, 'G5'), (0, 8, 8, 'Eb5'), (1, 0, 8, 'F#5'), (1, 8, 8, 'A5'), (2, 0, 8, 'G5'), (2, 8, 8, 'Bb5'),
                   (3, 0, 16, 'A5')],
            'MC': [(0, 0, 4, 'D5'), (0, 4, 4, 'F5'), (0, 8, 8, 'Bb5'), (1, 0, 4, 'A5'), (1, 4, 4, 'F5'), (1, 8, 8, 'C5'),
                   (2, 0, 4, 'D5'), (2, 4, 4, 'G5'), (2, 8, 8, 'Bb5'), (3, 0, 8, 'A5'), (3, 8, 8, 'F#5')]}
    riffs = {'A': [[(0, 0, 0, 2), (2, 0, 1, 1), (3, 0, 0, 2), (6, 1, 0, 2), (8, 0, 0, 2), (10, 0, 1, 1), (11, 3, 0, 2),
                    (14, 5, 0, 2)],
                   [(0, 0, 0, 2), (2, 0, 1, 1), (3, 0, 0, 2), (6, 1, 0, 2), (8, 0, 0, 4), (12, -2, 0, 4)]]}
    secs = [
        ('in', 4, dict(dr='tick', st='spic', bs='sub')),
        ('A', 8, dict(dr='ind', gt='riff', st='spic', mel=[('MA', 'horns', 0)])),
        ('B', 8, dict(prog='B', dr='ind', gt='hold', arp=0.5, st='sus', mel=[('MB', 'lead', -12)])),
        ('A2', 8, dict(dr='indx', gt='riff16', st='spic', mel=[('MA', 'lead', 0), ('MA', 'horns', -12)])),
        ('brk', 4, dict(dr='tick', bs='sub', pb=True, arp=0.4, mel=[('MC', 'piano', -12)])),
        ('C', 8, dict(prog='C', dr='ind', gt='half', arp=0.6, ch='ah', mel=[('MC', 'piano', 0)])),
        ('C2', 8, dict(prog='C', dr='indx', gt='chug', st='both', mel=[('MC', 'lead', 0), ('MC', 'strings', -12)])),
        ('B2', 8, dict(prog='B', tr=1, dr='ind', gt='riff', rf='A', st='spic', br='chord', mel=[('MB', 'horns', -12)])),
        ('out', 4, dict(tr=1, dr='tick', st='spic', bs='sub')),
    ]
    song(73, 116, secs, progs, mels, dict(drive=1.9, wow=0.0006), riffs=riffs, ost=[0, 12, 0, 7, 0, 12, 0, 6, 0, 12, 0, 7, 3, 2, 0, -2])


def t74():
    """Fog of War: a night track. C minor, 102."""
    progs = {'A': C(('C2', 'Eb3 G3 C4'), ('Ab1', 'Eb3 Ab3 C4'), ('Bb1', 'D3 F3 Bb3'), ('G1', 'D3 G3 B3')),
             'B': C(('F1', 'F3 Ab3 C4'), ('Ab1', 'Eb3 Ab3 C4'), ('Eb2', 'Eb3 G3 Bb3'), ('G1', 'D3 G3 B3')),
             'C': C(('Ab1', 'C3 Eb3 Ab3'), ('Eb2', 'Eb3 G3 Bb3'), ('F1', 'F3 Ab3 C4'), ('G1', 'D3 F3 B3'))}
    mels = {'MA': [(0, 0, 6, 'G4'), (0, 6, 2, 'Ab4'), (0, 8, 8, 'G4'), (1, 0, 6, 'Eb5'), (1, 6, 2, 'D5'), (1, 8, 8, 'C5'),
                   (2, 0, 6, 'D5'), (2, 6, 2, 'Bb4'), (2, 8, 8, 'F4'), (3, 0, 16, 'B4'),
                   (4, 0, 6, 'G4'), (4, 6, 2, 'Ab4'), (4, 8, 8, 'C5'), (5, 0, 6, 'Eb5'), (5, 6, 2, 'F5'), (5, 8, 8, 'G5'),
                   (6, 0, 8, 'F5'), (6, 8, 8, 'D5'), (7, 0, 16, 'D5')],
            'MB': [(0, 0, 8, 'C5'), (0, 8, 8, 'Ab4'), (1, 0, 8, 'Eb5'), (1, 8, 8, 'C5'), (2, 0, 8, 'Bb4'), (2, 8, 8, 'G4'),
                   (3, 0, 16, 'B4')],
            'MC': [(0, 0, 8, 'Eb5'), (0, 8, 8, 'C5'), (1, 0, 8, 'Bb4'), (1, 8, 8, 'G5'), (2, 0, 8, 'Ab5'), (2, 8, 8, 'F5'),
                   (3, 0, 8, 'D5'), (3, 8, 8, 'B4')]}
    secs = [
        ('in', 4, dict(pb=True, pad=True)),
        ('A', 8, dict(dr='pulse', pb=True, gt='ring', mel=[('MA', 'piano', 0)])),
        ('B', 8, dict(prog='B', dr='pulse', st='sus', ch='oo', bs='sub', mel=[('MB', 'strings', -12)])),
        ('A2', 8, dict(dr='half', gt='ring', st='sus', mel=[('MA', 'lead', 0), ('MA', 'pianos', 12)])),
        ('C', 8, dict(prog='C', dr='pulse', pb=True, ch='oo', mel=[('MC', 'piano', 0)])),
        ('C2', 8, dict(prog='C', dr='half', gt='swell', st='sus', ch='ah', mel=[('MC', 'horns', -12), ('MC', 'piano', 12)])),
        ('B2', 8, dict(prog='B', dr='pulse', pb=True, st='sus', bs='sub', mel=[('MB', 'piano', 0)])),
        ('out', 4, dict(pb=True, pad=True, mel=[('MA', 'piano', 0)])),
    ]
    song(74, 102, secs, progs, mels, dict(drive=1.4, wow=0.0012, hiss_db=-57), procs=NIGHT_P, targets=NIGHT_T)


def t75():
    """Hold the Line: 12/8 cavalry. B minor, 92."""
    progs = {'A': C(('B1', 'D3 F#3 B3'), ('G1', 'D3 G3 B3'), ('A1', 'C#3 E3 A3'), ('F#1', 'C#3 F#3 A#3')),
             'B': C(('E1', 'E3 G3 B3'), ('G1', 'D3 G3 B3'), ('D2', 'D3 F#3 A3'), ('F#1', 'C#3 F#3 A#3')),
             'C': C(('C2', 'E3 G3 C4'), ('B1', 'D#3 F#3 B3'), ('E1', 'E3 G3 B3'), ('F#1', 'C#3 F#3 A#3'))}
    mels = {'MA': [(0, 0, 3, 'F#4'), (0, 3, 3, 'B4'), (0, 6, 6, 'D5'), (1, 0, 3, 'D5'), (1, 3, 3, 'C#5'), (1, 6, 6, 'B4'),
                   (2, 0, 3, 'C#5'), (2, 3, 3, 'E5'), (2, 6, 6, 'A5'), (3, 0, 6, 'A#4'), (3, 6, 6, 'C#5')],
            'MB': [(0, 0, 6, 'G5'), (0, 6, 6, 'E5'), (1, 0, 6, 'D5'), (1, 6, 6, 'B4'), (2, 0, 6, 'F#5'), (2, 6, 6, 'A5'),
                   (3, 0, 12, 'F#5')],
            'MC': [(0, 0, 6, 'E5'), (0, 6, 6, 'G5'), (1, 0, 6, 'F#5'), (1, 6, 6, 'D#5'), (2, 0, 6, 'B4'), (2, 6, 6, 'E5'),
                   (3, 0, 12, 'C#5')]}
    secs = [
        ('in', 4, dict(dr='taikoT', st='spic')),
        ('A', 8, dict(dr='milT', gt='gallop', st='spic', mel=[('MA', 'horns', 0)])),
        ('B', 8, dict(prog='B', dr='milT', gt='hold', st='sus', ch='ah', mel=[('MB', 'strings', -12)])),
        ('A2', 8, dict(dr='gallop', gt='gallop', st='spic', br='hold', mel=[('MA', 'lead', 0), ('MA', 'horns', -12)])),
        ('brk', 4, dict(st='both', pb=True, mel=[('MA', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='milT', gt='chug', ch='ah', mel=[('MC', 'horns', 0)])),
        ('C2', 8, dict(prog='C', tr=2, dr='gallop', gt='gallop', st='both', br='chord', mel=[('MC', 'lead', 0), ('MC', 'strings', -12)])),
        ('A3', 8, dict(tr=2, dr='milT', gt='gallop', st='spic', ch='ah', mel=[('MA', 'horns', 0), ('MA', 'pianos', 12)])),
        ('out', 4, dict(tr=2, dr='taikoT', st='spic')),
    ]
    song(75, 92, secs, progs, mels, dict(drive=1.7, wow=0.0007), trip=True, ost=[0, 7, 12, 0, 7, 12, 3, 7, 15, 2, 7, 14])


# ======================================================================================================== the Hearth

def t76():
    """Beacon: a Hearth march. D minor, 100; lifts to F major, ends up a tone."""
    progs = {'A': C(('D2', 'D3 F3 A3'), ('Bb1', 'D3 F3 Bb3'), ('C2', 'E3 G3 C4'), ('A1', 'C#3 E3 A3')),
             'B': C(('G1', 'D3 G3 Bb3'), ('D2', 'D3 F3 A3'), ('Bb1', 'D3 F3 Bb3'), ('A1', 'C#3 E3 A3')),
             'C': C(('F1', 'F3 A3 C4'), ('C2', 'E3 G3 C4'), ('Bb1', 'D3 F3 Bb3'), ('A1', 'C#3 E3 A3'))}
    mels = {'MA': [(0, 0, 6, 'A4'), (0, 6, 2, 'D5'), (0, 8, 8, 'F5'), (1, 0, 6, 'F5'), (1, 6, 2, 'E5'), (1, 8, 8, 'D5'),
                   (2, 0, 6, 'E5'), (2, 6, 2, 'G5'), (2, 8, 8, 'C5'), (3, 0, 16, 'C#5'),
                   (4, 0, 6, 'A4'), (4, 6, 2, 'D5'), (4, 8, 8, 'A5'), (5, 0, 6, 'F5'), (5, 6, 2, 'D5'), (5, 8, 8, 'Bb4'),
                   (6, 0, 6, 'C5'), (6, 6, 2, 'E5'), (6, 8, 8, 'G5'), (7, 0, 8, 'E5'), (7, 8, 8, 'C#5')],
            'MB': [(0, 0, 4, 'D5'), (0, 4, 4, 'Bb4'), (0, 8, 8, 'G4'), (1, 0, 4, 'A4'), (1, 4, 4, 'D5'), (1, 8, 8, 'F5'),
                   (2, 0, 4, 'F5'), (2, 4, 4, 'D5'), (2, 8, 8, 'Bb4'), (3, 0, 8, 'A4'), (3, 8, 8, 'E5')],
            'MC': [(0, 0, 8, 'C5'), (0, 8, 8, 'F5'), (1, 0, 8, 'E5'), (1, 8, 8, 'G5'), (2, 0, 8, 'F5'), (2, 8, 8, 'D5'),
                   (3, 0, 16, 'E5')]}
    riffs = {'A': [[(0, 0, 0, 3), (3, 0, 1, 1), (4, 0, 1, 1), (6, 0, 0, 2), (8, 0, 0, 3), (11, 0, 1, 1), (12, 5, 0, 2),
                    (14, 7, 0, 2)],
                   [(0, 0, 0, 3), (3, 0, 1, 1), (4, 0, 1, 1), (6, 0, 0, 2), (8, 0, 0, 3), (11, 0, 1, 1), (12, 3, 0, 4)]]}
    F = ('anvil', 'bellows')
    secs = [
        ('in', 4, dict(dr='taiko', br='hold', tex=('bellows',))),
        ('A', 8, dict(dr='march', gt='riff', st='spic', tex=F, mel=[('MA', 'horns', -12)])),
        ('B', 8, dict(prog='B', dr='march', gt='hold', pb=True, st='sus', tex=('anvil',), mel=[('MB', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='march', gt='half', ch='ah', br='chord', tex=F, mel=[('MC', 'horns', 0)])),
        ('brk', 4, dict(pb=True, st='sus', tex=('bellows',), mel=[('MB', 'piano', -12)])),
        ('A2', 8, dict(dr='march', gt='riff', st='spic', ch='ah', tex=F, mel=[('MA', 'horns', 0), ('MA', 'lead', -12)])),
        ('C2', 8, dict(prog='C', tr=2, dr='march', gt='chug', st='both', br='chord', tex=F, mel=[('MC', 'horns', 0), ('MC', 'strings', -12)])),
        ('A3', 8, dict(tr=2, dr='march', gt='riff', st='spic', ch='ah', tex=F, mel=[('MA', 'lead', 0), ('MA', 'horns', -12)])),
        ('out', 4, dict(tr=2, dr='taiko', br='hold', pb=True, tex=('bellows',))),
    ]
    song(76, 100, secs, progs, mels, dict(drive=1.7, wow=0.0007), riffs=riffs)


def t77():
    """Windmill: field drum and felt piano. G minor, 108; a Bb major lift."""
    progs = {'A': C(('G1', 'D3 G3 Bb3'), ('F1', 'F3 A3 C4'), ('Eb2', 'Eb3 G3 Bb3'), ('D2', 'D3 F#3 A3')),
             'B': C(('C2', 'Eb3 G3 C4'), ('G1', 'D3 G3 Bb3'), ('Ab1', 'Eb3 Ab3 C4'), ('D2', 'D3 F#3 A3')),
             'C': C(('Bb1', 'D3 F3 Bb3'), ('F1', 'F3 A3 C4'), ('Eb2', 'Eb3 G3 Bb3'), ('F1', 'F3 A3 C4'))}
    mels = {'MA': [(0, 0, 2, 'G4'), (0, 2, 2, 'Bb4'), (0, 4, 2, 'D5'), (0, 6, 2, 'Bb4'), (0, 8, 4, 'G5'), (0, 12, 4, 'F5'),
                   (1, 0, 2, 'F4'), (1, 2, 2, 'A4'), (1, 4, 2, 'C5'), (1, 6, 2, 'A4'), (1, 8, 4, 'F5'), (1, 12, 4, 'Eb5'),
                   (2, 0, 2, 'Eb4'), (2, 2, 2, 'G4'), (2, 4, 2, 'Bb4'), (2, 6, 2, 'G4'), (2, 8, 4, 'Eb5'), (2, 12, 4, 'D5'),
                   (3, 0, 8, 'F#4'), (3, 8, 8, 'A4')],
            'MB': [(0, 0, 8, 'G4'), (0, 8, 8, 'C5'), (1, 0, 8, 'D5'), (1, 8, 8, 'Bb4'), (2, 0, 8, 'C5'), (2, 8, 8, 'Eb5'),
                   (3, 0, 16, 'D5')],
            'MC': [(0, 0, 6, 'F5'), (0, 6, 2, 'D5'), (0, 8, 8, 'Bb4'), (1, 0, 6, 'C5'), (1, 6, 2, 'A4'), (1, 8, 8, 'F4'),
                   (2, 0, 6, 'G4'), (2, 6, 2, 'Bb4'), (2, 8, 8, 'Eb5'), (3, 0, 16, 'F5')]}
    secs = [
        ('in', 4, dict(dr='field', tex=('bellows',), mel=[('MA', 'piano', 0)])),
        ('A', 8, dict(dr='field', gt='mute4', bs='sub', tex=('anvil',), mel=[('MA', 'piano', 0)])),
        ('B', 8, dict(prog='B', dr='field', gt='hold', st='sus', mel=[('MB', 'horns', 0), ('MA', 'pianos', 0)])),
        ('A2', 8, dict(dr='field', gt='chug', st='spic', tex=('anvil', 'bellows'), mel=[('MA', 'piano', 0), ('MA', 'lead', 0)])),
        ('C', 8, dict(prog='C', dr='field', gt='half', ch='ah', br='chord', mel=[('MC', 'horns', 0)])),
        ('brk', 4, dict(pb=True, st='sus', tex=('bellows',), mel=[('MC', 'piano', 0)])),
        ('B2', 8, dict(prog='B', tr=2, dr='field', gt='chug', st='both', ch='ah', tex=('anvil',), mel=[('MB', 'horns', 0), ('MB', 'strings', -12)])),
        ('C2', 8, dict(prog='C', tr=2, dr='field', gt='half', br='chord', tex=('anvil', 'bellows'), mel=[('MC', 'lead', 0), ('MC', 'pianos', 12)])),
        ('out', 4, dict(tr=2, dr='field', gt='mute4', bs='sub', mel=[('MA', 'piano', 0)])),
    ]
    song(77, 108, secs, progs, mels, dict(drive=1.6, wow=0.0008), ost=[0, 7, 12, 7, 3, 7, 12, 7, 0, 7, 12, 7, 2, 7, 10, 7])


# ======================================================================================================== the Blight

def t78():
    """Taproot: heartbeat and clicks under an out-of-tune piano. B minor, 100; tritone chords."""
    progs = {'A': C(('B1', 'D3 F#3 B3'), ('G1', 'D3 G3 B3'), ('C2', 'E3 G3 C4'), ('F1', 'F3 B3 D4')),
             'B': C(('E1', 'E3 G3 B3'), ('F1', 'F3 A3 C4'), ('E1', 'E3 G3 B3'), ('F#1', 'C#3 F#3 A#3')),
             'C': C(('D2', 'D3 F3 A3'), ('C#2', 'E3 G3 C#4'), ('C2', 'E3 G3 C4'), ('F#1', 'C#3 F#3 A#3'))}
    mels = {'MA': [(0, 0, 4, 'B4'), (0, 4, 4, 'F#4'), (0, 8, 4, 'D5'), (0, 12, 4, 'C#5'), (1, 0, 8, 'B4'), (1, 8, 8, 'G4'),
                   (2, 0, 4, 'C5'), (2, 4, 4, 'G4'), (2, 8, 4, 'E5'), (2, 12, 4, 'D5'), (3, 0, 16, 'F5')],
            'MB': [(0, 0, 8, 'G4'), (0, 8, 8, 'B4'), (1, 0, 8, 'C5'), (1, 8, 8, 'A4'), (2, 0, 8, 'B4'), (2, 8, 8, 'E5'),
                   (3, 0, 16, 'C#5')],
            'MC': [(0, 0, 8, 'A4'), (0, 8, 8, 'F5'), (1, 0, 8, 'G5'), (1, 8, 8, 'E5'), (2, 0, 8, 'E5'), (2, 8, 8, 'C5'),
                   (3, 0, 16, 'A#4')]}
    H = ('heartbeat', 'clicks')
    secs = [
        ('in', 4, dict(pb=True, tex=H)),
        ('A', 8, dict(dr='heart', pb=True, bs='sub', tex=H, mel=[('MA', 'piano', 0)])),
        ('A2', 8, dict(dr='half', gt='half', ch='oo', tex=H, mel=[('MA', 'piano', 0), ('MA', 'strings', -12)])),
        ('B', 8, dict(prog='B', dr='half', gt='hold', st='sus', tex=('clicks',), mel=[('MB', 'choir', 0)])),
        ('brk', 4, dict(pb=True, tex=H, mel=[('MA', 'piano', 12)])),
        ('C', 8, dict(prog='C', dr='doom', gt='chug', ch='ah', br='hold', tex=('clicks',), mel=[('MC', 'lead', -12)])),
        ('A3', 8, dict(dr='half', gt='riff', rf='A', st='spic', tex=H, mel=[('MA', 'horns', -12), ('MA', 'piano', 12)])),
        ('C2', 8, dict(prog='C', dr='doom', gt='chug', st='both', ch='ah', tex=('clicks',), mel=[('MC', 'horns', 0), ('MC', 'piano', 0)])),
        ('out', 4, dict(dr='heart', pb=True, tex=H, mel=[('MA', 'piano', 0)])),
    ]
    riffs = {'A': [[(0, 0, 0, 3), (3, 0, 1, 1), (6, 6, 0, 2), (8, 0, 0, 3), (11, 0, 1, 1), (12, 5, 0, 2), (14, 6, 0, 2)],
                   [(0, 0, 0, 3), (3, 0, 1, 1), (6, 6, 0, 2), (8, 0, 0, 4), (12, 1, 0, 4)]]}
    song(78, 100, secs, progs, mels, dict(drive=1.7, wow=0.0011), riffs=riffs, drift=wobble(0.12), tex=('drone',),
         ost=[0, 0, 12, 0, 6, 0, 12, 0, 3, 3, 15, 3, 6, 5, 3, 1])


def t79():
    """Long Night: a Blight night track. C# minor, 104."""
    progs = {'A': C(('C#2', 'E3 G#3 C#4'), ('A1', 'E3 A3 C#4'), ('G1', 'D3 G3 B3'), ('G#1', 'D#3 G#3 C4')),
             'B': C(('F#1', 'F#3 A3 C#4'), ('D2', 'D3 F#3 A3'), ('A1', 'E3 A3 C#4'), ('G#1', 'D#3 G#3 C4')),
             'C': C(('A1', 'C#3 E3 A3'), ('B1', 'D#3 F#3 B3'), ('G1', 'D3 G3 B3'), ('G#1', 'D#3 G#3 C4'))}
    mels = {'MA': [(0, 0, 6, 'G#4'), (0, 6, 2, 'E4'), (0, 8, 8, 'C#5'), (1, 0, 6, 'C#5'), (1, 6, 2, 'B4'), (1, 8, 8, 'A4'),
                   (2, 0, 6, 'B4'), (2, 6, 2, 'D5'), (2, 8, 8, 'G4'), (3, 0, 16, 'G#4')],
            'MB': [(0, 0, 8, 'A4'), (0, 8, 8, 'C#5'), (1, 0, 8, 'D5'), (1, 8, 8, 'F#5'), (2, 0, 8, 'E5'), (2, 8, 8, 'C#5'),
                   (3, 0, 16, 'C5')],
            'MC': [(0, 0, 8, 'E5'), (0, 8, 8, 'C#5'), (1, 0, 8, 'D#5'), (1, 8, 8, 'F#5'), (2, 0, 8, 'D5'), (2, 8, 8, 'B4'),
                   (3, 0, 16, 'C5')]}
    H = ('heartbeat', 'clicks')
    secs = [
        ('in', 4, dict(pb=True, tex=('clicks',))),
        ('A', 8, dict(dr='tick', pb=True, tex=H, mel=[('MA', 'piano', 0)])),
        ('B', 8, dict(prog='B', dr='tick', gt='ring', ch='oo', bs='sub', tex=('clicks',), mel=[('MB', 'strings', -12)])),
        ('A2', 8, dict(dr='tick', gt='ring', st='sus', tex=H, mel=[('MA', 'piano', 0), ('MA', 'choir', -12)])),
        ('C', 8, dict(prog='C', dr='half', gt='swell', ch='oo', tex=('clicks',), mel=[('MC', 'lead', -12)])),
        ('brk', 4, dict(pb=True, tex=H, mel=[('MA', 'piano', 12)])),
        ('C2', 8, dict(prog='C', dr='half', gt='hold', st='sus', ch='ah', tex=H, mel=[('MC', 'horns', -12), ('MC', 'piano', 0)])),
        ('B2', 8, dict(prog='B', dr='tick', pb=True, st='sus', tex=('clicks',), mel=[('MB', 'piano', 0)])),
        ('out', 4, dict(pb=True, tex=H, mel=[('MA', 'piano', 0)])),
    ]
    song(79, 104, secs, progs, mels, dict(drive=1.4, wow=0.0014, hiss_db=-56), procs=NIGHT_P, targets=NIGHT_T,
         drift=wobble(0.15), tex=('drone',))


JOBS = {str(n): f for n, f in ((71, t71), (72, t72), (73, t73), (74, t74), (75, t75), (76, t76), (77, t77), (78, t78),
                               (79, t79))}

if __name__ == '__main__':
    JOBS[sys.argv[1]]()
