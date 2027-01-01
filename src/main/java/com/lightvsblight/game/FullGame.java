package com.lightvsblight.game;

import com.lightvsblight.LightVsBlight;

import net.minecraft.server.MinecraftServer;

/**
 * Full game (CI, -Dlvb.full=hearth:blight): an AI-vs-AI match on the default settings, with none of the self-test's
 * checks or test units, played until one side is destroyed or {@code lvb.full.minutes} of game time pass. The server
 * runs as fast as it can ({@code lvb.full.rate} ticks a second at most). Logs a line per side every game minute
 * ({@code LVB FULL}), the match's events ({@code LVB EVENT}, see {@link Match#event}), the AI's waves, and a report
 * at the end ({@code LVB FULL RESULT} / {@code LVB FULL END}).
 */
public final class FullGame {
	private FullGame() {}

	public static final String PAIR = System.getProperty("lvb.full", "");
	public static final boolean ON = !PAIR.isEmpty();
	private static final int MAX_MINUTES = Integer.getInteger("lvb.full.minutes", 150);
	private static final float RATE = Integer.getInteger("lvb.full.rate", 1000);
	/** Games to play one after another in this server (each on a new piece of land). */
	private static final int GAMES = Integer.getInteger("lvb.full.games", 1);
	/** With a seed, game n of a run always gets the same land (given the same world seed), so experiments share their maps. */
	private static final long SEED = Long.getLong("lvb.full.seed", 0L);
	private static int played;

	private static boolean sped, done;
	private static long wallStart;

	public static MatchSettings settings() {
		String[] parts = PAIR.split(":");
		Side a = Side.byName(parts[0]);
		Side b = parts.length > 1 ? Side.byName(parts[1]) : null;
		if (a == null) a = Side.HEARTH;
		if (b == null || b == a) b = a == Side.BLIGHT ? Side.HEARTH : Side.BLIGHT;
		String diff = System.getProperty("lvb.full.difficulty", "NORMAL");
		MatchSettings d = MatchSettings.defaults(a).withEnemy(b);
		MatchSettings.Difficulty dd = MatchSettings.Difficulty.HARD; // equal terms
		try {
			dd = MatchSettings.Difficulty.valueOf(diff.toUpperCase(java.util.Locale.ROOT));
		} catch (IllegalArgumentException ignored) {
		}
		// lab knobs: the other choices of the skirmish screen, by number (set.difficulty 0-3, 2 = equal terms, set.day 0-2, set.forests 0-2, set.shards)
		dd = MatchSettings.Difficulty.values()[(int) Tune.f("set.difficulty", dd.ordinal())];
		MatchSettings.DayLength day = MatchSettings.DayLength.values()[(int) Tune.f("set.day", d.dayLength().ordinal())];
		MatchSettings.Forests forests = MatchSettings.Forests.values()[(int) Tune.f("set.forests", d.forests().ordinal())];
		return new MatchSettings(a, dd, day, (int) Tune.f("set.shards", d.startShards()), d.fog(), forests, 1f, b);
	}

	/** The random source that picks game n's land. */
	public static net.minecraft.util.RandomSource mapRandom() {
		return SEED == 0 ? net.minecraft.util.RandomSource.create() : net.minecraft.util.RandomSource.create(SEED * 1000 + played);
	}

	/** This game is over (or crashed): start the next one, or stop the server after the last. */
	public static void next(MinecraftServer server) {
		played++;
		if (played >= GAMES) {
			LightVsBlight.LOGGER.info("LVB FULL DONE");
			server.halt(false);
			return;
		}
		sped = done = false;
		MatchManager.startFullGame(server);
	}

