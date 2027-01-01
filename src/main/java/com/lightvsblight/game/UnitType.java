package com.lightvsblight.game;

import java.util.function.Supplier;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * Every unit either faction can field. Stats are deliberately NOT vanilla: each mob gets RTS-tuned health and damage.
 * Speeds are movement-speed attribute values (0.23 = zombie walk, 0.35 = brisk).
 */
public enum UnitType {
	// ---------------- Hearth ----------------
	CARAVAN(Side.HEARTH, "Llama Caravan", () -> EntityTypes.LLAMA, null, 0, 0, 120, 0, 0, 0, 0.26, 8, null, Role.DEPLOYER, 0,
			"Unpacks into a Town Hall. Select it and press Deploy (G)."),
	COPPER_GOLEM(Side.HEARTH, "Copper Golem", () -> EntityTypes.COPPER_GOLEM, null, 200, 12, 70, 0, 0, 0, 0.30, 8, BuildingType.TOWN_HALL, Role.HARVESTER, 1,
			"Harvester. Picks ripe Starshard and carries it to a Depot."),
	MILITIA(Side.HEARTH, "Militia", () -> EntityTypes.VILLAGER, VillagerProfession.WEAPONSMITH, 100, 8, 45, 5, 2.4, 20, 0.30, 12, BuildingType.MILITIA_HALL, Role.FIGHTER, 1,
			"Spear infantry. Cheap and sturdy. Hits the undead and cavalry 50% harder."),
	CROSSBOWMAN(Side.HEARTH, "Crossbowman", () -> EntityTypes.VILLAGER, VillagerProfession.FLETCHER, 110, 9, 35, 5, 12, 30, 0.29, 14, BuildingType.MILITIA_HALL, Role.FIGHTER, 1,
			"Ranged infantry. Its bolts hit the undead 50% harder."),
	CLERIC(Side.HEARTH, "Cleric", () -> EntityTypes.VILLAGER, VillagerProfession.CLERIC, 150, 10, 30, 0, 8, 40, 0.29, 12, BuildingType.MILITIA_HALL, Role.HEALER, 1,
			"Medic. Heals the most hurt living ally nearby every second, a little to those beside it. Can't heal golems. Right-click one of your units to keep it healed."),
	ENGINEER(Side.HEARTH, "Engineer", () -> EntityTypes.VILLAGER, VillagerProfession.MASON, 200, 10, 30, 0, 4, 20, 0.29, 12, BuildingType.MILITIA_HALL, Role.REPAIRER, 1,
			"Repairs buildings and golems. Right-click a damaged building to fix it, or one of your golems to stay with it and keep it patched up."),
	WOLF(Side.HEARTH, "Wolf", () -> EntityTypes.WOLF, null, 75, 6, 30, 4, 2.0, 16, 0.40, 16, BuildingType.MILITIA_HALL, Role.FIGHTER, 1,
			"Fast, cheap scout."),
	SNOW_GOLEM(Side.HEARTH, "Snow Golem", () -> EntityTypes.SNOW_GOLEM, null, 90, 8, 32, 2.5f, 10, 25, 0.27, 14, BuildingType.GOLEM_FORGE, Role.FIGHTER, 1,
			"Cheap support. Snowballs slow whatever they hit."),
	SIEGE_GOLEM(Side.HEARTH, "Siege Golem", () -> EntityTypes.COPPER_GOLEM, null, 700, 24, 170, 27, 22, 70, 0.25, 24, BuildingType.GOLEM_FORGE, Role.FIGHTER, 4,
			"Artillery. A towering copper construct with a dispenser cannon: long range, splash damage, wrecks buildings, and hits Giants twice as hard. Slow and fragile up close."),
	LANCER(Side.HEARTH, "Mounted Lancer", () -> EntityTypes.HORSE, null, 275, 12, 80, 8, 2.8, 18, 0.42, 16, BuildingType.STABLES, Role.FIGHTER, 2,
			"Cavalry. A militia lancer on horseback: fast, hits hard, great for raids and running down archers."),
	CAMEL_RIDER(Side.HEARTH, "Camel Rider", () -> EntityTypes.CAMEL, null, 450, 16, 140, 7, 10, 30, 0.30, 16, BuildingType.STABLES, Role.FIGHTER, 3,
			"Heavy cavalry. A camel carrying a militia and a crossbowman: tough and slower than a Lancer. The back rider shoots; up close the front rider's spear joins in."),
	AIRSHIP(Side.HEARTH, "Ghast Airship", () -> EntityTypes.HAPPY_GHAST, null, 600, 20, 200, 0, 0, 0, 0.32, 16, BuildingType.GHAST_DOCK, Role.TRANSPORT, 3,
			"Air transport. Select it and press L to load up to 4 nearby units, fly anywhere, press U to unload."),
	IRON_GOLEM(Side.HEARTH, "Iron Golem", () -> EntityTypes.IRON_GOLEM, null, 500, 20, 220, 14, 2.8, 30, 0.26, 14, BuildingType.GOLEM_FORGE, Role.FIGHTER, 3,
			"The Hearth's tank: tough, and it hits hard. Hits Giants twice as hard."),

