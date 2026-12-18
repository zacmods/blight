"""Batch 9: the Nether at pace. Usage: python3 tracks9.py <59-66>

Zac on batch 8: "These are slow ... Listen to Hell March by Frank Klepacki. If any of the music would have the most
Frank Klepacki feel, I figure it would be the Nether. The rest of the music has a pace to it. It feels like RTS game
music." Brimstone (49) and Bastion (57, now with a steady groove) stay; the other eight are redone here.

Hell March was "a rock tune to marching boots" in D Phrygian dominant at about 122 BPM, with Nine Inch Nails / KMFDM
industrial behind it. So these run at 104-132 BPM (the night ones at the low end) with:
  * guitars chugging palm-muted 16ths around the batch-6 riffs (riff16), or stop-start hits (stop);
  * one steady industrial beat per track (ind, indx; tick for the night ones), never swapped mid-track;
  * marching boots, gated snares, short metal hits, orchestra hits, wordless group shouts;
  * a sequenced synth bass in 8ths instead of held sub notes;
  * the piano still carries tunes in the breaks, horns and lead guitar over the loud parts.
The arranging engine is song() in tracks8.py; the batch-6 melodies and chords come from tracks6.py through it.
"""
import sys
from tracks8 import song, B6, C, NIGHT_P, NIGHT_T

RIFF_LAVA = [[(0, 0, 0, 3), (3, 1, 0, 2), (6, 0, 0, 2), (10, -2, 0, 2), (12, 0, 0, 2)],
             [(0, 0, 0, 3), (3, 1, 0, 2), (6, 3, 0, 2), (10, 1, 0, 2), (12, 0, 0, 2)]]