	public static void tick(MinecraftServer server, Match m) {
		if (done) return;
		if (m.phase == Match.Phase.PLAYING && !sped) {
			sped = true;
			server.tickRateManager().setTickRate(RATE);
			wallStart = minuteStart = System.nanoTime();
			LightVsBlight.LOGGER.info("LVB FULL GAME {} tune [{}]", played + 1, Tune.TEXT);
			LightVsBlight.LOGGER.info("LVB FULL: {} started, up to {} minutes of game time at up to {} ticks a second", m.settings.summary(), MAX_MINUTES, RATE);
			// the map: where the bases and fields are (arena coordinates), and how far each field is from each base
			for (Side side : m.settings.sides()) {
				Faction f = m.faction(side);
				if (f != null && f.basePos != null) LightVsBlight.LOGGER.info("LVB FULL MAP {} base at {},{}", side, (int) f.basePos.x - m.x0, (int) f.basePos.z - m.z0);
			}
			for (StarshardField field : m.fields) {
				StringBuilder d = new StringBuilder();
				for (Side side : m.settings.sides()) {
					Faction f = m.faction(side);
					if (f == null || f.basePos == null) continue;
					d.append(' ').append(side).append(' ').append(Math.round(Math.hypot(field.core.getX() - f.basePos.x, field.core.getZ() - f.basePos.z)));
				}
				LightVsBlight.LOGGER.info("LVB FULL MAP field {} at {},{} ({} crystals), blocks from base:{}", field.index, field.core.getX() - m.x0,
						field.core.getZ() - m.z0, field.crystals.size(), d);
			}
		}
		// experiment raze=600: at that second every Depot and Vault falls, and the Hearth's pylons out in the field with them
		if (m.phase == Match.Phase.PLAYING && Tune.f("raze", 0f) > 0 && m.playTicks == 20 * (int) Tune.f("raze", 0f)) {
			for (Side side : m.settings.sides()) {
				Faction f = m.faction(side);
				if (f == null || f.basePos == null) continue;
				for (Building b : new java.util.ArrayList<>(f.buildings)) {
					if (b.type == BuildingType.DEPOT || b.type == BuildingType.BASTION_VAULT || b.type == BuildingType.PYLON && b.distanceTo(f.basePos) > 25) m.destroyBuilding(b);
				}
			}
		}
		if (m.phase == Match.Phase.PLAYING && m.playTicks > 0 && m.playTicks % 1200 == 0) minute(m);
		if (m.phase == Match.Phase.PLAYING && (m.playTicks == 20 * 180 || m.playTicks == 20 * 360)) stalls(m);
		boolean over = m.phase == Match.Phase.ENDING || m.phase == Match.Phase.DONE;
		if (over || m.playTicks >= MAX_MINUTES * 1200) {
			done = true;
			report(m, over);
			next(server);
		}
	}

	/** A side whose harvesters haven't delivered anything after 3 (or 6) minutes: dump where each one is stuck. */
	private static void stalls(Match m) {
		for (Side side : m.settings.sides()) {
			Faction f = m.faction(side);
			if (f == null || f.deliveries > 0) continue;
			int n = 0;
			for (Unit u : f.units) {
				if (!u.alive() || u.type.role != UnitType.Role.HARVESTER) continue;
				n++;
				LightVsBlight.LOGGER.info("LVB FULL STALL t={}s {} no deliveries yet: {}", m.playTicks / 20, side, u.stallDiag());
			}
			if (n > 0) {
				Building depot = null;
				for (Building b : f.buildings) if (!b.destroyed && b.type.isDepot()) depot = b;
				LightVsBlight.LOGGER.info("LVB FULL STALL {} depot {}", side,
						depot == null ? "none" : depot.type + " at " + ((int) depot.center().x - m.x0) + "," + ((int) depot.center().z - m.z0));
			}
		}
	}

	// ------------------------------------------------------------ what a slow server is doing

	private static Thread sampler;
	private static final java.util.concurrent.ConcurrentHashMap<String, Integer> samples = new java.util.concurrent.ConcurrentHashMap<>();
	private static long minuteStart;

	/** Samples the server thread's stack 50 times a second; a slow game minute logs where the time went. */
	private static void startSampler() {
		if (sampler != null) return;
		Thread server = Thread.currentThread();
		sampler = new Thread(() -> {
			while (true) {
				try {
					Thread.sleep(20);
				} catch (InterruptedException e) {
					return;
				}
				StackTraceElement[] st = server.getStackTrace();
				if (st.length == 0) continue;
				// the innermost Minecraft or mod method, then the two innermost mod methods that led there
				StringBuilder key = new StringBuilder();
				int ours = 0;
				for (StackTraceElement e : st) {
					String c = e.getClassName();
					boolean mod = c.startsWith("com.lightvsblight");
					if (key.length() == 0 && (mod || c.startsWith("net.minecraft"))) key.append(name(e));
					else if (mod && ours < 3) key.append(" < ").append(name(e));
					if (mod) ours++;
				}
				samples.merge(key.toString(), 1, Integer::sum);
			}
		}, "lvb-sampler");
		sampler.setDaemon(true);
		sampler.start();
	}

