package com.lightvsblight.client;

import java.util.ArrayList;
import java.util.List;

import com.lightvsblight.LightVsBlight;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;

/**
 * CI only (-Dlvb.speedtest=true): a single-player world with a real client, whose mouse is moved by xdotool. Drags the
 * game speed slider back and forth and checks that the match and the server follow every time.
 */
final class SpeedTest {
	static final boolean ON = Boolean.getBoolean("lvb.speedtest");
	/** Speeds to set one after the other; the options panel is closed and opened again after the second. */
	private static final float[] TARGETS = {2f, 1f, 2f, 0.5f, 1.25f, 2f, 1f};

	private static int ticks, step, wait, fails;
	private static boolean dragged, done;
	private static String lastScreen = "";
	private static volatile boolean busy;
	/** Set when the screen really got a click from the display; without one the test calls the screen's handlers itself. */
	private static volatile boolean gotClick;
	private static boolean direct;
	private static double[] from, to;
	/** Where the test pretends the mouse is, in GUI pixels, or -1. */
	static int fakeX = -1;
	/** ... and the same for its height (the placing test only). */
	static int fakeY = -1;
	private static int keys;
	/** Where the info panel's buttons are, by the first word of their text: the right-hand end of each. */
	static final java.util.Map<String, double[]> spots = new java.util.HashMap<>();
	private static int fireStep;
	private static double[] chargingSpot;
	private static volatile int lanceId = -1;

	private static com.lightvsblight.game.Building lance() {
		com.lightvsblight.game.Match m = com.lightvsblight.game.MatchManager.current();
		if (m == null) return null;
		for (com.lightvsblight.game.Building b : m.buildings) if (b.id == lanceId) return b;
		return null;
	}

