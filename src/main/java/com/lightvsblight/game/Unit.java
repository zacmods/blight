package com.lightvsblight.game;

import com.lightvsblight.LightVsBlight;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * A vanilla mob with its own AI stripped out, driven entirely by orders from its commander.
 */
public class Unit {
	public enum Order { IDLE, MOVE, ATTACK_MOVE, ATTACK, HARVEST, REPAIR, FOLLOW }

	/** Clerics, witches and engineers treat someone once a second. */
	public static final int TREAT_TICKS = 20;
	/** How close an engineer has to be to patch up a golem. */
	public static final double GOLEM_REPAIR_REACH = 6;

	public static final int CARRY_MAX = 5;
	/** Health a second the Blight and the Nether regain on their own ground. */
	public static final float HOME_HEAL = 2.0f;
	/** A Siege Golem can't fire its cannon at anything closer than this: up close it only kicks. */
	public static final double SIEGE_MIN_RANGE = 5;
	/** Militia spears do this much more damage to cavalry and big beasts. */
	public static final float SPEAR_BONUS = 1.5f;
	/** Smite: Militia and Crossbowmen hit the undead (Zombies, Skeletons, Skeleton Horsemen, Giants) this much harder. */
	public static final float SMITE = Tune.f("smite", 1.5f);
	/** Gold burns the undead: piglins' and hoglins' blows against them (v0.35; the Blight beat the Gilded two games in three). */
	private static final float GOLD_BITE = Tune.f("gold.bite", 1.25f);
	/** Iron Golems had the bonus too until v0.35: a stream of them walked over the Blight before it had anything big. */
	private static final float GOLEM_SMITE = Tune.f("smite.golem", 1f);

	/** Iron and Siege Golems against Giants (v0.42): at the last level Giants killed more of the Hearth than everything else together. */
	private static final float GIANT_BANE = Tune.f("giant.bane", 2f);

	private float smite() {
		if (fightUnit != null && fightUnit.type == UnitType.GIANT && (type == UnitType.IRON_GOLEM || type == UnitType.SIEGE_GOLEM)) return GIANT_BANE;
		return type == UnitType.MILITIA || type == UnitType.CROSSBOWMAN ? SMITE : type == UnitType.IRON_GOLEM ? GOLEM_SMITE : type.zombifies() ? GOLD_BITE : 1f;
	}

	public Mob mob;
	public final UnitType type;
	public final Faction faction;
	public final Match match;

	public Order order = Order.IDLE;
	public Vec3 dest;
	public Vec3 anchor;
	public Unit targetUnit;
	public Building targetBuilding;

	// current engagement (picked automatically or from an order)
	private Unit fightUnit;
	private Building fightBuilding;

	private int cooldown;
	private int repathTimer;
	private Vec3 pathGoal;
	private int blinkCooldown;
	private int supportCooldown;
	private int fuse = -1;
	private int scanTimer;
	/** Last time this unit was hit, and by whom: lets nearby allies come to its aid. */
	public int lastHurtTick = -1000;
	/** Last time a Cleric or Witch treated this unit: one treatment a second, however many medics stand around. */
	public int lastTreatedTick = -1000;
	public Unit lastAttacker;
	/** Enemies we gave up chasing (too far from our post), and until when we ignore them. */
	private final java.util.Map<Unit, Integer> ignore = new java.util.HashMap<>();
	private int fleeUntil;
	/** Flyers: where we're heading (null = hover in place). */
	private Vec3 flyGoal;
	/** Ground-unit stuck recovery while walking somewhere. */
	private Vec3 lastProgressPos;
	private int noProgressTicks;
	/** Goal progress watch for unstuck(): the goal, its route, the least distance left so far, ticks without beating it. */
	private Vec3 goalWatch;
	private java.util.List<int[]> goalRoute;
	private double bestToGo = Double.MAX_VALUE;
	private int noGoalTicks;
	private int unstickAttempts;
	/** Airship: units on board. */
	public final java.util.List<Unit> cargo = new java.util.ArrayList<>();

	public static double cruiseHeight(UnitType t) {
		return switch (t) {
			case AIRSHIP -> 11;
			case GHAST -> 13;
			case BLAZE -> 4;
			default -> 9;
		};
	}

	// harvesting
	public StarshardField harvestTarget;
	public int harvestIndex = -1;
	public int carry;
	private int pickTimer;
	/** Stuck detection: best distance reached toward the current target and ticks without improving on it. */
	private double bestDist = Double.MAX_VALUE;
	private int stuckTicks;
	private final java.util.Map<Long, Integer> unreachable = new java.util.HashMap<>();

	public boolean canReach(StarshardField field, int index) {
		Integer until = unreachable.get(field.index * 1000L + index);
		return until == null || until < match.tick;
	}

	private boolean stuck(double dist) {
		// On a route around a cliff the straight-line distance can grow for a while: count progress along the route.
		double along = routeRemaining();
		if (!Double.isNaN(along)) dist = along;
		if (dist < bestDist - 0.5) {
			bestDist = dist;
			stuckTicks = 0;
		} else {
			stuckTicks++;
		}
		return stuckTicks > 200;
	}

	private void resetStuck() {
		bestDist = Double.MAX_VALUE;
		stuckTicks = 0;
	}

	public Unit(Mob mob, UnitType type, Faction faction, Match match) {
		this.mob = mob;
		this.type = type;
		this.faction = faction;
		this.match = match;
		this.anchor = mob.position();
	}

	public boolean alive() {
		return mob != null && mob.isAlive() && !mob.isRemoved();
	}

	public Vec3 pos() {
		return mob.position();
	}

	public ServerLevel level() {
		return match.level;
	}

	// ------------------------------------------------------------ orders

	public void orderMove(Vec3 to, boolean attackMove) {
		clearTargets();
		order = attackMove ? Order.ATTACK_MOVE : Order.MOVE;
		dest = to;
		pathGoal = null;
	}

	public void orderAttack(Unit u) {
		clearTargets();
		order = Order.ATTACK;
		targetUnit = u;
	}

	public void orderAttack(Building b) {
		clearTargets();
		order = Order.ATTACK;
		targetBuilding = b;
	}

	public void orderRepair(Building b) {
		clearTargets();
		order = Order.REPAIR;
		targetBuilding = b;
	}

	/** Stay with one of our own units (a Cleric or Engineer keeps it healed or patched up). */
	public void orderFollow(Unit u) {
		clearTargets();
		order = Order.FOLLOW;
		targetUnit = u;
	}

	/** Clerics, witches and engineers: they mend rather than fight. */
	public boolean isMedic() {
		return type.damage <= 0 && (type.role == UnitType.Role.HEALER || type.role == UnitType.Role.REPAIRER);
	}

	public void orderHarvest() {
		clearTargets();
		order = Order.HARVEST;
	}

	public void orderStop() {
		clearTargets();
		order = Order.IDLE;
		anchor = pos();
		stopMoving();
	}

	/** Walk to this airship and climb aboard (right-click your airship with infantry selected). */
	public void orderBoard(Unit ship) {
		orderMove(ship.pos(), false);
		boardShip = ship;
	}

	/** The airship we're walking to, or null. Any new order cancels it. */
	public Unit boardShip;

	/** Lab knob order.heed: 0 = a person's orders are taken up like the AI's (before v0.37). */
	public static final boolean HEED = Tune.f("order.heed", 1f) > 0;
	/** Lab knob order.break: 0 = an attack-move given in the middle of a fight goes on with that fight (before v0.39). */
	private static final boolean BREAK_OFF = Tune.f("order.break", 1f) > 0;
	/**
	 * Where the unit stood when a person sent it elsewhere on an attack-move in the middle of a fight, or null. It leaves
	 * that fight behind and stops only for enemies that belong to where it is going (see acquireAhead).
	 */
	private Vec3 breakFrom;
	private int lastFightTick = -1000;
	/** Ordered away from a fight: holds the new spot instead of running straight back to it (see tickPulledBack). */
	private boolean pulledBack;
	private int postedAt, quietSince;
	/** A person's order not yet turned into a path: walk that way meanwhile. */
	private boolean urgent;

	public boolean inCombat() {
		return fightUnit != null || fightBuilding != null || targetUnit != null || targetBuilding != null || match.tick - lastHurtTick < 60;
	}

	/**
	 * A person gave this order (not the AI): act on it at once. The old path, a wall being broken, the waiting after
	 * failed searches and the queue for path searches all belonged to the old order, and could hold a unit for up to
	 * four seconds.
	 */
	public void heed(boolean wasFighting) {
		if (!alive()) return;
		wasFighting |= match.tick - lastFightTick < 40;
		pulledBack = wasFighting && (order == Order.MOVE || order == Order.IDLE);
		breakFrom = BREAK_OFF && wasFighting && order == Order.ATTACK_MOVE && !isMedic() ? pos() : null;
		if (wasFighting && order != Order.IDLE && (Object) mob instanceof Shoulder s) s.lvb$shoulder(level().getGameTime() + 60);
		postedAt = quietSince = match.tick;
		inTheWay = null;
		breachFoe = null;
		noPathStreak = 0;
		noPathUntil = 0;
		route = null;
		routeAim = 0;
		routeRetryTick = 0;
		repathTimer = 0;
		pathTurn = 0;
		pathGoal = null;
		noProgressTicks = 0;
		noGoalTicks = 0;
		unstickAttempts = 0;
		ignore.clear();
		scanTimer = 0;
		urgent = order == Order.MOVE || order == Order.ATTACK_MOVE;
		if (!type.isFlyer()) mob.getNavigation().stop();
	}

	/** While a new order waits for its path, step toward it (not off a ledge or into water). */
	private void stepToward(Vec3 to) {
		Vec3 here = pos();
		double d = Math.hypot(to.x - here.x, to.z - here.z);
		if (d < 1) return;
		double x = here.x + (to.x - here.x) / d * 1.5, z = here.z + (to.z - here.z) / d * 1.5;
		int y = match.surfaceY((int) Math.floor(x), (int) Math.floor(z));
		if (Math.abs(y - here.y) > 1.2 || !match.level.getFluidState(BlockPos.containing(x, y - 0.5, z)).isEmpty()) return;
		mob.getMoveControl().setWantedPosition(x, y, z, 1.0);
	}

	/**
	 * Pulled out of a fight by a person: hold the new spot. Before v0.37 a unit went looking for the enemy (up to 30
	 * blocks away) the moment it arrived, so a short retreat undid itself. It hits what comes close or comes after it; it
	 * is its old self again once someone shoots it from further off, or after five seconds with no enemy unit or building in sight.
	 */
	private static final double HOLD_LEASH = 9;

	private boolean tickPulledBack() {
		Unit by = match.tick - lastHurtTick < 60 && lastHurtTick > postedAt + 10 && lastAttacker != null && lastAttacker.alive() && canHit(lastAttacker) ? lastAttacker : null;
		if (by != null && by.pos().distanceTo(anchor) > HOLD_LEASH) {
			pulledBack = false; // shot at from afar: standing there would only get it killed
			return false;
		}
		if ((match.tick + mob.getId()) % 10 == 0) {
			if (match.nearestEnemyUnit(this, type.sight + 6, java.util.Set.of()) != null
					|| match.nearestEnemyBuilding(faction, pos(), type.sight + 4) != null) quietSince = match.tick;
			else if (match.tick - quietSince > 100) {
				pulledBack = false;
				return false;
			}
			fightUnit = type.damage > 0 ? match.nearestEnemyUnit(this, Math.max(range() + 1, 5), java.util.Set.of()) : null;
			if (fightUnit == null && type.damage > 0) fightUnit = by;
		}
		fightBuilding = null;
		if (fightUnit != null && (!fightUnit.alive() || fightUnit.pos().distanceTo(anchor) > Math.max(HOLD_LEASH, range() + 2))) fightUnit = null;
		if (fightUnit != null) fight();
		else if (pos().distanceTo(anchor) > 3) arrive(anchor, 1.5);
		return true;
	}

	private void clearTargets() {
		pulledBack = false;
		breakFrom = null;
		boardShip = null;
		targetUnit = null;
		targetBuilding = null;
		fightUnit = null;
		fightBuilding = null;
		releaseCrystal();
	}

	// ------------------------------------------------------------ main loop