	private static String name(StackTraceElement e) {
		String c = e.getClassName();
		return c.substring(c.lastIndexOf('.') + 1) + "." + e.getMethodName() + ":" + e.getLineNumber();
	}

	private static void slowMinute(Match m) {
		long now = System.nanoTime();
		double secs = (now - minuteStart) / 1e9;
		if (minuteStart != 0 && secs > 12) {
			int total = samples.values().stream().mapToInt(Integer::intValue).sum();
			StringBuilder sb = new StringBuilder();
			samples.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(9)
					.forEach(e -> sb.append(" | ").append(100 * e.getValue() / Math.max(1, total)).append("% ").append(e.getKey()));
			LightVsBlight.LOGGER.info("LVB FULL SLOW t={}m took {} s:{}", m.playTicks / 1200, Math.round(secs), sb);
			// units that are going nowhere, by type and order
			java.util.Map<String, Integer> walkers = new java.util.TreeMap<>();
			for (Faction f : m.unitOwners()) for (Unit u : f.units) {
				if (u.alive()) walkers.merge(f.side.name().charAt(0) + ":" + u.type + "/" + u.order + (u.mob.getNavigation().isDone() ? "/still" : "/walking"), 1, Integer::sum);
			}
			LightVsBlight.LOGGER.info("LVB FULL SLOW units {}", walkers);
			int n = 0;
			for (Faction f : m.unitOwners()) for (Unit u : f.units) {
				if (n < 4 && u.alive() && u.order != Unit.Order.IDLE && !u.type.isFlyer() && u.goingNowhere()) {
					n++;
					LightVsBlight.LOGGER.info("LVB FULL SLOW stuck {} {}", u.order, u.stallDiag());
				}
			}
		}
		samples.clear();
		minuteStart = now;
	}

	private static java.util.Map<String, Integer> whole(java.util.Map<String, Float> m) {
		java.util.Map<String, Integer> out = new java.util.TreeMap<>();
		for (var e : m.entrySet()) out.put(e.getKey(), Math.round(e.getValue()));
		return out;
	}

	private static void minute(Match m) {
		startSampler();
		slowMinute(m);
		double wall = (System.nanoTime() - wallStart) / 1e9;
		// what each side has taken out of each field so far: 0 and 1 are the home fields, 2 and 3 the villages', 4 the middle
		StringBuilder fields = new StringBuilder();
		for (StarshardField field : m.fields) {
			fields.append(" | ").append(field.index);
			field.taken.forEach((s, n) -> fields.append(' ').append(s).append('=').append(Math.round(n)));
		}
		LightVsBlight.LOGGER.info("LVB FULL FIELDS t={}m{}", m.playTicks / 1200, fields);
		for (Side side : m.settings.sides()) {
			Faction f = m.faction(side);
			if (f == null) continue;
			int army = 0, value = 0, harvesters = 0, buildings = 0, walls = 0;
			java.util.Map<String, Integer> mix = new java.util.TreeMap<>();
			for (Unit u : f.units) {
				if (!u.alive()) continue;
				if (u.type.role == UnitType.Role.HARVESTER) harvesters++;
				else if (u.type.role != UnitType.Role.DEPLOYER) {
					army++;
					value += u.type.cost;
					mix.merge(u.type.name(), 1, Integer::sum);
				}
			}
			String superState = "none";
			for (Building b : f.buildings) {
				if (b.destroyed) continue;
				if (b.type.isWall()) walls++;
				else buildings++;
				if (b.type.isSuperweapon()) superState = b.complete ? Math.min(100, b.charge * 100 / Building.SUPER_CHARGE_TICKS) + "%" : "building";
			}
			LightVsBlight.LOGGER.info("LVB FULL t={}m {} level {} ({}) shards {} earned {} | army {} worth {} {} | harvesters {} | buildings {} walls {} | research {} | super {} | pop {} | lost {} units {} walls | score {} | {}x real time | taps {}",
					m.playTicks / 1200, side, f.level, Tech.name(side, f.level), f.shards, f.earned, army, value, mix, harvesters, buildings, walls,
					f.research.size(), superState, f.pop(), f.unitsLost, f.wallsLost, MatchManager.score(f), String.format("%.1f", m.playTicks / 20.0 / Math.max(1, wall)), taps(m, f));
		}
	}

