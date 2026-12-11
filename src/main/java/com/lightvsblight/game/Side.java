package com.lightvsblight.game;

public enum Side {
	HEARTH("Hearth", 0xFFF2C14E),
	BLIGHT("Blight", 0xFFA45CE0),
	/** Outpost guards and wild wolves: not a player side, never in a match's two factions. */
	NEUTRAL("Neutral", 0xFFC8B89A);

	/** The two sides a match is played between. */
	public static final Side[] PLAYERS = {HEARTH, BLIGHT};

	public final String displayName;
	/** ARGB colour used for UI accents. */
	public final int color;

	Side(String displayName, int color) {
		this.displayName = displayName;
		this.color = color;
	}

	public Side opposite() {
		return switch (this) {
			case HEARTH -> BLIGHT;
			case BLIGHT -> HEARTH;
			case NEUTRAL -> NEUTRAL;
		};
	}

	/** A player side (Hearth or Blight) by name; null for anything else. */
	public static Side byName(String name) {
		for (Side s : PLAYERS) {
			if (s.name().equalsIgnoreCase(name)) return s;
		}
		return null;
	}
}
