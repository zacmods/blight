package com.lightvsblight.game;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The ground the sides claim. Creep (the Blight) is real sculk laid over the terrain, netherrack (the Nether, v0.16)
 * real netherrack; we remember what was underneath so either can recede. Neither spreads over the other.
 * Light zones (powered Hearth lights, Nether braziers: fire is light) stop creep and burn it back; wet zones (Hearth
 * Wells, the Rainstorm) do the same to netherrack.
 */
public class Territory {
	public record CreepCell(int y, BlockState original, Side owner) {}

	/** A circle that is spreading ground. Radius grows while it is connected to its yard and shrinks when cut off. */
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

	/** Rainstorm (Hearth power): a circle of rain until a tick. */
	public record RainZone(double x, double z, double radius, int untilTick) {}

	private final Match match;
	private final Map<Long, CreepCell> creep = new HashMap<>();
	private final List<Long> creepKeys = new ArrayList<>();
	private final EnumMap<Side, Integer> counts = new EnumMap<>(Side.class);
	private final Map<Building, CreepSource> sources = new HashMap<>();
	private final List<LightZone> lights = new ArrayList<>();
	/** The Hearth's own light (its lit buildings and the villages it holds): its home ground. */
	private final List<LightZone> hearthLights = new ArrayList<>();
	/** Duel test only: light circles laid by hand (Duels), counted as the Hearth's. */
	public final List<LightZone> testLights = new ArrayList<>();
	private final List<LightZone> wets = new ArrayList<>();
	public final List<DarkZone> darkZones = new ArrayList<>();
	public final List<RainZone> rainZones = new ArrayList<>();
	private final RandomSource random = RandomSource.create();

	public Territory(Match match) {
		this.match = match;
	}

	public static long key(int x, int z) {
		return ((long) x << 32) | (z & 0xFFFFFFFFL);
	}

	/** The block a side's ground is made of. */
	public static Block groundBlock(Side side) {
		return side == Side.NETHER ? Blocks.NETHERRACK : Blocks.SCULK;
	}

	/** Blight creep here. */
	public boolean isCreep(int x, int z) {
		CreepCell c = creep.get(key(x, z));
		return c != null && c.owner() == Side.BLIGHT;
	}

	/** Nether netherrack here. */
	public boolean isRack(int x, int z) {
		CreepCell c = creep.get(key(x, z));
		return c != null && c.owner() == Side.NETHER;
	}

	/** The side's own ground (creep or netherrack). */
	public boolean isGround(Side side, int x, int z) {
		CreepCell c = creep.get(key(x, z));
		return c != null && c.owner() == side;
	}

	/** Blight creep cells (the creep income counts these). */
	public int creepCount() {
		return counts.getOrDefault(Side.BLIGHT, 0);
	}

	public int groundCount(Side side) {
		return counts.getOrDefault(side, 0);
	}

	/** True while a connected node's ground is still well short of its full size. */
	public boolean stillSpreading(Faction f) {
		for (CreepSource s : sources.values()) {
			if (s.active && s.building.faction == f && !s.building.type.isConstructionYard()
					&& s.radius < s.building.type.creepRadius * 0.75) return true;
		}
		return false;
	}

	/** Light holds creep back here and weakens the Blight: Hearth lights, and (v0.20) the Rainstorm, which washes the creep away. */
	public boolean isLit(double x, double z) {
		return inAny(lights, x, z) || isRaining(x, z);
	}

	/** In the Hearth's own light (its lanterns, Town Hall, held villages) or its called rain: the Hearth's home ground. */
	public boolean isHearthLit(double x, double z) {
		return inAny(hearthLights, x, z) || isRaining(x, z);
	}

	/** Water holds netherrack back here (a Well or the Rainstorm). */
	public boolean isWet(double x, double z) {
		if (inAny(wets, x, z)) return true;
		return isRaining(x, z);
	}

	public boolean isRaining(double x, double z) {
		for (RainZone r : rainZones) {
			double dx = x - r.x(), dz = z - r.z();
			if (dx * dx + dz * dz <= r.radius() * r.radius()) return true;
		}
		return false;
	}

