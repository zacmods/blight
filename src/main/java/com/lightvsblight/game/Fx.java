package com.lightvsblight.game;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Particles and sounds. Everything uses the long-range flags so the commander sees it from the sky. */
public final class Fx {
	private Fx() {}

	public static void burst(ServerLevel level, ParticleOptions particle, double x, double y, double z, int count, double spread, double speed) {
		level.sendParticles(particle, true, true, x, y, z, count, spread, spread, spread, speed);
	}

	public static void burst(ServerLevel level, ParticleOptions particle, Vec3 p, int count, double spread, double speed) {
		burst(level, particle, p.x, p.y, p.z, count, spread, speed);
	}

	/** A dotted line of particles, used for arrows, bolts and beams. */
	public static void line(ServerLevel level, ParticleOptions particle, Vec3 from, Vec3 to, double step) {
		Vec3 d = to.subtract(from);
		double len = d.length();
		if (len < 0.01) return;
		int n = Math.min(64, (int) Math.ceil(len / step));
		for (int i = 0; i <= n; i++) {
			Vec3 p = from.add(d.scale(i / (double) n));
			level.sendParticles(particle, true, true, p.x, p.y, p.z, 1, 0, 0, 0, 0);
		}
	}

	public static void column(ServerLevel level, ParticleOptions particle, double x, double y, double z, int height, int perBlock) {
		for (int i = 0; i < height; i++) {
			level.sendParticles(particle, true, true, x, y + i, z, perBlock, 0.25, 0.4, 0.25, 0.01);
		}
	}

	public static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
		level.playSound(null, BlockPos.containing(at), sound, SoundSource.HOSTILE, volume, pitch);
	}

	/** Plays the mob's arm-swing animation. */
	public static void swing(Mob mob) {
		try {
			mob.swing(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK).get(DataComponents.ATTACK_ANIMATION));
		} catch (Throwable ignored) {
			// purely cosmetic
		}
	}
}
