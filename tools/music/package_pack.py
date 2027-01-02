"""Builds the optional music download: light-vs-blight-music-<version>.jar (a client-only Fabric mod holding the
soundtrack as streamed .ogg files plus the sounds.json that defines the lightvsblight:music.* events).

Render the tracks first (tracks3.py, tracks4.py, remaster.py; Sculkwake R1 writes its calm and battle stems), then:
    python3 package_pack.py 1.0.0
Every track is set to the same loudness (TARGET_LUFS) with one linear gain; parts that play together (Sculkwake's
calm and battle layers, Countdown's shorter versions) share the gain of their full mix.
"""
import json
import os
import re
import subprocess
import sys
import zipfile

VERSION = sys.argv[1] if len(sys.argv) > 1 else '1.0.0'
TARGET_LUFS = -16.0
QUALITY = '4'

# event id -> (source wav, wav the gain is measured on)
TRACKS = {
    'sculkwake': ('trkR1_calm', 'trkR1'), 'sculkwake_battle': ('trkR1_drive', 'trkR1'),
    'ironworks': ('trkR2', None), 'copper_groove': ('trkR3', None), 'night_watch': ('trkR4', None),
    'briefing': ('trkR5', None), 'supply_line': ('trkR6', None), 'breach': ('trkR7', None),
    'dust_roads': ('trkR8', None), 'last_stand': ('trkR9', None),
    'foundry': ('trk13', None), 'lantern_line': ('trk14', None), 'dead_reckoning': ('trk16', None),
    'hollow_heart': ('trk17', None),
    'watchfire': ('trk19', None), 'plowshare': ('trk20', None), 'gatehouse': ('trk21', None),
    'rot_engine': ('trk22', None), 'creeping': ('trk23', None), 'deep_dark': ('trk24', None), 'lamplight': ('trk25', None),
    'stinger_start': ('trkstart', None), 'stinger_victory': ('trkvic', None), 'stinger_defeat': ('trkdef', None),
    'stinger_start_nether': ('trkstart_nether', None), 'stinger_victory_nether': ('trkvic_nether', None),
    'stinger_defeat_nether': ('trkdef_nether', None),
    'stinger_start_hearth': ('trkstart_hearth', None), 'stinger_victory_hearth': ('trkvic_hearth', None),
    'stinger_defeat_hearth': ('trkdef_hearth', None),
    'stinger_start_blight': ('trkstart_blight', None), 'stinger_victory_blight': ('trkvic_blight', None),
    'stinger_defeat_blight': ('trkdef_blight', None),
    # batch 5
    'embers': ('trk26', None), 'hollow_moon': ('trk27', None), 'sentry': ('trk28', None), 'ashfall': ('trk29', None),
    'kiln': ('trk30_calm', 'trk30'), 'kiln_battle': ('trk30_battle', 'trk30'),
    'mycelium': ('trk31_calm', 'trk31'), 'mycelium_battle': ('trk31_battle', 'trk31'),
    'iron_rain': ('trk32', None), 'cold_front': ('trk33', None),
    # batch 7: the Nether
    'weight': ('trk44', None), 'pyre': ('trk45', None), 'signal': ('trk46', None), 'rite': ('trk47', None),
    'low_fire': ('trk48', None),
    # batch 8 keepers
    'brimstone': ('trk49', None), 'basalt': ('trk50', None), 'bastion': ('trk57', None),
    'molten': ('trk55_calm', 'trk55'), 'molten_battle': ('trk55_battle', 'trk55'),
    # batch 9 keepers (night)
    'soul_valley': ('trk60', None), 'wail': ('trk61', None), 'turning': ('trk65', None),
    # batch 10 keepers
    'tusk': ('trk67', None), 'lava_sea': ('trk68', None), 'warpath': ('trk69', None), 'banner': ('trk70', None),
    'shardfall': ('trk71', None), 'fault_line': ('trk73', None), 'fog_of_war': ('trk74', None),
    'hold_the_line': ('trk75', None), 'beacon': ('trk76', None), 'windmill': ('trk77', None), 'taproot': ('trk78', None),
    'shrieker': ('trk81', None), 'attrition': ('trk82', None),
}
# cues play on top of the (ducked) music, so they sit a little lower
CUES = {'cue_nightfall': 'trkcue_nightfall', 'cue_daybreak': 'trkcue_daybreak',
        'cue_superweapon_ready': 'trkcue_superweapon_ready', 'cue_enemy_superweapon': 'trkcue_enemy_superweapon',
        'cue_under_attack': 'trkcue_under_attack',
        'cue_wither_ready': 'trkcue_wither_ready', 'cue_enemy_wither': 'trkcue_enemy_wither',
        'cue_rainstorm': 'trkcue_rainstorm',
        'cue_lance_ready': 'trkcue_lance_ready', 'cue_enemy_lance': 'trkcue_enemy_lance', 'cue_power_hearth': 'trkcue_power_hearth',
        'cue_eclipse_ready': 'trkcue_eclipse_ready', 'cue_enemy_eclipse': 'trkcue_enemy_eclipse',
        'cue_power_blight': 'trkcue_power_blight'}