	private static boolean inAny(List<LightZone> zones, double x, double z) {
		for (LightZone l : zones) {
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

	/** Ground can't live on a dormant Starshard field. */
	public boolean isSuppressed(double x, double z) {
		for (StarshardField f : match.fields) {
			if (!f.isDormant(match.tick)) continue;
			double dx = x - (f.core.getX() + 0.5), dz = z - (f.core.getZ() + 0.5);
			if (dx * dx + dz * dz <= StarshardField.DORMANT_RADIUS * StarshardField.DORMANT_RADIUS) return true;
		}
		return false;
	}

	/** Blight: inside one of its active creep circles. */
	public boolean isFedByCreep(double x, double z) {
		Faction blight = match.faction(Side.BLIGHT);
		return blight != null && isFed(blight, x, z);
	}

	/** Inside one of the faction's active ground circles (its buildings there are fed). */
	public boolean isFed(Faction f, double x, double z) {
		for (CreepSource s : sources.values()) {
			if (!s.active || s.building.faction != f) continue;
			double dx = x - s.building.centerX(), dz = z - s.building.centerZ();
			if (dx * dx + dz * dz <= (s.radius + 1) * (s.radius + 1)) return true;
		}
		return false;
	}

	/** Called every 10 ticks. */
	public void tick(int tick) {
		ServerLevel level = match.level;
		darkZones.removeIf(d -> d.untilTick() < tick);
		rainZones.removeIf(r -> r.untilTick() < tick);

		// --- light zones from powered Hearth lights and Nether braziers; wet zones from Hearth Wells
		lights.clear();
		hearthLights.clear();
		wets.clear();
		lights.addAll(testLights);
		hearthLights.addAll(testLights);
		for (Building b : match.buildings) {
			if (!b.complete || !b.active || b.destroyed) continue;
			if (b.type.lightRadius > 0 && !isDarkened(b.centerX(), b.centerZ())) {
				LightZone z = new LightZone(b.centerX(), b.centerZ(), match.lightRadius(b));
				lights.add(z);
				if (b.faction.side == Side.HEARTH) hearthLights.add(z);
			}
			if (b.type.wetRadius() > 0) wets.add(new LightZone(b.centerX(), b.centerZ(), b.type.wetRadius()));
		}
		// a village the Hearth holds keeps the creep away
		for (Sites.Site s : match.sites.list) {
			if (s.kind == Sites.Kind.VILLAGE && s.owner == Side.HEARTH) {
				LightZone z = new LightZone(s.center.getX() + 0.5, s.center.getZ() + 0.5, 12);
				lights.add(z);
				hearthLights.add(z);
			}
		}

		// --- ground sources: connected to their yard through a chain of overlapping circles of the same faction
		sources.keySet().removeIf(b -> b.destroyed);
		for (Building b : match.buildings) {
			if ((b.type.creepRadius > 0 || isAnchor(b)) && !b.destroyed && b.complete) sources.computeIfAbsent(b, CreepSource::new);
		}
		List<CreepSource> frontier = new ArrayList<>();
		for (CreepSource s : sources.values()) {
			// yards, and every Nether building (each holds its own patch of netherrack), are always fed
			s.active = s.building.type.isConstructionYard() || isAnchor(s.building) || s.building.breachUntil >= 0;
			if (s.active) frontier.add(s);
		}
		while (!frontier.isEmpty()) {
			CreepSource cur = frontier.remove(frontier.size() - 1);
			for (CreepSource s : sources.values()) {
				if (s.active || s.building.faction != cur.building.faction) continue;
				double dx = s.building.centerX() - cur.building.centerX();
				double dz = s.building.centerZ() - cur.building.centerZ();
				if (Math.sqrt(dx * dx + dz * dz) <= cur.radius + 6) {
					s.active = true;
					frontier.add(s);
				}
			}
		}
		for (CreepSource s : sources.values()) {
			boolean rot = s.building.faction.research.contains(Research.CREEPING_ROT);
			if (s.active) s.radius = Math.min(fullRadius(s.building), s.radius + (rot ? 0.46 : 0.35));
			else s.radius = Math.max(0, s.radius - 0.5);
		}

		// --- spread
		for (CreepSource s : sources.values()) {
			if (!s.active || s.radius < 1) continue;
			Side side = s.building.faction.side;
			for (int i = 0; i < (apron(s.building) ? 24 : 10); i++) {
				double ang = random.nextDouble() * Math.PI * 2;
				// half of a Tap's creep comes up round the Meteor Core: its roots run into the field, wherever it stands
				Root root = i % 2 == 0 ? rootOf(s) : null;
				double r = Math.sqrt(random.nextDouble()) * (root != null ? root.r() : s.radius);
				int x = (int) Math.floor((root != null ? root.x() : s.building.centerX()) + Math.cos(ang) * r);
				int z = (int) Math.floor((root != null ? root.z() : s.building.centerZ()) + Math.sin(ang) * r);
				tryCreep(level, x, z, side);
			}
		}

		// --- recede: ground outside every active circle of its side, or held back (light for creep, water for netherrack)
		int checks = Math.min(creepKeys.size(), 80);
		for (int i = 0; i < checks && !creepKeys.isEmpty(); i++) {
			int idx = random.nextInt(creepKeys.size());
			long k = creepKeys.get(idx);
			int x = (int) (k >> 32);
			int z = (int) k;
			CreepCell cell = creep.get(k);
			if (cell == null) continue;
			boolean covered = false;
			for (CreepSource s : sources.values()) {
				if (s.radius <= 0 || s.building.faction.side != cell.owner()) continue;
				double dx = x + 0.5 - s.building.centerX(), dz = z + 0.5 - s.building.centerZ();
				if (dx * dx + dz * dz <= s.radius * s.radius) {
					covered = true;
					break;
				}
				Root root = rootOf(s);
				if (root != null) {
					double rx = x + 0.5 - root.x(), rz = z + 0.5 - root.z(), rr = root.r();
					if (rx * rx + rz * rz <= rr * rr) {
						covered = true;
						break;
					}
				}
			}
			boolean held = cell.owner() == Side.NETHER ? isWet(x + 0.5, z + 0.5) : isLit(x + 0.5, z + 0.5);
			if (!covered || held || isSuppressed(x + 0.5, z + 0.5)) {
				revert(level, x, z, idx);
				if (held && random.nextInt(3) == 0) {
					Fx.burst(level, cell.owner() == Side.NETHER ? ParticleTypes.CLOUD : ParticleTypes.WHITE_SMOKE, x + 0.5, cell.y() + 1.1, z + 0.5, 2, 0.2, 0.01);
				}
			}
		}
		// netherrack smoulders
		if (groundCount(Side.NETHER) > 0) {
			for (int i = 0; i < 3; i++) {
				long k = creepKeys.get(random.nextInt(creepKeys.size()));
				CreepCell c = creep.get(k);
				if (c != null && c.owner() == Side.NETHER) {
					Fx.burst(level, random.nextInt(4) == 0 ? ParticleTypes.LAVA : ParticleTypes.SMALL_FLAME, (int) (k >> 32) + 0.5, c.y() + 1.05, (int) k + 0.5, 1, 0.3, 0.01);
				}
			}
		}
	}

	/** A Tap roots this far round its Meteor Core (lab knob tap.roots: 0 = only round the Tap itself, before v0.28). */
	private static final double ROOT_RADIUS = Tune.f("tap.roots", 8f);

	/** A second circle of ground belonging to a building. */
	private record Root(double x, double z, double r) {}

	private static boolean apron(Building b) {
		return APRON > 0 && (b.type == BuildingType.BASTION || b.type == BuildingType.HOGLIN_PEN);
	}

	private Root rootOf(CreepSource s) {
		Building b = s.building;
		if (apron(b)) return new Root(b.door().x, b.door().z + 3.5, Math.min(s.radius + 2, APRON));
		if (ROOT_RADIUS <= 0 || b.type != BuildingType.TAP) return null;
		StarshardField field = match.tapField(b);
		return field == null ? null : new Root(field.core.getX() + 0.5, field.core.getZ() + 0.5, Math.min(s.radius, ROOT_RADIUS));
	}

	private void tryCreep(ServerLevel level, int x, int z, Side side) {
		if (!match.inArena(x, z)) return;
		long k = key(x, z);
		if (creep.containsKey(k)) return; // neither ground spreads over the other
		if (side == Side.NETHER ? isWet(x + 0.5, z + 0.5) : isLit(x + 0.5, z + 0.5)) return;
		if (isSuppressed(x + 0.5, z + 0.5)) return;
		if (match.isProtectedColumn(x, z)) return;
		int y = match.groundBlockY(x, z);
		BlockPos pos = new BlockPos(x, y, z);
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || !state.getFluidState().isEmpty()) return;
		Block block = groundBlock(side);
		if (state.is(Blocks.SCULK) || state.is(Blocks.NETHERRACK) || state.hasBlockEntity()) return;
		creep.put(k, new CreepCell(y, state, side));
		creepKeys.add(k);
		counts.merge(side, 1, Integer::sum);
		level.setBlock(pos, block.defaultBlockState(), 3);
		BlockPos above = pos.above();
		BlockState aboveState = level.getBlockState(above);
		if (!aboveState.isAir() && aboveState.canBeReplaced() && aboveState.getFluidState().isEmpty()) {
			level.setBlock(above, Blocks.AIR.defaultBlockState(), 3);
		}
		if (random.nextInt(6) == 0) {
			Fx.burst(level, side == Side.NETHER ? ParticleTypes.FLAME : ParticleTypes.SCULK_SOUL, x + 0.5, y + 1.2, z + 0.5, 1, 0.1, 0.02);
		}
	}

	private void revert(ServerLevel level, int x, int z, int listIndex) {
		long k = key(x, z);
		CreepCell cell = creep.remove(k);
		int last = creepKeys.size() - 1;
		creepKeys.set(listIndex, creepKeys.get(last));
		creepKeys.remove(last);
		if (cell == null) return;
		counts.merge(cell.owner(), -1, Integer::sum);
		BlockPos pos = new BlockPos(x, cell.y(), z);
		if (level.getBlockState(pos).is(groundBlock(cell.owner()))) {
			level.setBlock(pos, cell.original(), 3);
		}
	}

	/** Puts every block back the way it was (used when the match ends). */
	public void clearAll() {
		ServerLevel level = match.level;
		for (Map.Entry<Long, CreepCell> e : creep.entrySet()) {
			long k = e.getKey();
			BlockPos pos = new BlockPos((int) (k >> 32), e.getValue().y(), (int) k);
			if (level.getBlockState(pos).is(groundBlock(e.getValue().owner()))) level.setBlock(pos, e.getValue().original(), 3);
		}
		creep.clear();
		creepKeys.clear();
		counts.clear();
	}

	/** Forget ground cells inside a building footprint (the building replaced those blocks). */
	public void forgetArea(int minX, int minZ, int maxX, int maxZ) {
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				long k = key(x, z);
				CreepCell c = creep.remove(k);
				if (c != null) {
					creepKeys.remove(Long.valueOf(k));
					counts.merge(c.owner(), -1, Integer::sum);
				}
			}
		}
	}

	/** A Nether building that isn't a portal: it keeps a small patch of netherrack under and around itself. */
	public static boolean isAnchor(Building b) {
		return b.faction.side == Side.NETHER && b.type.creepRadius == 0 && !b.type.isWall();
	}

	/** How far a Gilded building's own netherrack reaches past its walls (2 until v0.37). */
	private static final double RACK_MARGIN = Tune.f("rack.margin", 4f);
	/** The apron: netherrack in front of the buildings whose units turn off it, from the door past the rally point (0 = none, before v0.37). */
	private static final double APRON = Tune.f("rack.apron", 7f);

	/** How far a source's ground reaches when fully grown. */
	private static double fullRadius(Building b) {
		if (isAnchor(b)) return Math.max(b.type.sizeX, b.type.sizeZ) / 2.0 + RACK_MARGIN;
		double r = b.type.creepRadius;
		if (b.type == BuildingType.HEART_NODE && b.faction.research.contains(Research.CREEPING_ROT)) r += 2;
		return r;
	}

	public double sourceRadius(Building b) {
		CreepSource s = sources.get(b);
		return s == null ? 0 : s.radius;
	}
}
