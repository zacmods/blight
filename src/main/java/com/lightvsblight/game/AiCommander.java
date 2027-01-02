package com.lightvsblight.game;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * A simple skirmish opponent: follows a build order, keeps its economy and production running,
 * defends its base and sends attack waves that grow over time. The Blight prefers to attack at night.
 */
public class AiCommander {
	private final Match match;
	private final Faction f;
	private final RandomSource random = RandomSource.create();
	private final MatchSettings.Difficulty difficulty;
	private int wave;
	private int nextWaveCheck;
	/** Lab knob SIDE.rush: attack from this second on with everything there is, as a person might, and no research for the first 10 minutes (0 = off). */
	private final int rush;

	private boolean rushing() {
		return rush > 0 && match.playTicks < 20 * 600;
	}
	/**
	 * Lab knob SIDE.zac=1: Zac's opening for the Hearth, as people play it. Windmill, Depot, golems, Copper Carts, a Depot beside
	 * the Starshard, then the shortest way to Iron Golems and one after the other at the enemy's yard.
	 */
	private final boolean zac;
	/**
	 * Grow the harvest as people do (v0.39): up to this many harvesters, as many as the Depots or Vaults have room for, and
	 * for the Hearth a third field as soon as it can. The AI used to stop at 13, which hid how rich a person gets. Lab
	 * knob SIDE.boom=0: the old way.
	 */
	private final int boom;
	/** Smarter habits, each with a lab knob (smart.NAME for everybody, SIDE.smart.NAME for one side). */
	private final boolean eco, tech, mix, fight, mass, post;

	/**
	 * How this AI lays out its base, different every match: 0 = everything packed round the yard, 1 = strung out wide with room
	 * between the buildings (one superweapon can't take it all), and anything between.
	 */
	private final float spread;

	/** A lab knob for one side (SIDE.key) or both (key): an old habit against a new one in the same match. */
	private float own(String key, float shipped) {
		return Tune.f(f.side.name() + "." + key, Tune.f(key, shipped));
	}

	private boolean habit(String name, float shipped) {
		return Tune.f(f.side.name() + ".smart." + name, Tune.f("smart." + name, shipped)) > 0;
	}

	private final List<Unit> attackers = new ArrayList<>();
	/** Building types that recently couldn't be placed, and when we may try them again. */
	private final java.util.EnumMap<BuildingType, Integer> blockedUntil = new java.util.EnumMap<>(BuildingType.class);
	/** Hearth: the base ran out of room, so extend the grid with a Pylon. */
	private boolean needPylon;
	private boolean wallBuilt;
	private final java.util.Map<StarshardField, Integer> fieldBlockedUntil = new java.util.HashMap<>();
	private int nodesAtTargetStart = -1;
	private StarshardField lastTapTarget;

	private static final BuildingType[] HEARTH_ORDER = {
			BuildingType.GENERATOR, BuildingType.DEPOT, BuildingType.MILITIA_HALL, BuildingType.GENERATOR,
			BuildingType.LANTERN_TOWER, BuildingType.PYLON, BuildingType.GOLEM_FORGE, BuildingType.DEPOT, BuildingType.GENERATOR, BuildingType.STABLES,
			BuildingType.LANTERN_TOWER, BuildingType.GHAST_DOCK, BuildingType.GENERATOR, BuildingType.BEACON_LANCE,
			BuildingType.LANTERN_TOWER, BuildingType.MILITIA_HALL, BuildingType.GENERATOR, BuildingType.LANTERN_TOWER};

	private static final BuildingType[] BLIGHT_ORDER = {
			BuildingType.GRAVEYARD, BuildingType.HEART_NODE, BuildingType.TAP, BuildingType.BROOD_NEST, BuildingType.GRAVEYARD,
			BuildingType.TAP, BuildingType.BONE_SPIRE, BuildingType.WEB_NEST,
			BuildingType.COVEN, BuildingType.BONE_SPIRE, BuildingType.SHRIEKER, BuildingType.DEEP_SHRIEKER,
			BuildingType.ECLIPSE_ALTAR, BuildingType.BONE_SPIRE, BuildingType.HEART_NODE, BuildingType.BROOD_NEST};

	private static final BuildingType[] NETHER_ORDER = {
			BuildingType.BASTION_VAULT, BuildingType.BASTION, BuildingType.PORTAL, BuildingType.HOGLIN_PEN, BuildingType.BRAZIER,
			BuildingType.PORTAL, BuildingType.BASTION_VAULT, BuildingType.FORTRESS, BuildingType.PORTAL, BuildingType.BRAZIER, BuildingType.BASTION,
			BuildingType.PORTAL, BuildingType.GHAST_ROOST, BuildingType.WITHER_ALTAR, BuildingType.BRAZIER, BuildingType.PORTAL, BuildingType.HOGLIN_PEN,
			BuildingType.PORTAL};

	private static final BuildingType[] ZAC_ORDER = {
			BuildingType.GENERATOR, BuildingType.DEPOT, BuildingType.MILITIA_HALL, BuildingType.GENERATOR, BuildingType.GOLEM_FORGE,
			BuildingType.GENERATOR, BuildingType.GOLEM_FORGE, BuildingType.LANTERN_TOWER, BuildingType.GENERATOR, BuildingType.STABLES, BuildingType.LANTERN_TOWER,
			BuildingType.GHAST_DOCK, BuildingType.BEACON_LANCE};

	/** With the eco habit: reach the home field first, and more Taps. */
	private static final BuildingType[] NETHER_ECO = {
			BuildingType.PORTAL, BuildingType.BASTION_VAULT, BuildingType.BASTION, BuildingType.HOGLIN_PEN, BuildingType.PORTAL, BuildingType.BASTION_VAULT,
			BuildingType.BRAZIER, BuildingType.FORTRESS, BuildingType.PORTAL, BuildingType.BASTION_VAULT, BuildingType.BRAZIER, BuildingType.BASTION,
			BuildingType.PORTAL, BuildingType.GHAST_ROOST, BuildingType.WITHER_ALTAR, BuildingType.BRAZIER, BuildingType.PORTAL, BuildingType.HOGLIN_PEN,
			BuildingType.PORTAL};
	private static final BuildingType[] BLIGHT_ECO = {
			BuildingType.GRAVEYARD, BuildingType.HEART_NODE, BuildingType.TAP, BuildingType.BROOD_NEST, BuildingType.TAP, BuildingType.GRAVEYARD,
			BuildingType.BONE_SPIRE, BuildingType.TAP, BuildingType.COVEN, BuildingType.WEB_NEST, BuildingType.BONE_SPIRE, BuildingType.DEEP_SHRIEKER,
			BuildingType.SHRIEKER, BuildingType.ECLIPSE_ALTAR, BuildingType.TAP, BuildingType.BONE_SPIRE, BuildingType.HEART_NODE, BuildingType.BROOD_NEST};

	public AiCommander(Match match, Faction f) {
		this.match = match;
		this.f = f;
		this.difficulty = match.settings.difficulty();
		this.rush = (int) Tune.f(f.side.name() + ".rush", 0f);
		this.zac = Tune.f(f.side.name() + ".zac", 0f) > 0;
		this.superRate = own("ai.super", 8f);
		this.onwards = own("ai.onward", 1f) > 0;
		this.onwardEdge = own("ai.onwardEdge", 1.5f);
		this.finish = own("ai.finish", 2f);
		this.climb = (int) Tune.f(f.side.name() + ".climb", Tune.f("ai.climb", 90f));
		this.boom = (int) Tune.f(f.side.name() + ".boom", habit("eco", 1f) && !zac ? 24f : 0f);
		this.eco = habit("eco", 1f) || zac;
		this.tech = habit("tech", 0f) || zac;
		this.mix = habit("mix", 1f);
		this.fight = habit("fight", 0f);
		this.post = habit("post", 0f);
		f.wary = habit("wary", 0f);
		float s = Tune.f("ai.spread", -1f);
		this.spread = s >= 0 ? s : random.nextFloat();
		this.mass = habit("mass", 1f) && !zac && rush <= 0;
		this.nextWaveCheck = zac ? 20 * 60 : 20 * (rush > 0 ? rush : difficulty.firstWaveSeconds);
	}

	public void deployAtStart() {
		for (Unit u : new ArrayList<>(f.units)) {
			if (u.type.role == UnitType.Role.DEPLOYER) {
				Building b;
				if (match.deploy(u) && (b = f.constructionYard()) != null) {
					// The AI gets its yard up instantly so it doesn't lag behind a human who deploys fast.
					while (!b.complete) b.tickRise(match.level);
				}
			}
		}
	}

	/** Called once per second. */
	public void tick() {
		if (f.constructionYard() == null) {
			for (Unit u : new ArrayList<>(f.units)) {
				if (u.type.role != UnitType.Role.DEPLOYER || u.order == Unit.Order.MOVE) continue;
				if (!match.deploy(u)) {
					Vec3 c = match.center();
					Vec3 step = new Vec3(c.x - u.pos().x, 0, c.z - u.pos().z).normalize().scale(12);
					u.orderMove(u.pos().add(step).add((random.nextDouble() - 0.5) * 10, 0, (random.nextDouble() - 0.5) * 10), false);
				}
			}
		}
		manageRepairs();
		manageLevel();
		manageConstruction();
		manageResearch();
		manageProduction();
		manageDefense();
		recallStragglers();
		manageOnward();
		manageAttacks();
		manageSuperweapon();
		manageWalls();
		manageTaps();
		manageAirRaid();
		manageSites();
		manageMercenaries();
		manageStorm();
		manageRain();
	}

	/** Hearth: call the Rainstorm on a crowd of enemy units (it burns the Nether, and washes the Blight's creep and strength away). */
	private void manageRain() {
		if (f.side != Side.HEARTH || f.level < Tech.RAIN_LEVEL || match.tick < f.rainReadyAt) return;
		Faction enemy = f.enemy();
		if (enemy == null) return;
		Unit best = null;
		int bestN = 3;
		for (Unit u : enemy.units) {
			if (!u.alive()) continue;
			int n = 0;
			for (Unit o : enemy.units) if (o.alive() && o.pos().distanceTo(u.pos()) < 12) n++;
			if (n > bestN) {
				bestN = n;
				best = u;
			}
		}
		if (best != null && match.rainstorm(f, best.pos()) == null) {
			com.lightvsblight.LightVsBlight.LOGGER.info("LVB AI: HEARTH Rainstorm on {} {} units", bestN, enemy.side);
		}
	}

	// ------------------------------------------------------------ tech levels

	/** Earliest match second the AI climbs to each Hearth level (the Blight's two levels use the 1st and 2nd). */
	private int levelTime(int to) {
		int[] t = tech ? new int[]{0, 100, 240, 420} : switch (difficulty) {
			case EASY -> new int[]{0, 160, 440, 760};
			default -> new int[]{0, 110, 330, 600};
		};
		if (f.side == Side.BLIGHT && to == 2) return t[2] + 60;
		return t[Math.min(to, 3)];
	}

	/** The next level is unlocked and its time has come: save up for it. */
	private boolean levelDue() {
		return f.levelBlocker() == null && match.playTicks >= 20 * levelTime(f.level + 1);
	}

