package com.lightvsblight.game;

/**
 * Every structure either faction can own. Stats here are the first tuning pass; tweak freely.
 */
public enum BuildingType {
	// ---------------- Hearth ----------------
	TOWN_HALL(Side.HEARTH, "Town Hall", 0, 0, 9, 9, 1500, 20, 15, 0, 0, 0, 0, false,
			"Construction yard. Lights the land around it and trains Copper Golems."),
	GENERATOR(Side.HEARTH, "Windmill", 300, 10, 5, 5, 500, 100, 0, 0, 0, 0, 0, true,
			"Generates 100 power for the copper grid."),
	PYLON(Side.HEARTH, "Copper Pylon", 50, 3, 1, 1, 150, 0, 0, 0, 0, 0, 0, true,
			"Extends the copper grid and your build area by 18 blocks. Cut it and everything past it goes dark."),
	WALL(Side.HEARTH, "Wall", 15, 0, 1, 1, 220, 0, 0, 0, 0, 0, 0, true,
			"Click two points to build a stone wall (15 per block). Enemies go round it if they can and break an opening if they can't; spiders climb it and creepers blow holes in it."),
	GATE(Side.HEARTH, "Gate", 40, 0, 1, 1, 300, 0, 0, 0, 0, 0, 0, true,
			"Click two points to build gate blocks (40 each) into a wall line. Open for your units; slams shut when the Blight comes within 9 blocks."),
	DEPOT(Side.HEARTH, "Depot", 600, 14, 7, 7, 800, -30, 0, 0, 0, 0, 0, true,
			"Copper Golems bring Starshard here. Comes with one free Copper Golem."),
	MILITIA_HALL(Side.HEARTH, "Militia Hall", 400, 12, 7, 7, 800, -20, 0, 0, 0, 0, 0, true,
			"Trains Militia, Crossbowmen, Clerics, Engineers and Wolves. Researches Night Watch."),
	STABLES(Side.HEARTH, "Stables", 500, 14, 7, 7, 700, -20, 0, 0, 0, 0, 0, true,
			"Trains Mounted Lancers."),
	LANTERN_TOWER(Side.HEARTH, "Lantern Tower", 350, 10, 3, 3, 500, -25, 12, 0, 6, 14, 40, true,
			"Projects light that blocks and burns back the creep. Shoots Blight units when powered."),
	GOLEM_FORGE(Side.HEARTH, "Golem Forge", 900, 18, 7, 7, 1100, -50, 0, 0, 0, 0, 0, true,
			"Builds Snow Golems and Iron Golems."),
	GHAST_DOCK(Side.HEARTH, "Ghast Dock", 700, 18, 7, 7, 800, -40, 0, 0, 0, 0, 0, true,
			"Raises Ghast Airships: air transports that carry four units over walls, water and cliffs."),
	REDSTONE_ENGINE(Side.HEARTH, "Redstone Engine", 800, 20, 5, 5, 900, 250, 0, 0, 0, 0, 0, true,
			"Second-tier power: 250 power from one building (a Windmill gives 100). Blows up when destroyed, hurting whatever stands next to it."),
	BEACON_LANCE(Side.HEARTH, "Beacon Lance", 2500, 30, 5, 5, 1200, -150, 0, 0, 0, 0, 0, true,
			"Superweapon. Calls an orbital beacon beam down on a target."),

