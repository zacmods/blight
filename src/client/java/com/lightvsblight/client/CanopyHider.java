package com.lightvsblight.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import com.lightvsblight.net.MatchView;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * See-through canopy for the commander view. Leaves that stand between the camera and your units, buildings or
 * cursor are removed on this client only (the server world is untouched) and put back once they're out of the way.
 * V cycles: AUTO (only what's in the way) / ALL (every leaf near the camera) / OFF.
 */
public final class CanopyHider {
	private CanopyHider() {}

	public enum Mode { AUTO, ALL, OFF }

	public static Mode mode = Mode.AUTO;
	private static final Map<Long, BlockState> hidden = new HashMap<>();
	/** When each hidden leaf was last in the way (ms). Leaves only come back after being clear of every sight line for a while. */
	private static final Map<Long, Long> lastWanted = new HashMap<>();
	private static final long LINGER_MS = 3000;
	private static final int FLAGS = 2 | 16; // tell the renderer, skip neighbour shape updates
	private static final int MAX_CHANGES = 600;

	public static void cycle() {
		mode = Mode.values()[(mode.ordinal() + 1) % Mode.values().length];
		ClientMatch.announce("See-through trees: " + switch (mode) {
			case AUTO -> "only when in the way";
			case ALL -> "all trees near the camera";
			case OFF -> "off";
		});
		if (mode == Mode.OFF) restoreAll();
	}

	/** Called every few client ticks while the commander view is open. */
	public static void update(Minecraft mc, CommanderCamera.Basis basis, Vec3 cursor) {
		ClientLevel level = mc.level;
		MatchView view = ClientMatch.view;
		if (level == null || basis == null || view == null || mode == Mode.OFF) return;
		Set<Long> wanted = new HashSet<>();
		Vec3 eye = basis.eye();
		BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();

		if (mode == Mode.ALL) {
			int r = 36;
			int cx = (int) Math.floor(CommanderCamera.focusX), cz = (int) Math.floor(CommanderCamera.focusZ);
			int y0 = view.baseY - 20, y1 = view.baseY + 40;
			for (int x = cx - r; x <= cx + r && wanted.size() < 20000; x++) {
				for (int z = cz - r; z <= cz + r; z++) {
					for (int y = y0; y <= y1; y++) {
						m.set(x, y, z);
						if (isLeaf(level, m)) wanted.add(m.asLong());
					}
				}
			}
		} else {
			// Rays from each thing we care about back to the camera.
			for (MatchView.UnitEntry u : view.units) {
				Entity e = level.getEntity(u.entityId());
				if (e != null) clearRay(level, eye, e.position().add(0, e.getBbHeight() * 0.6, 0), wanted, m);
			}
			for (MatchView.BuildingEntry b : view.buildings) {
				clearRay(level, eye, new Vec3(b.centerX(), b.minY() + 1.5, b.centerZ()), wanted, m);
				clearRay(level, eye, new Vec3(b.centerX(), b.maxY() + 0.5, b.centerZ()), wanted, m);
			}
			for (MatchView.FieldEntry f : view.fields) {
				clearRay(level, eye, new Vec3(f.x() + 0.5, f.y() + 1.5, f.z() + 0.5), wanted, m);
			}
			if (cursor != null) clearRay(level, eye, cursor.add(0, 0.5, 0), wanted, m);
		}

		long now = System.currentTimeMillis();
		for (long k : wanted) lastWanted.put(k, now);

		// Put back leaves that have been out of the way for a few seconds (no flicker as units walk about).
		int changes = 0;
		Iterator<Map.Entry<Long, BlockState>> it = hidden.entrySet().iterator();
		while (it.hasNext() && changes < MAX_CHANGES) {
			Map.Entry<Long, BlockState> e = it.next();
			Long seen = lastWanted.get(e.getKey());
			if (seen != null && now - seen < LINGER_MS) continue;
			restore(level, view, e.getKey(), e.getValue());
			lastWanted.remove(e.getKey());
			it.remove();
			changes++;
		}
		// Hide the new ones.
		for (long key : wanted) {
			if (changes >= MAX_CHANGES) break;
			if (hidden.containsKey(key)) continue;
			BlockPos p = BlockPos.of(key);
			BlockState s = level.getBlockState(p);
			if (!s.is(BlockTags.LEAVES)) continue;
			hidden.put(key, s);
			level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
			changes++;
		}
	}

	private static boolean isLeaf(ClientLevel level, BlockPos p) {
		return level.getBlockState(p).is(BlockTags.LEAVES);
	}

	/**
	 * Collect the leaves along the line from target to eye: a fully cleared core one block around the line, then a
	 * checkerboard-thinned ring around that, so the hole fades out at its edges instead of ending in a hard wall.
	 */
	private static void clearRay(ClientLevel level, Vec3 eye, Vec3 target, Set<Long> out, BlockPos.MutableBlockPos m) {
		Vec3 d = eye.subtract(target);
		double len = d.length();
		if (len < 1 || len > 160) return;
		Vec3 step = d.scale(0.5 / len);
		Vec3 p = target;
		int n = (int) (len / 0.5);
		for (int i = 0; i < n && out.size() < 8000; i++) {
			p = p.add(step);
			if (p.y > target.y + 40) break; // canopies don't go that high above the ground
			int x = (int) Math.floor(p.x), y = (int) Math.floor(p.y), z = (int) Math.floor(p.z);
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					boolean core = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
					if (!core && ((x + dx + y + z + dz) & 1) != 0) continue;
					m.set(x + dx, y, z + dz);
					if (isLeaf(level, m)) out.add(m.asLong());
				}
			}
		}
	}

	private static void restore(ClientLevel level, MatchView view, long key, BlockState original) {
		BlockPos p = BlockPos.of(key);
		if (!level.getBlockState(p).isAir()) return; // the server changed it meanwhile
		if (view != null) {
			// Building sites clear trees on the server; never resurrect leaves there.
			for (MatchView.BuildingEntry b : view.buildings) {
				if (p.getX() >= b.minX() - 1 && p.getX() <= b.maxX() + 1 && p.getZ() >= b.minZ() - 1 && p.getZ() <= b.maxZ() + 1
						&& p.getY() >= b.minY() && p.getY() <= b.maxY() + 6) return;
			}
		}
		level.setBlock(p, original, FLAGS);
	}

	/** Put every hidden leaf back (leaving the commander view, the match, or the world). */
	public static void restoreAll() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) {
			for (Map.Entry<Long, BlockState> e : hidden.entrySet()) restore(mc.level, ClientMatch.view, e.getKey(), e.getValue());
		}
		hidden.clear();
		lastWanted.clear();
	}

	public static boolean hasHidden() {
		return !hidden.isEmpty();
	}

	/** Forget everything without touching the world (it's being unloaded anyway). */
	public static void forget() {
		hidden.clear();
		lastWanted.clear();
	}
}
