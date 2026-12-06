package com.lightvsblight.game;

public enum Research {
	NIGHT_WATCH(Side.HEARTH, "Night Watch", 300, 30, "Villager units no longer train slower at night."),
	IRON_HELMS(Side.BLIGHT, "Iron Helms", 300, 30, "Undead fight at full strength in daylight.");

	public final Side side;
	public final String displayName;
	public final int cost;
	public final int ticks;
	public final String description;

	Research(Side side, String displayName, int cost, int seconds, String description) {
		this.side = side;
		this.displayName = displayName;
		this.cost = cost;
		this.ticks = seconds * 20;
		this.description = description;
	}

	public static Research byName(String name) {
		for (Research r : values()) {
			if (r.name().equalsIgnoreCase(name)) return r;
		}
		return null;
	}
}
