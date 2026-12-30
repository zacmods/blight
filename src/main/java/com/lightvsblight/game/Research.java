package com.lightvsblight.game;

import java.util.ArrayList;
import java.util.List;

/**
 * Research (back on in v0.17): one-off upgrades bought at a building, each needing a tech level. They stack on top of
 * the levels' own unit bonuses. Each building researches one thing at a time.
 */
public enum Research {
	// ---------------- Hearth ----------------
	NIGHT_WATCH(Side.HEARTH, "Night Watch", BuildingType.MILITIA_HALL, 0, 300, 30, "Villager units train at full speed at night."),
	COPPER_CARTS(Side.HEARTH, "Copper Carts", BuildingType.DEPOT, (int) Tune.f("carts.level", 2f), (int) Tune.f("carts.cost", 1000f), 45, "Copper Golems carry 6 crystals a trip instead of 5."),
	MASONRY(Side.HEARTH, "Masonry", BuildingType.TOWN_HALL, 1, 500, 40, "Buildings get 30% more health; Engineers repair twice as fast."),
	SHIELD_WALL(Side.HEARTH, "Shield Wall", BuildingType.MILITIA_HALL, 1, 400, 30, "Militia take 30% less damage from arrows, bolts and fire."),
	BRIGHT_LANTERNS(Side.HEARTH, "Bright Lanterns", BuildingType.LANTERN_TOWER, 1, 400, 30, "Lantern Towers light and hold back creep 4 blocks further."),
	IRON_ARMOUR(Side.HEARTH, "Iron Armour", BuildingType.MILITIA_HALL, 2, 800, 45, "Militia, Crossbowmen, Clerics and Engineers get 25% more health."),
	PIERCING_BOLTS(Side.HEARTH, "Piercing Bolts", BuildingType.MILITIA_HALL, 2, 600, 40, "Crossbowmen and Camel Riders shoot 3 blocks further."),
	HOLY_WATER(Side.HEARTH, "Holy Water", BuildingType.MILITIA_HALL, 2, 600, 40,
			"Clerics throw splash water: it puts out burning allies and hurts Gilded units and the undead near the one they heal."),
	BARDING(Side.HEARTH, "Barding", BuildingType.STABLES, 2, 600, 40, "Lancers and Camel Riders get 30% more health."),
	LANTERN_OIL(Side.HEARTH, "Lantern Oil", BuildingType.LANTERN_TOWER, 1, 400, 30, "Lantern Towers hit 50% harder."),
	TEMPERED_PLATES(Side.HEARTH, "Tempered Plates", BuildingType.GOLEM_FORGE, 2, 800, 45, "Iron, Siege and Snow Golems get 20% more health."),
	REPEATERS(Side.HEARTH, "Repeaters", BuildingType.TOWN_HALL, 3, 1000, 60, "The Beacon Lance charges 25% faster."),
	OBSERVERS(Side.HEARTH, "Observers", BuildingType.TOWN_HALL, 3, 800, 45, "Copper Pylons see twice as far through the fog (24 blocks)."),

	// ---------------- Blight ----------------
	IRON_HELMS(Side.BLIGHT, "Iron Helms", BuildingType.GRAVEYARD, 0, 300, 30, "Undead fight at full strength in daylight."),
	GRAVE_TIDE(Side.BLIGHT, "Grave Tide", BuildingType.GRAVEYARD, 0, 350, 25, "Graveyards raise everything 40% faster, and the free zombies come twice as often."),
	BARBED_SPIRES(Side.BLIGHT, "Barbed Spires", BuildingType.BONE_SPIRE, 0, 300, 25, "Bone Spires hit 60% harder."),
	BLOODRUSH(Side.BLIGHT, "Bloodrush", BuildingType.BROOD_NEST, 0, 300, 25, "Spiders bite 40% harder, and Brood Nests hatch 40% faster."),
	DEEP_ROOTS(Side.BLIGHT, "Deep Roots", BuildingType.TAP, 0, (int) Tune.f("deep.cost", 400f), 30,
			"All your Taps earn " + Math.round((StarshardField.DEEP_ROOTS - 1) * 100) + "% more from ripe crystals (not while they're greedy)."),
	GREEDY_ROOTS(Side.BLIGHT, "Greedy Roots", BuildingType.TAP, 0, 400, 30,
			"Gives every Tap its own switch, off until you turn it on. A greedy Tap drinks crystals before they ripen: it earns less, but the enemy finds nothing to harvest. Strip a field bare and it goes dormant for 2 minutes and the creep over it withers."),
	CREEPING_ROT(Side.BLIGHT, "Creeping Rot", BuildingType.HEART, 0, 400, 30, "Creep spreads 30% faster, and 2 blocks further from Heart Nodes."),
	VENOM(Side.BLIGHT, "Venom", BuildingType.BROOD_NEST, 1, 500, 30, "Spider bites poison."),
	BONE_BOWS(Side.BLIGHT, "Bone Bows", BuildingType.GRAVEYARD, 1, 500, 30, "Skeletons and Skeleton Horsemen shoot 3 blocks further."),
	TWIN_SPINES(Side.BLIGHT, "Twin Spines", BuildingType.BONE_SPIRE, 1, 500, 30, "Bone Spires shoot two enemies at once, and 3 blocks further."),
	RAISE_GIANTS(Side.BLIGHT, "Raise Giants", BuildingType.GRAVEYARD, 1, 400, 45, "Graveyards can raise Giants."),
	ROTTEN_HIDE(Side.BLIGHT, "Rotten Hide", BuildingType.GRAVEYARD, 1, 500, 35, "Zombies, Skeletons, Skeleton Horsemen and Giants get 25% more health."),
	VOLATILE_HEARTS(Side.BLIGHT, "Volatile Hearts", BuildingType.BROOD_NEST, 1, 450, 30, "Creepers blow up 50% stronger."),
	BONE_CARAPACE(Side.BLIGHT, "Bone Carapace", BuildingType.HEART, 1, 500, 40, "Buildings get 30% more health."),
	HUNGERING_DARK(Side.BLIGHT, "Hungering Dark", BuildingType.HEART, 1, 500, 35, "Your units heal twice as fast on creep."),
	GRAVE_LORDS(Side.BLIGHT, "Grave Lords", BuildingType.GRAVEYARD, 2, 800, 45, "Giants get 20% more health, and their blows sweep through whoever stands beside the target."),
	ECHOLOCATION(Side.BLIGHT, "Echolocation", BuildingType.DEEP_SHRIEKER, 2, 800, 45, "Shriekers and the Deep Shrieker see 16 blocks further."),
	LONG_NIGHT(Side.BLIGHT, "Long Night", BuildingType.ECLIPSE_ALTAR, 2, 1000, 60, "The Eclipse tears at the ground for 40 seconds (was 30), and its dark holds for 3 minutes (was 2)."),
	SCULK_CATALYST(Side.BLIGHT, "Sculk Catalyst", BuildingType.HEART, 2, 1000, 60, "Enemy units that die on creep feed it: 10 Starshard each."),

