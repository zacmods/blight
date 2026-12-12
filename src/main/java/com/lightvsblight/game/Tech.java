package com.lightvsblight.game;

/**
 * Tech levels (v0.15). Each faction climbs a ladder at its main building: the Hearth Wood, Stone, Iron, Redstone;
 * the Blight Surface, Caves, Deep Dark. A level unlocks buildings and units, toughens every unit the faction has
 * (no research needed: Zac wants levels, not a long research list) and restyles the base.
 * Shared by server and client (the client reads names, costs and gates for its buttons and tooltips).
 */
public final class Tech {
	private Tech() {}

	private static final String[] HEARTH = {"Wood", "Stone", "Iron", "Redstone"};
	private static final String[] BLIGHT = {"Surface", "Caves", "Deep Dark"};

	public static int max(Side s) {
		return s == Side.HEARTH ? 3 : s == Side.BLIGHT ? 2 : 0;
	}

	public static String name(Side s, int level) {
		String[] names = s == Side.HEARTH ? HEARTH : s == Side.BLIGHT ? BLIGHT : null;
		if (names == null || level < 0 || level >= names.length) return "";
		return names[level];
	}

	/** Starshard to reach {@code to} from the level below. */
	public static int cost(Side s, int to) {
		if (s == Side.HEARTH) return switch (to) { case 1 -> 600; case 2 -> 1200; case 3 -> 2000; default -> 0; };
		if (s == Side.BLIGHT) return switch (to) { case 1 -> 900; case 2 -> 2000; default -> 0; };
		return 0;
	}

	/** Seconds the upgrade takes (game seconds: the speed slider scales it). */
	public static int seconds(Side s, int to) {
		if (s == Side.HEARTH) return switch (to) { case 1 -> 45; case 2 -> 60; case 3 -> 90; default -> 0; };
		if (s == Side.BLIGHT) return switch (to) { case 1 -> 60; case 2 -> 90; default -> 0; };
		return 0;
	}

	/** Any one of these, completed, lets the faction start climbing to {@code to}. */
	public static BuildingType[] needs(Side s, int to) {
		if (s == Side.HEARTH) return switch (to) {
			case 1 -> new BuildingType[]{BuildingType.MILITIA_HALL};
			case 2 -> new BuildingType[]{BuildingType.GOLEM_FORGE};
			case 3 -> new BuildingType[]{BuildingType.GHAST_DOCK, BuildingType.STABLES};
			default -> new BuildingType[0];
		};
		if (s == Side.BLIGHT) return switch (to) {
			case 1 -> new BuildingType[]{BuildingType.BROOD_NEST};
			case 2 -> new BuildingType[]{BuildingType.COVEN};
			default -> new BuildingType[0];
		};
		return new BuildingType[0];
	}

	public static String needsText(Side s, int to) {
		BuildingType[] n = needs(s, to);
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < n.length; i++) sb.append(i == 0 ? "" : " or ").append(n[i].displayName);
		return sb.toString();
	}

	/** The level a building needs. */
	public static int level(BuildingType t) {
		return switch (t) {
			case STABLES, LANTERN_TOWER, GOLEM_FORGE -> 1;
			case GHAST_DOCK -> 2;
			case REDSTONE_ENGINE, BEACON_LANCE -> 3;
			case WEB_NEST, COVEN -> 1;
			case DEEP_SHRIEKER, ECLIPSE_ALTAR -> 2;
			default -> 0;
		};
	}

	/** The level a unit needs (on top of its producer). */
	public static int level(UnitType t) {
		return switch (t) {
			case CLERIC, LANCER, SNOW_GOLEM -> 1;
			case IRON_GOLEM, SIEGE_GOLEM, CAMEL_RIDER -> 2;
			case SKELETON_HORSEMAN -> 1;
			case WARDEN -> 2;
			default -> 0;
		};
	}

	/** Unit health multiplier at a level. The Blight has fewer, bigger steps; both end near +45%. */
	public static float hpMult(Side s, int level) {
		if (s == Side.HEARTH) return 1f + 0.15f * level;
		if (s == Side.BLIGHT) return 1f + 0.22f * level;
		return 1f;
	}

	/** Unit damage multiplier at a level; both end at +30%. */
	public static float damageMult(Side s, int level) {
		if (s == Side.HEARTH) return 1f + 0.10f * level;
		if (s == Side.BLIGHT) return 1f + 0.15f * level;
		return 1f;
	}

	/** Hearth walls follow the level: palisade, stone, iron-banded stone. Gates are a little tougher. */
	public static float wallHp(BuildingType t, int level) {
		float base = switch (Math.min(level, 2)) { case 0 -> 150f; case 1 -> 300f; default -> 450f; };
		if (level >= 3) base = 500f;
		return t == BuildingType.GATE ? base * 1.35f : base;
	}

	/** One line for the upgrade button's tooltip: what the next level brings. */
	public static String unlocks(Side s, int to) {
		if (s == Side.HEARTH) return switch (to) {
			case 1 -> "Unlocks the Stables, Lantern Tower and Golem Forge, Clerics, Mounted Lancers and Snow Golems. Walls become stone.";
			case 2 -> "Unlocks the Ghast Dock, Iron and Siege Golems and Camel Riders. Walls get iron bands; horses and wolves get armour.";
			case 3 -> "Unlocks the Redstone Engine and the Beacon Lance. Horses get diamond barding.";
			default -> "";
		};
		if (s == Side.BLIGHT) return switch (to) {
			case 1 -> "Unlocks the Web Nest and Coven, Skeleton Horsemen, and Storm Call (charge up to 3 creepers with lightning). Undead get chainmail.";
			case 2 -> "Unlocks the Deep Shrieker and the Eclipse Altar. Undead get iron mail.";
			default -> "";
		};
		return "";
	}

	/** The automatic unit bonus at a level, for tooltips. */
	public static String bonusText(Side s, int level) {
		return "All units +" + Math.round((hpMult(s, level) - 1) * 100) + "% health, +" + Math.round((damageMult(s, level) - 1) * 100) + "% damage.";
	}

	// ------------------------------------------------------------ Storm Call (Blight, Caves and up)

	/** Most creepers one Storm Call charges, and most charged creepers alive at once. */
	public static final int STORM_MAX = 3;
	public static final double STORM_RADIUS = 8;
	public static final int STORM_COOLDOWN_SECONDS = 240;
	public static final int STORM_LEVEL = 1;
}