	// ---------------- Blight ----------------
	RIFT_SEED(Side.BLIGHT, "Rift Seed", () -> EntityTypes.ENDERMITE, null, 0, 0, 120, 0, 0, 0, 0.28, 8, null, Role.DEPLOYER, 0,
			"Tears open into The Heart. Select it and press Deploy (G)."),
	ZOMBIE(Side.BLIGHT, "Zombie", () -> EntityTypes.ZOMBIE, null, 45, 4, 32, 4, 2.2, 20, 0.26, 12, BuildingType.GRAVEYARD, Role.FIGHTER, 1,
			"Cheap swarm infantry. Weak in daylight off the creep."),
	SKELETON(Side.BLIGHT, "Skeleton", () -> EntityTypes.SKELETON, null, 70, 6, 24, 5.5f, 13, 30, 0.27, 14, BuildingType.GRAVEYARD, Role.FIGHTER, 1,
			"Archer. Weak in daylight off the creep."),
	SKELETON_HORSEMAN(Side.BLIGHT, "Skeleton Horseman", () -> EntityTypes.SKELETON_HORSE, null, 220, 12, 60, 5, 12, 26, 0.42, 16, BuildingType.GRAVEYARD, Role.FIGHTER, 2,
			"Fast raider. A skeleton archer on a skeleton horse that shoots while riding past: good for picking off Copper Golems and lone towers."),
	GIANT(Side.BLIGHT, "Giant", () -> EntityTypes.GIANT, null, 400, 18, 215, 13, 3.0, 28, 0.25, 12, BuildingType.GRAVEYARD, Role.FIGHTER, 3,
			"The horde's heavy: a towering zombie that tramples infantry and cavalry. Slow; spears and bolts hurt it like any undead, and Iron and Siege Golems hit it twice as hard. Research Raise Giants at a Graveyard first."),
	SPIDER(Side.BLIGHT, "Spider", () -> EntityTypes.SPIDER, null, 80, 6, 30, 4, 2.2, 18, 0.36, 14, BuildingType.BROOD_NEST, Role.FIGHTER, 1,
			"All-terrain raider. Climbs walls."),
	CREEPER(Side.BLIGHT, "Creeper", () -> EntityTypes.CREEPER, null, 125, 8, 40, 30, 2.6, 0, 0.27, 12, BuildingType.BROOD_NEST, Role.SAPPER, 1,
			"Sapper. Walks up to its target and explodes. Devastating against buildings, and on an attack-move that is what it goes for."),
	WITCH(Side.BLIGHT, "Witch", () -> EntityTypes.WITCH, null, 175, 10, 34, 3, 8, 40, 0.27, 12, BuildingType.COVEN, Role.HEALER, 1,
			"Support. Heals nearby Blight units and hexes enemies."),
	ENDERMAN(Side.BLIGHT, "Enderman", () -> EntityTypes.ENDERMAN, null, 250, 12, 60, 9, 2.6, 22, 0.32, 16, BuildingType.COVEN, Role.FIGHTER, 2,
			"Infiltrator. Teleports onto its target."),
	CAVE_SPIDER(Side.BLIGHT, "Cave Spider", () -> EntityTypes.CAVE_SPIDER, null, 0, 0, 12, 2, 2.0, 16, 0.38, 12, null, Role.FIGHTER, 0,
			"Hatched by Web Nests. Weak, but its bite poisons."),
	PHANTOM(Side.BLIGHT, "Phantom", () -> EntityTypes.PHANTOM, null, 175, 10, 26, 6, 3.0, 30, 0.55, 18, BuildingType.COVEN, Role.FIGHTER, 1,
			"Night flyer. Swoops on targets over walls and water. Can only be summoned at night, and burns away at dawn."),
	WARDEN(Side.BLIGHT, "Warden", () -> EntityTypes.WARDEN, null, 1500, 60, 650, 26, 3.0, 40, 0.30, 18, BuildingType.DEEP_SHRIEKER, Role.FIGHTER, 6,
			"Super-unit from the Deep Dark, one at a time. Its fists sweep through crowds, and every 7 seconds its sonic boom tears through units, walls and buildings in a line. Enemy ground doesn't slow it."),


