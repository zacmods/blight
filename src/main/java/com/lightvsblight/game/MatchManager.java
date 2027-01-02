package com.lightvsblight.game;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.UUID;

import com.lightvsblight.LightVsBlight;
import com.lightvsblight.net.Net;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

/**
 * Owns the (single) running match, moves commanders in and out of the arena dimension and
 * remembers where to send them back, even across a crash or a quit mid-match.
 */
public final class MatchManager {
	private MatchManager() {}

	public static final ResourceKey<Level> ARENA = ResourceKey.create(Registries.DIMENSION, LightVsBlight.id("arena"));

	private static Match current;

	/** Headless self-test (CI): -Dlvb.selftest=true plays an AI-vs-AI match on a dedicated server, then stops it. */
	private static final boolean SELFTEST = Boolean.getBoolean("lvb.selftest");
	/** Test runs log a status line every 30 seconds. */
	public static final boolean DIAG = SELFTEST || FullGame.ON || !System.getProperty("lvb.shots", "").isEmpty();
	private static final int SELFTEST_PLAY_TICKS = 20 * 480;
	private static final long SELFTEST_SEED = Long.getLong("lvb.selftest.seed", 42L);
	/** Map 1234 plays on Hard with short days, so CI covers the difficulty and day-length settings too. */
	/** Every pairing gets a map: 42 Hearth vs Blight, 7 Hearth vs Nether, 1234 Nether vs Blight (Hard, short days, natural forests). */
	private static final MatchSettings SELFTEST_SETTINGS = SELFTEST_SEED == 1234L
			? new MatchSettings(Side.NETHER, MatchSettings.Difficulty.HARD, MatchSettings.DayLength.SHORT, 2000, true, MatchSettings.Forests.NATURAL, 1f,
					Side.BLIGHT)
			: new MatchSettings(Side.HEARTH, MatchSettings.Difficulty.HARD, MatchSettings.DayLength.NORMAL, 2000, true, MatchSettings.Forests.THINNED, 1f,
					SELFTEST_SEED == 7L ? Side.NETHER : Side.BLIGHT);

	/** The two sides of the running match. */
	private static Faction[] pair(Match m) {
		java.util.List<Faction> l = new java.util.ArrayList<>();
		for (Faction f : m.factions()) l.add(f);
		return l.toArray(new Faction[0]);
	}

	/** A side's cheapest everyday fighter (tests). */
	private static UnitType basicFighter(Side s) {
		return s == Side.HEARTH ? UnitType.MILITIA : s == Side.NETHER ? UnitType.PIGLIN : UnitType.ZOMBIE;
	}
	private static int selftestTicks;
	/** Screenshot run (CI): -Dlvb.shots=hearth starts a skirmish for the first player to join. */
	private static final String SHOTS = System.getProperty("lvb.shots", "");
	/** The AI also plays the human's side, so a watcher sees a base grow (screenshot runs). */
	public static final boolean AUTOPILOT = Boolean.getBoolean("lvb.autopilot");
	/** Fog of war for new matches (/lvb fog on|off). */
	public static boolean fogOfWar = !Boolean.getBoolean("lvb.nofog");
	private static ServerPlayer shotsPlayer;
	private static int shotsDelay = -1;
	private static final int[] peakBuildings = new int[Side.values().length];
	private static boolean sawTap;
	private static Unit passerby;
	private static Boolean initiativeOk;
	private static Boolean dayNightOk;
	private static final java.util.Map<Unit, Vec3> movers = new java.util.LinkedHashMap<>();
	private static Unit testShip;
	private static final java.util.List<Unit> testPassengers = new java.util.ArrayList<>();
	private static final java.util.List<String> unitProblems = new java.util.ArrayList<>();
	private static boolean gatePlaced;
	private static Unit gateTester;
	private static Match breachChecked;

	/** The Gilded start with a Strider, and a Portal Breach can't open on top of the enemy's base. */
	private static void selftestBreach(Match m) {
		Faction n = m.faction(Side.NETHER);
		if (n == null) return;
		if (m.playTicks == 20) {
			boolean scout = n.units.stream().anyMatch(u -> u.alive() && u.type == UnitType.STRIDER);
			LightVsBlight.LOGGER.info("LVB SELFTEST: breach check, starting Strider {}", scout ? "present" : "MISSING");
			if (!scout) unitProblems.add("the Gilded started without their Strider");
		}
		Building yard = n.enemy().constructionYard();
		if (breachChecked == m || yard == null || n.level < Tech.BREACH_LEVEL || m.tick < n.breachReadyAt || m.playTicks % 5 != 0) return;
		breachChecked = m;
		String err = m.portalBreach(n, yard.center(), true);
		boolean ok = err != null && err.startsWith("Too close");
		LightVsBlight.LOGGER.info("LVB SELFTEST: breach check, on the enemy's yard: {} ({})", err, ok ? "passed" : "FAILED");
		if (!ok) unitProblems.add("a Portal Breach could open on the enemy's base");
	}

	private static final java.util.List<Building> testRing = new java.util.ArrayList<>();
	private static final java.util.List<Unit> testBreakers = new java.util.ArrayList<>();
	private static Building ringed;
	private static float ringedHp;
	private static int[] ringAt;
	private static int ringStage, ringUp;
	private static final String[] RING_SQUADS = {"(foot soldiers)", "(big units)", "(mixed horde)"};

	/** Flat reachable ground for the ring: the spot furthest from everything, or any of them. */
	private static int[] ringSpot(Match m, boolean any) {
		final int r = 5;
		int bx = 0, bz = 0;
		double best = -1;
		java.util.List<int[]> spots = new java.util.ArrayList<>();
		for (int x = m.x0 + 24; x < m.x0 + Match.SIZE - 24; x += 2) {
			spot:
			for (int z = m.z0 + 24; z < m.z0 + Match.SIZE - 24; z += 2) {
				double far = Double.MAX_VALUE;
				for (Building b : m.buildings) far = Math.min(far, b.distanceTo(new Vec3(x, 80, z)));
				for (Sites.Site site : m.sites.list) far = Math.min(far, Math.hypot(site.pos().x - x, site.pos().z - z));
				for (StarshardField field : m.fields) far = Math.min(far, Math.hypot(field.core.getX() - x, field.core.getZ() - z));
				if (far < 30 || !any && far <= best) continue;
				int h = m.walk.height(x, z);
				for (int dx = -r - 9; dx <= r + 9; dx++) {
					for (int dz = -r - 2; dz <= r + 2; dz++) {
						if (!m.walk.dryReachable(x + dx, z + dz) || Math.abs(m.walk.height(x + dx, z + dz) - h) > 1) continue spot;
					}
				}
				if (any) spots.add(new int[]{x, z});
				else best = far;
				bx = x;
				bz = z;
			}
		}
		if (any) return spots.isEmpty() ? null : spots.get(m.level.getRandom().nextInt(spots.size()));
		return best < 0 ? null : new int[]{bx, bz};
	}

	/** Lab knob wall.loops: 1 = after the three squads, big squads go at rings on random spots until the test ends. */
	private static final boolean RING_LOOPS = Tune.f("wall.loops", 0f) > 0;

