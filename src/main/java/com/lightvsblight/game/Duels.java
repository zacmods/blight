package com.lightvsblight.game;

import com.lightvsblight.LightVsBlight;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.phys.Vec3;

/**
 * Duel test (CI, -Dlvb.duel=hearth:blight): measures who beats whom. Every fighter of one side meets every fighter
 * of the other, each group bought with the same Starshard, on flat neutral ground (no creep, no netherrack, no
 * light), at night and (when the Blight fights) by day. Sixteen duels run at once in cells far enough apart that
 * they can't see each other. Each result is scored from -1 (the second side won untouched) to +1 (the first side
 * did): the share of its Starshard each side still has standing (health-weighted) when one side is gone or the
 * minute is up, first minus second.
 *
 * Optional mixed armies (-Dlvb.duel.armies=true, on by default) pit each side's typical armies against each other
 * at the same budget.
 */
public final class Duels {
	private Duels() {}

	public static final String PAIR = System.getProperty("lvb.duel", "");
	public static final boolean ON = !PAIR.isEmpty();
	public static final int BUDGET = Integer.getInteger("lvb.duel.budget", 1200);
	private static final int CELL = 64, GRID = 4, LIMIT_TICKS = 20 * 60, CELL_REACH = 30, LEASH = 22;

	/** One fight: a group (or army) per side, in one cell. */
	private static final class Bout {
		final String label;
		final boolean night;
		final Map<UnitType, Integer> a, b;
		Vec3 center;
		int startTick;
		int spentA, spentB;
		boolean done;

		Bout(String label, boolean night, Map<UnitType, Integer> a, Map<UnitType, Integer> b) {
			this.label = label;
			this.night = night;
			this.a = a;
			this.b = b;
		}
	}

	private static final List<Bout> pending = new ArrayList<>();
	private static final List<Bout> active = new ArrayList<>();
	private static boolean planned;
	private static int waitTicks;
	/** time ("night"/"day") -> row type -> column type -> score. */
	private static final Map<String, Map<UnitType, Map<UnitType, Double>>> results = new LinkedHashMap<>();
	private static final List<String> armyLines = new ArrayList<>();

	public static Side[] sides() {
		String[] parts = PAIR.split(":");
		Side a = Side.byName(parts[0]);
		Side b = parts.length > 1 ? Side.byName(parts[1]) : null;
		if (a == null) a = Side.HEARTH;
		if (b == null || b == a) b = a == Side.BLIGHT ? Side.HEARTH : Side.BLIGHT;
		return new Side[]{a, b};
	}

	/** The fighters a side can field (trainable, does damage), cheapest first. */
	static List<UnitType> fighters(Side s) {
		List<UnitType> out = new ArrayList<>();
		for (UnitType t : UnitType.values()) {
			if (t.side != s || !t.trainable() || t.cost <= 0) continue;
			if (t.damage <= 0 && t.role != UnitType.Role.SAPPER) continue;
			if (t.role == UnitType.Role.HARVESTER || t.role == UnitType.Role.TRANSPORT || t.role == UnitType.Role.DEPLOYER) continue;
			out.add(t);
		}
		out.sort(java.util.Comparator.comparingInt(t -> t.cost));
		return out;
	}

	private static Map<UnitType, Integer> group(UnitType t) {
		Map<UnitType, Integer> m = new EnumMap<>(UnitType.class);
		m.put(t, Math.max(1, (int) Math.round(BUDGET / (double) t.cost)));
		return m;
	}

