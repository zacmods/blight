package com.lightvsblight.game;

import java.util.BitSet;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.world.phys.Vec3;

/**
 * Fog of war. The arena is cut into 4x4-block cells; each side sees the cells around its units and buildings
 * (and, for the Blight, everything on its creep). Cells once seen stay "explored": the terrain shows there, but
 * enemy units don't. Enemy buildings stay on the map where they were last seen.
 */
public final class Vision {
	public static final int CELL = 4;
	public static final byte UNEXPLORED = 0, EXPLORED = 1, VISIBLE = 2;

	private final Match match;
	private final int cells;
	private final Map<Side, BitSet> explored = new EnumMap<>(Side.class);
	private final Map<Side, BitSet> visible = new EnumMap<>(Side.class);
	private final Map<Side, Set<Integer>> seenBuildings = new EnumMap<>(Side.class);
	public final boolean enabled;

	Vision(Match match, boolean enabled) {
		this.match = match;
		this.enabled = enabled;
		this.cells = Match.SIZE / CELL;
		for (Side s : match.settings.sides()) {
			explored.put(s, new BitSet(cells * cells));
			visible.put(s, new BitSet(cells * cells));
			seenBuildings.put(s, new HashSet<>());
		}
	}

	public int cells() {
		return cells;
	}

	private int cellIndex(double x, double z) {
		int cx = (int) Math.floor((x - match.x0) / CELL), cz = (int) Math.floor((z - match.z0) / CELL);
		if (cx < 0 || cz < 0 || cx >= cells || cz >= cells) return -1;
		return cx * cells + cz;
	}

	/** Sight radius of a building, research included. */
	public static double sight(Building b) {
		double s = sight(b.type);
		if (b.type == BuildingType.PYLON && b.faction.research.contains(Research.OBSERVERS)) s = 24;
		if ((b.type == BuildingType.SHRIEKER || b.type == BuildingType.DEEP_SHRIEKER) && b.faction.research.contains(Research.ECHOLOCATION)) s += 16;
		return s;
	}

	/** Sight radius of a building, in blocks. */
	public static double sight(BuildingType t) {
		double s = switch (t) {
			case LANTERN_TOWER -> 30;
			case SHRIEKER -> 44;
			case TOWN_HALL, HEART -> 22;
			case BONE_SPIRE, WEB_NEST -> 18;
			case HEART_NODE, TAP, PYLON -> 12;
			case WALL, GATE -> 6;
			default -> Math.max(t.sizeX, t.sizeZ) + 7;
		};
		return Math.max(s, t.lightRadius + 4);
	}

	/** Sight radius of a unit, in blocks. */
	public static double sight(UnitType t) {
		return Math.max(12, t.sight) + (t.isFlyer() ? 8 : 0);
	}

	private void reveal(BitSet set, double x, double z, double radius) {
		int r = (int) Math.ceil(radius / CELL);
		int cx = (int) Math.floor((x - match.x0) / CELL), cz = (int) Math.floor((z - match.z0) / CELL);
		double r2 = (radius / CELL) * (radius / CELL);
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				if (dx * dx + dz * dz > r2) continue;
				int x2 = cx + dx, z2 = cz + dz;
				if (x2 < 0 || z2 < 0 || x2 >= cells || z2 >= cells) continue;
				set.set(x2 * cells + z2);
			}
		}
	}

	/** Recomputes what each side can see. Cheap enough to run twice a second. */
	public void update() {
		if (!enabled) return;
		for (Faction f : match.factions()) {
			BitSet vis = new BitSet(cells * cells);
			for (Unit u : f.units) {
				if (!u.alive()) continue;
				Vec3 p = u.pos();
				reveal(vis, p.x, p.z, sight(u.type));
			}
			for (Building b : f.buildings) {
				if (b.destroyed) continue;
				Vec3 c = b.center();
				reveal(vis, c.x, c.z, sight(b) * (b.complete ? 1 : 0.6));
			}
			if (f.side == Side.BLIGHT) {
				// the creep is the Blight's eyes
				for (int x = 0; x < cells; x++) {
					for (int z = 0; z < cells; z++) {
						int wx = match.x0 + x * CELL + CELL / 2, wz = match.z0 + z * CELL + CELL / 2;
						if (match.territory.isCreep(wx, wz)) vis.set(x * cells + z);
					}
				}
			}
			visible.put(f.side, vis);
			explored.get(f.side).or(vis);
			Set<Integer> seen = seenBuildings.get(f.side);
			for (Building b : match.buildings) {
				if (b.faction == f || b.destroyed) continue;
				if (seesFootprint(vis, b)) seen.add(b.id);
			}
		}
	}

	private boolean seesFootprint(BitSet vis, Building b) {
		for (int x = b.minX(); x <= b.maxX(); x += 2) {
			for (int z = b.minZ(); z <= b.maxZ(); z += 2) {
				int i = cellIndex(x, z);
				if (i >= 0 && vis.get(i)) return true;
			}
		}
		return false;
	}

	public boolean canSee(Side side, double x, double z) {
		if (!enabled) return true;
		int i = cellIndex(x, z);
		return i >= 0 && visible.get(side).get(i);
	}

	/** Enemy buildings show once seen and stay on the map (as last seen) until destroyed. */
	public boolean knowsBuilding(Side side, Building b) {
		return !enabled || b.faction.side == side || seenBuildings.get(side).contains(b.id);
	}

	/** Share of the arena this side has explored (0..1). */
	public double exploredShare(Side side) {
		return explored.get(side).cardinality() / (double) (cells * cells);
	}

	/** Two bits per cell (unexplored / explored / visible), packed four to a byte, cell order x-major. */
	public byte[] packed(Side side) {
		if (!enabled) return new byte[0];
		BitSet ex = explored.get(side), vis = visible.get(side);
		byte[] out = new byte[(cells * cells + 3) / 4];
		for (int i = 0; i < cells * cells; i++) {
			int v = vis.get(i) ? VISIBLE : ex.get(i) ? EXPLORED : UNEXPLORED;
			out[i >> 2] |= (byte) (v << ((i & 3) * 2));
		}
		return out;
	}
}
