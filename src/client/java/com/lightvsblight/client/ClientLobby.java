package com.lightvsblight.client;

import com.lightvsblight.game.MatchSettings;

import net.minecraft.client.Minecraft;

/** The client's copy of the one-on-one lobby (event "lobby", see the server's Lobby.encode). */
public final class ClientLobby {
	private ClientLobby() {}

	/** Null when nobody has a lobby open. */
	static MatchSettings settings;
	static String hostId = "", host = "", guestId = "", guest = "";
	static boolean hostReady, guestReady;

	static void clear() {
		settings = null;
		hostId = host = guestId = guest = "";
		hostReady = guestReady = false;
	}

	static void update(String text) {
		clear();
		if (text.isEmpty()) return;
		for (String part : text.split(";")) {
			int eq = part.indexOf('=');
			if (eq < 0) continue;
			String v = part.substring(eq + 1);
			switch (part.substring(0, eq)) {
				case "hostId" -> hostId = v;
				case "host" -> host = v;
				case "guestId" -> guestId = v;
				case "guest" -> guest = v;
				case "hostReady" -> hostReady = Boolean.parseBoolean(v);
				case "guestReady" -> guestReady = Boolean.parseBoolean(v);
				default -> {}
			}
		}
		settings = MatchSettings.decode(text);
	}

	private static String me() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player == null ? "-" : mc.player.getUUID().toString();
	}

	static boolean exists() {
		return settings != null;
	}

	static boolean isHost() {
		return exists() && hostId.equals(me());
	}

	static boolean isGuest() {
		return exists() && guestId.equals(me());
	}

	static boolean mine() {
		return isHost() || isGuest();
	}

	/** Somebody else is waiting for an opponent. */
	static boolean canJoin() {
		return exists() && guestId.isEmpty() && !isHost();
	}
}