	/** A side's typical mixed armies at the budget: early (first level), and late (everything). */
	static Map<String, Map<UnitType, Integer>> armies(Side s) {
		Map<String, Map<UnitType, Double>> shares = new LinkedHashMap<>();
		switch (s) {
			case HEARTH -> {
				shares.put("early", Map.of(UnitType.MILITIA, 0.45, UnitType.CROSSBOWMAN, 0.40, UnitType.WOLF, 0.15));
				shares.put("mid", Map.of(UnitType.MILITIA, 0.30, UnitType.CROSSBOWMAN, 0.25, UnitType.LANCER, 0.20, UnitType.SNOW_GOLEM, 0.10,
						UnitType.CLERIC, 0.15));
				shares.put("late", Map.of(UnitType.IRON_GOLEM, 0.30, UnitType.CROSSBOWMAN, 0.20, UnitType.SIEGE_GOLEM, 0.20, UnitType.CAMEL_RIDER, 0.15,
						UnitType.CLERIC, 0.05, UnitType.ENGINEER, 0.10));
			}
			case BLIGHT -> {
				shares.put("early", Map.of(UnitType.ZOMBIE, 0.50, UnitType.SKELETON, 0.40, UnitType.SPIDER, 0.10));
				shares.put("mid", Map.of(UnitType.ZOMBIE, 0.30, UnitType.SKELETON, 0.25, UnitType.SPIDER, 0.15, UnitType.CREEPER, 0.15,
						UnitType.SKELETON_HORSEMAN, 0.15));
				shares.put("late", Map.of(UnitType.WARDEN, 0.40, UnitType.ENDERMAN, 0.15, UnitType.SKELETON, 0.15, UnitType.WITCH, 0.15,
						UnitType.CREEPER, 0.15));
			}
			default -> {
				shares.put("early", Map.of(UnitType.PIGLIN, 0.50, UnitType.PIGLIN_CROSSBOW, 0.35, UnitType.MAGMA_CUBE, 0.15));
				shares.put("mid", Map.of(UnitType.PIGLIN, 0.25, UnitType.PIGLIN_CROSSBOW, 0.25, UnitType.PIGLIN_BRUTE, 0.20, UnitType.HOGLIN, 0.20,
						UnitType.MAGMA_CUBE, 0.10));
				shares.put("late", Map.of(UnitType.WITHER_SKELETON, 0.30, UnitType.BLAZE, 0.20, UnitType.GHAST, 0.25, UnitType.PIGLIN_BRUTE, 0.25));
			}
		}
		Map<String, Map<UnitType, Integer>> out = new LinkedHashMap<>();
		int budget = BUDGET * 2;
		for (Map.Entry<String, Map<UnitType, Double>> e : shares.entrySet()) {
			Map<UnitType, Integer> m = new EnumMap<>(UnitType.class);
			for (Map.Entry<UnitType, Double> u : e.getValue().entrySet()) {
				m.put(u.getKey(), Math.max(1, (int) Math.round(budget * u.getValue() / u.getKey().cost)));
			}
			out.put(e.getKey(), m);
		}
		return out;
	}

	private static void plan(Side[] s) {
		boolean blight = s[0] == Side.BLIGHT || s[1] == Side.BLIGHT;
		for (boolean night : blight ? new boolean[]{true, false} : new boolean[]{true}) {
			for (UnitType a : fighters(s[0])) {
				for (UnitType b : fighters(s[1])) {
					if (!night && (a.nightOnly() || b.nightOnly())) continue;
					pending.add(new Bout(a.name() + " vs " + b.name(), night, group(a), group(b)));
				}
			}
		}
		if (Boolean.parseBoolean(System.getProperty("lvb.duel.armies", "true"))) {
			Map<String, Map<UnitType, Integer>> armiesA = armies(s[0]), armiesB = armies(s[1]);
			for (boolean night : blight ? new boolean[]{true, false} : new boolean[]{true}) {
				for (Map.Entry<String, Map<UnitType, Integer>> ea : armiesA.entrySet()) {
					for (Map.Entry<String, Map<UnitType, Integer>> eb : armiesB.entrySet()) {
						if (!night && (ea.getValue().containsKey(UnitType.PHANTOM) || eb.getValue().containsKey(UnitType.PHANTOM))) continue;
						pending.add(new Bout("ARMY " + ea.getKey() + " vs " + eb.getKey(), night, ea.getValue(), eb.getValue()));
					}
				}
			}
		}
		LightVsBlight.LOGGER.info("LVB DUEL: {} vs {}, {} bouts at {} Starshard a side", s[0], s[1], pending.size(), BUDGET);
	}

