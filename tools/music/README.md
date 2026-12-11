# Light vs. Blight music

The game's score, written as code: every instrument is synthesised in Python (numpy/scipy), so any track can be
re-rendered, remixed or rearranged. The style brief is Command & Conquer sounds and drive (Frank Klepacki) with a
C418 feel: felt piano, warm pads, tape warmth. Serious and minor-key; no chimes or bells, nothing bouncy or cheerful.

## Rendering

Needs Python 3 with numpy and scipy, plus ffmpeg (with libvorbis and libmp3lame). Run everything from this folder;
renders go to `out/` (ignored by git).

```sh
python3 tracks3.py 13            # renders out/trk13.wav
./encode.sh out/trk13.wav "13 Foundry"   # -> out/13 Foundry.ogg (for the game) and .mp3 (to listen)
```

Minecraft needs `.ogg` (Vorbis). `encode.sh` sets every track to -14 LUFS with a linear gain, so the quiet and loud
parts keep their shape; the in-game level is meant to be set per sound in `sounds.json`.

## Files

| File | What it is |
|---|---|
| `synth.py` | The instrument kit and mixing tools: felt piano, pads, drums, distorted guitar, brass, reese bass, electric piano, plucked strings, textures, reverb, sidechain, tape warmth, `automix` (sets each part to a target level) |
| `tracks.py` | Batch 1 (tracks 1-6) and `finish()`, the shared mix/master step |
| `tracks2.py` | Batch 2 (tracks 7-12) |
| `tracks3.py` | Batch 3 (tracks 13-18) and the three stingers |
| `remaster.py` | Full-length remasters of the early keepers |
| `tracks4.py` | Batch 4 (tracks 19-25): more Hearth, Blight and night tracks |
| `tracks5.py` | Batch 5 (tracks 26-33 and short cues), including two layered tracks (calm + battle stems) |
| `package_pack.py` | Builds the optional music download `light-vs-blight-music-<version>.jar` from the renders |
| `blight.py` | Sculkwake (renders stems to `out/blight_stems.npz`) |
| `variants.py` | The three adaptive drive layers over a calm layer: `python3 variants.py A sculk` (or `lantern`) |
| `lanternlight.py`, `hearth.py` | Lanternlight and Hearthlight (both superseded, kept for reference) |
| `mixdown.py`, `export.py`, `meter.py` | Older helpers for the stem-based tracks (`mixdown.py` balances stems, `meter.py` prints per-section levels) |

## Track status (Zac's picks, Dec 2026)

Keepers (all in music download 1.1.0): batch 5 (Embers, Hollow Moon, Sentry, Ashfall, Kiln, Mycelium, Iron Rain,
Cold Front, the five cues), Sculkwake (+ calm layer + drive layers A/B/C), Ironworks, Copper Groove, Night Watch, Briefing,
Supply Line, Breach, Last Stand, Dust Roads, Foundry, Lantern Line, Dead Reckoning, Hollow Heart, Countdown,
Victory / Defeat / Match start stingers.

The first nine of those now have full-length versions in `remaster.py` (R1-R9): Ironworks without the bounce,
Supply Line without the record scratches, Sculkwake without the bells. Use those, not the batch-1/2 sketches.
All nine remasters were approved by Zac (Dec 2026). Lantern Line's high anvil clank was turned down 8 dB at his request.

Passed on: Hearthlight (too cheerful), Lanternlight (chimes, upbeat parts; its heavy parts became Lantern Line),
Starfall Drift (fast airy breakbeat), Overgrowth (sounds like an adventure game), Signal Fire (too upbeat),
Hearthstone, Ore Run.

## Rebuilding everything

`./render_all.sh 1.1.0` renders every piece in the download one at a time and packages it (about an hour).

## The music download

`python3 package_pack.py 1.0.0` writes `out/light-vs-blight-music-1.0.0.jar`: a client-only Fabric mod with the
streamed .ogg files and a `sounds.json` defining `lightvsblight:music.<id>`. The ids must match
`MusicDirector`'s track lists in the mod. Layered tracks are two files that play in sync (`sculkwake` and
`sculkwake_battle`); Countdown comes as `countdown_240/180/120/60` (the full piece and its last 3/2/1 minutes).
Tracks are set to -16 LUFS. Pass `stems={...}` to `finish()` to render a layered track's parts.

## Soundtrack plan (draft)

Matches run about 20-30 minutes with continuous music, so roughly 8-10 tracks play per match; the target is
25-30 pieces in all. General tracks 2:30-4:30, night and opening tracks 2-3 min, battle layers 1-2 min loops,
the superweapon cue exactly 4:00 (the charge time, final hit on 4:00), stingers under 20 s.
Pools: shared, Hearth, Blight, opening, night, battle (fades in over the current track), superweapon, stingers.
Whether the player's faction picks the pool is still open.

Most tracks are in keys that sit well next to each other so they can shuffle freely. Melodies are all original.