	/**
	 * Wall check: a building ringed by walls with no way in, far from everything, and a squad sent at it. It must break an
	 * opening, go through it and hit the building, and leave the rest of the ring alone.
	 */
	private static void selftestWalls(Match m) {
		if (m.playTicks == 20 * 12) {
			testRing.clear();
			testBreakers.clear();
			ringed = null;
			ringAt = null;
			Faction hearth = m.faction(Side.HEARTH);
			if (hearth == null || m.walk == null) return;
			ringAt = ringSpot(m, false);
			if (ringAt == null) {
				LightVsBlight.LOGGER.info("LVB SELFTEST: wall check skipped, no flat ground on this map");
				return;
			}
			ringStage = 0;
			ringUp = m.playTicks;
		}
		if (ringAt != null && ringed == null && m.playTicks == ringUp) {
			Faction hearth = m.faction(Side.HEARTH);
			Faction foe = pair(m)[0].side == Side.HEARTH ? pair(m)[1] : pair(m)[0];
			final int r = 5, bx = ringAt[0], bz = ringAt[1];
			testRing.clear();
			testBreakers.clear();
			ringed = m.place(hearth, BuildingType.GENERATOR, bx, bz);
			ringed.testOnly = true;
			while (!ringed.complete) ringed.tickRise(m.level);
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
					Building w = m.place(hearth, dx == 0 && dz == r ? BuildingType.GATE : BuildingType.WALL, bx + dx, bz + dz);
					w.testOnly = true;
					while (!w.complete) w.tickRise(m.level);
					testRing.add(w);
				}
			}
			ringedHp = ringed.hp;
			// three squads in turn: six foot soldiers, the big ones alone, then a mixed horde that has to bring the building down
			java.util.List<UnitType> squad = new java.util.ArrayList<>();
			UnitType big = foe.side == Side.BLIGHT ? UnitType.WARDEN : UnitType.HOGLIN;
			for (int i = 0; i < (ringStage == 0 ? 6 : ringStage == 1 ? 0 : 14); i++) squad.add(basicFighter(foe.side));
			for (int i = 0; i < (ringStage == 0 ? 0 : big == UnitType.WARDEN ? 1 : 3); i++) squad.add(big);
			for (int i = 0; i < squad.size(); i++) {
				Unit u = m.spawnUnit(foe, squad.get(i), new Vec3(bx + r + 6.5 + i / 6, m.walk.height(bx + r + 7, bz) + 1, bz - 2.5 + i % 6));
				if (u == null) continue;
				u.aiIgnore = true;
				u.testNoTurn = true;
				u.orderMove(ringed.center(), true);
				testBreakers.add(u);
			}
		}
		if (ringed != null && m.playTicks > ringUp && (m.playTicks - ringUp) % 100 == 0) {
			long down = testRing.stream().filter(b -> b.destroyed).count();
			LightVsBlight.LOGGER.info("LVB SELFTEST: wall check {} at {} s, {} of {} wall blocks down, building at {} of {}, squad {}", RING_SQUADS[ringStage], (m.playTicks - ringUp) / 20, down, testRing.size(),
					Math.round(ringed.hp), Math.round(ringedHp), testBreakers.stream().filter(Unit::alive).map(u -> Math.round(ringed.distanceTo(u.pos())) + "b " + u.order).toList());
			boolean hit = ringed.hp < ringedHp;
			if (!hit && ((m.playTicks - ringUp) % 200 == 0 && down > 0 || (m.playTicks - ringUp) % 400 == 0)) {
				// an opening, and still nobody at the building: what does the gap look like, and what are they doing?
				for (Building b : testRing) {
					if (!b.destroyed) continue;
					StringBuilder ground = new StringBuilder();
					for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
						int x = b.minX() + dx, z = b.minZ() + dz;
						ground.append(' ').append(m.walk.height(x, z)).append(m.walk.free(x, z) ? "" : "x").append(m.groundBlockY(x, z) != m.walk.height(x, z) ? "(now " + m.groundBlockY(x, z) + ")" : "");
					}
					LightVsBlight.LOGGER.info("LVB SELFTEST: wall check gap at {},{}: heights around it{} (x: not walkable)", b.minX(), b.minZ(), ground);
				}
				for (Unit u : testBreakers) if (u.alive()) LightVsBlight.LOGGER.info("LVB SELFTEST: wall check unit {} | {} | {}", u.wallDiag(), u.stallDiag(), u.walkTrace());
			}
			boolean done = ringStage == 2 ? ringed.destroyed || ringed.hp <= 0 : hit;
			int most = ringStage == 0 ? 4 : 10;
			if (done || m.playTicks - ringUp >= 20 * 60) {
				LightVsBlight.LOGGER.info("LVB SELFTEST: wall check {} {} after {} s, {} blocks down", RING_SQUADS[ringStage], done && down <= most ? "passed" : "FAILED",
						(m.playTicks - ringUp) / 20, down);
				if (!done) unitProblems.add(RING_SQUADS[ringStage] + " didn't get through a ring of walls (" + down + " blocks down)");
				else if (down > most) unitProblems.add(RING_SQUADS[ringStage] + " broke " + down + " wall blocks to get in");
				for (Unit u : testBreakers) if (u.alive()) u.mob.discard();
				for (Building b : testRing) if (!b.destroyed) m.removeQuietly(b);
				if (!ringed.destroyed) m.removeQuietly(ringed);
				ringed = null;
				if (++ringStage > 2) {
					ringAt = RING_LOOPS && m.playTicks < 20 * 410 ? ringSpot(m, true) : null;
					ringStage = 1;
				} else if (RING_LOOPS && ringStage == 2 && m.playTicks > 20 * 90) {
					ringAt = m.playTicks < 20 * 410 ? ringSpot(m, true) : null;
					ringStage = 1;
				}
				ringUp = m.playTicks + 40;
			}
		}
	}

	private static final java.util.Map<Side, Float> repairFrom = new java.util.EnumMap<>(Side.class);
	private static Sites.Site testVillageH, testVillageB, testDen, testDenB;
	private static final java.util.Map<Unit, Vec3> testMarchers = new java.util.HashMap<>();
	/** Tech check: the new mounted units and when the Storm Call test ran. */
	private static final java.util.Map<Unit, Vec3> testRiders = new java.util.HashMap<>();
	private static int stormTestAt = -1;
	private static final java.util.List<Unit> stormCreepers = new java.util.ArrayList<>();
	private static Vec3 marchGoal;
	private static final java.util.List<Unit> testMercs = new java.util.ArrayList<>();

	public static Match current() {
		return current;
	}

	public static void registerEvents() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			if (FullGame.ON) {
				startFullGame(server);
				return;
			}
			if (Duels.ON) {
				ServerLevel arena = server.getLevel(ARENA);
				if (arena == null) {
					LightVsBlight.LOGGER.info("LVB DUEL DONE: arena dimension missing");
					server.halt(false);
					return;
				}
				Side[] s = Duels.sides();
				int[] origin = findArenaOrigin(arena, RandomSource.create(99));
				MatchSettings ms = new MatchSettings(s[0], MatchSettings.Difficulty.HARD, MatchSettings.DayLength.NORMAL, 0, false,
						MatchSettings.Forests.NATURAL, 1f, s[1]);
				current = new Match(server, arena, origin[0], origin[1], ms);
				current.duelMode = true;
				current.beginPreparing();
				return;
			}
			if (!SELFTEST) return;
			ServerLevel arena = server.getLevel(ARENA);
			if (arena == null) {
				selftestResult(server, false, "arena dimension missing");
				return;
			}
			int[] origin = findArenaOrigin(arena, RandomSource.create(SELFTEST_SEED));
			LightVsBlight.LOGGER.info("LVB SELFTEST: starting AI vs AI match at {} {} ({})", origin[0], origin[1], SELFTEST_SETTINGS.summary());
			MatchSettings ts = MatchSettings.decode(SELFTEST_SETTINGS.encode()); // round-trips the wire format
			if (!ts.equals(SELFTEST_SETTINGS)) LightVsBlight.LOGGER.warn("LVB SELFTEST: settings didn't survive encoding: {} vs {}", ts, SELFTEST_SETTINGS);
			current = new Match(server, arena, origin[0], origin[1], ts);
			current.beginPreparing();
		});

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (shotsDelay > 0 && --shotsDelay == 0 && shotsPlayer != null) {
				// "hearth" or "hearth:nether": the camera's side, then (optionally) the opponent
				String[] parts = SHOTS.split(":");
				Side side = Side.byName(parts[0]);
				Side foe = parts.length > 1 ? Side.byName(parts[1]) : null;
				if (side == null) side = Side.HEARTH;
				// with a named opponent the fog is off, so the camera can show the enemy's base too
				MatchSettings ms = foe == null || foe == side ? MatchSettings.defaults(side)
						: new MatchSettings(side, MatchSettings.Difficulty.HARD, MatchSettings.DayLength.NORMAL, 2000, false, MatchSettings.Forests.THINNED, 1f, foe);
				String err = start(shotsPlayer, ms);
				LightVsBlight.LOGGER.info("LVB SHOTS: skirmish started {}", err == null ? "ok" : err);
			}
			Lobby.tick(server);
			if (current == null) return;
			if (AUTOPILOT && current.playTicks == 20 * 277) {
				Faction n = current.faction(Side.NETHER);
				if (n != null && n.enemy() != null && n.enemy().basePos != null) current.showWither(n, n.enemy().basePos);
			}
			if (AUTOPILOT && current.playTicks == 20 * 60) {
				// talked to an outpost, so the Units tab shows the bands
				for (Faction t : current.factions()) for (Sites.Site s : current.sites.list) {
					if (t.side != Side.BLIGHT && s.kind == Sites.Kind.OUTPOST) current.sites.forceContact(s, t.side);
				}
			}
			if (AUTOPILOT && current.playTicks == 20 * 235) {
				// something new to look at: a Giant beside the Blight's yard, whatever the AI built by then
				Faction b = current.faction(Side.BLIGHT);
				if (b != null && b.constructionYard() != null) {
					Unit g = current.spawnUnit(b, UnitType.GIANT, b.constructionYard().center().add(9, 0, 9));
					Unit z = current.spawnUnit(b, UnitType.ZOMBIE, b.constructionYard().center().add(11, 0, 9)); // for size
					if (g != null) g.aiIgnore = true;
					if (z != null) z.aiIgnore = true;
				}
			}
			tickMissing(server);
			if (current == null) return;
			if (!SHOTS.isEmpty() && current.phase == Match.Phase.PLAYING) {
				if (current.playTicks == 20 * 200) current.setTimeOfDay(14000);
				if (current.playTicks == 20 * 260) current.setTimeOfDay(1000);
			}
			// paused (tick freeze): the match stands still too; orders still arrive and wait
			if (current.paused && current.phase == Match.Phase.PLAYING) return;
			try {
				current.tick();
			} catch (Throwable t) {
				LightVsBlight.LOGGER.error("Shardfall match crashed; ending it", t);
				if (SELFTEST) selftestResult(server, false, "exception: " + t);
				finish(server);
				if (FullGame.ON) {
					LightVsBlight.LOGGER.info("LVB FULL CRASH: the match crashed");
					FullGame.next(server);
				}
				return;
			}
			if (SELFTEST && current != null) selftestTick(server);
			if (Duels.ON && current != null) Duels.tick(server, current);
			if (FullGame.ON && current != null) FullGame.tick(server, current);
			if (current != null && current.phase == Match.Phase.DONE) finish(server);
		});

		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			if (current != null) finish(server);
			Lobby.clear();
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.getPlayer();
			boolean inMatch = current != null && current.commanders.containsKey(player.getUUID());
			if (!inMatch) restore(server, player);
			Lobby.onJoin(player);
			if (!SHOTS.isEmpty() && current == null && shotsDelay < 0) {
				shotsPlayer = player;
				shotsDelay = 60;
			}
		});

		// a connection that breaks off is reported from the network's thread: the match may only be touched from the server's
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ServerPlayer player = handler.getPlayer();
			if (server.isSameThread()) disconnected(server, player);
			else server.execute(() -> disconnected(server, player));
		});

		ServerLivingEntityEvents.MOB_CONVERSION.register((previous, converted, params) -> {
			if (current != null) current.onConversion(previous, converted);
		});
	}

	private static void disconnected(MinecraftServer server, ServerPlayer player) {
		UUID id = player.getUUID();
		Lobby.leave(server, id, true);
		if (current == null || !current.commanders.containsKey(id)) return;
		if (current.versus && current.phase != Match.Phase.ENDING && current.phase != Match.Phase.DONE) {
			lostPlayer(server, player);
			return;
		}
		// Their return trip is saved on disk; they'll be sent home when they log back in.
		current.commanders.remove(id);
		if (current.commanders.isEmpty()) {
			current.cleanup();
			current = null;
		}
	}

	// ------------------------------------------------------------ self-test

	private static void selftestTick(MinecraftServer server) {
		Match m = current;
		selftestTicks++;
		if (m.phase == Match.Phase.PREPARING && selftestTicks > 20 * 240) {
			selftestResult(server, false, "battlefield never finished preparing");
			return;
		}
		for (Faction f : m.factions()) {
			peakBuildings[f.side.ordinal()] = Math.max(peakBuildings[f.side.ordinal()], f.buildings.size());
			if (f.side == Side.BLIGHT && f.has(BuildingType.TAP)) sawTap = true;
		}
		if (m.playTicks > 0 && m.playTicks % 400 == 0) LightVsBlight.LOGGER.info("LVB SELFTEST: {}", summary(m));
		selftestNewUnits(m);
		selftestSites(m);
		selftestMarch(m);
		selftestSpeed(m);
		selftestTech(m);
		selftestMercenaries(m);
		selftestMedics(m);
		selftestOrders(m);
		// Initiative check: a zombie strolls past idle Hearth militia on a plain move order. They should go for it.
		if (m.playTicks == 200) {
			Faction[] fs = pair(m);
			double x = 0, z = 0;
			int n = 0;
			for (Unit u : fs[0].units) {
				if (u.alive() && u.type.role == UnitType.Role.FIGHTER && !u.type.isFlyer()) {
					x += u.pos().x;
					z += u.pos().z;
					n++;
				}
			}
			if (n > 0) {
				Vec3 c = new Vec3(x / n, 0, z / n);
				passerby = m.spawnUnit(fs[1], basicFighter(fs[1].side), c.add(-18, 0, 8));
				if (passerby != null) {
					passerby.aiIgnore = true;
					passerby.orderMove(c.add(18, 0, 8), false);
				}
				LightVsBlight.LOGGER.info("LVB SELFTEST: initiative check, a {} walking past {} {} fighters", basicFighter(fs[1].side), n, fs[0].side);
			}
		}
		if (m.playTicks == 600 && passerby != null) {
			initiativeOk = !passerby.alive() || passerby.lastAttacker != null;
			LightVsBlight.LOGGER.info("LVB SELFTEST: initiative check {} (zombie alive={}, attacked={})",
					initiativeOk ? "passed" : "FAILED", passerby.alive(), passerby.lastAttacker != null);
		}
		// Repair check: every side can mend a building for Starshard
		if (m.playTicks == 700) {
			for (Faction f : pair(m)) {
				Building yard = f.constructionYard();
				if (yard == null || !yard.complete) continue;
				yard.hp -= 300;
				yard.repairing = true;
				f.shards += 60; // a repair waits while there is nothing to pay with
				repairFrom.put(f.side, yard.hp);
			}
		}
		if (m.playTicks > 700 && m.playTicks < 900) for (Faction f : pair(m)) f.shards = Math.max(f.shards, 5); // the AI spends its last on other things
		if (m.playTicks == 900) {
			for (Faction f : pair(m)) {
				Building yard = f.constructionYard();
				if (yard == null || !repairFrom.containsKey(f.side)) continue;
				float gain = yard.hp - repairFrom.get(f.side);
				LightVsBlight.LOGGER.info("LVB SELFTEST: repair check, {} mended {} in 10 s for {} Starshard", f.side, Math.round(gain), f.spent.getOrDefault("repairs", 0));
				if (gain < 50 && m.tick - yard.lastHurtTick > 200) unitProblems.add("the " + f.side + " couldn't repair its yard");
			}
			repairFrom.clear();
		}
		// Gate check: an enemy set down beside the test gate must shut it (the passerby above often dies before it gets near).
		if (m.playTicks == 625 && gatePlaced && m.gateToggles == 0) {
			Faction foe = pair(m)[0].side == Side.HEARTH ? pair(m)[1] : pair(m)[0];
			for (Building b : m.buildings) {
				if (b.type != BuildingType.GATE || !b.complete || b.destroyed) continue;
				gateTester = m.spawnUnit(foe, basicFighter(foe.side), b.center().add(0, 0, 4));
				if (gateTester != null) gateTester.aiIgnore = true;
				break;
			}
		}
		if (m.playTicks == 660 && gateTester != null) {
			LightVsBlight.LOGGER.info("LVB SELFTEST: gate check, toggles={} with a {} {} blocks away", m.gateToggles, gateTester.type,
					Math.round(m.buildings.stream().filter(b -> b.type == BuildingType.GATE).mapToDouble(b -> b.distanceTo(gateTester.pos())).min().orElse(-1)));
			gateTester.mob.discard();
			gateTester = null;
		}
		selftestWalls(m);
		selftestBreach(m);
		// Day/night check: pause the world clock (as in a world with the daylight cycle off), fall into a late night,
		// and make sure the day still comes back and the world clock is carried along with the match.
		if (m.playTicks == 20 * 50) {
			m.command("execute in " + m.level.dimension().identifier() + " run time pause");
			LightVsBlight.LOGGER.info("LVB SELFTEST: day/night check, world clock paused at {}", m.worldClock());
		}
		if (m.playTicks == 20 * 60) m.setTimeOfDay(21500);
		if (m.playTicks == 20 * 65 || m.playTicks == 20 * 150) {
			long clock = m.worldClock();
			long clockTod = clock == Long.MIN_VALUE ? -1 : Math.floorMod(clock, Match.DAY_TICKS);
			boolean wantNight = m.playTicks == 20 * 65;
			boolean ok = m.night == wantNight && (clock == Long.MIN_VALUE || Math.abs(clockTod - m.timeOfDay()) < 40);
			LightVsBlight.LOGGER.info("LVB SELFTEST: day/night check at {}s: night={} (want {}), match time {}, world clock {} ({}) {}",
					m.playTicks / 20, m.night, wantNight, m.timeOfDay(), clockTod, clock, ok ? "ok" : "FAILED");
			if (!ok) dayNightOk = false;
			else if (dayNightOk == null && !wantNight) dayNightOk = true;
		}
		if (m.playTicks >= SELFTEST_PLAY_TICKS || m.phase == Match.Phase.ENDING) {
			StringBuilder problems = new StringBuilder();
			for (Side side : m.settings.sides()) {
				if (peakBuildings[side.ordinal()] < 4) problems.append(side).append(" peaked at ").append(peakBuildings[side.ordinal()]).append(" buildings; ");
			}
			if (m.deliveries == 0) problems.append("no Starshard was ever delivered; ");
			for (StarshardField field : m.fields) {
				int reachable = 0;
				for (net.minecraft.core.BlockPos c : field.crystals) if (m.walk.reachable(c.getX(), c.getZ())) reachable++;
				LightVsBlight.LOGGER.info("LVB SELFTEST: field {} has {} crystals, {} reachable; core {},{},{} (arena coords)", field.index,
						field.crystals.size(), reachable, field.core.getX() - m.x0, field.core.getY(), field.core.getZ() - m.z0);
				if (field.crystals.size() < 8 || reachable < field.crystals.size()) problems.append("field ").append(field.index).append(" is not fully reachable; ");
			}
			for (Faction f : m.factions()) {
				// the ground in front of the base must be mostly walkable (one tree or rock on the exact spot used to fail this)
				if (f.basePos != null && m.walk.reachableShare((int) Math.floor(f.basePos.x), (int) Math.floor(f.basePos.z) + 8, 4) < 0.25) {
					int bx = (int) Math.floor(f.basePos.x), bz = (int) Math.floor(f.basePos.z);
					LightVsBlight.LOGGER.info("LVB AI: {} base check: base {},{} (arena coords), reachable at z+6 {} z+7 {} z+8 {} z+10 {}, share around z+8 {}",
							f.side, bx - m.x0, bz - m.z0, m.walk.reachable(bx, bz + 6), m.walk.reachable(bx, bz + 7),
							m.walk.reachable(bx, bz + 8), m.walk.reachable(bx, bz + 10), m.walk.reachableShare(bx, bz + 8, 4));
					problems.append(f.side).append(" base is off the walkable region; ");
				}
			}
			if (!sawTap && m.has(Side.BLIGHT)) problems.append("BLIGHT never got a Tap running; ");
			if (m.sites.list.size() < 6) problems.append("only ").append(m.sites.list.size()).append(" of 6 sites were placed; ");
			for (Sites.Site s : m.sites.list) {
				// units hold a site from anywhere in its ring, so the ring must be mostly walkable ground
				boolean reach = m.walk.reachableShare(s.center.getX(), s.center.getZ(), (int) s.kind.radius) > 0.25;
				LightVsBlight.LOGGER.info("LVB SELFTEST: site {} {} at {},{} owner={} cleared={} guards={} reachable={}", s.index, s.kind,
						s.center.getX() - m.x0, s.center.getZ() - m.z0, s.owner, s.cleared, s.guards.size(), reach);
				if (!reach) problems.append("site ").append(s.index).append(" (").append(s.kind).append(") is off the walkable region; ");
			}
			LightVsBlight.LOGGER.info("LVB STUCK totals: {}", m.stuckCounts);
			LightVsBlight.LOGGER.info("LVB SELFTEST: sites changed hands {} times, mercenary bands hired {}, AI site squads hearth={} blight={}",
					m.sites.captures, m.sites.hires, pair(m)[0].ai == null ? -1 : pair(m)[0].ai.siteSquadsSent,
					pair(m)[1].ai == null ? -1 : pair(m)[1].ai.siteSquadsSent);
			if (m.kills + m.buildingHits == 0) problems.append("no combat happened; ");
			LightVsBlight.LOGGER.info("LVB SELFTEST: medics, {} heals by Clerics/Witches, {} golem repairs by Engineers, {} villagers turned into zombies",
					m.heals, m.golemRepairs, m.turnedVillagers);
			for (Faction f : m.factions()) {
				StringBuilder when = new StringBuilder();
				for (int l = 1; l <= f.level; l++) when.append(Tech.name(f.side, l)).append(" at ").append(f.levelReachedAt[l] / 20).append("s ");
				int off = 0;
				for (Unit u : f.units) {
					if (!u.alive() || u.type.role == UnitType.Role.DEPLOYER) continue;
					if (Math.abs(u.mob.getMaxHealth() - u.type.maxHp * f.hpMult() * m.researchHpMult(f, u.type)) > 0.6f) {
						off++;
						LightVsBlight.LOGGER.info("LVB SELFTEST: tech, {} {} ({}) has max health {}, want {}", f.side, u.type,
								u.mob.getType().toShortString(), u.mob.getMaxHealth(), u.type.maxHp * f.hpMult() * m.researchHpMult(f, u.type));
					}
				}
				Building yard = f.constructionYard();
				int match = 0, total = 0;
				if (yard != null && yard.restyleAt < 0) {
					for (Structures.Placement pl : yard.template) {
						total++;
						if (m.level.getBlockState(yard.origin.offset(pl.dx(), pl.dy(), pl.dz())) == pl.state()) match++;
					}
				}
				LightVsBlight.LOGGER.info("LVB SELFTEST: research {} has {}", f.side, f.research);
				LightVsBlight.LOGGER.info("LVB SELFTEST: economy {} earned {} {} from {} deliveries, spent {}, {} left, {} units lost ({} harvesters, {} zombified, {} called home in time), killed by {}",
						f.side, f.earned, f.earnedBy, f.deliveries, f.spent, f.shards, f.unitsLost, f.harvestersLost, f.zombified, f.recalls, f.lostTo);
				LightVsBlight.LOGGER.info("LVB SELFTEST: economy {} trained {}, died {}", f.side, f.trained, f.diedWhere);
				if (f.deliveries > 0) LightVsBlight.LOGGER.info("LVB SELFTEST: economy {} harvesters walk {} blocks/s, a round trip takes {} s on average",
						f.side, String.format("%.2f", f.harvestWalkDist / Math.max(1, f.harvestWalkTicks) * 20),
						f.trips == 0 ? "?" : String.valueOf(f.tripTicks / f.trips / 20));
				LightVsBlight.LOGGER.info("LVB SELFTEST: tech {} level {} ({}) {}; units off their level's health {}; yard look {}/{}; charged creepers used {}",
						f.side, f.level, Tech.name(f.side, f.level), when, off, match, total, f.side == Side.BLIGHT ? m.stormCalls : -1);
				if (f.level == 0) problems.append(f.side).append(" never climbed a tech level; ");
				if (off > 0) problems.append(off).append(' ').append(f.side).append(" units missed their tech-level health; ");
				if (total > 0 && match < total * 0.8) problems.append(f.side).append(" base kept its old look (").append(match).append('/').append(total).append("); ");
			}
			if (Boolean.FALSE.equals(initiativeOk)) problems.append("idle fighters ignored an enemy walking past; ");
			if (!Boolean.TRUE.equals(dayNightOk)) problems.append("night didn't turn back into day with the world clock paused; ");
			for (String p : unitProblems) problems.append(p).append("; ");
			if (gatePlaced && m.gateToggles == 0) problems.append("the test gate never closed on an enemy; ");
			LightVsBlight.LOGGER.info("LVB SELFTEST: gate toggles={}", m.gateToggles);
			Faction[] fs = pair(m);
			LightVsBlight.LOGGER.info("LVB SELFTEST: explored at the end {}={}% {}={}%", fs[0].side, Math.round(m.vision.exploredShare(fs[0].side) * 100),
					fs[1].side, Math.round(m.vision.exploredShare(fs[1].side) * 100));
			Faction hf = m.faction(Side.HEARTH);
			if (hf != null) LightVsBlight.LOGGER.info("LVB SELFTEST: hearth air raids dropped={} dock={} airships={} rainstorms={}",
					hf.ai != null ? hf.ai.raidsDropped : -1, hf.count(BuildingType.GHAST_DOCK), hf.countUnits(UnitType.AIRSHIP), m.rainstorms);
			Faction nf = m.faction(Side.NETHER);
			if (nf != null) {
				LightVsBlight.LOGGER.info("LVB SELFTEST: nether netherrack={} portals={} portal jumps={} zombified={} gluttons={} buildings={}",
						m.territory.groundCount(Side.NETHER), nf.count(BuildingType.PORTAL), m.portalJumps, m.zombified,
						nf.countUnits(UnitType.EMBER_GLUTTON), nf.buildings.size());
				if (m.territory.groundCount(Side.NETHER) < 200) problems.append("the Nether's netherrack never spread (").append(m.territory.groundCount(Side.NETHER)).append("); ");
			}
			LightVsBlight.LOGGER.info("LVB SELFTEST final: {}", summary(m));
			int hs = score(fs[0]), bs = score(fs[1]);
			LightVsBlight.LOGGER.info("LVB SELFTEST SCORE seed={} {}={} {}={} ratio={} winner={}", SELFTEST_SEED, fs[0].side, hs, fs[1].side, bs,
					String.format("%.2f", hs / (double) Math.max(1, bs)), m.winner == null ? "none" : m.winner);
			selftestResult(server, problems.length() == 0, problems.length() == 0 ? "all checks passed" : problems.toString());
		}
	}

	/**
	 * Holding the ground: three basic fighters of each side walk into the village and the Beast Den nearest its base. By
	 * 65 s the villages and dens should be theirs, by 100 s each den should have made its owner's animal. Then the first
	 * side takes the second side's den, and by 135 s that den must make the first side's animals instead.
	 */
	private static void selftestSites(Match m) {
		Faction[] fs = pair(m);
		Faction a = fs[0], b = fs[1];
		if (m.playTicks == 20 * 32) {
			testVillageH = nearestSite(m, Sites.Kind.VILLAGE, a.basePos);
			testVillageB = nearestSite(m, Sites.Kind.VILLAGE, b.basePos);
			testDen = nearestSite(m, Sites.Kind.DEN, a.basePos);
			testDenB = nearestSite(m, Sites.Kind.DEN, b.basePos);
			if (testDenB == testDen) testDenB = null;
			if (testVillageH != null) for (int i = 0; i < 3; i++) testSquad(m.spawnUnit(a, basicFighter(a.side), testVillageH.pos().add(i * 1.5 - 1.5, 0, 2)));
			if (testVillageB != null && testVillageB != testVillageH) {
				for (int i = 0; i < 3; i++) testSquad(m.spawnUnit(b, basicFighter(b.side), testVillageB.pos().add(i * 1.5 - 1.5, 0, 2)));
			}
			if (testDen != null) for (int i = 0; i < 2; i++) testSquad(m.spawnUnit(a, basicFighter(a.side), testDen.pos().add(i * 1.5, 0, 1.5)));
			if (testDenB != null) for (int i = 0; i < 2; i++) testSquad(m.spawnUnit(b, basicFighter(b.side), testDenB.pos().add(i * 1.5, 0, 1.5)));
			LightVsBlight.LOGGER.info("LVB SELFTEST: site check, squads sent to villages {} ({}) and {} ({}), den {}", testVillageH == null ? -1 : testVillageH.index,
					a.side, testVillageB == null ? -1 : testVillageB.index, b.side, testDen == null ? -1 : testDen.index);
		}
		if (m.playTicks == 20 * 65) {
			if (testVillageH != null) {
				LightVsBlight.LOGGER.info("LVB SELFTEST: site check, {} village {} owner={} progress={}", a.side, testVillageH.index, testVillageH.owner, testVillageH.progress);
				if (testVillageH.owner != a.side) unitProblems.add(a.side + " units holding a village didn't take it");
			} else {
				unitProblems.add("no village to test");
			}
			if (testVillageB != null && testVillageB != testVillageH) {
				LightVsBlight.LOGGER.info("LVB SELFTEST: site check, {} village {} owner={} progress={}", b.side, testVillageB.index, testVillageB.owner, testVillageB.progress);
				if (testVillageB.owner != b.side) unitProblems.add(b.side + " units holding a village didn't take it");
			}
			checkDen(testDen, a.side, false, m.tick);
			checkDen(testDenB, b.side, false, m.tick);
			for (Unit u : siteSquads) u.aiIgnore = false;
		}
		if (m.playTicks == 20 * 100) {
			checkDen(testDen, a.side, true, m.tick);
			checkDen(testDenB, b.side, true, m.tick);
			checkVillage(testVillageH, a.side, m.tick);
			if (testVillageB != testVillageH) checkVillage(testVillageB, b.side, m.tick);
			denRaid.clear();
			if (testDenB != null && testDenB.owner == b.side) {
				for (Unit u : new java.util.ArrayList<>(b.units)) if (testDenB.distanceTo(u.pos()) < 16) u.mob.discard();
				for (int i = 0; i < 3; i++) {
					Unit u = m.spawnUnit(a, basicFighter(a.side), testDenB.pos().add(i * 1.5 - 1.5, 0, 2));
					if (u == null) continue;
					u.aiIgnore = true;
					denRaid.add(u);
				}
			}
		}
		if (m.playTicks == 20 * 135 && !denRaid.isEmpty()) {
			if (denRaid.stream().anyMatch(Unit::alive)) checkDen(testDenB, a.side, true, m.tick);
			for (Unit u : denRaid) if (u.alive()) u.mob.discard();
			for (Unit u : new java.util.ArrayList<>(testDenB.volunteers)) if (u.alive()) u.mob.discard();
			m.sites.release(testDenB);
		}
	}

	private static final java.util.List<Unit> denRaid = new java.util.ArrayList<>();

	/** A village someone took: its scenery is gone (it looked like units that take no orders) and it gives units. */
	private static void checkVillage(Sites.Site v, Side side, int tick) {
		if (v == null || v.owner != side) return;
		LightVsBlight.LOGGER.info("LVB SELFTEST: site check, village {} for {}: made={} scenery={}", v.index, side, v.made, v.decor.size());
		if (!v.decor.isEmpty()) unitProblems.add("a village " + side + " holds still has its scenery villagers");
		if (v.made == 0 && tick > v.nextVolunteerTick + 40) unitProblems.add("the village " + side + " holds gave no units");
	}

	private static void checkDen(Sites.Site den, Side side, boolean animals, int tick) {
		if (den == null) return;
		String made = den.volunteers.stream().map(u -> u.type.displayName).toList().toString();
		LightVsBlight.LOGGER.info("LVB SELFTEST: site check, den {} for {}: owner={} progress={} made={} alive={}", den.index, side, den.owner, den.progress, den.made, made);
		if (den.owner != side) unitProblems.add(side + " units holding a den didn't take it");
		else if (animals && (den.made == 0 && tick > den.nextVolunteerTick + 40 || den.volunteers.stream().anyMatch(u -> u.type != Sites.denAnimal(side)))) unitProblems.add("the den " + side + " holds made none of its animals");
	}

	/** Site-test units stay put (the AI would march them off) until the check is done. */
	private static final java.util.List<Unit> siteSquads = new java.util.ArrayList<>();

	private static void testSquad(Unit u) {
		if (u == null) return;
		u.aiIgnore = true;
		siteSquads.add(u);
	}

	/**
	 * Map 42 only (it changes the match). At 70 s the Hearth has talked to its nearest outpost, hires Pillagers there and
	 * sends them at the Heart: they must turn up, head off, and leave when their contract runs out. Three test zombies
	 * walk into the other outpost: the raiders must leave them alone (no war unless attacked) and the Blight must
	 * consume the outpost for its Starshard.
	 */
	private static void selftestMercenaries(Match m) {
		if (SELFTEST_SEED != 42L) return;
		Faction hearth = m.faction(Side.HEARTH), blight = m.faction(Side.BLIGHT);
		if (hearth == null || blight == null) return;
		if (m.playTicks == 20 * 70) {
			Sites.Site outpost = nearestSite(m, Sites.Kind.OUTPOST, hearth.basePos);
			if (outpost != null && !outpost.cleared) {
				m.sites.forceContact(outpost, Side.HEARTH);
				hearth.shards += 400;
				java.util.Set<Unit> before = new java.util.HashSet<>(hearth.units);
				Building heart = blight.constructionYard();
				String err = m.sites.hire(hearth, Sites.Band.PILLAGERS, heart != null ? heart.center() : blight.basePos);
				for (Unit u : hearth.units) if (!before.contains(u) && u.expiresAt > 0) testMercs.add(u);
				for (Unit u : testMercs) u.aiIgnore = true;
				LightVsBlight.LOGGER.info("LVB SELFTEST: mercenary check, HEARTH hired at outpost {}: {}", outpost.index, err == null ? "ok" : err);
				if (err != null) unitProblems.add("HEARTH couldn't hire mercenaries: " + err);
				if (testMercs.isEmpty()) unitProblems.add("no mercenaries turned up");
				hearth.shards += Sites.Band.PILLAGERS.cost;
				String again = m.sites.hire(hearth, Sites.Band.PILLAGERS, null);
				hearth.shards -= Sites.Band.PILLAGERS.cost;
				LightVsBlight.LOGGER.info("LVB SELFTEST: mercenary check, hiring the same band again: {}", again == null ? "ok" : again);
				if (again == null) unitProblems.add("the same mercenaries could be hired twice in a row");
				mercStart.clear();
				for (Unit u : testMercs) mercStart.put(u, u.pos());
			}
			String bl = m.sites.hire(blight, Sites.Band.PILLAGERS, null);
			if (bl == null) unitProblems.add("the Blight was able to hire pillagers");
			consumeSite = null;
			for (Sites.Site s : m.sites.list) {
				if (s.kind == Sites.Kind.OUTPOST && !s.cleared && s != outpost) consumeSite = s;
			}
			if (consumeSite != null) {
				consumeLoot = blight.shards;
				for (int i = 0; i < 3; i++) {
					Unit z = m.spawnUnit(blight, UnitType.ZOMBIE, consumeSite.pos().add(i * 1.5 - 1.5, 0, 3));
					if (z == null) continue;
					z.aiIgnore = true;
					consumers.add(z);
				}
				LightVsBlight.LOGGER.info("LVB SELFTEST: outpost check, {} zombies walk into outpost {} ({} guards)", consumers.size(), consumeSite.index,
						consumeSite.guards.size());
			}
		}
		if (m.playTicks == 20 * 100) {
			double moved = 0;
			for (Unit u : testMercs) if (u.alive() && mercStart.containsKey(u)) moved = Math.max(moved, u.pos().distanceTo(mercStart.get(u)));
			LightVsBlight.LOGGER.info("LVB SELFTEST: mercenary check, the band went {} blocks toward its target ({} of {} alive)", Math.round(moved), testMercs.stream().filter(Unit::alive).count(), testMercs.size());
			for (Unit u : testMercs) if (u.alive()) LightVsBlight.LOGGER.info("LVB SELFTEST: mercenary check, {} | {}", u.stallDiag(), u.walkTrace());
			if (testMercs.stream().anyMatch(Unit::alive) && moved < 10) unitProblems.add("hired mercenaries didn't head for their target");
		}
		if (m.playTicks == 20 * 110 && consumeSite != null) {
			int alive = 0;
			for (Unit z : consumers) if (z.alive()) alive++;
			LightVsBlight.LOGGER.info("LVB SELFTEST: outpost check, outpost {} consumed={} by {}, zombies alive {}/{}, Blight provoked it {}, shards +{}",
					consumeSite.index, consumeSite.cleared, consumeSite.ruinedBy, alive, consumers.size(), consumeSite.provoked.contains(Side.BLIGHT),
					blight.shards - consumeLoot);
			if (consumeSite.ruinedBy != Side.BLIGHT && !consumeSite.provoked.contains(Side.HEARTH)) unitProblems.add("the Blight didn't consume the outpost it stood in");
			if (consumeSite.provoked.contains(Side.BLIGHT)) unitProblems.add("the outpost went to war with the Blight without being attacked");
			for (Unit z : consumers) if (z.alive()) z.aiIgnore = false;
		}
		if (m.playTicks == 20 * (70 + Sites.MERC_SECONDS + 5)) {
			int left = 0;
			for (Unit u : testMercs) if (u.alive()) left++;
			LightVsBlight.LOGGER.info("LVB SELFTEST: mercenary check, {} of {} hired raiders still around after their contract", left, testMercs.size());
			if (left > 0) unitProblems.add("mercenaries didn't leave when their contract ran out");
		}
	}

	private static final java.util.Map<Unit, Vec3> mercStart = new java.util.HashMap<>();
	private static final java.util.List<Unit> consumers = new java.util.ArrayList<>();
	private static Sites.Site consumeSite;
	private static int consumeLoot;

	private static final java.util.List<Unit> orderSquad = new java.util.ArrayList<>(), orderFoes = new java.util.ArrayList<>();
	private static final java.util.List<Vec3> orderFrom = new java.util.ArrayList<>();
	private static Vec3 orderTo, orderAt;
	private static Building pullFrom;
	private static final java.util.List<Unit> pulled = new java.util.ArrayList<>(), pulledOld = new java.util.ArrayList<>();

	/**
	 * Pulled off a building: at 172 s two pairs of Iron Golems attack an enemy building; at 178 s both are told to go 12
	 * blocks away, one pair as a commander does it, the other by the rules before v0.37. Fourteen seconds later the first
	 * pair must still be there (the other goes straight back to the building: Zac's "locked on that task").
	 */
	private static void selftestPullBack(Match m, Faction a) {
		if (a.side != Side.HEARTH || orderAt == null) return;
		if (m.playTicks == 20 * 172) {
			pulled.clear();
			pulledOld.clear();
			pullFrom = m.place(a.enemy(), a.enemy().side == Side.BLIGHT ? BuildingType.SHRIEKER : BuildingType.FORTRESS, (int) Math.floor(orderAt.x), (int) Math.floor(orderAt.z));
			pullFrom.testOnly = true;
			while (!pullFrom.complete) pullFrom.tickRise(m.level);
			pullFrom.hp = 20000;
			for (int i = 0; i < 4; i++) {
				Unit u = m.spawnUnit(a, UnitType.IRON_GOLEM, pullFrom.door().add(i * 1.6 - 2.4, 0, 1));
				if (u == null) continue;
				u.aiIgnore = true;
				u.orderAttack(pullFrom);
				(i % 2 == 0 ? pulled : pulledOld).add(u);
			}
		}
		if (pullFrom == null) return;
		if (m.playTicks == 20 * 178) {
			Vec3 dir = orderTo.subtract(orderAt).normalize(), to = orderAt.add(dir.scale(12));
			// one by a plain move, one by an attack-move (F)
			for (int i = 0; i < pulled.size(); i++) if (pulled.get(i).alive())
				m.handleAction(null, a, new com.lightvsblight.net.Net.ActionPayload(i == 0 ? "move" : "amove", "", new int[]{pulled.get(i).mob.getId()}, to.x, to.y, to.z, -1, -1));
			for (Unit u : pulledOld) u.orderMove(to, true); // F by the old rules: it never leaves the building
		}
		if (m.playTicks == 20 * 181 || m.playTicks == 20 * 185 || m.playTicks == 20 * 192) {
			String now = pulled.stream().filter(Unit::alive).map(u -> Math.round(pullFrom.distanceTo(u.pos())) + "b " + u.order).toList().toString();
			String old = pulledOld.stream().filter(Unit::alive).map(u -> Math.round(pullFrom.distanceTo(u.pos())) + "b " + u.order).toList().toString();
			LightVsBlight.LOGGER.info("LVB SELFTEST: order check, pulled off a building {} s ago, distance to it: {}; by the old rules: {}", m.playTicks / 20 - 178, now, old);
			if (m.playTicks == 20 * 192) {
				// (one that never got away, set down inside a building or against a cliff, says nothing about going back)
				for (Unit u : pulled) if (u.alive() && u.order == Unit.Order.IDLE && pullFrom.distanceTo(u.pos()) < 3.5) unitProblems.add("a unit pulled off a building went back to it");
				for (Unit u : pulled) if (u.alive()) u.mob.discard();
				for (Unit u : pulledOld) if (u.alive()) u.mob.discard();
				if (!pullFrom.destroyed) m.removeQuietly(pullFrom);
				pullFrom = null;
			}
		}
	}

	/**
	 * Orders in the middle of a fight: at 150 s three heavies of the first side are set among four enemies; two seconds
	 * later a commander's attack-move (F) sends them 16 blocks off. A second on they must be under way, and six seconds after
	 * that they must be there, not back in the fight.
	 */
	private static void selftestOrders(Match m) {
		Faction a = null;
		for (Faction f : m.factions()) if (a == null) a = f;
		if (a == null || a.basePos == null || a.enemy() == null) return;
		if (m.playTicks == 20 * 150) {
			orderSquad.clear();
			orderFoes.clear();
			orderFrom.clear();
			orderTo = null;
			// open ground with a straight walk of 16 blocks, near the base
			Vec3 at = null;
			for (int i = 0; i < 48 && at == null; i++) {
				double ang = i * Math.PI / 8, r = 26 + i / 16 * 6;
				Vec3 p = a.basePos.add(Math.cos(ang) * r, 0, Math.sin(ang) * r);
				if (m.walk == null || !m.inArena(p.x, p.z, 20)) continue;
				for (int k = 0; k < 8 && at == null; k++) {
					Vec3 q = p.add(Math.cos(k * Math.PI / 4) * 16, 0, Math.sin(k * Math.PI / 4) * 16);
					if (!m.inArena(q.x, q.z, 4) || !m.walk.straightWalk(p.x, p.z, q.x, q.z, true)) continue;
					at = p;
					orderTo = q;
				}
			}
			if (at == null) {
				LightVsBlight.LOGGER.info("LVB SELFTEST: order check skipped, no open ground");
				return;
			}
			UnitType heavy = a.side == Side.HEARTH ? UnitType.IRON_GOLEM : a.side == Side.BLIGHT ? UnitType.GIANT : UnitType.PIGLIN_BRUTE;
			UnitType foot = a.enemy().side == Side.HEARTH ? UnitType.MILITIA : a.enemy().side == Side.BLIGHT ? UnitType.ZOMBIE : UnitType.PIGLIN;
			for (int i = 0; i < 3; i++) {
				Unit u = m.spawnUnit(a, heavy, at.add(i * 2 - 2, 0, 0));
				if (u == null) continue;
				u.aiIgnore = true;
				orderAt = at;
				orderSquad.add(u);
			}
			for (int i = 0; i < 4; i++) {
				Unit u = m.spawnUnit(a.enemy(), foot, at.add(i * 1.5 - 2.2, 0, 1.8));
				if (u == null) continue;
				u.aiIgnore = true;
				orderFoes.add(u);
			}
		}
		if (orderTo == null) return;
		selftestPullBack(m, a);
		if (m.playTicks == 20 * 152) {
			int fighting = 0;
			for (Unit u : orderSquad) {
				orderFrom.add(u.pos());
				if (u.alive() && u.inCombat()) fighting++;
			}
			int[] ids = orderSquad.stream().filter(Unit::alive).mapToInt(u -> u.mob.getId()).toArray();
			// an attack-move (F) is the harder order: until v0.39 a unit in a fight just went on fighting
			m.handleAction(null, a, new com.lightvsblight.net.Net.ActionPayload("amove", "", ids, orderTo.x, orderTo.y, orderTo.z, -1, -1));
			LightVsBlight.LOGGER.info("LVB SELFTEST: order check, {} of {} fighting when told to move", fighting, orderSquad.size());
		}
		if (m.playTicks == 20 * 152 + 3 || m.playTicks == 20 * 152 + 10) {
			for (Unit u : orderSquad) if (u.alive()) LightVsBlight.LOGGER.info("LVB SELFTEST: order trace +{} {}", m.playTicks - 20 * 152, u.orderDiag());
		}
		if (m.playTicks == 20 * 153 || m.playTicks == 20 * 159) {
			boolean early = m.playTicks == 20 * 153;
			for (int i = 0; i < orderSquad.size() && i < orderFrom.size(); i++) {
				Unit u = orderSquad.get(i);
				if (!u.alive()) continue;
				Vec3 from = orderFrom.get(i);
				double all = Math.hypot(orderTo.x - from.x, orderTo.z - from.z), left = Math.hypot(orderTo.x - u.pos().x, orderTo.z - u.pos().z);
				LightVsBlight.LOGGER.info("LVB SELFTEST: order check, {} s after the order {} has gone {} of {} blocks ({})", early ? 1 : 7, u.type,
						String.format("%.1f", all - left), String.format("%.1f", all), u.order);
				if (early && all - left < 1.5) LightVsBlight.LOGGER.info("LVB SELFTEST: order trace slow start: {} | {}", u.orderDiag(), u.walkTrace());
				if (early ? all - left < 0.8 && !u.walking() : u.order == Unit.Order.MOVE || u.order == Unit.Order.ATTACK_MOVE ? all - left < 2.5 && !u.walking() : left > 7) unitProblems.add(u.type + (early ? " didn't move at once when ordered out of a fight" : " didn't stay where it was ordered out of a fight"));
			}
		}
		if (m.playTicks == 20 * 168) {
			int there = 0, alive = 0;
			for (Unit u : orderSquad) {
				if (!u.alive()) continue;
				alive++;
				if (Math.hypot(orderTo.x - u.pos().x, orderTo.z - u.pos().z) < 12) there++;
				LightVsBlight.LOGGER.info("LVB SELFTEST: order trace, {} blocks from the spot after 16 s: {}", Math.round(Math.hypot(orderTo.x - u.pos().x, orderTo.z - u.pos().z)), u.orderDiag());
			}
			LightVsBlight.LOGGER.info("LVB SELFTEST: order check, 16 s after the order {} of {} still at the new spot", there, alive);
			if (alive > 0 && there == 0) unitProblems.add("units ordered out of a fight went back to it");
			{
				for (Unit u : orderSquad) if (u.alive()) u.mob.discard();
				for (Unit u : orderFoes) if (u.alive()) u.mob.discard();
			}
		}
	}

	private static final java.util.List<Unit> medicPatients = new java.util.ArrayList<>();
	private static final java.util.List<Float> medicStart = new java.util.ArrayList<>();
	private static final java.util.List<Unit> medicTeam = new java.util.ArrayList<>();

	/**
	 * Medics: at 100 s an Iron Golem and a Militia stand hurt (40% health) near the Hearth base with an idle Engineer
	 * and Cleric 7 blocks away. Twelve seconds later both patients must have gained health.
	 */
	private static void selftestMedics(Match m) {
		Faction hearth = m.faction(Side.HEARTH);
		if (hearth == null || hearth.basePos == null) return;
		if (m.playTicks == 20 * 100) {
			medicPatients.clear();
			medicStart.clear();
			medicTeam.clear();
			Vec3 at = hearth.basePos.add(-10, 0, 10);
			UnitType[] kinds = {UnitType.IRON_GOLEM, UnitType.MILITIA, UnitType.ENGINEER, UnitType.CLERIC};
			// the Engineer starts within its repair reach of the golem (6 blocks): this checks the repair, not a walk
			// that the AI's walls or buildings can block on some maps
			Vec3[] spots = {at, at.add(2, 0, 0), at.add(-3, 0, 3), at.add(7, 0, 5)};
			for (int i = 0; i < kinds.length; i++) {
				Unit u = m.spawnUnit(hearth, kinds[i], spots[i]);
				if (u == null) continue;
				u.aiIgnore = true;
				u.anchor = u.pos();
				medicTeam.add(u);
				if (i < 2) {
					u.mob.setHealth(u.mob.getMaxHealth() * 0.4f);
					medicPatients.add(u);
					medicStart.add(u.mob.getHealth());
				}
			}
		}
		if (m.playTicks == 20 * 112 && !medicPatients.isEmpty()) {
			for (int i = 0; i < medicPatients.size(); i++) {
				Unit u = medicPatients.get(i);
				float gain = u.alive() ? u.mob.getHealth() - medicStart.get(i) : 0;
				LightVsBlight.LOGGER.info("LVB SELFTEST: medic check, {} {} gained {} health in 12 s (now {}/{})", u.type, u.alive() ? "alive" : "dead",
						Math.round(gain), Math.round(u.mob.getHealth()), Math.round(u.mob.getMaxHealth()));
				if (u.alive() && gain < 10) unitProblems.add((u.type.isGolem() ? "an Engineer didn't repair a hurt golem" : "a Cleric didn't heal a hurt Militia") + " (gained " + Math.round(gain) + ")");
			}
			for (Unit u : medicTeam) if (u.alive()) u.mob.discard();
		}
	}

	/**
	 * Big units cross the map: at 90 s two Mounted Lancers and a Siege Golem leave the Hearth base for the middle
	 * of the map (about 90 blocks); by 180 s they must be well on their way. The AI keeps its hands off them.
	 */
	private static void selftestMarch(Match m) {
		Faction hearth = m.faction(Side.HEARTH) != null ? m.faction(Side.HEARTH) : m.faction(Side.NETHER);
		if (hearth == null) return;
		if (m.playTicks == 20 * 90 && hearth.basePos != null) {
			marchGoal = m.center();
			UnitType[] kinds = hearth.side == Side.HEARTH ? new UnitType[]{UnitType.LANCER, UnitType.LANCER, UnitType.SIEGE_GOLEM}
					: new UnitType[]{UnitType.MAGMA_CUBE, UnitType.WITHER_SKELETON, UnitType.MAGMA_CUBE};
			for (int i = 0; i < kinds.length; i++) {
				Unit u = m.spawnUnit(hearth, kinds[i], hearth.basePos.add(6 + i * 3, 0, 10));
				if (u == null) continue;
				u.aiIgnore = true;
				u.orderMove(marchGoal.add(i * 3 - 3, 0, 0), false);
				testMarchers.put(u, u.pos());
			}
			LightVsBlight.LOGGER.info("LVB SELFTEST: march check, {} big units sent {} blocks to the middle", testMarchers.size(),
					Math.round(hearth.basePos.distanceTo(marchGoal)));
		}
		if (m.playTicks == 20 * 180 && marchGoal != null) {
			for (java.util.Map.Entry<Unit, Vec3> e : testMarchers.entrySet()) {
				Unit u = e.getKey();
				if (!u.alive()) {
					LightVsBlight.LOGGER.info("LVB SELFTEST: march check, {} died on the way", u.type);
					continue;
				}
				double start = Math.hypot(e.getValue().x - marchGoal.x, e.getValue().z - marchGoal.z);
				double left = Math.hypot(u.pos().x - marchGoal.x, u.pos().z - marchGoal.z);
				LightVsBlight.LOGGER.info("LVB SELFTEST: march check, {} covered {} of {} blocks ({} left) {}", u.type, Math.round(start - left),
						Math.round(start), Math.round(left), u.pathDiag());
				// Nether units won't wade through water (it burns them), so a lake in the way is their problem, not a bug
				if (left > Math.max(25, start * 0.4) && u.faction.side != Side.NETHER) unitProblems.add(u.type + " got stuck crossing the map (" + Math.round(left) + " blocks short)");
			}
			// the test units leave, so they don't fight in the AI match (a free Siege Golem in the middle skewed the scores)
			for (Unit u : testMarchers.keySet()) if (u.alive()) u.mob.discard();
		}
	}

	/** Game speed and pause go through Minecraft's tick rate: 2x for ten seconds, then a pause and resume. */
	private static void selftestSpeed(Match m) {
		var rates = m.server.tickRateManager();
		if (m.playTicks == 20 * 100) {
			m.setSpeed(2f);
			LightVsBlight.LOGGER.info("LVB SELFTEST: speed check, 2x gives tick rate {}", rates.tickrate());
			if (Math.abs(rates.tickrate() - 40f) > 0.01f) unitProblems.add("game speed 2x didn't set the tick rate (" + rates.tickrate() + ")");
		}
		if (m.playTicks == 20 * 120) {
			m.setSpeed(1f);
			m.setPaused(true);
			boolean frozen = rates.isFrozen();
			m.setPaused(false);
			LightVsBlight.LOGGER.info("LVB SELFTEST: speed check, back to {} ticks/s, pause froze the game: {}, resumed: {}", rates.tickrate(), frozen,
					!rates.isFrozen());
			if (!frozen || rates.isFrozen() || Math.abs(rates.tickrate() - 20f) > 0.01f) unitProblems.add("pause or speed reset didn't work");
		}
	}

	/**
	 * Tech levels (v0.15): the AI climbs on its own; a Camel Rider and a Skeleton Horseman must carry their riders and
	 * walk; once the Blight reaches Caves, Storm Call must charge two test creepers (and show the aura).
	 */
	private static void selftestTech(Match m) {
		Faction blight = m.faction(Side.BLIGHT), nether = m.faction(Side.NETHER);
		if (nether != null) selftestNether(m, nether);
		// The level check tests the mechanism, not the economy: a side starved by the war (its economy is in the
		// verdict) is given its first level's cost at 320 s so the level-up itself still gets checked.
		if (m.playTicks == 20 * 320) {
			for (Faction f : pair(m)) {
				if (f.level > 0 || f.levelling) continue;
				int cost = Tech.cost(f.side, 1);
				String blocker = f.levelBlocker();
				LightVsBlight.LOGGER.info("LVB SELFTEST: tech, {} still at its first level at 320s with {} Starshard (earned {}, spent {}); {}", f.side,
						f.shards, f.earned, f.spent, blocker == null ? "given " + cost + " to level up" : "blocked: " + blocker);
				if (blocker != null) continue;
				f.shards += cost;
				m.startLevelUp(f);
			}
		}
		if (m.playTicks == 20 * 135) {
			Vec3 c = m.center();
			for (Faction f : pair(m)) {
				if (f.side == Side.NETHER || f.basePos == null) continue;
				UnitType t = f.side == Side.HEARTH ? UnitType.CAMEL_RIDER : UnitType.SKELETON_HORSEMAN;
				Unit u = m.spawnUnit(f, t, f.basePos.add(-8, 0, 10));
				if (u == null) {
					unitProblems.add(t + " failed to spawn");
					continue;
				}
				u.aiIgnore = true;
				Vec3 dir = new Vec3(c.x - u.pos().x, 0, c.z - u.pos().z).normalize();
				u.orderMove(u.pos().add(dir.scale(30)), false);
				testRiders.put(u, u.pos());
				float want = t.maxHp * f.hpMult();
				LightVsBlight.LOGGER.info("LVB SELFTEST: tech check, {} spawned with {} riders, max health {} (want {}), {} level {}", t,
						u.mob.getPassengers().size(), u.mob.getMaxHealth(), want, f.side, f.level);
				int riders = t == UnitType.CAMEL_RIDER ? 2 : 1;
				if (u.mob.getPassengers().size() != riders) unitProblems.add(t + " has " + u.mob.getPassengers().size() + " riders, not " + riders);
				if (Math.abs(u.mob.getMaxHealth() - want) > 0.6f) unitProblems.add(t + " health " + u.mob.getMaxHealth() + " ignores the tech level (want " + want + ")");
			}
		}
		if (m.playTicks == 20 * 175) {
			for (java.util.Map.Entry<Unit, Vec3> e : testRiders.entrySet()) {
				Unit u = e.getKey();
				if (!u.alive()) {
					LightVsBlight.LOGGER.info("LVB SELFTEST: tech check, {} died before the check", u.type);
					continue;
				}
				double moved = Math.hypot(u.pos().x - e.getValue().x, u.pos().z - e.getValue().z);
				LightVsBlight.LOGGER.info("LVB SELFTEST: tech check, {} moved {} blocks, riders now {} {}", u.type, Math.round(moved),
						u.mob.getPassengers().size(), u.pathDiag());
				if (moved < 8) unitProblems.add(u.type + " didn't walk (" + Math.round(moved) + " blocks)");
			}
		}
		// Storm Call, the first second the Blight stands at Caves (and has had a minute there for its own use)
		if (blight != null && stormTestAt < 0 && blight.level >= Tech.STORM_LEVEL && blight.basePos != null && m.playTicks % 20 == 0) {
			stormTestAt = m.playTicks;
			Vec3 at = blight.basePos.add(10, 0, -10);
			for (int i = 0; i < 2; i++) {
				Unit u = m.spawnUnit(blight, UnitType.CREEPER, at.add(i * 2, 0, 0));
				if (u == null) continue;
				u.aiIgnore = true;
				stormCreepers.add(u);
			}
			int savedReady = blight.stormReadyAt;
			blight.stormReadyAt = 0;
			String err = m.stormCall(blight, stormCreepers.isEmpty() ? at : stormCreepers.get(0).pos());
			int charged = 0, aura = 0;
			for (Unit u : stormCreepers) {
				if (u.charged) charged++;
				if (m.auraShowing(u)) aura++;
			}
			LightVsBlight.LOGGER.info("LVB SELFTEST: storm check at {}s: {} of {} test creepers charged, aura on {}, error {}", m.playTicks / 20, charged,
					stormCreepers.size(), aura, err);
			if (err != null && !err.startsWith("Already")) unitProblems.add("Storm Call failed: " + err);
			else if (err == null && charged < Math.min(2, stormCreepers.size())) unitProblems.add("Storm Call charged only " + charged + " test creepers");
			if (charged > 0 && aura == 0) LightVsBlight.LOGGER.info("LVB SELFTEST: storm check, charged creepers show no aura (cosmetic)");
			for (Unit u : stormCreepers) {
				u.charged = false;
				u.mob.discard();
			}
			blight.stormReadyAt = savedReady;
			if (err == null) m.stormCalls--; // the test's own call doesn't count
		}
	}

	private static Unit zombifyTest;
	private static int zombifiedBefore;
	private static Unit portalTest;
	private static int portalJumpsBefore = -1;

	/**
	 * The Nether: a test piglin left in the middle of the map, off the netherrack, must turn zombified within its
	 * minute and a bit; once the Nether has two portals far apart, a unit sent past the far one must jump through.
	 */
	private static void selftestNether(Match m, Faction nether) {
		if (m.playTicks == 20 * 135) {
			zombifyTest = m.spawnUnit(nether, UnitType.PIGLIN, m.center().add(0, 0, 20));
			if (zombifyTest != null) {
				zombifyTest.aiIgnore = true;
				zombifyTest.orderStop();
			}
			zombifiedBefore = m.zombified;
			LightVsBlight.LOGGER.info("LVB SELFTEST: nether check, a test piglin waits off the netherrack");
		}
		if (m.playTicks == 20 * 235) {
			for (Building b : nether.buildings) {
				if (b.destroyed || !b.complete || b.rally == null || b.type != BuildingType.BASTION && b.type != BuildingType.HOGLIN_PEN) continue;
				int rack = 0, cells = 0;
				for (int dx = -2; dx <= 2; dx++)
					for (int dz = -3; dz <= 2; dz++) {
						cells++;
						if (m.territory.isRack((int) Math.floor(b.rally.x) + dx, (int) Math.floor(b.rally.z) + dz)) rack++;
					}
				LightVsBlight.LOGGER.info("LVB SELFTEST: apron check, {} of {} blocks where {} units gather are netherrack (ground radius {})", rack, cells, b.type, Math.round(m.territory.sourceRadius(b)));
			}
		}
		if (m.playTicks == 20 * (135 + 90 + 10) && zombifyTest != null) { // 90: the Rackwalkers research may be in
			LightVsBlight.LOGGER.info("LVB SELFTEST: nether check, test piglin alive={} offRack={}s zombified total {} (was {})", zombifyTest.alive(),
					zombifyTest.offRackTicks / 20, m.zombified, zombifiedBefore);
			if (zombifyTest.alive() && zombifyTest.faction == nether) unitProblems.add("a piglin off the netherrack never turned zombified");
		}
		if (portalJumpsBefore < 0 && m.playTicks >= 20 * 200 && m.playTicks % 100 == 0) {
			Building near = null, far = null;
			for (Building b : nether.buildings) {
				if (b.destroyed || !b.complete || (b.type != BuildingType.PORTAL && b.type != BuildingType.GREAT_PORTAL)) continue;
				if (b.breachUntil >= 0) continue; // a Portal Breach closes on its own and leaves no frame
				if (near == null || b.distanceTo(nether.basePos) < near.distanceTo(nether.basePos)) near = b;
				if (far == null || b.distanceTo(nether.basePos) > far.distanceTo(nether.basePos)) far = b;
			}
			if (near != null && far != null && near != far && near.distanceTo(far.center()) > 30) {
				farPortal = far.type == BuildingType.PORTAL ? far : null;
				portalTest = m.spawnUnit(nether, UnitType.WITHER_SKELETON, near.door());
				if (portalTest != null) {
					portalTest.aiIgnore = true;
					Vec3 dir = far.center().subtract(near.center()).normalize();
					portalTest.orderMove(far.door().add(dir.x * 30, 0, dir.z * 30), false);
					portalJumpsBefore = m.portalJumps;
					portalTestAt = m.playTicks;
					LightVsBlight.LOGGER.info("LVB SELFTEST: portal check, portals {} blocks apart", Math.round(near.distanceTo(far.center())));
				}
			}
		}
		if (portalTest != null && m.playTicks == portalTestAt + 20 * 25) {
			LightVsBlight.LOGGER.info("LVB SELFTEST: portal check, jumps {} (was {}), test unit alive={} {}", m.portalJumps, portalJumpsBefore, portalTest.alive(),
					portalTest.pathDiag());
			if (portalTest.alive() && m.portalJumps == portalJumpsBefore) unitProblems.add("the portal network didn't move a unit across");
			portalTest.aiIgnore = false;
			// knock the far portal down: it must leave a frame that relights
			if (farPortal != null && !farPortal.destroyed) {
				frameSpot = farPortal.center();
				m.destroyBuilding(farPortal);
				Building frame = null;
				for (Building b : nether.buildings) if (b.type == BuildingType.PORTAL_FRAME && b.distanceTo(frameSpot) < 2) frame = b;
				LightVsBlight.LOGGER.info("LVB SELFTEST: portal frame check, frame left={}", frame != null);
				if (frame == null) unitProblems.add("a fallen portal left no frame");
				else {
					nether.shards += 125;
					m.relight(nether, frame);
				}
			}
		}
		if (frameSpot != null && portalTest != null && m.playTicks == portalTestAt + 20 * 50) {
			boolean back = false;
			for (Building b : nether.buildings) if (b.type == BuildingType.PORTAL && b.distanceTo(frameSpot) < 2) back = true;
			LightVsBlight.LOGGER.info("LVB SELFTEST: portal frame check, relit={} (relights {})", back, m.relights);
			if (!back) unitProblems.add("a portal frame didn't relight");
		}
		// a Strider carries three piglins out past the netherrack and sets them down where it stops
		if (m.playTicks == 20 * 150 && nether.basePos != null) {
			Vec3 at = nether.basePos.add(-6, 0, 12);
			testStrider = m.spawnUnit(nether, UnitType.STRIDER, at);
			if (testStrider != null) {
				testStrider.aiIgnore = true;
				java.util.List<Unit> riders = new java.util.ArrayList<>();
				for (int i = 0; i < 3; i++) {
					Unit p = m.spawnUnit(nether, UnitType.PIGLIN, at.add(i - 1, 0, 2));
					if (p != null) {
						p.aiIgnore = true;
						riders.add(p);
					}
				}
				int n = testStrider.loadNearby(riders);
				testRidersN = new java.util.ArrayList<>(testStrider.cargo);
				Vec3 dir = m.center().subtract(at).normalize();
				striderStart = testStrider.pos();
				testStrider.orderMove(at.add(dir.x * 30, 0, dir.z * 30), false);
				LightVsBlight.LOGGER.info("LVB SELFTEST: strider check, {} piglins aboard", n);
				if (n == 0) unitProblems.add("piglins couldn't board a Strider");
			}
		}
		if (testStrider != null && m.playTicks == 20 * 180) {
			int down = 0, aboard = 0;
			for (Unit p : testRidersN) {
				if (!p.alive()) continue;
				if (p.mob.isPassenger()) aboard++;
				else down++;
				p.aiIgnore = false;
			}
			double moved = testStrider.alive() ? testStrider.pos().distanceTo(striderStart) : -1;
			LightVsBlight.LOGGER.info("LVB SELFTEST: strider check, moved {} blocks, riders set down {} still aboard {}", Math.round(moved), down, aboard);
			if (testStrider.alive() && moved < 10) unitProblems.add("the Strider didn't carry its riders");
			if (aboard > 0 && testStrider.alive() && testStrider.order == Unit.Order.IDLE) unitProblems.add("the Strider didn't set its riders down");
			testStrider.aiIgnore = false;
		}
	}

	private static int portalTestAt;
	private static Building farPortal;
	private static Vec3 frameSpot, striderStart;
	private static Unit testStrider;
	private static java.util.List<Unit> testRidersN = new java.util.ArrayList<>();

	private static Sites.Site nearestSite(Match m, Sites.Kind kind, Vec3 from) {
		Sites.Site best = null;
		for (Sites.Site s : m.sites.list) {
			if (s.kind == kind && (best == null || s.distanceTo(from) < best.distanceTo(from))) best = s;
		}
		return best;
	}

	/** Rough strength: banked Starshard plus the cost of everything still standing. */
	static int score(Faction f) {
		int s = f.shards;
		for (Building b : f.buildings) s += b.type.isConstructionYard() ? 2000 : b.type.cost;
		for (Unit u : f.units) s += Math.max(u.type.cost, 50);
		return s;
	}

	/** Spawns each new unit type, orders it to move, and checks it actually goes; also exercises the airship and a gate. */
	private static void selftestNewUnits(Match m) {
		Faction[] fs = pair(m);
		Faction hearth = m.faction(Side.HEARTH);
		Vec3 c = m.center();
		if (m.playTicks == 20 * 20 && m.vision.enabled) {
			// fog of war: the first side's view must leave out the other side's units far from anything of its own
			com.lightvsblight.net.MatchView hv = m.buildView(fs[0]);
			int listed = 0;
			for (com.lightvsblight.net.MatchView.UnitEntry e : hv.units) if (e.side() == fs[1].side.ordinal()) listed++;
			int alive = 0;
			for (Unit u : fs[1].units) if (u.alive()) alive++;
			LightVsBlight.LOGGER.info("LVB SELFTEST: fog at 20s: {} view shows {} of {} {} units", fs[0].side, listed, alive, fs[1].side);
			if (alive > 0 && listed >= alive) unitProblems.add("fog of war didn't hide any enemy units at the start");
			if (hv.fog.length == 0) unitProblems.add("fog of war sent no fog map");
		}
		if (m.playTicks == 120) {
			for (Faction f : fs) {
				Vec3 fb = f.basePos.add(0, 0, -16);
				UnitType[] kinds = switch (f.side) {
					case HEARTH -> new UnitType[]{UnitType.SIEGE_GOLEM, UnitType.LANCER};
					case BLIGHT -> new UnitType[]{UnitType.PHANTOM, UnitType.CAVE_SPIDER};
					default -> new UnitType[]{UnitType.MAGMA_CUBE, UnitType.BLAZE, UnitType.GHAST, UnitType.EMBER_GLUTTON, UnitType.STRIDER};
				};
				for (UnitType t : kinds) {
					Unit u = m.spawnUnit(f, t, fb.add(movers.size() * 3, 0, 0));
					if (u != null) movers.put(u, u.pos());
				}
			}
			for (java.util.Map.Entry<Unit, Vec3> e : movers.entrySet()) {
				e.getKey().aiIgnore = true;
				Vec3 p = e.getValue();
				Vec3 dir = new Vec3(c.x - p.x, 0, c.z - p.z).normalize();
				// aim for open, walkable ground (the test is about units obeying, not about cliffs)
				Vec3 dest = p.add(dir.scale(16));
				search:
				for (int dist = 16; dist >= 8; dist -= 2) {
					for (int turn = 0; turn < 8; turn++) {
						double a = Math.atan2(dir.z, dir.x) + (turn % 2 == 0 ? 1 : -1) * ((turn + 1) / 2) * Math.PI / 8;
						Vec3 d = p.add(Math.cos(a) * dist, 0, Math.sin(a) * dist);
						if (m.walk == null || m.walk.roomy((int) Math.floor(d.x), (int) Math.floor(d.z))) {
							dest = d;
							break search;
						}
					}
				}
				e.getKey().orderMove(dest, false);
			}
			Vec3 hb = hearth == null ? null : hearth.basePos.add(0, 0, -16);
			testShip = hearth == null ? null : m.spawnUnit(hearth, UnitType.AIRSHIP, hb.add(-6, 0, -6));
			if (hearth != null)
			for (int i = 0; i < 2; i++) {
				Unit p = m.spawnUnit(hearth, UnitType.MILITIA, testShip != null ? testShip.pos().add(i * 2 - 1, 0, 2) : hb.add(-6 + i * 2, 0, -3));
				if (p == null) continue;
				if (testShip != null) {
					// spawning on rough ground can move them to open ground further than the airship loads from (10 blocks)
					double px = testShip.pos().x + i * 2 - 1, pz = testShip.pos().z + 2;
					p.mob.teleportTo(px, m.surfaceY((int) Math.floor(px), (int) Math.floor(pz)), pz);
				}
				testPassengers.add(p);
			}
			if (testShip != null) {
				int n = testShip.loadNearby(testPassengers);
				LightVsBlight.LOGGER.info("LVB SELFTEST: airship loaded {}", n);
				if (n == 0) unitProblems.add("airship couldn't load anyone");
				testShip.orderMove(testShip.pos().add(new Vec3(c.x - testShip.pos().x, 0, c.z - testShip.pos().z).normalize().scale(20)), false);
			}
			// a gate right where the passing zombie will walk
			double x = 0, z = 0;
			int n = 0;
			if (hearth != null) for (Unit u : hearth.units) if (u.type == UnitType.MILITIA || u.type == UnitType.CROSSBOWMAN) { x += u.pos().x; z += u.pos().z; n++; }
			if (n > 0) {
				for (Faction f : fs) f.shards += 400;
				int gx = (int) Math.floor(x / n), gz = (int) Math.floor(z / n) + 8;
				gatePlaced = m.placeWall(hearth, BuildingType.GATE, gx - 2, gz, gx + 2, gz) > 0;
				LightVsBlight.LOGGER.info("LVB SELFTEST: test gate placed={}", gatePlaced);
			}
		}
		if (m.playTicks == 320) {
			for (java.util.Map.Entry<Unit, Vec3> e : movers.entrySet()) {
				Unit u = e.getKey();
				double moved = Math.hypot(u.pos().x - e.getValue().x, u.pos().z - e.getValue().z);
				LightVsBlight.LOGGER.info("LVB SELFTEST: {} moved {} blocks (alive={}, y={})", u.type, String.format("%.1f", moved), u.alive(), (int) u.pos().y);
				if (moved < 6 && u.alive()) {
					unitProblems.add(u.type + " did not move when ordered");
					net.minecraft.core.BlockPos bp = u.mob.blockPosition();
					LightVsBlight.LOGGER.info("LVB SELFTEST: {} stuck at {} order={} navDone={} noPath={} passengers={} vehicle={} feet={} head={} below={}",
							u.type, bp.toShortString(), u.order, u.mob.getNavigation().isDone(), u.noPathCount,
							u.mob.getPassengers().size(), u.mob.getVehicle() != null, u.mob.level().getBlockState(bp), u.mob.level().getBlockState(bp.above()),
							u.mob.level().getBlockState(bp.below()));
				}
			}
			if (testShip != null) {
				LightVsBlight.LOGGER.info("LVB SELFTEST: airship alive={} y={} cargo={}", testShip.alive(), (int) testShip.pos().y, testShip.cargo.size());
				testShip.unload();
			}
		}
		if (m.playTicks == 340 && testShip != null) {
			int stillRiding = 0;
			for (Unit p : testPassengers) if (p.alive() && p.mob.isPassenger()) stillRiding++;
			LightVsBlight.LOGGER.info("LVB SELFTEST: after unload, passengers still riding={}", stillRiding);
			if (stillRiding > 0) unitProblems.add("airship didn't unload");
			// The test units have done their job; remove them so they don't skew the score.
			for (Unit u : movers.keySet()) if (u.alive()) u.mob.discard();
			for (Unit u : testPassengers) if (u.alive()) u.mob.discard();
			if (testShip.alive()) testShip.mob.discard();
		}
	}

	private static String summary(Match m) {
		StringBuilder sb = new StringBuilder("t=" + m.playTicks / 20 + "s night=" + m.night + " creep=" + m.territory.creepCount());
		for (Faction f : m.factions()) {
			sb.append(" | ").append(f.side).append(": shards=").append(f.shards).append(" power=").append(f.powerUsed).append('/').append(f.powerMade)
					.append(" buildings=[");
			for (Building b : f.buildings) sb.append(b.type.name()).append(b.complete ? "" : "*").append(b.active ? "" : "(off)").append(' ');
			sb.append("] units=").append(f.units.size());
		}
		int ripe = 0;
		for (StarshardField field : m.fields) ripe += field.ripeCount();
		for (Faction hf : m.factions()) for (Unit u : hf.units) {
			if (u.type.role != UnitType.Role.HARVESTER) continue;
			Building depot = m.nearestDepot(hf, u.pos());
			if (depot != null && u == firstGolem(m)) sb.append(" | depot ").append((int) depot.centerX() - m.x0).append(',').append((int) depot.centerZ() - m.z0);
			sb.append(" | ").append(u.type == UnitType.COPPER_GOLEM ? "golem " : "hauler ").append(u.order).append(" carry=").append(u.carry)
					.append(" field=").append(u.harvestTarget == null ? "-" : u.harvestTarget.index)
					.append(" idx=").append(u.harvestIndex)
					.append(" pos=").append((int) u.pos().x - m.x0).append(',').append((int) u.pos().y).append(',').append((int) u.pos().z - m.z0)
					.append(" nav=").append(u.mob.getNavigation().isDone() ? "done" : "moving")
					.append(" hp=").append((int) u.mob.getHealth()).append(' ').append(u.pathDiag());
		}
		sb.append(" | deliveries=").append(m.deliveries).append(" routes=").append(m.walk == null ? 0 : m.walk.routesFound);
		return sb.append(" | ripe crystals=").append(ripe).append(" kills=").append(m.kills).append(" buildingHits=").append(m.buildingHits).toString();
	}

	private static Unit firstGolem(Match m) {
		for (Faction f : m.factions()) for (Unit u : f.units) if (u.type.role == UnitType.Role.HARVESTER) return u;
		return null;
	}

	private static void selftestResult(MinecraftServer server, boolean pass, String detail) {
		LightVsBlight.LOGGER.info("LVB SELFTEST {}: {}", pass ? "PASS" : "FAIL", detail);
		current = null;
		server.halt(false);
	}

	// ------------------------------------------------------------ starting and ending

	/** /lvb skirmish hearth|blight: the defaults, with the fog as set by /lvb fog. */
	public static String start(ServerPlayer player, Side side) {
		MatchSettings d = MatchSettings.defaults(side);
		return start(player, new MatchSettings(side, d.difficulty(), d.dayLength(), d.startShards(), fogOfWar, d.forests(), d.speed()));
	}

	public static String start(ServerPlayer player, MatchSettings settings) {
		return start(player, null, settings);
	}

	/** This player's body is a commander's camera right now. */
	public static boolean commanding(ServerPlayer player) {
		Match m = current;
		return m != null && player.isSpectator() && player.level() == m.level && m.commanders.containsKey(player.getUUID());
	}

	/** One player against another: the host plays settings.side(), the guest settings.opponent(). */
	static String startVersus(ServerPlayer host, ServerPlayer guest, MatchSettings settings) {
		if (guest.level().dimension().equals(ARENA)) return guest.getName().getString() + " is still in the arena.";
		return start(host, guest, settings);
	}

	private static String start(ServerPlayer player, ServerPlayer guest, MatchSettings settings) {
		Side side = settings.side();
		MinecraftServer server = player.level().getServer();
		if (current != null) return guest != null ? "A match is already running." : "A match is already running. Use /lvb leave to end it.";
		ServerLevel arena = server.getLevel(ARENA);
		if (arena == null) return "The arena dimension is missing. Is the mod's data pack enabled?";
		if (player.level().dimension().equals(ARENA)) return "You're already in the arena. Use /lvb leave first.";

		int[] origin = findArenaOrigin(arena, RandomSource.create());
		Match match = new Match(server, arena, origin[0], origin[1], settings);
		match.commanders.put(player.getUUID(), side);
		match.faction(side).commander = player.getUUID();
		if (guest != null) {
			Side other = settings.opponent();
			match.versus = true;
			match.commanders.put(guest.getUUID(), other);
			match.faction(other).commander = guest.getUUID();
			match.names.put(side, player.getName().getString());
			match.names.put(other, guest.getName().getString());
			saveRestore(server, guest);
			LightVsBlight.LOGGER.info("LVB VERSUS: {} against {}", match.names, settings.mapSummary());
		}
		current = match;
		forgetMissing();

		saveRestore(server, player);
		match.beginPreparing();
		// The player stays where they are while the battlefield is generated and shaped; enterArena moves them over.
		player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Shardfall: preparing the battlefield..."), true);
		return null;
	}

	// ------------------------------------------------------------ a player who lost connection (one-on-one)

	/** How long the match stands still for a player who lost connection, before the other one wins. */
	private static final long WAIT_MS = 5 * 60_000;
	private static UUID missing;
	private static String missingName = "";
	private static long missingSince, rejoinAt, resumeAt;
	/** The match was already paused when they went: it stays paused when they're back. */
	private static boolean pausedBefore;
	private static int missingTicks;

	/** The match stands still for somebody who isn't there (or has only just come back). */
	static boolean waitingForPlayer() {
		return missing != null || resumeAt > 0;
	}

	private static void forgetMissing() {
		missing = null;
		rejoinAt = resumeAt = 0;
	}

	/** One of the two lost connection (or quit the game) mid-match: hold the match for them. */
	private static void lostPlayer(MinecraftServer server, ServerPlayer player) {
		Match m = current;
		UUID id = player.getUUID();
		String name = player.getName().getString();
		if (m.phase != Match.Phase.PLAYING) {
			// the battlefield isn't even ready: call it off (their return trip is on disk, for when they log back in)
			m.commanders.remove(id);
			for (UUID o : m.commanders.keySet()) {
				ServerPlayer p = server.getPlayerList().getPlayer(o);
				if (p != null) p.sendSystemMessage(net.minecraft.network.chat.Component.literal(name + " lost connection: the match is off."));
			}
			finish(server);
			return;
		}
		if (missing != null && !missing.equals(id)) {
			// nobody left
			LightVsBlight.LOGGER.info("LVB VERSUS: both players are gone, the match is over");
			m.commanders.clear();
			finish(server);
			return;
		}
		if (resumeAt == 0) pausedBefore = m.paused;
		missing = id;
		missingName = name;
		missingSince = System.currentTimeMillis();
		rejoinAt = resumeAt = 0;
		missingTicks = 0;
		LightVsBlight.LOGGER.info("LVB VERSUS: {} lost connection, holding the match", name);
		m.setPaused(true, "");
		m.setPauseNote(waitNote(WAIT_MS));
	}

	private static String waitNote(long left) {
		long s = Math.max(0, left / 1000);
		return missingName + " lost connection. Waiting for them: " + s / 60 + ":" + String.format("%02d", s % 60) + "\nIf you leave now, you win.";
	}

	/** Runs while the match stands still too, so it goes by the clock on the wall. */
	private static void tickMissing(MinecraftServer server) {
		Match m = current;
		long now = System.currentTimeMillis();
		if (m.phase != Match.Phase.PLAYING) {
			forgetMissing();
			return;
		}
		if (resumeAt > 0 && now >= resumeAt) {
			resumeAt = 0;
			m.setPaused(false);
			return;
		}
		if (missing == null) return;
		ServerPlayer back = server.getPlayerList().getPlayer(missing);
		if (back != null) {
			// a moment for their game to load before the commander view opens
			if (rejoinAt == 0) rejoinAt = now + 2000;
			if (now < rejoinAt) return;
			Side side = m.commanders.get(missing);
			LightVsBlight.LOGGER.info("LVB VERSUS: {} is back as {}", missingName, side);
			Building yard = m.faction(side).constructionYard();
			enterArena(m, back, side, yard != null ? yard.center() : m.faction(side).basePos);
			forgetMissing();
			if (pausedBefore) {
				m.setPauseNote(missingName + " is back. The game was paused before.");
			} else {
				resumeAt = now + 5000;
				m.setPauseNote(missingName + " is back. Going on in 5 seconds.");
			}
			return;
		}
		rejoinAt = 0;
		long left = WAIT_MS - (now - missingSince);
		if (left <= 0) {
			Faction gone = m.faction(m.commanders.get(missing));
			m.announce(gone.enemy(), missingName + " didn't come back: you win", "");
			m.beginEnding(gone.enemy().side);
			forgetMissing();
			return;
		}
		if (++missingTicks % 20 == 0) m.setPauseNote(waitNote(left));
	}

	/** Leaving a one-on-one match: giving up while it runs, going home early once it's decided. */
	private static void leaveVersus(MinecraftServer server, ServerPlayer player) {
		Match m = current;
		Side side = m.commanders.get(player.getUUID());
		String name = player.getName().getString();
		if (m.phase == Match.Phase.PLAYING) {
			Faction other = m.opponent(m.faction(side));
			if (missing != null) {
				m.beginEnding(side); // the other one is the one who's gone
				return;
			}
			LightVsBlight.LOGGER.info("LVB VERSUS: {} gave up", name);
			m.announce(other, name + " has surrendered", "");
			m.beginEnding(other.side);
			return;
		}
		if (m.phase == Match.Phase.PREPARING) {
			for (UUID o : m.commanders.keySet()) {
				ServerPlayer p = server.getPlayerList().getPlayer(o);
				if (p != null) p.sendSystemMessage(net.minecraft.network.chat.Component.literal(name + " called off the match."));
			}
			finish(server);
			return;
		}
		m.commanders.remove(player.getUUID());
		Net.send(player, new Net.EventPayload("closed", "", "", 0, 0));
		restore(server, player);
		if (m.commanders.isEmpty()) finish(server);
	}

	/** The battlefield is ready: move a commander into the arena above their base and open the commander view. */
	public static void enterArena(Match match, ServerPlayer player, Side side, Vec3 focus) {
		Vec3 at = focus != null ? focus : match.center();
		player.teleport(new TeleportTransition(match.level, new Vec3(at.x, at.y + 40, at.z), Vec3.ZERO, 0f, 60f, TeleportTransition.DO_NOTHING));
		player.setGameMode(GameType.SPECTATOR);
		Net.send(player, new Net.EventPayload("start", side.name(), "", at.x, at.z));
	}

	/** Full games (CI): clears away the last match, if any, and starts an AI-vs-AI one on new land. */
	static void startFullGame(MinecraftServer server) {
		finish(server);
		ServerLevel arena = server.getLevel(ARENA);
		if (arena == null) {
			LightVsBlight.LOGGER.info("LVB FULL DONE: arena dimension missing");
			server.halt(false);
			return;
		}
		int[] origin = findArenaOrigin(arena, FullGame.mapRandom());
		current = new Match(server, arena, origin[0], origin[1], FullGame.settings());
		current.beginPreparing();
	}

	/** Ends the match (if any) for everyone and sends commanders home. */
	public static void finish(MinecraftServer server) {
		Match m = current;
		current = null;
		forgetMissing();
		if (m == null) return;
		for (UUID id : m.commanders.keySet()) {
			ServerPlayer p = server.getPlayerList().getPlayer(id);
			if (p != null) {
				Net.send(p, new Net.EventPayload("closed", "", "", 0, 0));
				restore(server, p);
			}
		}
		try {
			m.cleanup();
		} catch (Throwable t) {
			LightVsBlight.LOGGER.warn("Cleanup failed", t);
		}
	}

	public static void leave(ServerPlayer player) {
		if (current != null && current.commanders.containsKey(player.getUUID())) {
			if (current.versus) leaveVersus(player.level().getServer(), player);
			else finish(player.level().getServer());
		} else {
			restore(player.level().getServer(), player);
		}
	}

	public static void handleAction(ServerPlayer player, Net.ActionPayload payload) {
		if (payload.action().startsWith("lobby_")) {
			Lobby.handle(player, payload.action(), payload.arg());
			return;
		}
		if (payload.action().equals("skirmish")) {
			// from the setup screen
			MatchSettings settings = MatchSettings.decode(payload.arg());
			String err = start(player, settings);
			if (err == null) Lobby.leave(player.level().getServer(), player.getUUID(), false);
			player.sendSystemMessage(net.minecraft.network.chat.Component.literal(err != null ? err
					: "Starting a skirmish as the " + settings.side().displayName + " (" + settings.summary() + ")..."));
			return;
		}
		Match m = current;
		if (m == null) return;
		Side side = m.commanders.get(player.getUUID());
		if (side == null) return;
		if (payload.action().equals("leave") || payload.action().equals("surrender")) {
			leave(player);
			return;
		}
		m.handleAction(player, m.faction(side), payload);
	}

	/**
	 * Picks a 256x256 patch of mostly dry, not-too-wild land far from anything else, using the world generator's
	 * height estimate so we don't have to generate chunks to look.
	 */
	private static int[] findArenaOrigin(ServerLevel level, RandomSource rng) {
		int bestX = 64_000, bestZ = 64_000;
		double bestScore = -1e9;
		if (Tune.f("map.bamboo", 0f) > 0) { // test runs: a battlefield in a bamboo jungle
			for (int i = 0; i < 6; i++) {
				var hit = level.findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.BAMBOO_JUNGLE),
						new BlockPos((64 + rng.nextInt(600)) * 512, 80, (rng.nextInt(1200) - 600) * 512), 6400, 64, 64);
				if (hit == null) continue;
				BlockPos at = hit.getFirst();
				LightVsBlight.LOGGER.info("LVB AI: bamboo jungle at {} {}", at.getX(), at.getZ());
				return new int[]{(at.getX() - 128) >> 4 << 4, (at.getZ() - 128) >> 4 << 4};
			}
		}
		try {
			ChunkGenerator gen = level.getChunkSource().getGenerator();
			RandomState rs = level.getChunkSource().randomState();
			int sea = level.getSeaLevel();
			for (int attempt = 0; attempt < 48; attempt++) {
				int ox = (64 + rng.nextInt(600)) * 512;
				int oz = (rng.nextInt(1200) - 600) * 512;
				int land = 0, samples = 0;
				double sum = 0, sumSq = 0;
				for (int i = 0; i <= 6; i++) {
					for (int j = 0; j <= 6; j++) {
						int x = ox + 16 + i * 37, z = oz + 16 + j * 37;
						int h = gen.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, rs);
						samples++;
						if (h > sea + 1) land++;
						sum += h;
						sumSq += (double) h * h;
					}
				}
				double mean = sum / samples;
				double std = Math.sqrt(Math.max(0, sumSq / samples - mean * mean));
				double landFrac = land / (double) samples;
				double score = landFrac * 100 - std * 2.5 - Math.max(0, mean - (sea + 40)) * 0.5;
				// each base needs dry, fairly level ground of its own: a map that is mostly land can still have a lake or
				// the sea exactly where one side starts (its caravan couldn't unpack, and its units drowned)
				double baseLand = 1;
				for (int side = -1; side <= 1; side += 2) {
					int dry = 0, lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
					for (int i = -1; i <= 1; i++) {
						for (int j = -1; j <= 1; j++) {
							int h = gen.getBaseHeight(ox + 128 + side * 92 + i * 14, oz + 128 + j * 14, Heightmap.Types.WORLD_SURFACE_WG, level, rs);
							if (h > sea + 1) dry++;
							lo = Math.min(lo, h);
							hi = Math.max(hi, h);
						}
					}
					baseLand = Math.min(baseLand, dry / 9.0);
					score -= (1 - dry / 9.0) * 120 + Math.max(0, hi - lo - 8) * 1.5;
				}
				if (score > bestScore) {
					bestScore = score;
					bestX = ox;
					bestZ = oz;
				}
				if (landFrac >= 0.95 && std < 7 && baseLand >= 1) break;
			}
		} catch (Throwable t) {
			LightVsBlight.LOGGER.warn("Couldn't survey arena terrain, picking a random spot", t);
			bestX = (64 + rng.nextInt(600)) * 512;
			bestZ = (rng.nextInt(1200) - 600) * 512;
		}
		return new int[]{bestX, bestZ};
	}

	// ------------------------------------------------------------ return trips

	private static Path restoreFile(MinecraftServer server) {
		return server.getWorldPath(LevelResource.DATA).resolve("lightvsblight_restore.properties");
	}

	private static Properties loadRestore(MinecraftServer server) {
		Properties p = new Properties();
		Path file = restoreFile(server);
		if (Files.exists(file)) {
			try (Reader r = Files.newBufferedReader(file)) {
				p.load(r);
			} catch (IOException e) {
				LightVsBlight.LOGGER.warn("Couldn't read {}", file, e);
			}
		}
		return p;
	}

	private static void storeRestore(MinecraftServer server, Properties p) {
		Path file = restoreFile(server);
		try {
			Files.createDirectories(file.getParent());
			try (Writer w = Files.newBufferedWriter(file)) {
				p.store(w, "Shardfall: where to send commanders back to");
			}
		} catch (IOException e) {
			LightVsBlight.LOGGER.warn("Couldn't write {}", file, e);
		}
	}

	private static void saveRestore(MinecraftServer server, ServerPlayer player) {
		Properties p = loadRestore(server);
		String k = player.getStringUUID();
		p.setProperty(k + ".dim", player.level().dimension().identifier().toString());
		p.setProperty(k + ".x", Double.toString(player.getX()));
		p.setProperty(k + ".y", Double.toString(player.getY()));
		p.setProperty(k + ".z", Double.toString(player.getZ()));
		p.setProperty(k + ".yaw", Float.toString(player.getYRot()));
		p.setProperty(k + ".pitch", Float.toString(player.getXRot()));
		p.setProperty(k + ".mode", player.gameMode.getGameModeForPlayer().getSerializedName());
		storeRestore(server, p);
	}

	/** Sends a player back to where they were before their match, if we have a record. */
	public static void restore(MinecraftServer server, ServerPlayer player) {
		Properties p = loadRestore(server);
		String k = player.getStringUUID();
		String dim = p.getProperty(k + ".dim");
		if (dim == null) return;
		try {
			ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, Identifier.parse(dim));
			ServerLevel target = server.getLevel(key);
			if (target == null) target = server.overworld();
			double x = Double.parseDouble(p.getProperty(k + ".x"));
			double y = Double.parseDouble(p.getProperty(k + ".y"));
			double z = Double.parseDouble(p.getProperty(k + ".z"));
			float yaw = Float.parseFloat(p.getProperty(k + ".yaw", "0"));
			float pitch = Float.parseFloat(p.getProperty(k + ".pitch", "0"));
			String mode = p.getProperty(k + ".mode", "survival");
			GameType type = GameType.SURVIVAL;
			for (GameType g : GameType.values()) if (g.getSerializedName().equals(mode)) type = g;
			player.setGameMode(type);
			player.teleport(new TeleportTransition(target, new Vec3(x, y, z), Vec3.ZERO, yaw, pitch, TeleportTransition.DO_NOTHING));
		} catch (Throwable t) {
			LightVsBlight.LOGGER.error("Failed to send {} home", player.getName().getString(), t);
			return;
		}
		p.remove(k + ".dim");
		p.remove(k + ".x");
		p.remove(k + ".y");
		p.remove(k + ".z");
		p.remove(k + ".yaw");
		p.remove(k + ".pitch");
		p.remove(k + ".mode");
		storeRestore(server, p);
	}
}