	/** Mend what is under 70% health while there is Starshard to spare (the Hearth's Engineers work beside it). */
	private void manageRepairs() {
		if (Tune.f("ai.repair", 1f) <= 0) return;
		for (Building b : f.buildings) {
			if (b.type.isWall() || b.repairing) continue;
			if (b.canRepair() && b.hp < b.maxHp() * 0.7f && f.shards > 150) b.repairing = true;
		}
	}

	/** Lab knob ai.climb (SIDE.climb): seconds after a level's time from which the AI saves for it even beside a much bigger enemy army (-1 = never). */
	private final int climb;

	private boolean overdue() {
		return REBUILD && climb >= 0 && f.level < Tech.max(f.side) && !f.levelling && match.playTicks > 20 * (levelTime(f.level + 1) + climb);
	}

	/**
	 * The building the next level asks for, when that level's time is near and none stands. It used to wait its turn behind towers, research
	 * and an army that kept dying: on Normal, against a good player, the Hearth never built its Golem Forge and never left Stone.
	 */
	private BuildingType keyBuilding() {
		if (!REBUILD || climb < 0 || zac || f.level >= Tech.max(f.side) || match.playTicks < 20 * (levelTime(f.level + 1) - 120)) return null;
		BuildingType best = null;
		for (BuildingType t : Tech.needs(f.side, f.level + 1)) {
			if (f.count(t) > 0 || f.building == t || f.readyToPlace == t) return null;
			if (f.canBuild(t) && blockedUntil.getOrDefault(t, 0) <= match.playTicks && (best == null || t.cost < best.cost)) best = t;
		}
		return best;
	}

	private void manageLevel() {
		if (depotLost()) return;
		if (!levelDue()) return;
		if (tech && !zac) {
			// not at the price of an army the enemy walks over
			int army = 0;
			for (Unit u : f.units) if (isArmy(u)) army++;
			if (army < 6 || army < enemyArmy() * 0.5) return;
		}
		if (f.shards >= Tech.cost(f.side, f.level + 1) + 100) match.startLevelUp(f);
	}

	/** Blight: charge creepers marching on the enemy with Storm Call. */
	private void manageStorm() {
		if (f.side != Side.BLIGHT || f.level < Tech.STORM_LEVEL || match.tick < f.stormReadyAt) return;
		if (match.chargedCreepers(f) >= Tech.STORM_MAX) return;
		Faction enemy = f.enemy();
		for (Unit c : attackers) {
			if (c.type != UnitType.CREEPER || !c.alive() || c.charged) continue;
			// close to an enemy building, with a second creeper alongside
			boolean nearTarget = false;
			for (Building b : enemy.buildings) if (!b.destroyed && b.distanceTo(c.pos()) < 30) nearTarget = true;
			if (!nearTarget) continue;
			int buddies = 0;
			for (Unit o : attackers) if (o != c && o.type == UnitType.CREEPER && o.alive() && o.pos().distanceTo(c.pos()) < Tech.STORM_RADIUS) buddies++;
			if (buddies == 0) continue;
			if (match.stormCall(f, c.pos()) == null) {
				com.lightvsblight.LightVsBlight.LOGGER.info("LVB AI: BLIGHT Storm Call charges creepers at {} {}", (int) c.pos().x, (int) c.pos().z);
			}
			return;
		}
	}

	// ------------------------------------------------------------ neutral sites

	private final List<Unit> siteSquad = new ArrayList<>();
	private Sites.Site siteTarget;
	private int siteSince;
	private int siteRegroup;
	private int nextSiteCheck = 20 * 75;
	private int nextHire = 20 * 120;
	/** Squads sent to take a site (self-test reads this). */
	public int siteSquadsSent;

	/** Lab knob: 0 = the Gilded AI of v0.24, which called its village squads home halfway through the capture. */
	private static final boolean SITE_SENSE = Tune.f("ai.sites", 1f) > 0;

	/** Can this piglin or hoglin reach the village or den its squad is taking, and hold it until it is ours, before it turns? */
	private boolean canTakeVillage(Unit u) {
		if (siteTarget == null || siteTarget.kind == Sites.Kind.OUTPOST || !siteSquad.contains(u)) return false;
		double walk = Math.max(0, siteTarget.distanceTo(u.pos()) - siteTarget.kind.radius) / 3.5;
		double hold = siteTarget.kind.seconds - (siteTarget.capturing == f.side ? siteTarget.progress : 0);
		return u.zombifyLimit() - u.offRackTicks > 20 * (walk + hold + 3);
	}

	/** Sends a squad to hold a village, an outpost or a Beast Den, then leaves it there on guard. */
	private void manageSites() {
		siteSquad.removeIf(u -> !u.alive());
		if (siteTarget != null) {
			boolean taken = siteTarget.owner == f.side
					|| (siteTarget.kind == Sites.Kind.OUTPOST && (siteTarget.cleared || siteTarget.contacted.contains(f.side)));
			if (taken || siteSquad.size() < 2 || match.playTicks - siteSince > 20 * 150) {
				// whoever is left keeps guarding it (their post is there now) but is free for attack waves again
				attackers.removeAll(siteSquad);
				siteSquad.clear();
				siteTarget = null;
				nextSiteCheck = match.playTicks + 20 * 30;
			} else if (++siteRegroup % 8 == 0) {
				Vec3 at = siteTarget.pos();
				for (Unit u : siteSquad) {
					if (u.order == Unit.Order.IDLE && siteTarget.distanceTo(u.pos()) > siteTarget.kind.radius - 2) {
						u.orderMove(at.add((random.nextDouble() - 0.5) * 5, 0, (random.nextDouble() - 0.5) * 5), true);
					}
				}
			}
			return;
		}
		if (match.playTicks < nextSiteCheck || f.basePos == null || f.enemy().basePos == null) return;
		nextSiteCheck = match.playTicks + 20 * 20;
		List<Unit> pool = new ArrayList<>();
		for (Unit u : f.units) if (isArmy(u) && !attackers.contains(u) && !u.type.isFlyer()) pool.add(u);
		if (pool.size() < 6) return;
		Sites.Site best = null;
		double bestScore = Double.MAX_VALUE;
		for (Sites.Site s : match.sites.list) {
			if (s.owner == f.side) continue;
			if (s.kind == Sites.Kind.DEN && !Sites.DENS) continue;
			if (s.kind == Sites.Kind.OUTPOST) {
				// the Hearth walks up to talk (then hires there); the Blight walks in to consume it
				if (s.cleared) continue;
				// (the Gilded AI used to come back to talk again all game, and never got to the villages)
				if ((f.side == Side.HEARTH || SITE_SENSE && f.side == Side.NETHER) && (s.contacted.contains(f.side) || s.provoked.contains(f.side))) continue;
			}
			if (s.kind == Sites.Kind.VILLAGE && f.side == Side.HEARTH && s.owner == Side.BLIGHT && freeCleric() == null) continue;
			double home = s.distanceTo(f.basePos), away = s.distanceTo(f.enemy().basePos);
			double score = home - (s.kind == Sites.Kind.VILLAGE ? 25 : 0) + (away < home ? 60 : 0);
			if (score < bestScore) {
				bestScore = score;
				best = s;
			}
		}
		if (best == null) return;
		Sites.Site target = best;
		int want = target.kind == Sites.Kind.DEN ? 3 : target.kind == Sites.Kind.OUTPOST ? (f.side == Side.HEARTH || SITE_SENSE && f.side == Side.NETHER ? 2 : 4) : 5;
		if (target.owner != null && target.owner != Side.NEUTRAL) {
			// taking a site from the enemy is a fight: go in strength, and the Blight goes at night
			want = target.kind == Sites.Kind.DEN ? 6 : 8;
			if (f.side == Side.BLIGHT && !match.night) return;
			int defenders = 0;
			for (Unit e : f.enemy().units) if (e.alive() && e.type.damage > 0 && target.distanceTo(e.pos()) < 24) defenders++;
			if (pool.size() < want || defenders * 1.3 > Math.min(want, pool.size())) return;
		}
		pool.sort(java.util.Comparator.comparingDouble(u -> target.distanceTo(u.pos())));
		siteSquad.clear();
		if (target.kind == Sites.Kind.VILLAGE && target.owner == Side.BLIGHT && f.side == Side.HEARTH) siteSquad.add(freeCleric());
		for (Unit u : pool) {
			if (siteSquad.size() >= want) break;
			if (!siteSquad.contains(u)) siteSquad.add(u);
		}
		Vec3 at = target.pos();
		for (Unit u : siteSquad) {
			u.orderMove(at.add((random.nextDouble() - 0.5) * 5, 0, (random.nextDouble() - 0.5) * 5), true);
			attackers.add(u);
			u.inWave = true;
		}
		siteTarget = target;
		siteSince = match.playTicks;
		siteSquadsSent++;
		com.lightvsblight.LightVsBlight.LOGGER.info("LVB AI: {} sends {} units to take site {} ({})", f.side, siteSquad.size(), target.index, target.kind);
	}

	private Unit freeCleric() {
		for (Unit u : f.units) if (u.alive() && u.type == UnitType.CLERIC && !attackers.contains(u)) return u;
		return null;
	}

	/** Talked to an outpost and flush with Starshard: hire a band and send it at the enemy building nearest the outpost. */
	private void manageMercenaries() {
		if (depotLost()) return; // it hired them with the money for the new Depot, over and over
		if (match.playTicks < nextHire || !match.sites.canHire(f)) return;
		if (levelDue() && f.shards < Tech.cost(f.side, f.level + 1) + 800) return; // saving for the next level comes first
		Sites.Band band = null;
		for (Sites.Band b : Sites.Band.values()) {
			// the dearest it can spare the money for (a Ravager only when flush)
			if (match.sites.hireWait(f, b) <= 0 && f.shards > b.cost + (b == Sites.Band.RAVAGER ? 700 : 250) && (band != Sites.Band.VINDICATORS || b == Sites.Band.RAVAGER || random.nextBoolean())) band = b;
		}
		if (band == null) return;
		if (match.sites.hire(f, band, null) == null) {
			nextHire = match.playTicks + 20 * 150;
			com.lightvsblight.LightVsBlight.LOGGER.info("LVB AI: {} hires {}", f.side, band);
		}
	}

	// ------------------------------------------------------------ airship raids

	private Unit raidShip;
	private int raidStage; // 0 idle, 1 boarding, 2 flying out, 3 flying home
	private int raidStageSince;
	private int nextRaid = 20 * 200;
	private Vec3 raidTarget;
	private final List<Unit> raiders = new ArrayList<>();
	/** How many raids have reached their drop point (self-test reads this). */
	public int raidsDropped;