	// ---------------- Nether (v0.16) ----------------
	EMBER_CORE(Side.NETHER, "Ember Core", () -> EntityTypes.MAGMA_CUBE, null, 0, 0, 120, 0, 0, 0, 0.26, 8, null, Role.DEPLOYER, 0,
			"Deploy it (G) to raise the Great Portal, the Gilded's construction yard."),
	EMBER_GLUTTON(Side.NETHER, "Ember Glutton", () -> EntityTypes.MAGMA_CUBE, null, 130, 12, 110, 0, 0, 0, 0.32, 8, BuildingType.GREAT_PORTAL, Role.HARVESTER, 1,
			"Harvester. A magma cube that swallows 5 Starshard crystals a trip, like a Copper Golem, and hops them home to the Great Portal or a Bastion Vault. Never turns zombified."),
	STRIDER(Side.NETHER, "Strider", () -> EntityTypes.STRIDER, null, 175, 12, 100, 0, 0, 0, 0.48, 22, BuildingType.HOGLIN_PEN, Role.TRANSPORT, 2,
			"Scout and transport: the fastest thing on foot, it sees far and opens talks with pillagers. Carries 3 infantry (L to load, U to unload; it sets them down by itself where it stops). Piglins riding it never turn zombified. Set some down in a village to take it. Water hurts it."),
	PIGLIN(Side.NETHER, "Piglin", () -> EntityTypes.PIGLIN, null, 65, 7, 28, 5f, 2.4, 20, 0.30, 12, BuildingType.BASTION, Role.FIGHTER, 1,
			"Cheap golden-sword infantry. Turns zombified (and fights for nobody) after a minute off netherrack."),
	PIGLIN_CROSSBOW(Side.NETHER, "Piglin Crossbow", () -> EntityTypes.PIGLIN, null, 80, 8, 30, 5.5f, 12, 30, 0.29, 14, BuildingType.BASTION, Role.FIGHTER, 1,
			"Crossbow infantry. Turns zombified after a minute off netherrack."),
	PIGLIN_BRUTE(Side.NETHER, "Piglin Brute", () -> EntityTypes.PIGLIN_BRUTE, null, 245, 12, 80, 10, 2.6, 24, 0.30, 14, BuildingType.BASTION, Role.FIGHTER, 2,
			"Heavy axe infantry. Turns zombified after a minute off netherrack."),
	HOGLIN(Side.NETHER, "Hoglin", () -> EntityTypes.HOGLIN, null, 175, 10, 58, 7.4f, 2.6, 22, 0.40, 14, BuildingType.HOGLIN_PEN, Role.FIGHTER, 2,
			"Fast beast whose tusks throw enemies back. Turns into a Zoglin (and fights for nobody) after a minute off netherrack."),
	MAGMA_CUBE(Side.NETHER, "Magma Cube", () -> EntityTypes.MAGMA_CUBE, null, 120, 8, 38, 5.5f, 2.4, 24, 0.30, 12, BuildingType.HOGLIN_PEN, Role.FIGHTER, 1,
			"Bouncing tank that splits into two small cubes when it dies. Never zombifies."),
	MAGMA_SPLIT(Side.NETHER, "Small Magma Cube", () -> EntityTypes.MAGMA_CUBE, null, 0, 0, 12, 3, 2.0, 18, 0.34, 10, null, Role.FIGHTER, 0,
			"Half of a Magma Cube."),
	WITHER_SKELETON(Side.NETHER, "Wither Skeleton", () -> EntityTypes.WITHER_SKELETON, null, 295, 14, 75, 13, 2.6, 24, 0.30, 14, BuildingType.FORTRESS, Role.FIGHTER, 2,
			"Elite swordsman: its hits wither. Never zombifies."),
	BLAZE(Side.NETHER, "Blaze", () -> EntityTypes.BLAZE, null, 220, 12, 36, 5.5f, 11, 26, 0.30, 16, BuildingType.FORTRESS, Role.FIGHTER, 1,
			"Hovering fire-thrower: flies over walls and sets what it hits alight. Hurt by water."),
	GHAST(Side.NETHER, "Ghast", () -> EntityTypes.GHAST, null, 640, 24, 100, 18.5f, 22, 80, 0.22, 24, BuildingType.GHAST_ROOST, Role.FIGHTER, 4,
			"Air artillery: fireballs that burst over a wide area and wreck buildings."),

