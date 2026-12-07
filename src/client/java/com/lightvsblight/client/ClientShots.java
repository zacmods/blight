package com.lightvsblight.client;

import java.util.ArrayList;
import java.util.List;

import com.lightvsblight.LightVsBlight;
import com.lightvsblight.game.BuildingType;
import com.lightvsblight.game.Side;
import com.lightvsblight.net.MatchView;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Screenshot run (CI only, -Dlvb.clienttest=true). Points the commander camera at a series of scenes on the
 * match clock and logs "LVB SHOT name" once each scene has settled; the CI script grabs the X display then.
 */
public final class ClientShots {
	private ClientShots() {}

	public static final boolean ENABLED = Boolean.getBoolean("lvb.clienttest");

	private interface Aim {
		/** Sets the camera; returns false when there's nothing to look at. */
		boolean aim(Minecraft mc, MatchView v);
	}

	private record Scene(int atSecond, String name, Aim aim, int settleTicks) {}

	private static final List<Scene> SCENES = new ArrayList<>();
	private static int next;
	private static int waitTicks = -1;
	private static String pendingName;
	private static String lastScreen = "";
	private static int ticks;
	private static boolean done;

	static {
		SCENES.add(new Scene(4, "01_base_start", (mc, v) -> base(v, true, 40, 0), 60));
		SCENES.add(new Scene(10, "02_field_close", (mc, v) -> field(v, 26), 60));
		SCENES.add(new Scene(16, "03_overview_max_zoom", (mc, v) -> at(v.arenaMinX + v.arenaSize / 2.0, v.arenaMinZ + v.arenaSize / 2.0, 70, 0), 80));
		SCENES.add(new Scene(24, "04_blight_base", (mc, v) -> base(v, false, 40, 0), 60));
		SCENES.add(new Scene(34, "05_forest_a", (mc, v) -> forest(mc, v, 0), 80));
		SCENES.add(new Scene(39, "05_forest_b", (mc, v) -> true, 20)); // same spot: should look identical
		SCENES.add(new Scene(41, "05_forest_c", (mc, v) -> true, 7));
		SCENES.add(new Scene(44, "05_forest_pan1", (mc, v) -> forest(mc, v, 3), 6));
		SCENES.add(new Scene(46, "05_forest_pan2", (mc, v) -> forest(mc, v, 6), 6));
		SCENES.add(new Scene(48, "05_forest_pan3", (mc, v) -> forest(mc, v, 9), 6));
		SCENES.add(new Scene(110, "06_base_2min", (mc, v) -> base(v, true, 40, 0), 60));
		SCENES.add(new Scene(130, "07_harvest", (mc, v) -> field(v, 22), 60));
		SCENES.add(new Scene(165, "08_battle", (mc, v) -> battle(mc, v, 26), 40));
		SCENES.add(new Scene(185, "09_blight_base_3min", (mc, v) -> base(v, false, 36, 0), 60));
		SCENES.add(new Scene(212, "10_night_base", (mc, v) -> base(v, true, 40, 0), 60));
		SCENES.add(new Scene(225, "11_night_battle", (mc, v) -> battle(mc, v, 26), 40));
		SCENES.add(new Scene(240, "12_rotated", (mc, v) -> base(v, true, 34, 1), 60));
		SCENES.add(new Scene(275, "13_final_base", (mc, v) -> base(v, true, 40, 0), 60));
		SCENES.add(new Scene(285, "14_final_battle", (mc, v) -> battle(mc, v, 24), 40));
	}