	/** Crystals each working Tap reaches out of its field's, e.g. "9/14 18/18". */
	private static String taps(Match m, Faction f) {
		StringBuilder out = new StringBuilder();
		for (Building b : f.buildings) {
			if (b.type != BuildingType.TAP || b.destroyed || !b.complete || m.tapField(b) == null) continue;
			out.append(m.tapReach(b)).append('/').append(m.tapField(b).crystals.size()).append(b.active ? " " : "(cut off) ");
		}
		return out.toString();
	}

	private static void report(Match m, boolean over) {
		Faction[] fs = new Faction[2];
		Side[] sides = m.settings.sides();
		for (int i = 0; i < 2; i++) fs[i] = m.faction(sides[i]);
		int sa = fs[0] == null ? 0 : MatchManager.score(fs[0]), sb = fs[1] == null ? 0 : MatchManager.score(fs[1]);
		String winner = over && m.winner != null ? m.winner.name() : "none (time limit)";
		LightVsBlight.LOGGER.info("LVB FULL RESULT {} vs {}: winner {} after {} minutes ({} s of real time); score {} {} ratio {}", sides[0], sides[1], winner,
				m.playTicks / 1200, Math.round((System.nanoTime() - wallStart) / 1e9), sa, sb, String.format("%.2f", sa / (double) Math.max(1, sb)));
		LightVsBlight.LOGGER.info("LVB FULL STUCK {} nudges {}", m.stuckCounts, m.nudges);
		LightVsBlight.LOGGER.info("LVB FULL TURNED {} villagers rose as zombies", m.turnedVillagers);
		for (Faction f : fs) {
			if (f == null) continue;
			StringBuilder levels = new StringBuilder();
			for (int l = 1; l <= Tech.max(f.side); l++) {
				levels.append(l == 1 ? "" : ", ").append(Tech.name(f.side, l)).append(' ')
						.append(f.levelReachedAt[l] > 0 ? (f.levelReachedAt[l] / 1200) + "m" : "never");
			}
			LightVsBlight.LOGGER.info("LVB FULL END {} levels: {}; research {}: {}", f.side, levels, f.research.size(), f.research);
			LightVsBlight.LOGGER.info("LVB FULL END {} earned {} {} from {} deliveries; spent {}; {} left; harvest trip {} s, {} harvesters lost", f.side, f.earned, f.earnedBy, f.deliveries, f.spent, f.shards,
					f.trips == 0 ? 0 : f.tripTicks / f.trips / 20, f.harvestersLost);
			int idle = 0;
			for (int x : f.idleBy.values()) idle += x;
			LightVsBlight.LOGGER.info("LVB FULL END {} harvesters stood still {} of {} s: {}; longest {} s ({})", f.side, idle, f.harvesterSeconds, f.idleBy, f.idleLongest, f.idleLongestWhy);
			LightVsBlight.LOGGER.info("LVB FULL END {} trained {}", f.side, f.trained);
			LightVsBlight.LOGGER.info("LVB FULL END {} trades: kill value {}; units lost {}; damage to units {}; damage to buildings {}", f.side, f.killValue,
					f.lostByType, whole(f.dealt), whole(f.razed));
			LightVsBlight.LOGGER.info("LVB FULL END {} lost {} units ({} harvesters, {} zombified) and {} walls; killed by {}; died {}", f.side, f.unitsLost,
					f.harvestersLost, f.zombified, f.wallsLost, f.lostTo, f.diedWhere);
		}
		LightVsBlight.LOGGER.info("LVB FULL END sites changed hands {} times, den animals {}, village volunteers {}, mercenary bands hired {}, storm calls {}, rainstorms {}, breaches {}, units back up from caves {}, from water {}",
				m.sites.captures, m.sites.animals, m.sites.volunteers, m.sites.hires, m.stormCalls, m.rainstorms, m.breachesOpened, m.climbedOut, m.fishedOut);
	}
}
