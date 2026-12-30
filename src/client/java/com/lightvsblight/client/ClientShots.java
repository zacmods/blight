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

	/** stress.yml: only watches the middle of the map while Match.stress fills it, for the frame rate. */
	private static final boolean FPS_TEST = Boolean.getBoolean("lvb.fpstest");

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
		SCENES.add(new Scene(60, "05x_village", (mc, v) -> site(v, 0, 0, 30), 60));
		SCENES.add(new Scene(68, "05y_outpost", (mc, v) -> site(v, 1, 0, 32), 60));
		SCENES.add(new Scene(76, "05z_beast_den", (mc, v) -> site(v, 2, 0, 24), 50));
		SCENES.add(new Scene(110, "06_base_2min", (mc, v) -> base(v, true, 40, 0), 60));
		SCENES.add(new Scene(120, "06b_song_name", (mc, v) -> {
			com.lightvsblight.client.music.MusicDirector.announceSong("dead_reckoning"); // CI has no soundtrack
			return base(v, true, 40, 0);
		}, 30));
		SCENES.add(new Scene(130, "07_harvest", (mc, v) -> field(v, 22), 60));
		SCENES.add(new Scene(150, "08a_army_selected", (mc, v) -> selectArmy(mc, v, 24), 40));
		SCENES.add(new Scene(158, "08b_town_hall_selected", (mc, v) -> {
			ClientMatch.selectedUnits.clear();
			MatchView.BuildingEntry b = yard(v, true);
			if (b == null) return false;
			ClientMatch.selectedBuilding = b.id();
			return at(b.centerX(), b.centerZ(), 30, 0);
		}, 40));
		SCENES.add(new Scene(161, "08c_hover_upgrade", (mc, v) -> hover("action0"), 10));
		SCENES.add(new Scene(163, "08d_hover_menu", (mc, v) -> hover("LANTERN_TOWER"), 10));
		SCENES.add(new Scene(165, "08_battle", (mc, v) -> {
			hover = null;
			ClientMatch.selectedBuilding = -1;
			return battle(mc, v, 26);
		}, 40));
		SCENES.add(new Scene(185, "09_blight_base_3min", (mc, v) -> base(v, false, 36, 0), 60));
		SCENES.add(new Scene(212, "10_night_base", (mc, v) -> base(v, true, 40, 0), 60));
		SCENES.add(new Scene(225, "11_night_battle", (mc, v) -> battle(mc, v, 26), 40));
		SCENES.add(new Scene(240, "12_rotated", (mc, v) -> base(v, true, 34, 1), 60));
		SCENES.add(new Scene(246, "12b_graveyard", (mc, v) -> select(v, BuildingType.GRAVEYARD, 26), 40));
		SCENES.add(new Scene(249, "12c_tap", (mc, v) -> select(v, BuildingType.TAP, 26), 40));
		SCENES.add(new Scene(249, "12c_hover_research", (mc, v) -> hover("action1"), 10));
		SCENES.add(new Scene(252, "12d_bone_spire", (mc, v) -> {
			hover = null;
			return select(v, BuildingType.BONE_SPIRE, 24);
		}, 40));
		SCENES.add(new Scene(258, "12x_village_late", (mc, v) -> site(v, 0, 1, 30), 50));
		SCENES.add(new Scene(266, "12y_outpost_late", (mc, v) -> site(v, 1, 1, 32), 50));
		SCENES.add(new Scene(270, "12z_beast_den_a", (mc, v) -> site(v, 2, 0, 20), 40));
		SCENES.add(new Scene(273, "12z_beast_den_b", (mc, v) -> site(v, 2, 1, 20), 40));
		SCENES.add(new Scene(275, "13_final_base", (mc, v) -> base(v, true, 40, 0), 60));
		SCENES.add(new Scene(278, "13a_giant", (mc, v) -> {
			for (MatchView.UnitEntry u : v.units) {
				if (com.lightvsblight.game.UnitType.values()[u.type()] != com.lightvsblight.game.UnitType.GIANT) continue;
				Entity e = mc.level == null ? null : mc.level.getEntity(u.entityId());
				if (e == null) continue;
				ClientMatch.selectedBuilding = -1;
				ClientFog.reveal = true;
				return at(e.getX(), e.getZ(), 11, 0);
			}
			return false;
		}, 40));
		SCENES.add(new Scene(280, "13b_blight_final", (mc, v) -> base(v, false, 36, 0), 40));
		SCENES.add(new Scene(283, "13c_enemy_base_again", (mc, v) -> base(v, false, 28, 0), 30));
		SCENES.add(new Scene(285, "14_final_battle", (mc, v) -> battle(mc, v, 24), 40));
		SCENES.add(new Scene(287, "14b_units_tab", (mc, v) -> {
			if (mc.gui.screen() instanceof CommanderScreen cs) cs.showUnits(true);
			return true;
		}, 20));
		SCENES.add(new Scene(292, "15_options_panel", (mc, v) -> {
			if (mc.gui.screen() instanceof CommanderScreen cs) cs.showUnits(false);
			CommanderScreen.optionsOpen = true;
			return base(v, true, 40, 0);
		}, 30));
		SCENES.add(new Scene(298, "16_options_closed", (mc, v) -> {
			CommanderScreen.optionsOpen = false;
			return true;
		}, 10));
		SCENES.add(new Scene(302, "17_skirmish_setup", (mc, v) -> {
			mc.gui.setScreen(new SkirmishScreen());
			return true;
		}, 20));
		SCENES.add(new Scene(306, "18_back_to_commander", (mc, v) -> {
			mc.gui.setScreen(new CommanderScreen());
			return true;
		}, 10));
		// a small screen: the lists scroll, and tooltips stay off the buttons
		SCENES.add(new Scene(309, "19_small_structures", (mc, v) -> {
			resize(mc, 854, 480);
			MatchView.BuildingEntry b = yard(v, true);
			if (b != null) ClientMatch.selectedBuilding = b.id();
			return base(v, true, 40, 0);
		}, 40));
		SCENES.add(new Scene(312, "20_small_scrolled", (mc, v) -> {
			if (mc.gui.screen() instanceof CommanderScreen cs) cs.scrollList(99);
			return hover("WELL");
		}, 20));
		SCENES.add(new Scene(314, "21_small_units", (mc, v) -> {
			if (mc.gui.screen() instanceof CommanderScreen cs) cs.showUnits(true);
			return hover("action0");
		}, 20));
		SCENES.add(new Scene(318, "23_small_setup", (mc, v) -> {
			CommanderScreen.optionsOpen = false;
			mc.gui.setScreen(new SkirmishScreen());
			return true;
		}, 20));
		SCENES.add(SCENES.size() - 1, new Scene(316, "22_small_options", (mc, v) -> {
			hover = null;
			CommanderScreen.optionsOpen = true;
			return true;
		}, 20));
	}

	static {
		if (FPS_TEST) {
			SCENES.clear();
			SCENES.add(new Scene(20, "s0_before", (mc, v) -> middle(v), 20));
			for (int i = 0; i < 4; i++) SCENES.add(new Scene(75 + 90 * i, "s" + (i + 1) + "_pop" + new int[]{100, 150, 200, 300}[i], (mc, v) -> middle(v), 1300));
		}
	}

	private static boolean middle(MatchView v) {
		ClientFog.reveal = true;
		return at(v.arenaMinX + v.arenaSize / 2.0, v.arenaMinZ + v.arenaSize / 2.0, 40, 0);
	}

	/** The button (SpeedTest.spots) the pretend mouse is over, or null. */
	static String hover;

	private static boolean hover(String spot) {
		hover = spot;
		return true;
	}

	/** Resizes the window (by reflection: only the screenshot run uses it). */
	private static void resize(Minecraft mc, int w, int h) {
		Object window = mc.getWindow();
		for (java.lang.reflect.Method m : window.getClass().getMethods()) {
			if (m.getName().equals("setWindowed") && m.getParameterCount() == 2) {
				try {
					m.invoke(window, w, h);
					LightVsBlight.LOGGER.info("LVB SHOTS: window asked to be {}x{}", w, h);
				} catch (ReflectiveOperationException e) {
					LightVsBlight.LOGGER.warn("LVB SHOTS: could not resize", e);
				}
				return;
			}
		}
		LightVsBlight.LOGGER.warn("LVB SHOTS: no setWindowed; window methods: {}", java.util.Arrays.stream(window.getClass().getMethods())
				.map(java.lang.reflect.Method::getName).distinct().sorted().toList());
	}

	public static void tick(Minecraft mc) {
		if (!ENABLED || done) return;
		ticks++;
		tickRename(mc);
		// client frame rate, to catch rendering regressions (software Vulkan in CI: compare runs, not absolute numbers)
		if (ticks % 100 == 0) {
			LightVsBlight.LOGGER.info("LVB FPS {} at {}s (match {} s, {} units; in match: {}, hidden leaves: {}); commander view {} ms/frame, see-through trees {} ms/update",
					mc.getFps(), ticks / 20, ClientMatch.view == null ? 0 : ClientMatch.view.timeSeconds, ClientMatch.view == null ? 0 : ClientMatch.view.units.size(), ClientMatch.view != null, CanopyHider.hiddenCount(),
					String.format("%.2f", CommanderScreen.uiNanos / 1e6 / Math.max(1, CommanderScreen.uiFrames)),
					String.format("%.2f", CanopyHider.nanos / 1e6 / Math.max(1, CanopyHider.updates)));
			CommanderScreen.uiNanos = 0;
			CommanderScreen.uiFrames = 0;
			CanopyHider.nanos = 0;
			CanopyHider.updates = 0;
		}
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
		if (!(mc.gui.screen() instanceof CommanderScreen) && !(mc.gui.screen() instanceof SkirmishScreen) && ClientMatch.active) {
			mc.gui.setScreen(new CommanderScreen());
		}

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
		ClientFog.reveal = false;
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

	private static java.util.Set<String> before;
	private static String renameTo;
	private static int renameWait;

	private static java.io.File shotDir(Minecraft mc) {
		return new java.io.File(mc.gameDirectory, "screenshots");
	}

	/** Takes a screenshot the way F2 does; the file is renamed to the scene name once it appears. */
	static void capture(Minecraft mc, String name) {
		try {
			java.io.File dir = shotDir(mc);
			String[] list = dir.list();
			before = new java.util.HashSet<>(list == null ? java.util.List.of() : java.util.Arrays.asList(list));
			renameTo = name + ".png";
			renameWait = 100;
			net.minecraft.client.Screenshot.grab(mc, false);
		} catch (Throwable t) {
			LightVsBlight.LOGGER.warn("LVB SHOTS: capture failed", t);
		}
	}

	/** Called every tick: gives the newest screenshot its scene name. */
	static void tickRename(Minecraft mc) {
		if (renameTo == null) return;
		String[] list = shotDir(mc).list();
		if (list != null) {
			for (String f : list) {
				if (!before.contains(f) && f.endsWith(".png") && !f.equals(renameTo)) {
					java.io.File src = new java.io.File(shotDir(mc), f);
					if (src.length() == 0) continue; // still being written
					boolean ok = src.renameTo(new java.io.File(shotDir(mc), renameTo));
					LightVsBlight.LOGGER.info("LVB SHOTS saved {} as {} ({})", f, renameTo, ok ? "ok" : "rename failed");
					renameTo = null;
					return;
				}
			}
		}
		if (--renameWait <= 0) {
			LightVsBlight.LOGGER.warn("LVB SHOTS: no file appeared for {}", renameTo);
			renameTo = null;
		}
	}

	private static void finish(Minecraft mc, String why) {
		done = true;
		LightVsBlight.LOGGER.info("LVB SHOTS DONE: {}", why);
		mc.stop();
	}

	// ------------------------------------------------------------------ aiming

	/** The n-th site of a kind (0 village, 1 outpost, 2 den), seen from a little south of it. */
	private static boolean site(MatchView v, int kind, int n, double height) {
		int seen = 0;
		for (MatchView.SiteEntry s : v.sites) {
			if (s.kind() != kind) continue;
			if (seen++ == n) {
				ClientFog.reveal = true; // these scenes are about how the site looks
				return at(s.x() + 0.5, s.z() + 4.5, height, 0);
			}
		}
		return false;
	}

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
			if (t.isConstructionYard()) return b;
			if (best == null) best = b;
		}
		return best;
	}

	/** Selects one of the player's buildings of a type and looks at it. */
	private static boolean select(MatchView v, BuildingType type, double height) {
		for (MatchView.BuildingEntry b : v.buildings) {
			if (!ClientMatch.mine(b.side()) || BuildingType.values()[b.type()] != type) continue;
			ClientMatch.selectedUnits.clear();
			ClientMatch.selectedBuilding = b.id();
			return at(b.centerX(), b.centerZ(), height, 0);
		}
		return false;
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
			for (int cx = bx - 96; cx <= bx + 96; cx += 6) {
				for (int cz = bz - 96; cz <= bz + 96; cz += 6) {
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

	/** Selects every fighting unit of ours and looks at them. */
	private static boolean selectArmy(Minecraft mc, MatchView v, double height) {
		if (mc.level == null) return false;
		ClientMatch.selectedUnits.clear();
		ClientMatch.selectedBuilding = -1;
		double x = 0, z = 0;
		int n = 0;
		for (MatchView.UnitEntry u : v.units) {
			if (!ClientMatch.mine(u.side())) continue;
			com.lightvsblight.game.UnitType t = com.lightvsblight.game.UnitType.values()[u.type()];
			if (t.role == com.lightvsblight.game.UnitType.Role.HARVESTER || t.role == com.lightvsblight.game.UnitType.Role.DEPLOYER) continue;
			Entity e = mc.level.getEntity(u.entityId());
			if (e == null) continue;
			ClientMatch.selectedUnits.add(u.entityId());
			x += e.getX();
			z += e.getZ();
			n++;
		}
		LightVsBlight.LOGGER.info("LVB SHOTS: selected {} units", n);
		if (n == 0) return false;
		return at(x / n, z / n, height, 0);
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
