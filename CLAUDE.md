# Shardfall: notes for Claude

Called "Light vs. Blight" until v0.24. Zac named the game **Shardfall** and the Nether faction **the Gilded** (Dec 24 2026).
The mod id `lightvsblight`, the packages, the repo and `Side.NETHER` keep the old names on purpose (the music jar uses the id).

A Command & Conquer-style RTS conversion of Minecraft, built as a Fabric mod. The owner (Zac) is a mod maker who
tests hands-on and gives visual feedback. He prefers to get a build to play, then adjust. Read this file first;
`README.md` has the player-facing rules and controls, and the design doc (a Claude Doc titled "Light vs. Blight —
Minecraft RTS Design Doc", https://claude.ai/artifact/CfqjjHQ2ruLYaNoAFY2fVH) has the design and a per-version
"Added in vX" decision table. Update both when you ship something.

## Target

- **Minecraft Java 26.3 only.** A 26.4 port was tried and dropped on purpose; don't port unless asked.
- Fabric Loader 0.20.1, Fabric API 0.169.0+26.3, Loom 1.19-SNAPSHOT (plugin id `net.fabricmc.fabric-loom`),
  Gradle 9.8.2, Java 25. Dependencies use `implementation`, not `modImplementation`. Unobfuscated Mojang names.
- Loom `splitEnvironmentSourceSets`: server/common code in `src/main`, client code in `src/client`.
- Mixin configs: `lightvsblight.mixins.json` (common: EntityAccessor, MobAccessor) and
  `lightvsblight.client.mixins.json` (client: EntityRenderDispatcherMixin for fog of war).

## How you build and test (important)

The Claude workspace can't reach Mojang, Fabric or Maven servers, so **you can't compile locally**. Every
compile and test runs in GitHub Actions on `zacmods/blight` (public repo, so minutes are free; it was made public
after a private-repo billing limit stopped jobs). Push to `main`, then watch with
`gh run list -R zacmods/blight` / `gh run view <id> -R zacmods/blight --json jobs` and read logs with
`gh run view <id> --log` or `gh api repos/zacmods/blight/actions/jobs/<job id>/logs`. Artifact downloads are blocked
from the workspace. GraphQL is blocked: use `gh api` REST. Branch deletes and repo settings changes are blocked: ask Zac.

Workflow `.github/workflows/build.yml`:
- **build**: `./gradlew build`, uploads the jar as `shardfall` (that's what Zac downloads), and prints a few
  client API signatures via `javap` (handy when you need an exact 26.3 method signature: add classes there).
- **selftest** (seeds 42, 7, 1234): headless dedicated server, `./gradlew runSelftest`, an 8-minute AI-vs-AI match
  in a fresh random world. Pairings (`MatchManager.SELFTEST_SETTINGS`): 42 Hearth vs Blight, 7 Hearth vs Nether,
  1234 Nether vs Blight (Hard AI, short days); the others on Normal. Every map checks the
  sites (placed and reachable; test squads take a village and a Beast Den each at 32-65 s, and one den changes hands at 100-135 s); map 42 also hands each
  side its outpost at 70 s, hires a band and checks it leaves when the contract ends. The job ends with a
  `=== verdict` block (PASS/FAIL, score, site lines, `LVB PERF` server tick timing every 30 s): read that first.
  Seed 1234 also keeps Natural forests (the others use the default Thinned).
  The status lines include each harvester's walking state (`goal=`, `route=`, `stuck=`, `noPath=`). Logs `LVB SELFTEST PASS/FAIL`,
  `LVB SELFTEST SCORE ... ratio=` (first side / second side of the pairing), plus `LVB STATUS` (every 30 s per faction)
  and `LVB AI:` diagnostic lines. The checks live in `MatchManager`. For balance or AI questions read the verdict's
  `LVB SELFTEST: economy` lines first (income by source, spending by kind, deliveries, harvester speed and round trip,
  units trained, where units died, what killed them, zombified/recalled) and the `LVB AI: X wave N` lines. The verdict
  is the workflow's `grep -E ... | tail -150` over selftest.log: add new verdict line patterns to that grep. Each
  run is one random world per pairing, so judge balance over several runs, not one.
- **duels** (v0.20, matrix pair hearth:blight, hearth:nether, nether:blight, ~35 min each): `./gradlew runDuel
  -Plvb.duel=a:b` starts a match in `Match.duelMode` (no setup, AI or victory check; a smooth-stone platform at
  `Match.DUEL_Y` 250 over the arena) and `Duels` runs every fighter vs every enemy fighter at `BUDGET` 1200 Starshard a
  side (groups of `round(1200/cost)`), 16 at a time in cells 64 blocks apart, plus early/mid/late mixed armies
  (`Duels.armies`, 2400 a side). Conditions: night on stone, plus day (Blight pairings), sculk (Blight home), netherrack
  (Nether home), `light` (Hearth home: a `Territory.testLights` circle). Score = health-weighted Starshard still standing
  per side, first minus second (-1..+1); lines `LVB DUEL <cond> A vs B | ... | score`, then `LVB DUEL ROW/COL` averages
  and `LVB DUEL ARMY`. Healers are left out of the unit matrix (armies only). `/home/claude/tools/duels.py`-style
  parsing: regex the score lines and average per unit and per condition. Judge units by their average against the
  other roster AND the same-tier army results: melee can't hit flyers, so a flyer's unit average runs high.
- **selftest** runs each seed twice (matrix `rep: [1, 2]`), so a push gives two AI matches per pairing.
- **Balance lab** (v0.22, `lab.yml` + `tools/lab/lab.py`; read `tools/lab/README.md` first): many whole games per
  variant, one `Tune` override each (`-Dlvb.tune=`, empty = the shipped game). 24 games a pairing has a ~10-point standard
  error: throw ideas out with it, then confirm the winner on NEW seeds with a control on the same seeds and build.
- **Full games** (v0.21, separate workflow `fullgame.yml`, own concurrency group so pushes don't cancel it): start with
  `gh workflow run fullgame.yml -R zacmods/blight --ref main -f reps='[1, 2, 3]'` (inputs pairs, reps, minutes,
  difficulty). `./gradlew runFullgame -Plvb.full=a:b` plays a whole AI-vs-AI match on the default settings (`FullGame`;
  `MatchManager.DIAG` is on) at up to 100 ticks/s (~5x real time on CI, a 40-minute game takes ~8 min) until a base falls
  or 150 game minutes. A batch of 9 takes ~12-15 min. Logs: `LVB FULL MAP` (bases, fields, distances), `LVB FULL t=Nm`
  per side per minute (level, shards, earned, army and mix, harvesters, buildings, walls, research, super charge, pop,
  losses, score), `LVB EVENT` (`Match.event`: levels, research, superweapons and their target, powers, buildings lost),
  `LVB STATUS` (with each harvester's `pathDiag`), AI waves, then `LVB FULL RESULT` / `LVB FULL END` (levels, research,
  income by source, spending, trained, losses). Parse with a script like /home/claude/tools/full.py (regex the FULL lines).
  Judge over many games: one game is one random map, and maps matter (lakes and rough ground slow the Nether's Gluttons).
- **Two players** (v0.34, `versus.yml`, by hand, ~7 min): two real clients (`VersusTest`, `-Dlvb.vstest=host|guest|rejoin`) play two rounds through the real lobby, once on
  a dedicated server and once in a single-player world opened to LAN; the guest's game is killed and restarted. Pictures: branches `versus-screens`, `versus-screens-lan`.
- **Speed slider test** (`speedtest.yml`, by hand): a real client in a single-player world; see `SpeedTest`.
- **screenshots** (opt-in: put `[shots]` in the commit message, or dispatch with screenshots ticked): a dedicated
  server plus a real client on Xvfb (software Vulkan), AI on both sides (`-Dlvb.autopilot`), and `ClientShots`
  steers the camera through ~20 scenes and saves PNGs via `Screenshot.grab(Minecraft, boolean)`. Results are
  force-pushed to the `screens` branch: `git clone --depth 1 -b screens https://github.com/zacmods/blight.git`,
  then view the PNGs with Read. Use this to check anything visual yourself before reporting.
- Concurrency cancels a superseded run on the same branch; docs-only (`*.md`) pushes don't build.
- A run takes ~11 min (build ~4, selftests ~10 in parallel, screenshots ~13).

## 26.3 API names that bit us

`Identifier`, `EntityTypes`, `GuiGraphicsExtractor` + `extractRenderState`/`extractBackground`,
`minecraft.gui.setScreen()/screen()`, `PayloadTypeRegistry.serverboundPlay()/clientboundPlay()`, `KeyMappingHelper`
with `SDLScancode` and `KeyMapping.Category.MISC`, `MouseButtonEvent`/`KeyEvent`, `level.dimension().identifier()`,
`swing(hand, SwingAnimation)` (see `Fx.swing`), colour collections (`Blocks.WOOL.white()`,
`Blocks.STAINED_GLASS.purple()`, `Items.HARNESS.white()`, `Blocks.COPPER_BLOCK.weathering().unaffected()`),
`startRiding(entity, true, false)`, private `invulnerableTime` (EntityAccessor), world clocks
(`level.dimensionType().defaultClock()` + `level.clockManager()`; `/time` sets a clock's *total* ticks and has
`pause`/`resume`; `ServerClockManager` has `setTotalTicks/setPaused/setRate`; gamerule `GameRules.ADVANCE_TIME`), `hurtServer(ServerLevel, DamageSource, float)`,
`sendParticles(p, true, true, x, y, z, count, dx, dy, dz, speed)`, `level.getMinY()`, some `SoundEvents` are holders
(`.value()`), `EntityRenderDispatcher.shouldRender(E, Frustum, double, double, double, float)`.
The game options file uses `preferredGraphicsBackend`; the CI client runs on Vulkan (OpenGL has no GLX visual on Xvfb).

## Architecture (server is authoritative)

- `game/MatchManager`: match lifecycle, `/lvb` session, restore of the player's state, self-test, screenshot autostart.
- `game/Match`: one skirmish in the `lightvsblight:arena` dimension (a 256x256 region at a far random offset,
  forceloaded). Setup builds `WalkMap` (playable-board survey), picks base sites and Starshard fields, then ticks
  factions, units, buildings, territory, vision, and sends a `MatchView` to the commander every 10 ticks.
- Units are vanilla mobs with AI stripped (MobAccessor goal/target selectors + `brain.removeAllBehaviors()`),
  driven by `Unit` (orders, idle initiative, harvesting, flight for flyers, stuck recovery). Flyers are NoAI and moved
  by `setPos`.
- `AiCommander`: build orders, production, attack waves, walls, Taps/Heart Nodes for the Blight, airship raids for
  the Hearth. It ignores fog of war. Its wave timing and tricks come from `MatchSettings.Difficulty`.
- `MatchSettings` (v0.10): side, AI difficulty, day length, starting Starshard, fog. Chosen on the client's
  `SkirmishScreen` (K outside a match, or `/lvb skirmish` which sends a `setup` event), sent as the `skirmish` action with
  a `key=value;...` string. Difficulty sets the AI faction's `Faction.incomeMult` / `speedMult`: all income goes through
  `Faction.earn()`, and build/train/research progress is multiplied. Day length is `Match.clockCarry` (clock rate).
- Neutral sites (v0.11): `Sites` (villages, pillager outposts, Beast Dens; capture by holding the ground once a second,
  effects, mercenary `Band`s with `Unit.expiresAt`). Guards are units of `Match.neutral` (Side.NEUTRAL,
  not in `factions`; `Match.unitOwners()` = both sides + neutral). Who fights whom: `Match.hostile(Unit, Unit)` and
  `foesOf(Unit)`; use those, not `faction.enemy().units`, for anything that picks targets. `Faction.enemy()` is null for
  the neutral faction. Map layout (bases, sites, then a re-survey, then 4 fields) is in `Match.setupBattlefield`, spaced
  with `taken`/`spotFor`. Site structures are protected from creep and buildings (`Sites.protects/overlaps`).
- Client cost (v0.12): the screenshot run logs `LVB FPS ... commander view X ms/frame, see-through trees Y ms/update`
  in `client-latest.log` on the screens branch (software Vulkan: compare runs, not absolute FPS). Keep the commander
  view under a few ms: every `g.fill` is an object the GUI sorts; `line()` clips and draws runs, `circle()` skips
  off-screen rings, the fog shroud is cached (`computeShroud`). Before this, frames cost 10-20 ms with 0.1-3.3 s spikes.
- Match start (v0.12): the commander stays in their own world while the arena is prepared (action-bar progress);
  `MatchManager.enterArena` teleports them and sends `start` once `setupBattlefield` is done, so the client never
  watches setup's mass block changes (tree felling) relight and rebuild.
- Forests (v0.12): `Forestry` fells trees at setup per `MatchSettings.Forests` (Thinned default: ~65% felled, low
  leaves pruned, trees around bases/sites/fields cleared, then a re-survey). `CanopyHider` (client) is expensive by
  nature: every leaf it changes costs a relight and a section rebuild, which caused Zac's stutters/freezes in v0.11.
  Keep its change budget small (MAX_CHANGES, MAX_HIDDEN, own units only, camera-direction rays).
- Walking: `Unit.navigate` uses plain 32-block legs on open ground; when `WalkMap.straightWalk` says the straight line
  crosses a cliff, tree or gap, it follows `WalkMap.route()` (breadth-first over the survey, waypoints every 10 columns,
  at most 6 searches per tick). `stuck()` measures progress along the route. Units wider than 1.1 blocks use wide
  routes (`WalkMap.open`: 3x3 room).
- Time of day: `Match.matchTime` is the source of truth; `syncClock()` holds the world clock to it every tick
  (so a paused clock or advance_time=false can't freeze the match at night). Use `Match.setTimeOfDay()`, never a raw
  `/time set`. The world clock is restored at cleanup. Self-test checks this with the clock paused.
- Sounds: `game/Sounds` registers `lightvsblight:*` sound events; `assets/lightvsblight/sounds.json` maps them to
  vanilla events (`"type": "event"`, so pitch/volume come from the code). The airship mob is `setSilent(true)`.
- `Territory`: Blight creep (sculk, originals recorded and restored), light zones, dark zones.
- `Vision`: fog of war, 4-block cells; `MatchView.fog` carries 2-bit cells; client `ClientFog` + mixin hide units.
- `StarshardField`: crystals with a ripeness cycle, dormancy; `WalkMap.goodFieldSpot` keeps fields reachable.
- Client: `CommanderScreen` (all UI, picking, orders), `CommanderCamera` (projection, terrain-following arm),
  `CanopyHider` (client-side leaf hiding with 3 s linger), `NightSight` (gamma while the view is open), `ClientShots`.
- Music (v0.9): client `music/MusicDirector` (pools, battle layer, superweapon Countdown, stingers) plays
  `lightvsblight:music.*` events on the Music channel via `MusicInstance` (tickable, fades). Those events and the
  .ogg files are NOT in the mod: they come from the optional music jar (`tools/music/package_pack.py`), detected with
  `SoundManager.getSoundEvent`. `MusicManagerMixin` holds vanilla music back during a match only when the
  soundtrack plays or the player chose no music. `client/Settings` = options (config/lightvsblight-client.properties),
  shown in CommanderScreen's options panel (O / gear). MatchView carries `superTicksLeft` / `enemySuperTicksLeft`.
  The score is code in `tools/music` (see its README); the music jar is built there, not in CI.
- `net/Net` payloads: ActionPayload (client orders by string action), StatePayload (MatchView), EventPayload.

## Start here (current state, Jan 2 2027)

- **Version v0.43** (Jan 2 2027): a refused spot leaves the structure in hand and the outline says why (his ask); the AI really uses superweapons, goes on after its first target and finishes won games; superweapons charge 6 minutes. Jar: run 53262806183 (`shardfall-0.43.0.jar`).
  v0.42 "feels pretty good so far" after one game (Jan 1); he thinks only fine tuning is left and wants suggestions to go over. Offered with v0.43: an AI that gives up when it's beaten, showing where an enemy superweapon stands, a better Blight answer to Ghasts. Wait for his picks.
  To hear: are AI superweapons fun or too much on Normal; is the new Normal (85%) right, and Hard; 7 golems a Depot; Braziers; golems against Giants.
  Still open from v0.40-41: enough to fight over without the middle field; a blowout after one lost fight; hiring against training.
- Waiting on Zac: one-on-one works (Dec 28); is the camera smooth on the laptop now; can a breach be defended against now, does a Gilded player survive the first Hearth attack (~minute 5-6). He has
  confirmed: big units at walls are fine, the Eclipse is strong enough. They started playing v0.29 on Dec 27; he worried v0.27 went too far.
- **Balance targets (v0.20, proposed to Zac):** neutral ground at equal cost within about ±0.15 per pairing (unit average
  and same-tier armies); home ground swings 0.25-0.5 toward the home side; the Blight loses by day; AI-vs-AI within
  0.67-1.5 over several matches. Round-3 numbers are in the design doc's "Balance" section.
- **Design doc:** Claude Doc, project id `5e80d2d6-5271-48ef-88a1-b00433c735d8`, prose node `2cb90770-66c0`, tab
  `e4e5b3bd-668a` (rev 153 after v0.43; v0.20 added the "Balance: strengths, weaknesses and counters" section before "Decisions"). Its top has a "Current state" section: keep it current. Read with the Claude Docs tools (`read` kind `search`/`view`, `update`
  engine `prose`). Each version gets an "Added in vX" heading-3 + table placed after the previous one, before
  "Open questions". Zac sometimes has it open; re-read (`sinceRev`) before editing.
- **What Zac is doing:** playing with the full soundtrack (music 1.2.0) to judge it in the game; he expects to
  revisit "a few spots" before the music is final. Also play-testing v0.17/v0.18. His last hands-on (v0.17) gave the v0.18 medic/villager/spawning
  fixes. He hasn't yet confirmed: the medic changes in play, whether the held items are readable from the commander
  camera (never checked in screenshots). The "Blight units spawning outside my base" report was most likely units
  coming out of the fog (Zac, Dec 18).
- **In discussion (Dec 18):** Zac questions matchup-specific kit (the Hearth has the Beacon Lance AND the Rainstorm vs
  the Nether, and water isn't needed to win) and wants to dig into units/weapons/abilities before balancing. He no
  liked "Light vs Blight" as the game name (settled Dec 24: Shardfall, the Gilded).
  Renaming the display name is cheap; changing the mod id `lightvsblight` would also rename the music jar's events.
- **Decided with Zac (Dec 18):** kits stay fixed whoever you fight (only three sets to learn); each faction needs its
  own strengths and weaknesses, all in balance. Built as: home ground + one power + one superweapon each.
- **Decided with Zac:** three factions (Hearth = GDI/strong, Blight = Nod/many, Nether = Scrin/fierce), 1v1 in any
  pairing, no doctrines ever, Hero mode out, research on, Ember Glutton + Strider, portal frames relight, outposts
  talk/hire/loot/consume (v0.15 rework). Balance is his call after he plays; AI fixes (mistakes, not numbers) are fine.
- **Open with Zac:** whether the Eclipse should drain
  Nether units (it does, kept for symmetry); whether the Rainstorm should come earlier (Redstone, the top level, while
  Storm Call and Portal Breach come at the first upgrade);
  what comes next now that 1v1 is in (co-op against the AI was mentioned to him as a later idea); moats (Hearth water kit) unbuilt.
- **Versions:** the version lives in README's title and history and in the doc; `gradle.properties` `mod_version`
  (since v0.24) and so in the jar's name: bump all of them.
- **Known flakes:** "field 1 is not fully reachable" once (seed 42, v0.23); the march check's Siege Golem or Lancer stuck crossing the map (seen again Dec 23, seed 7; v0.22: a Siege Golem 52 blocks short after 80 s, still walking, stuck=0); a test Cave Spider (v0.20) and Ember Glutton (v0.22) caught in spruce leaves (seed 1234, natural forests); a test Glutton moved 4.4 blocks in 16 s on a snowy slope (seed 7, v0.22); a test Magma Cube once moved 2.4 blocks in 16 s standing in short grass (seed 7, v0.20 round 2; next
  runs fine); a test Lancer once stuck near its start (seed 7, 13 of 108 blocks, `unstick=3`); one spawned a block
  in the air (seed 1234, older). Map-dependent; add diagnostics before fixing.

## History by version (oldest first)


Done: two factions (Hearth vs Blight) with full rosters, walls/gates (lockable), superweapons, day/night,
Greedy Roots, creep income, airship boarding and AI raids, playable-board checks, see-through canopy, fog of war,
Shrieker watchtower, terrain-following camera, brighter nights, a day/night cycle that can't stick, custom airship sounds, a music player for the optional soundtrack download and an options panel, and (v0.10) a skirmish
setup screen with AI difficulty and day length, and route-following for long walks over rough ground, and (v0.11)
neutral sites (villages, pillager outposts with mercenaries, wolf dens) claimed by holding the ground, with a new
mirrored field layout (home fields, village fields, a central Motherlode: gone since v0.40), and (v0.12) Zac's first-playtest fixes:
lag from the see-through trees, a Forests setting, wide routes for big units, queue cancelling, later first attacks.
All three self-test seeds pass.

v0.13: stuck/spinning fix (`Unit.unstuck` counts only consecutive walking ticks; first stuck attempt re-plans with
`forceRoute`), units rendered at any distance (`ClientFog.isMatchUnit` in the render mixin), Eclipse circle shown
(`MatchView.darkZones`) and its drain cut to 1 HP/s. Stuck census: `Match.noteStuck` (LVB STUCK / STUCK-PATH lines,
totals in the verdict); the march check sends 2 Lancers + a Siege Golem ~85 blocks. Natural forests still give ~90
stuck episodes for Militia/Crossbowmen per match (thinned maps ~5-30).

v0.14: game speed slider and pause (`MatchSettings.speed`, `Match.setSpeed/setPaused` via `/tick rate` and `/tick
freeze`, restored at cleanup; `MatchManager` skips `Match.tick` while paused) and no weather during matches
(`/weather clear`, the world's rain/thunder restored). Self-test checks 2x = 40 ticks/s and pause/resume.

v0.15: tech levels (`Tech`: names, costs, gates, unit multipliers, wall health; `Faction.level/levelling/levelProgress`,
`Match.startLevelUp/tickLevel/levelUp/equipForLevel`). A level gates buildings/units (`Faction.canBuild/canTrain`), raises
every unit's health and damage (`damageMultiplier` starts from `Faction.damageMult()`; `equipForLevel` also runs on
`changeOwner`), restyles buildings (`Structures.template(type, side, level)` maps materials; `Building.tickRestyle`)
and rebuilds Hearth walls free (`Building.maxHp`). Research is SHELVED by Zac (levels improve units instead; revisit
with the Nether); the three old researches stay. New: Camel Rider, Skeleton Horseman (mounted: riders are cosmetic
mobs in `Match.riders`, a list per mount; `shotOrigin` shoots from the rider), Redstone Engine (250 power, blows up),
Storm Call (Blight power at Caves: `Match.stormCall`, up to 3 creepers within 8 blocks, 4-min cooldown, 3 charged alive
max; the powered aura is set by reflection on `DATA_IS_POWERED`; `Unit.charged` doubles the blast). Pillager outposts
reworked by Zac: guards (`Unit.guardOf`) fight only sides in `Site.provoked` (any damage provokes, `Sites.provoke`);
walking within 16 blocks adds `Site.contacted` (Hearth, later Nether), which allows `Sites.hire(f, band, target)`
(the band attack-moves to the target); killing all 5 guards gives +500; the Blight consumes an outpost by holding it
(12 s) for +500. `SiteEntry.flags` carries TALKED/HOSTILE/RUINED. Self-test: tech check at 135 s (riders, level
health), Storm Call the first second the Blight is at Caves, verdict lines `LVB SELFTEST: tech ...` (fails if a side
never levels, units miss their level health, or the yard keeps its old look); seed 42 tests hiring with a target and
the Blight consuming an outpost.

v0.16: the Nether, a third faction (first pass, numbers are guesses). Any two of `Side.PLAYERS` play:
`MatchSettings.enemy` (+ `opponent()`, `sides()` = the pair, west base first), `Match.opponent(f)`, `Match.has(side)`;
`Faction.enemy()` asks the match. NEVER assume the other side is the Blight/Hearth: `match.faction(Side.X)` can be null.
Nether: units (`UnitType` Nether block; `zombifies()`, `isSlime()`), buildings (Great Portal yard, Portal node, Bastion
Vault depot, Bastion, Hoglin Pen, Brazier, Fortress, Ghast Roost, Wither Altar), levels Wastes/Fortress/Soul Valley.
`Territory` holds both grounds: cells have an owner side (`isCreep`/`isRack`/`isGround`); light holds creep, wet (Wells,
`rainZones`) holds netherrack; neither spreads over the other. Zombification: `Unit.offRackTicks` in `tickEffects`
(`Tech.ZOMBIFY_SECONDS`), `Match.zombify` spawns a neutral ZOMBIFIED_PIGLIN/ZOGLIN; vanilla zombification is switched
off by reflection (`setImmuneToZombification`). Portal network: `Match.portalHop` from `Unit.arrive`. Magma cubes (fighters,
Gluttons, the Ember Core) get an ordinary `MoveControl` at spawn (`MobAccessor.lvb$setMoveControl`; vanilla slime
control ignores paths and hand-rolled hops stalled on rough maps); `Unit.steerSlime` only adds a bounce, and
`navigate` doesn't re-path mid-bounce. Nether units get a WATER pathfinding malus of -1 (they path around lakes; water
hurts them), so a lake between a Nether march and its goal is expected, not a bug. Wither superweapon: `startWither/tickWithers`
(a NoAI Wither entity as the visual). Income: haulers + `netherIncome()` (vault barter). Hearth vs Nether: Well
(`BuildingType.wetRadius`), Rainstorm (`Match.rainstorm`, Redstone level), Snow Golems x2.5 vs Nether, fire bonus on
Wood-level Hearth buildings in `damageBuilding`. Self-test pairings: 42 Hearth-Blight, 7 Hearth-Nether, 1234
Nether-Blight (`MatchManager.SELFTEST_SETTINGS`); Nether checks: a piglin off netherrack must zombify, the portal network
must carry a unit, netherrack must spread (verdict `LVB SELFTEST: nether ...`). The screenshot run plays Hearth vs
Nether with fog off (`-Dlvb.shots=hearth:nether` in build.gradle).

v0.17 (Zac's calls): the Nether's harvester is the invented **Ember Glutton** (a magma cube, `isSlime`), the **Strider**
is its transport (`Role.TRANSPORT`, `UnitType.capacity()` 3; `Unit.tickStriderCargo` sets riders down where it stops
or near enemies; riders never zombify). Vault bartering is off (`Match.VAULT_BARTER/PORTAL_BARTER = 0`); a Glutton carries 8 crystals a trip
(`Unit.carryMax`), and the AI saves for its next level before hiring mercenaries. Portal counters:
every Nether building anchors its own netherrack (`Territory.isAnchor`, always-active sources), and a destroyed PORTAL
leaves a PORTAL_FRAME (`Match.relight`, `tickFrames`; 125 and 15 s, free and 5 s with Portal Anchors). **Research is
back on** (Zac reversed the shelving): `Research` has side, building, level; `Research.at(type)` lists what a building
offers; effects live in `Match.researchHpMult/rangeBonus/lightRadius`, `Vision.sight(Building)`, `Unit.range()` and
the research's own spots (grep `Research.`). Faction identities (Zac: "yes, that works"): Hearth = GDI, strong;
Blight = Nod, many; Nether = Scrin, **fierce**: reach (portals) and burst damage, can't stay away from home. Nether
damage was raised ~15% for that. Self-test adds: a Strider carries 3 piglins and sets them down, a fallen portal
leaves a frame that relights, research per side is logged.

v0.18 (Zac's v0.17 play): medics were weak and Engineers never fixed golems (the idle golem heal only fired when
`scanTimer` happened to line up with `tick % 20`). Now `Unit.TREAT_TICKS` (1 s): Clerics/Witches `tickSupport` (5/4 x
`faction.hpMult()`, +2 to hurt allies within 3 of the patient), Engineers `tickGolemRepair` (8 within
`GOLEM_REPAIR_REACH` 6, on any order). `Unit.isMedic()` (damage 0 healer/repairer): attack-moves use `goTreat` (fightUnit
doubles as the patient), `Order.FOLLOW` via right-clicking an own unit (`attack` action with an own target). Villagers
hold their trade in MAINHAND (crossed-arms layer); hovering a unit shows `unitTip`. Zac saw Blight units "spawning outside
his base": likely turned villagers (`onConversion`, now announced with `focusHint`, counted in `turnedVillagers`), an
infected village's zombies (now rise with smoke/souls), or units popping out of the fog. Self-test: `selftestMedics`
(verdict `medic check`, `SELFTEST: medics`).
Verdict also has `SELFTEST: economy` (earned, spent by kind via `Faction.noteSpent`, units lost). A side still at
level 0 at 320 s is given the cost (`SELFTEST: tech, ... given`), so the check tests the mechanism, not the economy. AI
research now waits while a level is due. Seed 7 (Hearth vs Nether) used to fail: the Nether earned
~1.9k vs ~4.4k. Causes found with the economy line (`earnedBy`, `lostTo`, deliveries, harvester walk speed and round
trip): (1) Gluttons crawled: `steerSlime`'s hop left the cube in the air most of the time with no grip, so the hop now
carries it along its path (`Path.getNextEntityPos`), harvesters every 40 ticks, fighters every 20; deliveries doubled
(Glutton ~3.3 b/s, 63 s round trip for 8 crystals vs a golem's 3.8 b/s, 40-52 s for 5). (2) ~10 piglins a match turned
zombified on long walks: `AiCommander.recallStragglers` sends piglins/hoglins home at 40% of `Unit.zombifyLimit()`
(`Unit.recalled`, `Faction.recalls`). (3) the Hearth killed ~10 Gluttons a match: `manageDefense` (all AIs) now
sends the home army to a harvester hurt within 70 blocks of base. Run 49049841513: all pass; seed 7 Nether 5.6k vs Hearth
4.9k, 2 Gluttons lost, ratio 1.22; Nether vs Blight 0.86; Hearth vs Blight 2.25 (the Blight is now the weakest AI).
Then the Blight (Zac: "look at Blight now"). Diagnostics: `LVB AI: X wave N` lines (size, mix, day/night, enemy
army) and economy lines `trained` / `died` (`Unit.inWave` set for waves and site squads; died attacking/home, -lit,
-day/-night). Found: the Blight out-earned the Hearth but its army sat at 8-16 vs 30: (1) it froze production for ~3 min
saving 900 for Caves (`manageProduction` now saves for a level only while `army >= max(6, enemyArmy()*0.6)`, all AIs);
(2) Graveyards found no creep at start and were blocked 45 s (now: `homeNode` builds a Heart Node on the edge of the
home creep and retries in 12 s; second Graveyard earlier in BLIGHT_ORDER); (3) it fed 5-unit squads into Hearth-held
villages by day (site squads on enemy-held sites now take 8, need 1.3x the defenders, and the Blight goes at night).
A limit on early far node chains was tried and dropped (it cut Tap income in half). Also the march and medic test
units now leave after their checks: an idle test Siege Golem in the middle was killing ~15 enemy units a match.
Run 49058012274: all pass; Hearth/Blight 1.24, Blight/Nether 1.08, Hearth/Nether 1.23.
Flake seen once (seed 7): a test Lancer covered 13 of 108 blocks (`unstick=3`, route 1/15); not chased yet.

v0.19 (music, Dec 2026): the Nether's soundtrack and music download 1.2.0 (see Music status below and
tools/music/README.md for how it was found: four rounds with Zac). Code: `MusicDirector` gains `netherVersion()` (picks
`stinger_*_nether` when `ClientMatch.side` is the Nether and the download has it), `cueOr()` (Wither cues, Rainstorm
cue, falling back to the shared cues), no nightfall/daybreak cue for a Nether player, and `countdownUsed` (Countdown
once per match: set when it starts; it used to be once per side and was never marked after a stall, so it chained).
`MatchView` carries `enemySide` and `rainstorms` (`Match.rainstorms`). `refill` skips tracks the download lacks.

v0.20 (balance, Dec 18 2026; Zac: keep kits fixed, three sets to learn, strengths and weaknesses in balance): a duel
test (`Duels`, see the CI section) found the Nether winning almost every equal-cost fight (+0.4 vs both), Ghasts out
of every archer's reach (13 up vs range 12: 3D distance), Witch packs healing each other forever, home ground worth
~0.07, ranged infantry weak on every side, and the Siege Golem beating nearly everything. Rules added:
`Unit.canHit/shootsUp/engageDistance` (melee can't hit a flyer more than 3 blocks up; ranged units, splash and flyers
measure along the ground to a flyer; `Match.nearestEnemyUnit` and the ally/raider helpers skip what the unit can't
hit), medics skip medics and `Unit.lastTreatedTick` (one treatment a second; the splash heal skips medics too),
`Match.onHomeGround` + `HOME_DAMAGE` 1.2 (Hearth: `Territory.isHearthLit` = its own lights, held villages, rain; Blight:
sculk out of light; Nether: netherrack out of water) and `Unit.HOME_HEAL` 2/s, Militia `SPEAR_BONUS` 1.5 vs
`UnitType.isCavalry()`, Siege Golem `SIEGE_MIN_RANGE` 5 (kicks for 30% inside it). Kits: **Portal Breach** (Nether,
`Tech.BREACH_*`, Fortress, `Match.portalBreach/tickBreaches/closeBreach`, `Building.breachUntil`; a PORTAL placed whole
after a 4 s warning, always an active source in `Territory`, joins the network, closes after 45 s with no frame; the AI
opens one 22 blocks short of its wave target when no portal is within 70; action `breach`, `MatchView.breachSeconds`,
`CommanderScreen` Mode.BREACH) and the **Rainstorm vs the Blight** (`Territory.isLit` includes rain; the AI calls it on
either enemy). Three stat rounds (README v0.20 line has the final numbers). Round-3 duel averages, first side
(units / same-tier armies): Hearth-Blight night +0.02/+0.05, day +0.20/+0.34, creep -0.29/-0.74, Hearth light
+0.37/+0.49; Hearth-Nether night -0.14/+0.13, netherrack -0.46/-0.27, light -0.03/+0.39; Nether-Blight night
+0.21/-0.35, day +0.42/+0.19, creep -0.08/-0.65, netherrack +0.51/+0.39. AI matches over the rounds swung 0.5-1.7.
Late fixes: idle Engineers mend a hurt golem before a damaged building; the medic check starts the Engineer inside its
reach and the airship check sets its passengers beside the ship (both failed on some maps). A second duel run on the
same numbers matched round 3 within about 0.1. AI matches show a loop (Hearth beats Nether, Nether beats Blight, Blight
beats Hearth) with medians inside 0.67-1.5; the Hearth AI's first wave is padded by den wolves and village volunteers
(only the Hearth tames dens: an open question for Zac). Per-unit outliers left on purpose: Creeper ~-0.67 (a sapper, judged on buildings), Snow Golem +0.3 vs the Nether and
-0.3 vs the Blight (the Hearth's anti-fire unit), Ghast and Blaze high unit averages (melee can't hit them).
Not built: a buildings/towers duel (sappers, artillery vs walls), counter-aware AI production.

v0.21 (full games, Dec 23 2026): `FullGame` + `fullgame.yml` (see the CI section), `Match.event` timeline, map and
harvester walk state in the logs (`logStatus` keeps harvesters on the status line, with `pathDiag`). First 6 games
(v0.20 AI): every game a rout at 20-52 minutes, decided by the AI's economy: the Hearth AI earned half (3-4 harvesters
all game: two a depot, its second depot 12th in the order), researched nothing in 3 of 4 games (research needed 600
spare), superweapons came at 30-45 minutes or never (14th in the build orders), the Hearth trained 10-25 Snow Golems
against the Blight, the Blight's Taps snowballed from ~12 minutes. AI fixes (all in `AiCommander`): research reserve
like the level reserve (`nextResearch`, only while the army holds; starts with 50 spare), Hearth golems
`min(8, depots*3+1)` and the second Depot 8th, the superweapon first in `nextBuilding` once its level allows, Snow Golems
capped at 2 unless the enemy is the Nether, every depot after the first by the nearest field (`findSpot`: DEPOT and
BASTION_VAULT with count >= 1; the old check started at the third), the Nether's second Bastion Vault 7th, the
Blight's Eclipse cast over its own wave (`waveFront`, held until a wave is within 60 of an enemy building; it had hit
the same Golem Forge four times). Tallies (wins): batches 2-4 (27 games, AI improving between them): Blight 11, Hearth
10, Nether 6, average 33 min. On the final v0.21 AI (batches 4-6, 30 games): Blight-Nether 6-4 (avg 39 min, 25-55),
Blight-Hearth 7-3 (avg 22 min, 11-33), Hearth-Nether 7-3 (avg 37 min, 23-49). Hearth-Blight is a race: if the Hearth's
first daytime wave (~5 min, 16-18 units) breaks the Blight's first Taps and nodes, the Blight never earns (Hearth wins
at 12-15 min); if not, the Taps out-earn the Hearth's harvest by 20-40% from ~10 minutes and the Blight wins. One
game ended at 11 min because the Hearth's 4 golems never delivered (stuck at the first waypoint of a route to the
only near field; one fell to y=36): `LVB FULL STALL` now dumps such stalls at 3 and 6 minutes; none seen in 12 more
games. 54 full games played in all. In between, the Nether fell to
2 wins in 12 because its Gluttons stripped the 14-crystal home field and hauled from the central Motherlode 90-110
blocks over rough ground (stuck counts in the hundreds); the field-side vault fixed most of it. Seen, not changed:
armies stay small (peak 47-85 units for both sides; pop cap 100 each is never near), units die as fast as income
replaces them; Nether units zombify a lot (20-80 a game); server ticks average <0.3 ms with spikes of 30-60 ms.

v0.22 (balance lab, Dec 23 2026): fixes in `MatchManager.findArenaOrigin` (dry, level bases), `WalkMap` (buildings and deep
water on the survey), `Unit` (`noPathStreak` back-off, `blocked()`/`inTheWay`, `climbOut()`, swimming), `AiCommander.trainWanted`
(`ai.save`, default on: saves up to 60 s for the unit it picked) and `ai.recall` (default on: attackers near an enemy aren't
called home). Same AI on the same maps earned the same before and after the movement fixes (Nether ~2.8k at minute 5).
Final numbers, 12 fresh seeds, 96 games a pairing per variant (Hearth beats Blight / Hearth beats Nether / Blight beats Nether):
shipped AI 58/58/43; old AI (no saving) 52/64/61; battle rage 56/64/44; Hearth income -5% 55/64/44. So: the Hearth wins ~59% overall
whatever was tried; saving moved Blight-Nether from 61 to 43 (the one clear shift); comebacks (winner once under 75% of the enemy's score)
~20%; at minute 10 a side 1.5-2x ahead wins 92%, one under 1.25x ahead 63%. Lessons: seeds 1-3 made the Nether look far worse
(Hearth 76%) than new seeds did (64-68%); "battle rage" (piglins don't turn while fighting) looked best of ~20 variants at 72
games (tilt 4) and did nothing on 288 new ones, though it cut attackers lost to zombifying from 24 to 15 a game. It is off
(`zombify.rage`). Tried with no clear gain: cheaper units (hurt the Blight vs the Nether), buffed weak units, tougher or
cheaper Gluttons, carry 10, +30 s before turning. Stronger towers helped the Hearth, the side already ahead, in 3 batches.
Unit value (Starshard killed per Starshard lost): Siege Golem 3-7, Ghast 4-5 (about one a game), Skeleton 2.0, Brute 1.5-2.0, Iron Golem 1.9,
Piglin Crossbow 1.8; weak: Spider 0.4-0.6, Magma Cube 0.4-0.65, Wolf 0.5, Snow Golem vs Blight 0.6. Ranged units look better on this measure because they die less.
The self-test's gate check now sets an enemy beside the gate (the passer-by could die before reaching it).

v0.23 (Dec 24 2026, Zac's v0.22 play): (1) speed slider: `drawOptions` cleared `speedBarX` to -1 and read the mouse against it
before setting it again, so every drag came out as 2x. Fixed, plus - / + buttons and keys (`stepSpeed`, `askSpeed`). `SpeedTest` +
`speedtest.yml` (by hand) drive the slider in a real single-player client; no display clicks arrive on CI, so it calls the
screen's handlers. (2) idle golems: harvesters never used `unstuck()`; one wedged on its way home alternated between the
Depot's near side and door forever. Now they do (`harvest.rescue`), and the last-resort hop also reaches 12 blocks up or down.
`noteStanding` logs harvesters standing 5 s+ and why (`LVB IDLE`, `LVB FULL END ... stood still`): ~3% of harvester time now.
(3) `StarshardBlocks` (own blocks, textures drawn by `tools/textures/starshard.py`, palettes for other colours); minimap fields
are diamonds because the Hearth's dots are gold too. (4) `AiCommander.depotLost()`: no hiring, research, levels or walls until
a lost Depot is paid for. Balance (1,800 lab games): the rescue alone lifted the Nether; Glutton load 8 -> 6 puts its income
back for ~10 minutes. Same 8 maps, 48 games a pairing (Hearth beats Blight / Hearth beats Nether / Blight beats Nether): v0.22
50/62/54; rescue off, load 8: 60/58/50; v0.23: 60/50/23 (an earlier batch of the same rules 69/54/15). Tried for the Blight:
Taps +25% 48/54/23, Taps +40% 43/52/33, unit health +10% 52/51/25, units 10% cheaper 60/48/25; load 5 65/70/8 (24 games). So
income and flat Blight buffs don't explain or fix Blight-Nether; the Blight kills as much but razes half as many buildings.
Branches `speedtest-old`, `speedtest-new`, `lab-v22` were only for these tests and can be deleted.

v0.24 (Dec 24 2026; Zac: Blight very weak against the Gilded, Warden not worth it, Eclipse too weak, only the Hearth can
repair, "a horde of zombies with a warden can't make its way into the Gilded base", superweapons explode if fired the moment they are
ready): (1) that last one was the Sell button sliding under the mouse when "Charging 99%" shrank to "FIRE"; Sell has a fixed place
and two clicks, `buttonWidth` keeps such buttons' width, `SpeedTest.fireTest` checks it. (2) `Building.repairing`,
`Match.tickRepair`, action `repair` (R), `AiCommander.manageRepairs`. (3) Warden: `Unit.boom`, sweep; old one lost equal-cost
duels to the Gilded (-0.42), now about +0.5. (4) Eclipse: `Match.tickEclipses`, `ECLIPSE_TEARS`; the AI also casts it without a wave after
a minute. (5) Gilded damage -8%, Glutton load 5. `unitduel.yml` duels one unit under several Tune variants (~8 min).
Final check, 8 new seeds, 48 games a pairing (Hearth beats Blight / Hearth beats Gilded / Blight beats Gilded): v0.23 rules 66/44/21,
v0.24 45/65/50 (with the round that picked it, 84 a pairing: 47/64/50). Tried and dropped: undead not slowed by enemy ground
(`horde.noslow`) and +50% building damage (`BLIGHT.siege`) did nothing against the Gilded; +30% Blight building health neither.
Why the horde never got in: at minute 4 the Gilded have earned 67% more, at minute 10 their army is worth 2.5 times the Blight's.

v0.25 (Dec 24 2026). Zac: mobs keep breaking walls after the breach; Eclipse still weak, maybe longer; Warden 50% longer to make; flyers
can't claim villages and the Gilded have no scout off netherrack (raised, not asked for). (1) Walls: `Match.nearestEnemyBuilding` skips walls
and gates (`walls.all` = old way); `WalkMap.route(..., side, breaker)` treats other sides' gates as shut and reports `breach`, the first
enemy block on a walk that has no way round (or one over `DETOUR` 50 longer); `Unit.atBreach/breakThrough/watchWalls/wallAhead`; a fallen wall
bumps `WalkMap.openings`, which makes everybody drop their wall and re-route; a squad shares the weakest block. `selftestWalls` (verdict
`wall check`; skipped without flat ground): 1 of 40 blocks broken every time. Walls lost a game 14.6 -> 5.8. (2) Eclipse: 15 pulses; a cast
brought down ~1.1 buildings against ~2.1 for the Lance and the Wither, now ~1.7. (3) Gilded AI (`ai.sites`): it re-sent a squad to a
pillager outpost it had already talked to all game, and `recallStragglers` called village squads home at 24 s. Fixed, the
Gilded went from even to 62-73%, so earlier batches understated them: units cost ~12% more, `HEARTH_YIELD` 1.06. Off-board
`WalkMap.height` crashed the server (only from the DIAG report). Lab (Hearth beats Blight / Hearth beats Gilded / Blight beats Gilded), seeds
141-148, 64 a pairing: before tuning 32/50/34, v0.25 46/61/48, v0.25 with the old wall habit 36/61/42. v0.24's Hearth-Blight figure
(45%) was luck: ~34% over ~320 games. No clear gain: Hearth buildings +20% health, Hearth units +7% health, Taps -10%.

v0.26 (Dec 25 2026, AI games only). (1) `Match.homeFieldSpot`: both home fields 42 blocks (+-5) from their own base with a direct walk
(`map.fair=0` = old). Before, fields were placed from the map's middle while bases shift for flat ground: 25% of maps had one side
10+ blocks nearer; the nearer side won 59% (1,700 games), 82% in one batch. A side whose first level came after 6 minutes won only 7-25%:
that was a symptom of the slow start, not of the AI's saving. (2) **West/east**: `MatchSettings.sides()` always puts the lower side in the
west (Hearth always west, Gilded always east), so every earlier win rate carried it. `map.swap=1` swaps; the Hearth earned 16% less by minute
5 from the east. `AiCommander.DEPOT_SIDE` (first Depot/Vault on the crystals' side) removed the gap. Check both starts when judging balance.
(3) Creepers: 8 a game, 1-2 ever hit a building; `explode` damage wasn't in `razed`. Now 40 HP, blast 320 (`creeper.blast`), and
`SAPPERS_FOR_BUILDINGS` on attack-moves. (4) Villages want `reachableShare(11) >= 0.85`. (5) `selftestWalls` runs three squads (foot, big units,
17-strong horde): 1-3 blocks of 40 broken, building down in 10-20 s. Two self-tests failed on mountain maps (march check, field 3/4 not fully
reachable): known flakes. Lab (Hearth beats Blight / Hearth beats Gilded / Blight beats Gilded), seeds 201-208, 64 a pairing: v0.25 rules 32/52/31,
v0.26 57/53/38; v0.26 rules pooled over three batches, 244 a pairing: 48/58/39 (+-6). The 48% for Blight-Gilded reported for v0.25 was luck.
No gain: `golem.sweep`, `zombify.creep` (as many piglins turn), `BRAZIER.dmg=0.75`, creeper hp x2.5 and blast 480.

v0.27 (Dec 26 2026). Zac: the Gilded are almost too tough, a portal at your base is like a superpower; a Strider scout at the start; his son as the
Gilded was broke and got stomped at minute 6, and they see the Gilded as weak early and strong late. (1) **Breach** (`Tech.BREACH_*`,
`Match.clearOfEnemy`, `onBreachGround`, `Building.nextStepAt`): 18 blocks clear of enemy buildings, 8 s warning + `focusHint`, one unit per 15 ticks,
no home bonus, no buildings on its ground, every 360 s, first 120 s after the Fortress. The AI carries nearly every wave with a breach, so only the
cooldown moved AI results. Gilded wins ending within 3 minutes of a breach: 80% -> ~43%. Self-test `breach check`. (2) **Income curve**: the
Gilded earned ~25% less than the Hearth in minutes 4-6. Second Glutton, cheaper early units (undoes v0.25's +12% on them), `GILDED_RISE` 0.5 of
the Blight's gain per level, the Great Portal shoots (`GREAT_PORTAL.dmg`). With the breach reined in and none of this, the Gilded won 40% of games
under 25 minutes against the Hearth and 77% of 45+; now 65% and 31% of 35+. (3) Pair levers for Blight-Gilded: `undead.kin` (the clear one: 27 -> 45% in a
half batch, 29 -> 36% in full), `blight.day` 0.88 with `blight.lit` 0.6, `snow.bonus` 1. (4) `StarshardField.dropUnreachable` for "field N is not
fully reachable". (5) `lab.yml` has a `pairs` input. Numbers (Hearth beats Blight / Hearth beats Gilded / Blight beats Gilded), same maps: v0.26 56/47/27,
v0.27 45/57/39 (120-192 games each, both starts). `gilded.rise` is touchy: 1.0 gives Hearth-Gilded ~40, 0.4 ~67. No effect:
`zombify.join`, `fire.fades`, `taps.in=1.12`. /home/claude/tools: `curve.py` (income a minute, wins by length), `breach.py`, `kv.py`.

v0.28 (Dec 27 2026, AI games only). (1) **Tap roots**, the cause of the weak Blight: a Tap is paid only for crystals on creep, its circle is 8 blocks
round the Tap, and the AI places it up to 12 blocks from the core, so it reached ~42% of the field (`LVB FULL t=` lines now end in `taps reached/all`).
`Territory.rootOf`/`tap.roots`: half its creep comes up round the core, ~90% reached. Alone that took Blight-Gilded from 39 to 88%, so `TAP_PAY` 0.6.
(2) **Smite** (`Unit.SMITE` 1.5): the pairings form a loop (Hearth > Gilded > Blight > Hearth), so income and flat buffs only push it round; it takes
a rule that touches one pair. Hearth-Blight 30 -> 42%. (3) `gilded.rise` 0.6, `GILDED_YIELD` 1.02, `HEARTH_YIELD` 1.07. (4) AI: first Tap before 700 of
research (`needsFirstTap`), `ai.press` (hardly moves win rates). (5) Villagers turning followed the world's difficulty; now `turn.chance`. No effect on
Hearth-Blight, tried and dropped or left at the old value: `blight.lit` 0.45, Zombies +20% cost, `turn.chance` 0 to 0.5, `blight.helms` 0.8, and an
"Eclipse hurts lantern-lit buildings less" rule (reverted: it halved the damage and won no games; the Eclipse finishes games already won).
`Research.IRON_HELMS` comes within minutes, so `blight.day` hardly matters. Final check, seeds 401-408, 128 a pairing, both starts (Hearth beats
Blight / Hearth beats Gilded / Blight beats Gilded): v0.27 43/54/38, v0.28 44/47/52. Seeds used so far: up to 408.
`Building.demolish` left a cobblestone lump in 1 fallen wall of 4; two in one gap kept Hoglins out (self-test seed 7, snow). Walls leave none now.

v0.29 (Dec 27 2026, AI games only; ~3,300 games). (1) **Waypoint stall**, in `Unit.routeLeg` since v0.10: a unit may aim up to two waypoints ahead, but
`routeIdx` only advanced near the waypoint it counted from; having cut a corner, a unit was sent to where it stood, the pathfinder returned a
finished one-node path (`moveTo` false), and it sat out the `noPathStreak` back-off. ~950 stops a game (`LVB FULL STUCK`), ~430 on the same maps (520 on new ones); harvesters
standing 3.4 -> 1.6% of their time (2.2%); win rates unchanged (`route.skip=0` = old). Found with `LVB STUCK-TRACE` (a unit's last ten walking decisions,
`Unit.traceWalk`): read those first for walking bugs. Left: pits, ledges a horse can't take, and cocoa/bamboo/leaves on Natural forests.
`walk.air` (no path searches in mid-jump) is right but changed nothing measurable. (2) New lab knobs: `set.difficulty/day/forests/shards` (skirmish
choices by number), `SIDE.rush=200` (an AI that attacks from that second on with everything, no research), `gilded.last` (extra at Soul Valley).
v0.28 rules, 64 a pairing (Hearth>Blight / Hearth>Gilded / Blight>Gilded): Hard 44/58/58, short days 59/55/50, Natural forests 35/50/55, **Easy 87/73/38**
(Easy has no superweapons and slower building; the Easy Hearth is the hard one). Rushes: the Hearth's helps against the Blight (53) and costs it
against the Gilded (34); the Gilded's and the Blight's rushes lose more than they win; nobody collapses. No gain: `gilded.last` 0.4-0.8,
`BLIGHT.ai.army=3` with `ai.armyMax=16` (44/47/50, then 60/50/38). The Blight's army is worth ~530 for its first ten minutes against 1,100-1,400.
Final check, seeds 461-466, 96 a pairing, both starts: 53/51/49; all v0.29 games pooled (~160 a pairing, +-8) 49/49/47, all
v0.28 games pooled (250-320 a pairing, +-6) 48/49/48. Seeds used so far: up to 466. /home/claude/tools: `pool.py DIR` (both starts pooled), `stuck.py DIR VARIANT`.

v0.30 (Dec 27 2026, from Zac's v0.29 play: Blight units take damage at the start, the Blight is very weak early and the Hearth can win in the first
couple of minutes, but it gets wealthy late so not too much of a boost; a toast for each song). (1) The start damage was daylight on undead off the
creep (no creep yet): `Match.SUN_GRACE` 120 s, announced when it ends. (2) `blight.start` 3 (2 Zombies, 1 Skeleton), `HEART` attacks (8 dmg, 14 range,
20 ticks; `HEART.dmg=0` off). AI rushes now go for the yard (`HEARTH.rush=150,rush.size=12` masses up): Hearth wins before minute 15 4 -> 1 of 48, with a
trickling rush 4 -> 0 of 48. The AI can't win in 2-3 minutes as Zac did, so his play is the test. Ordinary games, same maps, 64 a pairing: without 52/-/31, with
57/-/36 (Hearth>Blight / Blight>Gilded), so no late gain; `taps.pay=0.55` on top went too far (69/-/28). (3) `MusicDirector.announceSong` +
`CommanderScreen.drawSong` (top right, 5 s), `Settings.songNames`; scene `06b_song_name`. (4) Easy: `Difficulty.incomeFor` (`easy.hearth` 0.5, `easy.gilded` 0.6;
Blight 0.7): 45/42/60 over ~95 games a pairing (was 87/73/38). Hearth alone down to 0.56 left the Gilded on top (68/31/25). Flake: the medic check on
a mountain-top base (seed 42). Seeds used so far: up to 513. /home/claude/tools: `early.py DIR VARIANT` (first minutes of Hearth-Blight).

v0.31 (Dec 28 2026; Zac on v0.29: hover info covers the button under the mouse, the build menu is cut off on a small screen). (1) `CommanderScreen.drawTooltip`
places by the hovered `Btn` (beside the sidebar, above the panel, next to the options; world tips above the mouse) and that button is outlined.
(2) `drawList`: rows scroll (`listFirst`, wheel over the list, bar) when they don't fit; the minimap never goes under 64. `panelH` grows with the rows
(a 4th row used to be left out). `SkirmishScreen` drops its explanations on a low screen so Start stays on it. Screenshot scenes 08c, 08d, 19-23:
`ClientShots.hover` pretends the mouse is over a `SpeedTest.spots` entry, `resize` makes an 854x480 window (427x240 GUI). (3) Walking: `nudge` (hop
off a snag after 1.5 s), waiting at a breach isn't stuck, `routeAim` (units swung between two waypoints), "close enough" after 3 failed searches
within 3.5 blocks. Stops a game 531 -> 454 -> (new maps) 480 -> 336. `/home/claude/tools/stops.py LOG...` sorts STUCK-TRACE lines by cause; left: floating
at a bank they can't climb, corners between buildings, bamboo.
v0.32 (Dec 28 2026). All games since v0.29 pooled (~500-620 a pairing, +-4; Hearth>Blight / Hearth>Gilded / Blight>Gilded): 56/46/39, so the 49/49/47
told to Zac for v0.29 flattered the Blight. `TAP_PAY` 0.66 with `GILDED_YIELD` 0.98: 50/53/49 over ~183 a pairing (seeds 551-566) against 60/43/37 for the old
rules. `BLIGHT.hp=1.06` instead: 47/42/39 (gilded 0.98), 58/56/50 (0.97). Lesson: 100-game answers move by 10 points; pool before reporting.
Hard 54/56/51 and Natural 48/59/49 (v0.30 rules). Seeds used so far: up to 566.

v0.33 (Dec 28 2026; Zac kept hitting the population limit, asked for more if it doesn't lag, maybe limits per unit type). `Faction.POP_CAP` 100 -> 200 (`pop.cap`).
`stress.yml` (`Match.stress`, knob `stress.ramp`) fills both armies to 100/150/200/300 and orders everybody at once every 20 s. Server ticks average 2-3 ms at 100,
3-6 at 200, 4-9 at 300 (50 allowed), but one order to an army cost 150-700 ms in one tick, all of it path searches, already at 100. `path.budget` (8 ms a tick, then units
wait their turn, a second at most): worst tick at 200 pop 191-360 -> 18-168 ms. Client with everything on screen (software rendering): 6 -> 5 -> 4 FPS at 100/200/300.
Per-type limits not built: the `pop` of a unit already does that job (Warden 6). The AI Hearth sat at the old limit in 4% of its minutes, the others under 0.5%.
Self-tests 5 of 6: seed 7 (2) failed the march check on a hilly map (two Lancers idle halfway, the Siege Golem killed; paths under 8 ms a tick then, so not the budget).
Balance check of the limit, seeds 571-576, both starts, ~47 a pairing (Hearth>Blight / Hearth>Gilded / Blight>Gilded): cap 100 38/56/60, cap 200 47/54/51: no clear
difference (+-14), nothing out of line. Seeds used so far: up to 576. Zac (Dec 28): "It's looking good"; asked whether multiplayer is in (no; offered 1v1 next).

v0.34 (Dec 28 2026): **one on one**. Server: `Lobby` (one lobby; actions `lobby_open/join/set/ready/leave`; its state goes to everyone as event `lobby`, a
"key=value;" string that ends in the MatchSettings; host = `settings.side()`, guest = `settings.opponent()`; any change un-readies both; stays open after a match).
`MatchManager.startVersus`, `Match.versus` and `names`; a side with a commander gets no AI, as before. Leaving = `leaveVersus` (the other side wins). A lost connection:
`lostPlayer` / `tickMissing` (pause, 5 minutes by the wall clock, `enterArena` again when they're back, 5 s, go on); `waitingForPlayer()` blocks P. Fabric's DISCONNECT event can
come from the network thread, so it goes through `server.execute`. Client: `ClientLobby`, `LobbyScreen extends SkirmishScreen`, `MatchView.enemyName/pauseNote/waiting`;
`ClientFog.hidden` hides the other commander's spectator body. `/lvb shards` and `/lvb time` do nothing in such a match. Not tested: a long match between two people, a real
home network, the 5 minutes running out. The two sides can't be the same faction (`Match.factions` is keyed by side).
Self-tests 4 of 6 on the shipped build (6 of 6 on the one before; only the two-client test changed in between): an Ember Glutton stuck on Natural forests (known), and the wall
check's three Hoglins (seed 7) ran off after something 22 blocks away and turned zombified before they reached the ring: a squad that leaves should be a skipped check, not a failure.

v0.35 (Dec 29 2026, from Zac's v0.34 play; ~2,000 lab games). (1) **Camera**: the server snapped back every commander who wasn't hosting ("moved too quickly", 250 times in 2 minutes).
`ServerGamePacketListenerMixin.shouldCheckPlayerMovement` is off for commanders; `versus.yml` fails on that log line now. (2) **AI habits** (`AiCommander.habit`, never on Easy): eco (field-side
Depots, up to 13 golems, building spots up to the goal: it only ever looked within 60 blocks of home, so the Blight had one Tap all game), mass (one army, sent by worth), mix (`smartWeight`). Tried, no gain, off:
tech first, retreat. The new AI beats the old 9 in 10 on equal terms. `ai.spread`: base layout random per match, no effect on strength. (3) **Difficulty**: Normal 0.6 income, Hard 0.8, Expert 1.0 (= what the lab, self-tests
and full games play), all speed 1. Old Normal was worth about 0.6 of the new AI, old Hard ~0.7. (4) **Blight**: `heart.flow` 2.5/s, `graves.free`, cheaper Zombies and Skeletons, GIANT, 9 research. Iron Golem's smite dropped.
(5) **Money**: `StarshardField.VALUE` 19, `TAP_PAY` 0.29, `HEARTH_YIELD` 1.13, `GILDED_YIELD` 1.4. (6) **Buildings**: `TOUGH` 1.7, +15% a level, towers +25% a level, superweapons x1.5 on buildings. Games 26-38 min (were 20-25).
Zac's Hearth opening (`HEARTH.zac=1`) won 88-100% against the old Blight, 8% of 12 now. Numbers on equal terms, both starts (Hearth>Blight / Hearth>Gilded / Blight>Gilded): 42% of 88 / 58% of 24 / 54% of 24. Games over 35 minutes
go to the Blight about 7 times in 10: the Hearth's golems die at its field Depots (10 -> 3 by minute 35, 38 lost in one game) while Taps need nobody. The AI doesn't guard them; look there first.
No clear gain for Hearth-Blight (32 games each): `smite` 1.75, `smite.golem` 1.25, more smite per level (dropped), `blight.lit` 0.5 (53% of 64 pooled: the first to try if the Blight is too strong). All even-looking balance figures before
v0.35 came from an AI that played the Hearth badly. `X.in` knobs multiply an income source called X: don't name a knob `heart.in`. Seeds used so far: up to 664. /home/claude/tools: `late.py` (both sides every 5 minutes), `habit.py`, `econ.py`.
(7) **Bamboo** (Zac gave up a match in it: nothing gets through and it can't be removed): `Forestry.clearThickets` takes bamboo, cactus and berry bushes off every battlefield whatever the Forests
setting, and huge mushrooms unless it's Natural. The survey took a stand for a cliff (93% walkable, 99% after). Test with `map.bamboo=1` (lab, full games, screenshots have a `tune` input). What still stops units in a jungle:
pits and ledges. Also fixed there: a unit a hair over the map's edge was ordered back every tick and never moved.
Self-tests 5 of 6 on the shipped build (6 of 6 on the one before; only the map-edge fix and screenshots changed): seed 7 (1), three Hoglins on a slope opened a 2-wide gap in a wall and then stood beside it
(`goal=-`, `noPath=3`) for the rest of the minute. Not chased; look at `Unit.atBreach` and the "close enough" rule if Zac sees big units stop at a gap. (Fixed in v0.36.)
Screenshots play the Blight against the Hearth now (`-Plvb.pair=`), with a Giant set by The Heart at 235 s.

v0.36 (Dec 29 2026, AI games only, ~3,000). v0.35's own numbers first, pooled over 609 games (Hearth>Blight / Hearth>Gilded / Blight>Gilded): 47/59/59, a game 23-52 minutes, median 34; the AI holds ~270 Starshard on average.
(1) **Giant** stopped 100-460 times a game: at scale 0.28 it was 1.008 wide (the pathfinder then wants 2 blocks, `Unit.wide()` said 1) and 3.4 tall. 0.245 = 0.88 x 2.9: stops down two thirds, win rates unchanged. New big units:
keep the width under 1.0 or over 1.1. (2) **Enderman**: vanilla `teleport()` fires in daylight and on any hit without a living attacker (our towers do magic damage), up to 64 blocks: `EndermanMixin` returns false in the arena. The class is
`monster.Enderman` in 26.3, not EnderMan. (3) `walk.stall`: a partial path that ends where the unit stands counted as a way, so it stood there forever (the Hoglins at the gap; `fight()` never calls `unstuck`). (4) `flee.safe`: harvesters ran to the
nearest Depot, the one being raided; now to `Match.safeDepot`. Hearth-Gilded went to ~72% with it, so `GILDED_YIELD` 1.4 -> 1.5 (1.55: 62/53/35, 1.7: 48/35/32). (5) Tried, off: `smart.wary` (harvesters keep away from soldiers: half as many die, but
the Hearth won 20% against 44%: hiding costs more than golems do), `smart.post`, `mass.near` 90. So golem losses are NOT why the Hearth fades late; that is still open (24% of Hearth-Blight games over 35 minutes).
Final check, seeds 689-692, both starts, ~96 a pairing (+-10): 55/59/45. Stops a game 386 -> 309. Self-tests 6 of 6, both two-player tests pass. Seeds used so far: up to 692. Pictures: scene 13a shows the Giant beside a Zombie by day.

v0.37 (Dec 29 2026, from Zac's v0.36 play). (1) **Orders**: "units seem locked on their task". `Match.handleAction` now ends in `Unit.heed(wasFighting)` for a person's orders: drops the old path, wall, failed-search waits and queue place;
`stepToward` while the path waits. The real cause, reproduced in the self-test (`selftestPullBack`, a pair by the old rules beside it): an idle unit attacks any enemy building in sight, so units pulled off a building walked back to it the moment they arrived.
`pulledBack` holds the spot until someone shoots them from further off or 5 s pass with no enemy unit or building in sight. AI orders don't use it. Also `CommanderScreen.buildingAt` now needs the mouse ray to meet the building's box: its screen rectangle took in open ground, so
"move there" could mean "attack that". (2) **Giant**: 475, 185 hp, 11.5 dmg, 20 s, after `Research.RAISE_GIANTS` (400, Caves; `Research.needed(type)` is general), one at the start (`blight.giant`). (3) **Superweapons**: enemy buildings lost within 45 s of a cast, 3,600 casts:
Lance 1.77, Wither 1.56, Eclipse 1.18. So the Eclipse kept its strength and got LONG_NIGHT (40 s of tearing, 3 minutes of dark) as the other two have an upgrade. The Wither roams (`witherAt`, `wither.roam`). (4) **Gilded ground**: touching is enough (`rack.touch`), own radius
half the size + 4, an apron in front of Bastions and Hoglin Pens (`Territory.apron`: the rally point used to lie outside the building's own ground). It lifted the Gilded ~11 points in both pairings. (5) **Mercenaries**: 375/450/900, waits 2/3/5 minutes per side and band
(`Sites.hireAgain`, `MatchView.mercWait`); outposts pay the Blight 1000. (6) **Walls**: the three-Hoglin failure was each breaking its own one-wide hole; `Match.wallBesideGap` makes them widen one. A half-way search that ends where the unit stands is no way either.
(7) `GILDED_YIELD` 1.46, `HEART_INCOME` 3. Same maps, ~70 a pairing (Hearth>Blight / Hearth>Gilded / Blight>Gilded): v0.36 rules 69/60/40, v0.37 before incomes 59/49/29. Final rules: 42/49/39 over ~71 (seeds 706-708);
with the batch at almost the same incomes (704-705: 50/58/61) 45/53/47 over ~118. Games over 35 minutes still go to the Blight against the Hearth (29% of 41). Seeds used so far: up to 708. Self-tests 5 of 6 on the shipped build: the order check called a Giant
in mid-jump up a ledge "not moving" (fixed after). `pulledBack` units fight what follows them within 9 blocks of their spot.
Build workflow inputs: `pair` (who plays the screenshot match) and `tune` (also for the self-tests: old behaviour as a control). `UNIT.cost` knobs are multipliers, not prices.

v0.38 (Dec 29 2026): **Beast Dens**. Offered a Trial Vault, Zac wanted something simpler that a stronger side can't use up: a den works like a village and gives its holder that side's animal (`Sites.denAnimal/denSeconds/denMax`, `tickDen`).
Wolf 60 s / 3 alive, Spider 40 s / 4, Hoglin 140 s / 2; the wait only runs while there's room, so a lost one takes the full time. No Starshard, no wild wolves; hoglins are `sheltered` there. `dressDen` shows the owner. All three AIs take one
at ~3 minutes and trade them all game (~14-19 changes of hands). Also: a village or den that changes hands forgets the last holder's units (they used to block the new holder's volunteers). `MatchView.SiteEntry.guards` is the wait for a den you hold.
Balance (Hearth>Blight / Hearth>Gilded / Blight>Gilded): dens off 48/60/50 (~47/47/116 games); as agreed with Zac (Spider 60 s, 3 alive) 53/61/33 (144/96/161): two hoglins beat three spiders. Spider 40 s with 4 alive: 42/54/43 over 96/48/93 (last batch,
seeds 720-722: 44/54/49); 30 s with 5: 36/-/49. Hoglin 180 s, or one at a time: no better. Seeds used so far: up to 722. Self-tests 5 of 6 on the shipped build (seed 7: a Lancer stuck crossing the map, known), both two-player tests pass. An earlier build failed the wall
check once: three Hoglins made two holes with a block between (78,130 and 132) and turned zombified before they widened one; `wallBesideGap` helps but isn't the whole answer. The pull-back check no longer counts a golem set down inside a building.
Den pictures: scenes 05z (unclaimed), 12z a/b (held). Seen so far: unclaimed and the Hearth's look, not yet the Blight's or the Gilded's.

v0.39 (Dec 30 2026, from Zac's v0.38 play). (1) **Orders, again**: he moves with **F**, which is attack-move; v0.37 only fixed right-click moves. A unit in a fight re-acquired the nearest enemy on the next tick and never left (reproduced: 0-3 blocks from the building 14 s later). `Unit.breakFrom`: an F order given
in a fight (`inCombat`, or `fight()` ran in the last 2 s) leaves it; `acquireAhead` only takes enemies nearer to the destination than to where the order was given and 3 blocks ahead; on arrival it holds like a pulled-back unit. `LivingEntityMixin`/`Shoulder`: for 3 s nobody can push such a unit aside (four golems jammed each other
in a gap). `selftestOrders` uses F now; in `selftestPullBack` one unit gets a move, one F, two the old rules. A pair that never moves there is the test building on a ledge or in a hillside. (2) **Dens** (`den.leash` 14): only animals within 14 blocks count. Hearth ~33 -> 40 animals a game, so the waits stayed (x1.25 made no difference).
(3) **Money. The AI's Hearth stopped at 13 golems; people don't.** `SIDE.boom` = most harvesters the AI grows to; with 24 golems and a third field early the Hearth beat the old Blight 62% of 48, at minute 10 earning 45% more. That is Zac's "blowout with 3 fields", and no earlier balance number could show it. The AI now plays that way (never on Easy).
Fixes: `Faction.HARVESTER_ROOM` 5 a Depot or Bastion Vault (the one that worked: 62% -> 54%), `Research.DEEP_ROOTS` (Taps x1.4 on ripe crystals, 400, level 0, not on greedy Taps), Copper Carts Iron/1000, `HEARTH_YIELD` 1.10, `GILDED_YIELD` 1.60 (the Gilded fell to 18% of 96 against the booming Hearth). More Heart income
(4 or 4.5 a second) also works against the Blight's poor start but overshoots (Hearth 38%). Greedy Roots was always a switch per Tap; the texts now say so. Zac doesn't want fields that run dry. (4) Giant's numbers restored, Raise Giants and the free one kept.
Numbers (Hearth>Blight / Hearth>Gilded / Blight>Gilded), seeds 735-738, both starts, 64 a pairing: `HEARTH_YIELD` 1.13 53/61/47, 1.08 39/56/46; shipped 1.10, in between, itself not run. Hearth>Blight over every 24-golem batch with Deep Roots 1.4 and 5 a Depot: 47% of 240. Seeds used so far: up to 738.
Self-tests 5 of 6 on the shipped build (6 of 6 on the one before): the den check looked 14 s after a den changed hands, the first animal takes 20 (fixed after). Both two-player tests pass. Two music commits from another session (batch 13, faction stingers) are in this build.

v0.40 (Dec 30 2026, ~1,000 lab games). Zac: whoever holds the middle field wins, he leans to removing it. **True**: 26 crystals at growth 0.15 = 3.9 against 3.5 for a side's other two together; 35% of all field income. Over 143 games of v0.39 its sole holder at minute 10 won 83% of 105 (85% of 27 with level scores), at 12 90%, at 15 92%;
it changed hands 0.7 times a game, never in 49%. At a home field's size (14, 0.11) the holder at minute 12 still won 75%. So it's gone (`middle.size` 0; the old map = `middle.size=26,home.size=14,village.size=18,hearth.yield=1.1,gilded.yield=1.6`). `LVB FULL FIELDS t=` logs what each side took from each field (0-1 home, 2-3 village, 4 middle);
`/home/claude/tools/middle.py DIR VARIANT` reads it. Just deleting it: Hearth>Blight 4% and 12%: at minute 10 it cost the Hearth 30% of its income, the Gilded ~25%, the Blight 7% (creep and The Heart need no field). So home 18, village 24 (the Gilded gain most: a third Vault), `HEARTH_YIELD` 1.25, `GILDED_YIELD` 1.50. The Gilded's yield is steep:
1.4 gave Hearth>Gilded 87, 1.55 46, 1.75 21 (Hearth 1.25-1.3). Final numbers, seeds 748-751, both starts, 62-64 a pairing (Hearth>Blight / Hearth>Gilded / Blight>Gilded): 53/58/45; with 1.55 50/46/32. Median game 38 minutes (was 29); the richer side at minute 10 wins 65% (was 78%). Peak armies the same. Seeds used so far: up to 751.
Self-tests 6 of 6 on the shipped build; both two-player tests pass (on the build before, which differs only in the Gilded's yield).

v0.41 (Dec 30 2026). (1) **Statues in a village**: `Sites.spawnDecor` stood three NoAI villagers in the square and swapped them for zombie villagers when the Blight took it; they look like units but can't be selected. `clearDecor` on capture for every side now; only an unclaimed village has them. Self-test `checkVillage` (scenery=0, made>0).
(2) Villages and dens share `tickGifts` / `waiting` / `gift` / `giftSeconds` / `giftMax` / `giftWait`; `village.leash` 16 (0 = old rule), 45 s for everybody, 3 waiting. The label counts down for both (`SiteEntry.guards`). ~36 -> 42-49 volunteers a game. Waits by worth (Militia 74 s, Zombie 36, Piglin 50) tilted it to the Blight: 29/46/54 over 48.
Balance (Hearth>Blight / Hearth>Gilded / Blight>Gilded): old rule 48/45/38 (48 a pairing), new rule 39/42/46 (112, seeds 752-758), with `HEARTH_YIELD` 1.30 67/56/46 (64). Shipped 1.27, in between, itself not run. Seeds used so far: up to 758.
Self-tests 6 of 6 on the shipped build. An earlier one failed the order check: an Iron Golem had dropped 9 blocks into a hole in a desert (`below=sandstone`, y 63 against 72) and couldn't get out in 16 s; pits are still what stops units (`unstuck`'s hop reaches 12 up, but comes late).

v0.42 (Jan 1 2027, from Zac's v0.41 play: "break a depot, they don't replace it", never Redstone on Normal, Normal too easy, a cap and counter for golems, weak Braziers). (1) **Depots**: `fieldPylons` was counted once for the whole match, so a pylon line built twice hit the limit of 6 and the field stayed
blocked. `harvestBroken/depotLost/sellForDepot` (knob `ai.rebuild`). `raze=600` knocks every Depot and Vault down at that second, `/home/claude/tools/raze.py` reads it: rebuilt in 4 of 8 games before, 8 of 8 now (0.3 minutes). (2) **Levels**: among equals the AI climbed fine; against a richer side it never did, which no even game could show.
Test with `HEARTH.income=0.85,BLIGHT.income=1.15,NETHER.income=1.15` (a good player). Its army never reached what it wanted before saving, and research ate the money for the Golem Forge. `keyBuilding`, `overdue` (`ai.climb` 90 s). Iron 2 -> 21 of 24 games, Redstone 1 -> 14, game 24 -> 34 minutes (`levels.py`).
(3) **Difficulty** names moved up; HARD is equal terms and the lab's default (`set.difficulty=2`), no more EASY special cases, tricks or superweapon flags. (4) `Faction.roomEach(side)` 7 / 5, sidebar counter, `Match.tellHarvestersLost`. (5) Brazier 8 damage, rods +3.
(6) **Balance**: the climbing AI gets the Blight to Deep Dark at minute 10 (was 19), and there ~30 Giants a game killed 95 Hearth units: Hearth>Blight fell to ~24%. Taps -9%, Deep Dark at 3200, a smaller Deep Dark step, `blight.lit` 0.5, smite 1.75: nothing. `giant.bane` 2 (Iron and Siege Golems): 45% of 40. Mistake on the way: two batches
used `deep.cost`, which is the price of Deep Roots: **grep a knob's name before adding it**. Final (Hearth>Blight / Hearth>Gilded / Blight>Gilded), seeds 779-781, both starts, ~47 a pairing: `GILDED_YIELD` 1.5 49/68/52, 1.55 38/50/50 (shipped; Hearth-Blight has the same rules in both: 43% of 94). Median game ~41 minutes. Seeds used so far: up to 781.
The wall check's Hoglins no longer turn zombified (`Unit.testNoTurn`).

v0.43 (Jan 2 2027, ~2,300 lab games on his "play a bunch of games"). v0.42's rules first, 96 a pairing (Hearth>Blight / Hearth>Gilded / Blight>Gilded): 42/51/40, median 33-38 minutes. Income steps are clean: a side at 85% wins ~20-38%, at 70% ~5-12%, at 120% ~85%. (1) **Placing** (Zac): `CommanderScreen` keeps Mode.PLACE until event `placed`;
the outline asks the server (`place_check` -> event `placeable`, ten times a second at most) because `clientValid` knew nothing of creep, netherrack, slopes, water, sites or unpowered pylons; event `again` puts Storm Call / Portal Breach back in hand when only the spot was wrong. `speedtest.yml` tests it (pictures: branch `speed-screens`; it plays the Hearth now).
(2) **AI superweapon**: `nextBuilding` returned it first at the top level and nothing else was built until 2500 lay there, which soldiers never allowed: fired in 17-24% of Hearth games. `superFund` (`ai.super` 8 a second). (3) `manageOnward` (attackers stood where their first target fell: 8-14 minutes from a beaten army to the end, now 4-8), `finishing` (`ai.finish` 2).
Each habit alone against the old AI: 45 of 96 wins against 48, so no stronger, no weaker. `own(key)` = a knob for one side. `ai.onwardEdge` 0.8 fed armies in piecemeal (peak 45 -> 30), 1.5 shipped. (4) `richest`: the Lance and the Wither always aimed at the other superweapon (370 shots, 15 kills).
(5) **Whoever fires first won 88% of 187**, also from behind (24 of 34). Less building damage (`super.bld` 1) did little; `super.charge` 360 (was 240): from behind 47%. With it Hearth>Blight 28% of 143 -> ~40% of 144. The Countdown piece waits for the last 4 minutes by itself. `HEARTH_YIELD` 1.25, `GILDED_YIELD` 1.43.
Final, seeds 809-811, both starts, 48 a pairing: 33/58/40. `GHAST.cost` 1.25: no clear difference (Ghasts do ~20,000 building damage a game against the Blight, its worst problem). Duels: the Warden is the best unit per Starshard (+0.5 to +0.8), yet the AI raises 0.4 a game. The Hearth loses 43 golems a game.
Tools: `review.py DIR V,V` (every unit, upgrade, spending), `flow.py` (when games are decided), `first.py` (first superweapon). Wall check: the v0.42 music build had three Hoglins standing at a ring for a minute, 0 blocks broken; `wall.loops=1` (build input `tune`) repeats it on random spots: 51 passes, 0 failures; `Unit.wallDiag` is printed if it happens again.
Self-tests 5 of 6 (a Cave Spider in spruce leaves, known), both two-player tests pass. Seeds used so far: up to 811.

ROADMAP (decided with Zac, Dec 2026; in the design doc's Roadmap section):
1. Speed slider + pause + no weather (done, v0.14).
2. (done, v0.15) Tech levels (Hearth: Wood, Stone, Iron, Redstone at the Town Hall; Blight: Surface, Caves, Deep Dark at the Heart;
   2-3 research upgrades per level) plus missing units: camels, skeleton horsemen, charged creepers, redstone engine.
3. (first pass done, v0.16) The Nether as a third faction (no doctrines, ever; no mobs shared between factions; 1v1 in any pairing). Roster:
   Piglin, Piglin Brute, Hoglin, Wither Skeleton, Blaze, Ghast, Magma Cube, Strider; superweapon the Wither;
   netherrack/fire territory from portals, portal network, ignores day/night, hurt by water/rain, piglins/hoglins
   zombify off netherrack. Faction name and game name still open (ideas: the Pyre/Cinder/Brimstone; Starshard Wars).
   Hearth water kit (proposed): Snow Golems vs fire mobs, Cleric splash water, Well/Water Tower vs netherrack, moats,
   a Rainstorm power at the top tech level (rain only when called); fire burns wooden Hearth buildings.
4. (done, v0.34) Player vs player 1v1. Three-way matches: not planned.
Balance judgement waits until 2 and 3 are in.

Zac's third try (v0.12 final): smooth now. Matches run 45-90 min, not 20-25 (30 min in, not halfway). Reported spinning
units and Lancers stuck (v0.13), units vanishing when zoomed out (v0.13), Eclipse killing Hearth units invisibly
(v0.13). Hero mode is OUT (the player is the commander). Before judging balance he wants every planned unit, building
and weapon added, and the faction plans (doctrines, the Nether) settled, since they could change what exists.

Zac's second try (v0.12 first build): much laggier in a snowy taiga, golems jumping, barely able to quit. Causes found:
felling ran while he was in the arena (fixed: enterArena), and the commander view's drawing (fixed: clipped run lines,
cached shroud). Needs his confirmation.

Zac's first hands-on (v0.11, ~10 min): sites liked. Reported: lag/freezes and flickering leaves (fixed in v0.12, needs
his confirmation on his machine), units stuck on trees (Thinned forests + wide routes), cancel restarting the build
bar (fixed), Normal first attack too early (now 5:00).

Music status (Dec 18 2026): Zac has music download **1.2.0** (120 MB jar, not in git: rebuild with
`tools/music/render_all.sh 1.2.0`, about an hour, or `package_pack.py 1.2.0` when `out/` is rendered): 32 day tracks
(4 layered: Sculkwake, Kiln, Mycelium, Molten), 11 night, Countdown, 3 + 3 Nether stingers, 5 + 3 Nether cues.
`tools/music/album.py` builds the whole score as a tagged MP3 album zip for listening. Zac's soundtrack sheet (Claude
Sheet "Light vs Blight soundtrack", https://claude.ai/artifact/18PFToHQ6T6akKjXdCnWGU) lists every piece. Track ids in `package_pack.py` must match `MusicDirector`'s lists. CI has no sound device, so the music has
never been heard in-game by Claude: Zac's ears are the test (cue loudness, duck depth, fades). The style brief and
what Zac passed on are in `tools/music/README.md` (serious, minor-key, C&C sounds with a C418 feel; no chimes, nothing
cheerful/bouncy/adventure-like). Batch 6 (`tracks6.py`, ten Nether tracks) was passed on; Zac liked the four direction sketches
(`sketches_nether.py`), the doom one most. Batch 7 (`tracks7.py`, Dec 2026): five heavier Nether tracks (4 day, 1 night), all kept,
wired into `package_pack.py`/`render_all.sh`/`MusicDirector`. Batch 8 (`tracks8.py`): batch 6
re-scored; Brimstone and Bastion kept. Nether reference is C&C in general (balanced with the score's C418 /
dark alien feel), heavier and more militant; not slow, not one treatment for all. The final Nether set (15 tracks from
batches 7-10, Basalt undecided) is in music 1.2.0. Countdown now plays once per match.
Nether stingers and Wither/Rainstorm cues (`tracks11.py`) are picked by faction in `MusicDirector` (MatchView now carries
`enemySide` and `rainstorms`); see tools/music/README.md;
Dec 29 2026 (music thread): every faction has its own stingers, superweapon cues and power warning (`tracks12.py`;
`MusicDirector.factionVersion/superCue/powerCue`, `Faction.powersAgainst` -> `MatchView.powersAgainst`, raised when an enemy
Rainstorm, Portal Breach or a seen Storm Call hits that side), Basalt wired, batch 13 (`tracks13.py`): 9 of 12 kept (Jan 1 2027); all in music
**1.3.0** (Zac's current download once he installs it), the shared sounds are the fallback. `MusicDirector.refill` skips tracks the installed download lacks. Possible next music work: custom sound effects (game sounds are still vanilla; the
airship's are vanilla sounds behind our own events), an own-faction-only music option, a smaller download (q3 Vorbis).

Open / next candidates (ask Zac which he wants):
- Sites need Zac's hands-on feel: capture times (village 20 s, outpost 15 s, den 6 s), village income (1/s), merc
  prices and the 3-minute contract are first guesses. Ideas not built: recruitable neutral animals besides wolves
  (bees), a village producing Militia directly, creep spreading from an infected village.
- Harvest stalls: before v0.10 some worlds had golems that never delivered (field in a valley, straight legs couldn't
  get there). Routing fixed the cases seen; if `deliveries` is low on a map again, read the golem `goal/route/stuck` diag.
- Self-test flakes: a test Lancer once spawned a block above the ground (`below=air`) and never moved (seed 1234);
  another stuck near its start (seed 7, v0.18). Neither reproduced.
- Balance (v0.18 AI-vs-AI): all pairings within ~1.25 to 1 in the last run; earlier runs swung 0.6 to 3.8. Single runs
  are noisy. Zac judges balance by playing.
- Planned and unbuilt: moats. Built since this list was written: the Nether, the Wither
  superweapon, research (26 upgrades). Dropped: doctrines (never), Hero mode.
- Fog overlay uses a flat ground plane, so its edge drifts a few blocks on steep hills.
- Zac hasn't yet hands-on tested the v0.4+ units (Siege Golem, Lancer, Airship, Phantom, Web Nest).

## Conventions

- Commit to `main` with a descriptive message; end commits with the attribution lines the session provides.
- Report to Zac in plain language: what changed, what to try, the run link for the jar. He tests in batches.
- When the self-test fails on a new map, add diagnostics first (the `LVB AI:` / `LVB STATUS` style), read the
  logs, then fix the cause; world seeds differ per run, so map-specific bugs show up as one failing seed.
- Test-only units (march, medic checks) must leave after their check (`mob.discard()`), or they fight in the AI match
  and skew the scores. Site test squads use `aiIgnore`.
- When shipping a version: README "Version history" line, design doc "Added in vX" table, and a paragraph in
  "History by version" here; update "Start here" (version, run id, doc rev, what's waiting for Zac).