	// ---------------- turned (neutral) ----------------
	ZOMBIFIED_PIGLIN(Side.NEUTRAL, "Zombified Piglin", () -> EntityTypes.ZOMBIFIED_PIGLIN, null, 0, 0, 36, 5, 2.4, 20, 0.28, 12, null, Role.FIGHTER, 1,
			"A piglin that stayed too long off netherrack: it fights anyone near it, for nobody."),
	ZOGLIN(Side.NEUTRAL, "Zoglin", () -> EntityTypes.ZOGLIN, null, 0, 0, 80, 8, 2.6, 22, 0.36, 12, null, Role.FIGHTER, 2,
			"A hoglin that stayed too long off netherrack: it fights anyone near it, for nobody."),

	// ---------------- Neutral: pillager outpost guards, hired as mercenaries ----------------
	PILLAGER(Side.NEUTRAL, "Pillager", () -> EntityTypes.PILLAGER, null, 100, 0, 32, 5, 12, 30, 0.30, 16, null, Role.FIGHTER, 1,
			"Crossbow raider from a pillager outpost. Hire them where you hold an outpost; they fight for you for 3 minutes."),
	VINDICATOR(Side.NEUTRAL, "Vindicator", () -> EntityTypes.VINDICATOR, null, 175, 0, 52, 10, 2.6, 22, 0.33, 14, null, Role.FIGHTER, 1,
			"Axe-wielding raider from a pillager outpost. Hits hard up close. Hired for 3 minutes."),
	RAVAGER(Side.NEUTRAL, "Ravager", () -> EntityTypes.RAVAGER, null, 700, 0, 260, 16, 3.2, 30, 0.29, 14, null, Role.FIGHTER, 4,
			"The raiders' war beast: huge, tough and hard-hitting. Hired for 3 minutes.");

	public enum Role { FIGHTER, HARVESTER, HEALER, REPAIRER, SAPPER, DEPLOYER, TRANSPORT }

	public final Side side;
	public final String displayName;
	private final Supplier<EntityType<? extends Mob>> entityType;
	public final ResourceKey<VillagerProfession> profession;
	public final int cost;
	public final int buildTicks;
	public final float maxHp;
	public final float damage;
	public final double range;
	public final int cooldown;
	public final double speed;
	public final double sight;
	public final BuildingType producer;
	public final Role role;
	public final int pop;
	public final String description;

	UnitType(Side side, String displayName, Supplier<EntityType<? extends Mob>> entityType, ResourceKey<VillagerProfession> profession,
			int cost, int buildSeconds, float maxHp, float damage, double range, int cooldown, double speed, double sight,
			BuildingType producer, Role role, int pop, String description) {
		this.side = side;
		this.displayName = displayName;
		this.entityType = entityType;
		this.profession = profession;
		this.cost = Tune.cost(cost, name(), side.name(), "units");
		this.buildTicks = Math.round(Tune.stat("time", buildSeconds * 20, name(), side.name(), "units"));
		this.maxHp = Tune.stat("hp", maxHp, name(), side.name(), "units");
		this.damage = Tune.stat("dmg", damage, name(), side.name(), "units");
		this.range = range;
		this.cooldown = cooldown;
		this.speed = speed;
		this.sight = sight;
		this.producer = producer;
		this.role = role;
		this.pop = pop;
		this.description = description;
	}

