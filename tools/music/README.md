# Shardfall music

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
| `tracks6.py` | Batch 6 (tracks 34-43): first Nether attempt; Zac passed on it (a few were maybes), not packaged |
| `sketches_nether.py` | Four ~75 s Nether direction sketches (A Signal, B Inferno, C Weight, D Rite) |
| `tracks7.py` | Batch 7 (tracks 44-48): the Nether, built from the sketches, leaning on C's heaviness (kept) |
| `tracks8.py` | Batch 8 (tracks 49-58): batch 6 re-scored in batch 7's sound; also holds the `song()` arranging engine |
| `tracks9.py` | Batch 9 (tracks 59-66): the Nether at pace; uses `song()` from `tracks8.py` |
| `tracks10.py` | Batch 10 (tracks 67-70): one more pass, each track a different corner of C&C |
| `tracks11.py` | The Nether's own stingers (start/victory/defeat) and cues (Wither ready, enemy Wither, Rainstorm) |
| `tracks12.py` | The Hearth's and the Blight's own stingers, superweapon cues (Lance, Eclipse) and power warnings |
| `tracks13.py` | Batch 13 (tracks 71-82): six shared, three Hearth, three Blight, with `song()`; picks pending |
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

Batch 6, the first Nether attempt (Dec 2026): Zac wasn't a fan; a few were maybes. Every track used the same
"exotic" palette (buzzing string, reed, frame drums, Phrygian), which made them blur together. Kept in `tracks6.py`
and the batch-6 section of `synth.py`, but not packaged.

Nether sketches (`sketches_nether.py`): Zac liked all four directions and found C (doom) the most fitting: "the
heaviness to it is nice".

Batch 7, the Nether (Dec 2026, all five kept; Zac may want adjustments to a few): Weight (doom), Pyre (doom + orchestra), Signal (alien
sequencer + heavy guitars), Rite (ritual techno + guitar drop) for the day pool; Low Fire (slow, far-off doom) for the
night pool. The shared thread is weight: tuned-down double-tracked guitars, slow heavy drums in a big room, and the
felt piano carrying a lonely tune over the top. Listed in `package_pack.py`, `render_all.sh` and `MusicDirector`. `MusicDirector` skips tracks the installed download doesn't have, so the mod
still works with music 1.1.0.

Batch 8 (Dec 2026): batch 6 re-scored in batch 7's sound. Keepers: Brimstone (49) and Bastion (57). A steadier
Bastion was tried in the next round and Zac preferred this original, changeups and all.

The Nether's reference (Zac, Dec 2026): the Command & Conquer soundtracks in general. Hell March was only mentioned
to show the contrast with batch 8's slowness. "Most of the other tracks are balanced with a C418 feel and/or a dark,
alien feel. I figure that this would be more of the same, but bring the heavier, slightly more militant feel. The
Nether group is a strong faction." Lessons so far:
  * too slow and drawn out (batch 8, long held chords and half-time drums at 60-90 BPM) loses the RTS pace;
  * one treatment on every track (batch 9: boots, 16th chugs, shouts on everything) makes them all sound the same;
  * keep one beat per track, vary it between tracks; keep the piano and dark pads that tie the score together;
  * no `metal()` hit: Zac hears it as a cowbell.
Batch 9 (`tracks9.py`): from it Zac liked Wail (61, "the first time that Wail wasn't on the cut list") and Soul
Valley (60, "a much better pace"); both re-rendered with the metal tick swapped for a soft rim. Basalt and Molten:
he prefers the batch-8 versions (50, 55); Molten's slow spot at 1:30-2:00 was tightened. Gatecrash is out for good.
Batch 10 (`tracks10.py`): Tusk (militant orchestral 12/8), Lava Sea (Tiberian Sun breakbeat), and two new tracks,
Warpath (Tiberian Dawn industrial electronics) and Banner (piano over a field-drum cadence). Zac: "That's a batch of
winners right there."

