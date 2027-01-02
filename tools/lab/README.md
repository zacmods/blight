# Balance lab

Plays many whole AI-vs-AI games with one rule or number changed, so a change can be judged on win rates.

## Run a batch

    gh workflow run lab.yml -R zacmods/blight --ref main -f seeds='[1,2,3]' -f games=8 \
      -f variants='[{"name":"base","tune":""},{"name":"nether115","tune":"NETHER.in=1.15"}]'

One job per variant and seed. Each job plays all three pairings side by side, `games` games each. A seed gives the same
maps to every variant. Games run at 10-20 times real time; 12-15 jobs take about 40-60 minutes. Always include a
control on the same build.

    python3 tools/lab/lab.py fetch RUN_ID DIR
    python3 tools/lab/lab.py table DIR [DIR ...]
    python3 tools/lab/lab.py trades DIR [VARIANT]

`table`: win rates per pairing, length, comebacks (the winner's score was once under 75% of the enemy's after minute 5),
peak army, and tilt (average distance of the three win rates from 50%). `trades`: Starshard killed per Starshard lost,
by unit. Games under 4 minutes are left out as bad maps (this also hides real rushes: check the count).

## How far to trust a number

24 games a pairing (3 seeds x 8) has a standard error of about 10 points, so 50% and 65% can't be told apart. Use it to
throw ideas out. If you try many variants, the best one is partly lucky: confirm it on **new seeds** with its own
control before shipping (48+ games a pairing, about 7 points). The AI plays both sides, so this measures the AI's use
of a kit, not a person's.

## Knobs (`-Dlvb.tune=key=value,...`; empty means the shipped game)

