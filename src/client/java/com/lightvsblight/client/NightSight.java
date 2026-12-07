package com.lightvsblight.client;

import net.minecraft.client.Minecraft;

/**
 * A commander needs to see the field at night. While the commander view is open, brightness is turned up to the
 * top of the vanilla slider ("Bright"); the player's own setting comes back when they leave the view.
 */
public final class NightSight {
	private NightSight() {}

	private static Double saved;

	public static void apply(Minecraft mc) {
		if (saved != null) return;
		double current = mc.options.gamma().get();
		if (current >= 1.0) return;
		saved = current;
		mc.options.gamma().set(1.0);
	}

	public static void restore(Minecraft mc) {
		if (saved == null) return;
		mc.options.gamma().set(saved);
		saved = null;
	}
}
