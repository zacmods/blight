package com.lightvsblight.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.lightvsblight.game.Side;
import com.lightvsblight.net.MatchView;

import net.minecraft.world.phys.Vec3;

/** Client-side mirror of the match plus everything the commander UI remembers between frames. */
public final class ClientMatch {
	private ClientMatch() {}

	public static boolean active;
	public static Side side = Side.HEARTH;
	public static MatchView view;
	public static String endText = "";
	public static long endShownAt;
	public static Vec3 lastAlert;

	public static final Set<Integer> selectedUnits = new LinkedHashSet<>();
	public static int selectedBuilding = -1;
	public static final Map<Integer, List<Integer>> groups = new HashMap<>();

	public record Announcement(String text, long time) {}

	public static final List<Announcement> announcements = new ArrayList<>();

	public static void reset() {
		active = false;
		view = null;
		endText = "";
		lastAlert = null;
		selectedUnits.clear();
		selectedBuilding = -1;
		groups.clear();
		announcements.clear();
	}

	public static void announce(String text) {
		if (text == null || text.isEmpty()) return;
		// collapse repeated progress messages
		if (!announcements.isEmpty() && text.startsWith("Preparing") && announcements.get(announcements.size() - 1).text().startsWith("Preparing")) {
			announcements.remove(announcements.size() - 1);
		}
		announcements.add(new Announcement(text, System.currentTimeMillis()));
		while (announcements.size() > 6) announcements.remove(0);
	}

	public static MatchView.UnitEntry unit(int entityId) {
		if (view == null) return null;
		for (MatchView.UnitEntry u : view.units) if (u.entityId() == entityId) return u;
		return null;
	}

	public static MatchView.BuildingEntry building(int id) {
		if (view == null) return null;
		for (MatchView.BuildingEntry b : view.buildings) if (b.id() == id) return b;
		return null;
	}

	public static boolean mine(int sideOrdinal) {
		return sideOrdinal == side.ordinal();
	}
}