	/** Hearth: fly a squad over the walls and drop it on a Blight Tap far from the Heart. */
	private void manageAirRaid() {
		if (f.side != Side.HEARTH) return;
		if (raidShip != null && !raidShip.alive()) {
			raidShip = null;
			raidStage = 0;
			raiders.clear();
			nextRaid = match.playTicks + 20 * 120;
		}
		int since = match.playTicks - raidStageSince;
		switch (raidStage) {
			case 0 -> {
				if (match.playTicks < nextRaid) return;
				Unit ship = null;
				for (Unit u : f.units) if (u.type == UnitType.AIRSHIP && u.alive() && u.order == Unit.Order.IDLE) ship = u;
				if (ship == null) return;
				Vec3 target = raidTargetPick();
				if (target == null) return;
				List<Unit> pool = new ArrayList<>();
				for (Unit u : f.units) if (isArmy(u) && !attackers.contains(u) && u.type.canBeLoaded()) pool.add(u);
				Unit s0 = ship;
				pool.sort(java.util.Comparator.comparingDouble(u -> u.pos().distanceTo(s0.pos())));
				raiders.clear();
				for (Unit u : pool) {
					if (raiders.size() >= 4) break;
					raiders.add(u);
				}
				if (raiders.size() < 3) {
					raiders.clear();
					return;
				}
				raidShip = ship;
				raidTarget = target;
				raidStage = 1;
				raidStageSince = match.playTicks;
				for (Unit r : raiders) {
					r.orderMove(ship.pos(), false);
					attackers.add(r);
				}
				com.lightvsblight.LightVsBlight.LOGGER.info("LVB AI: Hearth air raid boarding, {} raiders, target {} {}", raiders.size(), (int) target.x, (int) target.z);
			}
			case 1 -> {
				raiders.removeIf(u -> !u.alive());
				raidShip.loadNearby(raiders);
				if (since % 60 == 0) {
					for (Unit r : raiders) if (!r.mob.isPassenger()) r.orderMove(raidShip.pos(), false);
				}
				int aboard = raidShip.cargo.size();
				if (aboard >= Math.min(4, raiders.size()) || (since > 20 * 30 && aboard >= 2)) {
					raidShip.orderMove(raidTarget, false);
					raidStage = 2;
					raidStageSince = match.playTicks;
					com.lightvsblight.LightVsBlight.LOGGER.info("LVB AI: Hearth air raid away with {} aboard", aboard);
				} else if (since > 20 * 50) {
					raidShip.unload();
					attackers.removeAll(raiders);
					raiders.clear();
					raidStage = 0;
					nextRaid = match.playTicks + 20 * 90;
				}
			}
			case 2 -> {
				double d = Math.hypot(raidShip.pos().x - raidTarget.x, raidShip.pos().z - raidTarget.z);
				if (d < 5 || (raidShip.order == Unit.Order.IDLE && d < 12) || since > 20 * 90) {
					raidShip.unload();
					for (Unit r : raiders) if (r.alive()) r.orderMove(raidTarget, true);
					raidsDropped++;
					com.lightvsblight.LightVsBlight.LOGGER.info("LVB AI: Hearth air raid dropped {} at {} {}", raiders.size(), (int) raidTarget.x, (int) raidTarget.z);
					Building yard = f.constructionYard();
					raidShip.orderMove(yard != null ? yard.center() : f.basePos, false);
					raidStage = 3;
					raidStageSince = match.playTicks;
				}
			}
			default -> {
				if (raidShip.order == Unit.Order.IDLE || since > 20 * 90) {
					raidStage = 0;
					raiders.clear();
					nextRaid = match.playTicks + 20 * 150;
				}
			}
		}
	}

	/** A Tap (or else any Blight building) as far from the Heart as possible: the soft spot. */
	private Vec3 raidTargetPick() {
		Faction enemy = f.enemy();
		Building heart = enemy.constructionYard();
		Vec3 home = heart != null ? heart.center() : enemy.basePos;
		if (home == null) return null;
		Building best = null;
		double bestScore = -1;
		for (Building b : enemy.buildings) {
			if (b.destroyed || b.type.isWall()) continue;
			double score = b.distanceTo(home) + (b.type == BuildingType.TAP ? 40 : 0);
			if (score > bestScore) {
				bestScore = score;
				best = b;
			}
		}
		return best != null ? best.approachPoint(f.basePos != null ? f.basePos : best.center()) : null;
	}

	/** Hearth: once established, throw a wall across the approach from the enemy base, with a gate-gap in the middle. */
	private void manageWalls() {
		if (depotLost()) return;
		if (wallBuilt || f.side != Side.HEARTH || match.playTicks < 20 * 150 || !f.has(BuildingType.MILITIA_HALL) || f.shards < 700) return;
		Building yard = f.constructionYard();
		Faction enemy = f.enemy();
		if (yard == null || enemy.basePos == null) return;
		wallBuilt = true;
		Vec3 home = yard.center();
		Vec3 dir = new Vec3(enemy.basePos.x - home.x, 0, enemy.basePos.z - home.z).normalize();
		Vec3 side = new Vec3(-dir.z, 0, dir.x);
		Vec3 mid = home.add(dir.scale(20));
		Vec3 a1 = mid.add(side.scale(3)), a2 = mid.add(side.scale(13));
		Vec3 b1 = mid.add(side.scale(-3)), b2 = mid.add(side.scale(-13));
		match.placeWall(f, (int) Math.floor(a1.x), (int) Math.floor(a1.z), (int) Math.floor(a2.x), (int) Math.floor(a2.z));
		match.placeWall(f, (int) Math.floor(b1.x), (int) Math.floor(b1.z), (int) Math.floor(b2.x), (int) Math.floor(b2.z));
		Vec3 g1 = mid.add(side.scale(2)), g2 = mid.add(side.scale(-2));
		match.placeWall(f, BuildingType.GATE, (int) Math.floor(g1.x), (int) Math.floor(g1.z), (int) Math.floor(g2.x), (int) Math.floor(g2.z));
	}

	/** Blight: switch on Greedy Roots where Hearth golems are picking at the same field, to starve them out. */
	private void manageTaps() {
		if (f.side != Side.BLIGHT || !f.research.contains(Research.GREEDY_ROOTS)) return;
		for (Building b : f.buildings) {
			if (b.type != BuildingType.TAP || !b.complete) continue;
			StarshardField field = match.fieldNear((int) b.centerX(), (int) b.centerZ(), Match.TAP_RANGE);
			if (field == null) continue;
			boolean contested = false;
			for (Unit u : f.enemy().units) {
				if (u.type == UnitType.COPPER_GOLEM && u.alive() && field.distanceTo(u.pos()) < 14) contested = true;
			}
			b.greedy = contested;
		}
	}

	// ------------------------------------------------------------ building

	/** Lab knob ai.super: Starshard a second the AI puts aside for its superweapon once it's allowed to build one (0 = before v0.43). */
	private final float superRate;
	private int superSince = -1;

	/** What should have been put aside for the superweapon by now: it grows, so soldiers and buildings get the rest. */
	private int superFund() {
		if (superRate <= 0 || zac || depotLost() || harvestBroken() || f.level < Tech.max(f.side)) {
			superSince = -1;
			return 0;
		}
		BuildingType weapon = f.side == Side.HEARTH ? BuildingType.BEACON_LANCE : f.side == Side.NETHER ? BuildingType.WITHER_ALTAR : BuildingType.ECLIPSE_ALTAR;
		if (f.count(weapon) > 0 || f.building == weapon || f.readyToPlace == weapon || !f.canBuild(weapon)) {
			superSince = -1;
			return 0;
		}
		if (superSince < 0) superSince = match.playTicks;
		return (int) Math.min(weapon.cost, (match.playTicks - superSince) / 20f * superRate * Math.min(1, f.incomeMult));
	}

	private void manageConstruction() {
		if (f.readyToPlace != null) {
			int[] spot = findSpot(f.readyToPlace);
			if (spot != null) {
				if (f.readyToPlace == BuildingType.PYLON) {
					needPylon = false;
					fieldPylons++;
				}
				if (f.count(f.readyToPlace) == 0 && (f.readyToPlace == BuildingType.DEPOT || f.readyToPlace == BuildingType.BASTION_VAULT)) {
					double toField = Double.MAX_VALUE;
					for (StarshardField fl : match.fields) toField = Math.min(toField, Math.hypot(fl.core.getX() - spot[0], fl.core.getZ() - spot[1]));
					match.event(f.side + " builds its first depot " + (int) toField + " blocks from the nearest field");
				}
				if (com.lightvsblight.game.MatchManager.DIAG && (f.readyToPlace == BuildingType.HEART_NODE || f.readyToPlace == BuildingType.TAP)) {
					StarshardField tf = freeFieldForTap();
					com.lightvsblight.LightVsBlight.LOGGER.info("LVB AI: {} placing {} at {} {}; target field {} core {} {} is {} blocks away, creep reaches it: {}",
							f.side, f.readyToPlace, spot[0], spot[1], tf == null ? "-" : tf.index, tf == null ? 0 : tf.core.getX(), tf == null ? 0 : tf.core.getZ(),
							tf == null ? -1 : (int) Math.hypot(tf.core.getX() - spot[0], tf.core.getZ() - spot[1]), tf != null && creepReaches(tf));
				}
				if (f.readyToPlace == BuildingType.HEART_NODE && homeNode) homeNode = false;
				else if (f.readyToPlace == BuildingType.HEART_NODE && lastTapTarget != null) nodesTowardTarget++;
				match.place(f, f.readyToPlace, spot[0], spot[1]);
				f.readyToPlace = null;
			} else {
				// no room: get the money back and skip this type for a while
				if (f.readyToPlace == BuildingType.TAP) tapMisses++;
				if (com.lightvsblight.game.MatchManager.DIAG) com.lightvsblight.LightVsBlight.LOGGER.info("LVB AI: {} found no spot for {}", f.side, f.readyToPlace);
				f.shards += f.readyToPlace.cost;
				boolean needsCreep = f.side == Side.BLIGHT && f.readyToPlace != BuildingType.TAP && f.readyToPlace != BuildingType.HEART_NODE;
				// the Blight is short of creep at home: grow a Heart Node there and try again soon
				if (needsCreep) homeNode = true;
				blockedUntil.put(f.readyToPlace, match.playTicks + 20 * (needsCreep ? 12 : 45));
				if (f.side == Side.HEARTH && f.readyToPlace != BuildingType.PYLON) needPylon = true;
				f.readyToPlace = null;
			}
			return;
		}
		if (f.building != null) return;
		sellForDepot();
		BuildingType next = nextBuilding();
		// saving for the next tech level: only economy buildings may dip into the savings
		int keep = levelDue() && next != BuildingType.TAP && next != BuildingType.GENERATOR && !depotLost()
				&& !(harvestBroken() && (next == harvestBuilding() || next == BuildingType.PYLON)) ? Tech.cost(f.side, f.level + 1) : 0;
		if (next != null && !next.isSuperweapon() && !next.isProducer() && next != BuildingType.GENERATOR) keep = Math.max(keep, superFund());
		if (next != null && f.shards >= next.cost + keep) {
			f.shards -= next.cost;
			f.noteSpent("buildings", next.cost);
			f.building = next;
			f.buildingProgress = 0;
		}
	}

	/** Lab knob ai.rebuild: 0 = the AI as it was before v0.42, which gave up once a person had broken its Depots. */
	private static final boolean REBUILD = Tune.f("ai.rebuild", 1f) > 0;

	/** What this side harvests with: Depots, Bastion Vaults or Taps. */
	private BuildingType harvestBuilding() {
		return f.side == Side.HEARTH ? BuildingType.DEPOT : f.side == Side.NETHER ? BuildingType.BASTION_VAULT : BuildingType.TAP;
	}

	/** The Hearth (or the Gilded) has lost every Depot: nothing its harvesters carry counts until one stands again. */
	private boolean depotLost() {
		BuildingType t = harvestBuilding();
		return (f.side == Side.HEARTH || REBUILD && f.side == Side.NETHER) && match.playTicks > 20 * 180 && f.count(t) == 0 && f.canBuild(t)
				&& f.building != t && f.readyToPlace != t;
	}

	/** The most Depots, Vaults or Taps this side has had at once. */
	private int harvestPeak;