CUE_LUFS = -18.0
# Countdown: the full 4:00 plus tails that start 1, 2 and 3 minutes in (for a charge already under way)
COUNTDOWN = {'countdown_240': 0, 'countdown_180': 60, 'countdown_120': 120, 'countdown_60': 180}


def lufs(path):
    r = subprocess.run(['ffmpeg', '-hide_banner', '-nostats', '-i', path, '-af', 'ebur128=framelog=quiet', '-f', 'null', '-'],
                       capture_output=True, text=True)
    m = re.findall(r'^\s+I:\s+(-?[\d.]+) LUFS', r.stderr, re.M)
    return float(m[-1])


def encode(src, dst, gain_db, start=0.0):
    af = f'volume={gain_db:.2f}dB,alimiter=limit=0.89:level=false'
    cmd = ['ffmpeg', '-hide_banner', '-loglevel', 'error', '-y']
    if start > 0:
        cmd += ['-ss', str(start)]          # a tail of the piece: short fade-in so it doesn't start mid-note
        af = 'afade=t=in:st=0:d=1.5,' + af
    cmd += ['-i', src, '-af', af, '-c:a', 'libvorbis', '-q:a', QUALITY, dst]
    subprocess.run(cmd, check=True)


def main():
    stage = 'out/pack'
    os.makedirs(f'{stage}/assets/lightvsblight/sounds/music', exist_ok=True)
    sounds = {}
    gains = {}
    for event, (src, ref) in TRACKS.items():
        ref = ref or src
        if ref not in gains:
            gains[ref] = TARGET_LUFS - lufs(f'out/{ref}.wav')
        encode(f'out/{src}.wav', f'{stage}/assets/lightvsblight/sounds/music/{event}.ogg', gains[ref])
        sounds[f'music.{event}'] = {'sounds': [{'name': f'lightvsblight:music/{event}', 'stream': True}]}
        print(f'{event:18s} {gains[ref]:+.1f} dB')
    for event, src in CUES.items():
        gc = CUE_LUFS - lufs(f'out/{src}.wav')
        encode(f'out/{src}.wav', f'{stage}/assets/lightvsblight/sounds/music/{event}.ogg', gc)
        sounds[f'music.{event}'] = {'sounds': [{'name': f'lightvsblight:music/{event}', 'stream': False}]}
        print(f'{event:18s} {gc:+.1f} dB')
    g = TARGET_LUFS - lufs('out/trk18.wav')
    for event, start in COUNTDOWN.items():
        encode('out/trk18.wav', f'{stage}/assets/lightvsblight/sounds/music/{event}.ogg', g, start)
        sounds[f'music.{event}'] = {'sounds': [{'name': f'lightvsblight:music/{event}', 'stream': True}]}
        print(f'{event:18s} {g:+.1f} dB (from {start} s)')
    with open(f'{stage}/assets/lightvsblight/sounds.json', 'w') as f:
        json.dump(sounds, f, indent=1)
    mod = {
        'schemaVersion': 1, 'id': 'lightvsblight_music', 'version': VERSION, 'name': 'Shardfall Music',
        'description': 'The soundtrack for Shardfall. Optional: the mod works without it; pick the music in the '
                       'commander view\'s options (O).',
        'authors': ['ZacMods'], 'license': 'All-Rights-Reserved', 'environment': 'client',
        'depends': {'lightvsblight': '*'},
    }
    with open(f'{stage}/fabric.mod.json', 'w') as f:
        json.dump(mod, f, indent=1)
    jar = f'out/light-vs-blight-music-{VERSION}.jar'
    with zipfile.ZipFile(jar, 'w', zipfile.ZIP_STORED) as z:   # ogg is already compressed
        for root, _, files in os.walk(stage):
            for name in sorted(files):
                full = os.path.join(root, name)
                z.write(full, os.path.relpath(full, stage))
    print(jar, round(os.path.getsize(jar) / 1e6, 1), 'MB')


if __name__ == '__main__':
    main()