	public EntityType<? extends Mob> entityType() {
		return entityType.get();
	}

	public boolean isRanged() {
		return range > 3.5 && role == Role.FIGHTER;
	}

	public boolean canBeLoaded() {
		return !isFlyer() && role != Role.DEPLOYER && this != SIEGE_GOLEM && this != IRON_GOLEM && this != WARDEN && this != GIANT && this != LANCER
				&& this != RAVAGER && this != CAMEL_RIDER && this != SKELETON_HORSEMAN && role != Role.HARVESTER && role != Role.TRANSPORT
				&& this != HOGLIN && this != MAGMA_CUBE && this != MAGMA_SPLIT;
	}

	public boolean isGolem() {
		return this == COPPER_GOLEM || this == SNOW_GOLEM || this == IRON_GOLEM || this == SIEGE_GOLEM;
	}

	/** Flyers ignore terrain: they're moved directly instead of pathfinding. */
	public boolean isFlyer() {
		return this == PHANTOM || this == AIRSHIP || this == BLAZE || this == GHAST;
	}

	/** Size multiplier (vanilla scale attribute). */
	public double scale() {
		return switch (this) {
			case SIEGE_GOLEM -> 2.0;
			case GIANT -> Tune.f("giant.scale", 0.245f); // 12 blocks tall in vanilla: this makes it 2.9, and 0.9 wide. At 0.28 it was a hair over a block wide and over 3 tall, and snagged on everything
			case EMBER_CORE -> 3.2; // magma cubes come at their smallest size: the scale makes them
			case EMBER_GLUTTON -> 1.8;
			case MAGMA_CUBE -> 1.9; // under a block wide: bigger cubes wedge between trees
			case MAGMA_SPLIT -> 1.3;
			case GHAST -> 0.7;
			default -> 1.0;
		};
	}

	/** Splash radius for area attacks (0 = single target). */
	public double splash() {
		return this == SIEGE_GOLEM || this == GHAST ? 3.0 : 0;
	}

	/** Only trainable at night. */
	public boolean nightOnly() {
		return this == PHANTOM;
	}

	public boolean isVillager() {
		return profession != null;
	}

	public boolean isUndead() {
		return this == ZOMBIE || this == SKELETON || this == SKELETON_HORSEMAN || this == GIANT;
	}

	/** Pillager outpost units: guards there, mercenaries when hired. */
	public boolean isRaider() {
		return this == PILLAGER || this == VINDICATOR || this == RAVAGER;
	}

	/** Piglins and hoglins turn zombified after too long off netherrack. */
	public boolean zombifies() {
		return this == PIGLIN || this == PIGLIN_CROSSBOW || this == PIGLIN_BRUTE || this == HOGLIN;
	}

	/** Moved by hopping (slimes): steered each tick. */
	public boolean isSlime() {
		return this == MAGMA_CUBE || this == MAGMA_SPLIT || this == EMBER_CORE || this == EMBER_GLUTTON;
	}

	/** Cavalry and big beasts: what spears are for (Militia do more damage to them). */
	public boolean isCavalry() {
		return isMounted() || this == HOGLIN || this == ZOGLIN || this == RAVAGER;
	}

	/** Mounted units: the mob is the mount, the riders are cosmetic (see Match.mountRiders). */
	public boolean isMounted() {
		return this == LANCER || this == CAMEL_RIDER || this == SKELETON_HORSEMAN;
	}

	/** Units a transport takes aboard (airship 4, strider 3). */
	public int capacity() {
		return this == AIRSHIP ? 4 : this == STRIDER ? 3 : 0;
	}

	public boolean trainable() {
		return producer != null;
	}

	/** Max number alive at once (0 = unlimited). */
	public int limit() {
		return this == WARDEN ? 1 : 0;
	}

	public static UnitType byName(String name) {
		for (UnitType t : values()) {
			if (t.name().equalsIgnoreCase(name)) return t;
		}
		return null;
	}
}
