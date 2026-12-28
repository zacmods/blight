package com.lightvsblight.client;

import java.util.ArrayList;
import java.util.List;

import com.lightvsblight.game.MatchSettings;
import com.lightvsblight.game.MatchSettings.DayLength;
import com.lightvsblight.game.Side;
import com.lightvsblight.net.Net;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The one-on-one lobby: the host picks the map settings, each player a faction of their own (no two the same), and the
 * match starts when both are ready. Somebody who hasn't joined yet sees the same with a Join button. Closing the
 * screen leaves the lobby open (K brings it back), so the host can go and open the world to LAN.
 */
public class LobbyScreen extends SkirmishScreen {
	private static final int W = 280;

	public LobbyScreen() {
		super("One on one");
		if (ClientLobby.settings != null) settings = ClientLobby.settings;
	}

	private static void send(String action, String arg) {
		if (ClientPlayNetworking.canSend(Net.ActionPayload.TYPE)) ClientPlayNetworking.send(Net.ActionPayload.simple(action, arg));
	}

	/** Every change goes to the server, which tells both players. */
	@Override
	protected void set(MatchSettings s) {
		settings = s;
		send("lobby_set", s.encode());
	}

	/** My next faction, skipping the other player's. */
	void cycleMine(int dir) {
		boolean host = ClientLobby.isHost();
		Side mine = host ? settings.side() : settings.opponent(), other = host ? settings.opponent() : settings.side();
		Side next = cyclePlayer(mine, dir);
		if (next == other && !(host && ClientLobby.guestId.isEmpty())) next = cyclePlayer(next, dir);
		set(host ? settings.withSide(next) : settings.withEnemy(next));
	}

	/** Join, or ready / not ready. */
	@Override
	void start() {
		message = "";
		if (ClientLobby.canJoin()) send("lobby_join", "");
		else if (ClientLobby.guestId.isEmpty()) message = "Nobody has joined yet.";
		else if (ClientLobby.mine()) send("lobby_ready", String.valueOf(!(ClientLobby.isHost() ? ClientLobby.hostReady : ClientLobby.guestReady)));
	}

	private void leaveLobby() {
		send("lobby_leave", "");
		onClose();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		mouseX = mx;
		mouseY = my;
		buttons.clear();
		barX = -1;
		if (!ClientLobby.exists()) {
			g.centeredText(font, "The lobby is closed (Esc)", this.width / 2, this.height / 2, C_TEXT);
			return;
		}
		if (!dragging) settings = ClientLobby.settings;
		boolean host = ClientLobby.isHost(), guest = ClientLobby.isGuest(), alone = ClientLobby.guestId.isEmpty();

		List<String> info = new ArrayList<>();
		if (host && alone) {
			info.addAll(wrap(Minecraft.getInstance().getSingleplayerServer() == null ? "The other player joins this server and presses K. Both of you need this version of Shardfall."
					: "To play on your home network: press Esc, then Esc again, and pick Open to LAN. The other player finds the world under "
					+ "Multiplayer, joins it and presses K. Both of you need this version of Shardfall.", W - 24));
		} else if (host || guest) {
			info.addAll(wrap("The match starts when you're both ready. Either of you can pause it or change its speed. Leaving counts as a loss.", W - 24));
		} else {
			info.addAll(wrap(ClientLobby.host + " is looking for an opponent. Join, then pick your faction.", W - 24));
		}
		int base = 186;
		if (base + info.size() * 10 + (message.isEmpty() ? 0 : 14) > this.height - 8) info.clear();
		int h = base + info.size() * 10 + (message.isEmpty() ? 0 : 14);
		int cx = this.width / 2, x = cx - W / 2, y = Math.max(6, this.height / 2 - h / 2);
		g.fill(x - 1, y - 1, x + W + 1, y + h + 1, 0xFF3A4450);
		g.fill(x, y, x + W, y + h, 0xF0101418);
		g.pose().pushMatrix();
		g.pose().translate(cx, y + 7);
		g.pose().scale(1.5f);
		g.centeredText(font, "One on one", 0, 0, C_TEXT);
		g.pose().popMatrix();
		g.centeredText(font, alone ? "Waiting for a second player" : ClientLobby.host + " against " + ClientLobby.guest, cx, y + 22, alone ? C_WARN : C_DIM);

		int rx = x + 10, rw = W - 20, ry = y + 38;
		player(g, rx, ry, rw, ClientLobby.host, host, ClientLobby.hostReady, settings.side());
		ry += 16;
		if (alone) row(g, rx, ry, rw, "Second player", "nobody yet", C_DIM, null, null, "");
		else player(g, rx, ry, rw, ClientLobby.guest, guest, ClientLobby.guestReady, settings.opponent());
		ry += 20;

		String who = host ? "" : " " + ClientLobby.host + " picks this.";
		DayLength day = settings.dayLength();
		row(g, rx, ry, rw, "Day and night", day.label, C_TEXT, host ? () -> cycleDay(1) : null, host ? () -> cycleDay(-1) : null,
				"How fast the match's day/night cycle runs. The Hearth is stronger by day, the Blight by night. " + day.description + who);
		ry += 16;
		row(g, rx, ry, rw, "Starting Starshard", "✦ " + settings.startShards(), C_CRYSTAL, host ? () -> cycleShards(1) : null, host ? () -> cycleShards(-1) : null,
				"What both of you start with." + who);
		ry += 16;
		row(g, rx, ry, rw, "Fog of war", settings.fog() ? "On" : "Off", C_TEXT, host ? this::toggleFog : null, host ? this::toggleFog : null,
				"With fog on, each of you only sees around your own units and buildings." + who);
		ry += 16;
		row(g, rx, ry, rw, "Forests", settings.forests().label, C_TEXT, host ? () -> cycleForests(1) : null, host ? () -> cycleForests(-1) : null,
				settings.forests().description + who);
		ry += 16;
		if (host) {
			if (dragging) settings = settings.withSpeed(speedAt(mx));
			speedSlider(g, rx, ry, rw);
		} else {
			row(g, rx, ry, rw, "Game speed", speedLabel(settings.speed()), C_TEXT, null, null, "How fast the whole match runs. Either of you can change it during the match." + who);
		}
		ry += 20;

		for (String line : info) {
			g.text(font, line, rx + 2, ry, C_DIM);
			ry += 10;
		}
		ry += 4;
		if (!message.isEmpty()) {
			g.centeredText(font, message, cx, ry, C_WARN);
			ry += 14;
		}
		if (host || guest) {
			boolean ready = host ? ClientLobby.hostReady : ClientLobby.guestReady;
			button(g, cx - 104, ry, 100, ready ? "Not ready" : "Ready", this::start);
			button(g, cx + 4, ry, 100, "Leave lobby", this::leaveLobby);
		} else if (alone) {
			button(g, cx - 104, ry, 100, "Join", this::start);
			button(g, cx + 4, ry, 100, "Not now", this::onClose);
		}
		drawTips(g, mx, my, x + W);
	}

	private void player(GuiGraphicsExtractor g, int x, int y, int w, String name, boolean me, boolean ready, Side side) {
		row(g, x, y, w, name + (me ? " (you)" : ""), side.the(), side.color, me ? () -> cycleMine(1) : null, me ? () -> cycleMine(-1) : null,
				blurb(side) + (me ? " You can't both play the same faction." : ""));
		if (ready) g.text(font, "READY", x + 8 + font.width(name + (me ? " (you)" : "")), y + 3, 0xFF5BD16A);
	}
}
