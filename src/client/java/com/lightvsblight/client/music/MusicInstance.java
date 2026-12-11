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
	private float target;
	private float step = 1f;
	private boolean stopWhenSilent;

	MusicInstance(String name, SoundEvent event, float startVolume, int startTick) {
		super(event, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
		this.name = name;
		this.startTick = startTick;
		this.volume = startVolume;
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
		step = ticks <= 0 ? 1f : Math.max(1e-4f, Math.abs(target - volume) / ticks);
	}

	void fadeOutAndStop(int ticks) {
		fadeTo(0f, ticks);
		stopWhenSilent = true;
	}

	boolean fadingOut() {
		return stopWhenSilent;
	}

	@Override
	public void tick() {
		if (volume < target) volume = Math.min(target, volume + step);
		else if (volume > target) volume = Math.max(target, volume - step);
		if (stopWhenSilent && volume <= 0.001f) stop();
	}

	/** Music starts at volume 0 when it fades in, and must still start when the Music slider is at 0. */
	@Override
	public boolean canStartSilent() {
		return true;
	}
}