Music 1.3.0 (Jan 1 2027): batch 13 picks kept by Zac: Shardfall, Fault Line, Fog of War (night), Hold the Line, Beacon,
Windmill, Taproot, Shrieker, Attrition; cut: Motherlode (both redos too), Long Night, Curfew (still in `tracks13.py`, not
packaged). Plus Basalt and the Hearth's and Blight's stingers and cues (`tracks12.py`, all kept). Faction labels, set with
Zac in the sheet (they don't affect play): Shared 22, Hearth 11, Blight 10, Gilded 10.

The Nether set, final (Dec 2026), all in `package_pack.py` / `render_all.sh` / `MusicDirector`, for music 1.2.0:
day Weight, Pyre, Signal, Rite, Brimstone, Bastion (original), Molten (layered, tightened), Tusk, Lava Sea, Warpath,
Banner; night Low Fire, Soul Valley, Wail, Turning. Basalt (the batch-8 version, `trk50`) was kept later and is wired
for the next download.
Nether stingers and cues (`tracks11.py`, Dec 2026), in music 1.2.0: `stinger_start/victory/defeat_nether` play when
you are the Nether; `cue_wither_ready` replaces Superweapon ready for a Nether player, `cue_enemy_wither` replaces
Enemy superweapon when the enemy is the Nether, and `cue_rainstorm` plays when a Rainstorm is called on a Nether
player. A Nether player gets no nightfall/daybreak cue (the Nether ignores day and night). `MusicDirector` falls back
to the shared sounds when the installed download doesn't have these. Same lengths and shapes as the shared ones.
Every faction's own set (Dec 29 2026; Zac: "give each their own start/victory/defeat", own superweapon cues, own power
warning). `tracks12.py`: `stinger_*_hearth` and `stinger_*_blight`; `cue_lance_ready`/`cue_enemy_lance`,
`cue_eclipse_ready`/`cue_enemy_eclipse`; `cue_power_hearth`/`cue_power_blight`. `MusicDirector.factionVersion` picks
`<name>_hearth/_blight/_nether` by your side, `superCue` by whose superweapon it is, `powerCue` by your side when
`MatchView.powersAgainst` rises (an enemy Rainstorm, Portal Breach, or Storm Call you can see; the Gilded's warning
is `cue_rainstorm`). The shared stingers and cues stay as the fallback for an older download.
Batch 13 (`tracks13.py`, Dec 29 2026): Zac wanted 5-10 more for long games, "mostly shared with a little extra in
the hearth and blight categories", cohesive above all. Faction labels are for the sheet only: every track plays for
every player. The engine gained `tex` textures for the older factions (`anvil`, `bellows`, `heartbeat`) and the
Blight's out-of-tune piano is `drift=wobble(...)`. Three more on request: 80 Curfew (Hearth night), 81 Shrieker (Blight),
82 Attrition (shared: heartbeat, anvils and the Gilded's guitars in one). `song(ost_fit=True)` fits the string ostinato to
each chord's own third and fifth; the first renders of 71, 73 and 75-78 ran a minor third under major chords. Earlier
tracks leave it off, so they still render as Zac approved them.
Superseded and not packaged: batch 6, batch 8's 50-54/56/58, batch 9's 59/62-64/66, Gatecrash in every version.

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
Countdown plays once per match (Dec 2026): the first superweapon charge, yours first, else the enemy's. It used to
play for each side and come back after a stalled charge, so it ran back to back; later charges get only the cues.
Tracks are set to -16 LUFS. Pass `stems={...}` to `finish()` to render a layered track's parts.

## Soundtrack plan (draft)

Matches run about 20-30 minutes with continuous music, so roughly 8-10 tracks play per match; the target is
25-30 pieces in all. General tracks 2:30-4:30, night and opening tracks 2-3 min, battle layers 1-2 min loops,
the superweapon cue exactly 4:00 (the charge time, final hit on 4:00), stingers under 20 s.
Pools: shared, Hearth, Blight, opening, night, battle (fades in over the current track), superweapon, stingers.
Whether the player's faction picks the pool is still open.

Most tracks are in keys that sit well next to each other so they can shuffle freely. Melodies are all original.
