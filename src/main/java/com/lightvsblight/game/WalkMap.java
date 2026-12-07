package com.lightvsblight.game;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;

/**
 * A walkability survey of the battlefield, taken once when it's generated. Two neighbouring columns connect when
 * their ground differs by at most one block (a mob can step up or down it both ways). The largest connected
 * region is "the playable board": bases, fields and crystals are all placed inside it, so every harvester can get
 * from its Depot to a field and back.
 */
public class WalkMap {
	private final Match match;
	private final int size;
	private final int[] height;
	private final int[] comp;
	/** Dry ground (no water on top). */
	private final boolean[] dry;
	private int mainComp = -1;
	/** Powder snow blocks packed into snow during the survey (logged). */
	public int packedSnow;
	private int mainSize;

	public WalkMap(Match match) {
		this.match = match;
		this.size = Match.SIZE;
		this.height = new int[size * size];
		this.comp = new int[size * size];
		this.dry = new boolean[size * size];
	}

	private int idx(int x, int z) {
		return (x - match.x0) * size + (z - match.z0);
	}

	public void build() {
		for (int x = 0; x < size; x++) {
			for (int z = 0; z < size; z++) {
				int wx = match.x0 + x, wz = match.z0 + z;
				// Powder snow swallows and freezes units: pack it into solid snow so the board is safe to walk.
				int top = match.surfaceY(wx, wz);
				for (int y = top + 1; y >= top - 6; y--) {
					BlockPos p = new BlockPos(wx, y, wz);
					if (match.level.getBlockState(p).is(Blocks.POWDER_SNOW)) {
						match.level.setBlock(p, Blocks.SNOW_BLOCK.defaultBlockState(), 2);
						packedSnow++;
					}
				}
				// A tree trunk or boulder makes its column much higher than its neighbours, which already keeps it
				// out of the walkable region. Lava gets an impossible height so nothing connects through it.
				int y = match.groundBlockY(wx, wz);
				boolean lava = match.level.getFluidState(new BlockPos(wx, y, wz)).is(FluidTags.LAVA)
						|| match.level.getFluidState(new BlockPos(wx, y + 1, wz)).is(FluidTags.LAVA);
				height[x * size + z] = lava ? Integer.MIN_VALUE / 2 + x * 7 + z * 13 : y;
				dry[x * size + z] = !lava && match.level.getFluidState(new BlockPos(wx, y, wz)).isEmpty()
						&& match.level.getFluidState(new BlockPos(wx, y + 1, wz)).isEmpty();
			}
		}
		java.util.Arrays.fill(comp, -1);
		int[] queue = new int[size * size];
		int label = 0;
		for (int start = 0; start < size * size; start++) {
			if (comp[start] != -1) continue;
			int head = 0, tail = 0, count = 0;
			queue[tail++] = start;
			comp[start] = label;
			while (head < tail) {
				int c = queue[head++];
				count++;
				int cx = c / size, cz = c % size;
				for (int d = 0; d < 4; d++) {
					int nx = cx + (d == 0 ? 1 : d == 1 ? -1 : 0), nz = cz + (d == 2 ? 1 : d == 3 ? -1 : 0);
					if (nx < 0 || nz < 0 || nx >= size || nz >= size) continue;
					int n = nx * size + nz;
					if (comp[n] != -1 || Math.abs(height[n] - height[c]) > 1) continue;
					comp[n] = label;
					queue[tail++] = n;
				}
			}
			if (count > mainSize) {
				mainSize = count;
				mainComp = label;
			}
			label++;
		}
	}

	/** True when this column belongs to the main walkable region. */
	public boolean reachable(int x, int z) {
		if (!match.inArena(x, z)) return false;
		return comp[idx(x, z)] == mainComp;
	}

	/** Reachable and not under water. */
	public boolean dryReachable(int x, int z) {
		return reachable(x, z) && dry[idx(x, z)];
	}

	/** Dry, reachable, with room around it (the 3x3 around it is too): a good place to put a unit down. */
	public boolean roomy(int x, int z) {
		for (int dx = -1; dx <= 1; dx++)
			for (int dz = -1; dz <= 1; dz++)
				if (!dryReachable(x + dx, z + dz)) return false;
		return true;
	}

	public int height(int x, int z) {
		return height[idx(x, z)];
	}

	/** Fraction of the board in the main region (logged by the self-test). */
	public double coverage() {
		return mainSize / (double) (size * size);
	}

	/** Fraction of columns within radius r of (x, z) that are reachable. */
	public double reachableShare(int x, int z, int r) {
		int ok = 0, all = 0;
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				if (dx * dx + dz * dz > r * r) continue;
				all++;
				if (dryReachable(x + dx, z + dz)) ok++;
			}
		}
		return all == 0 ? 0 : ok / (double) all;
	}

	/**
	 * Nearest spot to (nx, nz) whose surroundings are mostly reachable, for a Starshard field.
	 * Falls back to the nominal spot if nothing better turns up.
	 */
	public int[] goodFieldSpot(int nx, int nz) {
		return goodFieldSpot(nx, nz, java.util.Set.of());
	}

	public int[] goodFieldSpot(int nx, int nz, java.util.Set<Long> avoid) {
		for (double need : new double[]{0.85, 0.7, 0.5}) {
			for (int r = 0; r <= 48; r += 2) {
				int steps = Math.max(1, r * 3);
				for (int a = 0; a < steps; a++) {
					double ang = a * Math.PI * 2 / steps;
					int x = nx + (int) Math.round(Math.cos(ang) * r), z = nz + (int) Math.round(Math.sin(ang) * r);
					if (!match.inArena(x - 10, z - 10) || !match.inArena(x + 10, z + 10)) continue;
					if (!dryReachable(x, z) || avoid.contains(((long) x << 32) | (z & 0xFFFFFFFFL))) continue;
					if (reachableShare(x, z, 6) >= need) return new int[]{x, z};
				}
			}
		}
		return new int[]{nx, nz};
	}
}
