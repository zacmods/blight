package com.lightvsblight.game;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import net.minecraft.world.phys.Vec3;

public class Faction {
	/** Zac kept hitting 100 (v0.33). What an army this size costs the server and the frame rate: stress.yml. */
	public static final int POP_CAP = (int) Tune.f("pop.cap", 200f);

	public final Side side;
	public final Match match;
	/** Player in command, or null when the AI runs this side. */
	public UUID commander;
	public AiCommander ai;
	public int shards = 2000;
	public final List<Unit> units = new ArrayList<>();
	public final List<Building> buildings = new ArrayList<>();
	public final EnumSet<Research> research = EnumSet.noneOf(Research.class);

	/** Tech level (see Tech): 0 = Wood / Surface. */
	public int level;
	/** Climbing to the next level at the main building; progress in ticks toward Tech.seconds. */
	public boolean levelling;
	public float levelProgress;
	/** Blight: match tick when Storm Call may be used again. */
	public int stormReadyAt;
	/** Nether: match tick when Portal Breach may be used again. */
	public int breachReadyAt;
	/** Hearth: match tick when the Rainstorm may be called again. */
	public int rainReadyAt;
	/** Enemy powers that hit this side so far (Rainstorm, Portal Breach, Storm Call seen): the music warns on each. */
	public int powersAgainst;
	/** Tick each level was reached (self-test and logs). */
	public final int[] levelReachedAt = new int[4];

	/** C&C sidebar: one structure builds at a time, then waits to be placed. */
	public BuildingType building;
	public float buildingProgress;
	public BuildingType readyToPlace;

	/** Difficulty handicap/bonus for an AI side: multiplies income, and build/train/research speed. 1 for players. */
	public float incomeMult = 1f;
	public float speedMult = 1f;
	private double earnCarry;
	/** Harvesters standing still for 5 seconds or more: seconds by reason, the longest spell, and all harvester time. */
	public final java.util.Map<String, Integer> idleBy = new java.util.TreeMap<>();
	public int idleLongest, harvesterSeconds, idleLogged;
	public String idleLongestWhy = "-";

	public int powerMade;
	public int powerUsed;
	public Vec3 basePos;
	public boolean defeated;
	public boolean superReadyAnnounced;

	private int lastAttackAnnounce = -1000;
	private int lastFundsAnnounce = -1000;

	public Faction(Match match, Side side) {
		this.match = match;
		this.side = side;
	}

	/** Income (harvest, Taps, creep, bounties), scaled by the difficulty multiplier; fractions carry over. */
	public void earn(double amount) {
		earn(amount, "other");
	}

	/** Income, tagged with where it came from (self-test bookkeeping). */
	public void earn(double amount, String source) {
		if (amount <= 0) return;
		if (Tune.ON) amount *= Tune.mult(source + ".in", side.name() + ".in");
		earnCarry += amount * incomeMult;
		int whole = (int) earnCarry;
		shards += whole;
		earnCarry -= whole;
		earned += whole;
		earnedBy.merge(source, whole, Integer::sum);
	}

	/** Self-test bookkeeping: income by source, deliveries, what killed our units, units zombified, harvesters lost. */
	public final java.util.Map<String, Integer> earnedBy = new java.util.TreeMap<>();
	public final java.util.Map<String, Integer> lostTo = new java.util.TreeMap<>();
	public final java.util.Map<String, Integer> diedWhere = new java.util.TreeMap<>();
	public final java.util.Map<String, Integer> trained = new java.util.TreeMap<>();
	/** The AI's harvesters keep away from enemy soldiers (v0.36); a person's own run only once they are hit. */
	public boolean wary;
	public int recalls, deliveries, zombified, harvestersLost, harvestWalkTicks, trips;
	public long tripTicks;
	public double harvestWalkDist;

	/** Self-test bookkeeping: Starshard earned, and spent by kind. */
	public int earned, unitsLost, wallsLost;
	public final java.util.Map<String, Integer> spent = new java.util.TreeMap<>();

	/** Bookkeeping: damage dealt to units and to buildings, and the Starshard value of what was killed, by our unit type (or "TOWER"). */
	public final java.util.Map<String, Float> dealt = new java.util.TreeMap<>(), razed = new java.util.TreeMap<>();
	public final java.util.Map<String, Integer> killValue = new java.util.TreeMap<>(), lostByType = new java.util.TreeMap<>();

	public void noteSpent(String what, int amount) {
		spent.merge(what, amount, Integer::sum);
	}