	public void tick() {
		if (type == UnitType.AIRSHIP) tickAirshipSounds();
		if (mob.isPassenger()) return; // riding a transport: nothing to do until unloaded
		if (type == UnitType.STRIDER) tickStriderCargo();
		if (boardShip != null) tickBoarding();
		if (type.isFlyer()) tickFlight();
		if (type.isSlime()) steerSlime();
		if (type.role == UnitType.Role.HARVESTER && order == Order.HARVEST) noteHarvestWalk();
		if (type.role == UnitType.Role.HARVESTER && (match.tick + mob.getId()) % 20 == 0) noteStanding();
		if (cooldown > 0) cooldown--;
		if (blinkCooldown > 0) blinkCooldown--;
		if (boomCooldown > 0) boomCooldown--;
		if (supportCooldown > 0) supportCooldown--;
		if (repathTimer > 0) repathTimer--;
		if ((match.tick + mob.getId()) % 20 == 0 && climbOut()) return;
		// swim: with the vanilla goals stripped these mobs sank, walked the lake bed or drowned
		if (mob.isInWater() && !type.isFlyer() && mob.getFluidHeight(net.minecraft.tags.FluidTags.WATER) > mob.getFluidJumpThreshold()) mob.getJumpControl().jump();
		if (scanTimer > 0) scanTimer--;

		if (fuse >= 0) {
			tickFuse();
			return;
		}

		if (type.role == UnitType.Role.HEALER) tickSupport();
		else if (type.role == UnitType.Role.REPAIRER) tickGolemRepair();

		switch (order) {
			case IDLE -> tickIdle();
			case MOVE -> {
				fireOnTheMove();
				if (arrive(dest, 1.6)) {
					order = Order.IDLE;
					anchor = dest;
					postedAt = quietSince = match.tick;
				}
			}
			case ATTACK_MOVE -> {
				if (isMedic()) {
					// medics on an attack-move walk with the army and step aside for anyone who needs them
					if (!goTreat(dest, type.sight) && arrive(dest, 1.6)) {
						order = Order.IDLE;
						anchor = dest;
					}
				} else if (breakFrom != null ? acquireAhead(type.sight) : acquireIfFree(type.sight)) {
					breakFrom = null;
					fight();
				} else if (inTheWay != null || atBreach()) {
					fight();
				} else if (arrive(dest, 1.6)) {
					order = Order.IDLE;
					anchor = dest;
					if (breakFrom != null) {
						pulledBack = true;
						postedAt = quietSince = match.tick;
						breakFrom = null;
					}
				} else if (breakFrom != null) {
					fireOnTheMove();
				} else {
					watchWalls(dest);
				}
			}
			case ATTACK -> {
				if (targetUnit != null && !targetUnit.alive()) targetUnit = null;
				if (targetBuilding != null && targetBuilding.destroyed) targetBuilding = null;
				if (targetUnit == null && targetBuilding == null) {
					order = Order.IDLE;
					anchor = pos();
				} else {
					fightUnit = targetUnit;
					fightBuilding = targetBuilding;
					fight();
				}
			}
			case HARVEST -> tickHarvest();
			case REPAIR -> tickRepair();
			case FOLLOW -> tickFollow();
		}
	}

	private void tickFollow() {
		Unit t = targetUnit;
		if (t == null || !t.alive() || t.faction != faction) {
			order = Order.IDLE;
			anchor = pos();
			return;
		}
		double keep = isMedic() ? Math.max(2.5, reach() - 1.5) : 3;
		if (t.pos().distanceTo(pos()) > keep) navigate(t.pos());
		else {
			stopMoving();
			pathGoal = null;
		}
		anchor = pos();
	}

	/** How far this medic's healing or golem repair reaches. */
	private double reach() {
		return type.role == UnitType.Role.REPAIRER ? GOLEM_REPAIR_REACH : type.range;
	}

	/** The ally this medic would walk over to treat within {@code radius}, or null. */
	private Unit patientNear(double radius) {
		return type.role == UnitType.Role.REPAIRER ? match.mostHurtGolem(this, radius) : match.mostHurtAlly(this, radius, type == UnitType.CLERIC);
	}

	/** Walks toward the most hurt ally nearby (not too far from {@code post}). True while busy with one. */
	private boolean goTreat(Vec3 post, double radius) {
		if (scanTimer == 0) {
			scanTimer = 10;
			Unit p = patientNear(radius);
			fightUnit = p != null && p.pos().distanceTo(post) < leash() ? p : null; // fightUnit doubles as the patient
		}
		Unit p = fightUnit;
		if (p == null || !p.alive() || p.mob.getHealth() >= p.mob.getMaxHealth()) {
			fightUnit = null;
			return false;
		}
		if (p.pos().distanceTo(pos()) > reach() - 1) navigate(p.pos());
		else {
			stopMoving();
			pathGoal = null;
		}
		return true;
	}

	/** How far an idle unit will chase from its post before giving up and walking back. */
	private double leash() {
		return type.sight + 16;
	}

	private void tickIdle() {
		if (type.role == UnitType.Role.DEPLOYER || type.role == UnitType.Role.TRANSPORT) return;
		if (type.role == UnitType.Role.HARVESTER) {
			// Harvesters are told to harvest by default; an idle one just stands by.
			return;
		}
		if (pulledBack && tickPulledBack()) return;
		if (type.role == UnitType.Role.REPAIRER) {
			tickIdleEngineer();
			return;
		}
		if (type.role == UnitType.Role.HEALER && type.damage <= 0) {
			tickIdleHealer();
			return;
		}

		ignore.values().removeIf(t -> t < match.tick);
		if (fightUnit != null && ignore.containsKey(fightUnit)) fightUnit = null;

		// 1. Hit back at whoever hit us.
		if (fightUnit == null && lastAttacker != null && match.tick - lastHurtTick < 60 && lastAttacker.alive() && !ignore.containsKey(lastAttacker)
				&& canHit(lastAttacker)) {
			fightUnit = lastAttacker;
		}
		if (fightUnit == null && fightBuilding == null && scanTimer == 0) {
			scanTimer = 10;
			// 2. Anything hostile close to our post.
			fightUnit = match.nearestEnemyUnit(this, type.sight + 4, ignore.keySet());
			// 3. An ally nearby under attack: go help.
			if (fightUnit == null) fightUnit = match.attackerOfNearbyAlly(this, 18, ignore.keySet());
			// 4. One of our buildings nearby under attack: defend it.
			if (fightUnit == null) fightUnit = match.raiderNearOwnBuilding(this, 24, ignore.keySet());
			// 5. An enemy structure in sight.
			if (fightUnit == null) fightBuilding = match.nearestEnemyBuilding(faction, pos(), type.sight);
		}
		if (fightUnit != null && !fightUnit.alive()) fightUnit = null;
		if (fightBuilding != null && fightBuilding.destroyed) fightBuilding = null;

		if (fightUnit != null || fightBuilding != null) {
			Vec3 tp = fightUnit != null ? fightUnit.pos() : fightBuilding.center();
			if (tp.distanceTo(anchor) > leash()) {
				// Too far from our post: let it go for a while instead of flip-flopping.
				if (fightUnit != null) ignore.put(fightUnit, match.tick + 100);
				fightUnit = null;
				fightBuilding = null;
			} else {
				fight();
				return;
			}
		}
		if (pos().distanceTo(anchor) > 3) arrive(anchor, 1.5);
	}

	/** Clerics without orders go to whoever nearby needs healing, then return to their post. */
	private void tickIdleHealer() {
		if (goTreat(anchor, 16)) return;
		if (pos().distanceTo(anchor) > 3) arrive(anchor, 1.5);
	}

	/** Engineers without orders patch up hurt golems around them first (they're in the fight), then damaged buildings. */
	private void tickIdleEngineer() {
		if (goTreat(anchor, 16)) return;
		if (match.tick % 20 == 0) {
			Building damaged = match.nearestDamagedBuilding(faction, pos(), 16);
			if (damaged != null) {
				targetBuilding = damaged;
				order = Order.REPAIR;
				return;
			}
		}
		if (pos().distanceTo(anchor) > 3) arrive(anchor, 1.5);
	}

	/** Units on a plain move keep walking but still shoot (or swing at) anything within weapon range. */
	private void fireOnTheMove() {
		if (cooldown > 0 || type.damage <= 0 || type.role == UnitType.Role.SAPPER || type.role == UnitType.Role.HARVESTER) return;
		Unit near = match.nearestEnemyUnit(this, range() + 0.5, java.util.Set.of());
		if (near == null) return;
		fightUnit = near;
		fightBuilding = null;
		cooldown = type.cooldown;
		Vec3 aim = near.pos().add(0, near.mob.getBbHeight() * 0.6, 0);
		mob.getLookControl().setLookAt(aim.x, aim.y, aim.z);
		strike(aim);
		fightUnit = null;
	}

	/** Keeps the current fight target if still valid, otherwise looks for a new one. */
	/** Lab knobs: 0 = creepers go for the nearest soldier (before v0.26); share of an Iron Golem's hit on those beside its target. */
	private static final boolean SAPPERS_FOR_BUILDINGS = Tune.f("creeper.smart", 1f) > 0;
	/** A Snow Golem's snowballs against the Gilded (2.5 until v0.27). */
	public static final float SNOW_VS_FIRE = Tune.f("snow.bonus", 1f);
	private static final float GOLEM_SWEEP = Tune.f("golem.sweep", 0f);

	private boolean acquireIfFree(double radius) {
		if (fightUnit != null && (!fightUnit.alive() || fightUnit.pos().distanceTo(pos()) > radius + 8)) fightUnit = null;
		if (fightBuilding != null && (fightBuilding.destroyed || fightBuilding.distanceTo(pos()) > radius + 8)) fightBuilding = null;
		if (fightUnit != null || fightBuilding != null) return true;
		if (scanTimer > 0) return false;
		scanTimer = 10;
		ignore.values().removeIf(t -> t < match.tick);
		if (SAPPERS_FOR_BUILDINGS && type.role == UnitType.Role.SAPPER && order == Order.ATTACK_MOVE) {
			// a creeper on the attack is for buildings: it used to run at the nearest soldier and waste itself on him
			fightBuilding = match.nearestEnemyBuilding(faction, pos(), radius + 4, match.tick < givenUpUntil ? givenUp : null);
			if (fightBuilding == null) fightUnit = match.nearestEnemyUnit(this, 4, ignore.keySet());
			return fightUnit != null || fightBuilding != null;
		}
		fightUnit = match.nearestEnemyUnit(this, radius, ignore.keySet());
		if (fightUnit == null) fightBuilding = match.nearestEnemyBuilding(faction, pos(), radius, match.tick < givenUpUntil ? givenUp : null);
		return fightUnit != null || fightBuilding != null;
	}

	/**
	 * Sent out of a fight on an attack-move: the nearest enemy that stands ahead, nearer to the destination than to where
	 * the order was given. Those it was fighting, and whoever runs after it, don't count. False if there is none.
	 */
	private boolean acquireAhead(double radius) {
		if (scanTimer > 0) return false;
		scanTimer = 10;
		java.util.Set<Unit> behind = new java.util.HashSet<>();
		for (int i = 0; i < 16; i++) {
			Unit u = match.nearestEnemyUnit(this, radius, behind);
			if (u == null) break;
			if (ahead(u.pos())) {
				fightUnit = u;
				return true;
			}
			behind.add(u);
		}
		if (type.damage <= 0 && type.role != UnitType.Role.SAPPER) return false;
		if (faction.enemy() != null) for (Building b : faction.enemy().buildings) {
			if (b.destroyed || b.type.isWall() || b.distanceTo(pos()) > radius || !ahead(b.center())) continue;
			if (fightBuilding == null || b.distanceTo(pos()) < fightBuilding.distanceTo(pos())) fightBuilding = b;
		}
		return fightBuilding != null;
	}

	private boolean ahead(Vec3 p) {
		double toDest = Math.hypot(p.x - dest.x, p.z - dest.z);
		return toDest < Math.hypot(p.x - breakFrom.x, p.z - breakFrom.z) && toDest < Math.hypot(pos().x - dest.x, pos().z - dest.z) - 3;
	}

	// ------------------------------------------------------------ combat

	/**
	 * Whether this unit's weapon reaches the target. Melee can't hit a flyer up in the air (a Phantom diving low is fair
	 * game); bows, crossbows, snowballs, potions, cannons and other flyers can, whatever its height.
	 */
	public boolean canHit(Unit t) {
		if (t == null || !t.type.isFlyer()) return true;
		if (shootsUp()) return true;
		return t.pos().y - pos().y < 3.0;
	}

	/** Ranged weapons (and flyers) shoot up at flyers: their reach to one is measured along the ground. */
	public boolean shootsUp() {
		return type.isFlyer() || type.isRanged() || type == UnitType.WITCH || type.splash() > 0 || (type == UnitType.WARDEN && BOOM);
	}

	/** Distance from this unit to a foe for picking and striking: along the ground to a flyer when we shoot up. */
	public double engageDistance(Unit t) {
		if (t.type.isFlyer() && shootsUp()) return Math.hypot(t.pos().x - pos().x, t.pos().z - pos().z);
		return t.pos().distanceTo(pos());
	}