	/** Called every server tick while the duel match runs. */
	public static void tick(MinecraftServer server, Match m) {
		if (m.phase != Match.Phase.PLAYING) return;
		Side[] s = sides();
		Faction fa = m.faction(s[0]), fb = m.faction(s[1]);
		if (!planned) {
			planned = true;
			plan(s);
			waitTicks = 40;
		}
		if (waitTicks > 0) {
			waitTicks--;
			return;
		}
		if (active.isEmpty()) {
			if (pending.isEmpty()) {
				report(s);
				LightVsBlight.LOGGER.info("LVB DUEL DONE");
				server.halt(false);
				return;
			}
			startBatch(m, fa, fb);
			return;
		}
		if (m.tick % 10 != 0) return;
		boolean allDone = true;
		for (Bout bt : active) {
			if (bt.done) continue;
			List<Unit> ua = near(fa, bt.center), ub = near(fb, bt.center);
			for (Unit u : ua) leash(u, bt.center);
			for (Unit u : ub) leash(u, bt.center);
			boolean over = ua.isEmpty() || ub.isEmpty() || m.tick - bt.startTick >= LIMIT_TICKS;
			if (over) finish(m, bt, ua, ub, s);
			else allDone = false;
		}
		if (allDone) {
			for (Faction f : new Faction[]{fa, fb}) {
				for (Unit u : new ArrayList<>(f.units)) if (u.mob != null && !u.mob.isRemoved()) u.mob.discard();
			}
			active.clear();
			waitTicks = 40;
		}
	}

	private static void startBatch(Match m, Faction fa, Faction fb) {
		boolean night = pending.get(0).night;
		m.setTimeOfDay(night ? 15000 : 3000);
		int n = 0;
		for (java.util.Iterator<Bout> it = pending.iterator(); it.hasNext() && n < GRID * GRID; ) {
			Bout bt = it.next();
			if (bt.night != night) continue;
			it.remove();
			int gx = n % GRID, gz = n / GRID;
			bt.center = new Vec3(m.x0 + 32 + gx * CELL + 0.5, Match.DUEL_Y + 1, m.z0 + 32 + gz * CELL + 0.5);
			bt.startTick = m.tick;
			Vec3 west = bt.center.add(-13, 0, 0), east = bt.center.add(13, 0, 0);
			bt.spentA = spawn(m, fa, bt.a, west, east);
			bt.spentB = spawn(m, fb, bt.b, east, west);
			active.add(bt);
			n++;
		}
	}

	private static int spawn(Match m, Faction f, Map<UnitType, Integer> group, Vec3 at, Vec3 goal) {
		int spent = 0, i = 0;
		for (Map.Entry<UnitType, Integer> e : group.entrySet()) {
			UnitType t = e.getKey();
			double gap = t.scale() > 1.5 || t.isMounted() || t == UnitType.IRON_GOLEM || t == UnitType.WARDEN ? 2.6 : 1.4;
			for (int k = 0; k < e.getValue(); k++, i++) {
				int row = i / 5, col = i % 5;
				Vec3 p = at.add((at.x < goal.x ? -1 : 1) * row * gap, 0, (col - 2) * gap);
				Unit u = m.spawnUnit(f, t, p);
				if (u == null) continue;
				spent += t.cost;
				u.orderMove(goal, true);
			}
		}
		return spent;
	}

	private static List<Unit> near(Faction f, Vec3 c) {
		List<Unit> out = new ArrayList<>();
		for (Unit u : f.units) {
			if (!u.alive() || u.mob.isPassenger()) continue;
			if (Math.hypot(u.pos().x - c.x, u.pos().z - c.z) <= CELL_REACH) out.add(u);
		}
		return out;
	}

	/** A unit chasing too far from its cell is sent back into it, fighting on the way. */
	private static void leash(Unit u, Vec3 c) {
		if (Math.hypot(u.pos().x - c.x, u.pos().z - c.z) > LEASH && u.order != Unit.Order.ATTACK_MOVE) u.orderMove(c, true);
	}