	/** Zac's report: clicking the moment a superweapon is charged sold it. Click the end of "Charging 99%" once it says FIRE. */
	private static boolean fireTest(Minecraft mc, CommanderScreen cs) {
		switch (fireStep) {
			case 0 -> mc.getSingleplayerServer().execute(() -> {
				com.lightvsblight.game.Match m = com.lightvsblight.game.MatchManager.current();
				com.lightvsblight.game.Faction f = m.faction(com.lightvsblight.game.Side.HEARTH);
				com.lightvsblight.game.Building b = m.place(f, com.lightvsblight.game.BuildingType.BEACON_LANCE, (int) f.basePos.x + 14, (int) f.basePos.z);
				while (!b.complete) b.tickRise(m.level);
				b.charge = com.lightvsblight.game.Building.SUPER_CHARGE_TICKS * 99 / 100;
				lanceId = b.id;
			});
			case 1 -> {
				if (lanceId < 0 || ClientMatch.building(lanceId) == null) return false; // a slow machine: not in the client's view yet
				ClientMatch.selectedUnits.clear();
				ClientMatch.selectedBuilding = lanceId;
				spots.clear();
			}
			case 2 -> {
				if (spots.get("Charging") == null && patience++ < 10) {
					ClientMatch.selectedBuilding = lanceId;
					return false;
				}
				chargingSpot = spots.get("Charging");
				mc.getSingleplayerServer().execute(() -> lance().charge = com.lightvsblight.game.Building.SUPER_CHARGE_TICKS);
			}
			case 3 -> {
				if (chargingSpot == null) check(false, "the panel showed no Charging button: " + spots.keySet());
				else cs.mouseClicked(event(chargingSpot), false);
			}
			case 4 -> check(lance() != null && cs.aiming(), "clicking where Charging was: aiming=" + cs.aiming() + ", still standing=" + (lance() != null));
			case 5 -> sell(cs);
			case 6 -> {
				check(lance() != null, "one click on Sell leaves it standing");
				sell(cs);
			}
			case 7 -> check(lance() == null, "a second click sells it");
			// Zac (Jan 1 2027): a refused spot must leave the structure in hand
			case 8 -> mc.getSingleplayerServer().execute(() -> {
				com.lightvsblight.game.Match m = com.lightvsblight.game.MatchManager.current();
				com.lightvsblight.game.Faction f = m.faction(com.lightvsblight.game.Side.HEARTH);
				for (com.lightvsblight.game.Unit u : new ArrayList<>(f.units)) if (f.constructionYard() == null && u.type.role == com.lightvsblight.game.UnitType.Role.DEPLOYER) m.deploy(u);
				if (f.constructionYard() != null) {
					while (!f.constructionYard().complete) f.constructionYard().tickRise(m.level);
					f.basePos = f.constructionYard().center();
				}
				f.readyToPlace = com.lightvsblight.game.BuildingType.GENERATOR;
				badSpot = f.basePos;
			});
			case 9 -> {
				if ((goodSpot == null || !ClientMatch.view.readyBuilding.equals("GENERATOR")) && patience++ < 20) {
					mc.getSingleplayerServer().execute(SpeedTest::findSpot);
					return false;
				}
				check(ClientMatch.view.readyBuilding.equals("GENERATOR") && goodSpot != null, "a Generator is ready, and there's room for it at " + goodSpot);
				CommanderCamera.focus(badSpot.x, badSpot.z);
				cs.holdReady();
			}
			case 10 -> point(cs.onScreen(badSpot));
			case 11 -> {
				check(!cs.lastCheck().equals("fine") && !cs.lastCheck().equals("nothing"), "the outline over the Town Hall says: " + cs.lastCheck());
				net.minecraft.client.Screenshot.grab(mc, false);
				cs.mouseClicked(event(new double[]{fakeX, fakeY}), false);
			}
			case 12 -> {
				check(cs.placing() && ClientMatch.view.readyBuilding.equals("GENERATOR"), "after a refused click it's still in hand");
				point(goodSpot == null ? null : cs.onScreen(goodSpot));
			}
			case 13 -> {
				check(cs.lastCheck().equals("fine"), "the outline over free ground says: " + cs.lastCheck());
				net.minecraft.client.Screenshot.grab(mc, false);
				cs.mouseClicked(event(new double[]{fakeX, fakeY}), false);
			}
			case 14 -> {
				check(!cs.placing() && ClientMatch.view.readyBuilding.isEmpty(), "a good click places it and empties the hand");
				fakeX = fakeY = -1;
			}
			default -> {
				return true;
			}
		}
		fireStep++;
		return false;
	}

	private static volatile net.minecraft.world.phys.Vec3 badSpot, goodSpot;

	private static int patience;

	/** Server side: somewhere near the Town Hall where a Generator may stand. */
	private static void findSpot() {
		com.lightvsblight.game.Match m = com.lightvsblight.game.MatchManager.current();
		com.lightvsblight.game.Faction f = m.faction(com.lightvsblight.game.Side.HEARTH);
		java.util.Map<String, Integer> why = new java.util.TreeMap<>();
		for (int d = 4; d <= 15; d++) for (int a = 0; a < 16; a++) {
			int x = (int) Math.floor(badSpot.x + Math.cos(a * Math.PI / 8) * d), z = (int) Math.floor(badSpot.z + Math.sin(a * Math.PI / 8) * d);
			String err = m.canPlace(f, com.lightvsblight.game.BuildingType.GENERATOR, x, z);
			if (err == null) {
				goodSpot = new net.minecraft.world.phys.Vec3(x + 0.5, m.surfaceY(x, z), z + 0.5);
				return;
			}
			why.merge(err, 1, Integer::sum);
		}
		LightVsBlight.LOGGER.info("LVB SPEEDTEST no room for a Generator: {}, base at {}, yard {}", why, badSpot, f.constructionYard() == null ? "none" : f.constructionYard().center() + " complete " + f.constructionYard().complete);
	}

	private static void sell(CommanderScreen cs) {
		if (spots.get("Sell") == null) check(false, "no Sell button");
		else cs.mouseClicked(event(spots.get("Sell")), false);
	}

	private static void point(double[] at) {
		if (at == null) {
			check(false, "the spot is off the screen");
			return;
		}
		fakeX = (int) Math.round(at[0]);
		fakeY = (int) Math.round(at[1]);
	}