	private double distanceToFight() {
		if (fightUnit != null) {
			double d = engageDistance(fightUnit);
			return d - (fightUnit.mob.getBbWidth() + mob.getBbWidth()) / 2.0;
		}
		return fightBuilding.distanceTo(pos()) - mob.getBbWidth() / 2.0;
	}

	private Vec3 fightPoint() {
		return fightUnit != null ? fightUnit.pos() : fightBuilding.approachPoint(pos());
	}

	/** An enemy building or wall that stands between us and our target: it's knocked down first. */
	private Building inTheWay;
	private int inTheWayUntil;
	private Building givenUp;
	private int givenUpUntil;

	/** We can't get any closer to our target: attack whatever is in the way, or leave the target alone for a while. */
	private void blocked() {
		noPathStreak = 0;
		Building b = Match.WALL_FIXATION ? null : wallAhead(fightPoint());
		if (b == null) b = match.nearestEnemyBuilding(faction, pos(), range() + 4, fightBuilding);
		if (b != null) {
			breakThrough(b);
			return;
		}
		if (order == Order.ATTACK) return; // the player's own order stands
		if (fightUnit != null) ignore.put(fightUnit, match.tick + 160);
		if (fightBuilding != null) {
			givenUp = fightBuilding;
			givenUpUntil = match.tick + 160;
		}
		fightUnit = null;
		fightBuilding = null;
	}

	/** Walls: where our walk has to go through (from the route), and how many openings there were when we worked that out. */
	private Building breach;
	private boolean routeWalled;
	private int seenOpenings, inTheWayOpenings;
	/** An enemy that came within reach while we were at a wall. */
	private Unit breachFoe;
	private Vec3 wallFrom;
	private int wallCheckAt;

	/** Walks round walls or breaks them; everyone else (spiders climb, flyers fly over, harvesters mind their own business) doesn't. */
	private boolean breaksWalls() {
		return !Match.WALL_FIXATION && type.damage > 0 && !type.isFlyer() && type != UnitType.SPIDER && type != UnitType.CAVE_SPIDER
				&& type.role != UnitType.Role.HARVESTER && (order == Order.ATTACK_MOVE || order == Order.ATTACK || order == Order.IDLE);
	}

	/** Lab knob walls.widen: 0 = big units break the block nearest to them, not the one beside the gap (before v0.37). */
	private static final boolean GAP_WIDEN = Tune.f("walls.widen", 1f) > 0;

	/** Diagnostics: what this unit thinks about the walls around it. */
	public String wallDiag() {
		Building near = match.nearestEnemyWall(faction, pos(), 3.5 + mob.getBbWidth() / 2);
		return "walls: inTheWay=" + (inTheWay == null ? "-" : inTheWay.type + String.format(" %.1f off", inTheWay.distanceTo(pos()))) + " breach="
				+ (breach == null ? "-" : String.format("%.1f off", breach.distanceTo(pos()))) + " near=" + (near == null ? "-" : String.format("%.1f off", near.distanceTo(pos())))
				+ " range=" + range() + " fight=" + (fightUnit != null ? fightUnit.type : fightBuilding != null ? fightBuilding.type : "-") + " openings=" + (match.walk == null ? 0 : match.walk.openings)
				+ "/" + seenOpenings + " walled=" + routeWalled + " checkIn=" + (wallCheckAt - match.tick) + " moved=" + (wallFrom == null ? "-" : String.format("%.1f", pos().distanceTo(wallFrom)));
	}

	private void breakThrough(Building b) {
		inTheWay = b;
		inTheWayUntil = match.tick + 20 * 25;
		inTheWayOpenings = match.walk == null ? 0 : match.walk.openings;
		breachFoe = null;
	}

	/** True once we stand at the wall our route goes through (and starts on it), unless an opening has been made since. */
	private boolean atBreach() {
		if (breach == null) return false;
		if (breach.destroyed || match.walk == null || match.walk.openings != seenOpenings) {
			breach = null;
			return false;
		}
		if (!breaksWalls() || breach.distanceTo(pos()) > range() + 1.5) return false;
		breakThrough(match.weakestWallNear(faction, breach, 4)); // everyone on the same block
		breach = null;
		return true;
	}

	/** The wall to break when we can't get any closer to {@code to}; null when there's a way in (or no wall here). */
	private Building wallAhead(Vec3 to) {
		if (!breaksWalls() || match.walk == null) return null;
		Building near = match.nearestEnemyWall(faction, pos(), 3.5 + mob.getBbWidth() / 2);
		if (near == null || !match.walk.takeRouteBudget()) return null;
		java.util.List<int[]> way = match.walk.route((int) Math.floor(pos().x), (int) Math.floor(pos().z), (int) Math.floor(to.x), (int) Math.floor(to.z), 10,
				false, faction.side, true);
		if (way != null && match.walk.breach == null) { // an opening: only the big ones may need it wider
			if (!wide()) return null;
			Building beside = GAP_WIDEN ? match.wallBesideGap(faction, pos(), 9) : null;
			return beside != null ? beside : near;
		}
		if (match.walk.breach != null) {
			Building at = match.buildingAt(match.walk.breach[0], match.walk.breach[1]);
			if (at != null && at.distanceTo(pos()) <= range() + 3) return at;
		}
		return near;
	}

	/** Called while walking to a fight: three seconds without getting anywhere, beside an enemy wall, and we break it. */
	private void watchWalls(Vec3 to) {
		if (match.tick < wallCheckAt) return;
		if (wallFrom != null && match.tick - wallCheckAt < 20 && pos().distanceTo(wallFrom) < 1.2) {
			Building w = wallAhead(to);
			if (w != null) breakThrough(w);
		}
		wallFrom = pos();
		wallCheckAt = match.tick + 60;
	}

	private void fight() {
		lastFightTick = match.tick;
		if (inTheWay == null) atBreach();
		if (inTheWay != null) {
			boolean opened = !Match.WALL_FIXATION && inTheWay.type.isWall() && match.walk != null && match.walk.openings != inTheWayOpenings;
			if (inTheWay.destroyed || opened || match.tick > inTheWayUntil || inTheWay.distanceTo(pos()) > range() + 6) {
				// through (or somebody else is): forget the rest of the wall and go on to what we came for
				if (fightBuilding == inTheWay) fightBuilding = null;
				if (inTheWay.type.isWall()) {
					route = null;
					routeRetryTick = 0;
					pathGoal = null;
				}
				inTheWay = null;
			} else {
				if (!Match.WALL_FIXATION && scanTimer == 0 && type.role != UnitType.Role.SAPPER) {
					scanTimer = 10;
					breachFoe = match.nearestEnemyUnit(this, range() + 0.5);
				}
				// defenders who come within reach are fought first
				if (breachFoe != null && (!breachFoe.alive() || engageDistance(breachFoe) > range() + 1.5)) breachFoe = null;
				fightUnit = breachFoe;
				fightBuilding = breachFoe != null ? null : inTheWay;
			}
		}
		if (fightUnit != null && !canHit(fightUnit)) {
			// out of reach overhead: leave it to the archers
			if (targetUnit == fightUnit) targetUnit = null;
			fightUnit = null;
		}
		if (fightUnit == null && fightBuilding == null) return;
		if (type.damage <= 0 && type.role != UnitType.Role.SAPPER) return;
		double dist = distanceToFight();
		Vec3 aim = fightUnit != null ? fightUnit.pos().add(0, fightUnit.mob.getBbHeight() * 0.6, 0) : fightBuilding.center().add(0, 1, 0);

		if (type == UnitType.ENDERMAN && dist > 6 && blinkCooldown == 0) {
			blink(fightPoint());
			return;
		}
		if (type == UnitType.WARDEN && BOOM && boomCooldown == 0 && dist <= BOOM_REACH) {
			stopMoving();
			pathGoal = null;
			mob.getLookControl().setLookAt(aim.x, aim.y, aim.z);
			boom(aim);
			return;
		}
		if (dist <= range()) {
			stopMoving();
			pathGoal = null;
			mob.getLookControl().setLookAt(aim.x, aim.y, aim.z);
			if (type.role == UnitType.Role.SAPPER) {
				startFuse();
			} else if (cooldown == 0) {
				cooldown = type.cooldown;
				strike(aim);
			}
		} else {
			navigate(fightPoint());
			if (noPathStreak >= 4 && !type.isFlyer()) blocked();
			else if (inTheWay == null) watchWalls(fightPoint());
		}
	}

	/** The Warden's sonic boom: every 7 seconds, through walls, at everything in a line. */
	private static final boolean BOOM = Tune.f("warden.boom", 1f) > 0;
	private static final double BOOM_REACH = 15, SWEEP = 2.8;
	private static final int BOOM_TICKS = (int) (20 * Tune.f("warden.boomwait", 7f));
	private static final float BOOM_UNITS = Tune.f("warden.boomdmg", 0.5f), BOOM_BUILDINGS = Tune.f("warden.boombld", 140f), SWEEP_SHARE = Tune.f("warden.sweep", 0.2f);
	private int boomCooldown;

	private void boom(Vec3 aim) {
		boomCooldown = BOOM_TICKS;
		cooldown = Math.max(cooldown, 12);
		lastStrikeTick = match.tick;
		ServerLevel level = level();
		Vec3 eye = pos().add(0, mob.getBbHeight() * 0.75, 0);
		Vec3 dir = aim.subtract(eye).normalize();
		Vec3 end = eye.add(dir.scale(BOOM_REACH));
		Fx.line(level, ParticleTypes.SONIC_BOOM, eye, end, 1.0);
		Fx.sound(level, eye, SoundEvents.WARDEN_SONIC_BOOM, 4f, 1f);
		float dmg = type.damage * match.damageMultiplier(this);
		for (Unit u : new java.util.ArrayList<>(match.foesOf(this))) {
			if (!u.alive()) continue;
			Vec3 to = u.pos().add(0, u.mob.getBbHeight() * 0.5, 0).subtract(eye);
			double along = to.dot(dir);
			if (along < 0 || along > BOOM_REACH || to.subtract(dir.scale(along)).length() > 1.7) continue;
			match.damageUnit(u, dmg * BOOM_UNITS, this);
		}
		if (faction.enemy() == null) return;
		for (Building b : new java.util.ArrayList<>(faction.enemy().buildings)) {
			boolean hit = false;
			for (double d = 1; d <= BOOM_REACH && !hit; d++) hit = b.distanceTo(eye.add(dir.scale(d))) <= 0.5;
			if (!hit) continue;
			float hurt = BOOM_BUILDINGS * match.damageMultiplier(this);
			match.damageBuilding(b, hurt, faction);
			faction.razed.merge(type.name(), hurt, Float::sum);
		}
	}