| Key | Meaning |
| --- | --- |
| `UNIT.cost/hp/dmg/time`, `SIDE.cost/...`, `units.cost/...` | multipliers for one unit, one side, everyone |
| `NAME.cost/hp/dmg`, `SIDE.bld.*`, `bld.cost/hp`, `tower.dmg` | the same for buildings |
| `tower.level` | tower damage growth per tech level (0.25 = +25% a level) |
| `taps.in`, `harvest.in`, `creep.in`, `village.in`, `SIDE.in`, ... | income multipliers by source or side |
| `bounty.all`, `salvage`, `siege`, `home.dmg`, `creep.cap` | fight and economy rules |
| `zombify.extra`, `zombify.rage` | extra seconds before turning; 1 = the clock stops while they fight (tried, no effect) |
| `glutton.carry` | crystals a trip (5; 6 in v0.23, 8 before) |
| `SIDE.siege`, `horde.noslow`, `ai.repair`, `repair.rate` | building damage by side; undead not slowed; AI repairs; health a second |
| `eclipse.new/bld/unit/radius`, `warden.boom/boomwait/boomdmg/boombld/sweep` | the v0.24 Eclipse and Warden |
| `ai.sites`, `walls.all`, `eclipse.pulses`, `hearth.yield` | 0 = the Gilded AI of v0.24 at villages; 1 = units attack every wall block (v0.24); Eclipse pulses (15, two seconds apart); Starshard per crystal for the Hearth (1.07) |
| `breach.clear/warn/flow/first/home/cool` | Portal Breach: blocks from enemy buildings (18), warning (8 s), ticks between units (15), first one after the Fortress (120 s), home bonus (0), cooldown (360 s) |
| `gilded.glutton2`, `gilded.rise` | second starting Glutton (1); share of the Blight's per-level gain (0.6) |
| `undead.kin`, `blight.day`, `blight.lit`, `snow.bonus` | turned piglins leave the Blight alone (1); Blight damage by day (0.88) and under Hearth light (0.6); Snow Golem against the Gilded (1); `zombify.join`, `fire.fades`: off, no effect |
| `tap.roots`, `taps.pay`, `smite`, `gilded.yield` | Tap roots round the core (8 blocks; 0 = v0.27); pay per crystal (0.66); Militia, Crossbowmen and Iron Golems against undead (1.5); Starshard per crystal for the Gilded (0.98) |
| `ai.tapfirst`, `ai.press`, `ai.pressEdge` | 0 = research before the first Tap (v0.27); quiet minutes before a stronger army attacks anyway (4, 0 = never); how much stronger (1.2) |
| `turn.chance`, `blight.helms` | villagers rising as zombies (0.5; no effect on win rates); Blight damage by day with Iron Helms (1; no effect) |
| `set.difficulty`, `set.day`, `set.forests`, `set.shards` | the skirmish screen's choices by number: 0 Easy (AI income 0.7), 1 Normal (0.85), 2 Hard (equal terms: the default here), 3 Expert (1.2). Before v0.42 equal terms was 3, Short/Normal/Long, Thinned/Natural/Cleared, starting Starshard |
| `HEARTH.rush` (any side) | that side's AI attacks from this second on with everything and skips research for 10 minutes (0 = off) |
| `rush.size` | how many soldiers a rushing AI waits for (6) |
| `blight.start`, `sun.grace`, `HEART.dmg` | extra Blight units at the start (3); seconds before daylight hurts undead (120); The Heart's attack (0 = none) |
| `SIDE.income` | multiplies one side's income: `HEARTH.income=0.85,BLIGHT.income=1.15` is about what the AI meets against a good player |
| `walk.nudge`, `route.keep` | 0 = no hop off snags and no quiet waiting at a breach; 0 = pick waypoints afresh at every step (both before v0.31) |
| `pop.cap`, `path.budget`, `stress.ramp` | population limit a side (200); ms a tick may spend on path searches before other units wait their turn (8; 0 = no limit); 1 = the army-size test of `stress.yml` |
| `route.skip`, `walk.air` | 0 = the old waypoint counting and mid-jump path searches (before v0.29) |
| `gilded.last` | extra for the Gilded at their last level, as a share of one Blight level (0) |
| `den.on`, `den.wait`, `SIDE.den`, `SIDE.denmax` | 0 = Beast Dens give nothing and the AI ignores them; multipliers on the wait between animals, for all or one side (60 / 40 / 140 s); how many can be alive at once (3 / 4 / 2) |
| `SIDE.boom`, `golem.room`, `deep.roots`, `deep.cost`, `carts.level`, `carts.cost`, `den.leash`, `order.break` | v0.39: most harvesters the AI grows to (24; 0 = the old habit), golems a Depot keeps (7 since v0.42; 0 = any number; `glutton.room` 5 for Vaults), what Deep Roots multiplies a Tap by and its price, Copper Carts' level and price, how near an animal counts against its den (0 = everywhere), 0 = F mid-fight goes on fighting |
| `middle.size`, `middle.growth`, `home.size`, `village.size` | crystals in each field and how fast the middle one grows. v0.40: 0 / - / 18 / 24; before: 26 / 0.15 / 14 / 18. `/home/claude/tools/middle.py DIR VARIANT` reads who mined it (`LVB FULL FIELDS`) |
| `ai.rebuild`, `ai.climb` (`SIDE.climb`), `raze` | v0.42: 0 = the AI doesn't go back for lost Depots and Vaults; seconds after a level's time from which it saves for it whatever the enemy's army (90; -1 = never); at that second every Depot and Vault falls (`/home/claude/tools/raze.py` reads how it recovers) |
| `ai.super`, `ai.onward`, `ai.onwardEdge`, `ai.finish`, `ai.aim` (the first four also `SIDE.ai.super` ...) | v0.43: Starshard a second put aside for the superweapon (8; 0 = the old way, which mostly never built it); attackers go on to the next building (1) where they're this much stronger (1.5); how many times the enemy's army ours must be worth to go for the kill (2); superweapon aimed at the richest cluster (1) |
| `super.charge` | seconds a superweapon charges (360; 240 before v0.43). `/home/claude/tools/first.py` tells how often the first to fire wins |
| `giant.bane`, `deepdark.cost`, `deepdark.rise` | v0.42: Iron and Siege Golems against Giants (2); price of Deep Dark (2000; no effect on win rates) and how much of its step the Blight gets (1). `deep.cost` is the price of Deep Roots, not of Deep Dark |
| `village.leash`, `SIDE.village` | v0.41: how near a volunteer counts against its village (16; 0 = everywhere, the old rule); multiplier on the 45 s between volunteers for one side |
| `map.swap`, `map.fair`, `ai.depot` | 1 = swap the two bases (the first side always starts in the west otherwise: check both); 0 = home fields placed from the middle of the map (v0.25); 0 = the AI's first Depot anywhere round its base (v0.25) |
| `creeper.smart`, `creeper.blast`, `golem.sweep`, `zombify.creep` | 0 = creepers go for soldiers (v0.25); building damage (320); share of an Iron Golem's hit on those beside its target (0, no gain); how much faster piglins turn on creep (1, no effect) |
| `smart.eco/mass/mix/tech/fight` (`SIDE.smart.*`) | v0.35 AI habits: field Depots and more harvesters (1), one army by worth (1), counter-picking (1), level first (0, no gain), retreat (0, no gain) |
| `mass.base`, `mass.rise`, `mass.army` | army worth the AI waits for (500), more each minute (170), and how much stronger than the enemy (1.2) |
| `SIDE.zac=1` | Zac's Hearth opening: Windmill, Depot, golem, Copper Carts, Depot by the field, then Iron Golems |
| `smart.wary`, `smart.post`, `mass.near` | tried in v0.36: AI harvesters keep away from soldiers (0: halves their losses and loses the game), army stands at the outer Depot (0, no gain), how far around the target the AI counts defenders (40; 90 no clear gain) |
| `order.heed` | 0 = a person's orders are taken up like the AI's (before v0.37); AI games don't use it |
| `giant.step`, `blight.giant` | 0 = Giants come with Caves, without the Raise Giants upgrade; Giants the Blight starts with (1) |
| `rack.touch`, `rack.margin`, `rack.apron` | Gilded buildings need only touch netherrack (1); how far their own reaches past the walls (4, was 2); the patch in front of Bastions and Hoglin Pens (7, was 0) |
| `merc.wait`, `outpost.feast`, `wither.roam` | mercenary waits (x1); what consuming an outpost pays (1000); how far the Wither roams (7) |
| `flee.safe`, `walk.stall`, `giant.scale` | 0 = harvesters flee to the nearest Depot even if it is the one raided; 0 = a path ending where the unit stands counts as a way; the Giant's size (0.245, was 0.28) |
| `ai.spread` | base layout from huddled (0) to spread (1); random for each match otherwise |
| `crystal`, `heart.flow`, `graves.free`, `graves.army` | Starshard a crystal (19); The Heart's own a second (3); seconds per free Zombie (25) while the army is under 12 |
| `giant.level`, `carts.level` | tech level of the Giant (1) and of Copper Carts (1) |
| `smite.golem`, `gold.bite` | Iron Golems against undead (1); piglins and hoglins against undead (1.25) |
| `bld.tough`, `bld.level`, `super.bld` | building health (1.7), more per level (0.15), superweapon damage to buildings (1.5) |
| `harvest.rescue` | 0 = wedged harvesters are not rescued (before v0.23) |
| `ai.army`, `ai.armyMax`, `ai.hold`, `ai.recall`, `ai.save` | AI habits (`SIDE.ai.army`, `SIDE.ai.save` for one side) |