	private static void check(boolean ok, String what) {
		if (!ok) fails++;
		LightVsBlight.LOGGER.info("LVB SPEEDTEST {}: {}", ok ? "ok" : "FAILED", what);
	}

	static int frames;
	private static int pressFrame;
	private static float keyWant;

	private SpeedTest() {
	}

	static void tick(Minecraft mc) {
		if (done) return;
		if (ticks++ == 0) LightVsBlight.LOGGER.info("LVB SPEEDTEST video driver: {}", org.lwjgl.sdl.SDLVideo.SDL_GetCurrentVideoDriver());
		Screen screen = mc.gui.screen();
		String name = screen == null ? "none" : screen.getClass().getSimpleName() + " '" + screen.getTitle().getString() + "'";
		if (!name.equals(lastScreen)) {
			LightVsBlight.LOGGER.info("LVB SPEEDTEST screen: {}", name);
			lastScreen = name;
		}
		if (ticks > 20 * 60 * 9) {
			finish(mc, "timed out at step " + step);
			return;
		}
		if (busy || --wait > 0) return;
		if (ClientMatch.view == null || !"PLAYING".equals(ClientMatch.view.phase)) {
			// a warning before the world opens (custom dimensions): press the button that goes on
			if (screen != null && ticks % 40 == 0) {
				List<String> labels = new ArrayList<>();
				for (GuiEventListener c : screen.children()) {
					if (!(c instanceof AbstractWidget w)) continue;
					String label = w.getMessage().getString();
					labels.add(label);
					if (label.startsWith("I know") || label.startsWith("Yes") || label.startsWith("Proceed")) {
						click(mc, w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0);
						break;
					}
				}
				LightVsBlight.LOGGER.info("LVB SPEEDTEST waiting at {} {}", name, labels);
			}
			return;
		}
		if (!(screen instanceof CommanderScreen cs)) {
			if (ClientMatch.active) mc.gui.setScreen(new CommanderScreen());
			wait = 20;
			return;
		}
		if (step >= TARGETS.length && keys < 3) {
			// then the keys: 1x, one step slower, two faster
			float was = ClientMatch.view.speed;
			if (keys > 0 && Math.abs(was - keyWant) > 0.01f) fails++;
			if (keys > 0) LightVsBlight.LOGGER.info("LVB SPEEDTEST key {}: wanted {}, the match says {}", keys, keyWant, was);
			int key = keys == 0 ? com.mojang.blaze3d.platform.InputConstants.KEY_MINUS : com.mojang.blaze3d.platform.InputConstants.KEY_EQUALS;
			keyWant = was + (keys == 0 ? -0.25f : 0.25f);
			cs.keyPressed(new net.minecraft.client.input.KeyEvent(key, 0, 0));
			keys++;
			wait = 40;
			return;
		}
		if (step >= TARGETS.length) {
			if (fireStep == 0) {
				if (Math.abs(ClientMatch.view.speed - keyWant) > 0.01f) fails++;
				LightVsBlight.LOGGER.info("LVB SPEEDTEST key {}: wanted {}, the match says {}", keys, keyWant, ClientMatch.view.speed);
				CommanderScreen.optionsOpen = false;
			}
			wait = 40;
			if (!fireTest(mc, cs)) return;
			finish(mc, fails == 0 ? "PASS" : "FAIL: " + fails + " changes didn't take");
			return;
		}
		if (!dragged) {
			if (!CommanderScreen.optionsOpen) {
				CommanderScreen.optionsOpen = true;
				wait = 10;
				return;
			}
			from = cs.speedKnob(ClientMatch.view.speed);
			to = cs.speedKnob(TARGETS[step]);
			if (from == null) {
				wait = 10;
				return;
			}
			dragged = true;
			wait = 40;
			if (direct) {
				press(cs);
				wait = 6;
			} else {
				drag(mc, from, to);
			}
			return;
		}
		if (!direct && !gotClick) {
			LightVsBlight.LOGGER.info("LVB SPEEDTEST no real click arrived: calling the screen's own handlers from here on");
			direct = true;
			press(cs);
			wait = 6;
			return;
		}
		if (direct && fakeX >= 0) {
			if (frames - pressFrame < 3) return; // a person's drag is seen by several drawn frames
			if (Math.abs(cs.shownSpeed() - TARGETS[step]) > 0.01f) {
				fails++;
				LightVsBlight.LOGGER.info("LVB SPEEDTEST the slider showed {} while dragged to {}", cs.shownSpeed(), TARGETS[step]);
			}
			cs.mouseReleased(event(to));
			fakeX = -1;
			wait = 40;
			return;
		}
		float want = TARGETS[step], got = ClientMatch.view.speed;
		float rate = mc.getSingleplayerServer() == null ? -1 : mc.getSingleplayerServer().tickRateManager().tickrate();
		boolean ok = Math.abs(want - got) < 0.01f && (rate < 0 || Math.abs(rate - 20 * want) < 0.1f);
		if (!ok) fails++;
		LightVsBlight.LOGGER.info("LVB SPEEDTEST change {}: wanted {}, the match says {}, server tick rate {} {}", step + 1, want, got, rate, ok ? "ok" : "FAILED");
		dragged = false;
		step++;
		if (step == 2) CommanderScreen.optionsOpen = false;
		wait = step == 2 ? 200 : 10;
	}

