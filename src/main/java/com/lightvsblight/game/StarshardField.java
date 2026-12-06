package com.lightvsblight.game;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A Starshard field: a Meteor Core that grows crystals around it in four stages (bud, small, large, full cluster).
 * Both factions only harvest full clusters; harvesting resets a crystal to a bud. (Placeholder art: vanilla amethyst.)
 */
public class StarshardField {
	public static final int RIPE = 3;
	public static final int VALUE = 25;
	/** Seconds a Tap needs to drink one ripe cluster sitting on creep. */
	public static final int DRAIN_SECONDS = 15;

	private static final Block[] STAGES = {Blocks.SMALL_AMETHYST_BUD, Blocks.MEDIUM_AMETHYST_BUD, Blocks.LARGE_AMETHYST_BUD, Blocks.AMETHYST_CLUSTER};

	public final int index;
	public final BlockPos core;
	public final List<BlockPos> crystals = new ArrayList<>();
	public int[] stage;
	public int[] drain;
	public Unit[] reservedBy;

	public StarshardField(int index, BlockPos core) {
		this.index = index;
		this.core = core;
	}

	/** Places the core and seeds crystals on the surrounding ground. */
	public void generate(Match match, RandomSource random) {
		ServerLevel level = match.level;
		level.setBlock(core, Blocks.CRYING_OBSIDIAN.defaultBlockState(), 3);
		level.setBlock(core.above(), Blocks.AMETHYST_BLOCK.defaultBlockState(), 3);
		for (BlockPos p : new BlockPos[]{core.north(), core.south(), core.east(), core.west()}) {
			level.setBlock(p, Blocks.CALCITE.defaultBlockState(), 3);
		}
		List<BlockPos> picked = new ArrayList<>();
		int attempts = 0;
		while (picked.size() < 18 && attempts++ < 400) {
			double ang = random.nextDouble() * Math.PI * 2;
			double r = 2.2 + random.nextDouble() * 4.3;
			int x = core.getX() + (int) Math.round(Math.cos(ang) * r);
			int z = core.getZ() + (int) Math.round(Math.sin(ang) * r);
			boolean dup = false;
			for (BlockPos q : picked) if (q.getX() == x && q.getZ() == z) dup = true;
			if (dup) continue;
			int gy = match.groundBlockY(x, z);
			BlockPos ground = new BlockPos(x, gy, z);
			BlockState gs = level.getBlockState(ground);
			if (gs.isAir() || !gs.getFluidState().isEmpty()) continue;
			BlockPos spot = ground.above();
			BlockState above = level.getBlockState(spot);
			if (!above.isAir() && !above.canBeReplaced()) continue;
			picked.add(spot);
		}
		crystals.addAll(picked);
		stage = new int[crystals.size()];
		drain = new int[crystals.size()];
		reservedBy = new Unit[crystals.size()];
		for (int i = 0; i < crystals.size(); i++) {
			stage[i] = random.nextInt(4); // start partly grown so the economy gets going
			setBlock(level, i);
		}
	}

	private void setBlock(ServerLevel level, int i) {
		level.setBlock(crystals.get(i), STAGES[stage[i]].defaultBlockState(), 3);
	}

	/** Called once per second. */
	public void tickGrowth(Match match, RandomSource random) {
		ServerLevel level = match.level;
		for (int i = 0; i < crystals.size(); i++) {
			if (reservedBy[i] != null && (!reservedBy[i].alive() || reservedBy[i].harvestTarget != this)) reservedBy[i] = null;
			// Make sure the crystal is still there (an explosion or another mod could remove it).
			if (!level.getBlockState(crystals.get(i)).is(STAGES[stage[i]])) setBlock(level, i);
			if (stage[i] < RIPE && random.nextFloat() < 0.11f) {
				stage[i]++;
				setBlock(level, i);
				if (stage[i] == RIPE) {
					Fx.burst(level, ParticleTypes.END_ROD, Vec3.atCenterOf(crystals.get(i)), 2, 0.2, 0.01);
				}
			}
		}
	}

	public int ripeCount() {
		int n = 0;
		for (int s : stage) if (s == RIPE) n++;
		return n;
	}

	public boolean isRipe(int i) {
		return stage[i] == RIPE;
	}

	/** Harvest a ripe crystal back down to a bud. Returns shard value gained (0 if it was not ripe). */
	public int harvest(Match match, int i) {
		if (stage[i] != RIPE) return 0;
		stage[i] = 0;
		drain[i] = 0;
		setBlock(match.level, i);
		Vec3 at = Vec3.atCenterOf(crystals.get(i));
		Fx.burst(match.level, ParticleTypes.END_ROD, at, 6, 0.3, 0.05);
		Fx.sound(match.level, at, SoundEvents.AMETHYST_CLUSTER_BREAK, 2.0f, 1.2f);
		return VALUE;
	}

	/** The Blight's Tap slowly drinks ripe clusters that sit on creep. Called once per second per Tap. Returns shards. */
	public int tickDrain(Match match, Building tap) {
		int gained = 0;
		for (int i = 0; i < crystals.size(); i++) {
			BlockPos c = crystals.get(i);
			if (stage[i] != RIPE || !match.territory.isCreep(c.getX(), c.getZ())) {
				drain[i] = 0;
				continue;
			}
			drain[i]++;
			if (drain[i] % 3 == 0) {
				Fx.line(match.level, ParticleTypes.SCULK_SOUL, Vec3.atCenterOf(c), tap.center().add(0, 2, 0), 1.5);
			}
			if (drain[i] >= DRAIN_SECONDS) {
				drain[i] = 0;
				stage[i] = 0;
				setBlock(match.level, i);
				Fx.burst(match.level, ParticleTypes.SCULK_SOUL, Vec3.atCenterOf(c), 6, 0.3, 0.03);
				gained += (int) (VALUE * 0.8f);
			}
		}
		return gained;
	}

	public double distanceTo(Vec3 p) {
		return Math.sqrt(Vec3.atCenterOf(core).distanceToSqr(p.x, core.getY() + 0.5, p.z));
	}

	public void clear(ServerLevel level) {
		for (BlockPos c : crystals) {
			if (!level.getBlockState(c).isAir()) level.setBlock(c, Blocks.AIR.defaultBlockState(), 3);
		}
	}
}
