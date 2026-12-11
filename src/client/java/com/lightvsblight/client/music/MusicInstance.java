package com.lightvsblight.client.music;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * One streamed piece of the soundtrack on the Music channel (so Minecraft's Music slider applies). Its volume can be
 * faded up or down over a number of ticks; a fade to silence can stop it.
 */
final class MusicInstance extends AbstractTickableSoundInstance {
	final String name;
	final int startTick;
	/** The faded level (0..1); the volume the engine sees is level x duck. */
	private float level;
	private float target;
	private float step = 1f;
	private boolean stopWhenSilent;
	/** Dips the music a little while a cue plays on top of it. */
	private float duck = 1f;
	private float duckTarget = 1f;

	MusicInstance(String name, SoundEvent event, float startVolume, int startTick) {
		super(event, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
		this.name = name;
		this.startTick = startTick;
		this.volume = startVolume;
		this.level = startVolume;
		this.target = startVolume;
		this.pitch = 1f;
		this.looping = false;
		this.delay = 0;
		this.attenuation = SoundInstance.Attenuation.NONE;
		this.relative = true;
		this.x = 0;
		this.y = 0;
		this.z = 0;
	}

	void fadeTo(float to, int ticks) {
		if (stopWhenSilent) return;
		target = Math.max(0f, Math.min(1f, to));
		step = ticks <= 0 ? 1f : Math.max(1e-4f, Math.abs(target - level) / ticks);
	}

	void fadeOutAndStop(int ticks) {
		fadeTo(0f, ticks);
		stopWhenSilent = true;
	}

	boolean fadingOut() {
		return stopWhenSilent;
	}

	void duck(boolean on) {
		duckTarget = on ? 0.55f : 1f;
	}

	@Override
	public void tick() {
		if (level < target) level = Math.min(target, level + step);
		else if (level > target) level = Math.max(target, level - step);
		if (duck < duckTarget) duck = Math.min(duckTarget, duck + 0.03f);
		else if (duck > duckTarget) duck = Math.max(duckTarget, duck - 0.05f);
		volume = level * duck;
		if (stopWhenSilent && level <= 0.001f) stop();
	}

	/** Music starts at volume 0 when it fades in, and must still start when the Music slider is at 0. */
	@Override
	public boolean canStartSilent() {
		return true;
	}
}