	/** It had more Depots, Vaults or Taps than now: getting those back comes before a bigger army. */
	private boolean harvestBroken() {
		if (!REBUILD) return false;
		BuildingType t = harvestBuilding();
		int have = f.count(t);
		harvestPeak = Math.max(harvestPeak, have);
		return have < harvestPeak && f.building != t && f.readyToPlace != t;
	}

	/** No Depot and no money for one: give up a building the army can do without, as a person would. */
	private void sellForDepot() {
		if (!REBUILD || !depotLost() || f.building != null || f.readyToPlace != null) return;
		BuildingType need = harvestBuilding();
		int missing = need.cost - f.shards;
		if (missing <= 0) return;
		BuildingType[] spare = f.side == Side.HEARTH
				? new BuildingType[]{BuildingType.GHAST_DOCK, BuildingType.STABLES, BuildingType.WELL, BuildingType.LANTERN_TOWER, BuildingType.GOLEM_FORGE}
				: new BuildingType[]{BuildingType.GHAST_ROOST, BuildingType.HOGLIN_PEN, BuildingType.BRAZIER, BuildingType.FORTRESS};
		for (BuildingType t : spare) {
			for (Building b : f.buildings) {
				if (b.type != t || b.destroyed || !b.complete || b.type.cost / 2 < Math.min(missing, 150)) continue;
				match.event(f.side + " sells a " + t + " to pay for a " + need);
				f.shards += t.cost / 2;
				match.destroyBuilding(b);
				return; // one a second until it's enough
			}
		}
	}

	private BuildingType nextBuilding() {
		if (depotLost() && blockedUntil.getOrDefault(harvestBuilding(), 0) <= match.playTicks) return harvestBuilding();
		if (f.side == Side.HEARTH && f.has(BuildingType.TOWN_HALL) && f.powerMade - f.powerUsed < 20 && f.canBuild(BuildingType.GENERATOR)) {
			if (f.canBuild(BuildingType.REDSTONE_ENGINE) && f.count(BuildingType.REDSTONE_ENGINE) < 3 && f.shards >= BuildingType.REDSTONE_ENGINE.cost) {
				return BuildingType.REDSTONE_ENGINE;
			}
			return BuildingType.GENERATOR;
		}
		if (needPylon && f.canBuild(BuildingType.PYLON) && f.count(BuildingType.PYLON) < 10) return BuildingType.PYLON;
		if (homeNode && f.side == Side.BLIGHT && f.count(BuildingType.HEART_NODE) < 18 && !match.territory.stillSpreading(f)) return BuildingType.HEART_NODE;
		BuildingType key = keyBuilding();
		if (key != null && overdue() && !harvestBroken()) return key;
		BuildingType out = fieldDepotStep();
		if (out != null) return out;
		if (key != null) return key;
		BuildingType[] order = f.side == Side.HEARTH ? zac ? ZAC_ORDER : HEARTH_ORDER : f.side == Side.NETHER ? eco ? NETHER_ECO : NETHER_ORDER : eco ? BLIGHT_ECO : BLIGHT_ORDER;
		// the superweapon comes as soon as the top level allows it (full games: it used to wait behind a dozen
		// towers and generators and arrived at 30-45 minutes, or never)
		for (BuildingType t : order) {
			if (t.isSuperweapon() && f.count(t) == 0 && f.level >= Tech.level(t) && f.canBuild(t)
					&& blockedUntil.getOrDefault(t, 0) <= match.playTicks) {
				// until the money is there, everything else goes on: waiting for it here used to stop all building for the rest of
				// the match in most games (soldiers ate the 2500), lost barracks and towers included
				if (superRate <= 0 || f.shards >= t.cost) return t;
			}
		}
		if (f.side == Side.HEARTH && f.enemy() != null && f.enemy().side == Side.NETHER) {
			// against fire: every other Lantern Tower becomes a Well
			order = order.clone();
			int lanterns = 0;
			for (int i = 0; i < order.length; i++) if (order[i] == BuildingType.LANTERN_TOWER && lanterns++ % 2 == 0) order[i] = BuildingType.WELL;
		}
		if (TAP_FIRST == 2 && f.side == Side.BLIGHT) {
			order = order.clone();
			order[0] = BuildingType.TAP;
			order[2] = BuildingType.GRAVEYARD;
		}
		int[] seen = new int[BuildingType.values().length];
		for (BuildingType t : order) {
			seen[t.ordinal()]++;
			if (f.count(t) < seen[t.ordinal()]) {
				if (t != BuildingType.TAP && blockedUntil.getOrDefault(t, 0) > match.playTicks) continue;
				if (f.level < Tech.level(t) && f.prereqsMet(t)) continue; // needs the next tech level: build what we can meanwhile
				if (superRate > 0 && t.isSuperweapon() && f.level >= Tech.level(t)) continue; // being saved for, see superFund()
				if (!f.canBuild(t)) return null; // wait for prerequisites
				if (t == BuildingType.TAP) {
					StarshardField field = freeFieldForTap();
					if (field == null) continue;
					// Creep doesn't reach the field yet: grow a Heart Node toward it first.
					if (field != lastTapTarget) {
						lastTapTarget = field;
						nodesTowardTarget = 0;
						tapMisses = 0;
						// each node carries the creep roughly 9 blocks further; allow a few spare
						nodeBudget = (int) Math.ceil(creepGap(field) / 9.0) + 3;
					}
					// A Tap that found no spot means the creep only grazes the field: push another node in.
					boolean tapBlocked = blockedUntil.getOrDefault(t, 0) > match.playTicks;
					if (!creepReaches(field) || tapBlocked) {
						// Give up on a field after 5 nodes without reaching it (light in the way, cliffs, water).
						if (nodesTowardTarget >= nodeBudget || tapMisses >= 3) {
							fieldBlockedUntil.put(field, match.playTicks + 20 * 180);
							if (MatchManager.DIAG) diagnoseField(field);
							blockedUntil.remove(t);
							lastTapTarget = null;
							continue;
						}
						// let the last node's creep grow out before reaching further
						if (f.count(BuildingType.HEART_NODE) < 18 && blockedUntil.getOrDefault(BuildingType.HEART_NODE, 0) <= match.playTicks
								&& !match.territory.stillSpreading(f)) {
							return BuildingType.HEART_NODE;
						}
						continue;
					}
				}
				return t;
			}
		}
		// order exhausted: keep adding defenses and production slowly
		if (random.nextInt(4) == 0) {
			BuildingType extra = f.side == Side.HEARTH ? BuildingType.LANTERN_TOWER : f.side == Side.NETHER ? BuildingType.BRAZIER : BuildingType.BONE_SPIRE;
			if (f.canBuild(extra) && f.shards > 1500) return extra;
		}
		return null;
	}

	// ------------------------------------------------------------ a Depot beside the Starshard (the eco habit)

	/** A Depot or Vault standing within reach of a field: its harvesters hardly walk. */
	private int fieldDepots() {
		int n = 0;
		for (Building b : f.buildings) {
			if (b.destroyed || b.type != BuildingType.DEPOT && b.type != BuildingType.BASTION_VAULT) continue;
			for (StarshardField fl : match.fields) {
				if (fl.distanceTo(b.center()) < 20) {
					n++;
					break;
				}
			}
		}
		return n;
	}

	/** The nearest field on our half of the map without a Depot of ours beside it. */
	private StarshardField openField() {
		StarshardField best = null;
		Vec3 foe = f.enemy() == null ? null : f.enemy().basePos;
		for (StarshardField fl : match.fields) {
			if (fieldBlockedUntil.getOrDefault(fl, 0) > match.playTicks) continue;
			if (foe != null && fl.distanceTo(foe) < fl.distanceTo(f.basePos) * 0.9) continue;
			boolean served = false;
			for (Building b : f.buildings) {
				if (!b.destroyed && (b.type == BuildingType.DEPOT || b.type == BuildingType.BASTION_VAULT) && fl.distanceTo(b.center()) < 20) served = true;
			}
			if (!served && (best == null || fl.distanceTo(f.basePos) < best.distanceTo(f.basePos))) best = fl;
		}
		return best;
	}

	/** The spot 9 blocks short of a field, on our side of it. */
	private Vec3 shortOf(StarshardField fl) {
		Vec3 c = Vec3.atCenterOf(fl.core);
		Vec3 d = new Vec3(f.basePos.x - c.x, 0, f.basePos.z - c.z);
		return c.add(d.normalize().scale(Math.min(9, d.length())));
	}

	private int fieldPylons, lastPylons, lastFieldDepots;
	private StarshardField pylonField;

	/** Hearth: Copper Pylons out to the next field, then a Depot beside it. Null = nothing to do now. */
	private BuildingType fieldDepotStep() {
		if (!eco || f.side != Side.HEARTH) return null;
		// the pylons used to be counted once for the whole match: a line that had been broken and built again ran into the limit of
		// six, and the Hearth never went back to that field. A Depot or a pylon lost starts the count again.
		int standing = f.count(BuildingType.PYLON), depots = fieldDepots();
		if (REBUILD && (standing < lastPylons || depots < lastFieldDepots)) pylonField = null;
		lastPylons = standing;
		lastFieldDepots = depots;
		if (f.count(BuildingType.GENERATOR) == 0) return null;
		if (zac && (f.count(BuildingType.DEPOT) == 0 || f.countUnits(UnitType.COPPER_GOLEM) < 2)) return null;
		int have = depots, golems = f.countUnits(UnitType.COPPER_GOLEM);
		int want = have == 0 ? 1 : have == 1 ? golems >= 5 && match.playTicks > 20 * 200 ? 2 : 1 : match.playTicks > 20 * 540 && golems >= 8 ? 3 : 2;
		if (boom > 0) want = have == 0 ? 1 : have == 1 ? golems >= 5 ? 2 : 1 : golems >= 10 ? 3 : 2;
		if (have >= want || !f.canBuild(BuildingType.DEPOT) || blockedUntil.getOrDefault(BuildingType.DEPOT, 0) > match.playTicks) return null;
		StarshardField fl = openField();
		if (fl == null) return null;
		if (fl != pylonField) {
			pylonField = fl;
			fieldPylons = 0;
		}
		Vec3 at = shortOf(fl);
		if (match.nearGrid(f, at.x, at.z)) return BuildingType.DEPOT;
		if (fieldPylons >= 6 || blockedUntil.getOrDefault(BuildingType.PYLON, 0) > match.playTicks) {
			fieldBlockedUntil.put(fl, match.playTicks + 20 * 180); // cliffs or water in the way
			if (REBUILD) pylonField = null;
			return null;
		}
		return BuildingType.PYLON;
	}

	private int nodeBudget = 5;
	/** Heart Nodes placed while working toward the current Tap field, and Taps that found no spot there. */
	private int nodesTowardTarget, tapMisses;

	/** How far the nearest creep is from a field's core (blocks). */
	private double creepGap(StarshardField field) {
		int cx = field.core.getX(), cz = field.core.getZ();
		double nearest = 120;
		for (int dx = -100; dx <= 100; dx += 2) {
			for (int dz = -100; dz <= 100; dz += 2) {
				double d = Math.hypot(dx, dz);
				if (d < nearest && match.territory.isCreep(cx + dx, cz + dz)) nearest = d;
			}
		}
		return nearest;
	}

