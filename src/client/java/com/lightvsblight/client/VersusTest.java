package com.lightvsblight.client;

import com.lightvsblight.LightVsBlight;
import com.lightvsblight.game.BuildingType;
import com.lightvsblight.game.MatchSettings.DayLength;
import com.lightvsblight.game.Side;
import com.lightvsblight.game.UnitType;
import com.lightvsblight.net.MatchView;
import com.lightvsblight.net.Net;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.Minecraft;

/**
 * CI only (versus.yml, -Dlvb.vstest=host|guest|rejoin): two real clients on one server meet in the lobby and play each
 * other. The guest's game is then killed and started again ("rejoin"): the match must wait for it and go on.
 */
final class VersusTest {
	private VersusTest() {}

	static final String ROLE = System.getProperty("lvb.vstest", "");
	static final boolean ON = !ROLE.isEmpty();
	/** The host plays in a single-player world and opens it to LAN, as on a home network, instead of joining a server. */
	private static final boolean LAN = Boolean.getBoolean("lvb.vslan");
	private static int ticks, step, since, wait, fails;
	private static boolean done;
	private static String lastScreen = "";

	private static void check(boolean ok, String what) {
		if (!ok) fails++;
		LightVsBlight.LOGGER.info("LVB VERSUS {} {}: {}", ROLE, ok ? "ok" : "FAILED", what);
	}

	private static void send(String action, String arg) {
		ClientPlayNetworking.send(Net.ActionPayload.simple(action, arg));
	}

	/** On to the next step, after a short wait. */
	private static void next(int ticksToWait) {
		LightVsBlight.LOGGER.info("LVB VERSUS {} step {} done after {} s", ROLE, step, (ticks - since) / 20);
		step++;
		since = ticks;
		wait = ticksToWait;
	}

	private static void shot(Minecraft mc, String name) {
		LightVsBlight.LOGGER.info("LVB VERSUS {} shot {}", ROLE, name);
		ClientShots.capture(mc, name);
	}

	private static void finish(Minecraft mc, String why) {
		done = true;
		LightVsBlight.LOGGER.info("LVB VERSUS {} DONE {}: {}", ROLE, fails == 0 ? "PASS" : "FAIL (" + fails + ")", why);
		mc.stop();
	}

	static void tick(Minecraft mc) {
		if (done) return;
		ticks++;
		ClientShots.tickRename(mc);
		String screen = mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getSimpleName();
		if (!screen.equals(lastScreen)) {
			LightVsBlight.LOGGER.info("LVB VERSUS {} screen: {}", ROLE, screen);
			lastScreen = screen;
		}
		if (mc.player == null) {
			since = ticks;
			// a warning before a world opens (custom dimensions): press the button that goes on
			if (LAN && ticks % 40 == 0 && mc.gui.screen() != null) {
				for (net.minecraft.client.gui.components.events.GuiEventListener c : mc.gui.screen().children()) {
					if (!(c instanceof net.minecraft.client.gui.components.AbstractWidget w)) continue;
					String label = w.getMessage().getString();
					if (!label.startsWith("I know") && !label.startsWith("Yes") && !label.startsWith("Proceed")) continue;
					LightVsBlight.LOGGER.info("LVB VERSUS {} pressing '{}'", ROLE, label);
					mc.gui.screen().mouseClicked(SpeedTest.event(new double[]{w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0}), false);
					break;
				}
			}
			return;
		}
		if (wait-- > 0) return;
		if (ticks - since > 20 * 60 * 5) {
			fails++;
			MatchView v = ClientMatch.view;
			finish(mc, "stuck at step " + step + ", view " + (v == null ? "none" : v.phase + " paused=" + v.paused + " note=" + v.pauseNote) + ", end '" + ClientMatch.endText + "'");
			return;
		}
		switch (ROLE) {
			case "host" -> host(mc);
			case "guest" -> guest(mc);
			default -> rejoin(mc);
		}
	}

	private static boolean playing() {
		return ClientMatch.view != null && "PLAYING".equals(ClientMatch.view.phase);
	}

	private static MatchView.BuildingEntry yard(MatchView v, boolean mine) {
		for (MatchView.BuildingEntry b : v.buildings) {
			if (ClientMatch.mine(b.side()) == mine && BuildingType.values()[b.type()].isConstructionYard()) return b;
		}
		return null;
	}

