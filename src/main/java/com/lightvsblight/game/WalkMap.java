package com.lightvsblight.game;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;

/**
 * A walkability survey of the battlefield, taken when it's generated; buildings are marked on it as they rise and fall. Two neighbouring columns connect when
 * their ground differs by at most one block (a mob can step up or down it both ways). The largest connected
 * region is "the playable board": bases, fields and crystals are all placed inside it, so every harvester can get
 * from its Depot to a field and back.
 */
public class WalkMap {
	private final Match match;
	private final int size;
	private final int[] height;
	private final int[] comp;
	/** Water two blocks deep or more: these mobs don't swim, they sink, so planned walks go around it when they can. */
	private final boolean[] deep;
	/** Dry ground (no water on top). */
	private final boolean[] dry;
	private int mainComp = -1;
	/** On the board with its whole 3x3 neighbourhood too, within a block of its height: room for a big unit. */
	private boolean[] open;
	/** Powder snow blocks packed into snow during the survey (logged). */
	public int packedSnow;
	private int mainSize;

	public WalkMap(Match match) {
		this.match = match;
		this.size = Match.SIZE;
		this.height = new int[size * size];
		this.comp = new int[size * size];
		this.dry = new boolean[size * size];
		this.deep = new boolean[size * size];
		this.built = new byte[size * size];
		this.nearBuilt = new byte[size * size];
		this.gate = new byte[size * size];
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
				deep[x * size + z] = !match.level.getFluidState(new BlockPos(wx, y, wz)).isEmpty() && !match.level.getFluidState(new BlockPos(wx, y - 1, wz)).isEmpty();
			}
		}
		java.util.Arrays.fill(comp, -1);
		mainComp = -1;
		mainSize = 0; // the survey can be taken again (after the neutral sites are built)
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
		open = new boolean[size * size];
		for (int x = 1; x < size - 1; x++) {
			for (int z = 1; z < size - 1; z++) {
				int c = x * size + z;
				if (comp[c] != mainComp) continue;
				boolean ok = true;
				for (int dx = -1; dx <= 1 && ok; dx++) {
					for (int dz = -1; dz <= 1 && ok; dz++) {
						int n = (x + dx) * size + (z + dz);
						if (comp[n] != mainComp || Math.abs(height[n] - height[c]) > 1) ok = false;
					}
				}
				open[c] = ok;
			}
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

	/** Ground height as surveyed; a column off the board counts as a bottomless drop (asking about one used to crash the server). */
	public int height(int x, int z) {
		if (!match.inArena(x, z)) return Integer.MIN_VALUE / 4;
		return height[idx(x, z)];
	}

	/** Fraction of the board in the main region (logged by the self-test). */
	public double coverage() {
		return mainSize / (double) (size * size);
	}

	/** How many standing buildings cover each column (gates don't count: they open), and how many stand within a block of it. */
	private final byte[] built, nearBuilt;
	/** Gates by column: 0 = none, else the owner's side + 1. Open to the owner's walks, a wall to everyone else's. */
	private final byte[] gate;
	/** Goes up whenever a wall or gate comes down: walks that had to go through a wall are worked out again. */
	public int openings;
	/** Where walls have fallen, the latest first. */
	public final java.util.ArrayDeque<double[]> gaps = new java.util.ArrayDeque<>();

	/** A building went up: planned walks go around it from now on. */
	public void addBuilding(Building b) {
		if (b.type != BuildingType.GATE) mark(b, 1);
		else if (match.inArena(b.minX(), b.minZ())) gate[idx(b.minX(), b.minZ())] = (byte) (b.faction.side.ordinal() + 1);
	}

	/** A building came down: its ground is surveyed again (rubble, or the land levelled under it) and is open to walk. */
	public void removeBuilding(Building b) {
		if (b.type != BuildingType.GATE) mark(b, -1);
		else if (match.inArena(b.minX(), b.minZ())) gate[idx(b.minX(), b.minZ())] = 0;
		if (b.type.isWall()) {
			openings++;
			gaps.addFirst(new double[]{b.centerX(), b.centerZ()});
			if (gaps.size() > 60) gaps.removeLast();
		}
		if (mainComp < 0) return;
		for (int x = b.minX(); x <= b.maxX(); x++) {
			for (int z = b.minZ(); z <= b.maxZ(); z++) {
				if (!match.inArena(x, z)) continue;
				height[idx(x, z)] = match.groundBlockY(x, z);
				dry[idx(x, z)] = match.level.getFluidState(new BlockPos(x, height[idx(x, z)], z)).isEmpty();
				comp[idx(x, z)] = -2;
			}
		}
		// join the cleared ground to the board from its edges inward
		for (int pass = 0; pass < b.type.sizeX + b.type.sizeZ; pass++) {
			boolean changed = false;
			for (int x = b.minX(); x <= b.maxX(); x++) {
				for (int z = b.minZ(); z <= b.maxZ(); z++) {
					if (!match.inArena(x, z) || comp[idx(x, z)] == mainComp) continue;
					for (int d = 0; d < 4; d++) {
						int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0), nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
						if (reachable(nx, nz) && Math.abs(height(nx, nz) - height(x, z)) <= 1) {
							comp[idx(x, z)] = mainComp;
							changed = true;
							break;
						}
					}
				}
			}
			if (!changed) break;
		}
		for (int x = b.minX(); x <= b.maxX(); x++) for (int z = b.minZ(); z <= b.maxZ(); z++) if (match.inArena(x, z)) open[idx(x, z)] = reachable(x, z);
	}

	private void mark(Building b, int by) {
		for (int x = b.minX() - 1; x <= b.maxX() + 1; x++) {
			for (int z = b.minZ() - 1; z <= b.maxZ() + 1; z++) {
				if (!match.inArena(x, z)) continue;
				nearBuilt[idx(x, z)] += (byte) by;
				if (b.containsColumn(x, z, 0)) built[idx(x, z)] += (byte) by;
			}
		}
	}

	/** Part of the board with nothing built on it. */
	public boolean free(int x, int z) {
		return reachable(x, z) && built[idx(x, z)] <= 0;
	}

	/** Something stands on this cell that this side can't walk through: a building, or somebody else's gate. */
	private boolean shut(int cell, Side side) {
		return built[cell] > 0 || (side != null && gate[cell] != 0 && gate[cell] != side.ordinal() + 1);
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

	/** Index of the nearest main-region column within r of (x, z), or -1. */
	private int nearestReachable(int x, int z, int r) {
		for (int d = 0; d <= r; d++) {
			for (int dx = -d; dx <= d; dx++) {
				for (int dz = -d; dz <= d; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != d) continue;
					if (free(x + dx, z + dz)) return idx(x + dx, z + dz);
				}
			}
		}
		return -1;
	}

	/**
	 * True when a ground unit can walk the straight line from (ax, az) to (bx, bz): every column on it is on the
	 * board and no step along it is more than one block up or down.
	 */
	public boolean straightWalk(double ax, double az, double bx, double bz) {
		return straightWalk(ax, az, bx, bz, false);
	}

	/** As above; {@code wide}: a big unit's walk, which also needs room on either side (not within 2 blocks of the ends). */
	public boolean straightWalk(double ax, double az, double bx, double bz, boolean wide) {
		return straightWalk(ax, az, bx, bz, wide, null);
	}

	/** As above, for a unit of {@code side}: other sides' gates are in the way. */
	public boolean straightWalk(double ax, double az, double bx, double bz, boolean wide, Side side) {
		double len = Math.hypot(bx - ax, bz - az);
		int steps = (int) Math.ceil(len);
		int lastX = (int) Math.floor(ax), lastZ = (int) Math.floor(az);
		if (!reachable(lastX, lastZ)) return false;
		for (int i = 1; i <= steps; i++) {
			double t = i / (double) steps;
			int x = (int) Math.floor(ax + (bx - ax) * t), z = (int) Math.floor(az + (bz - az) * t);
			if (x == lastX && z == lastZ) continue;
			if (!free(x, z) || shut(idx(x, z), side) || deep[idx(x, z)] || Math.abs(height(x, z) - height(lastX, lastZ)) > 1) return false;
			if (wide && i > 2 && i < steps - 2 && (!open[idx(x, z)] || nearBuilt[idx(x, z)] > 0)) return false;
			lastX = x;
			lastZ = z;
		}
		return true;
	}

	private int[] routePrev;
	private int[] routeSeen;
	private int[] routeQueue;
	private int routeStamp;
	/** Routes worked out (diagnostics). */
	public int routesFound;
	private int budgetTick = -1, routesThisTick;
	/** At most this many route searches per server tick across the match, so a big fight can't stall the server. */
	private static final int ROUTES_PER_TICK = 6;

	/** True if a route search may run this tick (and counts it). */
	public boolean takeRouteBudget() {
		if (match.tick != budgetTick) {
			budgetTick = match.tick;
			routesThisTick = 0;
		}
		if (routesThisTick >= ROUTES_PER_TICK) return false;
		routesThisTick++;
		return true;
	}

	/**
	 * The shortest walk over the board from (ax, az) to (bx, bz), as world-column waypoints about {@code spacing}
	 * apart, ending at the goal end. The vanilla pathfinder only sees a short way ahead, so units follow these over
	 * long or winding ground (a valley reached by a ramp, a ridge with one way up). Null when there's no way.
	 */
	public java.util.List<int[]> route(int ax, int az, int bx, int bz, int spacing) {
		return route(ax, az, bx, bz, spacing, false, null, false);
	}

	/** The column where the last route has to go through somebody else's wall, gate or building; null when it's a clear walk. */
	public int[] breach;
	private int searchLength;
	private int[] searchBreach;
	/** A clear walk this much longer than going straight through an enemy wall isn't worth it: attackers break in instead. */
	private static final int DETOUR = 50;

	/**
	 * As above; {@code wide}: for big units (golems, horses, ravagers, spiders), keep to ground with room on every
	 * side, except within 4 blocks of the start and the goal. Falls back to an ordinary route if no wide one exists.
	 * {@code side}: whose unit walks (other sides' gates are shut to it). {@code breaker}: it can knock a wall down, so
	 * a very long way round is dropped for a way through. When the walk goes through something, {@link #breach} says where.
	 */
	public java.util.List<int[]> route(int ax, int az, int bx, int bz, int spacing, boolean wide, Side side, boolean breaker) {
		breach = null;
		java.util.List<int[]> r = search(ax, az, bx, bz, spacing, wide, true, true, side);
		if (r == null && wide) r = search(ax, az, bx, bz, spacing, false, true, true, side);
		if (r == null) r = search(ax, az, bx, bz, spacing, false, true, false, side); // only a way through water
		if (r != null) {
			int around = searchLength;
			if (!breaker || around < Math.abs(bx - ax) + Math.abs(bz - az) + DETOUR) return r;
			java.util.List<int[]> through = search(ax, az, bx, bz, spacing, false, false, true, side);
			if (through == null || searchBreach == null || searchLength + DETOUR > around) return r;
			breach = searchBreach;
			return through;
		}
		// walled in: head for the goal anyway; whoever gets stopped by a wall attacks it (Unit.fight)
		r = search(ax, az, bx, bz, spacing, false, false, false, side);
		if (r != null) breach = searchBreach;
		return r;
	}

	/** Columns walked from a to b on dry ground (sideways steps, so a straight diagonal counts both ways); -1 = no way. */
	public int walkLength(int ax, int az, int bx, int bz) {
		return search(ax, az, bx, bz, 10, false, true, true, null) == null ? -1 : searchLength;
	}

	private java.util.List<int[]> search(int ax, int az, int bx, int bz, int spacing, boolean wide, boolean aroundBuildings, boolean aroundWater, Side side) {
		int start = nearestReachable(ax, az, 4), goal = nearestReachable(bx, bz, 6);
		if (start < 0 || goal < 0) return null;
		int n = size * size;
		if (routePrev == null) {
			routePrev = new int[n];
			routeSeen = new int[n];
			routeQueue = new int[n];
		}
		int stamp = ++routeStamp;
		int head = 0, tail = 0;
		routeQueue[tail++] = start;
		routeSeen[start] = stamp;
		routePrev[start] = -1;
		boolean found = start == goal;
		while (head < tail && !found) {
			int c = routeQueue[head++];
			int cx = c / size, cz = c % size;
			for (int d = 0; d < 4; d++) {
				int nx = cx + (d == 0 ? 1 : d == 1 ? -1 : 0), nz = cz + (d == 2 ? 1 : d == 3 ? -1 : 0);
				if (nx < 0 || nz < 0 || nx >= size || nz >= size) continue;
				int nb = nx * size + nz;
				if (routeSeen[nb] == stamp || comp[nb] != mainComp || Math.abs(height[nb] - height[c]) > 1) continue;
				if (aroundBuildings && shut(nb, side)) continue;
				if (aroundWater && deep[nb] && !deep[start]) continue;
				if (wide && (!open[nb] || nearBuilt[nb] > 0) && Math.abs(nx - start / size) + Math.abs(nz - start % size) > 4
						&& Math.abs(nx - goal / size) + Math.abs(nz - goal % size) > 4) continue;
				routeSeen[nb] = stamp;
				routePrev[nb] = c;
				if (nb == goal) {
					found = true;
					break;
				}
				routeQueue[tail++] = nb;
			}
		}
		if (!found) return null;
		java.util.ArrayList<Integer> cells = new java.util.ArrayList<>();
		for (int c = goal; c != -1; c = routePrev[c]) cells.add(c);
		java.util.Collections.reverse(cells);
		searchLength = cells.size();
		searchBreach = null;
		if (!aroundBuildings && side != null) {
			for (int c : cells) {
				if (!shut(c, side)) continue;
				Building b = match.buildingAt(match.x0 + c / size, match.z0 + c % size);
				if (b == null || b.faction.side == side) continue; // our own buildings aren't for breaking
				searchBreach = new int[]{match.x0 + c / size, match.z0 + c % size};
				break;
			}
		}
		java.util.List<int[]> points = new java.util.ArrayList<>();
		for (int i = spacing; i < cells.size() - 1; i += spacing) {
			int c = cells.get(i);
			points.add(new int[]{match.x0 + c / size, match.z0 + c % size});
		}
		int last = cells.get(cells.size() - 1);
		points.add(new int[]{match.x0 + last / size, match.z0 + last % size});
		routesFound++;
		return points;
	}

	/**
	 * Nearest spot to (nx, nz) whose surroundings are mostly reachable, for a Starshard field.
	 * Falls back to the nominal spot if nothing better turns up.
	 */
	public int[] goodFieldSpot(int nx, int nz) {
		return goodFieldSpot(nx, nz, java.util.Set.of());
	}

	public int[] goodFieldSpot(int nx, int nz, java.util.Set<Long> avoid) {
		return goodFieldSpot(nx, nz, avoid, null);
	}

	/** As above, also requiring {@code extra} (when given) to accept the spot (e.g. far enough from bases and sites). */
	public int[] goodFieldSpot(int nx, int nz, java.util.Set<Long> avoid, java.util.function.BiPredicate<Integer, Integer> extra) {
		for (double need : new double[]{0.85, 0.7, 0.5}) {
			for (int r = 0; r <= 48; r += 2) {
				int steps = Math.max(1, r * 3);
				for (int a = 0; a < steps; a++) {
					double ang = a * Math.PI * 2 / steps;
					int x = nx + (int) Math.round(Math.cos(ang) * r), z = nz + (int) Math.round(Math.sin(ang) * r);
					if (!match.inArena(x - 10, z - 10) || !match.inArena(x + 10, z + 10)) continue;
					if (!dryReachable(x, z) || avoid.contains(((long) x << 32) | (z & 0xFFFFFFFFL))) continue;
					if (extra != null && !extra.test(x, z)) continue;
					if (reachableShare(x, z, 6) >= need) return new int[]{x, z};
				}
			}
		}
		return new int[]{nx, nz};
	}
}