	/** Test runs: why the creep couldn't get to a field. */
	private void diagnoseField(StarshardField field) {
		int cx = field.core.getX(), cz = field.core.getZ();
		double nearest = Double.MAX_VALUE;
		int nx = 0, nz = 0;
		for (int dx = -40; dx <= 40; dx++) {
			for (int dz = -40; dz <= 40; dz++) {
				if (match.territory.isCreep(cx + dx, cz + dz)) {
					double d = Math.hypot(dx, dz);
					if (d < nearest) {
						nearest = d;
						nx = cx + dx;
						nz = cz + dz;
					}
				}
			}
		}
		com.lightvsblight.LightVsBlight.LOGGER.info("LVB AI: BLIGHT gives up on field {} for now after {} nodes; nearest creep {} blocks from the core at {} {}",
				field.index, nodeBudget, (int) nearest, nx, nz);
		if (nearest == Double.MAX_VALUE) return;
		for (int step = 1; step <= 6; step++) {
			double t = step / 6.0;
			int x = (int) Math.round(nx + (cx - nx) * t), z = (int) Math.round(nz + (cz - nz) * t);
			int y = match.groundBlockY(x, z);
			net.minecraft.core.BlockPos p = new net.minecraft.core.BlockPos(x, y, z);
			com.lightvsblight.LightVsBlight.LOGGER.info("LVB AI:   {} {} ground={} y={} lit={} walk={} node: {} / tap: {}", x, z,
					match.level.getBlockState(p).getBlock().getDescriptionId(), y, match.territory.isLit(x + 0.5, z + 0.5),
					match.walk != null && match.walk.reachable(x, z), match.canPlace(f, BuildingType.HEART_NODE, x, z), match.canPlace(f, BuildingType.TAP, x, z));
		}
	}

	private StarshardField freeFieldForTap() {
		StarshardField best = null;
		double bestD = Double.MAX_VALUE;
		for (StarshardField field : match.fields) {
			if (fieldBlockedUntil.getOrDefault(field, 0) > match.playTicks) continue;
			boolean taken = false;
			for (Building b : match.buildings) {
				if (b.type == BuildingType.TAP && !b.destroyed && match.fieldNear((int) b.centerX(), (int) b.centerZ(), Match.TAP_RANGE) == field) taken = true;
			}
			if (taken) continue;
			double d = field.distanceTo(f.basePos);
			if (d < bestD) {
				bestD = d;
				best = field;
			}
		}
		return best;
	}

	/** Searches around a goal point for a legal spot. */
	private static final boolean DEPOT_SIDE = Tune.f("ai.depot", 1f) > 0;

	private int[] findSpot(BuildingType type) {
		Vec3 goal = f.basePos;
		double maxR = 42;
		boolean toOpenField = false;
		if (eco && !needPylon && f.side == Side.HEARTH && (type == BuildingType.PYLON || type == BuildingType.DEPOT && !(zac && f.count(type) == 0)) && openField() != null) {
			goal = shortOf(openField());
			maxR = 75;
			toOpenField = true;
		} else if (type == BuildingType.PORTAL && f.enemy() != null && f.enemy().basePos != null) {
			// portals reach out: every other one toward a field, the rest toward the enemy (forward posts for the network)
			StarshardField fieldGoal = nearestUnclaimedField();
			Vec3 e = f.enemy().basePos;
			goal = f.count(BuildingType.PORTAL) % 2 == 0 && fieldGoal != null ? Vec3.atCenterOf(fieldGoal.core)
					: f.basePos.add(e.subtract(f.basePos).scale(0.5));
			maxR = 60;
		} else if (type == BuildingType.HEART_NODE && homeNode) {
			maxR = 30; // a node at home widens the creep for production buildings
		} else if (type == BuildingType.TAP || type == BuildingType.HEART_NODE
				|| ((type == BuildingType.DEPOT || type == BuildingType.BASTION_VAULT) && f.count(type) >= (eco && f.side == Side.NETHER ? 0 : 1)) // every depot after the first goes out by a field
				|| (type == BuildingType.PYLON)) {
			StarshardField target = (type == BuildingType.TAP || type == BuildingType.HEART_NODE) && freeFieldForTap() != null
					? freeFieldForTap() : eco && type == BuildingType.BASTION_VAULT && openField() != null ? openField() : nearestUnclaimedField();
			if (target != null) goal = Vec3.atCenterOf(target.core);
			maxR = 60;
		}
		Building yard = f.constructionYard();
		Vec3 home = yard != null ? yard.center() : f.basePos;
		// the first Depot or Vault goes on the crystals' side of the yard (it used to land anywhere round it, and the
		// harvesters walked round the base all game)
		StarshardField homeField = null;
		if (DEPOT_SIDE && !toOpenField && f.count(type) == 0 && (type == BuildingType.DEPOT || type == BuildingType.BASTION_VAULT)) {
			for (StarshardField fl : match.fields) {
				if (homeField == null || fl.distanceTo(home) < homeField.distanceTo(home)) homeField = fl;
			}
		}
		// the search has to reach the goal: until v0.35 it stopped 60 blocks from home, and every field but the first lies
		// further out (the Blight put node after node on that edge and never got a second Tap)
		if (eco && goal != f.basePos) maxR = Math.max(maxR, Math.min(130, Math.hypot(goal.x - home.x, goal.z - home.z) + 8));
		boolean atHome = goal == f.basePos;
		double ring = 9 + spread * random.nextDouble() * 24, gap = 1 + spread * 7;
		List<double[]> candidates = new ArrayList<>();
		for (int dx = -(int) maxR; dx <= maxR; dx += 2) {
			for (int dz = -(int) maxR; dz <= maxR; dz += 2) {
				int cx = (int) Math.floor(home.x) + dx, cz = (int) Math.floor(home.z) + dz;
				double toGoal = Math.hypot(cx - goal.x, cz - goal.z);
				double toHome = Math.hypot(cx - home.x, cz - home.z);
				double score = atHome ? Math.abs(toHome - ring) + crowding(type, cx, cz, gap) + random.nextDouble() * 3 : toGoal + random.nextDouble() * 2;
				if (homeField != null) score += Math.hypot(cx - homeField.core.getX(), cz - homeField.core.getZ()) * 0.5;
				if (type == BuildingType.PYLON && !toOpenField) score = -toHome * 0.6 + toGoal * 0.4 + random.nextDouble() * 4; // push the grid outward
				if (goal == f.basePos && toHome < 7) score += 20; // keep the yard surroundings free
				if (type == BuildingType.HEART_NODE && homeNode) score = Math.abs(toHome - 15) + random.nextDouble() * 4; // on the edge of the home creep
				candidates.add(new double[]{score, cx, cz});
			}
		}
		candidates.sort((a, b) -> Double.compare(a[0], b[0]));
		int[] best = null;
		int tested = 0;
		for (int i = 0; i < candidates.size() && tested < 400; i++) {
			double[] c = candidates.get(i);
			int cx = (int) c[1], cz = (int) c[2];
			if (!plausible(type, cx, cz)) continue;
			tested++;
			if (match.canPlace(f, type, cx, cz) == null) {
				best = new int[]{(int) c[1], (int) c[2]};
				break;
			}
		}
		return best;
	}

	/** How far short of the wanted gap a spot leaves the nearest of our own buildings. */
	private double crowding(BuildingType type, int cx, int cz, double gap) {
		if (spread < 0.15f) return 0;
		double nearest = 99;
		Vec3 p = new Vec3(cx + 0.5, 0, cz + 0.5);
		for (Building b : f.buildings) if (!b.destroyed && !b.type.isWall() && b.type != BuildingType.PYLON) nearest = Math.min(nearest, b.distanceTo(p) - type.sizeX / 2.0);
		return Math.max(0, gap - nearest) * 1.5;
	}

	private boolean creepReaches(StarshardField field) {
		int cx = field.core.getX(), cz = field.core.getZ();
		for (int dx = -12; dx <= 12; dx += 2)
			for (int dz = -12; dz <= 12; dz += 2)
				if (dx * dx + dz * dz <= 144 && match.creepNear(cx + dx, cz + dz, 4)) return true;
		return false;
	}

	/** Quick rejection before the full placement check. */
	private boolean plausible(BuildingType type, int cx, int cz) {
		if (f.side == Side.HEARTH) return type == BuildingType.TOWN_HALL || match.nearGrid(f, cx + 0.5, cz + 0.5);
		if (f.side == Side.NETHER) {
			if (match.territory.isWet(cx + 0.5, cz + 0.5)) return false;
			return switch (type) {
				case GREAT_PORTAL -> true;
				case PORTAL -> match.groundNear(Side.NETHER, cx, cz, 3);
				default -> match.groundNear(Side.NETHER, cx, cz, Match.RACK_TOUCH ? 4 : 2);
			};
		}
		if (match.territory.isLit(cx + 0.5, cz + 0.5)) return false;
		return switch (type) {
			case HEART -> true;
			case HEART_NODE -> match.creepNear(cx, cz, 3);
			case TAP -> match.fieldNear(cx, cz, Match.TAP_RANGE) != null && match.creepNear(cx, cz, 5);
			default -> match.territory.isCreep(cx, cz);
		};
	}

	private StarshardField nearestUnclaimedField() {
		StarshardField best = null;
		double bestD = Double.MAX_VALUE;
		for (StarshardField field : match.fields) {
			double d = field.distanceTo(f.basePos);
			if (d < bestD && d > 20) {
				bestD = d;
				best = field;
			}
		}
		return best;
	}

	// ------------------------------------------------------------ research and units

	private void manageResearch() {
		if (depotLost()) return;
		BuildingType key = keyBuilding();
		for (Building b : f.buildings) {
			if (!b.complete || b.destroyed || b.researching != null) continue;
			for (Research r : Research.at(b.type)) {
				if (f.research.contains(r) || f.level < r.level || f.shards < r.cost + 50) continue;
				if (zac && r != Research.COPPER_CARTS && match.playTicks < 20 * 600) continue;
				// without a Tap the Blight earns next to nothing: soldiers, nodes and the Tap come first
				if (eco && needsFirstTap() && f.shards < r.cost + 1000) continue;
				if (levelDue() && !(zac && r == Research.COPPER_CARTS) && r != Research.DEEP_ROOTS && f.shards - r.cost < Tech.cost(f.side, f.level + 1) + 100) continue; // the level comes first
				if (r != Research.DEEP_ROOTS && f.shards - r.cost < superFund()) continue;
				if (key != null && r != Research.DEEP_ROOTS && r != Research.COPPER_CARTS && f.shards - r.cost < key.cost) continue;
				boolean busy = false;
				for (Building o : f.buildings) busy |= o.researching == r;
				if (busy) continue;
				f.shards -= r.cost;
				f.noteSpent("research", r.cost);
				b.researching = r;
				b.researchProgress = 0;
				break;
			}
		}
	}

	/** Lab knob: 0 = the Blight AI buys 700 of research before its first Tap (before v0.28); 2 = the Tap even before the Graveyard. */
	private static final int TAP_FIRST = (int) Tune.f("ai.tapfirst", 1f);

	/** The Blight without a working Tap has next to no income: everything else waits for it (for the first 10 minutes). */
	private boolean needsFirstTap() {
		if (TAP_FIRST == 0 || f.side != Side.BLIGHT || match.playTicks > 20 * 600) return false;
		for (Building b : f.buildings) if (b.type == BuildingType.TAP && !b.destroyed && b.complete) return false;
		return true;
	}