	// ---------------- Nether ----------------
	GILDED_BLADES(Side.NETHER, "Gilded Blades", BuildingType.BASTION, 0, 400, 30, "Piglins and Piglin Brutes hit 20% harder."),
	WAR_DRUMS(Side.NETHER, "War Drums", BuildingType.BASTION, 0, 350, 25, "Bastions and Hoglin Pens train 30% faster."),
	RACKWALKERS(Side.NETHER, "Rackwalkers", BuildingType.GREAT_PORTAL, 0, 400, 30, "Piglins and hoglins last 90 seconds off netherrack before turning (was 60)."),
	PORTAL_ANCHORS(Side.NETHER, "Portal Anchors", BuildingType.GREAT_PORTAL, 0, 450, 35,
			"Portals get 50% more health, and a fallen portal's frame relights for free in 5 seconds."),
	BLAZE_RODS(Side.NETHER, "Blaze Rods", BuildingType.FORTRESS, 1, 500, 30, "Blaze Braziers reach 4 blocks further and burn hotter."),
	FIRE_ASPECT(Side.NETHER, "Fire Aspect", BuildingType.BASTION, 1, 500, 30, "Piglin and Brute blades set what they hit alight."),
	HOGLIN_HIDES(Side.NETHER, "Hoglin Hides", BuildingType.HOGLIN_PEN, 1, 500, 30, "Hoglins, Magma Cubes and Striders get 25% more health."),
	BLACKSTONE(Side.NETHER, "Blackstone", BuildingType.GREAT_PORTAL, 1, 500, 40, "Buildings get 30% more health."),
	SOUL_FIRE(Side.NETHER, "Soul Fire", BuildingType.FORTRESS, 2, 800, 45, "Blazes and Wither Skeletons hit 20% harder."),
	GHAST_TEARS(Side.NETHER, "Ghast Tears", BuildingType.GHAST_ROOST, 2, 800, 45, "Ghast fireballs burst 50% wider."),
	WITHER_ROSES(Side.NETHER, "Wither Roses", BuildingType.WITHER_ALTAR, 2, 1000, 60, "The Wither stays 30 seconds (was 20) and its withering bites deeper.");

	public final Side side;
	public final String displayName;
	public final BuildingType building;
	/** Tech level needed. */
	public final int level;
	public final int cost;
	public final int ticks;
	public final String description;

	Research(Side side, String displayName, BuildingType building, int level, int cost, int seconds, String description) {
		this.side = side;
		this.displayName = displayName;
		this.building = building;
		this.level = level;
		this.cost = cost;
		this.ticks = seconds * 20;
		this.description = description;
	}

	/** Everything researched at a building type, in order. */
	public static List<Research> at(BuildingType b) {
		List<Research> out = new ArrayList<>();
		for (Research r : values()) if (r.building == b) out.add(r);
		return out;
	}

	/** Lab knob: 0 = Giants come with the Caves level (v0.35). */
	private static final boolean GIANT_STEP = Tune.f("giant.step", 1f) > 0;

	/** The research a unit waits for on top of its level and building, or null. */
	public static Research needed(UnitType t) {
		return t == UnitType.GIANT && GIANT_STEP ? RAISE_GIANTS : null;
	}

	public static Research byName(String name) {
		for (Research r : values()) {
			if (r.name().equalsIgnoreCase(name)) return r;
		}
		return null;
	}
}