	WELL(Side.HEARTH, "Well", 250, 10, 3, 3, 400, -10, 0, 0, 0, 0, 0, true,
			"Water against fire: holds back netherrack and puts out burning within 12 blocks, and hurts Gilded units there."),
	// ---------------- Blight ----------------
	HEART(Side.BLIGHT, "The Heart", 0, 0, 7, 7, 1500, 0, 0, 16, 8, 14, 20, false,
			"Construction yard. Spreads creep around it, brings in a little Starshard by itself and lashes out at enemies within 14 blocks."),
	HEART_NODE(Side.BLIGHT, "Heart Node", 150, 6, 3, 3, 300, 0, 0, 11, 0, 0, 0, true,
			"Spreads creep further. Must be placed on or next to creep."),
	TAP(Side.BLIGHT, "Tap", 500, 12, 3, 3, 600, 0, 0, 8, 0, 0, 0, true,
			"Roots into a Starshard field (place it within 12 blocks of a Meteor Core) and sends its roots round the core: it drinks the ripe crystals its creep reaches."),
	GRAVEYARD(Side.BLIGHT, "Graveyard", 350, 12, 7, 7, 700, 0, 0, 0, 0, 0, 0, true,
			"Raises Zombies, Skeletons, Horsemen and Giants. While your army is small, a free Zombie climbs out every 25 seconds."),
	BROOD_NEST(Side.BLIGHT, "Brood Nest", 450, 12, 5, 5, 700, 0, 0, 0, 0, 0, 0, true,
			"Hatches Spiders and Creepers."),
	WEB_NEST(Side.BLIGHT, "Web Nest", 350, 10, 3, 3, 450, 0, 0, 0, 0, 10, 0, true,
			"Defense. Webs slow enemies within 10 blocks, and it keeps up to three Cave Spiders hatched around it."),
	BONE_SPIRE(Side.BLIGHT, "Bone Spire", 300, 10, 3, 3, 500, 0, 0, 0, 6, 14, 40, true,
			"Defensive tower. Shoots enemies, hits harder with every level, and has two upgrades of its own."),
	COVEN(Side.BLIGHT, "Coven", 800, 18, 7, 7, 900, 0, 0, 0, 0, 0, 0, true,
			"Summons Witches and Endermen."),
	SHRIEKER(Side.BLIGHT, "Shrieker", 250, 10, 3, 3, 400, 0, 0, 0, 0, 0, 0, true,
			"Watchtower. Sees 44 blocks around it through the fog, and screams when Hearth units come within 24 blocks."),
	DEEP_SHRIEKER(Side.BLIGHT, "Deep Shrieker", 1200, 20, 5, 5, 900, 0, 0, 0, 0, 0, 0, true,
			"Calls up a Warden from the Deep Dark (one at a time)."),
	ECLIPSE_ALTAR(Side.BLIGHT, "Eclipse Altar", 2500, 30, 5, 5, 1200, 0, 0, 0, 0, 0, 0, true,
			"Superweapon. Forces night over the target: the deep tears at every building there for 30 seconds, and for two minutes the lights are out and enemies in the dark are slowed and drained."),

	// ---------------- Nether (v0.16) ----------------
	GREAT_PORTAL(Side.NETHER, "Great Portal", 0, 0, 7, 7, 1500, 0, 0, 16, 10, 15, 20, false,
			"Construction yard. Spreads netherrack and sends out Ember Gluttons; they can deliver Starshard here. Hurls fire at enemies within 15 blocks."),
	PORTAL_FRAME(Side.NETHER, "Portal Frame", 0, 0, 3, 3, 200, 0, 0, 0, 0, 0, 0, false,
			"What's left of a fallen portal. Select it to relight it (125 Starshard, 15 seconds), or the enemy can smash it for good."),
	PORTAL(Side.NETHER, "Portal", 250, 8, 3, 3, 350, 0, 0, 11, 0, 0, 0, true,
			"Spreads netherrack and joins the portal network: your units walking somewhere far step through whichever portal saves them the walk."),
	BASTION_VAULT(Side.NETHER, "Bastion Vault", 500, 14, 5, 5, 800, 0, 0, 0, 0, 0, 0, true,
			"Ember Gluttons deliver Starshard here. Comes with an Ember Glutton."),
	BASTION(Side.NETHER, "Bastion", 400, 12, 7, 7, 800, 0, 0, 0, 0, 0, 0, true,
			"Trains Piglins, Piglin Crossbows and (Fortress level) Piglin Brutes."),
	HOGLIN_PEN(Side.NETHER, "Hoglin Pen", 450, 12, 7, 7, 700, 0, 0, 0, 0, 0, 0, true,
			"Raises Hoglins, Magma Cubes and Striders."),
	BRAZIER(Side.NETHER, "Blaze Brazier", 300, 10, 3, 3, 500, 0, 8, 0, 6, 13, 40, true,
			"Defense: hurls fire at enemies. Its flames burn back creep around it."),
	FORTRESS(Side.NETHER, "Nether Fortress", 800, 18, 7, 7, 1000, 0, 0, 0, 0, 0, 0, true,
			"Trains Blazes and Wither Skeletons."),
	GHAST_ROOST(Side.NETHER, "Ghast Roost", 1000, 20, 7, 7, 900, 0, 0, 0, 0, 0, 0, true,
			"Raises Ghasts."),
	WITHER_ALTAR(Side.NETHER, "Wither Altar", 2500, 30, 5, 5, 1200, 0, 0, 0, 0, 0, 0, true,
			"Superweapon. Calls the Wither down on a target: it bombards the area with withering skulls for 20 seconds.");

