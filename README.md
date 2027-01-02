# Shardfall (v0.43)

A Command & Conquer-style RTS mode for Minecraft Java 26.3 (Fabric).
Command the Hearth (villagers, golems, light), the Blight (hostile mobs, creep) or the Gilded (piglins, fire,
netherrack) from above, against the AI playing either of the others, or one on one against another person.

## Build

Requirements: **JDK 25** (Minecraft 26.3 needs Java 25).

```
./gradlew build          # Windows: gradlew.bat build
```

The mod jar ends up in `build/libs/shardfall-0.37.0.jar`. Drop it into your `mods` folder next to Fabric API (0.169.0+26.3 or newer) and Fabric Loader 0.20.1+.

To test straight from the dev environment: `./gradlew runClient`.

Versions live in `gradle.properties`. They match Fabric's official example mod for 26.3.

## Play

1. Open any world (creative or survival, cheats don't matter).
2. Press **K** (or run `/lvb skirmish`) to open the skirmish setup, choose your side, your opponent and the AI's
   difficulty, and click **Start**. `/lvb skirmish hearth` (or `blight`, `gilded`) skips the screen and starts against a
   Normal AI.
3. You're moved to a fresh battlefield in a separate arena dimension; your world isn't touched.
   The first match takes 10-60 seconds while the battlefield generates.
4. When it's ready, select your Llama Caravan (Hearth), Rift Seed (Blight) or Ember Core (Gilded) and press **G** to deploy.
5. Build up, harvest Starshard (the golden crystals), and destroy the enemy's base.
6. When the match ends (or with `/lvb leave`) you're sent back where you were, in your old game mode.

### One on one, against another person

Both players need the same version of Shardfall (and Fabric API), and a Minecraft account each.

1. One of you opens a world, presses **K** and clicks **Two players**. That opens a lobby. (`/lvb versus` does the same.)
2. On a home network: press **Esc** twice and choose **Open to LAN**. The other player finds the world under Multiplayer.
   On a server with the mod, just both join it.
3. The other player presses **K** and clicks **Join**. The host picks the map settings; each of you picks a faction (not the same one).
4. When both click **Ready**, the match starts.

- Either player can pause and resume, and change the game speed; the other one is told.
- Leaving the match is giving up: the other player wins.
- If someone loses connection, the match pauses and waits up to 5 minutes for them. They join the world again and carry on
  where they were. If they don't come back, or you leave while waiting, you win.
- The lobby stays open after the match: **K** brings it back for another round.
- Whoever opened the world has to keep playing: closing it ends the match.

### Controls (commander view)

| Input | Action |
| --- | --- |
| WASD / arrows / screen edges | Pan |
| Scroll | Zoom |
| Q / E | Rotate 90 degrees |
| Left-click / drag | Select (double-click selects all of a type on screen, Shift adds) |
| Right-click | Move, attack, harvest (Copper Golems on a field), repair (Engineers on your building), stay with and tend one of your units (Clerics or Engineers selected, right-click it), set rally point (building selected) |
| F | Attack-move: go there and fight what stands ahead. Given in the middle of a fight, your units leave that fight first |
| X | Stop |
| R | Repair the selected building for Starshard (again to stop); with no building selected, repair everything damaged |
| G | Deploy Caravan / Rift Seed |
| H | Copper Golems: back to harvesting |
| Ctrl+1-9 / 1-9 | Set / recall control group (press twice to centre) |
| Space | Jump to your base |
| Backspace | Jump to the last attack alert |
| Tab | Switch sidebar between Structures and Units |
| Lock gate (gate selected) | Keeps a gate shut even for your own units |
| L / U | Airship selected: load nearby infantry / unload. Infantry selected: walk to the nearest airship and board |
| Right-click your airship | Selected infantry walk over and board it |
| V | See-through trees: only over your units, buildings and the cursor (default), all trees near the camera, or off. If it stutters on your computer, turn it off |
| [ / ] | Nudge the click-picking FOV correction if clicks land off-target |
| O (or the ⚙ next to your faction name) | Options: music and other settings |
| Esc | Cancel / deselect / close the options or the commander view (K reopens it) |
| K (outside a match) | Skirmish setup |
| P | Pause / resume the match |
| - and = | Slower / faster game speed, a quarter step at a time |

A move order is obeyed at once, even in the middle of a fight (v0.37), and units pulled back that way hold their new spot: they hit what comes
close, and only go after the enemy again when shot at from further off, or once none has been in sight for five seconds. Attack-move (F) pulls units out of a fight the same way, but they stop for enemies nearer to where you sent them. To send them back in, attack-move onto the enemy or right-click a target.

Sidebar: left-click a structure to start building it; when it says READY, click it again and place it on the map. The outline is green where it may stand; where it may not, it's red and says why, and the structure stays in your hand until it stands (right-click or Esc puts it back).
Units: left-click to queue (Shift for 5), right-click to cancel.

### Skirmish setup

Press **K** outside a match (or run `/lvb skirmish`). Left-click a setting for the next choice, right-click to go back;
your last setup is remembered.

| Setting | Choices |
| --- | --- |
| Play as | The Hearth, the Blight or the Gilded |
| Against | Either of the other two (the AI plays it) |
| AI difficulty | Easy, Normal, Hard, Expert (below) |
| Day and night | Short (about 5 min of day, 4 of night), Normal (10 and 8, as in vanilla), Long (15 and 12) |
| Starting Starshard | 1000, 2000 or 5000 for both sides |
| Fog of war | On or off |
| Game speed | A slider from half speed to double (0.5x to 2x); change it during the match in the options (O) |
| Forests | Thinned (default: about a third of the trees stay, none right around bases, fields and sites), Natural (as Minecraft made them) or Cleared (no trees). Bamboo, cactus and berry bushes are always cleared |

| AI difficulty | Easy | Normal | Hard | Expert |
| --- | --- | --- | --- | --- |
| AI income, compared with yours | 70% | 85% | the same | 120% |
| First attack | after 5 minutes | after 4 minutes | after 3.5 minutes | after 3 minutes |
| Pause between attacks | 60 s | 45 s | 45 s | 30 s |

Every level plays the whole game: it expands to the fields, saves up one army and goes when it's worth more than yours, builds
superweapons, raids and hires mercenaries. **Hard** plays by exactly your rules; **Expert** earns more than you. (Before v0.42 these were
called Normal, Hard and Expert; the old Easy is gone.) Each AI also lays out its base differently
from match to match, anywhere from huddled round the main building to spread over all its ground.

Your own side always plays by the normal rules.

### The map: fields and neutral sites

Every battlefield is laid out the same way, mirrored through its centre so neither side gets the better half:

- **Home field** (18 crystals) near each base.
- **A village** out on each side's flank, with a 24-crystal field beside it.
- **No field in the middle:** each side has two of its own. To get a third you have to take one of the enemy's.
- **A pillager outpost** on each half, and **a Beast Den** on each far flank.

Sites are claimed by **holding the ground**: have units inside the ring around the site and none of the enemy's,
and a bar fills (about 20 seconds for a village with one unit; more units go faster, up to 1.6x). If both sides are
in the ring it's contested and nothing moves. Harvesters, transports and flyers don't count (flyers
on purpose: taking ground takes boots).

| Site | Hearth | Blight |
| --- | --- | --- |
| Village | Recruit it: +1 Starshard a second, light that stops the creep, and Militia volunteers until 3 are waiting there | Infect it: +1 Starshard a second, and zombies rise there until 3 are waiting |
| Taking it back | Curing an infected village needs a Cleric among your units in the ring | Just hold the ground |
| Pillager outpost | The raiders keep to themselves. Walk any unit within about 16 blocks to talk to them; then hire a band in the Units tab (3 Pillagers 375, 2 Vindicators 450, a Ravager 900; each band can be hired again 2, 3 and 5 minutes later), click its target on the map, and it marches from the outpost and fights for you for 3 minutes | They won't deal with the Blight. Hold the ground around the tower (about 12 seconds) to consume it: the raiders are gone and their Starshard is yours (+1000) |
| Attacking an outpost | Hurt one raider and its 3 pillagers and 2 vindicators fight you (and won't sell to you again). Beat them all for their Starshard (+500, or +1000 for the Blight); the outpost is then a ruin with nothing left to hire | Same, if you attack instead of consuming |
| Beast Den | Hold it for about 8 seconds: a Wolf every minute, until 3 are waiting there | The same: a Spider every 40 seconds, until 4 are waiting there |

The **Gilded** hold villages (piglins) and dens (a Hoglin every 2:20, until 2 are waiting there) the same way, and theirs don't turn while they
stay there. A den pays no Starshard and is never used up: take it from the other side and it makes your animals instead.
The units it already gave them stay theirs.

Hover a site's name for a reminder. The AI goes for sites too: it sends squads to villages and dens, the
Hearth AI talks to outposts and hires bands there, and the Blight AI consumes them.

### Tech levels (v0.15)

Your main building climbs a ladder: select the **Town Hall** (Hearth: Wood, Stone, Iron, Redstone) or **the Heart**
(Blight: Surface, Caves, Deep Dark) and click **Upgrade**. Each level needs one building of the level you're on, costs
Starshard and takes a while; the main building trains nothing meanwhile (cancel for a full refund). Your level shows
under your Starshard.

| Level | Needs | Cost | Unlocks | Every unit |
| --- | --- | --- | --- | --- |
| Hearth Stone | Militia Hall | 600, 45 s | Stables, Lantern Tower, Golem Forge; Clerics, Lancers, Snow Golems | +15% health, +10% damage |
| Hearth Iron | Golem Forge | 1200, 60 s | Ghast Dock; Iron and Siege Golems, Camel Riders | +30%, +20% |
| Hearth Redstone | Ghast Dock or Stables | 2000, 90 s | Redstone Engine, Beacon Lance | +45%, +30% |
| Blight Caves | Brood Nest | 900, 60 s | Web Nest, Coven (Witches, Endermen, Phantoms); Skeleton Horsemen, Giants (after an upgrade); Storm Call | +22%, +15% |
| Blight Deep Dark | Coven | 2000, 90 s | Deep Shrieker (Warden), Eclipse Altar | +44%, +30% |

Units you already have get the bonus too, and show it: Lancers get barding, wolves armour, undead chainmail then iron.
The base is rebuilt in the new materials (wood, stone, iron, redstone and copper; moss, deepslate, sculk), and Hearth
walls are rebuilt free and tougher at each level (150, 300, 450, 500 health).

- **Camel Rider** (Hearth, Stables, Iron): heavy cavalry. A crossbowman shoots from the back; up close the front rider's spear joins in.
- **Giant** (Blight, Graveyard, Caves and the Raise Giants upgrade): the horde's heavy, a towering zombie with 215 health for 400 Starshard. The Blight starts with one. It stands up to Iron Golems and cavalry; spears and bolts hurt it like any undead.
- **Skeleton Horseman** (Blight, Graveyard, Caves): fast mounted archer that shoots on the move.
- **Redstone Engine** (Hearth, Redstone): 250 power from one building. It blows up when destroyed.
- **Storm Call** (Blight, at the Heart, Caves): lightning charges up to 3 of your creepers near the spot you pick: twice the blast, double damage to buildings. Every 4 minutes, and never more than 3 charged at once.

### The Gilded (v0.16, first pass)

The third side. Its Ember Core deploys into the **Great Portal**, which hurls fire at enemies within 15 blocks; **netherrack** spreads from it and from **Portals**,
and every other Gilded building must touch netherrack and then spreads its own around itself (Bastions and Hoglin Pens also out in front, where their
units gather). Gilded units heal and speed up on it, and enemies are slowed on it.

- **Economy:** Ember Gluttons (magma cubes that swallow crystals whole, 5 a trip like a golem) bring Starshard home
  to the Great Portal or a Bastion Vault. They never turn zombified. Gilded units walk around water rather than
  through it.
- **Striders** (you start with one; more from the Hoglin Pen) are the Gilded's scout and transport: the fastest thing on foot, they see 22 blocks and can
  open talks with pillagers. Off netherrack, they are how you take a village: select one and press L to load three infantry, send it off,
  and it sets them down where it stops (or when enemies come close). Riders never turn zombified. Water hurts Striders.
- **Turning zombified:** Piglins, Piglin Crossbows, Piglin Brutes and Hoglins off netherrack for a minute become
  Zombified Piglins and Zoglins that fight the living, for nobody (they shake from 30 seconds on). They leave the Blight
  alone: they're undead too. Getting back on
  netherrack winds the clock back, and a village the Gilded hold keeps them safe. Wither Skeletons, Blazes, Ghasts,
  Magma Cubes and Striders never turn.
- **Portal network:** a Gilded unit walking far goes through whichever portal saves it at least a quarter of the walk.
  Build Portals out toward the enemy and your piglins arrive fresh.
- **Portals are its lifeline, not its weak point:** every Gilded building holds a patch of netherrack around itself, so
  losing a portal shrinks the Gilded's ground without starving the base, and a fallen portal leaves its obsidian frame:
  select it and **Relight** it (125 Starshard, 15 seconds). The enemy can smash the frame too.
- **Water burns it:** water, Hearth Wells and the Rainstorm hurt Gilded units every second. Day and night don't matter.
- **Portal Breach** (v0.20, at the Great Portal, Fortress level): tear a portal open anywhere you can see. After a
  8-second warning (the enemy gets it too: Backspace jumps their view to the spot) it stands for 45 seconds. It joins the
  portal network, and your army steps out one unit at a time. Piglins near it stop turning, but its netherrack gives no
  home-ground bonus and holds no buildings. It has to be 18 blocks or more from enemy buildings (walls don't count). The
  enemy can smash it. The first is ready 2 minutes after you reach the Fortress, then one every 6 minutes.
- **Levels** at the Great Portal: Wastes, Fortress (800, needs a Bastion: Blazes, Wither Skeletons, Brutes), Soul Valley
  (1800, needs a Nether Fortress: Ghasts, the Wither Altar).
- **Superweapon:** the Wither Altar calls the Wither down on a target: 20 seconds of withering skulls, while it roams over a wide circle.

| Building | Makes or does |
| --- | --- |
| Bastion | Piglin (sword), Piglin Crossbow, Piglin Brute (Fortress) |
| Hoglin Pen | Hoglin (throws enemies back), Magma Cube (splits in two when it dies), Strider (scout and transport) |
| Nether Fortress | Blaze (hovering fire-thrower), Wither Skeleton (its hits wither) |
| Ghast Roost | Ghast (air artillery) |
| Blaze Brazier | Defense that hurls fire; its flames burn back the Blight's creep |

**The Hearth against the Gilded:** Snow Golems melt on netherrack;
the **Well** (Stone level) holds back netherrack and puts out burning within 12 blocks; the **Rainstorm** (Redstone
level, at the Town Hall) rains on a circle for 30 seconds every 4 minutes. A wooden (Wood level) Hearth base takes 50%
more damage from Gilded attacks: fire takes hold.

**The Rainstorm against the Blight** (v0.20): rain counts as light for the Blight. It washes the creep back, the
Blight fights at 60% strength under it, and its units get no creep healing there.

**The Blight against the Gilded:** neither creep nor netherrack spreads over the other; braziers burn creep back; the
Eclipse snuffs braziers, takes their home ground away and drains Gilded units too.

### Three ways to win

| | Hearth | Blight | Gilded |
| --- | --- | --- | --- |
| In a word | Strong | Many | Fierce |
| Wins by | Durability: walls, armour, daylight | Numbers: cheap swarms, night, healing on creep | Reach and burst: portals put it anywhere, fire and Ghasts hit hardest |
| Loses by | Being slow and expensive | Daylight and light | Not lasting away from home: zombifying, water, needing its portals |

### How fights work (v0.20)

Each side keeps the same kit whoever it fights: a home ground, one power and one superweapon, all working on
either enemy.

| | Hearth | Blight | Gilded |
| --- | --- | --- | --- |
| Home ground: +20% damage | Its own light (Town Hall, Lantern Towers, villages it holds) and its rain | Creep out of the light; units heal 2 a second there | Netherrack out of the water; units heal 2 a second there |
| Power | Rainstorm (Redstone) | Storm Call (Caves) | Portal Breach (Fortress) |
| Superweapon | Beacon Lance | Eclipse | Wither |

- **Flyers:** melee units can't hit a flyer up in the air; a Phantom diving low is fair game. Bows, crossbows,
  snowballs, potions, cannons and other flyers can. Every side has archers, so every side has anti-air.
- **Medics** (Clerics, Witches) don't heal other medics, and a unit gets at most one treatment a second.
- **Smite:** Militia and Crossbowmen do 50% more damage to the undead (Zombies, Skeletons, Skeleton Horsemen, Giants).
  Piglins and hoglins do 25% more: gold burns the undead.
- **Buildings are hard to bring down** (v0.35): 70% more health than before, plus 15% for each level of their side. Towers hit 25%
  harder per level. Superweapons do 50% more to buildings to match.
- **Spears:** Militia do 50% more damage to cavalry and big beasts (Lancers, Camel Riders, Skeleton Horsemen,
  Hoglins, Zoglins, Ravagers).
- **Siege Golems** can't fire their cannon at anything within 5 blocks; up close they only kick.

| Role | Hearth | Blight | Gilded |
| --- | --- | --- | --- |
| Line infantry | Militia | Zombie | Piglin |
| Ranged and anti-air | Crossbowman | Skeleton | Piglin Crossbow |
| Cavalry | Lancer | Skeleton Horseman | Hoglin |
| Heavies | Iron Golem, Camel Rider | Giant, Warden | Piglin Brute, Wither Skeleton |
| Artillery and siege | Siege Golem | Creeper | Ghast |
| Flyers | Ghast Airship (transport) | Phantom | Blaze, Ghast |
| Support | Cleric, Engineer | Witch | none: heals on netherrack |

### Research (v0.17)

Select a building to see what it researches (one at a time per building); a research needs a tech level and stacks
on top of the level's own bonus.

| Side | Research (where, level) |
| --- | --- |
| Hearth | Night Watch (Militia Hall); Masonry (Town Hall, Stone), Shield Wall (Militia Hall, Stone), Bright Lanterns, Lantern Oil (Lantern Tower, Stone); Iron Armour, Piercing Bolts, Holy Water (Militia Hall, Iron), Copper Carts (Depot, Iron, 1000), Barding (Stables, Iron), Tempered Plates (Golem Forge, Iron); Repeaters, Observers (Town Hall, Redstone) |
| Blight | Iron Helms, Grave Tide (Graveyard), Barbed Spires (Bone Spire), Bloodrush (Brood Nest), Deep Roots, Greedy Roots (Tap), Creeping Rot (Heart); Raise Giants, Bone Bows, Rotten Hide (Graveyard, Caves), Twin Spines (Bone Spire, Caves), Venom, Volatile Hearts (Brood Nest, Caves), Bone Carapace, Hungering Dark (Heart, Caves); Grave Lords (Graveyard, Deep Dark), Echolocation (Deep Shrieker, Deep Dark), Sculk Catalyst (Heart, Deep Dark), Long Night (Eclipse Altar, Deep Dark) |
| Gilded | Gilded Blades, War Drums (Bastion), Rackwalkers, Portal Anchors (Great Portal); Blaze Rods (Fortress, Fortress), Fire Aspect (Bastion, Fortress), Hoglin Hides (Hoglin Pen, Fortress), Blackstone (Great Portal, Fortress); Soul Fire (Fortress, Soul Valley), Ghast Tears (Ghast Roost, Soul Valley), Wither Roses (Wither Altar, Soul Valley) |

Hover a research button for what it does.

### Walls (Hearth)

Click **Wall** in the Structures tab, click where the wall starts, then click where it ends. Each click after that continues the wall from the last point, so you can trace a whole perimeter. Esc or right-click stops. Walls cost 15 Starshard per block and must be within 28 blocks of the Town Hall or a Pylon. Leave gaps for your own units. Spiders climb walls and creepers blow holes in them.

**What attackers do at a wall (v0.25):** they go round it if the way round isn't much longer. If they can't, they break one opening, all on the same block, and go through; the rest of the wall is left alone unless you order an attack on it. Big units may need the gap a block or two wider. Spiders climb over. Your gates are shut to the enemy.

**Gates** use the same tool (the Gate button): 40 per block, and you can draw them right over an existing wall. They stay open for your units and slam shut with iron bars whenever an enemy is within 9 blocks.

### New units (v0.4)

- **Siege Golem** (Golem Forge): towering copper artillery. Long range, splash damage, wrecks buildings.
- **Mounted Lancer** (Stables): fast cavalry.
- **Ghast Airship** (Ghast Dock): carries four infantry over walls, water and cliffs. Select it and press L to load nearby infantry (or select infantry and right-click the airship), fly, press U to unload. The AI uses airships to drop squads on far-off Blight Taps.
- **Phantom** (Coven): night-only flyer that swoops over walls. It can only be summoned at night and burns at dawn.
- **Web Nest** (Blight defense): slows Hearth units within 10 blocks and keeps three Cave Spiders (poison bite) hatched.

### Greedy Roots (Blight)

Research it at a Tap. That changes nothing by itself: it gives every Tap its own switch, off until you turn it on. Select the Tap you want and turn it on: that one drinks crystals at any stage (worth less each) and denies the field to the Hearth. Strip a field bare and it goes **dormant** for 2 minutes: nothing grows, and the creep over it withers away.

### Fog of war

On by default; switch it in the skirmish setup (or `/lvb fog off` / `on` for matches started with `/lvb skirmish hearth|blight`).

- Each side sees around its own units and buildings. Lantern Towers see 30 blocks, flyers see further, and the Blight also sees everything on its creep.
- Ground you've never seen is dark; ground you've seen but can't see now is dimmed. Enemy units there aren't shown, on screen or on the minimap.
- Enemy buildings stay on the map where you last saw them.
- **Shrieker** (Blight, 250, needs a Graveyard): a watchtower that sees 44 blocks around it and screams, with an alert, when Hearth units come within 24 blocks.
- The AI doesn't use fog: it knows where everything is, like the classic C&C AI.

### Music (optional download)

The soundtrack is a separate, optional file: **shardfall-music-x.y.z.jar**. Put it in your `mods` folder next to
the main mod. The mod works fine without it.

In the commander view press **O** (or click the ⚙) to choose what plays during a match:

- **Shardfall soundtrack** (default, needs the music download; 1.3.0 has all of it, 53 tracks): tracks shuffle
  with no repeats; night has its own pool; some tracks bring in a battle layer when fighting breaks out near your
  units; the first superweapon charge of the match (yours, or else the enemy's) gets a countdown over its last 4 minutes that ends
  when it's ready; short cues (the music dips under them) mark the start and the end, nightfall and daybreak, a
  superweapon coming ready, the enemy's superweapon, and your base coming under attack. Each faction has its own start,
  victory and defeat stingers, its own cue for its superweapon (the Beacon Lance, the Eclipse, the Wither) and the
  enemy's, and its own warning when an enemy power hits it (a Rainstorm, a Portal Breach, or a Storm Call you can see).
  The Gilded get no nightfall or daybreak cue, since they ignore the time of day. Every track plays for every faction.
  An older download still works: the tracks it lacks are skipped and the shared cues stand in.
- **Minecraft's music**: whatever Minecraft would normally play.
- **No music.**

Battle music and the music cues can each be turned off there. The volume follows Minecraft's own Music slider.
Settings are saved on your computer in `config/lightvsblight-client.properties`. Outside a match the mod never
changes the music.

### Testing helpers

- `/lvb shards 5000` gives you Starshard.
- `/lvb time day` / `/lvb time night` flips the clock. The arena shares the overworld's clock, so your world's time moves during a match; it's put back when the match ends.

## How the rules work (v0.1)

- **Hearth:** buildings must be within 18 blocks of the Town Hall or a powered Copper Pylon. Windmills make power; if you use more than you make, production halves and Lantern Towers go dark. Light from the Town Hall and Lantern Towers stops creep and burns it back.
- **Blight:** structures must stand on creep (sculk). Creep grows from The Heart, Heart Nodes and Taps, but only while they're chained back to The Heart. Cut the chain and the creep recedes and buildings starve.
- **Starshard:** crystals grow bud, small, large, cluster. Only full clusters can be harvested. Copper Golems pick them instantly and carry them to a Depot. Each Depot has room for 7 Copper Golems and each Bastion Vault for 5 Ember Gluttons: more harvesters take more Depots. The panel at the top right always shows how many you have and how many fit, and you get a message when some are killed (Backspace jumps there). A Blight Tap sends its roots round the Meteor Core and slowly drinks every ripe cluster its creep reaches, for 5 or 6 Starshard each. A crystal carried home brings a Copper Golem about 24, an Ember Glutton about 27.
- **The Blight's own income (v0.35):** The Heart brings 3 Starshard a second by itself. While the Blight has fewer than 12 soldiers, each Graveyard raises a free Zombie every 25 seconds.
- **Medics:** a Cleric heals the most hurt living ally within 8 blocks every second (5 health, more at higher tech levels) and a little to anyone hurt beside it. An Engineer repairs the most damaged golem within 6 blocks every second (8 health) whatever else it is doing, and walks to damaged buildings and golems near its post. On an attack-move both walk with the army and step aside for the wounded. Right-click one of your units with them selected and they stay with it.
- **Turned villagers:** a villager unit killed by a zombie can rise as a Blight zombie where it fell (half the time, on Normal and Hard worlds alike; never on Easy). You hear it, see smoke and souls, and get a message; Backspace jumps to the spot. An infected village also raises up to 3 zombies, one every 45 s.
- **Telling units apart:** villagers hold their trade: Militia a sword, Crossbowmen a crossbow, Clerics a golden apple, Engineers a mace. Hover over any unit to see its name and health.
- **Day/night:** the match runs its own day/night cycle (about 10 minutes of day, 8 of night; shorter or longer in the skirmish setup), even in a world with the daylight cycle off. Undead fight worse off the creep in daylight (Iron Helms fixes it). Villager units train slower at night (Night Watch fixes it).
- **Repairs (v0.24):** every faction can mend a damaged building: select it and click Repair, or press R. It costs up to 30% of the building's price and works at 18 health a second, half that while it is under attack. The Hearth's Engineers are faster (28) and free.
- **Selling:** Sell pays back half the price. It sits apart from the other buttons and needs two clicks.
- **The Warden (v0.24):** 650 health; its fists catch those beside its target, and every 7 seconds its sonic boom hits every unit and building in a line 15 blocks long. Enemy ground doesn't slow it. It takes 60 seconds to raise.
- **The Eclipse (v0.25):** for 30 seconds the deep tears at every enemy building within 11 blocks (up to 1240 damage each), and for two minutes the dark in a 24-block circle puts out lights and braziers, cancels enemy home ground, and slows and drains enemy units, while the Blight fights there as if on its own creep.
- **Superweapons:** Beacon Lance (Hearth), Eclipse Altar (Blight) and Wither Altar (Gilded) charge for 6 minutes.

## Changelog

- **v0.43**: a structure stays in your hand when a spot is refused, and the outline now asks the game itself: red, with the reason, wherever a click would be refused (Storm Call and Portal Breach stay in hand too). The AI really builds and fires its superweapon (it used to stop building everything while it waited for money that never came), aims it at the richest cluster, sends its attackers on to the next building instead of leaving them standing, and goes for the kill when it's far ahead. Superweapons charge for 6 minutes (was 4). Incomes adjusted to match.
- **v0.42**: the AI fights on after losing its Depots: it rebuilds them (selling a building if it's broke) where it used to give up, and it climbs to the next level even beside a much bigger enemy army. Difficulty names move up a step: the old Normal is Easy, the old Hard is Normal, the old Expert is Hard, and Expert is new (the AI earns 20% more than you). Each Depot has room for 7 Copper Golems (was 5), each bringing slightly less. The number of harvesters and how many fit is always in sight at the top right, with a message when some are killed. Blaze Braziers hit a third harder. Iron and Siege Golems hit Giants twice as hard.
- **v0.41**: the villagers standing in a village leave once a side takes it: they were scenery, but looked like units that wouldn't take orders (worst for the Blight, where they turned into zombies). Villages count volunteers the way dens do: only those still waiting there, so more come once you send them off. A village you hold shows when the next one is due. The Hearth earns slightly more per crystal to make up for the extra units.
- **v0.40**: the big Starshard field in the middle of the map is gone: it gave more than a side's other two fields together, and whoever held it won. Its crystals went to the four that are left (18 at home, 24 beside the villages), and incomes were set again for it.
- **v0.39**: an attack-move (F) given in the middle of a fight now pulls your units out of it, where it used to be ignored; a den only counts the animals still waiting at it, so it goes on making more once you take them away; the Giant is back to its old strength and price (it still needs Raise Giants); a new Blight upgrade, Deep Roots, makes all Taps earn 40% more; each Depot or Bastion Vault has room for 5 harvesters; the Hearth earns a little less per crystal and the Gilded a little more; the AI harvests as hard as a person does; Copper Carts need Iron and cost 1000; Greedy Roots says clearly that it is switched on Tap by Tap.
- **v0.38**: Beast Dens replace the wolf dens. Any side can hold one and gets its own animals from it every so often (wolves, spiders or hoglins); the other side can take it. A village or den that changes hands no longer counts the old holder's units against the new one.
- **v0.37**: units obey a move order at once, even mid-fight, and stay where you pull them back to; right-clicking open ground near a building no longer counts as clicking the building; Giants cost 475 (was 400), are a little weaker and need the new Raise Giants upgrade, but the Blight starts with one; the Eclipse Altar gets an upgrade, Long Night; the Wither roams over its target; Gilded buildings only have to touch netherrack and spread their own, also where new units gather; mercenaries cost more and each band has a wait before it can be hired again; an outpost pays the Blight 1,000; big units widen one gap in a wall instead of making several too narrow for them; The Heart earns 3 a second (was 2.5); the AI earns 70% of your income on Normal and 85% on Hard.
- **v0.36**: Giants no longer snag on everything (a little smaller, so they fit where a Zombie does); Endermen stay with the army instead of teleporting at random by day or when a tower hits them; big units go through a gap in a wall instead of stopping beside it; harvesters under attack run to a Depot that isn't being raided; units that stray over the map's edge come back; the Gilded earn 7% more from crystals.
- **v0.35**: a far smarter AI and a new difficulty, Expert; a stronger Blight early on (income from The Heart, free Zombies while its army is small, cheaper and faster Zombies and Skeletons, the Giant); 14 new upgrades, 9 of them the Blight's, two for Bone Spires; buildings about twice as tough, towers that grow with their side's level; Starshard comes in about a quarter slower; Copper Golems cost 200 and Copper Carts need Stone; AI bases laid out differently every match; bamboo is cleared from every battlefield; the camera no longer jumps for a player who joined someone else's game.
- **v0.34**: one on one against another person, on a home network (Open to LAN) or a server: a lobby where you each pick a faction, shared pause and game speed, and a match that waits when someone loses connection.
- **v0.33**: the population limit is 200 a side (it was 100). Big armies look for their paths over a few ticks instead of all in one, so ordering everybody at once no longer makes the game hitch.
- **v0.32**: a Tap earns 10% more a crystal and the Gilded 4% less a crystal: over many more AI games the Blight was the weakest side. Units stop far less on long walks: they hop off a leaf, bamboo or fence corner that snags them, keep to the waypoint they chose instead of turning back and forth, wait their turn at a Portal Breach, and settle for "close enough" when something stands on the spot (these were in the v0.31 download too). Long messages wrap instead of running under the side menu.
- **v0.31**: hover info stays off the buttons: beside the side menu, above the selection panel, next to the options, and the button under the mouse is outlined. On a low screen the build and train lists scroll (mouse wheel or the bar), the selection panel grows when a building has many buttons instead of leaving some out, and the match setup screen always shows its Start button.
- **v0.30**: a safer start for the Blight: daylight doesn't hurt undead off the sculk for the first 2 minutes, it starts with two more Zombies and a Skeleton, and The Heart lashes out at enemies within 14 blocks (8 damage a second). Its income is unchanged. The name of each new song shows for a few seconds (Song names in the options turns it off). A fairer Easy: the Easy Hearth AI was much stronger than the other two, and the Easy Gilded stronger than the Blight, so on Easy the Hearth now earns 50% less than you would and the Gilded 40% less (both were 30%, as the Blight still is).
- **v0.29**: units walk without stopping. Since v0.10, a unit that cut a corner on a long walk could stop dead for several seconds at the next waypoint, about a thousand times a game across all units; that cause is fixed and such stops are down by about half, for soldiers and harvesters of every faction. No numbers changed.
- **v0.28**: the Blight and the Gilded are even at last. A Tap's roots now spread round its Meteor Core and reach nearly the whole field wherever it stands (it used to reach about two fifths of the crystals and paid nothing for the rest); it earns 15 Starshard a crystal (was 25). Smite: Militia, Crossbowmen and Iron Golems do 50% more damage to the undead. Each level gives the Gilded's units 13% health and 9% damage (was 11% and 7.5%), and the Hearth and the Gilded get 1 to 2% more from each crystal. A villager killed by a zombie rises half the time on Hard worlds too. The computer builds its first Tap before spending on research, and a clearly stronger army attacks after 4 quiet minutes. Fallen walls leave flat ground, so rubble no longer blocks big units in a breach.
- **v0.27**: Portal Breach can be defended against: it opens at least 18 blocks from enemy buildings, after 8 seconds (was 4), lets one unit out at a time, gives no home-ground bonus, holds no buildings, and comes every 6 minutes (was 4), the first 2 minutes after the Fortress. The Gilded's income starts faster and their strength grows less: a second Ember Glutton at the start, cheaper early units (Ember Glutton 150, Piglin 75, Piglin Crossbow 90, Hoglin 200), and each level now gives their units 11% health and 7.5% damage (was 22% and 15%), and the Great Portal hurls fire at attackers within 15 blocks. They also start with a Strider to scout. Turned piglins leave the Blight alone. The Blight's undead lose less by day (12%, was 25%) and its units lose more under Hearth light (40%, was 30%). Snow Golems no longer do extra damage to the Gilded (it was 2.5 times). Crystals nobody can walk to are gone from the start.
- **v0.26**: fairer maps: both home Starshard fields are now the same distance from their bases (one side's could be 25 blocks nearer, which decided games), and villages stand on open, level ground. Creepers are proper siege units: 40 health (was 20), twice the blast against buildings (320), and on an attack-move they go for buildings instead of the nearest soldier. The computer player builds its first Depot or Bastion Vault on the crystals' side of its base. The Gilded get their own opening instructions.
- **v0.25**: units no longer knock down a whole wall: they go round it, or break one opening and go through. The Eclipse tears at buildings for 30 seconds (was 20) and its dark holds for two minutes (was 90 seconds); the Warden takes 60 seconds to raise (was 40). The Strider is the Gilded's scout: it sees much further and can talk to pillagers. The Gilded AI takes villages (it kept walking back to a pillager outpost, and called its village squads home halfway through). Gilded units cost about 12% more (Piglin 85, Piglin Crossbow 100, Brute 280, Hoglin 225, Magma Cube 135, Wither Skeleton 335, Blaze 250, Ghast 730, Ember Glutton 170; the Strider stays at 200), and the Hearth gets 6% more Starshard from each crystal.
- **v0.24**: new names: the game is **Shardfall**, and the Nether faction is **the Gilded**. Every faction can repair buildings for Starshard (only the Hearth could). The Warden is far stronger and gets its sonic boom; the Eclipse now tears at buildings and slows whoever is caught in it. Clicking Fire the moment a superweapon was charged could sell it, because the Sell button slid under the mouse: Sell now has its own place and needs two clicks. Gilded units hit about 8% softer and Ember Gluttons carry 5 crystals, not 6. The AI repairs its buildings.
- **v0.23**: Starshard has its own look: golden crystals instead of amethyst, a Meteor Core of dark rock with glowing cracks, and outlined diamonds for the fields on the minimap. The game speed slider works during a match (any drag used to come out as 2x), with - and + buttons beside it and the - and = keys. Copper Golems and Ember Gluttons that get wedged now free themselves, as fighters already did, and stuck units can hop out of pits and off vines. Ember Gluttons carry 6 crystals a trip, not 8, because they no longer lose trips to getting stuck. The Hearth AI saves up to rebuild a lost Depot.
- **v0.22**: about 2,800 whole AI-vs-AI games, and the bugs they showed. Bases are no longer placed in lakes (a caravan that couldn't unpack lost the game in a minute); units swim instead of sinking, walk around lakes and buildings, and climb back out of caves they fall into; a unit that can't reach its target breaks through the wall or building in its way; groups of stuck units no longer slow the server to a crawl. The AI saves up for big units, so Siege and Iron Golems, Wardens and Ghasts appear (its armies are smaller for it, about 26 units at their peak instead of 36), and it no longer calls Nether attackers home in the middle of a fight. No unit, building or income numbers changed. A balance lab (`tools/lab/README.md`) plays many games with one rule changed.
- **v0.21**: whole games. A new CI workflow plays complete AI-vs-AI matches (sped up, until a base falls) and logs a timeline. The first ones were all routs decided by the AI's economy, so the AI now: saves for research the way it saves for a level (it used to need 600 spare, and the Hearth researched nothing in most games); keeps three harvesters per depot (up to 8) and puts every depot after the first by a field (the Nether's second Bastion Vault comes early); builds its superweapon as soon as its top level allows (it came at 30-45 minutes or never); trains at most 2 Snow Golems unless it fights the Nether; and casts the Eclipse over its own attack instead of on the same building every time.
- **v0.20**: balance, measured. A new duel test in CI pits every fighter against every enemy fighter, and mixed armies against each other, at equal Starshard, by day and night, on neutral and home ground. Each side keeps one kit whoever it fights: the Nether gets a power, **Portal Breach** (a 45-second portal anywhere it can see), and the **Rainstorm** now works on the Blight too (rain counts as light). New fight rules: melee can't hit flyers but archers can, medics don't heal medics (a Witch pack healed itself forever), +20% damage on your own ground (creep, netherrack, the Hearth's light), Militia spears against cavalry, and the Siege Golem can't fire point-blank. Numbers: the Nether won almost every equal fight, so its units have less health (Piglin 28, Brute 80, Hoglin 58, Magma Cube 38, Wither Skeleton 75, Blaze 36, Ghast 100 with 20 damage) and its Piglins hit 5.5; ranged infantry hits harder and costs less (Crossbowman 110 with 35 health and 5 damage, Skeleton 80 with 5.5, Piglin Crossbow 90 with 6); Snow Golem 90 with 32 health and 2.5 damage, Siege Golem 27 damage, Lancer 275 with 80 health, Wolf 30 health, Skeleton Horseman 220 with 60 health and 5 damage, Spider 30, Enderman 60.
- **v0.19**: the Nether's music (music download 1.2.0): 15 Nether tracks (11 day, one of them layered, and 4 night) shuffle with the rest of the score; the Nether gets its own start, victory and defeat stingers, Wither cues (your Wither ready, the enemy's Wither) and a Rainstorm warning, and no nightfall or daybreak cue. The superweapon countdown plays once per match instead of for each side and again after a stalled charge (it could run back to back). An older music download still works: tracks it lacks are skipped and the shared cues stand in.
- **v0.18**: Clerics and Engineers mend for real (every second, more reach; Engineers repair golems on any order; medics tend the wounded on attack-moves; right-click your own unit to have them stay with it); villagers hold their trade so the roles can be told apart; hovering over a unit shows its name and health; villagers turned into zombies, and zombies rising at an infected village, are announced and shown. Magma cubes (fighters and Ember Gluttons) hop forward along their path instead of stalling in the air, so Gluttons deliver about twice as often; the Nether AI calls piglins and hoglins home before they turn zombified; every AI defends its harvesters near home. The Blight AI builds its army sooner: it keeps training while saving for Caves when outnumbered, grows creep at home when a Graveyard has no room, and takes enemy-held villages at night in strength instead of feeding small squads in by day.
- **v0.17**: the Ember Glutton is the Nether's harvester and the Strider its transport; portals leave frames that can be relit, and Nether buildings hold their own netherrack, so losing portals no longer starves the base; research is back (26 upgrades across the three sides, Cleric Holy Water among them); Nether units hit harder ("fierce").

- **v0.16**: the Nether, a third faction (see above), playable against either side; the skirmish setup picks your opponent. The Hearth's water kit: Snow Golems against fire, the Well, the Rainstorm; fire burns a wooden Hearth.

- **v0.15**: tech levels (see above): levels unlock buildings and units, toughen every unit and restyle the base; free wall upgrades; Camel Rider, Skeleton Horseman, Redstone Engine, Storm Call. Pillager outposts keep the peace: talk to hire a band and send it at a target, attack them for their Starshard, or (Blight) consume them.

- **v0.14**: a game speed slider (half speed to double) in the skirmish setup and the options panel, and pause (P); no weather during matches (your world's rain comes back afterwards).
- **v0.13**: units no longer spin after fights (the stuck detector mistook standing still to fight for being stuck, and "fixed" it with random sidesteps; stuck episodes fell from hundreds to a few dozen per match); a stuck unit re-plans its route before sidestepping; units are drawn however far out you zoom; the Eclipse circle and its countdown are shown on the map and minimap, and its dark drains Hearth units at 1 health a second (was 3, invisibly) with soul particles on the units it hits.
- **v0.12**: smoother play: the commander view's drawing was the main cause of stutters and freezes (rings drawn one pixel at a time, unclipped; the fog shading recomputed every frame) and is now 5-20 times cheaper with no stalls; you stay in your world while the battlefield is prepared (progress above the hotbar) and are moved in when it's ready; a Forests setting in the skirmish setup (Thinned by default) fells most trees when the battlefield is made, and the see-through trees change far fewer blocks; big units (golems, horses, ravagers, spiders) look for wider paths; cancelling a queued unit no longer restarts the one being built; the AI's first attack comes later (Normal 5 minutes, Hard 3.5, Easy 8).
- **v0.11**: neutral sites claimed by holding the ground: villages (recruit or infect for income, volunteers and, for the Hearth, light; curing needs a Cleric), pillager outposts (kill the guards for loot, hold it to hire Pillagers, Vindicators or a Ravager for 3 minutes), wolf dens (the Hearth tames them). New field layout: home fields, village fields and the Motherlode in the middle. The AI takes sites and hires mercenaries.
- **v0.10**: skirmish setup screen (K outside a match, or `/lvb skirmish`): your side, AI difficulty (Easy, Normal, Hard), day and night length, starting Starshard and fog of war. Units now find their way around cliffs, ravines and ridges over long distances (Copper Golems on some maps used to get stuck at the edge of a valley field and never deliver).
- **v0.9**: music player for the optional soundtrack download (shuffled day and night pools, battle layers, superweapon countdown, start/victory/defeat stingers, and cues for nightfall, daybreak, superweapons and attacks); an options panel in the commander view (O): soundtrack, Minecraft's music or no music, battle music and cues on or off.
- **v0.8**: night always turns back into day (the match drives the clock itself, so a paused clock or the daylight cycle being off no longer leaves it stuck at night, and the Eclipse renews the night instead of jumping the clock); your world's time is restored after the match. The Ghast Airship is silent apart from its own sounds: a bell and creaking rigging when units board, creaks on unloading, sails flapping under way, splintering hull hits and a crash when it goes down (all with subtitles).
- **v0.7**: fog of war (see above) and the Blight Shrieker watchtower; build minutes cut so CI fits the free tier.
- **v0.6**: infantry can board an airship by right-clicking it (or press L with infantry selected; the panel shows a Board button); the Hearth AI builds a Ghast Dock and flies squads onto far-off Blight Taps; gates can be locked shut for everyone; brighter nights in the commander view (brightness is raised to the top of the vanilla slider while the view is open and put back when you leave); wall health bars only appear on badly damaged segments; a backdrop behind the key hints; the Blight AI no longer stalls when its creep only grazes a field, lets each Heart Node's creep grow before reaching further, and gives up on a field it can't tap after a distance-based number of nodes; a Tap may now sit up to 12 blocks from a Meteor Core (was 10), which leaves a usable ring outside the crystals; units walk straight at their goal when the pathfinder finds no route.
- **v0.5**: playable-board check: the battlefield is surveyed for walkable ground at setup, and bases, Starshard fields and every crystal are placed where units can actually walk to them (no fields stranded on cliffs or across ravines); powder snow on the battlefield is packed into solid snow so units don't sink and freeze. See-through trees no longer flicker: cleared leaves stay cleared for 3 seconds, and holes fade out at the edges.
- **v0.4**: gates; the Blight now earns Starshard from the creep it covers (shown in the sidebar), so burning back its creep hurts its economy; Siege Golem, Mounted Lancer, Ghast Airship (transport), Phantom; Web Nest defense with Cave Spiders; Stables and Ghast Dock buildings; the AI uses the new buildings and units; compact sidebar so the bigger rosters fit.
- **v0.3**: units take initiative: idle fighters attack enemies near their post, come to the aid of attacked allies and defend buildings under attack, then return to their post; units on a move order shoot anything in range as they walk; Clerics walk to hurt allies, Engineers to damaged buildings and golems; Copper Golems run home when attacked. See-through trees in the commander view (leaves between the camera and your units fade out, client-side only); clicks pass through canopies.
- **v0.2**: Hearth walls; Greedy Roots and field dormancy; cheaper zombies, skeletons and spiders; Blight gets 25% of a kill's cost back; the Blight AI builds its second Tap sooner; the Hearth AI walls off its approach; the self-test plays three maps and scores both sides.
- **v0.1**: first playable build.

## Continuous build and self-test

Every push runs `.github/workflows/build.yml`: it builds the jar (download it from the run's **Artifacts** as `shardfall`) and then plays an 8-minute AI-vs-AI match on three different maps on a headless dedicated server (`./gradlew runSelftest`). The test fails on any crash, or if either side never builds up, no Starshard gets delivered, the Blight never runs a Tap, or no fighting happens.

Another job, **duels** (one per pairing, about 35 minutes), runs a headless server with `./gradlew runDuel -Plvb.duel=hearth:blight` (see `Duels.java`). Every fighter of one side meets every fighter of the other, each group bought with the same Starshard, sixteen fights at a time on a flat platform above the arena, plus early, mid and late mixed armies. Each pairing is fought at night and on each side's home ground (creep, netherrack, the Hearth's light), and by day when the Blight plays. Each fight scores from -1 (the second side won untouched) to +1 (the first side did); the log ends with a matrix and each unit's average.

**Full games** (`.github/workflows/fullgame.yml`, started by hand: `gh workflow run fullgame.yml`, with `reps` and `minutes` inputs) play whole AI-vs-AI matches on the default settings, two or three per pairing, sped up to about 5x real time, until a base falls or 150 game minutes pass. Each logs the map, a line per side every game minute (level, income, army, buildings, research, superweapon charge), the events (levels, research, superweapons and their targets, powers, buildings lost) and a report at the end. It has its own concurrency group, so pushes don't cancel it.

A third job, **screenshots**, starts a dedicated server and a real game client on a virtual display (software Vulkan), plays a skirmish with the AI on both sides, and has the client point the commander camera at a series of scenes (base, fields, forest canopy, night, battle, selections) and save a screenshot of each. The pictures and logs are pushed to the `screens` branch. It takes about 13 minutes, so it only runs when a commit message contains `[shots]` or when the workflow is started by hand with **screenshots** ticked.

## Known gaps

- The screenshot run checks how things look but doesn't click. In its screenshots the selection brackets line up with the mobs, so clicks should land; if they don't on your setup, `[` and `]` in the commander view correct the FOV.
- The fog's darkening is worked out on a flat plane at the ground height under the camera, so on steep hills its edge can sit a few blocks off.
- Placeholder art: units are vanilla mobs. Starshard and the Meteor Core have their own textures (`tools/textures/starshard.py`).
- Balance is measured by the duel test now, but only in fights; AI-vs-AI scores still swing with the map (two runs per pairing on every push).
