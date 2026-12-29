package com.lightvsblight.game;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Fells trees on the battlefield when it's made (MatchSettings.Forests). Dense woods block the commander's view, make
 * the see-through canopy work hard, and trap big units, so by default most trees go, and none are left right around
 * bases, fields and neutral sites. The arena is a far-off patch of its own dimension: nobody's world loses a tree.
 */
final class Forestry {
	private Forestry() {}

	/** Set blocks quietly: tell clients, but no neighbour updates (no leaf decay cascades, no drops). */
	private static final int FLAGS = 2 | 16;
	private static final int MAX_BLOCKS_PER_TREE = 4000;

	/** Fells about {@code share} of the trees in the arena. Returns how many were felled. */
	static int fell(Match m, double share, RandomSource rng) {
		if (share <= 0) return 0;
		int felled = 0;
		for (int x = m.x0; x < m.x0 + Match.SIZE; x++) {
			for (int z = m.z0; z < m.z0 + Match.SIZE; z++) {
				int base = trunkBase(m, x, z);
				if (base == Integer.MIN_VALUE) continue;
				if (share >= 1 || rng.nextDouble() < share) {
					fellTree(m, new BlockPos(x, base, z));
					felled++;
				}
			}
		}
		return felled;
	}

	/**
	 * Clears leaves (and vines) within 3 blocks of the ground everywhere: bushes, low branches and hanging canopy edges
	 * are what units snag on, and with them gone units walk under the trees that are left. Returns blocks cleared.
	 */
	static int pruneLow(Match m) {
		int cleared = 0;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int x = m.x0; x < m.x0 + Match.SIZE; x++) {
			for (int z = m.z0; z < m.z0 + Match.SIZE; z++) {
				int ground = m.surfaceY(x, z); // first free block over the ground (leaves don't count as ground)
				for (int y = ground; y < ground + 3; y++) {
					p.set(x, y, z);
					if (leafLike(m.level.getBlockState(p))) {
						m.level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
						clearSnowAbove(m, p);
						cleared++;
					}
				}
			}
		}
		return cleared;
	}

	/**
	 * Clears what nobody can walk through and no tree felling touches, whatever the Forests setting: bamboo (the survey took a
	 * stand of it for a cliff, so nothing could cross it, build on it or get rid of it: Zac gave up a match over it), cactus and
	 * sweet berry bushes. With {@code mushrooms}, huge mushrooms go too: their caps are walls to the survey. Returns blocks cleared.
	 */
	static int clearThickets(Match m, boolean mushrooms) {
		int cleared = 0;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int x = m.x0; x < m.x0 + Match.SIZE; x++) {
			for (int z = m.z0; z < m.z0 + Match.SIZE; z++) {
				int top = m.surfaceY(x, z); // one above the ground, or above a stalk, branch or cap standing over it
				for (int y = top; y > top - 48; y--) {
					p.set(x, y, z);
					BlockState s = m.level.getBlockState(p);
					if (s.isAir()) continue;
					if (thicket(s) || mushrooms && hugeMushroom(s)) {
						m.level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
						clearSnowAbove(m, p);
						cleared++;
						continue;
					}
					if (s.is(BlockTags.LOGS) || leafLike(s) || hugeMushroom(s)) continue;
					if (!s.getFluidState().isEmpty() || !s.getCollisionShape(m.level, p).isEmpty()) break; // the ground
				}
			}
		}
		return cleared;
	}

	private static boolean thicket(BlockState s) {
		return s.is(Blocks.BAMBOO) || s.is(Blocks.BAMBOO_SAPLING) || s.is(Blocks.CACTUS) || s.is(Blocks.SWEET_BERRY_BUSH);
	}

	private static boolean hugeMushroom(BlockState s) {
		return s.is(Blocks.MUSHROOM_STEM) || s.is(Blocks.RED_MUSHROOM_BLOCK) || s.is(Blocks.BROWN_MUSHROOM_BLOCK);
	}

	/** Fells every tree whose trunk stands within r of (cx, cz), leaving the site structures alone. */
	static int clearAround(Match m, int cx, int cz, int r) {
		int felled = 0;
		for (int x = cx - r; x <= cx + r; x++) {
			for (int z = cz - r; z <= cz + r; z++) {
				if ((x - cx) * (x - cx) + (z - cz) * (z - cz) > r * r || !m.inArena(x, z) || m.isProtectedColumn(x, z)) continue;
				int base = trunkBase(m, x, z);
				if (base == Integer.MIN_VALUE) continue;
				fellTree(m, new BlockPos(x, base, z));
				felled++;
			}
		}
		return felled;
	}

	/** The y of the lowest log of a tree trunk standing in this column, or MIN_VALUE if there's no trunk here. */
	private static int trunkBase(Match m, int x, int z) {
		int y = m.surfaceY(x, z) - 1;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y, z);
		if (!m.level.getBlockState(p).is(BlockTags.LOGS)) return Integer.MIN_VALUE;
		int floor = m.level.getMinY();
		while (p.getY() > floor && m.level.getBlockState(p.move(0, -1, 0)).is(BlockTags.LOGS)) {
			// walk down the trunk
		}
		BlockState below = m.level.getBlockState(p);
		// p is now the block under the lowest log: a trunk stands on solid ground (a branch hangs over air or leaves)
		if (below.isAir() || below.is(BlockTags.LEAVES) || !below.getFluidState().isEmpty()) return Integer.MIN_VALUE;
		return p.getY() + 1;
	}

	/** Snow lying on a removed leaf would be left floating in the air: take it too. */
	private static void clearSnowAbove(Match m, BlockPos p) {
		BlockPos up = p.above();
		if (m.level.getBlockState(up).is(Blocks.SNOW)) m.level.setBlock(up, Blocks.AIR.defaultBlockState(), FLAGS);
	}

	private static boolean leafLike(BlockState s) {
		return s.is(BlockTags.LEAVES) || s.is(Blocks.VINE) || s.is(Blocks.COCOA) || s.is(Blocks.BEE_NEST);
	}

	/**
	 * Removes the trunk, its branches and its leaves. Logs spread through logs (branches touch diagonally); leaves only
	 * through leaves and close to the trunk, so a neighbouring tree keeps its trunk and most of its crown.
	 */
	private static void fellTree(Match m, BlockPos trunk) {
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		Set<Long> seen = new HashSet<>();
		queue.add(trunk);
		seen.add(trunk.asLong());
		int removed = 0;
		while (!queue.isEmpty() && removed < MAX_BLOCKS_PER_TREE) {
			BlockPos p = queue.poll();
			BlockState s = m.level.getBlockState(p);
			boolean log = s.is(BlockTags.LOGS);
			if (!log && !leafLike(s)) continue;
			m.level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
			removed++;
			clearSnowAbove(m, p);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						if (dx == 0 && dy == 0 && dz == 0) continue;
						boolean face = Math.abs(dx) + Math.abs(dy) + Math.abs(dz) == 1;
						BlockPos n = p.offset(dx, dy, dz);
						int hx = Math.abs(n.getX() - trunk.getX()), hz = Math.abs(n.getZ() - trunk.getZ());
						if (n.getY() < trunk.getY() - 1 || n.getY() > trunk.getY() + 40 || hx > 7 || hz > 7) continue;
						if (seen.contains(n.asLong())) continue;
						BlockState ns = m.level.getBlockState(n);
						boolean nLog = ns.is(BlockTags.LOGS);
						// logs come off logs only (any touching branch); leaves come off either, face to face, near the trunk
						if (nLog ? !log : !(face && leafLike(ns) && hx <= 5 && hz <= 5)) continue;
						seen.add(n.asLong());
						queue.add(n);
					}
				}
			}
		}
	}
}
