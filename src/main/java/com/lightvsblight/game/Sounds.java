package com.lightvsblight.game;

import com.lightvsblight.LightVsBlight;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * The game's own sound events. Each one is defined in assets/lightvsblight/sounds.json (built from vanilla sounds for
 * now) and has a subtitle, so they can be re-voiced later with real recordings without touching the code.
 */
public final class Sounds {
	/** Units climb aboard a Ghast Airship. */
	public static final SoundEvent AIRSHIP_BELL = register("airship.bell");
	/** Rigging and hull creak: boarding and unloading. */
	public static final SoundEvent AIRSHIP_CREAK = register("airship.creak");
	/** Sails catching the wind while the airship is under way. */
	public static final SoundEvent AIRSHIP_SAILS = register("airship.sails");
	/** The airship takes a hit. */
	public static final SoundEvent AIRSHIP_HURT = register("airship.hurt");
	/** The airship is brought down. */
	public static final SoundEvent AIRSHIP_DOWN = register("airship.down");

	private Sounds() {
	}

	private static SoundEvent register(String name) {
		Identifier id = LightVsBlight.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	/** Loads the class so the events register during mod init. */
	public static void init() {
	}
}
