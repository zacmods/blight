package com.lightvsblight.client;

import java.util.HashSet;
import java.util.Set;

import com.lightvsblight.net.MatchView;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

/** Client side of the fog of war: which mobs to draw, and what to darken. */
public final class ClientFog {
	private ClientFog() {}

	private static MatchView idsFor;
	private static final Set<Integer> shown = new HashSet<>();

	/** Screenshot runs only: lift the fog for a scene that needs to show something far from the Hearth's base. */
	public static boolean reveal;

	/** The fog is on for this match. */
	public static boolean active() {
		if (reveal) return false;
		MatchView v = ClientMatch.view;
		return ClientMatch.active && v != null && v.fogCells > 0 && v.fog.length > 0;
	}

	private static void refresh(MatchView v) {
		if (idsFor != v) {
			shown.clear();
			for (MatchView.UnitEntry u : v.units) shown.add(u.entityId());
			idsFor = v;
		}
	}

	/**
	 * A unit in the match view (or a lancer's rider): drawn at any distance while the commander view is open, since
	 * Minecraft stops drawing small mobs past about 64 blocks and the commander camera is often further out than that.
	 */
	public static boolean isMatchUnit(Entity e) {
		MatchView v = ClientMatch.view;
		if (!ClientMatch.active || v == null || !(e instanceof Mob)) return false;
		refresh(v);
		if (shown.contains(e.getId())) return true;
		Entity vehicle = e.getVehicle();
		return vehicle != null && shown.contains(vehicle.getId());
	}

	/** An enemy unit in the fog: the server left it out of our view, so don't draw it either. */
	public static boolean hidden(Entity e) {
		// the other commander hangs over the field as a spectator, and spectators can see each other
		if (ClientMatch.active && e instanceof net.minecraft.world.entity.player.Player && e != net.minecraft.client.Minecraft.getInstance().player) return true;
		if (!active() || !(e instanceof Mob)) return false;
		MatchView v = ClientMatch.view;
		refresh(v);
		if (shown.contains(e.getId())) return false;
		// a lancer's rider goes with its horse
		Entity vehicle = e.getVehicle();
		if (vehicle != null && shown.contains(vehicle.getId())) return false;
		return true;
	}

	/** 0 unexplored, 1 explored (seen before), 2 in sight. */
	public static int at(double x, double z) {
		MatchView v = ClientMatch.view;
		return v == null ? 2 : v.fogAt(x, z);
	}
}
