package com.lightvsblight.game;

import java.util.HashMap;
import java.util.Map;

/**
 * Balance experiments (CI): {@code -Dlvb.tune=taps.in=0.8,ZOMBIE.hp=1.1,tower.dmg=2}. Every value is looked up by a key
 * and defaults to the shipped number, so an ordinary game (no property) plays exactly as written in the code. Stat keys
 * are multipliers. See tools/lab/README.md for the keys and how to run a batch.
 */
public final class Tune {
	private Tune() {}

	public static final String TEXT = System.getProperty("lvb.tune", "").trim();
	private static final Map<String, Float> VALUES = parse(TEXT);
	public static final boolean ON = !VALUES.isEmpty();

	private static Map<String, Float> parse(String text) {
		Map<String, Float> out = new HashMap<>();
		for (String part : text.split(",")) {
			int eq = part.indexOf('=');
			if (eq <= 0) continue;
			out.put(part.substring(0, eq).trim(), Float.parseFloat(part.substring(eq + 1).trim()));
		}
		return out;
	}

	/** The value for a key, or the shipped one. */
	public static float f(String key, float shipped) {
		return ON ? VALUES.getOrDefault(key, shipped) : shipped;
	}

	/** The product of the multipliers set for these keys (1 when none are). */
	public static float mult(String... keys) {
		if (!ON) return 1f;
		float m = 1f;
		for (String k : keys) m *= VALUES.getOrDefault(k, 1f);
		return m;
	}

	/** A unit or building stat: the shipped number times NAME.stat, SIDE.stat and all.stat. */
	static float stat(String stat, float shipped, String name, String side, String all) {
		return ON ? shipped * mult(name + "." + stat, side + "." + stat, all + "." + stat) : shipped;
	}

	static int cost(int shipped, String name, String side, String all) {
		// prices stay multiples of 5
		return ON ? Math.round(stat("cost", shipped, name, side, all) / 5f) * 5 : shipped;
	}
}