	private void strike(Vec3 aim) {
		lastStrikeTick = match.tick;
		ServerLevel level = level();
		float dmg = type.damage * match.damageMultiplier(this);
		Vec3 eye = match.shotOrigin(mob);
		if (type == UnitType.CAMEL_RIDER && fightUnit != null && fightUnit.pos().distanceTo(pos()) < 3.5) {
			// up close the front rider's spear joins the back rider's crossbow
			dmg *= 1.6f;
			Fx.burst(level, ParticleTypes.SWEEP_ATTACK, aim, 1, 0, 0);
		}
		if (type == UnitType.SIEGE_GOLEM && fightUnit != null && fightUnit.pos().distanceTo(pos()) < SIEGE_MIN_RANGE) {
			// too close for the cannon: a clumsy kick
			Fx.swing(mob);
			level.broadcastEntityEvent(mob, (byte) 4);
			Fx.sound(level, eye, SoundEvents.IRON_GOLEM_ATTACK, 1.2f, 0.7f);
			match.damageUnit(fightUnit, dmg * 0.3f, this);
			return;
		}
		// spears against riders and beasts
		if (type == UnitType.MILITIA && fightUnit != null && fightUnit.type.isCavalry()) dmg *= SPEAR_BONUS;
		else if (fightUnit != null && fightUnit.type.isUndead()) dmg *= smite();
		if (type.splash() > 0) {
			// visuals handled with the splash below
		} else if (type.isRanged() || type == UnitType.WITCH) {
			switch (type) {
				case BLAZE -> {
					Fx.line(level, ParticleTypes.FLAME, eye, aim, 0.6);
					Fx.sound(level, eye, SoundEvents.BLAZE_SHOOT, 1.5f, 1.0f);
				}
				case PIGLIN_CROSSBOW -> {
					Fx.line(level, ParticleTypes.CRIT, eye, aim, 0.8);
					Fx.sound(level, eye, SoundEvents.CROSSBOW_SHOOT, 1.5f, 0.9f);
				}
				case SKELETON, SKELETON_HORSEMAN -> {
					Fx.line(level, ParticleTypes.CRIT, eye, aim, 0.8);
					Fx.sound(level, eye, SoundEvents.SKELETON_SHOOT, 1.5f, 1.0f);
				}
				case CROSSBOWMAN, PILLAGER, CAMEL_RIDER -> {
					Fx.line(level, ParticleTypes.CRIT, eye, aim, 0.8);
					Fx.sound(level, eye, SoundEvents.CROSSBOW_SHOOT, 1.5f, 1.0f);
				}
				case SNOW_GOLEM -> {
					Fx.line(level, ParticleTypes.ITEM_SNOWBALL, eye, aim, 0.7);
					Fx.sound(level, eye, SoundEvents.SNOW_GOLEM_SHOOT, 1.5f, 1.0f);
				}
				case WITCH -> {
					Fx.line(level, ParticleTypes.WITCH, eye, aim, 0.7);
					Fx.sound(level, eye, SoundEvents.WITCH_THROW, 1.5f, 1.0f);
				}
				default -> Fx.line(level, ParticleTypes.CRIT, eye, aim, 0.8);
			}
		} else {
			Fx.swing(mob);
			if (type == UnitType.PHANTOM) Fx.sound(level, eye, SoundEvents.PHANTOM_SWOOP, 1.5f, 1.0f);
			if (type == UnitType.IRON_GOLEM || type == UnitType.WARDEN || type == UnitType.GIANT) {
				if (type != UnitType.GIANT) level.broadcastEntityEvent(mob, (byte) 4);
				Fx.sound(level, eye, SoundEvents.IRON_GOLEM_ATTACK, 1.5f, type == UnitType.WARDEN ? 0.5f : type == UnitType.GIANT ? 0.7f : 1.0f);
			}
			if (type == UnitType.RAVAGER) {
				level.broadcastEntityEvent(mob, (byte) 4);
				Fx.sound(level, eye, SoundEvents.RAVAGER_ATTACK, 1.5f, 1.0f);
			}
			if (type == UnitType.VINDICATOR) Fx.sound(level, eye, SoundEvents.VINDICATOR_CELEBRATE, 0.6f, 1.3f);
			Fx.burst(level, ParticleTypes.SWEEP_ATTACK, aim, 1, 0, 0);
		}
		if (type.splash() > 0) {
			// Artillery: a lobbed shell that bursts where it lands.
			ServerLevel lv = level();
			if (type == UnitType.GHAST) {
				Fx.line(lv, ParticleTypes.FLAME, eye, aim, 0.6);
				Fx.line(lv, ParticleTypes.LARGE_SMOKE, eye, aim, 1.5);
				Fx.sound(lv, eye, SoundEvents.GHAST_SHOOT, 3f, 1.0f);
			} else {
				Fx.line(lv, ParticleTypes.SMOKE, eye.add(0, 1.5, 0), aim.add(0, 4, 0), 1.0);
				Fx.line(lv, ParticleTypes.FLAME, aim.add(0, 4, 0), aim, 0.8);
				Fx.sound(lv, eye, SoundEvents.DISPENSER_LAUNCH, 3f, 0.6f);
			}
			Fx.burst(lv, ParticleTypes.EXPLOSION, aim, 3, 0.8, 0);
			Fx.sound(lv, aim, SoundEvents.GENERIC_EXPLODE.value(), 2.5f, 1.3f);
			double r = type.splash() * (type == UnitType.GHAST && faction.research.contains(Research.GHAST_TEARS) ? 1.5 : 1.0);
			for (Unit u : match.foesOf(this)) {
				double d = u.pos().distanceTo(aim);
				if (d <= r) {
					match.damageUnit(u, dmg * (float) (1 - 0.5 * d / r), this);
					if (type == UnitType.GHAST && u.alive() && !match.territory.isWet(u.pos().x, u.pos().z)) u.mob.igniteForSeconds(3);
				}
			}
			for (Building b : faction.enemy() == null ? java.util.List.<Building>of() : new java.util.ArrayList<>(faction.enemy().buildings)) {
				if (b.distanceTo(aim) <= r - 0.5) {
					match.damageBuilding(b, dmg * 2.5f, faction);
					faction.razed.merge(type.name(), dmg * 2.5f, Float::sum);
				}
			}
			return;
		}
		if (fightUnit != null) {
			// snowballs against fire mobs: the Hearth's Snow Golems are its answer to the Nether
			if (type == UnitType.SNOW_GOLEM && fightUnit.faction.side == Side.NETHER) dmg *= SNOW_VS_FIRE;
			float sweep = type == UnitType.WARDEN && BOOM ? SWEEP_SHARE : type == UnitType.IRON_GOLEM ? GOLEM_SWEEP : type == UnitType.GIANT && faction.research.contains(Research.GRAVE_LORDS) ? 0.5f : 0;
			if (sweep > 0) {
				// its arms sweep: whoever crowds round the target is hit too
				for (Unit u : new java.util.ArrayList<>(match.foesOf(this))) {
					if (u != fightUnit && u.alive() && canHit(u) && u.pos().distanceTo(fightUnit.pos()) <= SWEEP) match.damageUnit(u, dmg * sweep, this);
				}
			}
			match.damageUnit(fightUnit, dmg, this);
			if (fightUnit.alive()) {
				if (type == UnitType.WITHER_SKELETON) fightUnit.mob.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0, false, true));
				if ((type == UnitType.PIGLIN || type == UnitType.PIGLIN_BRUTE) && faction.research.contains(Research.FIRE_ASPECT)
						&& !match.territory.isWet(fightUnit.pos().x, fightUnit.pos().z)) fightUnit.mob.igniteForSeconds(3);
				if (type == UnitType.SPIDER && faction.research.contains(Research.VENOM) && !fightUnit.type.isGolem()) {
					fightUnit.mob.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0, false, true));
				}
				if (type == UnitType.BLAZE && !match.territory.isWet(fightUnit.pos().x, fightUnit.pos().z)) fightUnit.mob.igniteForSeconds(4);
				if (type == UnitType.HOGLIN && !fightUnit.type.isGolem()) {
					Vec3 push = fightUnit.pos().subtract(pos());
					Vec3 away = new Vec3(push.x, 0, push.z).normalize().scale(0.8);
					fightUnit.mob.push(away.x, 0.35, away.z);
				}
			}
			if (type == UnitType.CAVE_SPIDER && fightUnit.alive() && !fightUnit.type.isGolem()) {
				fightUnit.mob.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0, false, true));
			}
			if (type == UnitType.SNOW_GOLEM && fightUnit.alive()) {
				fightUnit.mob.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 1, false, true));
			}
			if (type == UnitType.WITCH && fightUnit.alive()) {
				fightUnit.mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0, false, true));
			}
		} else if (fightBuilding != null) {
			match.damageBuilding(fightBuilding, dmg * buildingDamageFactor(), faction);
			faction.razed.merge(type.name(), dmg * buildingDamageFactor(), Float::sum);
		}
	}

	private float buildingDamageFactor() {
		return switch (type) {
			case IRON_GOLEM, WARDEN -> 1.5f;
			case ZOMBIE -> 1.2f;
			case SNOW_GOLEM, WITCH -> 0.4f;
			case GHAST -> 2.5f;
			case PIGLIN_BRUTE -> 1.3f;
			default -> 1.0f;
		};
	}

	private void blink(Vec3 to) {
		ServerLevel level = level();
		Vec3 from = pos();
		Vec3 dir = to.subtract(from);
		double len = dir.horizontalDistance();
		Vec3 target = len < 2 ? to : from.add(dir.scale((len - 1.5) / len));
		double x = target.x, z = target.z;
		int y = match.surfaceY((int) Math.floor(x), (int) Math.floor(z));
		Fx.burst(level, ParticleTypes.PORTAL, from.add(0, 1, 0), 30, 0.5, 0.5);
		mob.teleportTo(x, y, z);
		Fx.burst(level, ParticleTypes.PORTAL, new Vec3(x, y + 1, z), 30, 0.5, 0.5);
		Fx.sound(level, new Vec3(x, y, z), SoundEvents.ENDERMAN_TELEPORT, 1.5f, 1.0f);
		blinkCooldown = 160;
		pathGoal = null;
	}

	/** Damage a creeper does to each building in its blast (a charged one twice that). */
	private static final float CREEPER_BLAST = Tune.f("creeper.blast", 480f);

	private void startFuse() {
		if (fuse < 0) {
			fuse = 30;
			stopMoving();
			Fx.sound(level(), pos(), SoundEvents.CREEPER_PRIMED, 2.0f, 1.0f);
		}
	}

	private void tickFuse() {
		fuse--;
		Fx.burst(level(), ParticleTypes.SMOKE, pos().add(0, 1.4, 0), 2, 0.2, 0.01);
		if (fuse <= 0) {
			float strong = faction.research.contains(Research.VOLATILE_HEARTS) ? 1.5f : 1f;
			if (charged) match.explode(this, pos(), 6.0f, type.damage * 1.5f * strong * match.damageMultiplier(this), CREEPER_BLAST * 2 * strong);
			else match.explode(this, pos(), 3.8f, type.damage * strong * match.damageMultiplier(this), CREEPER_BLAST * strong);
			mob.discard();
		}
	}

	// ------------------------------------------------------------ support

	/** Crystals a harvester takes home in one trip. */
	public int carryMax() {
		if (type == UnitType.EMBER_GLUTTON) return (int) Tune.f("glutton.carry", 5f);
		return faction.research.contains(Research.COPPER_CARTS) ? CARRY_MAX + 1 : CARRY_MAX;
	}

	/** Weapon reach, research included. */
	public double range() {
		return type.range + match.rangeBonus(this);
	}

	/** How much a treatment restores: it grows with the tech level, like the health it restores. */
	private float treatment(float base) {
		return base * faction.hpMult();
	}

	private void tickSupport() {
		if (supportCooldown > 0) return;
		Unit patient = match.mostHurtAlly(this, type.range, type == UnitType.CLERIC);
		if (patient == null) return;
		supportCooldown = TREAT_TICKS;
		boolean cleric = type == UnitType.CLERIC;
		patient.mob.heal(treatment(cleric ? 5 : 4));
		patient.lastTreatedTick = match.tick;
		match.heals++;
		// a little of it reaches whoever else is hurt beside the patient
		for (Unit u : faction.units) {
			if (u == patient || !u.alive() || (cleric && u.type.isGolem())) continue;
			if (u.type.role == UnitType.Role.HEALER || u.type.role == UnitType.Role.REPAIRER) continue; // medics don't mend medics
			if (u.mob.getHealth() < u.mob.getMaxHealth() && u.pos().distanceTo(patient.pos()) <= 3) u.mob.heal(treatment(2));
		}
		ServerLevel level = level();
		Fx.line(level, cleric ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.WITCH, mob.getEyePosition(), patient.pos().add(0, 1, 0), 0.8);
		Fx.burst(level, ParticleTypes.HEART, patient.pos().add(0, patient.mob.getBbHeight() + 0.3, 0), 2, 0.3, 0.01);
		if (cleric) {
			if (match.tick % 60 < TREAT_TICKS) Fx.sound(level, pos(), SoundEvents.VILLAGER_YES, 0.8f, 1.2f);
			Fx.swing(mob);
			if (faction.research.contains(Research.HOLY_WATER)) {
				// splash water: puts the patient out, scalds Nether units and the undead around them
				patient.mob.clearFire();
				Fx.burst(level, ParticleTypes.SPLASH, patient.pos().add(0, 1, 0), 20, 1.5, 0.1);
				for (Unit foe : match.foesOf(this)) {
					if (foe.alive() && foe.pos().distanceTo(patient.pos()) <= 4 && (foe.faction.side == Side.NETHER || foe.type.isUndead())) {
						match.damageUnit(foe, 4, this);
					}
				}
			}
		}
	}

	/** Engineers patch up the most damaged golem within reach once a second, whatever else they're doing. */
	private void tickGolemRepair() {
		if (supportCooldown > 0) return;
		Unit golem = match.mostHurtGolem(this, GOLEM_REPAIR_REACH);
		if (golem == null) return;
		supportCooldown = TREAT_TICKS;
		golem.mob.heal(treatment(8));
		match.golemRepairs++;
		ServerLevel level = level();
		Vec3 c = golem.pos().add(0, golem.mob.getBbHeight() * 0.6, 0);
		mob.getLookControl().setLookAt(c.x, c.y, c.z);
		Fx.swing(mob);
		Fx.line(level, ParticleTypes.WAX_OFF, mob.getEyePosition(), c, 0.7);
		Fx.burst(level, ParticleTypes.WAX_OFF, c, 4, 0.4, 0.05);
		if (match.tick % 60 < TREAT_TICKS) Fx.sound(level, pos(), SoundEvents.ANVIL_USE, 0.5f, 1.8f);
	}

	// ------------------------------------------------------------ repair

	private void tickRepair() {
		Building b = targetBuilding;
		if (b == null || b.destroyed || b.faction != faction) {
			order = Order.IDLE;
			anchor = pos();
			return;
		}
		if (b.hp >= b.maxHp() && b.complete) {
			// look for a damaged golem nearby, otherwise go idle
			order = Order.IDLE;
			anchor = pos();
			return;
		}
		if (b.distanceTo(pos()) > 2.5) {
			navigate(b.approachPoint(pos()));
			return;
		}
		stopMoving();
		pathGoal = null;
		b.hp = Math.min(b.maxHp(), b.hp + (faction.research.contains(Research.MASONRY) ? 2.8f : 1.4f));
		if (match.tick % 10 == 0) {
			Vec3 c = b.center().add(0, 1, 0);
			mob.getLookControl().setLookAt(c.x, c.y, c.z);
			Fx.swing(mob);
			Fx.burst(level(), ParticleTypes.WAX_OFF, b.approachPoint(pos()).add(0, 1, 0), 3, 0.4, 0.05);
		}
		if (match.tick % 30 == 0) Fx.sound(level(), pos(), SoundEvents.ANVIL_USE, 0.6f, 1.6f);
	}

	// ------------------------------------------------------------ harvesting

	private void releaseCrystal() {
		if (harvestTarget != null && harvestIndex >= 0 && harvestTarget.reservedBy[harvestIndex] == this) {
			harvestTarget.reservedBy[harvestIndex] = null;
		}
		harvestIndex = -1;
	}

	/** Lab knob flee.safe: 0 = harvesters run to the nearest Depot even when that is the one under attack (before v0.36). */
	private static final boolean FLEE_SAFE = Tune.f("flee.safe", 1f) > 0;
	private static final boolean HARVEST_RESCUE = Tune.f("harvest.rescue", 1f) > 0;

	private void tickHarvest() {
		if (match.tick - lastHurtTick < 10 && lastAttacker != null && lastAttacker.alive()) {
			fleeUntil = match.tick + 160; // run home for 8 seconds
			releaseCrystal();
		}
		if (faction.wary && (match.tick + mob.getId()) % 10 == 0 && match.fighterNear(faction, pos(), 11)) {
			fleeUntil = Math.max(fleeUntil, match.tick + 60); // the AI's harvesters don't wait for the first blow
			releaseCrystal();
		}
		if (match.tick < fleeUntil) {
			Building near = match.nearestDepot(faction, pos());
			Building safe = FLEE_SAFE ? match.safeDepot(faction, pos()) : near;
			if (carry > 0 && safe == near) deliver();
			else if (safe != null) navigate(safe.door());
			return;
		}
		if (carry >= carryMax()) {
			deliver();
			return;
		}
		if (harvestTarget != null && harvestIndex >= 0) {
			if (!harvestTarget.isRipe(harvestIndex) || harvestTarget.reservedBy[harvestIndex] != this) {
				releaseCrystal();
			}
		}
		if (harvestIndex < 0) {
			resetStuck();
			if (scanTimer > 0) return;
			scanTimer = 20;
			if (!match.reserveCrystal(this)) {
				if (carry > 0) {
					deliver();
				} else if (faction.wary && harvestTarget != null && match.fieldRaided(faction, harvestTarget)) {
					Building safe = match.safeDepot(faction, pos());
					if (safe != null && safe.distanceTo(pos()) > 5) navigate(safe.door());
				} else if (harvestTarget != null) {
					// Wait at the field for something to ripen.
					Vec3 c = Vec3.atCenterOf(harvestTarget.core);
					if (pos().distanceTo(c) > 8 && !(HARVEST_RESCUE && unstuck(c))) navigate(c);
				}
				return;
			}
		}
		BlockPos crystal = harvestTarget.crystals.get(harvestIndex);
		Vec3 cp = Vec3.atBottomCenterOf(crystal);
		if (cp.distanceTo(pos()) > 2.2) {
			if (stuck(cp.distanceTo(pos()))) {
				// can't get there (cliff, water, wall): skip this crystal for a minute
				unreachable.put(harvestTarget.index * 1000L + harvestIndex, match.tick + 1200);
				releaseCrystal();
				resetStuck();
				return;
			}
			pickTimer = 0;
			if (HARVEST_RESCUE && unstuck(cp)) return; // wedged: the same rescue the fighters have
			navigate(cp);
			return;
		}
		stopMoving();
		pathGoal = null;
		mob.getLookControl().setLookAt(cp.x, cp.y, cp.z);
		if (++pickTimer >= 14) {
			pickTimer = 0;
			if (harvestTarget.harvest(match, harvestIndex) > 0) {
				carry++;
				harvestTarget.book(faction.side, StarshardField.VALUE * (faction.side == Side.HEARTH ? HEARTH_YIELD : GILDED_YIELD));
			}
			unstickAttempts = 0;
			releaseCrystal();
		}
	}

	private Vec3 lastWalkPos;
	private int lastDeliveryTick = -1;

	/** Self-test bookkeeping: how fast this side's harvesters actually cover ground while walking. */
	private void noteHarvestWalk() {
		Vec3 p = pos();
		if (lastWalkPos != null && !mob.getNavigation().isDone()) {
			faction.harvestWalkTicks++;
			faction.harvestWalkDist += Math.sqrt(Math.pow(p.x - lastWalkPos.x, 2) + Math.pow(p.z - lastWalkPos.z, 2));
		}
		lastWalkPos = p;
	}

	private Vec3 standAt;
	private int standSeconds, standCarry;
	private String standWhy = "";

	/** Diagnostics, once a second: a harvester that stands still for 5 seconds or more, and why. */
	private void noteStanding() {
		faction.harvesterSeconds++;
		if (standAt == null || standAt.distanceTo(pos()) > 1.2 || carry != standCarry) {
			standAt = pos();
			standCarry = carry;
			standSeconds = 0;
			return;
		}
		standSeconds++;
		String why;
		if (order != Order.HARVEST) why = "order " + order;
		else if (match.tick < fleeUntil) why = "hiding at home after a hit";
		else if (carry >= carryMax() || (harvestIndex < 0 && carry > 0)) why = match.nearestDepot(faction, pos()) == null ? "no depot" : "can't get to the depot";
		else if (harvestIndex >= 0) why = "can't get to its crystal";
		else why = match.noCrystalReason(this);
		if (!why.equals(standWhy)) {
			standWhy = why;
			standSeconds = 1;
		}
		if (standSeconds < 5) return;
		faction.idleBy.merge(why, standSeconds == 5 ? 5 : 1, Integer::sum);
		if (standSeconds > faction.idleLongest) {
			faction.idleLongest = standSeconds;
			faction.idleLongestWhy = why;
		}
		if (standSeconds == 12 && MatchManager.DIAG && faction.idleLogged++ < 12) {
			LightVsBlight.LOGGER.info("LVB IDLE t={}s {} {} | carry {} {}", match.playTicks / 20, faction.side, why, carry, stallDiag());
		}
	}

	private void deliver() {
		Building depot = match.nearestDepot(faction, pos());
		if (depot == null) {
			if (match.tick % 200 == 0) match.announce(faction, "Build a Depot so Copper Golems can unload Starshard", "");
			return;
		}
		if (depot.distanceTo(pos()) > 3.5) {
			// If the near side of the Depot can't be reached, try walking to its front door instead.
			boolean useDoor = stuckTicks > 200 && stuckTicks < 500;
			if (stuckTicks >= 500) resetStuck();
			stuck(depot.distanceTo(pos()));
			Vec3 to = useDoor ? depot.door() : depot.approachPoint(pos());
			// a golem wedged on its way home used to try the same two ways round for as long as it lived
			if (!(HARVEST_RESCUE && unstuck(to))) navigate(to);
			return;
		}
		resetStuck();
		unstickAttempts = 0;
		int gained = Math.round(carry * StarshardField.VALUE * (faction.side == Side.HEARTH ? HEARTH_YIELD : GILDED_YIELD));
		faction.earn(gained, "harvest");
		faction.deliveries++;
		if (lastDeliveryTick >= 0) {
			faction.tripTicks += match.tick - lastDeliveryTick;
			faction.trips++;
		}
		lastDeliveryTick = match.tick;
		match.deliveries++;
		carry = 0;
		Fx.burst(level(), ParticleTypes.END_ROD, depot.center().add(0, 2, 0), 8, 0.5, 0.05);
		Fx.sound(level(), depot.center(), SoundEvents.AMETHYST_BLOCK_CHIME, 2.0f, 1.0f);
	}

	// ------------------------------------------------------------ movement

	/** The Hearth's smiths waste less: this much more Starshard out of every crystal (v0.25). */
	public static final float HEARTH_YIELD = Tune.f("hearth.yield", 1.25f), GILDED_YIELD = Tune.f("gilded.yield", 1.43f);

	/** Lab option, off (no measurable effect over 288 games): a piglin or hoglin that is fighting doesn't turn; the timer only runs while it stands or walks off netherrack. */
	public static final boolean BATTLE_RAGE = Tune.f("zombify.rage", 0f) > 0;
	private int lastStrikeTick = -1000;

	/** Hit something, or was hit, in the last 5 seconds. */
	public boolean inBattle() {
		return match.tick - lastStrikeTick < 100 || match.tick - lastHurtTick < 100;
	}

	/** How much faster piglins and hoglins turn on the Blight's creep (1 = no faster). */
	private static final float CREEP_TURNS = Tune.f("zombify.creep", 1f);
	/** Ticks this piglin or hoglin has spent off netherrack (it turns zombified at Tech.ZOMBIFY_SECONDS). */
	public int offRackTicks;
	/** The AI called this unit home before it turned zombified. */
	public boolean recalled;
	/** Self-test bookkeeping: the AI sent this unit in an attack wave. */
	public boolean inWave;

	/** Ticks off netherrack before this unit turns zombified. */
	public int zombifyLimit() {
		return (int) (((faction.research.contains(Research.RACKWALKERS) ? 90 : Tech.ZOMBIFY_SECONDS) + Tune.f("zombify.extra", 0f)) * 20);
	}
	/** No portal jumps before this tick (no bouncing between portals). */
	public int portalCooldownUntil;

	/** After a teleport (portal jump): forget the old path and route, measure stuck progress afresh. */
	public void afterTeleport() {
		pathGoal = null;
		route = null;
		lastProgressPos = null;
		goalWatch = null;
		noProgressTicks = 0;
		noGoalTicks = 0;
		mob.getNavigation().stop();
	}

	/**
	 * Magma cubes walk with an ordinary move control (see Match.spawnUnit), so they follow paths like any mob; this
	 * only adds a little bounce while they're under way, so they still look like magma cubes.
	 */
	private void steerSlime() {
		// A hop now and then so they still read as slimes. In the air a mob has almost no grip, so the hop carries
		// it forward along its path at walking pace; harvesters, heavy with crystals, hop less often.
		int every = type.role == UnitType.Role.HARVESTER ? 40 : 20;
		if (!mob.onGround() || mob.getNavigation().isDone() || (match.tick + mob.getId()) % every != 0) return;
		net.minecraft.world.level.pathfinder.Path path = mob.getNavigation().getPath();
		if (path == null || path.isDone()) return;
		Vec3 next = path.getNextEntityPos(mob);
		Vec3 d = new Vec3(next.x - mob.getX(), 0, next.z - mob.getZ());
		if (d.lengthSqr() < 0.04) return;
		d = d.normalize().scale(0.22);
		mob.setDeltaMovement(d.x, 0.3, d.z);
	}

	/** Walk towards a point. Returns true once within reach. */
	private boolean arrive(Vec3 to, double reach) {
		if (to == null) return true;
		if (pos().distanceToSqr(to.x, pos().y, to.z) <= reach * reach) {
			stopMoving();
			pathGoal = null;
			noProgressTicks = 0;
			unstickAttempts = 0;
			return true;
		}
		// a few steps short, with no way any closer (a tree, a crystal or a building stands on the spot): that will do
		if (ROUTE_KEEP && noPathStreak >= 3 && noPathGoal != null && noPathGoal.distanceToSqr(to) < 4 && !type.isFlyer()
				&& pos().distanceToSqr(to.x, pos().y, to.z) <= 3.5 * 3.5 && Math.abs(pos().y - to.y) <= 3) {
			stopMoving();
			pathGoal = null;
			noPathStreak = 0;
			noProgressTicks = 0;
			unstickAttempts = 0;
			return true;
		}
		Vec3 via = match.portalHop(this, to);
		if (via != null) {
			to = via;
			// at the door, waiting its turn through a breach: that isn't stuck (it used to be shoved away again and again)
			if (WALK_NUDGE && Math.hypot(via.x - pos().x, via.z - pos().z) <= 2.5) {
				stopMoving();
				pathGoal = null;
				noProgressTicks = 0;
				noGoalTicks = 0;
				unstickAttempts = 0;
				return false;
			}
		}
		if (!type.isFlyer() && unstuck(to)) return false;
		navigate(to);
		return false;
	}

	/**
	 * Path towards a point. Long trips are cut into ~32 block legs because vanilla pathfinding has a limited range.
	 */
	public void navigate(Vec3 to) {
		if (type.isFlyer()) {
			flyGoal = to;
			return;
		}
		// a bouncing cube can only plan a path from the ground (vanilla refuses mid-air): keep the old plan until it lands
		if (type.isSlime() && !mob.onGround() && Math.abs(mob.getDeltaMovement().y) > 0.01) return;
		// nor can anyone else: a search in mid-jump comes back empty, which used to count as "no way there" and made
		// units on hilly ground stand and wait on their own waypoint (v0.29). Land first, but don't wait forever.
		if (WALK_AIR && !type.isSlime()) {
			if (mob.onGround() || mob.isInWater() || mob.isPassenger()) airTicks = 0;
			else if (++airTicks < 20) {
				airSkips++;
				if (urgent) stepToward(to);
				return;
			}
		}
		// the last searches found no way any closer: wait longer each time before asking again (a stuck group searching
		// twice each half second slowed the server to a crawl), unless the goal has really moved
		if (noPathStreak > 0) {
			if (noPathFrom.distanceTo(pos()) > 3) noPathStreak = 0;
			else if (match.tick < noPathUntil && noPathGoal.distanceToSqr(to) < 64) {
				walkWaits++;
				if (urgent) stepToward(to);
				return;
			}
		}
		boolean idle = mob.getNavigation().isDone();
		boolean goalMoved = pathGoal == null || pathGoal.distanceToSqr(to) > 4;
		if (!goalMoved) {
			if (!idle && repathTimer > 0) return;
			// on a route, go on to the next waypoint right away
			if (idle && repathTimer > (route != null ? 17 : 10)) return;
		}
		// a whole army given one order used to look for its paths in the same tick (0.2-0.4 s for 200 units): once a
		// tick has had its share, the others go in the next ones, nobody more than a second late
		if (match.pathsBusy() && pathTurn < 5 + mob.getId() % 15) {
			pathTurn++;
			if (urgent) stepToward(to);
			return;
		}
		pathTurn = 0;
		long began = System.nanoTime();
		try {
			search(to);
		} finally {
			match.pathNanos += System.nanoTime() - began;
		}
	}

	/** Ticks this unit has waited for its turn to look for a path. */
	private int pathTurn;

	private void search(Vec3 to) {
		repathTimer = 20;
		pathGoal = to;
		Vec3 here = pos();
		Vec3 leg = to;
		double d = here.distanceTo(new Vec3(to.x, here.y, to.z));
		Vec3 waypoint = routeLeg(here, to, d);
		if (waypoint != null) {
			leg = waypoint;
		} else if (d > 36) {
			Vec3 dir = new Vec3(to.x - here.x, 0, to.z - here.z).normalize();
			double lx = here.x + dir.x * 32, lz = here.z + dir.z * 32;
			leg = new Vec3(lx, match.surfaceY((int) Math.floor(lx), (int) Math.floor(lz)), lz);
		}
		lastLeg = leg;
		boolean found = mob.getNavigation().moveTo(leg.x, leg.y, leg.z, 1.0);
		if (MatchManager.DIAG) traceWalk(here, leg, found);
		// "as close as you can get" is where we stand: that's no way at all, and used to count as one forever
		if (WALK_STALL && found && endsHere(here, leg)) found = false;
		if (!found) {
			// No full path; try a shorter hop in the same direction.
			Vec3 half = here.add(leg.subtract(here).scale(0.5));
			if (noPathStreak > 2 || !mob.getNavigation().moveTo(half.x, match.surfaceY((int) Math.floor(half.x), (int) Math.floor(half.z)), half.z, 1.0)
					|| WALK_STALL && endsHere(here, leg)) {
				// The pathfinder found nothing at all (big mobs in tight spots): just walk straight at it.
				noPathCount++;
				routeAim = 0;
				if (noPathStreak == 0) noPathFrom = here;
				noPathStreak++;
				noPathGoal = to;
				noPathUntil = match.tick + Math.min(80, 10 * noPathStreak);
				Vec3 step = here.add(new Vec3(leg.x - here.x, 0, leg.z - here.z).normalize().scale(4));
				mob.getMoveControl().setWantedPosition(step.x, match.surfaceY((int) Math.floor(step.x), (int) Math.floor(step.z)), step.z, 1.0);
				repathTimer = 10;
				return;
			}
		}
		urgent = false;
		// a way that leads somewhere: the count of failed searches starts again
		net.minecraft.world.level.pathfinder.Path way = mob.getNavigation().getPath();
		if (way != null && !way.canReach()) routeAim = 0; // no way to that one: choose again
		if (WALK_AIR && noPathStreak > 0 && way != null && way.getNodeCount() > 2) noPathStreak = 0;
	}

	/** The path just found gets us no closer to {@code leg} than we are. */
	private boolean endsHere(Vec3 here, Vec3 leg) {
		net.minecraft.world.level.pathfinder.Path got = mob.getNavigation().getPath();
		return got != null && !got.canReach() && got.getEndNode() != null && here.distanceTo(new Vec3(leg.x, here.y, leg.z)) > 2.5
				&& Math.hypot(got.getEndNode().x + mob.getBbWidth() / 2 - here.x, got.getEndNode().z + mob.getBbWidth() / 2 - here.z) < 1.5;
	}

	/** Lab knob walk.air: 0 = searches in mid-air count as failures (before v0.29). */
	private static final boolean WALK_AIR = Tune.f("walk.air", 1f) > 0;
	/** Lab knob walk.stall: 0 = a path that ends where the unit stands counts as a way (before v0.36). */
	private static final boolean WALK_STALL = Tune.f("walk.stall", 1f) > 0;
	private int airTicks;
	private int walkWaits;
	/** Diagnostics: the last walking decisions (where from, which leg, what the pathfinder made of it), printed when stuck. */
	private final java.util.ArrayDeque<String> walkTrace = new java.util.ArrayDeque<>();

	private void traceWalk(Vec3 here, Vec3 leg, boolean found) {
		net.minecraft.world.level.pathfinder.Path way = mob.getNavigation().getPath();
		String end = way == null || way.getEndNode() == null ? "-" : (way.getEndNode().x - match.x0) + "," + way.getEndNode().y + "," + (way.getEndNode().z - match.z0);
		walkTrace.add(match.tick % 10000 + ": " + String.format("%.1f,%.1f,%.1f", here.x - match.x0, here.y, here.z - match.z0) + (mob.onGround() ? "" : "^") + ">"
				+ (int) (leg.x - match.x0) + "," + (int) leg.y + "," + (int) (leg.z - match.z0) + " r" + (route == null ? "-" : routeIdx + "/" + route.size()) + (found ? " ok" : " FAIL")
				+ (way == null ? "" : " n" + way.getNodeCount() + (way.canReach() ? "" : "!") + " end " + end) + " w" + walkWaits);
		walkWaits = 0;
		while (walkTrace.size() > 10) walkTrace.poll();
	}

	public String walkTrace() {
		return String.join(" | ", walkTrace);
	}
	/** Times navigate() waited for the unit to land (diagnostics). */
	public int airSkips;

	/** Searches in a row that found no way closer, from where, toward what, and when to try again. */
	private int noPathStreak, noPathUntil;
	private Vec3 noPathFrom, noPathGoal;

	/** Times the pathfinder found no path at all (diagnostics). */
	public int noPathCount;

	public int unstickAttemptsNow() {
		return unstickAttempts;
	}

	private int lastWalkTick = -10;
	/** Set after a stuck episode: take a planned route next time even where the straight line looks clear. */
	private boolean forceRoute;

	/** Where navigate() last sent the pathfinder (diagnostics). */
	public Vec3 lastLeg;

	/** Self-test units the AI must not give orders to (it would spoil the check). */
	public boolean aiIgnore;
	/** Self-test squads that must stay what they are (the wall check's Hoglins turned zombified on the way to the wall). */
	public boolean testNoTurn;
	/** Creeper struck by Storm Call: twice the blast. */
	public boolean charged;
	/** Outpost guard: the outpost it belongs to (it fights only sides that attacked the outpost). */
	public Sites.Site guardOf;

	/** Mercenaries: the match tick their contract runs out (they leave then); -1 for everyone else. */
	public int expiresAt = -1;

	/** A walk over the board survey (WalkMap.route) toward routeGoal, used when the straight line is blocked. */
	private java.util.List<int[]> route;
	private Vec3 routeGoal;
	private int routeIdx;
	/** The waypoint being walked to: routeIdx or one of the two after it. */
	private int routeAim;
	/** Lab knob route.keep: 0 = pick the waypoint afresh at every step, and never settle for "close enough" (before v0.31). */
	private static final boolean ROUTE_KEEP = Tune.f("route.keep", 1f) > 0;
	/** Lab knob route.skip: 0 = the old way of counting waypoints. */
	private static final boolean ROUTE_SKIP = Tune.f("route.skip", 1f) > 0;
	private int routeRetryTick;
	private int routeMadeTick;

	/**
	 * The next point to walk to when the straight line to the goal crosses a cliff, a tree or a gap, following a
	 * route worked out over the board survey; null when the plain way works (open ground) or there's no route.
	 */
	private Vec3 routeLeg(Vec3 here, Vec3 to, double d) {
		WalkMap walk = match.walk;
		if (walk == null || d < 6) {
			route = null;
			breach = null;
			return null;
		}
		// keep the route while the goal stays put, or (a moving target) drifts a little for a few seconds
		double goalShift = route == null ? Double.MAX_VALUE : routeGoal.distanceToSqr(to);
		boolean keep = goalShift <= 16 || (goalShift <= 144 && match.tick - routeMadeTick < 60);
		if (routeWalled && walk.openings != seenOpenings) keep = false; // somebody has made an opening since
		if (!keep) {
			route = null;
			breach = null;
			routeWalled = false;
			Vec3 probe = to;
			if (d > 36) probe = here.add(new Vec3(to.x - here.x, 0, to.z - here.z).normalize().scale(36));
			if (!forceRoute && walk.straightWalk(here.x, here.z, probe.x, probe.z, wide(), faction.side)) return null;
			if (match.tick < routeRetryTick || !walk.takeRouteBudget()) return null;
			forceRoute = false;
			routeMadeTick = match.tick;
			route = walk.route((int) Math.floor(here.x), (int) Math.floor(here.z), (int) Math.floor(to.x), (int) Math.floor(to.z), 10, wide(),
					faction.side, breaksWalls() && order != Order.IDLE);
			seenOpenings = walk.openings;
			if (walk.breach != null) {
				routeWalled = true;
				if (breaksWalls()) breach = match.buildingAt(walk.breach[0], walk.breach[1]);
			}
			routeGoal = to;
			routeIdx = 0;
			routeAim = 0;
			if (route == null) {
				routeRetryTick = match.tick + 100;
				return null;
			}
		}
		// Standing at a waypoint further on than the one we count from: we cut the corner to it (see below), so the ones
		// before it are done. Without this the unit was sent to where it already stood, called that a failed search and
		// waited: ~1,000 stops a game, for every kind of unit (since v0.10, found in v0.29).
		if (ROUTE_SKIP) {
			for (int k = Math.min(route.size() - 1, routeIdx + 2); k > routeIdx; k--) {
				if (distXZ(here, route.get(k)) < 3) {
					routeIdx = k;
					break;
				}
			}
		}
		while (routeIdx < route.size() - 1 && distXZ(here, route.get(routeIdx)) < 4) routeIdx++;
		if (distXZ(here, route.get(routeIdx)) > 40) {
			route = null; // wandered off (fighting, knocked back): work it out again next time
			return null;
		}
		// aim at the furthest of the next few waypoints that's a straight walk away
		// and keep to it: choosing afresh every time sent units back and forth between two waypoints, each of them the
		// "furthest straight walk" from where the other one is (v0.31)
		int best = ROUTE_KEEP ? Math.max(routeIdx, Math.min(routeAim, Math.min(route.size() - 1, routeIdx + 2))) : routeIdx;
		for (int k = best + 1; k < Math.min(route.size(), routeIdx + 3); k++) {
			int[] q = route.get(k);
			if (walk.straightWalk(here.x, here.z, q[0] + 0.5, q[1] + 0.5, wide(), faction.side)) best = k;
			else break;
		}
		routeAim = best;
		int[] w = route.get(best);
		if (best == route.size() - 1 && Math.hypot(w[0] + 0.5 - to.x, w[1] + 0.5 - to.z) < 3) return to;
		return new Vec3(w[0] + 0.5, match.surfaceY(w[0], w[1]), w[1] + 0.5);
	}

	/** Big units need room on both sides: golems, horses, ravagers, spiders. */
	private boolean wide() {
		return mob.getBbWidth() > 1.1f;
	}

	private static double distXZ(Vec3 p, int[] c) {
		return Math.hypot(c[0] + 0.5 - p.x, c[1] + 0.5 - p.z);
	}

	/**
	 * Harvest stalls (full games): what stands around a harvester that can't get anywhere. Its feet, the block below
	 * and above, the walk survey against the real ground in the 5x5 around it, and the survey along the line to its
	 * next route waypoint (s = survey height, g = real ground, r = reachable in the survey).
	 */
	/** On a path right now. */
	public boolean walking() {
		return !mob.getNavigation().isDone();
	}

	/** Self-test: what a unit just told to move is up to. */
	public String orderDiag() {
		return type + " at " + String.format("%.1f,%.1f,%.1f", pos().x - match.x0, pos().y, pos().z - match.z0) + " " + order + " urgent=" + urgent + " held=" + pulledBack + " ground=" + mob.onGround()
				+ " water=" + mob.isInWater() + " noPath=" + noPathStreak + " turn=" + pathTurn + " nav=" + (mob.getNavigation().isDone() ? "done" : "walking") + " speed="
				+ String.format("%.2f", mob.getDeltaMovement().horizontalDistance() * 20) + " slowed=" + mob.hasEffect(MobEffects.SLOWNESS) + " fight=" + (fightUnit == null ? "-" : fightUnit.type) + " route="
				+ (route == null ? "-" : routeIdx + "/" + route.size());
	}

	public String stallDiag() {
		BlockPos p = mob.blockPosition();
		StringBuilder sb = new StringBuilder();
		sb.append(type).append(" at ").append(p.getX() - match.x0).append(',').append(p.getY()).append(',').append(p.getZ() - match.z0)
				.append(" feet=").append(level().getBlockState(p).getBlock().getDescriptionId().replace("block.minecraft.", ""))
				.append(" below=").append(level().getBlockState(p.below()).getBlock().getDescriptionId().replace("block.minecraft.", ""))
				.append(" head=").append(level().getBlockState(p.above()).getBlock().getDescriptionId().replace("block.minecraft.", ""))
				.append(" water=").append(mob.isInWater()).append(' ').append(pathDiag());
		WalkMap w = match.walk;
		if (w == null) return sb.toString();
		sb.append(" | around (survey/ground):");
		for (int dz = -2; dz <= 2; dz++) {
			sb.append(' ');
			for (int dx = -2; dx <= 2; dx++) {
				int x = p.getX() + dx, z = p.getZ() + dz;
				sb.append(w.reachable(x, z) ? "" : "!").append(w.height(x, z)).append('/').append(match.groundBlockY(x, z)).append(dx < 2 ? "," : "");
			}
			sb.append(';');
		}
		Vec3 next = route != null && routeIdx < route.size() ? new Vec3(route.get(routeIdx)[0] + 0.5, 0, route.get(routeIdx)[1] + 0.5) : pathGoal;
		if (next != null) {
			sb.append(" | to ").append((int) next.x - match.x0).append(',').append((int) next.z - match.z0).append(":");
			double dx = next.x - pos().x, dz = next.z - pos().z, len = Math.hypot(dx, dz);
			int steps = (int) Math.min(12, Math.max(1, len / 2));
			for (int i = 1; i <= steps; i++) {
				int x = (int) Math.floor(pos().x + dx * i / steps), z = (int) Math.floor(pos().z + dz * i / steps);
				sb.append(" s").append(w.height(x, z)).append("g").append(match.groundBlockY(x, z)).append(w.reachable(x, z) ? "" : "!");
			}
		}
		if (route != null) {
			sb.append(" | route");
			for (int[] r : route) sb.append(' ').append(r[0] - match.x0).append(',').append(r[1] - match.z0);
		}
		return sb.toString();
	}

	/** Diagnostics: the last searches found no way closer. */
	public boolean goingNowhere() {
		return noPathStreak > 1;
	}

	/** Test runs: where this unit is trying to walk and how that's going. */
	public String pathDiag() {
		Vec3 g = pathGoal;
		return "goal=" + (g == null ? "-" : (int) g.x - match.x0 + "," + (int) g.y + "," + ((int) g.z - match.z0))
				+ " route=" + (route == null ? "-" : routeIdx + "/" + route.size()) + " stuck=" + stuckTicks + " noPath=" + noPathCount
				+ " unstick=" + unstickAttempts;
	}

	/** Walking distance left along the current route, or NaN when not on one. */
	private double routeRemaining() {
		if (route == null) return Double.NaN;
		Vec3 here = pos();
		double sum = distXZ(here, route.get(routeIdx));
		for (int k = routeIdx; k < route.size() - 1; k++) {
			int[] a = route.get(k), b = route.get(k + 1);
			sum += Math.hypot(a[0] - b[0], a[1] - b[1]);
		}
		return sum;
	}

	/**
	 * If we've been trying to walk somewhere without getting anywhere for a few seconds, sidestep; after a few
	 * failed sidesteps, hop to the nearest open ground. Returns true while a recovery move is in progress.
	 */
	/** Lab knob walk.nudge: 0 = no hop off a snag, and waiting at a breach counts as stuck (before v0.31). */
	private static final boolean WALK_NUDGE = Tune.f("walk.nudge", 1f) > 0;
	private Vec3 stillPos;
	private int stillTicks;

	/**
	 * Pressed against a block with a good path ahead: the corner of a leaf, bamboo or a fence catches a wide body where
	 * the pathfinder sees room. After a second and a half, hop towards the next step of the path.
	 */
	private boolean nudge(Vec3 p) {
		if (stillPos == null || p.distanceTo(stillPos) > 0.3) {
			stillPos = p;
			stillTicks = 0;
			return false;
		}
		if (++stillTicks < 30 || !mob.onGround() || !mob.horizontalCollision) return false;
		net.minecraft.world.level.pathfinder.Path way = mob.getNavigation().getPath();
		if (way == null || way.isDone()) return false;
		Vec3 next = way.getNextEntityPos(mob);
		double dx = next.x - p.x, dz = next.z - p.z, d = Math.hypot(dx, dz);
		if (d < 0.05) return false;
		stillTicks = 0;
		match.nudges++;
		mob.setDeltaMovement(dx / d * 0.28, 0.45, dz / d * 0.28);
		return true;
	}

	private boolean unstuck(Vec3 to) {
		Vec3 p = pos();
		if (WALK_NUDGE) nudge(p);
		// Only count ticks we've spent trying to walk: a unit that stood still to fight (or wait) isn't stuck, and
		// counting those ticks made units "unstick" themselves with random sidesteps right after a fight (spinning).
		boolean walkingLastTick = lastWalkTick == match.tick - 1;
		lastWalkTick = match.tick;
		// Also stuck: moving about (sliding along a cliff, bouncing between hops) for 8 s without getting any
		// closer to the goal. Seen with a Lancer that never moved 1 block from one spot to the next for long.
		double togo = route != null ? routeRemaining() : Math.hypot(to.x - p.x, to.z - p.z);
		boolean newGoal = goalWatch == null || goalWatch.distanceToSqr(to) > 4 || route != goalRoute;
		if (!walkingLastTick || newGoal || togo < bestToGo - 1.0) {
			if (newGoal || !walkingLastTick) {
				goalWatch = to;
				goalRoute = route;
			}
			bestToGo = togo;
			noGoalTicks = 0;
		} else {
			noGoalTicks++;
		}
		boolean wandering = noGoalTicks >= 160;
		if (!wandering && (!walkingLastTick || lastProgressPos == null || p.distanceTo(lastProgressPos) > 1.0)) {
			lastProgressPos = p;
			noProgressTicks = 0;
			return false;
		}
		if (!wandering && ++noProgressTicks < 80) return false;
		noProgressTicks = 0;
		noGoalTicks = 0;
		bestToGo = togo;
		unstickAttempts++;
		match.noteStuck(this);
		if (unstickAttempts == 1) {
			// first, plan again: a fresh route over the board survey, even if the straight line looks clear
			route = null;
			routeRetryTick = 0;
			forceRoute = true;
			pathGoal = null;
			return false;
		}
		// a harvester that stands still costs income: one sidestep, then hop
		if (unstickAttempts <= (type.role == UnitType.Role.HARVESTER ? 2 : 3)) {
			double ang = match.tick * 2.39996; // golden-angle spread so each attempt tries a new direction
			double sx = p.x + Math.cos(ang) * 4, sz = p.z + Math.sin(ang) * 4;
			mob.getNavigation().moveTo(sx, match.surfaceY((int) Math.floor(sx), (int) Math.floor(sz)), sz, 1.0);
			pathGoal = null;
			repathTimer = 30;
			return true;
		}
		unstickAttempts = 0;
		// hop to the nearest open, walkable spot with room overhead for this unit (and its rider)
		int need = Math.min(6, (int) Math.ceil(mob.getBbHeight()) + (mob.isVehicle() ? 2 : 0) + 1);
		// first at about our own height; failing that, out of the pit or off the vine we are hanging on
		for (int climb = 3; climb <= 12; climb += 9) {
			for (int r = 2; r <= 10; r++) {
				for (int a = 0; a < 16; a++) {
					int x = (int) Math.floor(p.x + Math.cos(a * Math.PI / 8) * r), z = (int) Math.floor(p.z + Math.sin(a * Math.PI / 8) * r);
					int y = match.surfaceY(x, z);
					if (Math.abs(y - p.y) <= climb && match.headroom(x, z, need) && (match.walk == null || match.walk.free(x, z))) {
						mob.teleportTo(x + 0.5, y, z + 0.5);
						pathGoal = null;
						return true;
					}
				}
			}
		}
		return false;
	}

	private int underground;

	/**
	 * A unit that has been well below the battlefield for 5 seconds (it fell down a cave, or sank to the bottom of a
	 * lake) comes up at the nearest dry, open ground. Nothing leads back up from there, so it was lost for the match.
	 */
	private boolean climbOut() {
		if (type.isFlyer() || mob.isPassenger() || match.walk == null || match.duelMode) return false;
		Vec3 p = pos();
		int x0 = (int) Math.floor(p.x), z0 = (int) Math.floor(p.z);
		if (!match.inArena(x0, z0) || p.y >= match.groundBlockY(x0, z0) - 4) {
			underground = 0;
			return false;
		}
		// under a roof or a branch isn't underground: there, the board is right beside it at its own level
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				if (match.walk.reachable(x0 + dx, z0 + dz) && Math.abs(match.walk.height(x0 + dx, z0 + dz) + 1 - p.y) <= 3) {
					underground = 0;
					return false;
				}
			}
		}
		if (++underground < 5) return false;
		int need = Math.min(6, (int) Math.ceil(mob.getBbHeight()) + (mob.isVehicle() ? 2 : 0) + 1);
		for (int r = 0; r <= 24; r++) {
			for (int a = 0; a < (r == 0 ? 1 : 16); a++) {
				int x = (int) Math.floor(p.x + Math.cos(a * Math.PI / 8) * r), z = (int) Math.floor(p.z + Math.sin(a * Math.PI / 8) * r);
				if (!match.walk.dryReachable(x, z) || !match.walk.free(x, z) || !match.headroom(x, z, need)) continue;
				boolean wet = mob.isInWater();
				mob.teleportTo(x + 0.5, match.surfaceY(x, z), z + 0.5);
				underground = 0;
				noPathStreak = 0;
				route = null;
				pathGoal = null;
				if (!wet) match.climbedOut++;
				else match.fishedOut++;
				return true;
			}
		}
		return false;
	}

	private void stopMoving() {
		lastLeg = null;
		if (type.isFlyer()) flyGoal = null;
		else mob.getNavigation().stop();
	}

	/** Flyers are moved directly: cruise above the terrain, dive onto whatever they're fighting. */
	private void tickFlight() {
		Vec3 p = pos();
		Vec3 goal = flyGoal;
		double ground = Math.max(match.surfaceY((int) Math.floor(p.x), (int) Math.floor(p.z)),
				goal == null ? 0 : match.surfaceY((int) Math.floor(goal.x), (int) Math.floor(goal.z)));
		double targetY = ground + cruiseHeight(type);
		double tx = p.x, tz = p.z;
		if (goal != null) {
			tx = goal.x;
			tz = goal.z;
			double horiz = Math.hypot(goal.x - p.x, goal.z - p.z);
			// swoop: drop down onto the target for the last few blocks
			if (fightUnit != null && horiz < 8) targetY = fightUnit.pos().y + fightUnit.mob.getBbHeight() * 0.5;
			else if (fightBuilding != null && horiz < 8) targetY = fightBuilding.maxY() + 1.5;
		}
		double speed = type.speed;
		double dx = tx - p.x, dz = tz - p.z, dy = targetY - p.y;
		double h = Math.hypot(dx, dz);
		double mx = 0, mz = 0;
		if (h > 0.3) {
			double f = Math.min(speed, h) / h;
			mx = dx * f;
			mz = dz * f;
			float yaw = (float) (Math.toDegrees(Math.atan2(-dx, dz)));
			mob.setYRot(yaw);
			mob.setYHeadRot(yaw);
			mob.yBodyRot = yaw;
		} else if (goal != null && fightUnit == null && fightBuilding == null) {
			flyGoal = null;
		}
		double my = Math.max(-0.45, Math.min(0.35, dy * 0.25));
		mob.setPos(p.x + mx, p.y + my, p.z + mz);
		mob.setDeltaMovement(Vec3.ZERO);
	}

	/** A Strider with riders sets them down where it stops, or as soon as enemies are close. */
	private void tickStriderCargo() {
		cargo.removeIf(c -> !c.alive() || !c.mob.isPassenger());
		if (cargo.isEmpty()) {
			unloadOnArrival = false;
			return;
		}
		if (order == Order.MOVE || order == Order.ATTACK_MOVE) unloadOnArrival = true;
		if (!unloadOnArrival || match.tick % 10 != 0) return;
		boolean arrived = order == Order.IDLE;
		boolean danger = match.nearestEnemyUnit(this, 8) != null;
		if (arrived || danger) {
			stopMoving();
			java.util.List<Unit> riders = new java.util.ArrayList<>(cargo);
			unload();
			if (danger) for (Unit r : riders) if (r.alive()) r.orderMove(r.pos(), true);
		}
	}

	// ------------------------------------------------------------ airship

	private float airshipLastHp = -1;
	private int airshipHurtCooldown, airshipSailTimer = 100;

	private void boardingSound() {
		if (type != UnitType.AIRSHIP) {
			Fx.sound(level(), pos(), SoundEvents.STRIDER_AMBIENT, 1.5f, 1.2f);
			return;
		}
		Fx.sound(level(), pos(), Sounds.AIRSHIP_BELL, 1.5f, 1.5f);
		Fx.sound(level(), pos(), Sounds.AIRSHIP_CREAK, 1.5f, 0.7f);
	}

	/** The airship is a silent mob; its voice is the game's own: hull hits, and sails while it's under way. */
	private void tickAirshipSounds() {
		float hp = mob.getHealth();
		if (airshipHurtCooldown > 0) airshipHurtCooldown--;
		if (airshipLastHp >= 0 && hp < airshipLastHp - 0.5f && airshipHurtCooldown == 0) {
			Fx.sound(level(), pos(), Sounds.AIRSHIP_HURT, 2f, 0.9f + mob.getRandom().nextFloat() * 0.3f);
			airshipHurtCooldown = 10;
		}
		airshipLastHp = hp;
		boolean underWay = order == Order.MOVE || order == Order.ATTACK_MOVE;
		if (underWay && --airshipSailTimer <= 0) {
			Fx.sound(level(), pos(), Sounds.AIRSHIP_SAILS, 1.2f, 1.4f + mob.getRandom().nextFloat() * 0.3f);
			airshipSailTimer = 120 + mob.getRandom().nextInt(100);
		}
	}

	/** Board up to four loadable units: preferably those selected with the ship, otherwise the nearest. */
	public int loadNearby(java.util.List<Unit> preferred) {
		cargo.removeIf(c -> !c.alive() || !c.mob.isPassenger());
		int loaded = 0;
		java.util.List<Unit> candidates = new java.util.ArrayList<>();
		for (Unit u : preferred) if (u != this) candidates.add(u);
		java.util.List<Unit> others = new java.util.ArrayList<>(faction.units);
		others.sort(java.util.Comparator.comparingDouble(u -> u.pos().distanceTo(pos())));
		candidates.addAll(others);
		for (Unit u : candidates) {
			if (cargo.size() >= type.capacity()) break;
			if (u == this || !u.alive() || !u.type.canBeLoaded() || u.mob.isPassenger() || cargo.contains(u)) continue;
			if (Math.hypot(u.pos().x - pos().x, u.pos().z - pos().z) > 10) continue;
			if (u.mob.startRiding(mob, true, false)) {
				cargo.add(u);
				u.orderStop();
				loaded++;
			}
		}
		if (loaded > 0) boardingSound();
		return loaded;
	}

	/** Takes one unit aboard if there's room and it's close enough. */
	public boolean board(Unit u) {
		cargo.removeIf(c -> !c.alive() || !c.mob.isPassenger());
		if (cargo.size() >= type.capacity() || u == this || !u.alive() || !u.type.canBeLoaded() || u.mob.isPassenger()) return false;
		if (Math.hypot(u.pos().x - pos().x, u.pos().z - pos().z) > 10) return false;
		if (!u.mob.startRiding(mob, true, false)) return false;
		cargo.add(u);
		u.orderStop();
		boardingSound();
		return true;
	}

	private void tickBoarding() {
		Unit ship = boardShip;
		if (!ship.alive() || order != Order.MOVE) {
			boardShip = null;
			return;
		}
		double d = Math.hypot(ship.pos().x - pos().x, ship.pos().z - pos().z);
		if (d < 4.5) {
			if (!ship.board(this)) {
				boardShip = null;
				orderStop();
				if (ship.cargo.size() >= ship.type.capacity()) match.announce(faction, "The " + ship.type.displayName + " is full (" + ship.type.capacity() + " units)", "");
			}
		} else if (match.tick % 20 == 0 && ship.pos().distanceTo(dest) > 3) {
			// the ship moved: follow it
			orderBoard(ship);
		}
	}

	/** Strider: it set off with riders, so it sets them down wherever it stops. */
	public boolean unloadOnArrival;

	/** Set everyone down on the ground below the ship. */
	public void unload() {
		Vec3 p = pos();
		unloadOnArrival = false;
		if (!cargo.isEmpty()) {
			if (type == UnitType.AIRSHIP) Fx.sound(level(), p, Sounds.AIRSHIP_CREAK, 2f, 0.75f);
			else Fx.sound(level(), p, SoundEvents.STRIDER_AMBIENT, 1.5f, 1f);
		}
		int i = 0;
		for (Unit u : cargo) {
			if (!u.alive()) continue;
			u.mob.stopRiding();
			double ox = (i % 2 == 0 ? 1.5 : -1.5), oz = (i < 2 ? 1.5 : -1.5);
			int y = match.surfaceY((int) Math.floor(p.x + ox), (int) Math.floor(p.z + oz));
			u.mob.teleportTo(p.x + ox, y, p.z + oz);
			u.anchor = new Vec3(p.x + ox, y, p.z + oz);
			u.orderStop();
			i++;
		}
		cargo.clear();
	}

	/** The ship went down: passengers fall where they are. */
	public void dropCargo() {
		for (Unit u : cargo) if (u.alive()) u.mob.stopRiding();
		cargo.clear();
	}

	// ------------------------------------------------------------ periodic status effects

	/** The undead aren't slowed by enemy ground: the horde keeps coming. */
	public static final boolean HORDE_NOSLOW = Tune.f("horde.noslow", 0f) > 0;

	/** Once a second: creep, light, daylight and upkeep. */
	public void tickEffects(boolean night) {
		ServerLevel level = level();
		BlockPos below = mob.blockPosition().below();
		boolean onCreep = level.getBlockState(below).is(Blocks.SCULK);
		boolean onRack = level.getBlockState(below).is(Blocks.NETHERRACK);
		Vec3 p = pos();
		boolean lit = match.territory.isLit(p.x, p.z);
		boolean dark = match.territory.isDarkened(p.x, p.z);
		boolean wet = match.territory.isWet(p.x, p.z) || mob.isInWater();
		if (wet && mob.isOnFire()) mob.clearFire();
		// enemy ground slows you down: creep for the Hearth and the Nether, netherrack for the Hearth and the Blight
		boolean unslowed = faction.side == Side.BLIGHT && (type == UnitType.WARDEN || (HORDE_NOSLOW && type.isUndead()) || (Match.ECLIPSE_TEARS && dark));
		if (((onCreep && faction.side != Side.BLIGHT) || (onRack && faction.side != Side.NETHER)) && !unslowed) {
			mob.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 0, false, false));
		}
		if (type == UnitType.SNOW_GOLEM && onRack && match.tick % 20 == 0) {
			mob.hurtServer(level, level.damageSources().onFire(), 1); // snow melts on netherrack
			Fx.burst(level, ParticleTypes.FALLING_WATER, p.add(0, 1, 0), 3, 0.3, 0.01);
		}
		if (faction.side == Side.NETHER) {
			if (onRack && !wet && !(Match.ECLIPSE_TEARS && dark)) {
				mob.heal(HOME_HEAL);
				mob.addEffect(new MobEffectInstance(MobEffects.SPEED, 30, 0, false, false));
			}
			// water and rain burn the Nether
			if (wet && match.tick % 20 == 0) {
				mob.hurtServer(level, level.damageSources().magic(), match.territory.isRaining(p.x, p.z) ? 2 : 1);
				Fx.burst(level, ParticleTypes.CLOUD, p.add(0, mob.getBbHeight() * 0.6, 0), 3, 0.3, 0.02);
			}
			if (dark && match.tick % 20 == 0) {
				mob.hurtServer(level, level.damageSources().magic(), Match.ECLIPSE_TEARS ? 2 : 1);
				if (Match.ECLIPSE_TEARS) mob.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 1, false, true));
				Fx.burst(level, ParticleTypes.SCULK_SOUL, p.add(0, mob.getBbHeight() * 0.6, 0), 3, 0.3, 0.02);
			}
			if (type.zombifies() && faction.constructionYard() != null) {
				boolean home = onRack || mob.isPassenger() || match.inOwnFootprint(faction, p) || match.sites.sheltered(faction, p) || testNoTurn;
				if (home) offRackTicks = Math.max(0, offRackTicks - 40);
				else if (!(BATTLE_RAGE && inBattle())) offRackTicks += onCreep ? (int) (20 * CREEP_TURNS) : 20;
				int limit = zombifyLimit();
				if (offRackTicks >= limit) {
					match.zombify(this);
					return;
				}
				if (offRackTicks >= limit / 2) Fx.burst(level, ParticleTypes.ANGRY_VILLAGER, p.add(0, mob.getBbHeight() + 0.3, 0), 1, 0.2, 0);
			}
		}
		if (faction.side == Side.HEARTH) {
			// the Eclipse's dark drains Hearth units: slowly, and visibly, so they can be pulled out of the circle
			if (dark && match.tick % 20 == 0) {
				mob.hurtServer(level, level.damageSources().magic(), Match.ECLIPSE_TEARS ? 2 : 1);
				if (Match.ECLIPSE_TEARS) mob.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 1, false, true));
				Fx.burst(level, ParticleTypes.SCULK_SOUL, p.add(0, mob.getBbHeight() * 0.6, 0), 3, 0.3, 0.02);
			}
		} else if (faction.side == Side.BLIGHT) {
			if ((onCreep && !lit) || (Match.ECLIPSE_TEARS && dark)) {
				mob.heal(faction.research.contains(Research.HUNGERING_DARK) ? HOME_HEAL * 2 : HOME_HEAL);
				mob.addEffect(new MobEffectInstance(MobEffects.SPEED, 30, 0, false, false));
			}
			if (type.isUndead()) {
				ItemStack helmet = mob.getItemBySlot(EquipmentSlot.HEAD);
				if (!helmet.isEmpty()) helmet.setDamageValue(0);
				for (net.minecraft.world.entity.Entity r : mob.getPassengers()) {
					if (r instanceof net.minecraft.world.entity.Mob rm && !rm.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) rm.getItemBySlot(EquipmentSlot.HEAD).setDamageValue(0);
				}
				if (!night && !onCreep && match.playTicks >= 20 * Match.SUN_GRACE && !faction.research.contains(Research.IRON_HELMS) && match.tick % 60 == 0
						&& mob.getHealth() > mob.getMaxHealth() * 0.4f) {
					mob.hurtServer(level, level.damageSources().generic(), 1);
					Fx.burst(level, ParticleTypes.SMOKE, p.add(0, 1.6, 0), 4, 0.2, 0.02);
				}
			}
		}
		if (type.isVillager() || type == UnitType.COPPER_GOLEM || type == UnitType.WARDEN || type.zombifies() || type == UnitType.ZOGLIN
				|| type == UnitType.ZOMBIFIED_PIGLIN) {
			// Brain-driven mobs: make sure nothing re-enabled their vanilla behaviours.
			if (match.tick % 100 == 0) mob.getBrain().removeAllBehaviors();
		}
	}
}