	/** The cheapest research one of our idle buildings could start now, or null. */
	private Research nextResearch() {
		if (needsFirstTap() || rushing()) return null;
		Research best = null;
		for (Building b : f.buildings) {
			if (!b.complete || b.destroyed || b.researching != null) continue;
			for (Research r : Research.at(b.type)) {
				if (f.research.contains(r) || f.level < r.level) continue;
				boolean busy = false;
				for (Building o : f.buildings) busy |= o.researching == r;
				if (!busy && r == Research.DEEP_ROOTS) return r; // it pays for the rest
				if (!busy && (best == null || r.cost < best.cost)) best = r;
			}
		}
		return best;
	}

	private void manageProduction() {
		// harvesters first
		if (f.side == Side.HEARTH) {
			int depots = f.count(BuildingType.DEPOT);
			int golems = f.countUnits(UnitType.COPPER_GOLEM);
			// three golems a depot (up to 8): with two a depot the Hearth ran its whole game on 3-4 and earned least
			int fieldSide = eco ? fieldDepots() : 0;
			int most = boom > 0 ? Math.min(boom, fieldSide * 7 + (depots - fieldSide) * 3 + 2) : eco ? Math.min(13, fieldSide * 4 + (depots - fieldSide) * 2 + 2) : Math.min(8, depots * 3 + 1);
			if (depots > 0 && golems < most) queue(UnitType.COPPER_GOLEM);
			if (f.canTrain(UnitType.AIRSHIP) && f.countUnits(UnitType.AIRSHIP) == 0 && f.shards > 900) queue(UnitType.AIRSHIP);
		}
		if (f.side == Side.NETHER) {
			// relight fallen portals first: they hold the netherrack and the network together
			for (Building b : new ArrayList<>(f.buildings)) {
				if (b.type == BuildingType.PORTAL_FRAME && b.relightAt < 0 && f.shards >= 125) match.relight(f, b);
			}
			if (f.countUnits(UnitType.STRIDER) < 2 && f.canTrain(UnitType.STRIDER) && f.shards > 600) queue(UnitType.STRIDER);
			int vaults = f.count(BuildingType.BASTION_VAULT);
			if (f.countUnits(UnitType.EMBER_GLUTTON) < (boom > 0 ? Math.min(boom, Math.max(1, vaults) * Faction.roomEach(f.side)) : eco ? Math.min(12, vaults * 3 + 3) : Math.min(7, vaults * 2 + 3))) queue(UnitType.EMBER_GLUTTON);
		}
		int army = 0;
		for (Unit u : f.units) if (isArmy(u)) army++;
		int reserve = 0;
		// ai.army: units per game minute the AI wants standing before it saves for buildings (0 = the shipped flat 8)
		int wantArmy = (int) Math.max(8, Math.min(Tune.f("ai.armyMax", 45f), Tune.f(f.side.name() + ".ai.army", Tune.f("ai.army", 0f)) * match.playTicks / 1200f));
		if (mass) wantArmy = Math.max(wantArmy, Math.min(40, 4 + (int) (Tune.f("mass.army", 1.2f) * match.playTicks / 1200 * (REBUILD ? Math.min(1, f.incomeMult) : 1))));
		if (rushing() && f.buildings.size() >= 5) wantArmy = 30;
		if (zac && match.playTicks < 20 * 900) {
			// five soldiers to hold the door, everything else goes into the way to Iron Golems, and then into those
			int guard = 0, iron = f.countUnits(UnitType.IRON_GOLEM);
			for (Unit u : f.units) if (isArmy(u) && u.type != UnitType.IRON_GOLEM) guard++;
			BuildingType next = f.building == null && f.readyToPlace == null ? nextBuilding() : null;
			boolean forge = f.canTrain(UnitType.IRON_GOLEM);
			if (guard < 5 && f.canTrain(UnitType.MILITIA) && f.shards > 150) queue(UnitType.MILITIA);
			if (forge && (iron < 4 || next == null || f.shards > next.cost + 500)) queue(UnitType.IRON_GOLEM);
			return;
		}
		if (f.building == null && f.readyToPlace == null && army >= wantArmy) {
			BuildingType next = nextBuilding();
			if (next != null) reserve = next.cost;
		}
		// save for the level only while the army can hold: an army much smaller than the enemy's keeps training
		boolean holding = army >= Math.max(6, enemyArmy() * Tune.f("ai.hold", 0.6f)) && army >= wantArmy * 0.75;
		// a level long overdue: against a person's bigger army it waited for ever, and the Hearth never saw Redstone
		boolean quiet = f.basePos == null || enemyUnitsNear(f.basePos, 40) < 4;
		if (!holding && levelDue() && army >= 6 && overdue() && quiet) holding = true;
		if (army >= 6 && overdue() && quiet && f.building == null && f.readyToPlace == null) {
			BuildingType key = keyBuilding();
			if (key != null) reserve = Math.max(reserve, key.cost);
		}
		if (levelDue() && holding) reserve = Math.max(reserve, Tech.cost(f.side, f.level + 1));
		else if (army >= Math.max(6, enemyArmy() * 0.4) && quiet && superFund() > 0) reserve = Math.max(reserve, superFund());
		// and likewise for the next research (full games: needing 600 spare, the Hearth AI researched nothing in most games)
		else if (holding) {
			Research r = nextResearch();
			if (r != null) reserve = Math.max(reserve, r.cost);
		}
		// no Depot, no income: save for a new one (full games: the Hearth AI spent its last trickle on Militia for 20 minutes)
		if (needsFirstTap() && army >= 5 && f.building != BuildingType.TAP) reserve = Math.max(reserve, BuildingType.TAP.cost);
		if (depotLost() && army >= 3) reserve = Math.max(reserve, harvestBuilding().cost);
		if (army >= 5 && f.building == null && f.readyToPlace == null && harvestBroken()) {
			BuildingType next = nextBuilding();
			if (next == harvestBuilding() || next == BuildingType.PYLON || next == BuildingType.HEART_NODE) reserve = Math.max(reserve, next.cost);
		}
		if (f.shards < reserve + 100) return;
		List<UnitType> options = new ArrayList<>();
		for (UnitType t : UnitType.values()) {
			if (!f.canTrain(t) || t.role == UnitType.Role.HARVESTER || t.role == UnitType.Role.TRANSPORT) continue;
			if (t.nightOnly() && !match.night) continue;
			int weight = switch (t) {
				case MILITIA, ZOMBIE -> 5;
				case CROSSBOWMAN, SKELETON, SPIDER -> 4;
				case WOLF, SNOW_GOLEM -> 2;
				case GIANT -> 5;
				case IRON_GOLEM, ENDERMAN, CREEPER, LANCER, PHANTOM, SKELETON_HORSEMAN -> 3;
				case CAMEL_RIDER -> 2;
				case PIGLIN -> 5;
				case PIGLIN_CROSSBOW -> 4;
				case HOGLIN, MAGMA_CUBE, PIGLIN_BRUTE, WITHER_SKELETON, BLAZE -> 3;
				case GHAST -> 2;
				case SIEGE_GOLEM -> 2;
				case CLERIC, WITCH, ENGINEER -> 1;
				case WARDEN -> Tune.f("ai.warden", 1f) > 0 ? 12 : 2; // the Deep Shrieker is built for it
				default -> 1;
			};
			if (mix) weight = smartWeight(t, weight);
			if (weight <= 0) continue;
			if (t == UnitType.SNOW_GOLEM) {
				// snowballs are for fire: against the others they lose almost every fight (duels), so only a few
				if (f.enemy() != null && f.enemy().side == Side.NETHER) weight += 3;
				else if (f.countUnits(UnitType.SNOW_GOLEM) >= 2) continue;
			}
			if (t == UnitType.CLERIC && f.countUnits(UnitType.CLERIC) >= 3) continue;
			if (t == UnitType.ENGINEER && f.countUnits(UnitType.ENGINEER) >= 2) continue;
			if (t == UnitType.WITCH && f.countUnits(UnitType.WITCH) >= 3) continue;
			if (t.limit() > 0 && f.countUnits(t) >= t.limit()) continue;
			for (int i = 0; i < weight; i++) options.add(t);
		}
		if (options.isEmpty()) return;
		if (Tune.f(f.side.name() + ".ai.save", Tune.f("ai.save", 1f)) > 0) {
			trainWanted(options, reserve, army);
			return;
		}
		for (int tries = 0; tries < 2; tries++) {
			queue(options.get(random.nextInt(options.size())));
		}
	}

	/** Which units earn their price (lab: Starshard killed per Starshard lost; duels). The strong ones first, the weak ones as filler. */
	private int smartWeight(UnitType t, int weight) {
		boolean undead = f.enemy() != null && f.enemy().side == Side.BLIGHT, gilded = f.enemy() != null && f.enemy().side == Side.NETHER;
		return switch (t) {
			case WOLF -> 0;
			case SPIDER, MAGMA_CUBE -> 1;
			case IRON_GOLEM -> undead ? 9 : 6;
			case SIEGE_GOLEM -> 5;
			case LANCER -> 2;
			case CROSSBOWMAN -> 6;
			case CLERIC, WITCH -> 2;
			case SKELETON -> 8;
			case GIANT -> 9;
			case SKELETON_HORSEMAN, ENDERMAN -> 3;
			case WARDEN -> 14;
			case PIGLIN_CROSSBOW -> 7;
			case PIGLIN_BRUTE, WITHER_SKELETON -> 6;
			case GHAST -> 5;
			case SNOW_GOLEM -> gilded ? 4 : 1;
			default -> weight;
		};
	}

	/** The unit the AI has picked and is saving for, and when it gives up on it. */
	private UnitType wanted;
	private int wantedUntil;

	/**
	 * Picks a unit and saves until it can pay for it. (Picking one and dropping it when it was too dear meant cheap
	 * infantry always ate the money: in whole games no AI ever raised a Warden or a Ghast.) With a small army or the
	 * enemy at the door it takes whatever it can afford now.
	 */
	private void trainWanted(List<UnitType> options, int reserve, int army) {
		boolean hurry = army < 8 || army < enemyArmy() * 0.5 || (f.basePos != null && enemyUnitsNear(f.basePos, 40) >= 4);
		for (int tries = 0; tries < 3; tries++) {
			if (wanted == null || !options.contains(wanted) || match.playTicks > wantedUntil) {
				wanted = options.get(random.nextInt(options.size()));
				wantedUntil = match.playTicks + 20 * 60;
			}
			if (f.shards < wanted.cost + reserve + 50) {
				if (!hurry) return; // keep saving
				List<UnitType> cheap = new ArrayList<>(options);
				cheap.removeIf(t -> t.cost > f.shards);
				if (cheap.isEmpty()) return;
				queue(cheap.get(random.nextInt(cheap.size())));
				return;
			}
			queue(wanted);
			wanted = null;
		}
	}

	private int enemyUnitsNear(Vec3 p, double r) {
		int n = 0;
		for (Unit e : f.enemy().units) if (e.alive() && e.type.damage > 0 && e.pos().distanceTo(p) <= r) n++;
		return n;
	}