def t59():
    """Basalt at pace. A Phrygian, 120 BPM."""
    m = B6['t35']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('D2', 'F3 A3 D4'), ('C2', 'E3 G3 C4'), ('Bb1', 'F3 Bb3 D4'), ('A1', 'E3 A3 C#4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'A4'), (0, 8, 8, 'D5'), (1, 0, 8, 'C5'), (1, 8, 8, 'G4'), (2, 0, 8, 'F4'), (2, 8, 8, 'Bb4'),
                   (3, 0, 6, 'Bb4'), (3, 6, 2, 'A4'), (3, 8, 8, 'C#5')]}
    riffs = {'A': [[(0, 0, 0, 3), (4, 1, 0, 2), (8, 0, 0, 2), (10, 3, 0, 2), (14, -2, 0, 2)],
                   [(0, 0, 0, 3), (4, 1, 0, 2), (8, 3, 0, 2), (10, 1, 0, 2), (14, 0, 0, 2)]]}
    secs = [
        ('in', 4, dict(boots=True, gt='riff16')),
        ('A', 8, dict(dr='ind', gt='riff16', boots=True, mel=[('MA', 'horns', 0)])),
        ('A1', 8, dict(dr='ind', gt='riff16', metal=True, shout=True, mel=[('MA', 'lead', 0)])),
        ('B', 8, dict(prog='B', dr='ind', gt='chug16', ch='ah', hits=True, mel=[('MB', 'horns', 0)])),
        ('brk', 8, dict(prog='C', boots=True, bs='seq', pb=True, metal=True, mel=[('MC', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='indx', gt='stop', hits=True, ch='chant', mel=[('MC', 'lead', 0)])),
        ('A2', 8, dict(dr='ind', gt='riff16', boots=True, shout=True, mel=[('MA', 'lead', 12), ('MA', 'horns', 0)])),
        ('B2', 8, dict(prog='B', dr='indx', gt='chug16', ch='ah', br='chord', hits=True, mel=[('MB', 'horns', 12)])),
        ('A3', 8, dict(dr='ind', gt='riff16', metal=True, shout=True, mel=[('MA', 'horns', 0)])),
        ('out', 4, dict(boots=True, gt='riff16', noend=True)),
    ]
    song(59, 120, secs, progs, mels, dict(drive=1.9, wow=0.0006), riffs=riffs, tex=('magma',),
         procs={'seq': {'lp': 1600, 'hp': 70, 'sc': 0.25}}, targets={'seq': -22, 'bass': -20})


def t60():
    """Soul Valley at pace, for the night pool: a ticking pulse, cold strings and piano, one heavy passage.
    G Phrygian, 108 BPM."""
    m = B6['t36']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('C2', 'G3 C4 Eb4'), ('Bb1', 'F3 Bb3 D4'), ('Ab1', 'Eb3 Ab3 C4'), ('G1', 'G3 B3 D4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'Eb5'), (0, 8, 8, 'C5'), (1, 0, 8, 'D5'), (1, 8, 8, 'Bb4'), (2, 0, 8, 'C5'), (2, 8, 8, 'Eb5'),
                   (3, 0, 6, 'Ab4'), (3, 6, 2, 'G4'), (3, 8, 8, 'B4')]}
    secs = [
        ('in', 4, dict(pb=True, arp=0.25)),
        ('A', 8, dict(dr='tick', bs='seq', pb=True, mel=[('MA', 'piano', 0)])),
        ('A1', 8, dict(dr='tick', bs='seq', pb=True, arp=0.35, st='sus', mel=[('MA', 'strings', 0), ('MA', 'pianos', 12)])),
        ('B', 8, dict(prog='B', dr='tick', bs='seq', ch='oo', pb=True, mel=[('MB', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='ind', gt='chug16', ch='oo', mel=[('MC', 'lead', -12)])),
        ('B2', 8, dict(prog='B', dr='tick', bs='seq', st='sus', arp=0.45, mel=[('MB', 'piano', 12)])),
        ('A2', 8, dict(dr='tick', bs='seq', pb=True, arp=0.4, mel=[('MA', 'piano', 12), ('MA', 'strings', -12)])),
        ('out', 4, dict(pb=True, arp=0.2, mel=[('MA', 'pianos', 0)])),
    ]
    song(60, 108, secs, progs, mels, dict(drive=1.4, wow=0.0012, hiss_db=-57), procs=NIGHT_P, targets=NIGHT_T,
         fade=6.0)


def t61():
    """Wail at pace, for the night pool: ghasts over a ticking pulse; the middle turns heavy. B Phrygian, 104 BPM."""
    m = B6['t37']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('E1', 'E3 G3 B3'), ('D2', 'D3 F#3 A3'), ('C2', 'E3 G3 C4'), ('F#1', 'F#3 A#3 C#4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'B4'), (0, 8, 8, 'G4'), (1, 0, 8, 'A4'), (1, 8, 8, 'F#4'), (2, 0, 8, 'G4'), (2, 8, 8, 'E4'),
                   (3, 0, 6, 'G4'), (3, 6, 2, 'F#4'), (3, 8, 8, 'A#4')]}
    secs = [
        ('in', 4, dict(pb=True, tex=('wail',))),
        ('A', 8, dict(dr='tick', bs='seq', pb=True, tex=('wail',), mel=[('MA', 'piano', 12)])),
        ('A1', 8, dict(dr='tick', bs='seq', pb=True, st='sus', mel=[('MA', 'strings', 0), ('MA', 'pianos', 12)])),
        ('B', 8, dict(prog='B', dr='ind', gt='chug16', br='hold', ch='ah', mel=[('MB', 'lead', 0)])),
        ('C', 8, dict(prog='C', dr='tick', bs='seq', st='sus', ch='oo', tex=('wail',), mel=[('MC', 'piano', 12)])),
        ('B2', 8, dict(prog='B', dr='ind', gt='stop', ch='ah', mel=[('MB', 'lead', 12), ('MB', 'strings', 0)])),
        ('A2', 8, dict(dr='tick', bs='seq', pb=True, tex=('wail',), mel=[('MA', 'piano', 24)])),
        ('out', 4, dict(pb=True, tex=('wail',), mel=[('MA', 'pianos', 12)])),
    ]
    song(61, 104, secs, progs, mels, dict(drive=1.5, wow=0.0011, hiss_db=-57), tex=('magma',), procs=NIGHT_P,
         targets=NIGHT_T, fade=6.0)


def t62():
    """Gatecrash, redone as straight Klepacki: boots, riff, shouts. D Phrygian (Hell March's key), 132 BPM.
    The sequencer and acid are gone; the portals stay."""
    m = B6['t38']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('G1', 'G3 Bb3 D4'), ('F1', 'F3 A3 C4'), ('Eb2', 'G3 Bb3 Eb4'), ('A1', 'A3 C#4 E4'))}
    mels = {'LEAD': m['LEAD'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'D5'), (0, 8, 8, 'Bb4'), (1, 0, 8, 'C5'), (1, 8, 8, 'A4'), (2, 0, 8, 'Bb4'), (2, 8, 8, 'G4'),
                   (3, 0, 6, 'Bb4'), (3, 6, 2, 'A4'), (3, 8, 8, 'C#5')]}
    riffs = {'A': [[(0, 0, 0, 2), (3, 1, 0, 1), (6, 0, 0, 2), (9, 1, 0, 1), (11, 3, 0, 2), (14, 1, 0, 2)]]}
    secs = [
        ('in', 8, dict(boots=True, gt='riff16', tex=('portal',))),
        ('A', 8, dict(dr='ind', gt='riff16', boots=True, metal=True)),
        ('A1', 8, dict(dr='ind', gt='riff16', shout=True, mel=[('LEAD', 'lead', 0)])),
        ('B', 8, dict(prog='B', dr='indx', gt='chug16', hits=True, ch='ah', mel=[('MB', 'horns', 0)])),
        ('brk', 8, dict(boots=True, bs='seq', pb=True, metal=True, tex=('portal',), mel=[('LEAD', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='indx', gt='stop', hits=True, ch='chant', mel=[('MC', 'lead', 0)])),
        ('A2', 8, dict(dr='ind', gt='riff16', boots=True, shout=True, metal=True, mel=[('LEAD', 'lead', 12), ('LEAD', 'horns', 0)])),
        ('B2', 8, dict(prog='B', dr='indx', gt='chug16', hits=True, ch='ah', br='chord', mel=[('MB', 'horns', 12)])),
        ('A3', 8, dict(dr='ind', gt='riff16', shout=True, tex=('portal',), mel=[('LEAD', 'horns', 0)])),
        ('out', 4, dict(boots=True, gt='riff16', noend=True)),
    ]
    song(62, 132, secs, progs, mels, dict(drive=2.0, wow=0.0005), riffs=riffs)


def t63():
    """Tusk at pace: the stampede in 12/8, boots on every beat. F# Phrygian, 116 BPM (dotted beats)."""
    m = B6['t40']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('B1', 'F#3 B3 D4'), ('A1', 'E3 A3 C#4'), ('G1', 'G3 B3 D4'), ('C#2', 'G#3 C#4 F4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 6, 'D5'), (0, 6, 6, 'B4'), (1, 0, 6, 'C#5'), (1, 6, 6, 'A4'), (2, 0, 6, 'B4'), (2, 6, 6, 'G4'),
                   (3, 0, 4, 'D5'), (3, 4, 2, 'C#5'), (3, 6, 6, 'F5')]}
    ost = [0, 0, 12, 0, 3, 0, 1, 0, 0, 7, 5, 3]
    secs = [
        ('in', 4, dict(dr='taikoT', boots=True, br='hold')),
        ('A', 8, dict(dr='gallop', gt='gallop', boots=True, mel=[('MA', 'horns', 0)])),
        ('A1', 8, dict(dr='gallop', gt='gallop', shout=True, metal=True, mel=[('MA', 'lead', 0)])),
        ('B', 8, dict(prog='B', dr='gallop', gt='chug16', ch='ah', hits=True, mel=[('MB', 'horns', 0)])),
        ('brk', 8, dict(dr='taikoT', boots=True, st='spic', bs='seq', mel=[('MA', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='gallop', gt='stop', ch='chant', hits=True, mel=[('MC', 'lead', 0)])),
        ('A2', 8, dict(dr='gallop', gt='gallop', boots=True, shout=True, mel=[('MA', 'lead', 12), ('MA', 'horns', 0)])),
        ('B2', 8, dict(prog='B', dr='gallop', gt='chug16', ch='chant', br='chord', hits=True,
                       mel=[('MB', 'horns', 12), ('MB', 'strings', 0)])),
        ('out', 4, dict(dr='taikoT', boots=True)),
    ]
    song(63, 116, secs, progs, mels, dict(drive=1.9, wow=0.0006), ost=ost, trip=True)


def t64():
    """Molten at pace, layered. The calm layer keeps the pace on its own (sequencer, piano, strings); the battle
    layer adds the industrial band in sync. C# Phrygian, 124 BPM."""
    m = B6['t41']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('F#1', 'F#3 A3 C#4'), ('E1', 'E3 G#3 B3'), ('D2', 'F#3 A3 D4'), ('G#1', 'G#3 C4 D#4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'C#5'), (0, 8, 8, 'A4'), (1, 0, 8, 'B4'), (1, 8, 8, 'G#4'), (2, 0, 8, 'A4'), (2, 8, 8, 'F#4'),
                   (3, 0, 6, 'A4'), (3, 6, 2, 'G#4'), (3, 8, 8, 'C5')]}
    secs = [
        ('in', 8, dict(arp=0.35, pb=True, boots=True)),
        ('A', 16, dict(arp=0.5, pb=True, dr='ind', gt='riff16', mel=[('MA', 'piano', 0)])),
        ('B', 8, dict(prog='B', arp=0.6, pb=True, ch='ah', dr='indx', gt='chug16', hits=True,
                      mel=[('MB', 'piano', 0), ('MB', 'horns', -12)])),
        ('brk', 8, dict(prog='C', arp=0.7, st='sus', pb=True, boots=True, bs='seq', mel=[('MC', 'piano', 12)])),
        ('C', 8, dict(prog='C', arp=0.7, ch='oo', dr='ind', gt='stop', mel=[('MC', 'piano', 0), ('MC', 'lead', 0)])),
        ('A2', 16, dict(arp=0.8, pb=True, st='sus', dr='ind', gt='riff16', shout=True, metal=True,
                        mel=[('MA', 'piano', 12), ('MA', 'lead', 0)])),
        ('out', 8, dict(arp=0.4, pb=True, ch='oo', boots=True, mel=[('MB', 'piano', 0)])),
    ]
    calm = ['pbed', 'piano', 'sus', 'choir', 'arp', 'sline', 'cline']
    song(64, 124, secs, progs, mels, dict(drive=1.7, wow=0.0007), riffs={'A': [m['RIFF']]}, layered=calm)


def t65():
    """Turning at pace, for the night pool: a ticking pulse under a piano that slides out of tune; the Blight
    creeps in. A Phrygian, 112 BPM."""
    m = B6['t42']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('D2', 'A3 D4 F4'), ('C2', 'G3 C4 E4'), ('Bb1', 'Bb3 D4 F4'), ('E1', 'G#3 B3 E4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'F5'), (0, 8, 8, 'D5'), (1, 0, 8, 'E5'), (1, 8, 8, 'C5'), (2, 0, 8, 'D5'), (2, 8, 8, 'Bb4'),
                   (3, 0, 6, 'F5'), (3, 6, 2, 'E5'), (3, 8, 8, 'G#4')]}

    def drift(b):
        return -0.34 * min(1.0, max(0.0, (b - 8) / 52)) ** 1.6

    secs = [
        ('in', 4, dict(pb=True, arp=0.25)),
        ('A', 8, dict(dr='tick', bs='seq', pb=True, mel=[('MA', 'piano', 0)])),
        ('A1', 8, dict(dr='tick', bs='seq', pb=True, arp=0.35, mel=[('MA', 'piano', 12)])),
        ('B', 8, dict(prog='B', dr='tick', bs='seq', pb=True, st='sus', ch='oo', mel=[('MB', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='ind', gt='chug16', ch='oo', tex=('clicks',), mel=[('MC', 'lead', -12), ('MC', 'piano', 0)])),
        ('B2', 8, dict(prog='B', dr='tick', bs='seq', pb=True, arp=0.4, tex=('clicks',), mel=[('MB', 'strings', 0)])),
        ('A2', 8, dict(dr='tick', bs='seq', pb=True, tex=('clicks',), mel=[('MA', 'piano', 12)])),
        ('out', 6, dict(pb=True, tex=('clicks',), mel=[('MA', 'pianos', 0)])),
    ]
    song(65, 112, secs, progs, mels, dict(drive=1.4, wow=0.0015, hiss_db=-56), drift=drift, tex=('drone',),
         procs=NIGHT_P, targets=NIGHT_T, fade=6.0)


def t66():
    """Lava Sea at pace: the strider walk as a sequencer and a riff. F Phrygian, 118 BPM."""
    m = B6['t43']
    progs = {'A': m['CHA'], 'B': m['CHB'],
             'C': C(('Bb1', 'F3 Bb3 Db4'), ('Ab1', 'Eb3 Ab3 C4'), ('Gb1', 'Gb3 Bb3 Db4'), ('C2', 'G3 C4 E4'))}
    mels = {'MA': m['MA'], 'MB': m['MB'],
            'MC': [(0, 0, 8, 'F5'), (0, 8, 8, 'Db5'), (1, 0, 8, 'Eb5'), (1, 8, 8, 'C5'), (2, 0, 8, 'Db5'), (2, 8, 8, 'Bb4'),
                   (3, 0, 6, 'Db5'), (3, 6, 2, 'C5'), (3, 8, 8, 'E5')]}
    secs = [
        ('in', 4, dict(arp=0.3, boots=True, bs='seq')),
        ('A', 8, dict(arp=0.5, dr='ind', gt='chug16', mel=[('MA', 'piano', 0)])),
        ('A1', 8, dict(arp=0.6, dr='ind', gt='riff16', metal=True, mel=[('MA', 'lead', 0)])),
        ('B', 8, dict(prog='B', dr='indx', gt='chug16', ch='oo', hits=True, mel=[('MB', 'horns', 0)])),
        ('brk', 8, dict(prog='C', arp=0.9, boots=True, bs='seq', pad=True, mel=[('MC', 'piano', 0)])),
        ('C', 8, dict(prog='C', dr='ind', gt='stop', ch='ah', hits=True, mel=[('MC', 'lead', 0)])),
        ('A2', 8, dict(arp=0.7, dr='ind', gt='riff16', shout=True, mel=[('MA', 'lead', 12)])),
        ('B2', 8, dict(prog='B', dr='indx', gt='chug16', br='chord', hits=True, mel=[('MB', 'horns', 12)])),
        ('out', 4, dict(arp=0.4, boots=True, mel=[('MA', 'piano', 0)])),
    ]
    song(66, 118, secs, progs, mels, dict(drive=1.8, wow=0.0008), riffs={'A': RIFF_LAVA}, tex=('magma',))


if __name__ == '__main__':
    {str(n): f for n, f in ((59, t59), (60, t60), (61, t61), (62, t62), (63, t63), (64, t64), (65, t65),
                            (66, t66))}[sys.argv[1]]()
