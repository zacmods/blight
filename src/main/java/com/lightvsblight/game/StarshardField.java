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
 * Both factions only harvest full clusters; harvesting resets a crystal to a bud.
 */
public class StarshardField {
	public static final int RIPE = 3;
	public static final int VALUE = (int) Tune.f("crystal", 19f); // 25 until v0.35: everybody drowned in Starshard
	/** Seconds a Tap needs to drink one ripe cluster sitting on creep. */
	public static final int DRAIN_SECONDS = 8;
	/** What the Deep Roots upgrade multiplies a Tap's pay by (v0.39). */
	public static final float DEEP_ROOTS = Tune.f("deep.roots", 1.4f);
	/** Seconds a greedy Tap needs per crystal, whatever its stage. */
	public static final int GREEDY_DRAIN_SECONDS = 4;
	public static final int DORMANT_TICKS = 20 * 120;
	/** Creep can't survive this close to a dormant core. */
	public static final double DORMANT_RADIUS = 9.5;

	private static final Block[] STAGES = {StarshardBlocks.SMALL, StarshardBlocks.MEDIUM, StarshardBlocks.LARGE, StarshardBlocks.CLUSTER};

	public final int index;
	public final BlockPos core;
	public final List<BlockPos> crystals = new ArrayList<>();
	public int[] stage;
	public int[] drain;
	public Unit[] reservedBy;
	/** Match tick until which the field is dormant (stripped bare by Greedy Roots): no growth, no creep. */
	public int dormantUntil = -1;

	public boolean isDormant(int tick) {
		return tick < dormantUntil;
	}

	/** How many crystals the field tries to grow, and the chance per second that each grows a stage. */
	public final int size;
	public final float growth;
	/** What each side has taken out of this field, in Starshard (test games' log). */
	public final java.util.EnumMap<Side, Double> taken = new java.util.EnumMap<>(Side.class);

	public void book(Side side, double amount) {
		if (amount > 0) taken.merge(side, amount, Double::sum);
	}

	/** The Motherlode: the big, fast-growing field in the middle of the map (gone since v0.40, lab knob middle.size). */
	public final boolean rich;

	public StarshardField(int index, BlockPos core) {
		this(index, core, 18, 0.11f, false);
	}

	public StarshardField(int index, BlockPos core, int size, float growth, boolean rich) {
		this.index = index;
		this.core = core;
		this.size = size;
		this.growth = growth;
		this.rich = rich;
	}