	static net.minecraft.client.input.MouseButtonEvent event(double[] at) {
		return new net.minecraft.client.input.MouseButtonEvent(at[0], at[1], new net.minecraft.client.input.MouseButtonInfo(
				com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0));
	}

	private static void press(CommanderScreen cs) {
		cs.mouseClicked(event(from), false);
		fakeX = (int) Math.round(to[0]);
		pressFrame = frames;
	}

	/** Called by the commander screen for every click and release it gets. */
	static void saw(String what, double x, double y) {
		if (ON) gotClick = true;
		if (ON) LightVsBlight.LOGGER.info("LVB SPEEDTEST the screen got {} at {},{}", what, Math.round(x), Math.round(y));
	}

	private static String at(Minecraft mc, double[] gui) {
		double s = mc.getWindow().getGuiScale();
		return Math.round(gui[0] * s) + " " + Math.round(gui[1] * s);
	}

	private static void click(Minecraft mc, double x, double y) {
		run("mousemove " + at(mc, new double[]{x, y}) + " sleep 0.2 click 1");
	}

	private static void drag(Minecraft mc, double[] from, double[] to) {
		double[] mid = {(from[0] + to[0]) / 2, from[1]};
		run("mousemove " + at(mc, from) + " sleep 0.3 mousedown 1 sleep 0.2 mousemove " + at(mc, mid) + " sleep 0.2 mousemove " + at(mc, to) + " sleep 0.3 mouseup 1");
	}

	private static void run(String args) {
		busy = true;
		Thread t = new Thread(() -> {
			try {
				// find the game's window, focus it, and give coordinates inside it
				String sh = "W=$(xdotool search --name Minecraft | tail -1); [ -z \"$W\" ] && W=$(xdotool search --name . | tail -1); xdotool getwindowgeometry $W | tr '\\n' ' '; echo; "
						+ "xdotool windowfocus $W sleep 0.1 " + args.replace("mousemove ", "mousemove --window $W ");
				int code = new ProcessBuilder("bash", "-c", sh).inheritIO().start().waitFor();
				LightVsBlight.LOGGER.info("LVB SPEEDTEST mouse: {} -> {}", args, code);
			} catch (Exception e) {
				LightVsBlight.LOGGER.warn("LVB SPEEDTEST: xdotool failed", e);
			} finally {
				busy = false;
			}
		}, "lvb-speedtest");
		t.setDaemon(true);
		t.start();
	}

	private static void finish(Minecraft mc, String how) {
		done = true;
		LightVsBlight.LOGGER.info("LVB SPEEDTEST DONE {}", how);
		mc.stop();
	}
}
