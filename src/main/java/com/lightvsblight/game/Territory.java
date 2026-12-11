package com.lightvsblight.game;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Light vs. creep. Creep is real sculk laid over the terrain; we remember what was underneath so it can recede.
 * Light zones are circles around powered Hearth light sources; they stop creep and burn it back.
 */
public class Territory {
	public record CreepCell(int y, BlockState original) {}

	/** A circle that is spreading creep. Radius grows while it is connected to the Heart and shrinks when cut off. */
	public static final class CreepSource {
		public final Building building;
		public double radius = 1.5;
		public boolean active;

		CreepSource(Building building) {
			this.building = building;
		}
	}

	public record LightZone(double x, double z, double radius) {}

	public record DarkZone(double x, double z, double radius, int untilTick) {}

	private final Match match;
	private final Map<Long, CreepCell> creep = new HashMap<>();
	private final List<Long> creepKeys = new ArrayList<>();
	private final Map<Building, CreepSource> sources = new HashMap<>();
	private final List<LightZone> lights = new ArrayList<>();
	public final List<DarkZone> darkZones = new ArrayList<>();
	private final RandomSource random = RandomSource.create();

	public Territory(Match match) {
		this.match = match;
	}

	public static long key(int x, int z) {
		return ((long) x << 32) | (z & 0xFFFFFFFFL);
	}

	public boolean isCreep(int x, int z) {
		return creep.containsKey(key(x, z));
	}

	public int creepCount() {
		return creep.size();
	}

	/** True while a connected Heart Node's creep is still well short of its full size. */
	public boolean stillSpreading(Faction f) {
		for (CreepSource s : sources.values()) {
			if (s.active && s.building.faction == f && s.building.type == BuildingType.HEART_NODE
					&& s.radius < s.building.type.creepRadius * 0.75) return true;
		}
		return false;
	}

	public boolean isLit(double x, double z) {
		for (LightZone l : lights) {
			double dx = x - l.x(), dz = z - l.z();
			if (dx * dx + dz * dz <= l.radius() * l.radius()) return true;
		}
		return false;
	}

	public boolean isDarkened(double x, double z) {
		for (DarkZone d : darkZones) {
			double dx = x - d.x(), dz = z - d.z();
			if (dx * dx + dz * dz <= d.radius() * d.radius()) return true;
		}
		return false;
	}

	/** Creep can't live on a dormant Starshard field. */
	public boolean isSuppressed(double x, double z) {
		for (StarshardField f : match.fields) {
			if (!f.isDormant(match.tick)) continue;
			double dx = x - (f.core.getX() + 0.5), dz = z - (f.core.getZ() + 0.5);
			if (dx * dx + dz * dz <= StarshardField.DORMANT_RADIUS * StarshardField.DORMANT_RADIUS) return true;
		}
		return false;
	}

	public boolean isFedByCreep(double x, double z) {
		for (CreepSource s : sources.values()) {
			if (!s.active) continue;
			double dx = x - s.building.centerX(), dz = z - s.building.centerZ();
			if (dx * dx + dz * dz <= (s.radius + 1) * (s.radius + 1)) return true;
		}
		return false;
	}