	public static void tick(Minecraft mc) {
		if (!ENABLED || done) return;
		ticks++;
		String screen = mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getSimpleName();
		if (!screen.equals(lastScreen)) {
			LightVsBlight.LOGGER.info("LVB SHOTS: screen is now {}", screen);
			lastScreen = screen;
		}
		if (ticks == 20 * 60 * 4 && ClientMatch.view == null) {
			LightVsBlight.LOGGER.info("LVB SHOT 00_no_match_after_4min");
		}
		if (ticks > 20 * 60 * 14) {
			finish(mc, "timed out");
			return;
		}
		MatchView v = ClientMatch.view;
		if (v == null) return;
		if (!(mc.gui.screen() instanceof CommanderScreen) && ClientMatch.active) mc.gui.setScreen(new CommanderScreen());

		if (waitTicks >= 0) {
			if (waitTicks-- == 0) {
				LightVsBlight.LOGGER.info("LVB SHOT {}", pendingName);
				capture(mc, pendingName);
				pendingName = null;
			}
			return;
		}
		if (!"PLAYING".equals(v.phase)) return;
		if (next >= SCENES.size()) {
			// leave time for the last capture
			if (waitTicks < -40) finish(mc, "all scenes done");
			waitTicks--;
			return;
		}
		Scene s = SCENES.get(next);
		if (v.timeSeconds < s.atSecond()) return;
		next++;
		boolean ok;
		try {
			ok = s.aim().aim(mc, v);
		} catch (Throwable t) {
			LightVsBlight.LOGGER.warn("LVB SHOTS: scene {} failed", s.name(), t);
			ok = false;
		}
		if (!ok) {
			LightVsBlight.LOGGER.info("LVB SHOTS: nothing to show for {}", s.name());
			return;
		}
		LightVsBlight.LOGGER.info("LVB SHOTS: scene {} at {} {} height {}", s.name(), (int) CommanderCamera.focusX, (int) CommanderCamera.focusZ, (int) CommanderCamera.height);
		pendingName = s.name();
		waitTicks = s.settleTicks();
	}

	private static boolean apiLogged;

	/**
	 * Saves a screenshot through the game's own Screenshot class, found by reflection so this keeps working when its
	 * signature changes between versions: any File/Path, render target or window argument is filled from the
	 * Minecraft instance, a String gets the file name, and a Consumer swallows the chat message.
	 */
	private static void capture(Minecraft mc, String name) {
		try {
			Class<?> sc = Class.forName("net.minecraft.client.Screenshot");
			if (!apiLogged) {
				apiLogged = true;
				for (java.lang.reflect.Method m : sc.getDeclaredMethods()) LightVsBlight.LOGGER.info("LVB SHOTS api: {}", m);
			}
			java.lang.reflect.Method best = null;
			for (java.lang.reflect.Method m : sc.getMethods()) {
				if (!java.lang.reflect.Modifier.isStatic(m.getModifiers()) || !m.getName().equals("grab")) continue;
				boolean hasName = false;
				for (Class<?> t : m.getParameterTypes()) if (t == String.class) hasName = true;
				if (best == null || hasName) best = m;
			}
			if (best == null) {
				LightVsBlight.LOGGER.warn("LVB SHOTS: no Screenshot.grab method");
				return;
			}
			Class<?>[] types = best.getParameterTypes();
			Object[] args = new Object[types.length];
			for (int i = 0; i < types.length; i++) {
				Class<?> t = types[i];
				if (t == String.class) args[i] = name + ".png";
				else if (t == java.util.function.Consumer.class) args[i] = (java.util.function.Consumer<Object>) o -> LightVsBlight.LOGGER.info("LVB SHOTS saved {}: {}", name, o);
				else if (t == int.class) args[i] = 1;
				else args[i] = fromMinecraft(mc, t);
				if (args[i] == null && t.isPrimitive()) args[i] = false;
			}
			LightVsBlight.LOGGER.info("LVB SHOTS: calling {}", best);
			best.invoke(null, args);
		} catch (Throwable t) {
			LightVsBlight.LOGGER.warn("LVB SHOTS: capture failed", t);
		}
	}

	/** A field or no-argument method of Minecraft whose value fits the wanted type. */
	private static Object fromMinecraft(Minecraft mc, Class<?> type) throws Exception {
		if (type == java.io.File.class || type == java.nio.file.Path.class) {
			for (java.lang.reflect.Field f : Minecraft.class.getDeclaredFields()) {
				if (!f.getName().equals("gameDirectory")) continue;
				f.setAccessible(true);
				Object v = f.get(mc);
				if (type == java.nio.file.Path.class && v instanceof java.io.File file) return file.toPath();
				if (type == java.io.File.class && v instanceof java.nio.file.Path path) return path.toFile();
				return v;
			}
			return type == java.io.File.class ? new java.io.File(".") : java.nio.file.Path.of(".");
		}
		for (java.lang.reflect.Field f : Minecraft.class.getFields()) {
			if (type.isAssignableFrom(f.getType()) && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) return f.get(mc);
		}
		for (java.lang.reflect.Method m : Minecraft.class.getMethods()) {
			if (m.getParameterCount() == 0 && !java.lang.reflect.Modifier.isStatic(m.getModifiers()) && type.isAssignableFrom(m.getReturnType())
					&& m.getReturnType() != Object.class) {
				return m.invoke(mc);
			}
		}
		LightVsBlight.LOGGER.warn("LVB SHOTS: nothing in Minecraft fits {}", type);
		return null;
	}