	private static void deploy() {
		for (MatchView.UnitEntry u : ClientMatch.view.units) {
			if (ClientMatch.mine(u.side()) && UnitType.values()[u.type()].role == UnitType.Role.DEPLOYER) {
				ClientPlayNetworking.send(new Net.ActionPayload("deploy", "", new int[]{u.entityId()}, 0, 0, 0, -1, -1));
				return;
			}
		}
	}

	/** The first look at the match: the right side, the right opponent, and nothing of theirs in sight. */
	private static void checkStart(Side side, String enemy) {
		MatchView v = ClientMatch.view;
		check(ClientMatch.side == side, "plays " + ClientMatch.side + " (want " + side + ")");
		check(v.enemyName.equals(enemy), "the opponent is " + v.enemyName);
		int own = 0, theirs = 0;
		for (MatchView.UnitEntry u : v.units) {
			if (ClientMatch.mine(u.side())) own++;
			else if (Side.values()[u.side()] != Side.NEUTRAL) theirs++;
		}
		check(own > 0 && theirs == 0, own + " units of my own in view, " + theirs + " of theirs");
	}

	private static void readyUp(boolean ready) {
		if (!ready && ticks % 40 == 0 && ClientLobby.mine()) {
			LobbyScreen s = new LobbyScreen();
			s.start();
		}
	}

	/** What "Open to LAN" does. The test accounts aren't real ones, so the check with Mojang is off. */
	private static void openToLan(Minecraft mc) {
		var server = mc.getSingleplayerServer();
		server.execute(() -> {
			try {
				for (java.lang.reflect.Method m : server.getClass().getMethods()) {
					if (!m.getName().equals("publishServer")) continue;
					Class<?>[] types = m.getParameterTypes();
					Object[] args = new Object[types.length];
					for (int i = 0; i < types.length; i++) {
						args[i] = types[i] == int.class ? (Object) 25565 : types[i] == boolean.class ? (Object) false
								: types[i].isInstance(net.minecraft.world.level.GameType.SURVIVAL) ? net.minecraft.world.level.GameType.SURVIVAL : null;
					}
					Object ok = m.invoke(server, args);
					server.setUsesAuthentication(false);
					LightVsBlight.LOGGER.info("LVB VERSUS LAN open: {} ({})", ok, java.util.Arrays.toString(types));
					return;
				}
				LightVsBlight.LOGGER.error("LVB VERSUS FAILED: no publishServer");
			} catch (ReflectiveOperationException e) {
				LightVsBlight.LOGGER.error("LVB VERSUS FAILED: could not open to LAN", e);
			}
		});
	}

	private static void backHome(Minecraft mc) {
		String dim = mc.level.dimension().identifier().getPath();
		check(dim.equals("overworld"), "back in the " + dim);
		check(!(mc.gui.screen() instanceof CommanderScreen), "the commander view is closed");
	}

