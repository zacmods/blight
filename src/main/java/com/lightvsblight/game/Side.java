package com.lightvsblight.game;

public enum Side {
	HEARTH("Hearth", 0xFFF2C14E),
	BLIGHT("Blight", 0xFFA45CE0),
	/** The Gilded (named by Zac, v0.24): piglins and fire. The code still says NETHER, its working name. */
	NETHER("Gilded", 0xFFE8603A),
	/** Outpost guards, wild wolves and zombified piglins: not a player side, never one of a match's two factions. */
	NEUTRAL("Neutral", 0xFFC8B89A);

	/** The sides a match can be played between (any two of them). */
	public static final Side[] PLAYERS = {HEARTH, BLIGHT, NETHER};

	public final String displayName;
	/** ARGB colour used for UI accents. */
	public final int color;

	Side(String displayName, int color) {
		this.displayName = displayName;
		this.color = color;
	}

	/** The usual opponent when none was chosen. */
	public Side defaultEnemy() {
		return this == HEARTH ? BLIGHT : HEARTH;
	}

	/** "The Hearth", "The Blight", "The Gilded". */
	public String the() {
		return "The " + displayName;
	}

	/** A player side by name; null for anything else. */
	public static Side byName(String name) {
		for (Side s : PLAYERS) {
			if (s.name().equalsIgnoreCase(name) || s.displayName.equalsIgnoreCase(name)) return s;
		}
		return null;
	}
}