	private static void finish(Minecraft mc, String why) {
		done = true;
		LightVsBlight.LOGGER.info("LVB SHOTS DONE: {}", why);
		mc.stop();
	}

	// ------------------------------------------------------------------ aiming

	private static boolean at(double x, double z, double height, int yaw) {
		CommanderCamera.focus(x, z);
		CommanderCamera.height = height;
		CommanderCamera.yawIndex = yaw;
		return true;
	}

	private static MatchView.BuildingEntry yard(MatchView v, boolean mine) {
		MatchView.BuildingEntry best = null;
		for (MatchView.BuildingEntry b : v.buildings) {
			if (ClientMatch.mine(b.side()) != mine) continue;
			BuildingType t = BuildingType.values()[b.type()];
			if (t == BuildingType.TOWN_HALL || t == BuildingType.HEART) return b;
			if (best == null) best = b;
		}
		return best;
	}

	private static boolean base(MatchView v, boolean mine, double height, int yaw) {
		MatchView.BuildingEntry b = yard(v, mine);
		if (b == null) return false;
		return at(b.centerX(), b.centerZ(), height, yaw);
	}

	private static boolean field(MatchView v, double height) {
		MatchView.BuildingEntry b = yard(v, true);
		if (b == null || v.fields.isEmpty()) return false;
		MatchView.FieldEntry best = null;
		double bd = Double.MAX_VALUE;
		for (MatchView.FieldEntry f : v.fields) {
			double d = Math.hypot(f.x() - b.centerX(), f.z() - b.centerZ());
			if (d < bd) {
				bd = d;
				best = f;
			}
		}
		return at(best.x() + 0.5, best.z() + 0.5, height, 0);
	}

	private static double[] forestSpot;

	/** The leafiest 12x12 patch within 48 blocks of the base, then pan east by {@code shift} blocks. */
	private static boolean forest(Minecraft mc, MatchView v, double shift) {
		if (forestSpot == null) {
			MatchView.BuildingEntry b = yard(v, true);
			if (b == null || mc.level == null) return false;
			int bx = (int) b.centerX(), bz = (int) b.centerZ();
			int best = -1;
			BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
			for (int cx = bx - 48; cx <= bx + 48; cx += 6) {
				for (int cz = bz - 48; cz <= bz + 48; cz += 6) {
					if (Math.hypot(cx - bx, cz - bz) < 14) continue;
					int leaves = 0;
					for (int x = cx - 6; x < cx + 6; x += 2) {
						for (int z = cz - 6; z < cz + 6; z += 2) {
							for (int y = v.baseY - 4; y < v.baseY + 22; y++) {
								if (mc.level.getBlockState(m.set(x, y, z)).is(BlockTags.LEAVES)) {
									leaves++;
									break;
								}
							}
						}
					}
					if (leaves > best) {
						best = leaves;
						forestSpot = new double[]{cx, cz};
					}
				}
			}
			LightVsBlight.LOGGER.info("LVB SHOTS: leafiest patch has {} of 36 columns with leaves", best);
			if (forestSpot == null) return false;
		}
		return at(forestSpot[0] + shift, forestSpot[1], 22, 0);
	}

	/** Midpoint of the closest pair of opposing units. */
	private static boolean battle(Minecraft mc, MatchView v, double height) {
		if (mc.level == null) return false;
		List<Entity> mine = new ArrayList<>(), theirs = new ArrayList<>();
		for (MatchView.UnitEntry u : v.units) {
			Entity e = mc.level.getEntity(u.entityId());
			if (e == null) continue;
			(ClientMatch.mine(u.side()) ? mine : theirs).add(e);
		}
		double bd = Double.MAX_VALUE;
		Vec3 spot = null;
		for (Entity a : mine) {
			for (Entity b : theirs) {
				double d = a.distanceToSqr(b);
				if (d < bd) {
					bd = d;
					spot = a.position().add(b.position()).scale(0.5);
				}
			}
		}
		if (spot == null) {
			// nobody fighting: look at the enemy base instead
			return base(v, false, height + 10, 0);
		}
		LightVsBlight.LOGGER.info("LVB SHOTS: closest enemies {} blocks apart ({} vs {} units visible)",
				(int) Math.sqrt(bd), mine.size(), theirs.size());
		return at(spot.x, spot.z, height, 0);
	}

	/** Keeps the camera still in screenshot runs (no mouse edge-scrolling). */
	public static boolean freezeEdgeScroll() {
		return ENABLED;
	}

	static Side side() {
		return ClientMatch.side;
	}
}
