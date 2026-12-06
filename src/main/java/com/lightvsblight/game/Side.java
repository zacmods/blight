package com.lightvsblight.game;

public enum Side {
	HEARTH("Hearth", 0xFFF2C14E),
	BLIGHT("Blight", 0xFFA45CE0);

	public final String displayName;
	/** ARGB colour used for UI accents. */
	public final int color;

	Side(String displayName, int color) {
		this.displayName = displayName;
		this.color = color;
	}

	public Side opposite() {
		return this == HEARTH ? BLIGHT : HEARTH;
	}

	public static Side byName(String name) {
		for (Side s : values()) {
			if (s.name().equalsIgnoreCase(name)) return s;
		}
		return null;
	}
}
