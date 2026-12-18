"""Builds the whole score as a listening album: numbered, tagged MP3s plus a track list, zipped.
Usage (after every track is rendered, as render_all.sh does):  python3 album.py [label]
Writes out/album/<folder>/ and out/<folder>.zip. Loudness matches the game (package_pack.py): tracks at -16 LUFS,
cues at -18, and the parts of a layered track at the gain of its full mix.
"""
import os
import re
import shutil
import subprocess
import sys
import zipfile

LABEL = sys.argv[1] if len(sys.argv) > 1 else 'Dec 2026 preview'
ALBUM = f'Light vs Blight - Score ({LABEL})'
FOLDER = 'Light vs Blight Score ' + re.sub(r'[^A-Za-z0-9 ._-]', '', LABEL)
TRACK_LUFS, CUE_LUFS = -16.0, -18.0

# title, render, wav the gain is measured on (None: itself), faction, pool, BPM, what it is
MAIN = [
    ('Match start', 'trkstart', None, 'Shared', 'Stinger', '', 'Opens every match'),
    ('Briefing', 'trkR5', None, 'Shared', 'Opening and day', 84, 'Trip-hop: lazy beat, electric piano, clean guitar, tape warmth'),
    ('Dead Reckoning', 'trk16', None, 'Shared', 'Opening and day', 80, 'Dark trip-hop: chopped piano loop, clean guitar'),
    ('Ironworks', 'trkR2', None, 'Shared', 'Day', 110, 'Industrial march: chugging guitar, synth stabs, brass lead, felt piano'),
    ('Copper Groove', 'trkR3', None, 'Shared', 'Day', 96, 'Funk breakbeat: wah guitar, bass, electric piano'),
    ('Supply Line', 'trkR6', None, 'Shared', 'Day', 88, 'Boom-bap: chopped felt piano, vinyl'),
    ('Breach', 'trkR7', None, 'Shared', 'Day', 132, 'Big beat: hard breaks, growling bass, rock guitar, brass lead'),
    ('Dust Roads', 'trkR8', None, 'Shared', 'Day', 100, 'Desert groove: hand drums, plucked lute, drone, guitar swells'),
    ('Last Stand', 'trkR9', None, 'Shared', 'Day', 76, 'Cinematic: timpani, synth brass, march snare, piano'),
    ('Iron Rain', 'trk32', None, 'Shared', 'Day', 128, 'Big-beat industrial: breaks, growl bass, guitar riff, brass, lead guitar'),
    ('Cold Front', 'trk33', None, 'Shared', 'Day', 92, 'Dark funk: swung break, bass, wah guitar, electric piano, brass stabs'),
    ('Night Watch', 'trkR4', None, 'Shared', 'Night', 80, 'Tension: ticking, pulsing sub, metal scrapes, guitar swells'),
    ('Sentry', 'trk28', None, 'Shared', 'Night', 76, 'Clock, low pulse, distant guitar; a slow beat joins later'),
    ('Ashfall', 'trk29', None, 'Shared', 'Night', 82, 'Dark trip-hop: electric piano, choir, guitar swell, low brass'),
    ('Foundry', 'trk13', None, 'Hearth', 'Day', 100, 'Heavy industrial: half-time riff, anvils, bellows, brass'),
    ('Lantern Line', 'trk14', None, 'Hearth', 'Day', 92, 'A march in D minor, heavier, no bells'),
    ('Watchfire', 'trk19', None, 'Hearth', 'Day', 100, 'Minor-key rock: clean picking, distorted chorus, singing lead guitar'),
    ('Plowshare', 'trk20', None, 'Hearth', 'Day', 90, 'Boom-bap: anvil in the snare, chopped brass, electric piano'),
    ('Gatehouse', 'trk21', None, 'Hearth', 'Day', 72, 'Slow war march: deep drums, timpani, choir, brass, guitar'),
    ('Kiln', 'trk30', None, 'Hearth', 'Day, layered', 100, 'Full mix of the calm piece and its battle layer'),
    ('Lamplight', 'trk25', None, 'Hearth', 'Night', 74, 'Fingerpicked guitar, felt piano, brushes, soft choir'),
    ('Embers', 'trk26', None, 'Hearth', 'Night', 70, 'Felt piano, low brass, brushes, fireplace, soft choir'),
    ('Sculkwake', 'trkR1', None, 'Blight', 'Day, layered', 96, 'Full mix of the calm piece and its drive layers'),
    ('Hollow Heart', 'trk17', None, 'Blight', 'Day', 116, 'Calm into big beat: growling riff, tritone stabs'),
    ('Rot Engine', 'trk22', None, 'Blight', 'Day', 112, 'Industrial machine loop: growling 16th bass, tritone stabs'),
    ('Creeping', 'trk23', None, 'Blight', 'Day', 78, 'Dark trip-hop: out-of-tune piano, sculk-click hats, growling sub'),
    ('Mycelium', 'trk31', None, 'Blight', 'Day, layered', 104, 'Full mix of the calm piece and its battle layer'),
    ('Deep Dark', 'trk24', None, 'Blight', 'Night', 68, 'Heartbeat, low choir, scrapes; swells into a heavy half-time section'),
    ('Hollow Moon', 'trk27', None, 'Blight', 'Night', 64, 'Drone, out-of-tune piano, ticking pluck, heartbeat'),
    ('Weight', 'trk44', None, 'Nether', 'Day', 64, 'Doom: two slow riffs, a breakdown, a lead guitar answering the piano'),
    ('Pyre', 'trk45', None, 'Nether', 'Day', 72, 'Doom and orchestra: string ostinato, timpani, chanting choir, horns'),
    ('Signal', 'trk46', None, 'Nether', 'Day', 100, 'Alien sequencer, chords a major third apart, heavy guitars'),
    ('Rite', 'trk47', None, 'Nether', 'Day', 124, 'Ritual techno that turns into a guitar drop'),
    ('Brimstone', 'trk49', None, 'Nether', 'Day', 100, 'Orchestral doom march; up a tone for the last third'),
    ('Bastion', 'trk57', None, 'Nether', 'Day', 90, 'Swung heavy groove with brass'),
    ('Molten', 'trk55', None, 'Nether', 'Day, layered', 96, 'Full mix of the calm piece and its battle layer'),
    ('Tusk', 'trk67', None, 'Nether', 'Day', 104, 'Militant orchestral in 12/8: field drum, strings, horns, guitars'),
    ('Lava Sea', 'trk68', None, 'Nether', 'Day', 100, 'Tiberian Sun-style breakbeat, sequencer, dark pads, piano'),
    ('Warpath', 'trk69', None, 'Nether', 'Day', 108, 'Tiberian Dawn-style industrial electronics, stop-start guitars, horns'),
    ('Banner', 'trk70', None, 'Nether', 'Day', 100, 'A piano tune over a military field-drum cadence'),
    ('Low Fire', 'trk48', None, 'Nether', 'Night', 58, 'Slow, far-off doom: drone, ringing guitar chords, piano'),
    ('Soul Valley', 'trk60', None, 'Nether', 'Night', 108, 'Ticking pulse, cold strings and piano, one heavy passage'),
    ('Wail', 'trk61', None, 'Nether', 'Night', 104, 'Far-off ghasts over a ticking pulse; the middle turns heavy'),
    ('Turning', 'trk65', None, 'Nether', 'Night', 112, 'The piano slowly drifts out of tune; the Blight creeps in'),
    ('Countdown', 'trk18', None, 'Shared', 'Superweapon', 120, 'Exactly 4:00, once per match; the final hit lands as the weapon is ready'),
    ('Victory', 'trkvic', None, 'Shared', 'Stinger', '', 'A won match'),
    ('Defeat', 'trkdef', None, 'Shared', 'Stinger', '', 'A lost match'),
    ('Match start - Nether', 'trkstart_nether', None, 'Nether', 'Stinger', '', 'Opens the match when you play the Nether'),
    ('Victory - Nether', 'trkvic_nether', None, 'Nether', 'Stinger', '', 'A won match as the Nether'),
    ('Defeat - Nether', 'trkdef_nether', None, 'Nether', 'Stinger', '', 'A lost match as the Nether'),
    ('Nightfall', 'trkcue_nightfall', None, 'Shared', 'Cue', '', 'Night falls'),
    ('Daybreak', 'trkcue_daybreak', None, 'Shared', 'Cue', '', 'Day breaks'),
    ('Superweapon ready', 'trkcue_superweapon_ready', None, 'Shared', 'Cue', '', 'Your superweapon is charged'),
    ('Enemy superweapon', 'trkcue_enemy_superweapon', None, 'Shared', 'Cue', '', "The enemy's superweapon is charging or ready"),
    ('Under attack', 'trkcue_under_attack', None, 'Shared', 'Cue', '', 'Your base is under attack'),
    ('Wither ready', 'trkcue_wither_ready', None, 'Nether', 'Cue', '', 'Your Wither is charged'),
    ('Enemy Wither', 'trkcue_enemy_wither', None, 'Nether', 'Cue', '', "The enemy's Wither is charging or ready"),
    ('Rainstorm', 'trkcue_rainstorm', None, 'Nether', 'Cue', '', 'A Rainstorm is called on you as the Nether'),
]
EXTRAS = [
    ('Sculkwake - calm layer', 'trkR1_calm', 'trkR1', 'Blight', 'Layer', 96, 'What plays before fighting starts'),
    ('Kiln - calm layer', 'trk30_calm', 'trk30', 'Hearth', 'Layer', 100, 'What plays before fighting starts'),
    ('Mycelium - calm layer', 'trk31_calm', 'trk31', 'Blight', 'Layer', 104, 'What plays before fighting starts'),
    ('Molten - calm layer', 'trk55_calm', 'trk55', 'Nether', 'Layer', 96, 'What plays before fighting starts'),
    ('Basalt', 'trk50', None, 'Nether', 'Undecided', 76, 'Slow doom groove (batch 8 version), not in the game yet'),
]


