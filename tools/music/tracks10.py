"""Batch 10: one more pass at the Nether. Usage: python3 tracks10.py <67-70>

Zac on batch 9: Hell March was only there to illustrate the contrast. "The Command & Conquer soundtracks in general
would be the reference for the Nether music ... most of the other tracks are balanced with a C418 feel and/or a dark,
alien feel. I figure that this would be more of the same, but bring the heavier, slightly more militant feel. The
Nether group is a strong faction." And: "a lot of these tracks feel like they went through a Hell March filter. That
makes the whole list sound the same."

So each track here takes a different corner of C&C, keeps the piano and the dark pads of the rest of the score, and
gets its weight from the guitars and the military drums. No boots, no shouts, no 16th chugging, no metal hit (Zac
hears it as a cowbell); tempos 100-108, between batch 8's crawl and batch 9's rush.

67 Tusk       militant orchestral in 12/8 (Generals / C&C3): field drum, string ostinato, horns; guitars arrive later
68 Lava Sea   Tiberian Sun: a syncopated breakbeat, sequencer and dark pads, piano tune; guitars in the heavy parts
69 Warpath    new. Tiberian Dawn industrial electronics: a breakbeat, sequenced bass, stop-start guitar hits, horns
70 Banner     new. C418 meets C&C: a piano tune over a military field-drum cadence, strings, guitars underneath
"""
import sys
from tracks8 import song, B6, C