	/** Called every 10 ticks. */
	public void tick(int tick) {
		ServerLevel level = match.level;
		darkZones.removeIf(d -> d.untilTick() < tick);

		// --- light zones from powered Hearth buildings
		lights.clear();
		for (Building b : match.buildings) {
			if (b.type.lightRadius <= 0 || !b.complete || !b.active) continue;
			if (isDarkened(b.centerX(), b.centerZ())) continue;
			lights.add(new LightZone(b.centerX(), b.centerZ(), b.type.lightRadius));
		}
		// a village the Hearth holds keeps the creep away
		for (Sites.Site s : match.sites.list) {
			if (s.kind == Sites.Kind.VILLAGE && s.owner == Side.HEARTH) lights.add(new LightZone(s.center.getX() + 0.5, s.center.getZ() + 0.5, 12));
		}

		// --- creep sources: connected to the Heart through a chain of overlapping circles
		sources.keySet().removeIf(b -> b.destroyed);
		for (Building b : match.buildings) {
			if (b.type.creepRadius > 0 && !b.destroyed && b.complete) sources.computeIfAbsent(b, CreepSource::new);
		}
		List<CreepSource> roots = new ArrayList<>();
		for (CreepSource s : sources.values()) {
			s.active = false;
			if (s.building.type == BuildingType.HEART) roots.add(s);
		}
		List<CreepSource> frontier = new ArrayList<>(roots);
		for (CreepSource r : roots) r.active = true;
		while (!frontier.isEmpty()) {
			CreepSource cur = frontier.remove(frontier.size() - 1);
			for (CreepSource s : sources.values()) {
				if (s.active) continue;
				double dx = s.building.centerX() - cur.building.centerX();
				double dz = s.building.centerZ() - cur.building.centerZ();
				if (Math.sqrt(dx * dx + dz * dz) <= cur.radius + 6) {
					s.active = true;
					frontier.add(s);
				}
			}
		}
		for (CreepSource s : sources.values()) {
			if (s.active) s.radius = Math.min(s.building.type.creepRadius, s.radius + 0.35);
			else s.radius = Math.max(0, s.radius - 0.5);
		}

		// --- spread
		for (CreepSource s : sources.values()) {
			if (!s.active || s.radius < 1) continue;
			for (int i = 0; i < 10; i++) {
				double ang = random.nextDouble() * Math.PI * 2;
				double r = Math.sqrt(random.nextDouble()) * s.radius;
				int x = (int) Math.floor(s.building.centerX() + Math.cos(ang) * r);
				int z = (int) Math.floor(s.building.centerZ() + Math.sin(ang) * r);
				tryCreep(level, x, z);
			}
		}

		// --- recede: creep outside every active circle, or inside light, burns away
		int checks = Math.min(creepKeys.size(), 60);
		for (int i = 0; i < checks && !creepKeys.isEmpty(); i++) {
			int idx = random.nextInt(creepKeys.size());
			long k = creepKeys.get(idx);
			int x = (int) (k >> 32);
			int z = (int) k;
			boolean covered = false;
			for (CreepSource s : sources.values()) {
				if (s.radius <= 0) continue;
				double dx = x + 0.5 - s.building.centerX(), dz = z + 0.5 - s.building.centerZ();
				if (dx * dx + dz * dz <= s.radius * s.radius) {
					covered = true;
					break;
				}
			}
			boolean lit = isLit(x + 0.5, z + 0.5);
			if (!covered || lit || isSuppressed(x + 0.5, z + 0.5)) {
				revert(level, x, z, idx);
				if (lit && random.nextInt(3) == 0) {
					Fx.burst(level, ParticleTypes.WHITE_SMOKE, x + 0.5, creepY(x, z) + 1.1, z + 0.5, 2, 0.2, 0.01);
				}
			}
		}
	}

	private int creepY(int x, int z) {
		CreepCell c = creep.get(key(x, z));
		return c == null ? match.surfaceY(x, z) : c.y();
	}

	private void tryCreep(ServerLevel level, int x, int z) {
		if (!match.inArena(x, z)) return;
		long k = key(x, z);
		if (creep.containsKey(k)) return;
		if (isLit(x + 0.5, z + 0.5)) return;
		if (isSuppressed(x + 0.5, z + 0.5)) return;
		if (match.isProtectedColumn(x, z)) return;
		int y = match.groundBlockY(x, z);
		BlockPos pos = new BlockPos(x, y, z);
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || !state.getFluidState().isEmpty()) return;
		if (state.is(Blocks.SCULK) || state.hasBlockEntity()) return;
		creep.put(k, new CreepCell(y, state));
		creepKeys.add(k);
		level.setBlock(pos, Blocks.SCULK.defaultBlockState(), 3);
		BlockPos above = pos.above();
		BlockState aboveState = level.getBlockState(above);
		if (!aboveState.isAir() && aboveState.canBeReplaced() && aboveState.getFluidState().isEmpty()) {
			level.setBlock(above, Blocks.AIR.defaultBlockState(), 3);
		}
		if (random.nextInt(6) == 0) Fx.burst(level, ParticleTypes.SCULK_SOUL, x + 0.5, y + 1.2, z + 0.5, 1, 0.1, 0.02);
	}

	private void revert(ServerLevel level, int x, int z, int listIndex) {
		long k = key(x, z);
		CreepCell cell = creep.remove(k);
		int last = creepKeys.size() - 1;
		creepKeys.set(listIndex, creepKeys.get(last));
		creepKeys.remove(last);
		if (cell == null) return;
		BlockPos pos = new BlockPos(x, cell.y(), z);
		if (level.getBlockState(pos).is(Blocks.SCULK)) {
			level.setBlock(pos, cell.original(), 3);
		}
	}

	/** Puts every block back the way it was (used when the match ends). */
	public void clearAll() {
		ServerLevel level = match.level;
		for (Map.Entry<Long, CreepCell> e : creep.entrySet()) {
			long k = e.getKey();
			BlockPos pos = new BlockPos((int) (k >> 32), e.getValue().y(), (int) k);
			if (level.getBlockState(pos).is(Blocks.SCULK)) level.setBlock(pos, e.getValue().original(), 3);
		}
		creep.clear();
		creepKeys.clear();
	}

	/** Forget creep cells inside a building footprint (the building replaced those blocks). */
	public void forgetArea(int minX, int minZ, int maxX, int maxZ) {
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				long k = key(x, z);
				if (creep.remove(k) != null) creepKeys.remove(Long.valueOf(k));
			}
		}
	}

	public double sourceRadius(Building b) {
		CreepSource s = sources.get(b);
		return s == null ? 0 : s.radius;
	}
}