	private void queue(UnitType t) {
		if (f.pop() + t.pop > Faction.POP_CAP || f.shards < t.cost || !f.hasRoomFor(t)) return;
		Building best = null;
		for (Building b : f.buildings) {
			if (b.type == t.producer && b.complete && !b.destroyed && (best == null || b.queue.size() < best.queue.size())) best = b;
		}
		if (best == null || best.queue.size() >= 2) return;
		f.shards -= t.cost;
		f.noteSpent("units", t.cost);
		f.trained.merge(t.name(), 1, Integer::sum);
		best.queue.add(t);
	}

	// ------------------------------------------------------------ fighting

	private int enemyArmy() {
		int n = 0;
		if (f.enemy() == null) return 0;
		for (Unit u : f.enemy().units) if (u.alive() && u.type.damage > 0 && u.type.role != UnitType.Role.HARVESTER) n++;
		return n;
	}

	private boolean homeNode;

	private boolean isArmy(Unit u) {
		return u.alive() && !u.aiIgnore && u.type.role != UnitType.Role.HARVESTER && u.type.role != UnitType.Role.DEPLOYER && u.type.role != UnitType.Role.TRANSPORT;
	}

	private void manageDefense() {
		Building hurt = null;
		for (Building b : f.buildings) {
			if (match.tick - b.lastHurtTick < 100 && !b.testOnly) {
				hurt = b;
				break;
			}
		}
		Vec3 threat = null;
		if (hurt != null) threat = hurt.center();
		if (threat == null && f.basePos != null) {
			// harvesters under attack on our side of the map get help too
			for (Unit h : f.units) {
				if (h.alive() && h.type.role == UnitType.Role.HARVESTER && match.tick - h.lastHurtTick < 100
						&& h.lastAttacker != null && h.lastAttacker.faction != f && h.pos().distanceTo(f.basePos) < 70) {
					threat = h.pos();
					break;
				}
			}
		}
		if (threat == null) {
			for (Unit enemy : f.enemy().units) {
				if (!enemy.alive()) continue;
				for (Building b : f.buildings) {
					if (!b.testOnly && b.distanceTo(enemy.pos()) < 18) {
						threat = enemy.pos();
						break;
					}
				}
				if (threat != null) break;
			}
		}
		if (threat == null) {
			if (post && match.tick >= nextPost) standGuard();
			return;
		}
		for (Unit u : f.units) {
			if (!isArmy(u) || attackers.contains(u)) continue;
			if (u.order == Unit.Order.IDLE) u.orderMove(threat, true);
		}
	}

	private int nextPost;

	/** Between attacks the army stands at the harvest building nearest the enemy, not in the middle of the base (v0.36). */
	private void standGuard() {
		nextPost = match.tick + 100;
		if (f.basePos == null || f.enemy().basePos == null) return;
		Building at = null;
		double nearest = Double.MAX_VALUE;
		for (Building b : f.buildings) {
			if (b.destroyed || !b.complete || b.testOnly || b.type != BuildingType.DEPOT && b.type != BuildingType.BASTION_VAULT && b.type != BuildingType.TAP) continue;
			if (b.distanceTo(f.basePos) > 110) continue;
			double d = b.distanceTo(f.enemy().basePos);
			if (d < nearest) {
				nearest = d;
				at = b;
			}
		}
		if (at == null) return;
		Vec3 c = at.center();
		// a little toward the enemy; the Gilded stay on the vault's own netherrack
		double out = f.side == Side.NETHER ? 4 : 9, d = Math.max(1, Math.hypot(f.enemy().basePos.x - c.x, f.enemy().basePos.z - c.z));
		Vec3 stand = c.add((f.enemy().basePos.x - c.x) / d * out, 0, (f.enemy().basePos.z - c.z) / d * out);
		for (Unit u : f.units) {
			if (!isArmy(u) || attackers.contains(u) || u.recalled || u.order != Unit.Order.IDLE || u.pos().distanceTo(stand) < 16) continue;
			u.orderMove(stand.add((random.nextDouble() - 0.5) * 10, 0, (random.nextDouble() - 0.5) * 10), true);
		}
	}

	/** Nether units that have been off netherrack too long head home before they turn zombified. */
	private void recallStragglers() {
		if (f.side != Side.NETHER || match.tick % 20 != 0) return;
		Building home = null;
		for (Unit u : f.units) {
			if (!u.alive() || !u.type.zombifies() || u.aiIgnore || u.mob.isPassenger() || u.recalled) continue;
			if (u.offRackTicks < u.zombifyLimit() * 0.4) continue;
			if (SITE_SENSE && (match.sites.sheltered(f, u.pos()) || canTakeVillage(u))) continue;
			// a unit that has reached the enemy fights on instead of walking out of the battle
			if (Tune.f("ai.recall", 1f) > 0 && attackers.contains(u) && enemyWithin(u.pos(), 20)) continue;
			Building near = nearestNetherBuilding(u.pos());
			if (near == null) return;
			u.orderMove(near.door(), false);
			u.recalled = true;
			attackers.remove(u);
			f.recalls++;
		}
		for (Unit u : f.units) if (u.recalled && u.offRackTicks == 0) u.recalled = false;
	}

	private boolean enemyWithin(Vec3 p, double r) {
		for (Unit e : f.enemy().units) if (e.alive() && e.pos().distanceTo(p) <= r) return true;
		for (Building b : f.enemy().buildings) if (!b.destroyed && b.distanceTo(p) <= r) return true;
		return false;
	}

	private Building nearestNetherBuilding(Vec3 p) {
		Building best = null;
		double bestD = Double.MAX_VALUE;
		for (Building b : f.buildings) {
			if (b.destroyed || !b.complete) continue;
			double d = b.distanceTo(p);
			if (d < bestD) {
				bestD = d;
				best = b;
			}
		}
		return best;
	}

	/** Lab knobs: minutes without an attack before a clearly stronger army goes anyway (0 = never, before v0.28), and how much stronger. */
	private static final float PRESS_MINUTES = Tune.f("ai.press", 4f), PRESS_EDGE = Tune.f("ai.pressEdge", 1.2f);
	private int lastWaveAt;

	/** Starshard the fighting units in a list are worth. */
	private int worth(List<Unit> units) {
		int sum = 0;
		for (Unit u : units) if (isArmy(u)) sum += u.type.cost;
		return sum;
	}

	/** What the enemy has within reach of a point, in Starshard: soldiers by their health, and towers that shoot. */
	private double strengthAt(Faction side, Vec3 p, double r) {
		double sum = 0;
		for (Unit u : side.units) {
			if (!u.alive() || u.type.role == UnitType.Role.HARVESTER || u.type.role == UnitType.Role.DEPLOYER || u.type.role == UnitType.Role.TRANSPORT) continue;
			if (u.pos().distanceTo(p) <= r) sum += Math.max(30, u.type.cost) * u.mob.getHealth() / u.mob.getMaxHealth();
		}
		for (Building b : side.buildings) if (!b.destroyed && b.complete && b.type.attackDamage > 0 && b.distanceTo(p) <= r) sum += 350;
		return sum;
	}

	/** Waves pulled out of a fight they were losing (full games log it). */
	public int retreats;

	/** A wave that meets something much stronger turns round while it still can, and comes back with the next one. */
	private void manageRetreat() {
		if (attackers.size() < 3 || f.basePos == null) return;
		double x = 0, z = 0;
		int n = 0;
		for (Unit u : attackers) {
			if (!u.inWave || siteSquad.contains(u)) continue;
			x += u.pos().x;
			z += u.pos().z;
			n++;
		}
		if (n < 3) return;
		Unit mid = null;
		Vec3 c = new Vec3(x / n, 0, z / n);
		for (Unit u : attackers) {
			if (!u.inWave || siteSquad.contains(u)) continue;
			if (mid == null || Math.hypot(u.pos().x - c.x, u.pos().z - c.z) < Math.hypot(mid.pos().x - c.x, mid.pos().z - c.z)) mid = u;
		}
		Vec3 at = mid.pos();
		if (at.distanceTo(f.basePos) < 45) return;
		double theirs = strengthAt(f.enemy(), at, 26);
		if (theirs < 300 || theirs < strengthAt(f, at, 26) * Tune.f("smart.flee", 1.8f)) return;
		for (Unit u : new ArrayList<>(attackers)) {
			if (!u.inWave || siteSquad.contains(u)) continue;
			u.orderMove(f.basePos.add((random.nextDouble() - 0.5) * 14, 0, (random.nextDouble() - 0.5) * 14), false);
			attackers.remove(u);
		}
		retreats++;
		nextWaveCheck = Math.max(nextWaveCheck, match.playTicks + 20 * 30);
		com.lightvsblight.LightVsBlight.LOGGER.info("LVB AI: {} pulls {} units back from {} worth of enemies", f.side, n, Math.round(theirs));
	}

	/** Lab knob ai.onward: 0 = attackers stay where their target fell (before v0.43). ai.finish: how many times the enemy's army ours must be worth to go for the kill (0 = never). */
	private final boolean onwards;
	private final float finish, onwardEdge;
	private int nextOnward;

	/** One side's army is beaten: no more waiting for daylight or a bigger wave. */
	private boolean finishing() {
		if (finish <= 0 || f.enemy() == null || match.playTicks < 20 * 600) return false;
		List<Unit> mine = new ArrayList<>();
		for (Unit u : f.units) if (u.alive() && isArmy(u)) mine.add(u);
		int ours = worth(mine);
		return ours >= 1500 && ours >= finish * worth(f.enemy().units);
	}

	/**
	 * Attackers with nothing left to do go on to the next building, together, or come home when what waits there is too much
	 * for them. They used to stand in the enemy's base until something came by: a won match took another 8-14 minutes.
	 */
	private void manageOnward() {
		if (!onwards || zac || match.playTicks < nextOnward || f.enemy() == null || f.basePos == null) return;
		nextOnward = match.playTicks + 20 * 5;
		List<Unit> free = new ArrayList<>();
		double x = 0, z = 0;
		for (Unit u : attackers) {
			if (!u.alive() || !u.inWave || siteSquad.contains(u) || raiders.contains(u) || u.recalled || u.order != Unit.Order.IDLE || u.inCombat() || u.mob.isPassenger() || !isArmy(u)) continue;
			free.add(u);
			x += u.pos().x;
			z += u.pos().z;
		}
		if (free.isEmpty()) return;
		Vec3 at = new Vec3(x / free.size(), 0, z / free.size());
		Building next = null;
		double best = Double.MAX_VALUE;
		boolean finishing = finishing();
		for (Building b : f.enemy().buildings) {
			if (b.destroyed || b.type.isWall()) continue;
			double d = b.distanceTo(at);
			// what keeps the enemy in the match comes first when it's time to end it
			if (finishing && (b.type.isConstructionYard() || b.type.isProducer())) d -= 60;
			if (d < best) {
				best = d;
				next = b;
			}
		}
		if (next == null) return;
		boolean strong = finishing || worth(free) >= onwardEdge * strengthAt(f.enemy(), next.center(), 40);
		if (free.size() >= 3 && strong && (f.side != Side.NETHER || finishing || portalNear(next.center(), 70))) {
			for (Unit u : free) u.orderMove(next.center().add((random.nextDouble() - 0.5) * 6, 0, (random.nextDouble() - 0.5) * 6), true);
			onward++;
			return;
		}
		for (Unit u : free) {
			u.orderMove(f.basePos.add((random.nextDouble() - 0.5) * 14, 0, (random.nextDouble() - 0.5) * 14), false);
			u.inWave = false;
			attackers.remove(u);
		}
	}

