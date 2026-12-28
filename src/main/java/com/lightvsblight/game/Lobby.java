package com.lightvsblight.game;

import java.util.UUID;

import com.lightvsblight.LightVsBlight;
import com.lightvsblight.net.Net;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Where two players meet before a one-on-one match (server side): one opens it and picks the map settings, the other
 * joins, each picks a faction, and the match starts when both are ready. There's one lobby, as there's one match. It
 * stays open after the match, for another round. Everybody on the server is told about it (event "lobby").
 */
public final class Lobby {
	private Lobby() {}

	private static UUID host, guest;
	private static String hostName = "", guestName = "";
	private static boolean hostReady, guestReady;
	/** The host plays settings.side(), the guest settings.opponent(). */
	private static MatchSettings settings;
	private static int ticks;

	public static void clear() {
		host = guest = null;
		hostName = guestName = "";
		hostReady = guestReady = false;
		settings = null;
	}

	/** Everything the clients draw, as "key=value;..." (the settings use the same form); "" = no lobby. */
	private static String encode() {
		if (host == null) return "";
		return "hostId=" + host + ";host=" + hostName + ";guestId=" + (guest == null ? "" : guest) + ";guest=" + guestName + ";hostReady=" + hostReady
				+ ";guestReady=" + guestReady + ";" + settings.encode();
	}

	private static void broadcast(MinecraftServer server) {
		Net.EventPayload p = new Net.EventPayload("lobby", encode(), "", 0, 0);
		for (ServerPlayer o : server.getPlayerList().getPlayers()) Net.send(o, p);
	}

	/** Now and then everybody hears about it again: someone may just have joined. */
	static void tick(MinecraftServer server) {
		if (host != null && ++ticks % 40 == 0) broadcast(server);
	}

	private static void tell(MinecraftServer server, UUID who, String text) {
		ServerPlayer p = who == null ? null : server.getPlayerList().getPlayer(who);
		if (p == null) return;
		Net.send(p, new Net.EventPayload("notice", text, "", 0, 0)); // on the lobby screen
		p.sendSystemMessage(Component.literal(text));
	}

	private static Component invitation() {
		return Component.literal(hostName + " wants a one-on-one match of Shardfall. Press K to join.");
	}

	static void onJoin(ServerPlayer player) {
		if (host != null && guest == null && MatchManager.current() == null) player.sendSystemMessage(invitation());
	}

	static void handle(ServerPlayer player, String action, String arg) {
		MinecraftServer server = player.level().getServer();
		UUID me = player.getUUID();
		switch (action) {
			case "lobby_open" -> {
				if (MatchManager.current() != null) {
					tell(server, me, "A match is already running.");
					return;
				}
				if (host != null && !host.equals(me)) {
					tell(server, me, hostName + " is already looking for an opponent. Press K to join.");
					broadcast(server);
					return;
				}
				if (host == null) {
					host = me;
					hostName = player.getName().getString();
					settings = MatchSettings.decode(arg);
					LightVsBlight.LOGGER.info("LVB LOBBY: {} opened a lobby ({})", hostName, settings.mapSummary());
					for (ServerPlayer o : server.getPlayerList().getPlayers()) if (o != player) o.sendSystemMessage(invitation());
				}
			}
			case "lobby_join" -> {
				if (host == null || host.equals(me) || me.equals(guest)) return;
				if (guest != null) {
					tell(server, me, hostName + " and " + guestName + " are already playing each other.");
					return;
				}
				guest = me;
				guestName = player.getName().getString();
				hostReady = guestReady = false;
				LightVsBlight.LOGGER.info("LVB LOBBY: {} joined", guestName);
				tell(server, host, guestName + " has joined.");
			}
			case "lobby_set" -> {
				if (host == null) return;
				MatchSettings s = MatchSettings.decode(arg);
				MatchSettings next;
				if (me.equals(host)) {
					// the map and the host's own faction; never the one the guest plays
					Side mine = guest != null && s.side() == settings.opponent() ? settings.side() : s.side();
					next = s.withSide(mine).withEnemy(guest != null || s.opponent() == mine ? settings.opponent() : s.opponent());
				} else if (me.equals(guest)) {
					next = s.opponent() == settings.side() ? settings : settings.withEnemy(s.opponent());
				} else {
					return;
				}
				if (!next.equals(settings)) hostReady = guestReady = false; // agree to it again
				settings = next;
			}
			case "lobby_ready" -> {
				if (host == null || guest == null) return;
				boolean on = Boolean.parseBoolean(arg);
				if (me.equals(host)) hostReady = on;
				else if (me.equals(guest)) guestReady = on;
				if (hostReady && guestReady) begin(server);
			}
			case "lobby_leave" -> leave(server, me, false);
			default -> {
				return;
			}
		}
		broadcast(server);
	}

	private static void begin(MinecraftServer server) {
		hostReady = guestReady = false;
		ServerPlayer a = server.getPlayerList().getPlayer(host), b = server.getPlayerList().getPlayer(guest);
		if (a == null || b == null) return;
		String err = MatchManager.startVersus(a, b, settings);
		if (err != null) {
			tell(server, host, err);
			tell(server, guest, err);
			return;
		}
		Net.EventPayload p = new Net.EventPayload("preparing", "", "", 0, 0);
		Net.send(a, p);
		Net.send(b, p);
	}

	/** The host leaving closes it; the guest leaving makes room for someone else. */
	static void leave(MinecraftServer server, UUID who, boolean lostConnection) {
		if (host == null) return;
		if (who.equals(host)) {
			String text = lostConnection ? hostName + " lost connection: the lobby is closed." : hostName + " closed the lobby.";
			UUID g = guest;
			clear();
			tell(server, g, text);
		} else if (who.equals(guest)) {
			String text = guestName + (lostConnection ? " lost connection." : " has left the lobby.");
			guest = null;
			guestName = "";
			hostReady = guestReady = false;
			tell(server, host, text);
		} else {
			return;
		}
		broadcast(server);
	}
}