	private static void host(Minecraft mc) {
		MatchView v = ClientMatch.view;
		switch (step) {
			case 0 -> {
				LightVsBlightClient.openSetup(mc);
				next(40);
			}
			case 1 -> {
				shot(mc, "h1_setup");
				next(30);
			}
			case 2 -> {
				if (mc.gui.screen() instanceof LobbyScreen) check(false, "the setup screen should open first");
				else if (mc.gui.screen() instanceof SkirmishScreen s) s.versus();
				next(60);
			}
			case 3 -> {
				check(mc.gui.screen() instanceof LobbyScreen && ClientLobby.isHost(), "the lobby is open and mine");
				if (ClientLobby.guestId.isEmpty()) shot(mc, "h2_lobby_waiting");
				if (LAN) {
					mc.gui.setScreen(null); // the way the screen explains it: close it, open the world to LAN, and K brings it back
					openToLan(mc);
				}
				next(LAN ? 100 : 40);
			}
			case 4 -> {
				if (mc.gui.screen() == null) LightVsBlightClient.openSetup(mc);
				if (ClientLobby.guestId.isEmpty() || ClientLobby.settings.opponent() != Side.NETHER) return;
				if (mc.gui.screen() instanceof LobbyScreen s) {
					s.cycleMine(1); // the Gilded are taken: Hearth -> Blight, then back
					s.cycleDay(-1);
				}
				next(60);
			}
			case 5 -> {
				check(ClientLobby.settings.side() == Side.BLIGHT || ClientLobby.settings.dayLength() == DayLength.SHORT, "changes arrive: " + ClientLobby.settings.encode());
				if (mc.gui.screen() instanceof LobbyScreen s) {
					s.set(ClientLobby.settings.withSide(Side.HEARTH).withEnemy(Side.NETHER));
					s.message = "";
				}
				next(40);
			}
			case 6 -> {
				if (ClientLobby.settings.side() != Side.HEARTH) return;
				shot(mc, "h3_lobby_both");
				next(40);
			}
			case 7 -> {
				if (!playing()) {
					readyUp(ClientLobby.hostReady);
					return;
				}
				next(60);
			}
			case 8 -> {
				checkStart(Side.HEARTH, "GuestPlayer");
				check(mc.gui.screen() instanceof CommanderScreen, "the commander view is open");
				deploy();
				next(40);
			}
			case 9 -> {
				if (yard(v, true) == null) return;
				next(200);
			}
			case 10 -> {
				check(yard(v, false) == null, "the other base is in the fog");
				shot(mc, "h4_base");
				next(20);
			}
			case 11 -> {
				if (!v.paused) return;
				check(v.pauseNote.contains("GuestPlayer paused"), "paused by the other player: " + v.pauseNote);
				next(40);
			}
			case 12 -> {
				shot(mc, "h5_paused");
				next(40);
			}
			case 13 -> {
				send("pause", "");
				next(60);
			}
			case 14 -> {
				check(!v.paused, "I can resume it");
				send("speed", "1.5");
				next(60);
			}
			case 15 -> {
				check(v.speed == 1.5f, "game speed " + v.speed);
				next(0);
			}
			case 16 -> {
				if (!v.waiting || v.pauseNote.isEmpty()) return; // the note can come one view later (a step that never ends fails by itself)
				check(v.paused && v.pauseNote.contains("GuestPlayer lost connection"), "the match waits: " + v.pauseNote);
				next(60);
			}
			case 17 -> {
				shot(mc, "h6_waiting");
				send("pause", "");
				next(60);
			}
			case 18 -> {
				check(v.paused, "P can't resume it while they're gone");
				next(0);
			}
			case 19 -> {
				if (v.paused) return;
				check(!v.waiting, "they're back and the match goes on");
				next(0);
			}
			case 20 -> {
				if (ClientMatch.endText.isEmpty()) return;
				check(ClientMatch.endText.equals("VICTORY"), "the other one gave up: " + ClientMatch.endText);
				next(40);
			}
			case 21 -> {
				shot(mc, "h7_victory");
				next(20);
			}
			case 22 -> {
				if (ClientMatch.active) return;
				next(60);
			}
			case 23 -> {
				backHome(mc);
				check(ClientLobby.isHost(), "my lobby is still open for another round");
				next(0);
			}
			case 24 -> {
				// the second round, from the same lobby; this time the other one goes and I don't wait
				if (!playing()) {
					readyUp(ClientLobby.hostReady);
					return;
				}
				next(60);
			}
			case 25 -> {
				checkStart(Side.HEARTH, "GuestPlayer");
				check(!v.paused && v.speed == 1f, "a fresh match: speed " + v.speed + ", paused " + v.paused);
				next(0);
			}
			case 26 -> {
				if (!v.waiting) return;
				next(60);
			}
			case 27 -> {
				send("leave", "");
				next(20);
			}
			case 28 -> {
				if (ClientMatch.endText.isEmpty()) return;
				check(ClientMatch.endText.equals("VICTORY"), "leaving while they're gone is a " + ClientMatch.endText);
				next(20);
			}
			case 29 -> {
				if (ClientMatch.active) return;
				next(60);
			}
			case 30 -> {
				backHome(mc);
				finish(mc, "all steps, two rounds");
			}
			default -> {}
		}
	}