	public final Side side;
	public final String displayName;
	public final int cost;
	public final int buildTicks;
	public final int sizeX;
	public final int sizeZ;
	public final int maxHp;
	/** Positive = produces power, negative = consumes power (Hearth only). */
	public final int power;
	public final int lightRadius;
	public final int creepRadius;
	public final float attackDamage;
	public final float attackRange;
	public final int attackCooldown;
	/** Whether it appears in the sidebar (Town Hall and Heart come from deploying). */
	public final boolean buildable;
	public final String description;

	BuildingType(Side side, String displayName, int cost, int buildSeconds, int sizeX, int sizeZ, int maxHp, int power,
			int lightRadius, int creepRadius, float attackDamage, float attackRange, int attackCooldown, boolean buildable, String description) {
		this.side = side;
		this.displayName = displayName;
		this.cost = Tune.cost(cost, name(), side.name() + ".bld", "bld");
		this.buildTicks = buildSeconds * 20;
		this.sizeX = sizeX;
		this.sizeZ = sizeZ;
		this.maxHp = Math.round(Tune.stat("hp", maxHp, name(), side.name() + ".bld", "bld"));
		this.power = power;
		this.lightRadius = lightRadius;
		this.creepRadius = creepRadius;
		this.attackDamage = Tune.stat("dmg", attackDamage, name(), side.name() + ".bld", "tower");
		this.attackRange = attackRange;
		this.attackCooldown = attackCooldown;
		this.buildable = buildable;
		this.description = description;
	}

	/** Buildings that must exist (completed) before this one can be started. */
	public BuildingType[] prereqs() {
		return switch (this) {
			case GENERATOR, PYLON, WALL -> new BuildingType[]{TOWN_HALL};
			case REDSTONE_ENGINE -> new BuildingType[]{TOWN_HALL, GENERATOR};
			case GATE -> new BuildingType[]{TOWN_HALL};
			case STABLES -> new BuildingType[]{MILITIA_HALL};
			case GHAST_DOCK -> new BuildingType[]{GOLEM_FORGE};
			case WEB_NEST -> new BuildingType[]{BROOD_NEST};
			case DEPOT, MILITIA_HALL -> new BuildingType[]{TOWN_HALL, GENERATOR};
			case LANTERN_TOWER -> new BuildingType[]{MILITIA_HALL};
			case GOLEM_FORGE -> new BuildingType[]{DEPOT, MILITIA_HALL};
			case BEACON_LANCE -> new BuildingType[]{GOLEM_FORGE};
			case HEART_NODE, TAP, GRAVEYARD -> new BuildingType[]{HEART};
			case BROOD_NEST, BONE_SPIRE, SHRIEKER -> new BuildingType[]{GRAVEYARD};
			case COVEN -> new BuildingType[]{BROOD_NEST, TAP};
			case DEEP_SHRIEKER, ECLIPSE_ALTAR -> new BuildingType[]{COVEN};
			case WELL -> new BuildingType[]{TOWN_HALL};
			case PORTAL, BASTION_VAULT, BASTION, HOGLIN_PEN -> new BuildingType[]{GREAT_PORTAL};
			case BRAZIER -> new BuildingType[]{BASTION};
			case FORTRESS -> new BuildingType[]{BASTION, HOGLIN_PEN};
			case GHAST_ROOST, WITHER_ALTAR -> new BuildingType[]{FORTRESS};
			default -> new BuildingType[0];
		};
	}

	public boolean isConstructionYard() {
		return this == TOWN_HALL || this == HEART || this == GREAT_PORTAL;
	}

	public boolean isProducer() {
		for (UnitType u : UnitType.values()) {
			if (u.producer == this) return true;
		}
		return false;
	}

	/** Wall-like: built with the line tool, one block at a time. */
	public boolean isWall() {
		return this == WALL || this == GATE;
	}

	public boolean isSuperweapon() {
		return this == BEACON_LANCE || this == ECLIPSE_ALTAR || this == WITHER_ALTAR;
	}


	/** Hearth Wells: radius of water that holds back netherrack. */
	public int wetRadius() {
		return this == WELL ? 12 : 0;
	}

	/** Where Ember Gluttons (and Copper Golems) may unload. */
	public boolean isDepot() {
		return this == DEPOT || this == BASTION_VAULT || this == GREAT_PORTAL;
	}

	public static BuildingType byName(String name) {
		for (BuildingType t : values()) {
			if (t.name().equalsIgnoreCase(name)) return t;
		}
		return null;
	}
}