	/** Times a group of attackers went on to another building by itself (diagnostics). */
	public int onward;

	private void manageAttacks() {
		attackers.removeIf(u -> !u.alive());
		if (fight) manageRetreat();
		if (match.playTicks < nextWaveCheck) return;
		if (zac) {
			// every time three Iron Golems stand ready they go for the yard, and so does everyone still out there
			List<Unit> iron = new ArrayList<>();
			for (Unit u : f.units) if (u.alive() && u.type == UnitType.IRON_GOLEM && !attackers.contains(u)) iron.add(u);
			Building yard = f.enemy().constructionYard();
			if (yard != null) for (Unit u : attackers) if (u.order == Unit.Order.IDLE) u.orderMove(yard.center(), true);
			if (iron.size() >= (int) Tune.f("zac.golems", 2f) && yard != null) {
				for (Unit u : iron) {
					u.orderMove(yard.center(), true);
					u.inWave = true;
					attackers.add(u);
				}
				com.lightvsblight.LightVsBlight.LOGGER.info("LVB AI: {} wave {} at {}s (day): {} Iron Golems, enemy army {}", f.side, ++wave, match.playTicks / 20, iron.size(), enemyArmy());
			}
			return;
		}
		List<Unit> home = new ArrayList<>();
		for (Unit u : f.units) if (isArmy(u) && !attackers.contains(u) && !u.recalled) home.add(u);
		int waveSize = Math.min(difficulty.waveCap, difficulty.waveBase + wave * difficulty.waveGrowth);
		boolean goodTime = f.side == Side.HEARTH ? !match.night : f.side == Side.NETHER || match.night; // the Nether ignores day and night
		boolean go = home.size() >= waveSize && (goodTime || home.size() >= waveSize * 1.6);
		if (rushing()) go = home.size() >= (int) Tune.f("rush.size", 6f);
		if (fight && home.size() >= 6 && f.enemy().basePos != null) {
			// weigh the armies, not just count heads: go when what waits at the target is weaker, stay when it's much stronger
			Vec3 t = pickTarget();
			double mine = worth(home), foe = t == null ? 0 : strengthAt(f.enemy(), t, 40);
			if (goodTime && mine > 700 && mine > foe * 1.3) go = true;
			else if (go && mine < foe * 0.7 && worth(home) < 4000) go = false;
		}
		if (mass && f.enemy().basePos != null) {
			// one army that can win instead of a handful of units every minute
			Vec3 t = pickTarget();
			double mine = worth(home), foe = t == null ? 0 : strengthAt(f.enemy(), t, Tune.f("mass.near", 40f)), minutes = match.playTicks / 1200.0;
			double need = Math.max(Math.min(6000, Tune.f("mass.base", 500f) + Tune.f("mass.rise", 170f) * minutes), foe * 1.2);
			go = mine >= (goodTime ? need : need * 1.5)
					|| goodTime && match.playTicks - lastWaveAt > 20 * 300 && mine >= Math.max(700, foe * 0.9);
		}
		if (!go && goodTime && PRESS_MINUTES > 0 && wave >= 2 && home.size() >= 6 && match.playTicks - lastWaveAt >= 1200 * PRESS_MINUTES) {
			// clearly the stronger army and no attack for minutes: go now. (The head count above grows with every wave while
			// the AI saves for buildings from 8 units up: in lab games the Hearth sat at home from minute 7 to 20 with twice
			// the Blight's army.)
			go = worth(home) >= PRESS_EDGE * worth(f.enemy().units);
		}
		if (!go && home.size() >= 6 && finishing()) go = true;
		if (!go) return;
		Vec3 target = pickTarget();
		if (target == null) return;
		if (f.side == Side.NETHER && !portalNear(target, 70) && f.level >= Tech.BREACH_LEVEL && match.tick >= f.breachReadyAt) {
			// tear a portal open short of the target: the wave steps through it and fights on netherrack
			Vec3 back = f.basePos.subtract(target);
			Vec3 dir = new Vec3(back.x, 0, back.z).normalize();
			double out = 22;
			while (out < 90 && !match.clearOfEnemy(f, target.x + dir.x * out, target.z + dir.z * out)) out += 4;
			Vec3 at = target.add(dir.scale(out));
			String err = match.portalBreach(f, at, true);
			if (err == null) {
				com.lightvsblight.LightVsBlight.LOGGER.info("LVB AI: NETHER Portal Breach {} blocks from the target, {} from home", (int) out, Math.round(at.distanceTo(f.basePos)));
				nextWaveCheck = match.playTicks + 20 * 6;
				return;
			}
			com.lightvsblight.LightVsBlight.LOGGER.info("LVB AI: NETHER Portal Breach failed: {}", err);
		}
		if (f.side == Side.NETHER && !portalNear(target, 70)) {
			// piglins would turn zombified on a long march: they ride Striders (3 each), or stay home until a portal reaches out
			for (Unit s : f.units) {
				if (s.type != UnitType.STRIDER || !s.alive() || s.aiIgnore || !s.cargo.isEmpty()) continue;
				List<Unit> riders = new ArrayList<>();
				for (Unit u : home) if (u.type.zombifies() && u.type.canBeLoaded() && !u.mob.isPassenger()) riders.add(u);
				s.loadNearby(riders);
				if (!s.cargo.isEmpty()) home.add(s);
			}
			home.removeIf(u -> u.type.zombifies() && !u.mob.isPassenger());
			home.removeIf(u -> u.mob.isPassenger());
			if (home.size() < 3) return;
		}
		// keep a few defenders home
		int keep = Math.min(3, home.size() / 5);
		java.util.Map<String, Integer> mix = new java.util.TreeMap<>();
		for (int i = keep; i < home.size(); i++) {
			Unit u = home.get(i);
			u.orderMove(target.add((random.nextDouble() - 0.5) * 6, 0, (random.nextDouble() - 0.5) * 6), true);
			attackers.add(u);
			u.inWave = true;
			mix.merge(u.type.name(), 1, Integer::sum);
		}
		com.lightvsblight.LightVsBlight.LOGGER.info("LVB AI: {} wave {} at {}s ({}): {} units {}, {} kept home, target {} blocks away, enemy army {}", f.side, wave + 1,
				match.playTicks / 20, match.night ? "night" : "day", home.size() - keep, mix, keep, Math.round(target.distanceTo(f.basePos)),
				f.enemy().units.stream().filter(e -> e.alive() && e.type.damage > 0 && e.type.role != UnitType.Role.HARVESTER).count());
		wave++;
		lastWaveAt = match.playTicks;
		nextWaveCheck = match.playTicks + 20 * difficulty.waveGapSeconds;
		match.announce(f.enemy(), f.side == Side.HEARTH ? "Hearth forces are marching on you" : f.side == Side.NETHER ? "The Gilded are coming"
				: "The Blight is coming", "");
	}

	private boolean portalNear(Vec3 p, double r) {
		for (Building b : f.buildings) {
			if (!b.destroyed && b.complete && (b.type == BuildingType.PORTAL || b.type == BuildingType.GREAT_PORTAL) && b.distanceTo(p) <= r) return true;
		}
		return false;
	}

	private Vec3 pickTarget() {
		// a rushing person goes for the throat
		if (rushing() && f.enemy().constructionYard() != null) return f.enemy().constructionYard().center();
		if (f.side == Side.BLIGHT && lastTapTarget != null) {
			// Snuff out Hearth light near the field we want.
			for (Building b : f.enemy().buildings) {
				if (!b.destroyed && b.type.lightRadius > 0 && lastTapTarget.distanceTo(b.center()) < b.type.lightRadius + 12) return b.center();
			}
		}
		Building best = null;
		double bestD = Double.MAX_VALUE;
		boolean kill = finishing();
		for (Building b : f.enemy().buildings) {
			if (b.destroyed) continue;
			double d = b.distanceTo(f.basePos);
			if (kill && (b.type.isConstructionYard() || b.type.isProducer())) d -= 60;
			// harvest infrastructure is a juicy early target
			if (b.type == BuildingType.DEPOT || b.type == BuildingType.TAP) d -= 25;
			if (d < bestD) {
				bestD = d;
				best = b;
			}
		}
		if (best != null) return best.center();
		for (Unit u : f.enemy().units) if (u.alive()) return u.pos();
		return null;
	}

	/** Where our attack stands: the middle of our wave units within 60 blocks of an enemy building, or null. */
	private Vec3 waveFront() {
		double x = 0, z = 0;
		int n = 0;
		for (Unit u : f.units) {
			if (!u.alive() || !u.inWave) continue;
			boolean close = false;
			for (Building b : f.enemy().buildings) {
				if (!b.destroyed && b.distanceTo(u.pos()) < 60) {
					close = true;
					break;
				}
			}
			if (!close) continue;
			x += u.pos().x;
			z += u.pos().z;
			n++;
		}
		return n < 5 ? null : new Vec3(x / n, 0, z / n);
	}

	private int superReadyAt = -1;

	private void manageSuperweapon() {
		boolean ready = false;
		for (Building b : f.buildings) {
			if (b.type.isSuperweapon() && b.complete && b.charge >= Building.SUPER_CHARGE_TICKS) ready = true;
		}
		if (!ready) return;
		if (f.side == Side.BLIGHT) {
			// over our own attack, on the enemy building nearest to the wave: the dark strengthens it there. Without an
			// attack for a minute it goes on the richest cluster instead
			Vec3 front = waveFront();
			if (front == null) {
				if (!Match.ECLIPSE_TEARS) return;
				if (superReadyAt < 0) superReadyAt = match.playTicks;
				if (match.playTicks - superReadyAt < 20 * 60) return;
				Building best = richest(10);
				superReadyAt = -1;
				if (best != null) match.fireSuperweapon(f, best.center());
				return;
			}
			superReadyAt = -1;
			Building near = null;
			for (Building b : f.enemy().buildings) {
				if (!b.destroyed && (near == null || b.distanceTo(front) < near.distanceTo(front))) near = b;
			}
			match.fireSuperweapon(f, near != null && near.distanceTo(front) < 30 ? near.center() : front);
			return;
		}
		Building best = null;
		for (Building b : f.enemy().buildings) {
			if (b.destroyed) continue;
			if (best == null || b.type.cost > best.type.cost) best = b;
		}
		// (until v0.43 always the dearest building: that was the other superweapon, which one shot hardly ever brings down)
		if (AIM) best = richest(8);
		if (best != null) match.fireSuperweapon(f, best.center());
	}

	/** Lab knob ai.aim: 0 = the Lance and the Wither go for the dearest building (before v0.43). */
	private static final boolean AIM = Tune.f("ai.aim", 1f) > 0;

	/** The enemy building with the most around it: what a shot can bring down counts, a tough superweapon only if it's hurt already. */
	private Building richest(double radius) {
		Building best = null;
		double worth = 0;
		for (Building b : f.enemy().buildings) {
			if (b.destroyed || b.type.isWall()) continue;
			double w = 0;
			for (Building o : f.enemy().buildings) {
				if (o.destroyed || o.type.isWall() || o.distanceTo(b.center()) > radius) continue;
				double v = Math.max(200, Math.min(o.type.cost, 900));
				if (o.type.isSuperweapon() && o.hp < o.maxHp() * 0.6) v = o.type.cost;
				w += v * (o == b ? 1 : 0.8);
			}
			if (w > worth) {
				worth = w;
				best = b;
			}
		}
		return best;
	}
}