	private static void guest(Minecraft mc) {
		MatchView v = ClientMatch.view;
		switch (step) {
			case 0 -> {
				if (!ClientLobby.canJoin()) return;
				LightVsBlightClient.openSetup(mc);
				next(60);
			}
			case 1 -> {
				check(mc.gui.screen() instanceof LobbyScreen, "K opens the other player's lobby");
				shot(mc, "g1_join");
				next(40);
			}
			case 2 -> {
				if (mc.gui.screen() instanceof LobbyScreen s) s.start();
				next(40);
			}
			case 3 -> {
				if (!ClientLobby.isGuest()) return;
				Side before = ClientLobby.settings.opponent();
				if (mc.gui.screen() instanceof LobbyScreen s) s.cycleMine(1);
				next(40);
				check(before == Side.BLIGHT, "started as " + before);
			}
			case 4 -> {
				check(ClientLobby.settings.opponent() == Side.NETHER, "changed faction to " + ClientLobby.settings.opponent());
				next(0);
			}
			case 5 -> {
				if (ClientLobby.settings.dayLength() != DayLength.SHORT) return;
				next(160); // the host is trying things out
			}
			case 6 -> {
				if (!playing()) {
					readyUp(ClientLobby.guestReady);
					return;
				}
				next(60);
			}
			case 7 -> {
				checkStart(Side.NETHER, "HostPlayer");
				deploy();
				next(40);
			}
			case 8 -> {
				if (yard(v, true) == null) return;
				next(300);
			}
			case 9 -> {
				check(yard(v, false) == null, "the other base is in the fog");
				shot(mc, "g2_base");
				next(100);
			}
			case 10 -> {
				send("pause", "");
				next(60);
			}
			case 11 -> {
				check(v.paused, "I can pause it");
				next(0);
			}
			case 12 -> {
				if (v.paused || v.speed != 1.5f) return;
				check(true, "the host resumed it and changed the speed");
				// across the map and back, as with clicks on the minimap: the server mustn't pull the camera back
				CommanderCamera.knocked = 0;
				CommanderCamera.focus(v.arenaMinX + 40, v.arenaMinZ + 40);
				next(60);
			}
			case 13 -> {
				double d = Math.hypot(mc.player.getX() - v.arenaMinX - 40, mc.player.getZ() - v.arenaMinZ - 40);
				check(CommanderCamera.knocked == 0 && d < 60, "the camera goes where it is sent: pulled back " + CommanderCamera.knocked + " times, " + (int) d + " blocks off");
				CommanderCamera.focus(yard(v, true).centerX(), yard(v, true).centerZ());
				next(60);
			}
			case 14 -> {
				LightVsBlight.LOGGER.info("LVB VERSUS guest READY TO DROP (fails so far: {})", fails);
				next(20 * 60 * 10);
			}
			default -> {}
		}
	}

	private static void rejoin(Minecraft mc) {
		MatchView v = ClientMatch.view;
		switch (step) {
			case 0 -> {
				if (!playing() || !(mc.gui.screen() instanceof CommanderScreen)) return;
				next(40);
			}
			case 1 -> {
				check(ClientMatch.side == Side.NETHER && yard(v, true) != null, "my side and my base are still mine: " + ClientMatch.side);
				shot(mc, "g3_back");
				next(0);
			}
			case 2 -> {
				if (v.paused) return;
				next(100);
			}
			case 3 -> {
				send("leave", "");
				next(20);
			}
			case 4 -> {
				if (ClientMatch.endText.isEmpty()) return;
				check(ClientMatch.endText.equals("DEFEAT"), "giving up is a " + ClientMatch.endText);
				next(40);
			}
			case 5 -> {
				if (ClientMatch.active) return;
				next(60);
			}
			case 6 -> {
				backHome(mc);
				next(40);
			}
			case 7 -> {
				if (!ClientLobby.canJoin()) return;
				LightVsBlightClient.openSetup(mc);
				if (mc.gui.screen() instanceof LobbyScreen s) s.start();
				next(60);
			}
			case 8 -> {
				if (!playing()) {
					readyUp(ClientLobby.guestReady);
					return;
				}
				next(60);
			}
			case 9 -> {
				checkStart(Side.NETHER, "HostPlayer");
				next(60);
			}
			case 10 -> {
				LightVsBlight.LOGGER.info("LVB VERSUS rejoin READY TO DROP AGAIN (fails so far: {})", fails);
				next(20 * 60 * 10);
			}
			default -> {}
		}
	}
}