	private static double standing(List<Unit> us) {
		double v = 0;
		for (Unit u : us) v += u.type.cost * Math.max(0, u.mob.getHealth()) / Math.max(1, u.mob.getMaxHealth());
		return v;
	}

	private static void finish(Match m, Bout bt, List<Unit> ua, List<Unit> ub, Side[] s) {
		bt.done = true;
		double la = bt.spentA == 0 ? 0 : standing(ua) / bt.spentA, lb = bt.spentB == 0 ? 0 : standing(ub) / bt.spentB;
		double score = la - lb;
		int secs = (m.tick - bt.startTick) / 20;
		String time = bt.night ? "night" : "day";
		String result = ua.isEmpty() && ub.isEmpty() ? "both gone" : ub.isEmpty() ? s[0] + " wins" : ua.isEmpty() ? s[1] + " wins" : "time up";
		LightVsBlight.LOGGER.info("LVB DUEL {} {} | {} {} ({}) vs {} {} ({}) | {} in {}s | left {} / {} | score {}", time, bt.label, s[0], describe(bt.a),
				bt.spentA, s[1], describe(bt.b), bt.spentB, result, secs, pct(la), pct(lb), String.format("%+.2f", score));
		if (bt.label.startsWith("ARMY")) {
			armyLines.add(String.format("%s %s: %+.2f (%s, %ds)", time, bt.label, score, result, secs));
		} else if (bt.a.size() == 1 && bt.b.size() == 1) {
			UnitType ta = bt.a.keySet().iterator().next(), tb = bt.b.keySet().iterator().next();
			results.computeIfAbsent(time, k -> new LinkedHashMap<>()).computeIfAbsent(ta, k -> new LinkedHashMap<>()).put(tb, score);
		}
		for (Unit u : ua) u.mob.discard();
		for (Unit u : ub) u.mob.discard();
	}

	private static String pct(double v) {
		return Math.round(v * 100) + "%";
	}

	private static String describe(Map<UnitType, Integer> g) {
		StringBuilder sb = new StringBuilder();
		for (Map.Entry<UnitType, Integer> e : g.entrySet()) sb.append(sb.length() == 0 ? "" : "+").append(e.getValue()).append(' ').append(e.getKey().name());
		return sb.toString();
	}

	/** The matrix (rows: first side, columns: second side) and each unit's average score against the other side. */
	private static void report(Side[] s) {
		for (Map.Entry<String, Map<UnitType, Map<UnitType, Double>>> e : results.entrySet()) {
			String time = e.getKey();
			Map<UnitType, Double> colSum = new LinkedHashMap<>();
			Map<UnitType, Integer> colN = new LinkedHashMap<>();
			for (Map.Entry<UnitType, Map<UnitType, Double>> row : e.getValue().entrySet()) {
				StringBuilder sb = new StringBuilder();
				double sum = 0;
				int wins = 0;
				for (Map.Entry<UnitType, Double> c : row.getValue().entrySet()) {
					sb.append(' ').append(c.getKey().name()).append(String.format("=%+.2f", c.getValue()));
					sum += c.getValue();
					if (c.getValue() > 0.05) wins++;
					colSum.merge(c.getKey(), -c.getValue(), Double::sum);
					colN.merge(c.getKey(), 1, Integer::sum);
				}
				int n = row.getValue().size();
				LightVsBlight.LOGGER.info("LVB DUEL ROW {} {}:{} avg {} wins {}/{} |{}", time, s[0], row.getKey().name(), String.format("%+.2f", n == 0 ? 0 : sum / n),
						wins, n, sb);
			}
			for (Map.Entry<UnitType, Double> c : colSum.entrySet()) {
				int n = colN.get(c.getKey());
				LightVsBlight.LOGGER.info("LVB DUEL COL {} {}:{} avg {}", time, s[1], c.getKey().name(), String.format("%+.2f", c.getValue() / n));
			}
		}
		for (String l : armyLines) LightVsBlight.LOGGER.info("LVB DUEL ARMY {}", l);
	}
}