	public boolean lowPower() {
		return side == Side.HEARTH && powerUsed > powerMade;
	}

	public int pop() {
		int p = 0;
		for (Unit u : units) p += u.type.pop;
		for (Building b : buildings) for (UnitType t : b.queue) p += t.pop;
		return p;
	}

	public boolean has(BuildingType type) {
		for (Building b : buildings) if (b.type == type && b.complete && !b.destroyed) return true;
		return false;
	}

	public int count(BuildingType type) {
		int n = 0;
		for (Building b : buildings) if (b.type == type && !b.destroyed && !b.testOnly) n++;
		return n;
	}

	public int countUnits(UnitType type) {
		int n = 0;
		for (Unit u : units) if (u.type == type) n++;
		for (Building b : buildings) for (UnitType t : b.queue) if (t == type) n++;
		return n;
	}

	public boolean prereqsMet(BuildingType type) {
		for (BuildingType p : type.prereqs()) if (!has(p)) return false;
		return true;
	}

	public boolean canBuild(BuildingType type) {
		return type.side == side && type.buildable && level >= Tech.level(type) && prereqsMet(type);
	}

	/** How many Copper Golems a Depot, and Ember Gluttons a Bastion Vault, has room for (v0.39; lab knobs golem.room, glutton.room, 0 = any number). */
	private static final int GOLEM_ROOM = (int) Tune.f("golem.room", 7f), GLUTTON_ROOM = (int) Tune.f("glutton.room", 5f);

	public static int roomEach(Side side) {
		return side == Side.HEARTH ? GOLEM_ROOM : GLUTTON_ROOM;
	}

	/** Harvesters killed since the commander was last told, and when that was. */
	int harvestersGone, harvestersToldAt = -1000;

	/** How many harvesters this side can keep. */
	public int harvesterRoom() {
		if (roomEach(side) <= 0) return Integer.MAX_VALUE;
		int n = 0;
		for (Building b : buildings) if (b.complete && !b.destroyed && (b.type == BuildingType.DEPOT || b.type == BuildingType.BASTION_VAULT)) n++;
		return Math.max(1, n) * roomEach(side);
	}

	/** Harvesters alive and in training. */
	public int harvesters() {
		int n = 0;
		for (Unit u : units) if (u.alive() && u.type.role == UnitType.Role.HARVESTER) n++;
		for (Building b : buildings) if (!b.destroyed) for (UnitType t : b.queue) if (t.role == UnitType.Role.HARVESTER) n++;
		return n;
	}

	public boolean hasRoomFor(UnitType t) {
		return t.role != UnitType.Role.HARVESTER || harvesters() < harvesterRoom();
	}

	public boolean canTrain(UnitType type) {
		return type.side == side && type.trainable() && level >= Tech.level(type) && has(type.producer) && (Research.needed(type) == null || research.contains(Research.needed(type)));
	}

	public float hpMult() {
		return Tech.hpMult(side, level);
	}

	public float damageMult() {
		return Tech.damageMult(side, level);
	}

	/** Null when the next level can be started, else why not. */
	public String levelBlocker() {
		if (level >= Tech.max(side)) return "Already at the top level";
		if (levelling) return "Already upgrading";
		Building yard = constructionYard();
		if (yard == null || !yard.complete) return "No " + Match.yardOf(side).displayName;
		boolean ok = false;
		for (BuildingType t : Tech.needs(side, level + 1)) ok |= has(t);
		if (!ok) return "Needs a " + Tech.needsText(side, level + 1);
		return null;
	}

	public Building constructionYard() {
		for (Building b : buildings) if (b.type.isConstructionYard() && !b.destroyed) return b;
		return null;
	}

	public boolean spend(int amount) {
		if (shards < amount) {
			if (match.tick - lastFundsAnnounce > 100) {
				lastFundsAnnounce = match.tick;
				match.announce(this, "Insufficient Starshard", "block.note_block.bass");
			}
			return false;
		}
		shards -= amount;
		return true;
	}

	public void announceUnderAttack(Vec3 where) {
		if (match.tick - lastAttackAnnounce > 300) {
			lastAttackAnnounce = match.tick;
			match.announce(this, side == Side.HEARTH ? "Our base is under attack!" : side == Side.BLIGHT ? "The Heart senses intruders!"
					: "Intruders in the Gilded's halls!", "block.bell.use");
			match.focusHint(this, where);
		}
	}

	/** The other player side; null for the neutral faction (it has no single enemy: see Match.hostile). */
	public Faction enemy() {
		return match.opponent(this);
	}
}