def t67():
    """Tusk as militant orchestral music in 12/8. F# Phrygian, 104 BPM (dotted beats)."""
    m = B6['t40']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('B1', 'F#3 B3 D4'), ('A1', 'E3 A3 C#4'), ('G1', 'G3 B3 D4'), ('C#2', 'G#3 C#4 F4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 6, 'D5'), (0, 6, 6, 'B4'), (1, 0, 6, 'C#5'), (1, 6, 6, 'A4'), (2, 0, 6, 'B4'), (2, 6, 6, 'G4'),
                   (3, 0, 4, 'D5'), (3, 4, 2, 'C#5'), (3, 6, 6, 'F5')]}
    ost = [0, 0, 12, 0, 3, 0, 1, 0, 0, 7, 5, 3]
    secs = [
        ('in', 4, dict(dr='milT', st='spic', br='hold')),
        ('A', 8, dict(dr='milT', st='spic', bs='sub', mel=[('MA', 'horns', 0)])),
        ('A1', 8, dict(dr='milT', gt='gallop', st='sus', mel=[('MA', 'lead', 0), ('MA', 'strings', -12)])),
        ('B', 8, dict(prog='B', dr='milT', gt='hold', ch='ah', st='sus', mel=[('MB', 'horns', 0)])),
        ('brk', 8, dict(dr='taikoT', st='spic', pb=True, mel=[('MA', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='milT', gt='half', ch='chant', br='hold', mel=[('MC', 'horns', 0), ('MC', 'strings', 12)])),
        ('A2', 8, dict(dr='milT', gt='gallop', st='spic', mel=[('MA', 'lead', 12), ('MA', 'horns', 0)])),
        ('B2', 8, dict(prog='B', dr='milT', gt='chug', ch='chant', br='chord', mel=[('MB', 'horns', 12), ('MB', 'strings', 0)])),
        ('out', 4, dict(dr='taikoT', pb=True, mel=[('MA', 'piano', 0)])),
    ]
    song(67, 104, secs, progs, mels, dict(drive=1.7, wow=0.0007), ost=ost, trip=True)


def t68():
    """Lava Sea, Tiberian Sun style. F Phrygian, 100 BPM."""
    m = B6['t43']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('Bb1', 'F3 Bb3 Db4'), ('Ab1', 'Eb3 Ab3 C4'), ('Gb1', 'Gb3 Bb3 Db4'), ('C2', 'G3 C4 E4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'F5'), (0, 8, 8, 'Db5'), (1, 0, 8, 'Eb5'), (1, 8, 8, 'C5'), (2, 0, 8, 'Db5'), (2, 8, 8, 'Bb4'),
                   (3, 0, 6, 'Db5'), (3, 6, 2, 'C5'), (3, 8, 8, 'E5')]}
    secs = [
        ('in', 4, dict(arp=0.3, pad=True, bs='sub')),
        ('A', 8, dict(dr='brkbeat', arp=0.45, pad=True, bs='sub', mel=[('MA', 'piano', 0)])),
        ('A1', 8, dict(dr='brkbeat', arp=0.55, st='sus', bs='seq', mel=[('MA', 'synth', 0), ('MA', 'pianos', -12)])),
        ('B', 8, dict(prog='B', dr='brkbeat', gt='hold', ch='oo', mel=[('MB', 'horns', 0)])),
        ('brk', 4, dict(prog='C', dr='tick', arp=0.8, pad=True, pb=True, mel=[('MC', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='brkbeat', gt='chug', ch='ah', arp=0.6, mel=[('MC', 'lead', 0)])),
        ('A2', 8, dict(dr='brkbeat', arp=0.7, st='sus', bs='seq', mel=[('MA', 'piano', 12), ('MA', 'lead', 0)])),
        ('B2', 8, dict(prog='B', dr='brkbeat', gt='chug', ch='oo', br='chord', mel=[('MB', 'horns', 12)])),
        ('out', 4, dict(arp=0.4, pad=True, mel=[('MA', 'piano', 0)])),
    ]
    song(68, 100, secs, progs, mels, dict(drive=1.6, wow=0.0010), swing=0.02, tex=('magma',))


def t69():
    """Warpath (new). G minor with a Phrygian-dominant D, 108 BPM: Tiberian Dawn-style industrial electronics."""
    progs = {'A': C(('G1', 'Bb3 D4 G4'), ('G1', 'Bb3 D4 G4'), ('Eb2', 'Bb3 Eb4 G4'), ('D2', 'A3 D4 F#4')),
             'B': C(('C2', 'G3 C4 Eb4'), ('Ab1', 'Ab3 C4 Eb4'), ('Bb1', 'Bb3 D4 F4'), ('D2', 'A3 D4 F#4')),
             'C': C(('Eb2', 'Bb3 Eb4 G4'), ('F1', 'A3 C4 F4'), ('G1', 'Bb3 D4 G4'), ('G1', 'Bb3 D4 G4'))}
    mels = {
        'MA': [(0, 0, 4, 'D5'), (0, 4, 4, 'G5'), (0, 8, 4, 'F5'), (0, 12, 4, 'D5'), (1, 0, 8, 'Eb5'), (1, 8, 8, 'D5'),
               (2, 0, 4, 'C5'), (2, 4, 4, 'Bb4'), (2, 8, 8, 'G4'), (3, 0, 6, 'A4'), (3, 6, 2, 'C5'), (3, 8, 8, 'F#4')],
        'MB': [(0, 0, 8, 'G5'), (0, 8, 8, 'Eb5'), (1, 0, 8, 'C5'), (1, 8, 8, 'Eb5'), (2, 0, 8, 'D5'), (2, 8, 8, 'F5'),
               (3, 0, 6, 'Eb5'), (3, 6, 2, 'D5'), (3, 8, 8, 'F#5')],
        'MC': [(0, 0, 12, 'Bb4'), (0, 12, 4, 'G4'), (1, 0, 12, 'C5'), (1, 12, 4, 'A4'), (2, 0, 8, 'D5'), (2, 8, 8, 'Bb4'),
               (3, 0, 16, 'G4')],
    }
    secs = [
        ('in', 8, dict(arp=0.3, bs='seq', pad=True)),
        ('A', 8, dict(dr='drive', gt='stop', arp=0.4, mel=[('MA', 'horns', 0)])),
        ('A1', 8, dict(dr='drive', gt='stop', hits=True, mel=[('MA', 'lead', 0)])),
        ('B', 8, dict(prog='B', dr='drive', gt='hold', ch='ah', br='chord', mel=[('MB', 'horns', 0)])),
        ('brk', 8, dict(prog='C', dr='field', arp=0.6, pb=True, st='sus', mel=[('MC', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='drive', gt='chug', ch='chant', hits=True, mel=[('MC', 'lead', 0)])),
        ('A2', 8, dict(dr='drive', gt='stop', arp=0.7, st='spic', mel=[('MA', 'lead', 12), ('MA', 'horns', 0)])),
        ('B2', 8, dict(prog='B', dr='drive', gt='chug', ch='ah', br='chord', mel=[('MB', 'horns', 12), ('MB', 'strings', 0)])),
        ('out', 4, dict(arp=0.3, pb=True, mel=[('MA', 'piano', 0)])),
    ]
    song(69, 108, secs, progs, mels, dict(drive=1.8, wow=0.0007))


def t70():
    """Banner (new). D# minor, 100 BPM: a piano tune over a military field-drum cadence."""
    progs = {'A': C(('D#2', 'F#3 A#3 D#4'), ('B1', 'F#3 B3 D#4'), ('F#1', 'F#3 A#3 C#4'), ('A#1', 'F3 A#3 D4')),
             'B': C(('G#1', 'G#3 B3 D#4'), ('D#2', 'F#3 A#3 D#4'), ('B1', 'F#3 B3 D#4'), ('A#1', 'F3 A#3 D4')),
             'C': C(('F#1', 'F#3 A#3 C#4'), ('C#2', 'F3 G#3 C#4'), ('D#2', 'F#3 A#3 D#4'), ('A#1', 'F3 A#3 D4'))}
    mels = {
        'MA': [(0, 0, 8, 'A#4'), (0, 8, 4, 'F#4'), (0, 12, 4, 'A#4'), (1, 0, 8, 'D#5'), (1, 8, 8, 'F#5'),
               (2, 0, 8, 'C#5'), (2, 8, 4, 'A#4'), (2, 12, 4, 'F#4'), (3, 0, 6, 'F5'), (3, 6, 2, 'D5'), (3, 8, 8, 'A#4')],
        'MB': [(0, 0, 8, 'B4'), (0, 8, 8, 'D#5'), (1, 0, 8, 'F#5'), (1, 8, 8, 'D#5'), (2, 0, 8, 'F#5'), (2, 8, 8, 'B4'),
               (3, 0, 6, 'B4'), (3, 6, 2, 'A#4'), (3, 8, 8, 'D5')],
        'MC': [(0, 0, 8, 'C#5'), (0, 8, 8, 'A#4'), (1, 0, 8, 'G#4'), (1, 8, 8, 'F5'), (2, 0, 8, 'F#5'), (2, 8, 8, 'D#5'),
               (3, 0, 16, 'D5')],
    }
    secs = [
        ('in', 4, dict(pb=True, mel=[('MA', 'piano', 0)])),
        ('A', 8, dict(dr='field', pb=True, bs='sub', mel=[('MA', 'piano', 0)])),
        ('A1', 8, dict(dr='field', pb=True, st='sus', br='hold', mel=[('MA', 'strings', 0), ('MA', 'pianos', 12)])),
        ('B', 8, dict(prog='B', dr='field', gt='hold', ch='ah', br='chord', mel=[('MB', 'horns', 0)])),
        ('C', 8, dict(prog='C', dr='field', gt='chug', st='spic', ch='oo', mel=[('MC', 'lead', 0)])),
        ('brk', 4, dict(dr='tick', pb=True, mel=[('MA', 'piano', 12)])),
        ('A2', 8, dict(dr='field', gt='chug', st='sus', mel=[('MA', 'horns', 0), ('MA', 'piano', 12)])),
        ('B2', 8, dict(prog='B', dr='field', gt='chug', ch='chant', br='chord', mel=[('MB', 'horns', 12), ('MB', 'strings', 0)])),
        ('out', 4, dict(pb=True, mel=[('MA', 'piano', 0)])),
    ]
    song(70, 100, secs, progs, mels, dict(drive=1.6, wow=0.0009))


if __name__ == '__main__':
    {str(n): f for n, f in ((67, t67), (68, t68), (69, t69), (70, t70))}[sys.argv[1]]()