def lufs(path):
    r = subprocess.run(['ffmpeg', '-hide_banner', '-nostats', '-i', path, '-af', 'ebur128=framelog=quiet', '-f', 'null', '-'],
                       capture_output=True, text=True).stderr
    return float(re.findall(r'^\s+I:\s+(-?[\d.]+) LUFS', r, re.M)[-1])


def length(path):
    d = float(subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', path],
                             capture_output=True, text=True).stdout)
    return f'{int(d // 60)}:{int(round(d % 60)):02d}' if round(d % 60) < 60 else f'{int(d // 60) + 1}:00'


def build(items, album, sub, gains):
    os.makedirs(sub, exist_ok=True)
    lines = []
    for n, (title, wav, ref, faction, pool, bpm, what) in enumerate(items, 1):
        ref = ref or wav
        target = CUE_LUFS if pool == 'Cue' else TRACK_LUFS
        if ref not in gains:
            gains[ref] = target - lufs(f'out/{ref}.wav')
        name = f'{n:02d} {title}.mp3'
        comment = f'{faction} - {pool}' + (f' - {bpm} BPM' if bpm else '') + f' - {what}'
        subprocess.run(['ffmpeg', '-hide_banner', '-loglevel', 'error', '-y', '-i', f'out/{wav}.wav',
                        '-af', f'volume={gains[ref]:.2f}dB,alimiter=limit=0.89:level=false',
                        '-c:a', 'libmp3lame', '-q:a', '2', '-id3v2_version', '3',
                        '-metadata', f'title={title}', '-metadata', 'artist=Light vs Blight',
                        '-metadata', 'album_artist=Light vs Blight', '-metadata', f'album={album}',
                        '-metadata', f'track={n}/{len(items)}', '-metadata', 'genre=Soundtrack',
                        '-metadata', 'date=2026', '-metadata', f'comment={comment}',
                        f'{sub}/{name}'], check=True)
        lines.append(f'{n:2d}  {title:24s} {length(sub + "/" + name):>5s}  {faction:7s} {pool:16s} '
                     f'{str(bpm) + " BPM" if bpm else "":8s} {what}')
        print(name)
    return lines