	/** Places the core and seeds crystals on the surrounding ground. */
	public void generate(Match match, RandomSource random) {
		ServerLevel level = match.level;
		level.setBlock(core, StarshardBlocks.METEOR_CORE.defaultBlockState(), 3);
		level.setBlock(core.above(), StarshardBlocks.BLOCK.defaultBlockState(), 3);
		if (rich) level.setBlock(core.above(2), StarshardBlocks.BLOCK.defaultBlockState(), 3);
		for (BlockPos p : new BlockPos[]{core.north(), core.south(), core.east(), core.west()}) {
			level.setBlock(p, Blocks.BLACKSTONE.defaultBlockState(), 3);
		}
		List<BlockPos> picked = new ArrayList<>();
		int attempts = 0;
		double reach = size > 20 ? 5.5 : 4.3;
		while (picked.size() < size && attempts++ < 600) {
			double ang = random.nextDouble() * Math.PI * 2;
			double r = 2.2 + random.nextDouble() * reach;
			int x = core.getX() + (int) Math.round(Math.cos(ang) * r);
			int z = core.getZ() + (int) Math.round(Math.sin(ang) * r);
			boolean dup = false;
			for (BlockPos q : picked) if (q.getX() == x && q.getZ() == z) dup = true;
			if (dup) continue;
			// only where a golem can actually walk up to it
			if (match.walk != null && !match.walk.dryReachable(x, z)) continue;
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
		boolean dormant = isDormant(match.tick);
		if (dormant && random.nextInt(3) == 0) {
			Fx.burst(level, ParticleTypes.SMOKE, Vec3.atCenterOf(core).add(0, 1.5, 0), 6, 3, 0.01);
		}
		for (int i = 0; i < crystals.size(); i++) {
			if (reservedBy[i] != null && (!reservedBy[i].alive() || reservedBy[i].harvestTarget != this)) reservedBy[i] = null;
			// Make sure the crystal is still there (an explosion or another mod could remove it).
			if (!level.getBlockState(crystals.get(i)).is(STAGES[stage[i]])) setBlock(level, i);
			if (!dormant && stage[i] < RIPE && random.nextFloat() < growth) {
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

	/**
	 * The Blight's Tap drinks crystals that sit on creep. Normally only ripe clusters; with Greedy Roots it drinks
	 * any stage for less value, and a field stripped bare goes dormant. Called once per second per Tap. Returns shards.
	 */
	public int tickDrain(Match match, Building tap, boolean greedy) {
		if (isDormant(match.tick)) return 0;
		int gained = 0;
		boolean drankAny = false;
		for (int i = 0; i < crystals.size(); i++) {
			BlockPos c = crystals.get(i);
			boolean drinkable = greedy ? stage[i] >= 1 : stage[i] == RIPE;
			if (!drinkable || !match.territory.isCreep(c.getX(), c.getZ())) {
				drain[i] = 0;
				continue;
			}
			drain[i]++;
			if (drain[i] % 3 == 0) {
				Fx.line(match.level, ParticleTypes.SCULK_SOUL, Vec3.atCenterOf(c), tap.center().add(0, 2, 0), 1.5);
			}
			if (drain[i] >= (greedy ? GREEDY_DRAIN_SECONDS : DRAIN_SECONDS)) {
				gained += greedy ? stage[i] * VALUE / 4 : VALUE;
				drain[i] = 0;
				stage[i] = 0;
				drankAny = true;
				setBlock(match.level, i);
				Fx.burst(match.level, ParticleTypes.SCULK_SOUL, Vec3.atCenterOf(c), 6, 0.3, 0.03);
			}
		}
		if (greedy && drankAny) {
			int bare = 0;
			for (int s : stage) if (s == 0) bare++;
			if (bare >= crystals.size() * 0.8) {
				dormantUntil = match.tick + DORMANT_TICKS;
				Fx.burst(match.level, ParticleTypes.LARGE_SMOKE, Vec3.atCenterOf(core).add(0, 1, 0), 40, 4, 0.02);
				match.announce(tap.faction, "Field stripped bare: it has gone dormant and the creep over it is withering", "block.sculk_catalyst.bloom");
				match.announce(tap.faction.enemy(), "A Starshard field has gone dormant", "");
			}
		}
		return gained;
	}

	public double distanceTo(Vec3 p) {
		return Math.sqrt(Vec3.atCenterOf(core).distanceToSqr(p.x, core.getY() + 0.5, p.z));
	}

	/** Takes away crystals no harvester can walk to (called once, before the match starts). Returns how many. */
	public int dropUnreachable(Match match) {
		if (match.walk == null) return 0;
		List<BlockPos> keep = new ArrayList<>();
		List<Integer> stages = new ArrayList<>();
		for (int i = 0; i < crystals.size(); i++) {
			BlockPos c = crystals.get(i);
			if (match.walk.reachable(c.getX(), c.getZ())) {
				keep.add(c);
				stages.add(stage[i]);
			} else match.level.setBlock(c, Blocks.AIR.defaultBlockState(), 3);
		}
		int gone = crystals.size() - keep.size();
		if (gone == 0) return 0;
		crystals.clear();
		crystals.addAll(keep);
		stage = new int[keep.size()];
		for (int i = 0; i < stage.length; i++) stage[i] = stages.get(i);
		drain = new int[keep.size()];
		reservedBy = new Unit[keep.size()];
		return gone;
	}

	public void clear(ServerLevel level) {
		for (BlockPos c : crystals) {
			if (!level.getBlockState(c).isAir()) level.setBlock(c, Blocks.AIR.defaultBlockState(), 3);
		}
		level.setBlock(core.above(), Blocks.AIR.defaultBlockState(), 3);
	}
}