def main():
    root = f'out/album/{FOLDER}'
    if os.path.exists(root):
        shutil.rmtree(root)
    gains = {}
    main_lines = build(MAIN, ALBUM, root, gains)
    extra_lines = build(EXTRAS, ALBUM + ' - Extras', f'{root}/Extras', gains)
    with open(f'{root}/Track list.txt', 'w') as f:
        f.write(f'{ALBUM}\n\nPools: Opening = can open a match; Day / Night = shuffled by time of day; layered tracks\n'
                'are heard here as the full mix (in the game the battle layer fades in when fighting starts);\n'
                'Superweapon = Countdown, once per match; Stingers and Cues play over the music.\n'
                'The Nether ignores day and night, so it has tracks in both pools.\n\n')
        f.write('\n'.join(main_lines))
        f.write('\n\nExtras (in the Extras folder)\n\n')
        f.write('\n'.join(extra_lines) + '\n')
    zpath = f'out/{FOLDER}.zip'
    with zipfile.ZipFile(zpath, 'w', zipfile.ZIP_STORED) as z:
        for d, _, files in os.walk(root):
            for fn in sorted(files):
                p = os.path.join(d, fn)
                z.write(p, os.path.relpath(p, 'out/album'))
    print(zpath, f'{os.path.getsize(zpath) / 1e6:.0f} MB')


if __name__ == '__main__':
    main()
