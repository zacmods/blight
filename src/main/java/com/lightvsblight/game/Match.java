package com.lightvsblight.game;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.lightvsblight.LightVsBlight;
import com.lightvsblight.mixin.EntityAccessor;
import com.lightvsblight.mixin.MobAccessor;
import com.lightvsblight.net.MatchView;
import com.lightvsblight.net.Net;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * One skirmish: a square of real Minecraft terrain in the arena dimension, two factions, and everything they own.
 */
public class Match {
	public static final int SIZE = 256;
	public static final int MARGIN = 6;
	public static final int GRID_RADIUS = 18;

	public enum Phase { PREPARING, PLAYING, ENDING, DONE }

	public final MinecraftServer server;
	public final ServerLevel level;
	public final int x0;
	public final int z0;
	public int baseY = 64;
	public Phase phase = Phase.PREPARING;
	public int tick;
	public int playTicks;
	public boolean night;
	/**
	 * The match keeps its own time of day (vanilla clock ticks, 24000 per day) and holds the world clock to it, so day
	 * and night keep cycling even in a world whose clock is paused or whose daylight cycle is switched off.
	 */
	private long matchTime = 1000;
	/** The world clock when the match began, put back at cleanup. */
	private long clockAtStart = Long.MIN_VALUE;
	public static final long DAY_TICKS = 24000;
	public static final long NIGHT_START = 13000, NIGHT_END = 23000;
	public Side winner;
	private int endTimer;
	private int prepTimer;

	public final Territory territory;
	public final Vision vision;
	/** Walkability survey of the board, taken at setup. */
	public WalkMap walk;
	public final List<Building> buildings = new ArrayList<>();
	public final List<StarshardField> fields = new ArrayList<>();
	private final Map<Integer, Unit> unitsByEntity = new HashMap<>();
	private final Map<Building, StarshardField> tapFields = new HashMap<>();

	/**
	 * What a Tap gets for a crystal, as a share of what a harvester brings home for it. Its roots reach nearly the whole
	 * field since v0.28 (they used to reach about two fifths of it, at full pay).
	 */
	public static final float TAP_PAY = Tune.f("taps.pay", 0.29f);

	/** The field a Tap is rooted in, or null. */
	public StarshardField tapField(Building b) {
		return tapFields.get(b);
	}

	/** How many of a Tap's crystals its creep has reached (only those pay). */
	public int tapReach(Building tap) {
		StarshardField field = tapFields.get(tap);
		int n = 0;
		if (field != null) for (BlockPos c : field.crystals) if (territory.isCreep(c.getX(), c.getZ())) n++;
		return n;
	}

	private final EnumMap<Side, Faction> factions = new EnumMap<>(Side.class);
	public final Map<UUID, Side> commanders = new HashMap<>();
	private final List<Strike> strikes = new ArrayList<>();
	private final RandomSource random = RandomSource.create();
	private int nextBuildingId = 1;

	private record Strike(BuildingType weapon, Faction owner, Vec3 at, int fireTick) {}

	/** Side, difficulty, day length, starting Starshard and fog, as set up before the match. */
	public final MatchSettings settings;
	/** Fractional clock ticks still owed (day length other than Normal). */
	private double clockCarry;

	public Match(MinecraftServer server, ServerLevel level, int x0, int z0, MatchSettings settings) {
		this.server = server;
		this.level = level;
		this.x0 = x0;
		this.z0 = z0;
		this.settings = settings;
		this.territory = new Territory(this);
		this.vision = new Vision(this, settings.fog());
		for (Side s : settings.sides()) {
			Faction f = new Faction(this, s);
			f.shards = settings.startShards();
			factions.put(s, f);
		}
		this.neutral = new Faction(this, Side.NEUTRAL);
		this.neutral.shards = 0;
		this.sites = new Sites(this);
	}

	/** Outpost guards and turned piglins. Not one of the two sides: never wins, never loses, has no buildings. */
	public final Faction neutral;
	/** Villages, pillager outposts and Beast Dens. */
	public final Sites sites;

	/** The two sides, then the neutrals: everything that owns units. */
	public List<Faction> unitOwners() {
		List<Faction> out = new ArrayList<>(factions.values());
		out.add(neutral);
		return out;
	}

	/** The other side of the match; null for the neutrals. */
	public Faction opponent(Faction f) {
		if (f == null || f.side == Side.NEUTRAL) return null;
		for (Faction o : factions.values()) if (o != f) return o;
		return null;
	}

	/** True if this side plays in the match. */
	public boolean has(Side side) {
		return factions.containsKey(side);
	}

	/** Lab knob: 0 = turned piglins attack the Blight too (before v0.27). */
	private static final boolean UNDEAD_KIN = Tune.f("undead.kin", 1f) > 0;

	/**
	 * Whether units {@code a} and {@code b} are foes (it works both ways). The two sides always fight; outpost guards
	 * fight only sides that attacked their outpost; Turned piglins and the Blight are both undead: no fight.
	 */
	public boolean hostile(Unit a, Unit b) {
		if (a.faction == b.faction) return false;
		Unit wild = a.faction == neutral ? a : b.faction == neutral ? b : null;
		if (wild == null) return true;
		Unit other = wild == a ? b : a;
		// a piglin that has turned is undead: the Blight's own kind, whatever it was sent here to do
		if (UNDEAD_KIN && other.faction.side == Side.BLIGHT && (wild.type == UnitType.ZOMBIFIED_PIGLIN || wild.type == UnitType.ZOGLIN)) return false;
		if (wild.guardOf != null) return wild.guardOf.provoked.contains(other.faction.side); // outposts keep the peace until attacked
		return true;
	}

	/** Every unit that {@code from} could fight (live or not; callers check). */
	public List<Unit> foesOf(Unit from) {
		List<Unit> out = new ArrayList<>();
		for (Faction o : unitOwners()) {
			if (o == from.faction) continue;
			for (Unit u : o.units) if (hostile(from, u)) out.add(u);
		}
		return out;
	}

	public Faction faction(Side side) {
		return factions.get(side);
	}

	/** The main building (construction yard) each side deploys. */
	public static BuildingType yardOf(Side side) {
		return Tech.yard(side);
	}

	public Iterable<Faction> factions() {
		return factions.values();
	}

	public Vec3 center() {
		return new Vec3(x0 + SIZE / 2.0, baseY, z0 + SIZE / 2.0);
	}

	// =================================================================== terrain helpers

	public boolean inArena(int x, int z) {
		return x >= x0 && x < x0 + SIZE && z >= z0 && z < z0 + SIZE;
	}

	public boolean inArena(double x, double z, int margin) {
		return x >= x0 + margin && x < x0 + SIZE - margin && z >= z0 + margin && z < z0 + SIZE - margin;
	}

	/** First free block above the ground: where a mob stands. */
	public int surfaceY(int x, int z) {
		return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z)).getY();
	}

	/** The topmost ground block, skipping crystals, plants and snow. */
	public int groundBlockY(int x, int z) {
		int y = surfaceY(x, z) - 1;
		int floor = level.getMinY();
		while (y > floor) {
			BlockState s = level.getBlockState(new BlockPos(x, y, z));
			if (s.isAir() || isCrystal(s) || (s.canBeReplaced() && s.getFluidState().isEmpty())) {
				y--;
				continue;
			}
			break;
		}
		return y;
	}

	private static boolean isCrystal(BlockState s) {
		return StarshardBlocks.isCrystal(s);
	}

	public boolean isProtectedColumn(int x, int z) {
		if (sites.protects(x, z)) return true;
		for (Building b : buildings) {
			if (!b.destroyed && b.containsColumn(x, z, 0)) return true;
		}
		for (StarshardField f : fields) {
			if (Math.abs(x - f.core.getX()) <= 1 && Math.abs(z - f.core.getZ()) <= 1) return true;
		}
		return false;
	}

	// =================================================================== lifecycle

	/** Kicks off chunk loading for the whole battlefield. */
	private String restoreDifficulty;

	public void beginPreparing() {
		if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) {
			restoreDifficulty = "peaceful";
			command("difficulty easy");
		}
		String dim = level.dimension().identifier().toString();
		int half = SIZE / 2;
		for (int qx = 0; qx < 2; qx++) {
			for (int qz = 0; qz < 2; qz++) {
				int ax = x0 + qx * half, az = z0 + qz * half;
				command("execute in " + dim + " run forceload add " + ax + " " + az + " " + (ax + half - 1) + " " + (az + half - 1));
			}
		}
		prepTimer = 0;
	}

	// ------------------------------------------------------------ game speed, pause, weather

	/** Game speed (1 = normal) and pause, through Minecraft's tick rate; put back when the match ends. */
	public float speed = 1f;
	public boolean paused;
	private float tickRateAtStart = -1;
	private boolean wasRaining, wasThundering, weatherHeld;

	public void setSpeed(float s) {
		speed = MatchSettings.snapSpeed(s);
		LightVsBlight.LOGGER.info("LVB game speed {} (asked for {})", speed, s);
		command("tick rate " + 20 * speed);
		sendViews();
	}

	public void setPaused(boolean p) {
		setPaused(p, "");
	}

	/** A match between two players: nobody gets an AI, and pausing and the like are told to both. */
	public boolean versus;
	/** The players' names by side (versus). */
	public final EnumMap<Side, String> names = new EnumMap<>(Side.class);
	private String pauseNote = "";

	/** What both players read under "Paused". */
	public void setPauseNote(String note) {
		pauseNote = note;
		sendViews();
	}

	public void setPaused(boolean p, String note) {
		if (paused == p) return;
		paused = p;
		pauseNote = p ? note : "";
		command(p ? "tick freeze" : "tick unfreeze");
		sendViews(); // the match stops sending views while paused: show the pause now
	}

	/** No weather during a match: Minecraft's rain is heavy to look at and not part of the game (yet). */
	private void holdWeather() {
		if (!weatherHeld) {
			wasRaining = server.overworld().isRaining();
			wasThundering = server.overworld().isThundering();
			weatherHeld = true;
		}
		command("weather clear 6000000");
	}

	private void releaseSpeedAndWeather() {
		if (paused) command("tick unfreeze");
		if (tickRateAtStart > 0) command("tick rate " + tickRateAtStart);
		if (weatherHeld) command(wasThundering ? "weather thunder" : wasRaining ? "weather rain" : "weather clear");
	}

	public void command(String cmd) {
		try {
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd);
		} catch (Throwable t) {
			LightVsBlight.LOGGER.warn("Command failed: {}", cmd, t);
		}
	}

	/** Lab knob path.budget: ms a tick may spend on units looking for paths before the rest wait their turn; 0 = no limit. */
	private static final long PATH_BUDGET = (long) (Tune.f("path.budget", 8f) * 1e6);
	/** Spent on path searches this tick. */
	long pathNanos;
	private long pathMax;

	boolean pathsBusy() {
		return PATH_BUDGET > 0 && pathNanos > PATH_BUDGET;
	}

	/** Time spent per part of a tick since the last PERF line (test runs log it every 30 s). */
	private final long[] perf = new long[6];
	private long perfMax;
	private int perfTicks;
	private static final String[] PERF_PARTS = {"units", "buildings+territory", "factions+ai", "combat+sites", "vision+views", "total"};

	private void perfLog() {
		if (perfTicks == 0) return;
		StringBuilder sb = new StringBuilder("LVB PERF t=" + playTicks / 20 + "s units=" + unitCount() + " max tick " + String.format("%.1f", perfMax / 1e6) + " ms, most on paths " + String.format("%.1f", pathMax / 1e6) + " ms; average ms:");
		for (int i = 0; i < perf.length; i++) sb.append(' ').append(PERF_PARTS[i]).append('=').append(String.format("%.2f", perf[i] / 1e6 / perfTicks));
		LightVsBlight.LOGGER.info(sb.toString());
		java.util.Arrays.fill(perf, 0);
		perfMax = 0;
		pathMax = 0;
		perfTicks = 0;
	}

	private int unitCount() {
		int n = 0;
		for (Faction f : unitOwners()) n += f.units.size();
		return n;
	}

	public void tick() {
		tick++;
		switch (phase) {
			case PREPARING -> tickPreparing();
			case PLAYING -> {
				long t0 = System.nanoTime();
				tickPlaying();
				long dt = System.nanoTime() - t0;
				perf[5] += dt;
				perfMax = Math.max(perfMax, dt);
				pathMax = Math.max(pathMax, pathNanos);
				pathNanos = 0;
				perfTicks++;
				if (MatchManager.DIAG && playTicks % 600 == 0) perfLog();
			}
			case ENDING -> {
				tickPlaying();
				if (--endTimer <= 0) phase = Phase.DONE;
			}
			case DONE -> {}
		}
	}

	private void tickPreparing() {
		prepTimer++;
		if (prepTimer % 20 != 0) return;
		int loaded = 0, total = 0;
		for (int cx = x0 >> 4; cx < (x0 + SIZE) >> 4; cx++) {
			for (int cz = z0 >> 4; cz < (z0 + SIZE) >> 4; cz++) {
				total++;
				if (level.hasChunk(cx, cz)) loaded++;
			}
		}
		int pct = total == 0 ? 100 : loaded * 100 / total;
		// the commanders wait at home (above the hotbar) until it's ready
		for (UUID id : commanders.keySet()) {
			ServerPlayer p = server.getPlayerList().getPlayer(id);
			if (p != null) p.sendSystemMessage(net.minecraft.network.chat.Component.literal("Shardfall: preparing the battlefield... " + pct + "%"), true);
		}
		if (loaded >= total || prepTimer > 20 * 90) {
			if (duelMode) setupDuelGround();
			else setupBattlefield();
		}
	}

	/** Duel test (CI): no bases, sites or AI; unit groups fight on a flat platform above the arena (see Duels). */
	public boolean duelMode;
	/** Height of the duel platform's floor. */
	public static final int DUEL_Y = 250;

	private void setupDuelGround() {
		BlockState floor = Blocks.SMOOTH_STONE.defaultBlockState();
		for (int x = x0 + 4; x < x0 + SIZE - 4; x++) {
			for (int z = z0 + 4; z < z0 + SIZE - 4; z++) level.setBlock(new BlockPos(x, DUEL_Y, z), floor, 2);
		}
		baseY = DUEL_Y + 1;
		for (Faction f : factions.values()) f.basePos = new Vec3(x0 + SIZE / 2.0, DUEL_Y + 1, z0 + SIZE / 2.0);
		startClock();
		phase = Phase.PLAYING;
		tickRateAtStart = server.tickRateManager().tickrate();
		holdWeather();
		LightVsBlight.LOGGER.info("LVB DUEL: platform ready at y={} ({})", DUEL_Y, settings.summary());
	}

	private void setupBattlefield() {
		int cx = x0 + SIZE / 2, cz = z0 + SIZE / 2;
		baseY = surfaceY(cx, cz);
		int thickets = Tune.f("thicket", 1f) > 0 ? Forestry.clearThickets(this, settings.forests().felled > 0) : 0;
		int felled = Forestry.fell(this, settings.forests().felled, random);
		int pruned = settings.forests().felled > 0 ? Forestry.pruneLow(this) : 0;
		walk = new WalkMap(this);
		walk.build();
		LightVsBlight.LOGGER.info("LVB AI: {} blocks of bamboo, cactus, berry bushes and huge mushrooms cleared; {}% of the map can be walked", thickets,
				Math.round(walk.coverage() * 100));
		LightVsBlight.LOGGER.info("Shardfall: {}% of the battlefield is in the main walkable region ({} powder snow blocks packed)",
				Math.round(walk.coverage() * 100), walk.packedSnow);
		Side[] pair = settings.sides();
		if (Tune.f("map.swap", 0f) > 0) pair = new Side[]{pair[1], pair[0]}; // lab: does it matter who starts in the west?
		Vec3 hearthBase = findBaseSite(cx - 92, cz, yardOf(pair[0]));
		Vec3 blightBase = findBaseSite(cx + 92, cz, yardOf(pair[1]));
		faction(pair[0]).basePos = withSurface(hearthBase);
		faction(pair[1]).basePos = withSurface(blightBase);
		LightVsBlight.LOGGER.info("LVB AI: base sites (arena coords) {}={},{} {}={},{}", pair[0], (int) hearthBase.x - x0,
				(int) hearthBase.z - z0, pair[1], (int) blightBase.x - x0, (int) blightBase.z - z0);

		// The map is mirrored through its centre so neither side gets the better half. Each side has a home field near
		// its base and, out on its own flank, a village with a field beside it; a pillager outpost sits on each half and
		// a Beast Den on each far flank. There is no field in the middle (v0.40): the big one there gave more than a side's other
		// two together, and whoever held it at minute 10 won 83% of 105 games. Its crystals went to the other four.
		taken.clear();
		taken.add(new double[]{hearthBase.x, hearthBase.z, 24});
		taken.add(new double[]{blightBase.x, blightBase.z, 24});
		int[][] villages = {{-40, -80}, {40, 80}}, outposts = {{-12, 92}, {12, -92}}, dens = {{-62, 86}, {62, -86}};
		List<Sites.Site> villageSites = new ArrayList<>();
		for (int[] o : villages) {
			// a village needs open, level ground for its houses and for whoever comes to hold it (one ended up on a riverbank)
			int[] p = walk.goodFieldSpot(cx + o[0], cz + o[1], java.util.Set.of(), (x, z) -> clearOfTaken(x, z, 13) && walk.reachableShare(x, z, 11) >= 0.85);
			if (clearOfTaken(p[0], p[1], 13) && walk.reachableShare(p[0], p[1], 11) >= 0.85) taken.add(new double[]{p[0], p[1], 13});
			else p = spotFor(cx + o[0], cz + o[1], 13);
			villageSites.add(sites.add(Sites.Kind.VILLAGE, p[0], p[1]));
		}
		for (int[] o : outposts) {
			// wide berth: the guards go for anything within about 20 blocks, and harvesters shouldn't walk into them
			int[] p = spotFor(cx + o[0], cz + o[1], 16);
			sites.add(Sites.Kind.OUTPOST, p[0], p[1]);
		}
		for (int[] o : dens) {
			int[] p = spotFor(cx + o[0], cz + o[1], 7);
			sites.add(Sites.Kind.DEN, p[0], p[1]);
		}
		// the sites' buildings changed the ground: survey it again before placing fields and units
		walk.build();

		List<double[]> fieldPlan = new ArrayList<>(); // nominal x, z, crystals, growth, rich
		double home = Tune.f("home.size", 18f), flank = Tune.f("village.size", 24f);
		fieldPlan.add(new double[]{cx - 66, cz + 34, home, 0.11, 0});
		fieldPlan.add(new double[]{cx + 66, cz - 34, home, 0.11, 0});
		for (Sites.Site v : villageSites) {
			// beside the village, on the side facing the middle of the map
			double dx = cx - v.center.getX(), dz = cz - v.center.getZ(), len = Math.max(1, Math.hypot(dx, dz));
			fieldPlan.add(new double[]{v.center.getX() + dx / len * 22, v.center.getZ() + dz / len * 22, flank, 0.11, 0});
		}
		// lab knob: 26 = the middle field of v0.11 to v0.39 (with home.size=14,village.size=18,hearth.yield=1.1,gilded.yield=1.6)
		int middle = (int) Tune.f("middle.size", 0f);
		if (middle > 0) fieldPlan.add(new double[]{cx, cz, middle, Tune.f("middle.growth", 0.15f), middle > 20 ? 1 : 0});
		for (int i = 0; i < fieldPlan.size(); i++) {
			double[] plan = fieldPlan.get(i);
			int size = (int) plan[2];
			// Move the field onto ground both armies can walk to (no fields stranded on cliffs or across ravines).
			java.util.Set<Long> tried = new java.util.HashSet<>();
			StarshardField field = null;
			for (int attempt = 0; attempt < 5; attempt++) {
				int[] spot = i < 2 && FAIR_FIELDS ? homeFieldSpot(i == 0 ? hearthBase : blightBase, i == 0 ? 1 : -1, tried) : null;
				if (spot == null) spot = walk.goodFieldSpot((int) plan[0], (int) plan[1], tried, (x, z) -> clearOfTaken(x, z, 9));
				int fx = spot[0], fz = spot[1];
				tried.add(((long) fx << 32) | (fz & 0xFFFFFFFFL));
				if (field != null) field.clear(level); // the last try came up short: take it back
				field = new StarshardField(i, new BlockPos(fx, groundBlockY(fx, fz), fz), size, (float) plan[3], plan[4] > 0);
				field.generate(this, random);
				if (field.crystals.size() >= size * 2 / 3) break;
			}
			fields.add(field);
			taken.add(new double[]{field.core.getX(), field.core.getZ(), 9});
		}
		if (settings.forests() == MatchSettings.Forests.THINNED) {
			// no trees right around bases, fields and sites: room to build, harvest and fight
			for (Faction f : factions.values()) felled += Forestry.clearAround(this, (int) f.basePos.x, (int) f.basePos.z, 20);
			for (Sites.Site s : sites.list) felled += Forestry.clearAround(this, s.center.getX(), s.center.getZ(), (int) s.kind.radius + 6);
			for (StarshardField fl : fields) felled += Forestry.clearAround(this, fl.core.getX(), fl.core.getZ(), 11);
			walk.build();
		}
		// a field can cut its own crystals off (its core and rocks are in the way on a slope): harvesters would stand and stare
		int cutOff = 0;
		for (StarshardField fl : fields) cutOff += fl.dropUnreachable(this);
		if (cutOff > 0) LightVsBlight.LOGGER.info("LVB AI: {} crystals nobody could reach were taken away", cutOff);
		LightVsBlight.LOGGER.info("Shardfall: {} trees felled and {} low leaves cleared ({} forests); {}% of the battlefield is walkable",
				felled, pruned, settings.forests().label, Math.round(walk.coverage() * 100));
		sites.populate();

		for (Faction f : factions.values()) spawnStartingForces(f);
		startClock();

		for (Faction f : factions.values()) {
			if (f.commander == null || MatchManager.AUTOPILOT) {
				f.ai = new AiCommander(this, f);
				f.incomeMult = settings.difficulty().incomeFor(f.side);
				f.speedMult = settings.difficulty().speed;
				f.ai.deployAtStart();
			}
		}
		phase = Phase.PLAYING;
		tickRateAtStart = server.tickRateManager().tickrate();
		holdWeather();
		if (settings.speed() != 1f) setSpeed(settings.speed());
		// Only now do the commanders come over: their game loads the finished battlefield once, instead of watching
		// tens of thousands of blocks change (felled trees) and relighting and rebuilding all of it while they play.
		for (Map.Entry<UUID, Side> e : commanders.entrySet()) {
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			if (p != null) MatchManager.enterArena(this, p, e.getValue(), faction(e.getValue()).basePos);
		}
		if (restoreDifficulty != null) {
			for (Side s : commanders.values()) announce(faction(s), "Minecraft's difficulty is on Easy during the match (mobs can't exist in Peaceful); it goes back afterwards", "");
		}
		LightVsBlight.LOGGER.info("Shardfall: skirmish settings: {}{}", settings.summary(), versus ? " (two players: " + names + ")" : "");
		for (Side s : commanders.values()) {
			Side o = opponent(faction(s)).side;
			announce(faction(s), versus ? "You against " + names.get(o) + ", who plays " + o.the() + ": " + settings.mapSummary() : "Skirmish: " + settings.summary(), "");
		}
		for (Map.Entry<UUID, Side> e : commanders.entrySet()) {
			Faction f = faction(e.getValue());
			announce(f, f.side == Side.HEARTH
					? "Battlefield ready. Select your Llama Caravan and press G to deploy the Town Hall."
					: f.side == Side.NETHER ? "Battlefield ready. Select your Ember Core and press G to raise the Great Portal."
					: "Battlefield ready. Select your Rift Seed and press G to open The Heart.", "block.beacon.activate");
		}
	}

	/** Things already on the map at setup (x, z, radius): bases, sites, fields. New things keep clear of them. */
	private final List<double[]> taken = new ArrayList<>();

	private boolean clearOfTaken(int x, int z, double r) {
		if (!inArena(x - (int) r - 4, z - (int) r - 4) || !inArena(x + (int) r + 4, z + (int) r + 4)) return false;
		for (double[] t : taken) if (Math.hypot(x - t[0], z - t[1]) < t[2] + r) return false;
		return true;
	}

	/** Lab knob: 0 = home fields placed from the middle of the map (before v0.26), up to 25 blocks nearer one base. */
	private static final boolean FAIR_FIELDS = Tune.f("map.fair", 1f) > 0;
	/** How far each base is from its home field. */
	private static final int HOME_FIELD = 42;

	/**
	 * A spot for a side's home field, the same distance from both bases. They used to be placed from the middle of the
	 * map: a base that had to move for flat ground could end up 60 blocks from its first crystals and its enemy 32
	 * (1,700 AI games: a side 10+ blocks farther than its enemy won 39%). {@code dir}: 1 for the west base, -1 for the
	 * east one (mirrored). Prefers a direct walk. Null when nothing fits: then the old way.
	 */
	private int[] homeFieldSpot(Vec3 base, int dir, java.util.Set<Long> avoid) {
		double want = Math.atan2(34 * dir, 26 * dir);
		for (int pass = 0; pass < 4; pass++) {
			int slack = pass < 2 ? 2 : 5;
			double need = pass % 2 == 0 ? 0.85 : 0.7;
			for (int turn = 0; turn <= 18; turn++) {
				for (int sign = 1; sign >= (turn == 0 ? 1 : -1); sign -= 2) {
					double ang = want + Math.toRadians(turn * 5 * sign);
					for (int k = 0; k <= slack * 2; k++) {
						int d = HOME_FIELD + (k % 2 == 0 ? k / 2 : -(k + 1) / 2);
						int x = (int) Math.round(base.x + Math.cos(ang) * d), z = (int) Math.round(base.z + Math.sin(ang) * d);
						if (!inArena(x - 10, z - 10) || !inArena(x + 10, z + 10)) continue;
						if (!walk.dryReachable(x, z) || avoid.contains(((long) x << 32) | (z & 0xFFFFFFFFL)) || !clearOfTaken(x, z, 9)) continue;
						if (walk.reachableShare(x, z, 6) < need) continue;
						int steps = walk.walkLength((int) base.x, (int) base.z, x, z);
						if (steps < 0 || steps > (Math.abs(x - base.x) + Math.abs(z - base.z)) * 1.25 + 4) continue;
						return new int[]{x, z};
					}
				}
			}
		}
		LightVsBlight.LOGGER.info("LVB AI: no home field spot {} blocks from the {} base with a direct walk", HOME_FIELD, dir > 0 ? "west" : "east");
		return null;
	}

	/** A reachable spot near the nominal one, clear of everything already placed; it's then taken too. */
	private int[] spotFor(int nx, int nz, double r) {
		int[] spot = walk.goodFieldSpot(nx, nz, java.util.Set.of(), (x, z) -> clearOfTaken(x, z, r));
		taken.add(new double[]{spot[0], spot[1], r});
		return spot;
	}

	/** Nearest dry, fairly flat spot to the nominal base position, with room for the yard and its escorts. */
	private Vec3 findBaseSite(int nx, int nz, BuildingType yard) {
		int half = yard.sizeX / 2 + 2;
		for (int maxSteep : new int[]{3, 5, 7}) {
			for (int r = 0; r <= 48; r += 4) {
				for (int a = 0; a < Math.max(1, r * 2); a++) {
					double ang = a * Math.PI * 2 / Math.max(1, r * 2);
					int x = nx + (int) Math.round(Math.cos(ang) * r), z = nz + (int) Math.round(Math.sin(ang) * r);
					if (!inArena(x - half - MARGIN, z - half - MARGIN) || !inArena(x + half + MARGIN, z + half + 14 + MARGIN)) continue;
					int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
					boolean wet = false;
					// the yard footprint plus the strip in front of it where the escorts wait
					for (int dx = -half; dx <= half && !wet; dx++) {
						for (int dz = -half; dz <= half + 12; dz++) {
							int y = groundBlockY(x + dx, z + dz);
							if (!level.getBlockState(new BlockPos(x + dx, y, z + dz)).getFluidState().isEmpty()) {
								wet = true;
								break;
							}
							if (dz <= half) {
								lo = Math.min(lo, y);
								hi = Math.max(hi, y);
							}
						}
					}
					// the yard's front door and the escort area must be on the main walkable region
					boolean connected = walk == null || (walk.reachable(x, z + half + 2) && walk.reachableShare(x, z + half + 6, 4) > 0.6);
					if (!wet && hi - lo <= maxSteep && connected) return new Vec3(x + 0.5, 0, z + 0.5);
				}
			}
		}
		LightVsBlight.LOGGER.info("LVB AI: no good {} site within 48 blocks of {},{}; using the nominal spot", yard, nx - x0, nz - z0);
		return new Vec3(nx + 0.5, 0, nz + 0.5);
	}

	private Vec3 withSurface(Vec3 p) {
		return new Vec3(p.x, surfaceY((int) Math.floor(p.x), (int) Math.floor(p.z)), p.z);
	}

	private void spawnStartingForces(Faction f) {
		// Escorts wait south of the deploy spot so the construction yard doesn't rise on top of them.
		Vec3 b = f.basePos;
		Vec3 e = withSurface(b.add(0, 0, 11));
		if (f.side == Side.HEARTH) {
			spawnUnit(f, UnitType.CARAVAN, b);
			spawnUnit(f, UnitType.MILITIA, e.add(2, 0, 0));
			spawnUnit(f, UnitType.MILITIA, e.add(-2, 0, 0));
			spawnUnit(f, UnitType.CROSSBOWMAN, e.add(0, 0, 2));
			spawnUnit(f, UnitType.WOLF, e.add(4, 0, 2));
			spawnUnit(f, UnitType.COPPER_GOLEM, e.add(-4, 0, 2));
		} else if (f.side == Side.NETHER) {
			spawnUnit(f, UnitType.EMBER_CORE, b);
			spawnUnit(f, UnitType.PIGLIN, e.add(2, 0, 0));
			spawnUnit(f, UnitType.PIGLIN, e.add(-2, 0, 0));
			spawnUnit(f, UnitType.PIGLIN_CROSSBOW, e.add(0, 0, 2));
			spawnUnit(f, UnitType.HOGLIN, e.add(4, 0, 2));
			spawnUnit(f, UnitType.EMBER_GLUTTON, e.add(-4, 0, 2));
			if (Tune.f("gilded.glutton2", 1f) > 0) spawnUnit(f, UnitType.EMBER_GLUTTON, e.add(-4, 0, 0));
			spawnUnit(f, UnitType.STRIDER, e.add(-1, 0, 0)); // a scout from the start (Zac, v0.27)
		} else {
			spawnUnit(f, UnitType.RIFT_SEED, b);
			spawnUnit(f, UnitType.ZOMBIE, e.add(2, 0, 0));
			spawnUnit(f, UnitType.ZOMBIE, e.add(-2, 0, 0));
			spawnUnit(f, UnitType.ZOMBIE, e.add(0, 0, 2));
			spawnUnit(f, UnitType.SKELETON, e.add(4, 0, 2));
			spawnUnit(f, UnitType.SPIDER, e.add(-4, 0, 2));
			// a bigger band to start with (Zac, v0.30): the Hearth could walk over the Blight in the first minutes
			for (int i = 0; i < (int) Tune.f("blight.start", 3f); i++) {
				spawnUnit(f, i % 3 == 2 ? UnitType.SKELETON : UnitType.ZOMBIE, e.add(i % 3 * 2 - 2, 0, 4 + i / 3 * 2));
			}
			for (int i = 0; i < (int) Tune.f("blight.giant", 1f); i++) spawnUnit(f, UnitType.GIANT, e.add(2 + i * 2, 0, -2)); // one from the start (Zac, v0.37)
		}
	}

	public void beginEnding(Side winningSide) {
		if (phase == Phase.ENDING || phase == Phase.DONE) return;
		winner = winningSide;
		phase = Phase.ENDING;
		endTimer = 200;
		for (Map.Entry<UUID, Side> e : commanders.entrySet()) {
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			if (p == null) continue;
			boolean won = e.getValue() == winningSide;
			Net.send(p, new Net.EventPayload("end", won ? "VICTORY" : "DEFEAT", won ? "ui.toast.challenge_complete" : "entity.wither.death", 0, 0));
		}
	}

	/** Removes every unit and releases the chunks. Terrain is left as the battle left it. */
	public void cleanup() {
		releaseSpeedAndWeather();
		if (restoreDifficulty != null) command("difficulty " + restoreDifficulty);
		if (clockAtStart != Long.MIN_VALUE) setClock(clockAtStart);
		sites.cleanup();
		for (Faction f : unitOwners()) {
			for (Unit u : f.units) {
				if (u.mob != null && !u.mob.isRemoved()) u.mob.discard();
			}
			f.units.clear();
		}
		for (List<Mob> rs : riders.values()) for (Mob r : rs) if (!r.isRemoved()) r.discard();
		riders.clear();
		unitsByEntity.clear();
		String dim = level.dimension().identifier().toString();
		command("execute in " + dim + " run forceload remove all");
	}

	// =================================================================== main loop

	private void tickPlaying() {
		playTicks++;
		if (playTicks == 20 * SUN_GRACE && !night) {
			Faction b = factions.get(Side.BLIGHT);
			if (b != null && !b.research.contains(Research.IRON_HELMS)) announce(b, "The sun now burns your undead off the sculk (Iron Helms stop it)", "");
		}
		clockCarry += settings.dayLength().rate;
		long step = (long) clockCarry;
		matchTime += step;
		clockCarry -= step;
		syncClock();
		if (tick % 20 == 0) night = computeNight();

		long p0 = System.nanoTime();
		// units
		// Iterate over snapshots: a unit's action can add or remove units (spawns, conversions, deaths).
		for (Faction f : unitOwners()) {
			for (Unit u : new ArrayList<>(f.units)) {
				if (!u.alive()) {
					if (u.type == UnitType.AIRSHIP) {
						Fx.sound(level, u.pos(), Sounds.AIRSHIP_DOWN, 3f, 0.6f);
						Fx.sound(level, u.pos(), Sounds.AIRSHIP_CREAK, 3f, 0.5f);
					}
					if (u.type == UnitType.MAGMA_CUBE && u.mob.isDeadOrDying()) splitMagma(u);
					if (u.mob.isDeadOrDying() && f.side != Side.BLIGHT && f != neutral) sculkCatalyst(u);
					if (u.mob.isDeadOrDying()) {
						f.unitsLost++;
						f.lostByType.merge(u.type.name(), 1, Integer::sum);
						Vec3 dp = u.pos();
						f.diedWhere.merge((u.inWave ? "attacking" : "home") + (territory.isLit(dp.x, dp.z) ? "-lit" : "") + (night ? "-night" : "-day"), 1, Integer::sum);
					}
					if (u.mob.isDeadOrDying() && u.type.role == UnitType.Role.HARVESTER) {
						f.harvestersLost++;
						if (f.harvestersGone++ == 0) f.harvestersToldAt = Math.max(f.harvestersToldAt, tick - 180); // give a raid a second to show its size
						if (f.commander != null) focusHint(f, u.pos());
					}
					f.units.remove(u);
					unitsByEntity.values().remove(u);
					dropRider(u.mob);
					u.dropCargo();
					continue;
				}
				if (!inArena(u.pos().x, u.pos().z, 0) && (tick + u.mob.getId()) % 40 == 0) {
					// step back inside. Not every tick: each order starts the walk over, so a unit a hair over the edge stood there for good
					Vec3 out = u.pos();
					u.orderMove(withSurface(new Vec3(Math.clamp(out.x, x0 + 10, x0 + SIZE - 10), out.y, Math.clamp(out.z, z0 + 10, z0 + SIZE - 10))), false);
				}
				u.tick();
				if (tick % 20 == 0) u.tickEffects(night);
				if (tick % 100 == 0) stripAi(u.mob);
			}
		}

		for (Faction f : factions.values()) tellHarvestersLost(f);
		long p1 = System.nanoTime();
		perf[0] += p1 - p0;
		// buildings rising
		for (Building b : new ArrayList<>(buildings)) {
			if (!b.complete && !b.destroyed && b.tickRise(level)) {
				onBuildingComplete(b);
			}
			if (b.restyleAt >= 0 && !b.destroyed) b.tickRestyle(level);
			if (b.repairing) tickRepair(b);
		}

		if (tick % 20 == 0) {
			for (Faction f : factions.values()) updateGrid(f);
		}
		if (tick % 10 == 0) territory.tick(tick);

		long p2 = System.nanoTime();
		perf[1] += p2 - p1;
		for (Faction f : factions.values()) {
			tickSidebar(f);
			tickLevel(f);
			tickProduction(f);
			tickSuperweapons(f);
			if (f.ai != null && tick % 20 == 0 && phase == Phase.PLAYING) f.ai.tick();
			if (MatchManager.DIAG && phase == Phase.PLAYING && playTicks % 600 == 300) logStatus(f);
		}
		long p3 = System.nanoTime();
		perf[2] += p3 - p2;
		tickDefenses();
		tickStrikes();
		tickWithers();
		tickEclipses();
		tickFrames();
		tickBreaches();
		if (tick % 5 == 0) tickRain();
		if (tick % 10 == 0) tickGates();
		if (tick % 20 == 0) tickWebNests();

		if (tick % 20 == 0) {
			for (StarshardField field : fields) field.tickGrowth(this, random);
			for (Map.Entry<Building, StarshardField> e : new ArrayList<>(tapFields.entrySet())) {
				Building tap = e.getKey();
				if (tap.destroyed || !tap.complete || !tap.active) continue;
				boolean greedy = tap.greedy && tap.faction.research.contains(Research.GREEDY_ROOTS);
				float pay = TAP_PAY * (!greedy && tap.faction.research.contains(Research.DEEP_ROOTS) ? StarshardField.DEEP_ROOTS : 1);
				float got = pay * e.getValue().tickDrain(this, tap, greedy);
				tap.faction.earn(got, "taps");
				e.getValue().book(tap.faction.side, got);
			}
		}
		if (tick % 20 == 0) {
			creepIncome();
			netherIncome();
		}
		if (tick % 20 == 0 && phase == Phase.PLAYING) sites.tick();
		if (tick % 1200 == 0 && phase == Phase.PLAYING && server.overworld().isRaining()) holdWeather(); // someone made it rain
		if (tick % 40 == 0) purgeStrays();
		if (tick % 20 == 0 && phase == Phase.PLAYING && playTicks > 200 && !duelMode) checkVictory();
		long p4 = System.nanoTime();
		perf[3] += p4 - p3;
		if (tick % 10 == 0) {
			vision.update();
			tickShriekers();
			sendViews();
		}
		perf[4] += System.nanoTime() - p4;
		if (STRESS > 0) stress();
	}

	/** Lab knob stress.ramp=1 (stress.yml): how much bigger armies cost. Off in every real game. */
	private static final int STRESS = (int) Tune.f("stress.ramp", 0f);
	private static final int[] STRESS_POP = {100, 150, 200, 300};

	/**
	 * From the first minute both armies are filled up to 100, 150, 200 and 300 population, 90 seconds each, topped up
	 * every 5 seconds and sent to fight over the middle of the map; logs what a whole server tick costs.
	 */
	private void stress() {
		int step = (playTicks - 1200) / 1800;
		if (playTicks < 1200 || step >= STRESS_POP.length || playTicks % 100 != 0) return;
		int want = STRESS_POP[step];
		if (playTicks % 200 == 0) {
			long worst = 0;
			for (long t : server.getTickTimesNanos()) worst = Math.max(worst, t);
			StringBuilder pops = new StringBuilder();
			for (Faction f : factions.values()) pops.append(f.pop()).append(' ');
			LightVsBlight.LOGGER.info("LVB STRESS t={}s level={} pop {}units={} server tick {} ms on average, worst {} ms", playTicks / 20, want, pops,
					unitCount(), String.format("%.1f", server.getAverageTickTimeNanos() / 1e6), String.format("%.1f", worst / 1e6));
		}
		// and every 20 seconds one order to everybody at once, as a player does
		if (playTicks % 400 == 0) {
			Vec3 to = center().add(0, 0, playTicks % 800 == 0 ? 45 : -45);
			for (Faction f : factions.values()) for (Unit u : f.units) if (u.aiIgnore) u.orderMove(to, false);
			return;
		}
		if (playTicks % 400 == 200) for (Faction f : factions.values()) for (Unit u : f.units) if (u.aiIgnore) u.orderMove(center(), true);
		for (Faction f : factions.values()) {
			UnitType[] mix = switch (f.side) {
				case HEARTH -> new UnitType[]{UnitType.MILITIA, UnitType.CROSSBOWMAN, UnitType.MILITIA, UnitType.LANCER, UnitType.CROSSBOWMAN, UnitType.IRON_GOLEM};
				case BLIGHT -> new UnitType[]{UnitType.ZOMBIE, UnitType.SKELETON, UnitType.ZOMBIE, UnitType.SPIDER, UnitType.SKELETON, UnitType.SKELETON_HORSEMAN};
				default -> new UnitType[]{UnitType.PIGLIN, UnitType.PIGLIN_CROSSBOW, UnitType.PIGLIN, UnitType.HOGLIN, UnitType.PIGLIN_CROSSBOW, UnitType.PIGLIN_BRUTE};
			};
			double side = f == factions.values().iterator().next() ? -1 : 1;
			for (int i = 0; f.pop() < want && i < 400; i++) {
				double x = center().x + side * (14 + random.nextInt(26)), z = center().z + random.nextInt(50) - 25;
				Unit u = spawnUnit(f, mix[i % mix.length], new Vec3(x, surfaceY((int) Math.floor(x), (int) Math.floor(z)), z));
				if (u == null) continue;
				u.aiIgnore = true;
				u.orderMove(center(), true);
			}
		}
	}

	private boolean computeNight() {
		long t = timeOfDay();
		return t >= NIGHT_START && t < NIGHT_END;
	}

	// =================================================================== time of day

	/** Ticks into the current day, 0..23999 (1000 is morning, 13000 dusk, 23000 dawn). */
	public long timeOfDay() {
		return Math.floorMod(matchTime, DAY_TICKS);
	}

	/** The arena's world clock in total ticks, or Long.MIN_VALUE if it can't be read. */
	public long worldClock() {
		try {
			var clock = level.dimensionType().defaultClock();
			if (clock.isPresent()) return level.clockManager().getInstance(clock.get()).totalTicks();
		} catch (Throwable ignored) {
		}
		return Long.MIN_VALUE;
	}

	private void setClock(long ticks) {
		command("execute in " + level.dimension().identifier() + " run time set " + ticks);
	}

	/** Match start: remember the world's time, then begin on the next morning. */
	private void startClock() {
		clockAtStart = worldClock();
		long base = clockAtStart == Long.MIN_VALUE ? 0 : Math.floorDiv(clockAtStart, DAY_TICKS) * DAY_TICKS + DAY_TICKS;
		matchTime = base + 1000;
		setClock(matchTime);
		night = computeNight();
	}

	/**
	 * Holds the world clock to the match's time. A running clock keeps pace by itself and is left alone; a paused or
	 * frozen one (daylight cycle off) gets nudged forward every half second, too small a step to see in the sky.
	 */
	private void syncClock() {
		long actual = worldClock();
		if (actual == Long.MIN_VALUE) {
			if (tick % 10 == 0) setClock(matchTime);
		} else if (Math.abs(actual - matchTime) >= 10) {
			setClock(matchTime);
		}
	}

	/**
	 * Moves the match to the given time of day: forward within the day, or back to the start of this same night
	 * when it's already night (the Eclipse renews the dark rather than skipping a whole day). Day still follows.
	 */
	public void setTimeOfDay(long tod) {
		long cur = timeOfDay();
		long dayStart = matchTime - cur;
		if (tod < cur && cur >= NIGHT_END) dayStart += DAY_TICKS; // already dawn: aim for tomorrow
		matchTime = dayStart + tod;
		setClock(matchTime);
		night = computeNight();
	}

	/** Natural mobs, dropped items and XP have no place on the battlefield. */
	private void purgeStrays() {
		List<Entity> remove = new ArrayList<>();
		for (Entity e : level.getAllEntities()) {
			if (e instanceof ServerPlayer) continue;
			if (!inArena(e.getX(), e.getZ(), 0)) continue;
			if (e instanceof Mob) {
				if (!unitsByEntity.containsKey(e.getId()) && !isRider(e) && !sites.isDecor(e) && !isWitherVisual(e)) remove.add(e);
			} else if (e.getType() == EntityTypes.ITEM || e.getType() == EntityTypes.EXPERIENCE_ORB) {
				remove.add(e);
			}
		}
		for (Entity e : remove) e.discard();
	}

	private boolean isWitherVisual(Entity e) {
		for (WitherRaid w : withers) if (w.boss() == e) return true;
		return false;
	}

	private void checkVictory() {
		for (Faction f : factions.values()) {
			boolean alive = false;
			for (Building b : f.buildings) {
				if (!b.destroyed && (b.type.isConstructionYard() || b.type.isProducer())) alive = true;
			}
			for (Unit u : f.units) {
				if (u.type.role == UnitType.Role.DEPLOYER) alive = true;
			}
			if (!alive) {
				f.defeated = true;
				beginEnding(opponent(f).side);
				return;
			}
		}
	}

	// =================================================================== units

	public static void stripAi(Mob mob) {
		try {
			((MobAccessor) mob).lvb$getGoalSelector().removeAllGoals(g -> true);
			((MobAccessor) mob).lvb$getTargetSelector().removeAllGoals(g -> true);
		} catch (Throwable t) {
			LightVsBlight.LOGGER.warn("Could not strip goals from {}", mob, t);
		}
		mob.getBrain().removeAllBehaviors();
	}

	/** Calls a public one-boolean method by name (mob classes whose package moved between versions). */
	static void call(Object target, String method, boolean arg) {
		try {
			target.getClass().getMethod(method, boolean.class).invoke(target, arg);
		} catch (ReflectiveOperationException | RuntimeException e) {
			LightVsBlight.LOGGER.warn("LVB: {}.{} not available: {}", target.getClass().getSimpleName(), method, e.toString());
		}
	}

	private static void setAttr(Mob mob, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr, double value) {
		AttributeInstance inst = mob.getAttribute(attr);
		if (inst != null) inst.setBaseValue(value);
	}

	public Unit spawnUnit(Faction f, UnitType type, Vec3 at) {
		Mob mob = type.entityType().create(level, EntitySpawnReason.COMMAND);
		if (mob == null) return null;
		if (!type.isFlyer()) at = walkableNear(at);
		int bx = (int) Math.floor(at.x), bz = (int) Math.floor(at.z);
		mob.snapTo(new Vec3(at.x, surfaceY(bx, bz) + (type.isFlyer() ? Unit.cruiseHeight(type) : 0), at.z));
		if (type.isFlyer()) mob.setNoAi(true);
		if (type == UnitType.AIRSHIP) {
			mob.setSilent(true); // no happy-ghast coos, goggles or harness sounds: the airship has its own (see Sounds)
			mob.setItemSlot(EquipmentSlot.BODY, new ItemStack(Items.HARNESS.white()));
		}
		mob.setPersistenceRequired();
		if (mob.isBaby()) mob.setBaby(false);
		if (type.profession != null && mob instanceof Villager villager) {
			villager.setVillagerData(villager.getVillagerData().withProfession(BuiltInRegistries.VILLAGER_PROFESSION.getOrThrow(type.profession)));
		}
		if (type.isUndead()) {
			mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(f.research.contains(Research.IRON_HELMS) ? Items.IRON_HELMET : Items.LEATHER_HELMET));
		}
		if (type == UnitType.SKELETON) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
		// villagers hold their trade in their folded arms, so the roles can be told apart from above
		if (type == UnitType.MILITIA) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		if (type == UnitType.CROSSBOWMAN) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
		if (type == UnitType.CLERIC) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_APPLE));
		if (type == UnitType.ENGINEER) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.MACE));
		if (type == UnitType.PILLAGER) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
		if (type == UnitType.VINDICATOR) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
		if (type == UnitType.PIGLIN || type == UnitType.ZOMBIFIED_PIGLIN) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_SWORD));
		if (type == UnitType.PIGLIN_CROSSBOW) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
		if (type == UnitType.PIGLIN_BRUTE) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_AXE));
		if (type == UnitType.WITHER_SKELETON) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_SWORD));
		if (type.zombifies()) call(mob, "setImmuneToZombification", true);
		if (type.isSlime()) ((MobAccessor) mob).lvb$setMoveControl(new net.minecraft.world.entity.ai.control.MoveControl(mob));
		if (type.side == Side.NETHER) {
			// water burns the Nether: its units path around lakes and rivers instead of wading in
			mob.setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER, -1.0f);
			mob.setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER_BORDER, 8.0f);
		} // our own timer decides (see Unit.tickEffects)
		setAttr(mob, Attributes.MAX_HEALTH, type.maxHp);
		setAttr(mob, Attributes.MOVEMENT_SPEED, type.speed);
		setAttr(mob, Attributes.FOLLOW_RANGE, 64);
		setAttr(mob, Attributes.KNOCKBACK_RESISTANCE, type == UnitType.IRON_GOLEM || type == UnitType.WARDEN || type == UnitType.GIANT || type == UnitType.SIEGE_GOLEM
				|| type == UnitType.RAVAGER ? 1.0 : 0.5);
		if (type.scale() != 1.0) setAttr(mob, Attributes.SCALE, type.scale());
		mob.setHealth(type.maxHp);
		stripAi(mob);
		mob.getNavigation().setCanFloat(true); // plan walks over water, not along the bottom (Unit.tick swims)
		level.addFreshEntity(mob);
		Unit u = new Unit(mob, type, f, this);
		f.units.add(u);
		unitsByEntity.put(mob.getId(), u);
		if (type.isMounted()) mountRiders(mob, type, f);
		equipForLevel(u);
		if (type.role == UnitType.Role.HARVESTER) u.orderHarvest();
		return u;
	}

	/** Nearest point on the walkable board (so nothing spawns on a tree trunk or a cliff ledge). */
	public Vec3 walkableNear(Vec3 at) {
		if (walk == null) return at;
		int x0c = (int) Math.floor(at.x), z0c = (int) Math.floor(at.z);
		if (walk.roomy(x0c, z0c) && !isTreeColumn(x0c, z0c) && headroom(x0c, z0c, 4)) return at;
		for (int r = 1; r <= 14; r++) {
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
					int x = x0c + dx, z = z0c + dz;
					if (walk.roomy(x, z) && !isTreeColumn(x, z) && headroom(x, z, 4)) return new Vec3(x + 0.5, at.y, z + 0.5);
				}
			}
		}
		return at;
	}

	/** Nothing to bump into for {@code blocks} blocks above the ground (tree canopies count: big units wedge under them). */
	public boolean headroom(int x, int z, int blocks) {
		int y = surfaceY(x, z);
		BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
		for (int i = 0; i < blocks; i++) {
			m.set(x, y + i, z);
			BlockState s = level.getBlockState(m);
			if (s.is(net.minecraft.tags.BlockTags.LEAVES) || !s.getCollisionShape(level, m).isEmpty()) return false;
		}
		return true;
	}

	private boolean isTreeColumn(int x, int z) {
		BlockState s = level.getBlockState(new BlockPos(x, surfaceY(x, z) - 1, z));
		return s.is(net.minecraft.tags.BlockTags.LOGS) || s.is(net.minecraft.tags.BlockTags.LEAVES);
	}

	/** Cosmetic riders (the lancer on its horse, the camel's two, the horseman), keyed by the mount's entity id. They're not units themselves. */
	private final Map<Integer, List<Mob>> riders = new HashMap<>();

	private boolean isRider(Entity e) {
		for (List<Mob> rs : riders.values()) if (rs.contains(e)) return true;
		return false;
	}

	private Mob riderVillager(net.minecraft.resources.ResourceKey<net.minecraft.world.entity.npc.villager.VillagerProfession> prof) {
		Mob rider = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		if (rider instanceof Villager villager) {
			villager.setVillagerData(villager.getVillagerData().withProfession(BuiltInRegistries.VILLAGER_PROFESSION.getOrThrow(prof)));
		}
		return rider;
	}

	private void mountRiders(Mob mount, UnitType type, Faction f) {
		List<Mob> list = new ArrayList<>();
		switch (type) {
			case LANCER -> list.add(riderVillager(net.minecraft.world.entity.npc.villager.VillagerProfession.WEAPONSMITH));
			case CAMEL_RIDER -> {
				list.add(riderVillager(net.minecraft.world.entity.npc.villager.VillagerProfession.WEAPONSMITH));
				list.add(riderVillager(net.minecraft.world.entity.npc.villager.VillagerProfession.FLETCHER));
			}
			case SKELETON_HORSEMAN -> {
				Mob sk = EntityTypes.SKELETON.create(level, EntitySpawnReason.COMMAND);
				if (sk != null) {
					sk.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
					// the helmet keeps the rider from burning in the sun
					sk.setItemSlot(EquipmentSlot.HEAD, new ItemStack(f.research.contains(Research.IRON_HELMS) ? Items.IRON_HELMET : Items.LEATHER_HELMET));
				}
				list.add(sk);
			}
			default -> {}
		}
		List<Mob> mounted = new ArrayList<>();
		for (Mob rider : list) {
			if (rider == null) continue;
			rider.snapTo(mount.position());
			rider.setPersistenceRequired();
			rider.setNoAi(true); // the mount does the walking
			stripAi(rider);
			level.addFreshEntity(rider);
			rider.startRiding(mount, true, false);
			mounted.add(rider);
		}
		if (!mounted.isEmpty()) riders.put(mount.getId(), mounted);
	}

	private void dropRider(Mob mount) {
		List<Mob> rs = riders.remove(mount.getId());
		if (rs != null) for (Mob rider : rs) if (!rider.isRemoved()) rider.discard();
	}

	/** Where a shot leaves from: the rider's eyes for mounted archers, else the mob's own. */
	public Vec3 shotOrigin(Mob mob) {
		List<Mob> rs = riders.get(mob.getId());
		if (rs != null && !rs.isEmpty()) return rs.get(rs.size() - 1).getEyePosition();
		return mob.getEyePosition();
	}

	// =================================================================== tech levels

	/** Gear that shows a unit's tech level, and the level's health. Called at spawn and on each level-up. */
	public void equipForLevel(Unit u) {
		Faction f = u.faction;
		if (f.side == Side.NEUTRAL) return;
		int lvl = f.level;
		float newMax = u.type.maxHp * f.hpMult() * researchHpMult(f, u.type);
		float oldMax = u.mob.getMaxHealth();
		if (Math.abs(newMax - oldMax) > 0.01f) {
			float health = u.mob.getHealth();
			setAttr(u.mob, Attributes.MAX_HEALTH, newMax);
			u.mob.setHealth(Math.min(newMax, health + Math.max(0, newMax - oldMax)));
		}
		if (u.type == UnitType.LANCER && lvl >= 1) {
			u.mob.setItemSlot(EquipmentSlot.BODY, new ItemStack(lvl >= 3 ? Items.DIAMOND_HORSE_ARMOR : lvl >= 2 ? Items.IRON_HORSE_ARMOR : Items.LEATHER_HORSE_ARMOR));
		}
		if (u.type == UnitType.WOLF && lvl >= 2) u.mob.setItemSlot(EquipmentSlot.BODY, new ItemStack(Items.WOLF_ARMOR));
		if (f.side == Side.NETHER && lvl >= 1 && (u.type == UnitType.PIGLIN || u.type == UnitType.PIGLIN_CROSSBOW || u.type == UnitType.PIGLIN_BRUTE)) {
			u.mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
			if (lvl >= 2) u.mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.GOLDEN_CHESTPLATE));
		}
		if (f.side == Side.BLIGHT && lvl >= 1) {
			List<Mob> dressed = new ArrayList<>();
			if (u.type == UnitType.ZOMBIE || u.type == UnitType.SKELETON || u.type == UnitType.GIANT) dressed.add(u.mob);
			if (u.type == UnitType.SKELETON_HORSEMAN && riders.get(u.mob.getId()) != null) dressed.addAll(riders.get(u.mob.getId()));
			for (Mob m : dressed) {
				m.setItemSlot(EquipmentSlot.CHEST, new ItemStack(lvl >= 2 ? Items.IRON_CHESTPLATE : Items.CHAINMAIL_CHESTPLATE));
				if (lvl >= 2) m.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.CHAINMAIL_LEGGINGS));
			}
		}
	}

	/** The main building starts climbing to the next level. */
	public void startLevelUp(Faction f) {
		String why = f.levelBlocker();
		if (why != null) {
			announce(f, why, "entity.villager.no");
			return;
		}
		if (!f.spend(Tech.cost(f.side, f.level + 1))) return;
		f.noteSpent("levels", Tech.cost(f.side, f.level + 1));
		f.levelling = true;
		f.levelProgress = 0;
		announce(f, "Upgrading to " + Tech.name(f.side, f.level + 1), "");
	}

	public void cancelLevelUp(Faction f) {
		if (!f.levelling) return;
		f.levelling = false;
		f.levelProgress = 0;
		f.shards += Tech.cost(f.side, f.level + 1);
		announce(f, "Upgrade cancelled", "");
	}

	private void tickLevel(Faction f) {
		if (!f.levelling) return;
		Building yard = f.constructionYard();
		if (yard == null || !yard.complete) return;
		f.levelProgress += (f.lowPower() ? 0.5f : 1f) * f.speedMult;
		if (tick % 10 == 0) Fx.burst(level, sideParticle(f.side), yard.top(), 3, yard.type.sizeX / 3.0, 0.02);
		if (f.levelProgress >= Tech.seconds(f.side, f.level + 1) * 20) levelUp(f);
	}

	/** Reach the next level now: toughen every unit, restyle the base, rebuild the walls in the new material. */
	public void levelUp(Faction f) {
		if (f.level >= Tech.max(f.side)) return;
		java.util.Map<Building, Float> wallShare = new HashMap<>();
		for (Building b : f.buildings) wallShare.put(b, b.hp / b.maxHp());
		f.level++;
		f.levelling = false;
		f.levelProgress = 0;
		f.levelReachedAt[f.level] = playTicks;
		if (f.side == Side.NETHER && f.level == Tech.BREACH_LEVEL) f.breachReadyAt = tick + Tech.BREACH_FIRST_SECONDS * 20;
		event(f.side + " reached level " + f.level + " (" + Tech.name(f.side, f.level) + ")");
		for (Unit u : f.units) if (u.alive() && u.type.role != UnitType.Role.DEPLOYER) equipForLevel(u);
		for (Building b : f.buildings) {
			b.template = Structures.template(b.type, f.side, f.level);
			b.restyleAt = 0;
			// walls come back whole in the new material: a free upgrade
			if (b.type.isWall()) b.hp = b.maxHp();
			else if (wallShare.containsKey(b)) b.hp = b.maxHp() * wallShare.get(b); // the rest get tougher, but not mended
		}
		Building yard = f.constructionYard();
		if (yard != null) {
			Fx.burst(level, ParticleTypes.TOTEM_OF_UNDYING, yard.top(), 60, 2.0, 0.3);
			Fx.sound(level, yard.center(), f.side == Side.HEARTH ? SoundEvents.PLAYER_LEVELUP : f.side == Side.NETHER ? SoundEvents.BLAZE_SHOOT
					: SoundEvents.SCULK_SHRIEKER_SHRIEK, 3f, 0.8f);
		}
		announce(f, (f.side == Side.HEARTH ? "The Hearth reaches " : f.side == Side.NETHER ? "The Gilded rise to the " : "The Blight digs down to ") + Tech.name(f.side, f.level) + ". " + Tech.bonusText(f.side, f.level),
				"ui.toast.challenge_complete");
		Faction foe = f.enemy();
		if (foe != null) announce(foe, "The enemy reached " + Tech.name(f.side, f.level), "");
		LightVsBlight.LOGGER.info("LVB TECH: {} reached level {} ({}) at {}s", f.side, f.level, Tech.name(f.side, f.level), playTicks / 20);
	}

	public int stormCalls;

	/** A research just finished: refresh what it changes on units already out. */
	private void onResearched(Faction f, Research r) {
		switch (r) {
			case MASONRY, BONE_CARAPACE, BLACKSTONE -> {
				for (Building b : f.buildings) if (!b.type.isWall() && !(b.type == BuildingType.PORTAL && f.research.contains(Research.PORTAL_ANCHORS))) b.hp *= 1.3f;
			}
			case IRON_ARMOUR, BARDING, HOGLIN_HIDES, TEMPERED_PLATES, ROTTEN_HIDE, GRAVE_LORDS -> {
				for (Unit u : f.units) if (u.alive() && u.type.role != UnitType.Role.DEPLOYER) equipForLevel(u);
			}
			default -> {}
		}
	}

	/** Research health bonuses for one unit type (on top of the tech level's). */
	public float researchHpMult(Faction f, UnitType t) {
		float m = 1f;
		if (f.research.contains(Research.IRON_ARMOUR) && t.isVillager()) m *= 1.25f;
		if (f.research.contains(Research.BARDING) && (t == UnitType.LANCER || t == UnitType.CAMEL_RIDER)) m *= 1.3f;
		if (f.research.contains(Research.HOGLIN_HIDES) && (t == UnitType.HOGLIN || t == UnitType.MAGMA_CUBE || t == UnitType.STRIDER)) m *= 1.25f;
		if (f.research.contains(Research.TEMPERED_PLATES) && t.isGolem() && t != UnitType.COPPER_GOLEM) m *= 1.2f;
		if (f.research.contains(Research.ROTTEN_HIDE) && t.isUndead()) m *= 1.25f;
		if (f.research.contains(Research.GRAVE_LORDS) && t == UnitType.GIANT) m *= 1.2f;
		return m;
	}

	/** Extra weapon reach from research. */
	public double rangeBonus(Unit u) {
		Faction f = u.faction;
		if (f.research.contains(Research.PIERCING_BOLTS) && (u.type == UnitType.CROSSBOWMAN || u.type == UnitType.CAMEL_RIDER)) return 3;
		if (f.research.contains(Research.BONE_BOWS) && (u.type == UnitType.SKELETON || u.type == UnitType.SKELETON_HORSEMAN)) return 3;
		return 0;
	}

	/** A building's light (creep-stopping) radius, research included. */
	public double lightRadius(Building b) {
		double r = b.type.lightRadius;
		if (b.type == BuildingType.LANTERN_TOWER && b.faction.research.contains(Research.BRIGHT_LANTERNS)) r += 4;
		if (b.type == BuildingType.BRAZIER && b.faction.research.contains(Research.BLAZE_RODS)) r += 4;
		return r;
	}

	/** Each side's signature particle (building rise, level-up, restyle). */
	public static net.minecraft.core.particles.ParticleOptions sideParticle(Side side) {
		return side == Side.HEARTH ? ParticleTypes.WAX_ON : side == Side.NETHER ? ParticleTypes.FLAME : ParticleTypes.SCULK_SOUL;
	}

	// =================================================================== the Nether (v0.16)

	public int zombified;

	/** A piglin or hoglin stayed too long off netherrack: it turns zombified and fights for nobody. */
	/** Lab option, off: a piglin turned on creep joins the Blight (one or two a game, no effect on who wins). */
	private static final boolean JOIN_BLIGHT = Tune.f("zombify.join", 0f) > 0;
	public int joinedBlight;

	public void zombify(Unit u) {
		if (!u.alive()) return;
		UnitType to = u.type == UnitType.HOGLIN ? UnitType.ZOGLIN : UnitType.ZOMBIFIED_PIGLIN;
		Vec3 p = u.pos();
		float share = u.mob.getHealth() / Math.max(1f, u.mob.getMaxHealth());
		Faction owner = u.faction;
		owner.zombified++;
		owner.diedWhere.merge(u.inWave ? "zombified-attacking" : "zombified-home", 1, Integer::sum);
		u.mob.discard();
		// on the Blight's creep the turned one rises for the Blight, as a fallen villager does
		Faction blight = faction(Side.BLIGHT);
		boolean joins = JOIN_BLIGHT && blight != null && territory.isCreep((int) Math.floor(p.x), (int) Math.floor(p.z));
		Unit z = spawnUnit(joins ? blight : neutral, to, p);
		if (z != null && joins) {
			joinedBlight++;
			Fx.burst(level, ParticleTypes.SCULK_SOUL, p.add(0, 0.5, 0), 12, 0.5, 0.05);
			announce(blight, "A " + u.type.displayName + " turned on your creep and joins the Blight", "");
			event("BLIGHT gained a turned " + u.type);
		}
		if (z != null) {
			z.mob.setHealth(Math.max(1f, z.mob.getMaxHealth() * share));
			z.anchor = p;
		}
		zombified++;
		Fx.burst(level, ParticleTypes.SMOKE, p.add(0, 1, 0), 15, 0.4, 0.03);
		Fx.sound(level, p, SoundEvents.PIGLIN_CONVERTED_TO_ZOMBIFIED, 1.5f, 1f);
		announce(owner, "A " + u.type.displayName + " turned zombified away from the netherrack", "");
	}

	/** Blight Sculk Catalyst: an enemy dying on creep feeds the Blight. */
	private void sculkCatalyst(Unit u) {
		Faction blight = faction(Side.BLIGHT);
		if (blight == null || !blight.research.contains(Research.SCULK_CATALYST)) return;
		Vec3 p = u.pos();
		if (!territory.isCreep((int) Math.floor(p.x), (int) Math.floor(p.z))) return;
		blight.earn(10, "catalyst");
		Fx.burst(level, ParticleTypes.SCULK_SOUL, p.add(0, 0.5, 0), 12, 0.5, 0.05);
		Fx.sound(level, p, SoundEvents.SCULK_CATALYST_BLOOM, 1.5f, 1f);
	}

	private void splitMagma(Unit u) {
		Vec3 p = u.pos();
		for (int i = 0; i < 2; i++) {
			Unit s = spawnUnit(u.faction, UnitType.MAGMA_SPLIT, p.add(i == 0 ? -0.8 : 0.8, 0, 0));
			if (s != null) {
				s.anchor = p;
				if (u.lastAttacker != null && u.lastAttacker.alive()) s.orderAttack(u.lastAttacker);
			}
		}
	}

	/** The Nether's portal network: the faction's completed portals (and Great Portal). */
	private List<Building> portals(Faction f) {
		List<Building> out = new ArrayList<>();
		for (Building b : f.buildings) {
			if (!b.destroyed && b.complete && (b.type == BuildingType.PORTAL || b.type == BuildingType.GREAT_PORTAL)) out.add(b);
		}
		return out;
	}

	/** Relight a fallen portal's frame: 125 Starshard and 15 s (free and 5 s with Portal Anchors). */
	public void relight(Faction f, Building frame) {
		if (frame == null || frame.faction != f || frame.type != BuildingType.PORTAL_FRAME || frame.relightAt >= 0) return;
		boolean anchors = f.research.contains(Research.PORTAL_ANCHORS);
		if (!anchors && !f.spend(125)) return;
		frame.relightAt = tick + 20 * (anchors ? 5 : 15);
		announce(f, "Relighting the portal", "block.portal.trigger");
	}

	private void tickFrames() {
		for (Building b : new ArrayList<>(buildings)) {
			if (b.type != BuildingType.PORTAL_FRAME || b.destroyed || b.relightAt < 0) continue;
			if (tick % 10 == 0) Fx.burst(level, ParticleTypes.PORTAL, b.center().add(0, 2, 0), 10, 0.8, 0.3);
			if (tick < b.relightAt) continue;
			int cx = b.minX() + b.type.sizeX / 2, cz = b.minZ() + b.type.sizeZ / 2;
			removeQuietly(b);
			place(b.faction, BuildingType.PORTAL, cx, cz);
			relights++;
		}
	}

	public int relights;
	/** Units that hopped off a snag (diagnostics). */
	public int nudges;

	/** Standing in (or right by) one of the faction's own buildings. */
	public boolean inOwnFootprint(Faction f, Vec3 p) {
		int x = (int) Math.floor(p.x), z = (int) Math.floor(p.z);
		for (Building b : f.buildings) if (!b.destroyed && b.containsColumn(x, z, 2)) return true;
		return false;
	}

	public int portalJumps;

	/**
	 * Nether units walking far go through the portal network when it saves at least a quarter of the walk: returns
	 * the portal to walk to first, or null to walk on as usual (it also does the jump when the unit is at the portal).
	 */
	public Vec3 portalHop(Unit u, Vec3 goal) {
		if (u.faction.side != Side.NETHER || u.type.isFlyer() || tick < u.portalCooldownUntil) return null;
		Vec3 p = u.pos();
		double direct = Math.hypot(goal.x - p.x, goal.z - p.z);
		if (direct < 40) return null;
		List<Building> ps = portals(u.faction);
		if (ps.size() < 2) return null;
		Building in = null, out = null;
		double best = direct * 0.75;
		for (Building a : ps) {
			Vec3 da = a.door();
			double toA = Math.hypot(da.x - p.x, da.z - p.z);
			if (toA >= best) continue;
			for (Building b : ps) {
				if (b == a) continue;
				Vec3 db = b.door();
				double cost = toA + Math.hypot(goal.x - db.x, goal.z - db.z) + 6;
				if (cost < best) {
					best = cost;
					in = a;
					out = b;
				}
			}
		}
		if (in == null) return null;
		Vec3 door = in.door();
		if (Math.hypot(door.x - p.x, door.z - p.z) > 2.5) return door;
		Building breach = out.breachUntil >= 0 ? out : in.breachUntil >= 0 ? in : null;
		if (breach != null && Tech.BREACH_FLOW > 0) {
			if (tick < breach.nextStepAt) return door; // wait your turn
			breach.nextStepAt = tick + Tech.BREACH_FLOW;
		}
		Vec3 exit = out.door().add((random.nextDouble() - 0.5) * 2, 0, 0.5 + random.nextDouble());
		Fx.burst(level, ParticleTypes.PORTAL, p.add(0, 1, 0), 30, 0.5, 0.5);
		u.mob.teleportTo(exit.x, surfaceY((int) Math.floor(exit.x), (int) Math.floor(exit.z)), exit.z);
		Fx.burst(level, ParticleTypes.PORTAL, exit.add(0, 1, 0), 30, 0.5, 0.5);
		Fx.sound(level, exit, SoundEvents.PORTAL_TRAVEL, 0.4f, 1.4f);
		u.portalCooldownUntil = tick + 100;
		u.afterTeleport();
		portalJumps++;
		return null;
	}

	/** Hearth, Redstone: rain over a circle for 30 s. Nether units under it are hurt; netherrack and fires are held back. */
	public String rainstorm(Faction f, Vec3 at) {
		if (f.side != Side.HEARTH || f.level < Tech.RAIN_LEVEL) return "The Rainstorm needs the Redstone level";
		if (tick < f.rainReadyAt) return "The Rainstorm is gathering: " + (f.rainReadyAt - tick) / 20 + " s";
		territory.rainZones.add(new Territory.RainZone(at.x, at.z, Tech.RAIN_RADIUS, tick + Tech.RAIN_SECONDS * 20));
		f.rainReadyAt = tick + Tech.RAIN_COOLDOWN_SECONDS * 20;
		rainstorms++;
		event(f.side + " called the Rainstorm near " + whatIsAt(f.enemy(), at));
		Fx.sound(level, at, SoundEvents.LIGHTNING_BOLT_THUNDER, 6f, 1.3f);
		announce(f, "Rainstorm called: 30 seconds of rain", "");
		Faction foe = f.enemy();
		if (foe != null) {
			foe.powersAgainst++;
			announce(foe, foe.side == Side.NETHER ? "Rain! It burns us: get out from under it"
					: "Rain! It washes the creep away and weakens us like light", "");
		}
		return null;
	}

	public int rainstorms;

	/** Rain falls (particles) in every live Rainstorm. */
	private void tickRain() {
		for (Territory.RainZone r : territory.rainZones) {
			for (int i = 0; i < 24; i++) {
				double a = random.nextDouble() * Math.PI * 2, d = Math.sqrt(random.nextDouble()) * r.radius();
				double x = r.x() + Math.cos(a) * d, z = r.z() + Math.sin(a) * d;
				int y = surfaceY((int) Math.floor(x), (int) Math.floor(z));
				level.sendParticles(ParticleTypes.FALLING_WATER, true, true, x, y + 6 + random.nextDouble() * 4, z, 1, 0, 0, 0, 0);
				if (i % 4 == 0) level.sendParticles(ParticleTypes.SPLASH, true, true, x, y + 0.1, z, 2, 0.2, 0, 0.2, 0);
			}
			if (random.nextInt(4) == 0) {
				level.sendParticles(ParticleTypes.CLOUD, true, true, r.x(), surfaceY((int) r.x(), (int) r.z()) + 11, r.z(), 6, r.radius() / 2, 0.3, r.radius() / 2, 0);
			}
		}
	}

	// ------------------------------------------------------------ Portal Breach (Nether power)

	private record Breach(Faction owner, int x, int z, int openTick) {}

	private final List<Breach> breaches = new ArrayList<>();
	public int breachesOpened;

	/**
	 * Nether, Fortress and up: tear a portal open anywhere the Nether can see. After a 4-second warning a portal stands
	 * there for 45 seconds: it joins the portal network (the army steps through) and spreads netherrack around itself
	 * (piglins there stop turning). Then it closes, leaving no frame. The enemy can smash it before that.
	 */
	public String portalBreach(Faction f, Vec3 at) {
		return portalBreach(f, at, false);
	}

	/** As above; the AI (which ignores the fog everywhere) may aim where it can't see. */
	public String portalBreach(Faction f, Vec3 at, boolean ignoreFog) {
		if (f.side != Side.NETHER || f.level < Tech.BREACH_LEVEL) return "Portal Breach needs the Fortress level";
		if (tick < f.breachReadyAt) return "Portal Breach is gathering: " + (f.breachReadyAt - tick) / 20 + " s";
		if (!ignoreFog && settings.fog() && !vision.canSee(f.side, at.x, at.z)) return "You can only tear a portal open where you can see";
		int[] spot = breachSpot(f, (int) Math.floor(at.x), (int) Math.floor(at.z));
		if (spot == null) return !clearOfEnemy(f, at.x, at.z) ? "Too close to an enemy building: a breach opens at least " + Tech.BREACH_CLEAR + " blocks away"
				: "No room for a portal there";
		breaches.add(new Breach(f, spot[0], spot[1], tick + Tech.BREACH_OPEN_TICKS));
		event(f.side + " opened a Portal Breach near " + whatIsAt(f.enemy(), new Vec3(spot[0], 0, spot[1])));
		f.breachReadyAt = tick + Tech.BREACH_COOLDOWN_SECONDS * 20;
		Vec3 p = new Vec3(spot[0] + 0.5, surfaceY(spot[0], spot[1]), spot[1] + 0.5);
		Fx.sound(level, p, SoundEvents.PORTAL_TRIGGER, 6f, 0.7f);
		announce(f, "Portal Breach: the portal opens in " + Tech.BREACH_OPEN_TICKS / 20 + " seconds", "");
		Faction foe = f.enemy();
		if (foe != null) {
			foe.powersAgainst++;
			announce(foe, "A Gilded portal is tearing open! It opens in " + Tech.BREACH_OPEN_TICKS / 20 + " seconds: smash it to cut the army off", "block.portal.trigger");
			focusHint(foe, p);
		}
		return null;
	}

	/** A spot for a breach portal at or near the point: open, fairly flat, dry ground with room around it. */
	private int[] breachSpot(Faction owner, int cx, int cz) {
		for (int r = 0; r <= 8; r += 2) {
			for (int a = 0; a < (r == 0 ? 1 : 8); a++) {
				int x = cx + (int) Math.round(Math.cos(a * Math.PI / 4) * r), z = cz + (int) Math.round(Math.sin(a * Math.PI / 4) * r);
				if (breachOk(x, z) && (owner == null || clearOfEnemy(owner, x + 0.5, z + 0.5))) return new int[]{x, z};
			}
		}
		return null;
	}

	/** Far enough from every enemy building (walls aside) for a breach. */
	public boolean clearOfEnemy(Faction f, double x, double z) {
		if (f.enemy() == null) return true;
		Vec3 p = new Vec3(x, 0, z);
		for (Building b : f.enemy().buildings) if (!b.destroyed && !b.type.isWall() && b.distanceTo(p) < Tech.BREACH_CLEAR) return false;
		return true;
	}

	/** Ground a breach has made netherrack of, and until when it counts as such: no building on it, and (lab) no home bonus. */
	private record BreachGround(double x, double z, int until) {}

	private final List<BreachGround> breachGrounds = new ArrayList<>();

	public boolean onBreachGround(double x, double z) {
		for (BreachGround g : breachGrounds) if (tick < g.until() && Math.hypot(g.x() - x, g.z() - z) <= 15) return true;
		return false;
	}

	private boolean breachOk(int cx, int cz) {
		BuildingType type = BuildingType.PORTAL;
		int minX = cx - type.sizeX / 2, minZ = cz - type.sizeZ / 2, maxX = minX + type.sizeX - 1, maxZ = minZ + type.sizeZ - 1;
		if (!inArena(minX - MARGIN, minZ - MARGIN) || !inArena(maxX + MARGIN, maxZ + MARGIN)) return false;
		for (Building b : buildings) {
			if (!b.destroyed && maxX + 1 >= b.minX() && minX - 1 <= b.maxX() && maxZ + 1 >= b.minZ() && minZ - 1 <= b.maxZ()) return false;
		}
		for (StarshardField field : fields) {
			for (BlockPos c : field.crystals) if (c.getX() >= minX - 1 && c.getX() <= maxX + 1 && c.getZ() >= minZ - 1 && c.getZ() <= maxZ + 1) return false;
			if (Math.abs(field.core.getX() - cx) <= 3 && Math.abs(field.core.getZ() - cz) <= 3) return false;
		}
		if (sites.overlaps(minX, minZ, maxX, maxZ)) return false;
		int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				int y = groundBlockY(x, z);
				lo = Math.min(lo, y);
				hi = Math.max(hi, y);
				if (!level.getBlockState(new BlockPos(x, y, z)).getFluidState().isEmpty()) return false;
			}
		}
		return hi - lo <= 3;
	}

	private void tickBreaches() {
		for (Iterator<Breach> it = breaches.iterator(); it.hasNext(); ) {
			Breach br = it.next();
			Vec3 p = new Vec3(br.x() + 0.5, surfaceY(br.x(), br.z()), br.z() + 0.5);
			if (tick < br.openTick()) {
				if (tick % 4 == 0) {
					Fx.column(level, ParticleTypes.PORTAL, p.x, p.y, p.z, 6, 1);
					Fx.burst(level, ParticleTypes.FLAME, p.add(0, 0.5, 0), 6, 1.5, 0.02);
				}
				continue;
			}
			it.remove();
			if (!breachOk(br.x(), br.z())) {
				int[] spot = breachSpot(null, br.x(), br.z());
				if (spot == null) {
					announce(br.owner(), "The breach collapsed: something stood in the way", "");
					continue;
				}
				br = new Breach(br.owner(), spot[0], spot[1], br.openTick());
				p = new Vec3(br.x() + 0.5, surfaceY(br.x(), br.z()), br.z() + 0.5);
			}
			Building b = place(br.owner(), BuildingType.PORTAL, br.x(), br.z());
			while (!b.complete) b.tickRise(level);
			b.breachUntil = tick + Tech.BREACH_SECONDS * 20;
			breachesOpened++;
			breachGrounds.removeIf(g -> tick >= g.until());
			breachGrounds.add(new BreachGround(br.x() + 0.5, br.z() + 0.5, b.breachUntil + 20 * 60));
			Fx.burst(level, ParticleTypes.EXPLOSION, p.add(0, 1, 0), 3, 1.0, 0);
			Fx.burst(level, ParticleTypes.LAVA, p.add(0, 1, 0), 20, 2.0, 0.1);
			Fx.sound(level, p, SoundEvents.PORTAL_TRAVEL, 3f, 0.8f);
			announce(br.owner(), "The breach is open for " + Tech.BREACH_SECONDS + " seconds", "");
		}
		for (Building b : new ArrayList<>(buildings)) {
			if (b.breachUntil < 0 || b.destroyed) continue;
			if (tick % 10 == 0) Fx.burst(level, ParticleTypes.PORTAL, b.center().add(0, 2, 0), 8, 0.8, 0.3);
			if (tick >= b.breachUntil) closeBreach(b);
		}
	}

	/** A breach portal's time is up: it collapses with no frame left behind (its netherrack recedes on its own). */
	private void closeBreach(Building b) {
		b.destroyed = true;
		b.demolish(level);
		b.faction.buildings.remove(b);
		buildings.remove(b);
		if (walk != null) walk.removeBuilding(b);
		Fx.burst(level, ParticleTypes.LARGE_SMOKE, b.center().add(0, 2, 0), 40, 1.5, 0.05);
		Fx.sound(level, b.center(), SoundEvents.FIRE_EXTINGUISH, 2f, 0.6f);
		announce(b.faction, "The breach has closed", "");
	}

	/** Creepers charged by Storm Call (alive). */
	public int chargedCreepers(Faction f) {
		int n = 0;
		for (Unit u : f.units) if (u.alive() && u.charged) n++;
		return n;
	}

	/** Blight, Caves and up: lightning charges up to 3 of your creepers near a point. Long cooldown, at most 3 charged alive. */
	public String stormCall(Faction f, Vec3 at) {
		if (f.side != Side.BLIGHT || f.level < Tech.STORM_LEVEL) return "Storm Call needs the Caves level";
		if (tick < f.stormReadyAt) return "Storm Call is gathering: " + (f.stormReadyAt - tick) / 20 + " s";
		int room = Tech.STORM_MAX - chargedCreepers(f);
		if (room <= 0) return "Already " + Tech.STORM_MAX + " charged creepers on the field";
		List<Unit> near = new ArrayList<>();
		for (Unit u : f.units) {
			if (u.alive() && u.type == UnitType.CREEPER && !u.charged && Math.hypot(u.pos().x - at.x, u.pos().z - at.z) <= Tech.STORM_RADIUS) near.add(u);
		}
		if (near.isEmpty()) return "No creepers there to charge";
		near.sort(java.util.Comparator.comparingDouble(u -> Math.hypot(u.pos().x - at.x, u.pos().z - at.z)));
		int n = 0;
		for (Unit u : near) {
			if (n >= room) break;
			chargeCreeper(u);
			n++;
		}
		f.stormReadyAt = tick + Tech.STORM_COOLDOWN_SECONDS * 20;
		stormCalls++;
		event(f.side + " used Storm Call (" + n + " creepers)");
		announce(f, "Storm Call: " + n + (n == 1 ? " creeper" : " creepers") + " charged", "");
		Faction foe = f.enemy();
		if (foe != null && vision.canSee(foe.side, at.x, at.z)) {
			foe.powersAgainst++;
			announce(foe, "Lightning! Charged creepers spotted", "");
		}
		return null;
	}

	private void chargeCreeper(Unit u) {
		u.charged = true;
		try {
			java.lang.reflect.Field fld = null;
			for (Class<?> c = u.mob.getClass(); c != null && fld == null; c = c.getSuperclass()) {
				try {
					fld = c.getDeclaredField("DATA_IS_POWERED");
				} catch (NoSuchFieldException ignored) {
				}
			}
			if (fld != null) {
				fld.setAccessible(true);
				@SuppressWarnings("unchecked")
				net.minecraft.network.syncher.EntityDataAccessor<Boolean> acc = (net.minecraft.network.syncher.EntityDataAccessor<Boolean>) fld.get(null);
				u.mob.getEntityData().set(acc, true);
			} else {
				LightVsBlight.LOGGER.warn("LVB: creeper has no DATA_IS_POWERED field; charged without the aura");
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			LightVsBlight.LOGGER.warn("LVB: couldn't show the creeper's charge: {}", e.toString());
		}
		Vec3 p = u.pos();
		Entity bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
		if (bolt != null) {
			try {
				bolt.getClass().getMethod("setVisualOnly", boolean.class).invoke(bolt, true);
				bolt.snapTo(p);
				level.addFreshEntity(bolt);
			} catch (ReflectiveOperationException e) {
				// no harmless bolt available: skip the bolt, keep the sound and sparks
			}
		}
		Fx.burst(level, ParticleTypes.ELECTRIC_SPARK, p.add(0, 1, 0), 30, 0.6, 0.2);
		Fx.sound(level, p, SoundEvents.LIGHTNING_BOLT_THUNDER, 3f, 1.0f);
	}

	/** Is a creeper's charge aura showing (self-test). */
	public boolean auraShowing(Unit u) {
		try {
			for (Class<?> c = u.mob.getClass(); c != null; c = c.getSuperclass()) {
				try {
					java.lang.reflect.Field fld = c.getDeclaredField("DATA_IS_POWERED");
					fld.setAccessible(true);
					@SuppressWarnings("unchecked")
					net.minecraft.network.syncher.EntityDataAccessor<Boolean> acc = (net.minecraft.network.syncher.EntityDataAccessor<Boolean>) fld.get(null);
					return u.mob.getEntityData().get(acc);
				} catch (NoSuchFieldException ignored) {
				}
			}
		} catch (ReflectiveOperationException | RuntimeException ignored) {
		}
		return false;
	}

	public Unit unitOf(Entity e) {
		return e == null ? null : unitsByEntity.get(e.getId());
	}

	public Unit unitById(int entityId) {
		Unit u = unitsByEntity.get(entityId);
		return u != null && u.alive() ? u : null;
	}

	/** Villagers turned into zombies this match (verdict), and when the Hearth was last told. */
	public int turnedVillagers;

	/** How often a villager killed by a zombie joins the Blight, on Normal and Hard worlds alike (vanilla: half and always). */
	private static final float TURN_CHANCE = Tune.f("turn.chance", 0.5f);
	/** Treatments by Clerics/Witches and golem repairs by Engineers (verdict). */
	public int heals, golemRepairs;
	private long lastTurnedNotice = -100000;

	/** A villager killed by a zombie rises as a zombie on the Blight's side; drowned zombies stay theirs. */
	public void onConversion(Mob previous, Mob converted) {
		Unit old = unitsByEntity.remove(previous.getId());
		if (old == null) return;
		old.faction.units.remove(old);
		if (old.faction.side == Side.HEARTH) {
			converted.discard();
			Faction blight = faction(Side.BLIGHT);
			float vanilla = level.getDifficulty() == net.minecraft.world.Difficulty.HARD ? 1f : 0.5f;
			if (random.nextFloat() * vanilla >= TURN_CHANCE) return; // stays dead
			if (blight == null) return; // no Blight here (a zombified piglin's victim): the villager just dies
			Vec3 at = converted.position();
			Unit z = spawnUnit(blight, UnitType.ZOMBIE, at);
			if (z != null) {
				turnedVillagers++;
				// make it plain where the new zombie came from: a loud turn, smoke and souls where the villager fell
				Fx.sound(level, at, SoundEvents.ZOMBIE_VILLAGER_CONVERTED, 2.5f, 0.9f);
				Fx.burst(level, ParticleTypes.LARGE_SMOKE, at.add(0, 1, 0), 16, 0.4, 0.02);
				Fx.burst(level, ParticleTypes.SCULK_SOUL, at.add(0, 1.2, 0), 8, 0.3, 0.03);
				announce(blight, "A villager has joined the dead", "entity.zombie_villager.converted");
				if (tick - lastTurnedNotice > 20 * 12) {
					lastTurnedNotice = tick;
					announce(old.faction, "A zombie killed one of our " + old.type.displayName + " and it rose as a zombie (Backspace to look)", "entity.zombie_villager.converted");
					focusHint(old.faction, at);
				}
			}
		} else {
			converted.setPersistenceRequired();
			stripAi(converted);
			Unit u = new Unit(converted, old.type, old.faction, this);
			old.faction.units.add(u);
			unitsByEntity.put(converted.getId(), u);
			equipForLevel(u); // a drowned zombie keeps its level's health
		}
	}

	public Unit nearestEnemyUnit(Unit from, double radius) {
		return nearestEnemyUnit(from, radius, java.util.Set.of());
	}

	public Unit nearestEnemyUnit(Unit from, double radius, java.util.Set<Unit> ignore) {
		Unit best = null;
		double bestD = radius * radius;
		for (Unit u : foesOf(from)) {
			if (!u.alive() || ignore.contains(u) || !from.canHit(u)) continue;
			double d = from.engageDistance(u);
			d *= d;
			if (d <= bestD) {
				bestD = d;
				best = u;
			}
		}
		return best;
	}

	/** The enemy currently hurting an ally of ours within radius, if any. */
	public Unit attackerOfNearbyAlly(Unit from, double radius, java.util.Set<Unit> ignore) {
		Unit best = null;
		double bestD = Double.MAX_VALUE;
		for (Unit ally : from.faction.units) {
			if (ally == from || !ally.alive() || tick - ally.lastHurtTick > 60) continue;
			Unit a = ally.lastAttacker;
			if (a == null || !a.alive() || a.faction == from.faction || ignore.contains(a) || !from.canHit(a)) continue;
			if (ally.pos().distanceTo(from.pos()) > radius) continue;
			double d = a.pos().distanceTo(from.pos());
			if (d < bestD) {
				bestD = d;
				best = a;
			}
		}
		return best;
	}

	/** An enemy near one of our buildings that took damage in the last few seconds. */
	public Unit raiderNearOwnBuilding(Unit from, double radius, java.util.Set<Unit> ignore) {
		for (Building b : from.faction.buildings) {
			if (b.destroyed || tick - b.lastHurtTick > 80 || b.distanceTo(from.pos()) > radius) continue;
			Unit best = null;
			double bestD = 12;
			for (Unit e : from.faction.enemy().units) {
				if (!e.alive() || ignore.contains(e) || !from.canHit(e)) continue;
				double d = b.distanceTo(e.pos());
				if (d < bestD) {
					bestD = d;
					best = e;
				}
			}
			if (best != null) return best;
		}
		return null;
	}

	public Building nearestEnemyBuilding(Faction f, Vec3 p, double radius) {
		return nearestEnemyBuilding(f, p, radius, null);
	}

	/**
	 * The nearest enemy building worth attacking. Walls and gates aren't targets: units go round them, or break one
	 * opening when there's no other way (they used to take the nearest wall block, then the next, until none was left).
	 */
	public Building nearestEnemyBuilding(Faction f, Vec3 p, double radius, Building except) {
		if (f.enemy() == null) return null; // neutrals leave buildings alone
		Building best = null;
		double bestD = radius;
		for (Building b : f.enemy().buildings) {
			if (b.destroyed || b == except || (b.type.isWall() && !WALL_FIXATION)) continue;
			double d = b.distanceTo(p);
			if (d <= bestD) {
				bestD = d;
				best = b;
			}
		}
		return best;
	}

	/** Lab knob: 1 = units attack every wall block they see, as before v0.25. */
	public static final boolean WALL_FIXATION = Tune.f("walls.all", 0f) > 0;

	/** The nearest enemy wall or gate block within reach, or null. */
	public Building nearestEnemyWall(Faction f, Vec3 p, double radius) {
		if (f.enemy() == null) return null;
		Building best = null;
		double bestD = radius;
		for (Building b : f.enemy().buildings) {
			if (b.destroyed || !b.type.isWall()) continue;
			double d = b.distanceTo(p);
			if (d <= bestD) {
				bestD = d;
				best = b;
			}
		}
		return best;
	}

	/**
	 * The enemy wall block to break to make a gap near p wider: one right beside the gap. Big units used to take whatever
	 * block stood nearest to each of them, and a ring of walls ended up with three holes that none of them fitted through.
	 */
	public Building wallBesideGap(Faction f, Vec3 p, double radius) {
		if (f.enemy() == null || walk == null) return null;
		double[] gap = null;
		double bestD = radius;
		for (double[] g : walk.gaps) {
			double d = Math.hypot(g[0] - p.x, g[1] - p.z);
			if (d < bestD - 0.01) {
				bestD = d;
				gap = g;
			}
		}
		if (gap == null) return null;
		Building best = null;
		for (Building b : f.enemy().buildings) {
			if (b.destroyed || !b.type.isWall()) continue;
			double d = b.distanceTo(new Vec3(gap[0], 0, gap[1]));
			if (d <= 0.6 && (best == null || b.hp < best.hp)) best = b;
		}
		return best;
	}

	/** The most battered wall block close to this one (or itself), so a squad opens one gap instead of scratching at five. */
	public Building weakestWallNear(Faction f, Building wall, double radius) {
		if (!wall.type.isWall() || f.enemy() == null) return wall;
		Building best = wall;
		for (Building b : f.enemy().buildings) {
			if (!b.destroyed && b.type.isWall() && b.hp < best.hp && b.distanceTo(wall.center()) <= radius) best = b;
		}
		return best;
	}

	/** The building standing on a column, or null. */
	public Building buildingAt(int x, int z) {
		for (Building b : buildings) if (!b.destroyed && b.containsColumn(x, z, 0)) return b;
		return null;
	}

	public Building nearestDamagedBuilding(Faction f, Vec3 p, double radius) {
		Building best = null;
		double bestD = radius;
		for (Building b : f.buildings) {
			if (b.destroyed || !b.complete || b.hp >= b.maxHp()) continue;
			double d = b.distanceTo(p);
			if (d <= bestD) {
				bestD = d;
				best = b;
			}
		}
		return best;
	}

	public Building nearestDepot(Faction f, Vec3 p) {
		Building best = null;
		double bestD = Double.MAX_VALUE;
		for (Building b : f.buildings) {
			if (!b.type.isDepot() || b.destroyed || !b.complete) continue;
			double d = b.distanceTo(p);
			if (d < bestD) {
				bestD = d;
				best = b;
			}
		}
		return best;
	}

	/** Is an enemy who fights within r of p? */
	public boolean fighterNear(Faction f, Vec3 p, double r) {
		if (f.enemy() == null) return false;
		for (Unit e : f.enemy().units) {
			if (e.alive() && e.type.damage > 0 && e.type.role != UnitType.Role.HARVESTER && e.pos().distanceToSqr(p) <= r * r) return true;
		}
		return false;
	}

	/** The nearest Depot no enemy is standing at, or the main building: where harvesters under attack run to. */
	public Building safeDepot(Faction f, Vec3 p) {
		Building best = null;
		double bestD = Double.MAX_VALUE;
		for (Building b : f.buildings) {
			if (b.destroyed || !b.complete || !b.type.isDepot()) continue;
			double d = b.distanceTo(p);
			if (d < bestD && !fighterNear(f, b.center(), 18)) {
				bestD = d;
				best = b;
			}
		}
		return best != null ? best : f.constructionYard() != null ? f.constructionYard() : nearestDepot(f, p);
	}

	/** Enemies at a field, looked up once a second for each side (see Faction.wary). */
	private final java.util.Map<StarshardField, int[]> raids = new java.util.HashMap<>();

	public boolean fieldRaided(Faction f, StarshardField field) {
		int[] r = raids.computeIfAbsent(field, k -> new int[]{-100, 0, -100, 0, -100, 0, -100, 0});
		int i = f.side.ordinal() * 2;
		if (i >= r.length) return false;
		if (tick - r[i] >= 20) {
			r[i] = tick;
			r[i + 1] = fighterNear(f, Vec3.atCenterOf(field.core), 18) ? 1 : 0;
		}
		return r[i + 1] > 0;
	}

	public Unit mostHurtAlly(Unit healer, double range, boolean livingOnly) {
		Unit best = null;
		float worst = 0.999f;
		for (Unit u : healer.faction.units) {
			if (!u.alive() || (livingOnly && u.type.isGolem())) continue;
			// medics don't treat medics, and nobody gets more than one treatment a second
			if (u.type.role == UnitType.Role.HEALER || u.type.role == UnitType.Role.REPAIRER) continue;
			if (tick - u.lastTreatedTick < Unit.TREAT_TICKS) continue;
			if (u.pos().distanceTo(healer.pos()) > range) continue;
			float ratio = u.mob.getHealth() / u.mob.getMaxHealth();
			if (ratio < worst) {
				worst = ratio;
				best = u;
			}
		}
		return best;
	}

	/** The most damaged golem of the engineer's side within range (by share of health lost), or null. */
	public Unit mostHurtGolem(Unit engineer, double range) {
		Unit best = null;
		float worst = 0.999f;
		for (Unit u : engineer.faction.units) {
			if (!u.alive() || !u.type.isGolem() || u.pos().distanceTo(engineer.pos()) > range) continue;
			float ratio = u.mob.getHealth() / u.mob.getMaxHealth();
			if (ratio < worst) {
				worst = ratio;
				best = u;
			}
		}
		return best;
	}

	/** Why this harvester has nothing to pick (diagnostics). */
	public String noCrystalReason(Unit u) {
		boolean claimed = false, far = false;
		for (StarshardField f : fields) {
			for (int i = 0; i < f.crystals.size(); i++) {
				if (!f.isRipe(i)) continue;
				if (f.reservedBy[i] != null) claimed = true;
				else if (!u.canReach(f, i)) far = true;
				else return "between crystals";
			}
		}
		return far ? "ripe crystals marked out of reach" : claimed ? "every ripe crystal claimed" : "nothing ripe";
	}

	/** Picks a ripe, unclaimed crystal for a harvester. */
	public boolean reserveCrystal(Unit u) {
		StarshardField bestField = null;
		int bestIdx = -1;
		double bestD = Double.MAX_VALUE;
		for (StarshardField f : fields) {
			// stick to the current field when it has something ripe, otherwise the closest one
			double fieldBias = f == u.harvestTarget ? -20 : 0;
			if (u.faction.wary && fieldRaided(u.faction, f)) continue;
			for (int i = 0; i < f.crystals.size(); i++) {
				if (!f.isRipe(i) || f.reservedBy[i] != null || !u.canReach(f, i)) continue;
				Vec3 c = Vec3.atCenterOf(f.crystals.get(i));
				Building depot = nearestDepot(u.faction, c);
				// favour crystals close to a Depot so golems don't wander into enemy territory
				double haul = depot == null ? 0 : depot.distanceTo(c) * 0.8;
				double d = c.distanceTo(u.pos()) + haul + fieldBias;
				if (d < bestD) {
					bestD = d;
					bestField = f;
					bestIdx = i;
				}
			}
		}
		if (bestField == null) {
			if (u.harvestTarget == null) {
				double fd = Double.MAX_VALUE;
				for (StarshardField f : fields) {
					double d = f.distanceTo(u.pos());
					if (d < fd) {
						fd = d;
						u.harvestTarget = f;
					}
				}
			}
			return false;
		}
		u.harvestTarget = bestField;
		u.harvestIndex = bestIdx;
		bestField.reservedBy[bestIdx] = u;
		return true;
	}

	/** Diagnostic timeline (full games, self-test, screenshots): one LVB EVENT line per notable event. */
	public void event(String text) {
		if (MatchManager.DIAG) LightVsBlight.LOGGER.info("LVB EVENT t={}m{}s {}", playTicks / 1200, String.format("%02d", (playTicks / 20) % 60), text);
	}

	/** What stands at a point (for event lines): the enemy building nearest to it, or "open ground". */
	private String whatIsAt(Faction foe, Vec3 at) {
		Building best = null;
		double bd = 10;
		if (foe != null) for (Building b : foe.buildings) {
			double d = b.distanceTo(at);
			if (!b.destroyed && d < bd) {
				bd = d;
				best = b;
			}
		}
		return best == null ? "open ground" : best.type.name();
	}

	/** Fighting on your own ground (creep, netherrack, or the Hearth's light): this much more damage. */
	public static final float HOME_DAMAGE = Tune.f("home.dmg", 1.2f);

	/** On its own side's ground: the Blight on creep out of the light, the Nether on dry netherrack, the Hearth in its light. */
	public boolean onHomeGround(Unit u) {
		Vec3 p = u.pos();
		if (u.type.isFlyer()) return false; // flyers aren't standing on anything
		if (ECLIPSE_TEARS && territory.isDarkened(p.x, p.z)) return u.faction.side == Side.BLIGHT; // the Eclipse makes any ground the Blight's
		return switch (u.faction.side) {
			case HEARTH -> territory.isHearthLit(p.x, p.z);
			case BLIGHT -> !territory.isLit(p.x, p.z) && level.getBlockState(u.mob.blockPosition().below()).is(Blocks.SCULK);
			case NETHER -> !territory.isWet(p.x, p.z) && (Tech.BREACH_HOME || !onBreachGround(p.x, p.z)) && level.getBlockState(u.mob.blockPosition().below()).is(Blocks.NETHERRACK);
			default -> false;
		};
	}

	/** Seconds from the start before daylight hurts undead off the creep: there is no creep to stand on yet (Zac, v0.30). */
	public static final int SUN_GRACE = (int) Tune.f("sun.grace", 120f);

	/** Blight damage under Hearth light, and of its undead off the creep by day. */
	private static final float BLIGHT_LIT = Tune.f("blight.lit", 0.6f), BLIGHT_DAY = Tune.f("blight.day", 0.88f),
			BLIGHT_DAY_HELMS = Tune.f("blight.helms", 1f);

	public float damageMultiplier(Unit u) {
		float m = u.faction.damageMult();
		Vec3 p = u.pos();
		if (onHomeGround(u)) m *= HOME_DAMAGE;
		if (u.faction.side == Side.BLIGHT) {
			if (territory.isLit(p.x, p.z)) m *= BLIGHT_LIT;
			if (territory.isDarkened(p.x, p.z)) m *= 1.3f;
			boolean onCreep = level.getBlockState(u.mob.blockPosition().below()).is(Blocks.SCULK);
			if (!night && !onCreep) {
				if (u.type.isUndead()) m *= u.faction.research.contains(Research.IRON_HELMS) ? BLIGHT_DAY_HELMS : BLIGHT_DAY;
				if (u.type == UnitType.SPIDER) m *= 0.8f;
			}
		}
		if (u.mob.hasEffect(MobEffects.WEAKNESS)) m *= 0.7f;
		if ((u.type == UnitType.PIGLIN || u.type == UnitType.PIGLIN_BRUTE) && u.faction.research.contains(Research.GILDED_BLADES)) m *= 1.2f;
		if ((u.type == UnitType.BLAZE || u.type == UnitType.WITHER_SKELETON) && u.faction.research.contains(Research.SOUL_FIRE)) m *= 1.2f;
		if (u.type == UnitType.SPIDER && u.faction.research.contains(Research.BLOODRUSH)) m *= 1.4f;
		return m;
	}

	public int kills;
	public int deliveries;
	public int buildingHits;

	public void damageUnit(Unit target, float amount, Unit attacker) {
		if (!target.alive()) return;
		((EntityAccessor) target.mob).lvb$setInvulnerableTime(0);
		if (target.guardOf != null && attacker != null && attacker.faction != neutral) sites.provoke(target.guardOf, attacker.faction);
		if (target.type == UnitType.MILITIA && attacker != null && attacker.type.isRanged() && target.faction.research.contains(Research.SHIELD_WALL)) amount *= 0.7f;
		target.lastHurtTick = tick;
		target.lastAttacker = attacker;
		float before = target.mob.getHealth();
		target.mob.hurtServer(level, level.damageSources().mobAttack(attacker.mob), amount);
		attacker.faction.dealt.merge(attacker.type.name(), Math.max(0, before - target.mob.getHealth()), Float::sum);
		if (!target.alive()) {
			kills++;
			if (target.type.cost > 0) attacker.faction.killValue.merge(attacker.type.name(), target.type.cost, Integer::sum);
			target.faction.lostTo.merge(attacker.faction.side.name().charAt(0) + ":" + attacker.type.name(), 1, Integer::sum);
			onKill(attacker.faction, target);
		}
	}

	private void onKill(Faction killer, Unit victim) {
		if (killer.side == Side.BLIGHT && victim.type.cost > 0) {
			killer.earn(victim.type.cost * 0.25, "kills");
		} else if (killer != neutral && victim.type.cost > 0 && Tune.f("bounty.all", 0f) > 0) {
			killer.earn(victim.type.cost * Tune.f("bounty.all", 0f), "kills"); // experiment: everyone gets a bounty
		}
		if (victim.faction == neutral) sites.onNeutralKilled(victim, killer);
	}

	/** Units brought back up from caves and lake beds (Unit.climbOut). */
	public int climbedOut, fishedOut;
	/** Stuck episodes per unit type (each time a unit had to sidestep or hop free). */
	public final java.util.EnumMap<UnitType, Integer> stuckCounts = new java.util.EnumMap<>(UnitType.class);
	private final java.util.EnumMap<UnitType, Integer> stuckSamples = new java.util.EnumMap<>(UnitType.class);

	/**
	 * A unit is stuck. Counted always; in test runs, the first few per unit type also log every solid block around
	 * it (feet up to 4 blocks over its head), its order and its route, so we can see what it's caught on.
	 */
	public void noteStuck(Unit u) {
		stuckCounts.merge(u.type, 1, Integer::sum);
		// sample different units (each one's first stuck episode), up to 6 per type
		if (!MatchManager.DIAG || u.unstickAttemptsNow() != 1 || stuckSamples.merge(u.type, 1, Integer::sum) > 6) return;
		BlockPos feet = u.mob.blockPosition();
		int top = (int) Math.ceil(u.mob.getBbHeight()) + (u.mob.isVehicle() ? 2 : 0) + 1;
		java.util.Map<String, Integer> around = new java.util.TreeMap<>();
		StringBuilder near = new StringBuilder();
		for (int dy = 0; dy <= top; dy++) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					BlockPos p = feet.offset(dx, dy, dz);
					net.minecraft.world.level.block.state.BlockState s = level.getBlockState(p);
					if (s.isAir() || s.getCollisionShape(level, p).isEmpty()) continue;
					String name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
					around.merge(name, 1, Integer::sum);
					if (near.length() < 300) near.append(' ').append(dx).append(',').append(dy).append(',').append(dz).append('=').append(name);
				}
			}
		}
		Building inside = null;
		for (Building b : buildings) if (b.distanceTo(u.pos()) < 1) inside = b;
		// what the pathfinder makes of the leg it was last given, from here
		String pathTry = "-";
		if (u.lastLeg != null) {
			BlockPos legPos = BlockPos.containing(u.lastLeg);
			net.minecraft.world.level.pathfinder.Path path = u.mob.getNavigation().createPath(legPos, 0);
			pathTry = "leg " + (legPos.getX() - x0) + "," + legPos.getY() + "," + (legPos.getZ() - z0) + " (" + Math.round(u.lastLeg.distanceTo(u.pos()))
					+ " away, legBlock=" + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(legPos).getBlock()).getPath()
					+ ", legBelow=" + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(legPos.below()).getBlock()).getPath()
					+ "): " + (path == null ? "no path" : "path of " + path.getNodeCount() + " nodes, reaches=" + path.canReach());
		}
		String body = "below=" + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(feet.below()).getBlock()).getPath()
				+ " feetBlock=" + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(feet).getBlock()).getPath()
				+ " onGround=" + u.mob.onGround() + " inWater=" + u.mob.isInWater() + " y=" + String.format("%.2f", u.mob.getY())
				+ " speed=" + String.format("%.3f", u.mob.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED))
				+ " navDone=" + u.mob.getNavigation().isDone() + " noAi=" + u.mob.isNoAi() + " effects=" + u.mob.getActiveEffects().size();
		LightVsBlight.LOGGER.info("LVB STUCK-PATH {} {}: {} | {}", u.faction.side, u.type, body, pathTry);
		LightVsBlight.LOGGER.info("LVB STUCK-TRACE {} {} now {}: {}", u.faction.side, u.type, tick % 10000, u.walkTrace());
		LightVsBlight.LOGGER.info("LVB STUCK {} {} at {},{},{} order={} goal={} wide={} rider={} inBuilding={} walkable={} blocks={} |{}",
				u.faction.side, u.type, feet.getX() - x0, feet.getY(), feet.getZ() - z0, u.order, u.pathDiag(), u.mob.getBbWidth() > 1.1f,
				u.mob.isVehicle(), inside == null ? "-" : inside.type, walk == null || walk.reachable(feet.getX(), feet.getZ()), around, near);
	}

	private static final boolean FIRE_FADES = Tune.f("fire.fades", 0f) > 0;

	public void damageBuilding(Building b, float amount, Faction attacker) {
		if (b.destroyed || attacker == b.faction) return;
		amount *= Tune.f("siege", 1f); // experiment: how fast buildings fall
		if (attacker != null) amount *= Tune.f(attacker.side.name() + ".siege", 1f);
		if (attacker != null && attacker.side == Side.NETHER && b.faction.side == Side.HEARTH && b.faction.level < (FIRE_FADES ? 3 : 1) && !b.type.isWall()
				&& !territory.isWet(b.centerX(), b.centerZ())) {
			// fire takes hold of a wooden village; lab option fire.fades: stone and iron burn a little too (no effect)
			amount *= 1.5f - 0.15f * b.faction.level;
			if (random.nextInt(3) == 0) Fx.burst(level, ParticleTypes.FLAME, b.center().add(0, 2, 0), 8, b.type.sizeX / 3.0, 0.03);
		}
		b.hp -= amount;
		buildingHits++;
		b.lastHurtTick = tick;
		b.faction.announceUnderAttack(b.center());
		if (b.hp <= 0) destroyBuilding(b);
	}

	/** One tick of a paid repair: it stops when the building is whole and waits while there is no Starshard. */
	private void tickRepair(Building b) {
		if (!b.canRepair()) {
			b.repairing = false;
			return;
		}
		if (b.faction.shards < 1) return;
		float heal = Building.REPAIR_RATE / 20f * (tick - b.lastHurtTick < 100 ? 0.5f : 1f);
		b.hp = Math.min(b.maxHp(), b.hp + heal);
		b.repairOwed += (b.type.cost > 0 ? b.type.cost : 1500) * Building.REPAIR_PRICE * heal / b.maxHp();
		if (b.repairOwed >= 1) {
			int pay = (int) b.repairOwed;
			b.repairOwed -= pay;
			b.faction.shards = Math.max(0, b.faction.shards - pay);
			b.faction.noteSpent("repairs", pay);
		}
		if (tick % 20 == 0) {
			Fx.burst(level, b.faction.side == Side.HEARTH ? ParticleTypes.WAX_OFF : b.faction.side == Side.BLIGHT ? ParticleTypes.SCULK_SOUL : ParticleTypes.FLAME,
					b.center().add(0, 1.5, 0), 5, b.type.sizeX / 2.5, 0.02);
		}
	}

	/** Removes a building without rubble or announcements (a wall block replaced by a gate). */
	void removeQuietly(Building b) {
		b.destroyed = true;
		for (Structures.Placement p : b.template) level.setBlock(b.origin.offset(p.dx(), p.dy(), p.dz()), Blocks.AIR.defaultBlockState(), 3);
		level.setBlock(b.origin, Blocks.STONE_BRICKS.defaultBlockState(), 3);
		b.faction.buildings.remove(b);
		buildings.remove(b);
		if (walk != null) walk.removeBuilding(b);
	}

	public void destroyBuilding(Building b) {
		if (b.destroyed) return;
		b.destroyed = true;
		if (!b.type.isWall()) event(b.faction.side + " lost a " + b.type + (b.complete ? "" : " (unfinished)"));
		else b.faction.wallsLost++;
		// experiment: part of a lost building's price comes back as salvage, so a side that's been hit can rebuild
		if (Tune.f("salvage", 0f) > 0 && b.complete && !b.type.isConstructionYard() && b.breachUntil < 0) b.faction.earn(b.type.cost * Tune.f("salvage", 0f), "salvage");
		if (b.type == BuildingType.GATE) setGate(b, false);
		b.demolish(level);
		b.faction.buildings.remove(b);
		buildings.remove(b);
		if (walk != null) walk.removeBuilding(b);
		tapFields.remove(b);
		if (b.type == BuildingType.REDSTONE_ENGINE) engineBlast(b);
		if (b.breachUntil >= 0) event(b.faction.side + " lost its breach, " + (b.breachUntil - tick) / 20 + " s before it closed");
		if (b.type == BuildingType.PORTAL && b.breachUntil < 0) {
			// a fallen portal leaves its obsidian frame: the Nether can relight it (or the enemy can smash that too)
			Building frame = place(b.faction, BuildingType.PORTAL_FRAME, b.minX() + b.type.sizeX / 2, b.minZ() + b.type.sizeZ / 2);
			while (!frame.complete) frame.tickRise(level);
		}
		announce(b.faction, b.type.displayName + " lost", "entity.generic.explode");
		announce(b.faction.enemy(), "Enemy " + b.type.displayName + " destroyed", "");
	}

	/** A Redstone Engine goes up: it hurts whatever stands next to it, friend or foe. */
	private void engineBlast(Building b) {
		Vec3 at = b.center();
		float radius = 7f;
		Fx.burst(level, ParticleTypes.EXPLOSION_EMITTER, at.add(0, 1, 0), 2, 1.5, 0);
		Fx.sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), 5.0f, 0.6f);
		for (Faction f : unitOwners()) {
			for (Unit u : new ArrayList<>(f.units)) {
				double d = u.pos().distanceTo(at);
				if (d <= radius && u.alive()) {
					((EntityAccessor) u.mob).lvb$setInvulnerableTime(0);
					u.mob.hurtServer(level, level.damageSources().generic(), 30f * (float) (1.0 - 0.5 * d / radius));
				}
			}
		}
		for (Building o : new ArrayList<>(buildings)) {
			if (o != b && !o.destroyed && o.distanceTo(at) <= radius - 2) damageBuilding(o, 150f, null);
		}
	}

	public void explode(Unit source, Vec3 at, float radius, float unitDamage, float buildingDamage) {
		Fx.burst(level, ParticleTypes.EXPLOSION_EMITTER, at.add(0, 1, 0), 1, 0, 0);
		Fx.sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), 4.0f, 1.0f);
		for (Unit u : new ArrayList<>(source.faction.enemy().units)) {
			double d = u.pos().distanceTo(at);
			if (d <= radius) damageUnit(u, unitDamage * (float) (1.0 - 0.5 * d / radius), source);
		}
		for (Building b : new ArrayList<>(source.faction.enemy().buildings)) {
			if (b.distanceTo(at) > radius - 0.5) continue;
			damageBuilding(b, buildingDamage, source.faction);
			source.faction.razed.merge(source.type.name(), buildingDamage, Float::sum);
		}
	}

	// =================================================================== buildings

	/** Returns null when the spot is fine, otherwise the reason it isn't. */
	/** How close to a Meteor Core a Tap has to be (it can't sit on the crystals, so the ring is 8 to 12 blocks out). */
	public static final int TAP_RANGE = 12;

	public String canPlace(Faction f, BuildingType type, int cx, int cz) {
		int minX = cx - type.sizeX / 2, minZ = cz - type.sizeZ / 2;
		int maxX = minX + type.sizeX - 1, maxZ = minZ + type.sizeZ - 1;
		if (!inArena(minX - MARGIN, minZ - MARGIN) || !inArena(maxX + MARGIN, maxZ + MARGIN)) return "Too close to the edge of the battlefield";
		for (Building b : buildings) {
			if (b.destroyed) continue;
			int gap = type.isWall() && b.type.isWall() ? 0 : 1;
			if (maxX + gap >= b.minX() && minX - gap <= b.maxX() && maxZ + gap >= b.minZ() && minZ - gap <= b.maxZ()) return "Overlaps another building";
		}
		for (StarshardField field : fields) {
			for (BlockPos c : field.crystals) {
				if (c.getX() >= minX - 1 && c.getX() <= maxX + 1 && c.getZ() >= minZ - 1 && c.getZ() <= maxZ + 1) return "Can't build on a Starshard field";
			}
			if (field.core.getX() >= minX - 2 && field.core.getX() <= maxX + 2 && field.core.getZ() >= minZ - 2 && field.core.getZ() <= maxZ + 2) return "Can't build on a Meteor Core";
		}
		int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE, water = 0, creep = 0, cols = 0;
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				int y = groundBlockY(x, z);
				lo = Math.min(lo, y);
				hi = Math.max(hi, y);
				if (!level.getBlockState(new BlockPos(x, y, z)).getFluidState().isEmpty()) water++;
				if (territory.isGround(f.side, x, z)) creep++;
				cols++;
			}
		}
		if (hi - lo > 7) return "Ground is too steep";
		if (water * 4 > cols) return "Can't build on water";
		if (sites.overlaps(minX, minZ, maxX, maxZ)) return "Too close to a village, outpost or den";

		if (f.side == Side.HEARTH) {
			if (type.isWall()) {
				if (!nearGrid(f, cx + 0.5, cz + 0.5, GRID_RADIUS + 10)) return "Walls must be within " + (GRID_RADIUS + 10) + " blocks of the Town Hall or a Copper Pylon";
			} else if (type != BuildingType.TOWN_HALL && !nearGrid(f, cx + 0.5, cz + 0.5)) return "Must be within " + GRID_RADIUS + " blocks of the Town Hall or a powered Copper Pylon";
		} else if (f.side == Side.NETHER) {
			if (territory.isWet(cx + 0.5, cz + 0.5)) return "Water here puts the fire out";
			if (Tech.BREACH_CLEAR > 0 && onBreachGround(cx + 0.5, cz + 0.5)) return "A breach's netherrack won't hold a building";
			switch (type) {
				case GREAT_PORTAL -> {}
				case PORTAL -> {
					if (!groundNear(f.side, cx, cz, 4)) return "Portals must touch the netherrack";
				}
				default -> {
					// touching it is enough: like a portal, a building lays its own once it stands (Zac, v0.37)
					if (RACK_TOUCH ? !groundTouches(f.side, minX, minZ, maxX, maxZ) : creep * 3 < cols) return "Gilded structures must touch the netherrack";
				}
			}
		} else {
			if (territory.isLit(cx + 0.5, cz + 0.5)) return "The light here burns the creep away";
			switch (type) {
				case HEART -> {}
				case HEART_NODE -> {
					if (!creepNear(cx, cz, 4)) return "Heart Nodes must touch the creep";
				}
				case TAP -> {
					StarshardField field = fieldNear(cx, cz, TAP_RANGE);
					if (field == null) return "A Tap must be within " + TAP_RANGE + " blocks of a Meteor Core";
					if (tapFields.containsValue(field)) return "That field already has a Tap";
					if (!creepNear(cx, cz, 6)) return "Spread creep to the field first (Heart Nodes)";
				}
				default -> {
					if (creep * 2 < cols) return "Blight structures must be built on creep";
				}
			}
		}
		return null;
	}

	/** Lab knob rack.touch: 0 = a third of a Gilded building had to stand on netherrack (before v0.37). */
	public static final boolean RACK_TOUCH = Tune.f("rack.touch", 1f) > 0;

	/** Does a side's ground lie under or right beside this footprint? */
	private boolean groundTouches(Side side, int minX, int minZ, int maxX, int maxZ) {
		for (int x = minX - 1; x <= maxX + 1; x++)
			for (int z = minZ - 1; z <= maxZ + 1; z++)
				if (territory.isGround(side, x, z)) return true;
		return false;
	}

	public boolean groundNear(Side side, int cx, int cz, int r) {
		for (int dx = -r; dx <= r; dx++)
			for (int dz = -r; dz <= r; dz++)
				if (territory.isGround(side, cx + dx, cz + dz)) return true;
		return false;
	}

	public boolean creepNear(int cx, int cz, int r) {
		for (int dx = -r; dx <= r; dx++)
			for (int dz = -r; dz <= r; dz++)
				if (territory.isCreep(cx + dx, cz + dz)) return true;
		return false;
	}

	public StarshardField fieldNear(int cx, int cz, double r) {
		for (StarshardField field : fields) {
			double dx = field.core.getX() - cx, dz = field.core.getZ() - cz;
			if (Math.sqrt(dx * dx + dz * dz) <= r) return field;
		}
		return null;
	}

	private final Map<Side, List<Building>> gridNodes = new EnumMap<>(Side.class);

	public boolean nearGrid(Faction f, double x, double z) {
		return nearGrid(f, x, z, GRID_RADIUS);
	}

	public boolean nearGrid(Faction f, double x, double z, double radius) {
		List<Building> nodes = gridNodes.get(f.side);
		if (nodes == null) return false;
		for (Building n : nodes) {
			double dx = n.centerX() - x, dz = n.centerZ() - z;
			if (dx * dx + dz * dz <= radius * radius) return true;
		}
		return false;
	}

	/**
	 * Builds a straight wall between two points, one block at a time, skipping blocks that can't be built
	 * (other buildings, fields, water). Returns how many blocks were placed.
	 */
	public int placeWall(Faction f, int x1, int z1, int x2, int z2) {
		return placeWall(f, BuildingType.WALL, x1, z1, x2, z2);
	}

	public int placeWall(Faction f, BuildingType wallType, int x1, int z1, int x2, int z2) {
		// Walk the line in small steps; whenever both x and z change at once, add the corner block so the
		// wall has no diagonal gap a mob could slip through.
		List<int[]> cells = new ArrayList<>();
		double len = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1));
		int steps = (int) Math.ceil(len * 4) + 1;
		int px = x1, pz = z1;
		cells.add(new int[]{px, pz});
		for (int i = 1; i <= steps && cells.size() < 48; i++) {
			double t = i / (double) steps;
			int x = (int) Math.floor(x1 + 0.5 + (x2 - x1) * t);
			int z = (int) Math.floor(z1 + 0.5 + (z2 - z1) * t);
			if (x == px && z == pz) continue;
			if (x != px && z != pz) cells.add(new int[]{x, pz});
			cells.add(new int[]{x, z});
			px = x;
			pz = z;
		}
		int placed = 0;
		java.util.Set<Long> seen = new java.util.HashSet<>();
		for (int[] c : cells) {
			if (!seen.add(Territory.key(c[0], c[1]))) continue;
			if (wallType == BuildingType.GATE) {
				// Gates can be dropped straight into an existing wall: the wall block makes way.
				for (Building b : new ArrayList<>(f.buildings)) {
					if (b.type == BuildingType.WALL && b.minX() == c[0] && b.minZ() == c[1]) removeQuietly(b);
				}
			}
			if (canPlace(f, wallType, c[0], c[1]) != null) continue;
			if (f.shards < wallType.cost) {
				announce(f, "Out of Starshard: " + wallType.displayName.toLowerCase() + " stopped short", "block.note_block.bass");
				break;
			}
			f.shards -= wallType.cost;
			f.noteSpent("walls", wallType.cost);
			place(f, wallType, c[0], c[1]);
			placed++;
		}
		return placed;
	}

	public List<Building> gridNodes(Side side) {
		return gridNodes.getOrDefault(side, List.of());
	}

	/** Flattens the footprint and starts the rising animation. */
	public Building place(Faction f, BuildingType type, int cx, int cz) {
		int minX = cx - type.sizeX / 2, minZ = cz - type.sizeZ / 2;
		long sum = 0;
		int n = 0;
		for (int x = minX; x < minX + type.sizeX; x++) {
			for (int z = minZ; z < minZ + type.sizeZ; z++) {
				sum += groundBlockY(x, z);
				n++;
			}
		}
		int floorY = (int) Math.round(sum / (double) n);
		BlockPos origin = new BlockPos(minX, floorY, minZ);
		Building b = new Building(nextBuildingId++, type, f, origin);
		BlockState foundation = (f.side == Side.HEARTH ? Blocks.DIRT : f.side == Side.NETHER ? Blocks.NETHERRACK : Blocks.DEEPSLATE).defaultBlockState();
		for (int x = minX; x < minX + type.sizeX; x++) {
			for (int z = minZ; z < minZ + type.sizeZ; z++) {
				int g = groundBlockY(x, z);
				for (int y = g + 1; y < floorY; y++) level.setBlock(new BlockPos(x, y, z), foundation, 3);
				int top = Math.max(g, floorY) + b.height + 4;
				for (int y = floorY + 1; y <= top; y++) {
					BlockPos p = new BlockPos(x, y, z);
					if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
				}
			}
		}
		territory.forgetArea(minX, minZ, minX + type.sizeX - 1, minZ + type.sizeZ - 1);
		evacuate(b);
		buildings.add(b);
		f.buildings.add(b);
		if (walk != null) walk.addBuilding(b);
		b.rally = b.door().add(0, 0, 4);
		if (type == BuildingType.TAP) {
			StarshardField field = fieldNear(cx, cz, TAP_RANGE);
			if (field != null) tapFields.put(b, field);
		}
		Fx.sound(level, b.center(), f.side == Side.HEARTH ? SoundEvents.ANVIL_USE : f.side == Side.NETHER ? SoundEvents.FIRECHARGE_USE
				: SoundEvents.SCULK_BLOCK_SPREAD, 2.0f, 0.8f);
		return b;
	}

	/** Moves any unit standing where the building will rise out to its front door. */
	private void evacuate(Building b) {
		for (Faction f : factions.values()) {
			for (Unit u : f.units) {
				if (!u.alive()) continue;
				Vec3 p = u.pos();
				if (!b.containsColumn((int) Math.floor(p.x), (int) Math.floor(p.z), 1)) continue;
				Vec3 out = b.door().add((random.nextDouble() - 0.5) * b.type.sizeX, 0, 1.5 + random.nextDouble() * 2);
				int y = surfaceY((int) Math.floor(out.x), (int) Math.floor(out.z));
				u.mob.teleportTo(out.x, y, out.z);
				u.anchor = new Vec3(out.x, y, out.z);
			}
		}
	}

	/** Test runs: what a faction has and what its harvesters are up to. */
	private void logStatus(Faction f) {
		java.util.Map<UnitType, Integer> units = new java.util.EnumMap<>(UnitType.class);
		StringBuilder harvesters = new StringBuilder();
		for (Unit u : f.units) {
			if (!u.alive()) continue;
			units.merge(u.type, 1, Integer::sum);
			if (u.type.role == UnitType.Role.HARVESTER) {
				harvesters.append(String.format(" [%s carry=%d field=%s crystal=%d at %d,%d,%d %s]", u.order, u.carry,
						u.harvestTarget == null ? "-" : String.valueOf(u.harvestTarget.index), u.harvestIndex,
						(int) u.pos().x - x0, (int) u.pos().y, (int) u.pos().z - z0, u.pathDiag()));
			}
		}
		java.util.Map<BuildingType, Integer> blds = new java.util.EnumMap<>(BuildingType.class);
		for (Building b : f.buildings) if (!b.destroyed) blds.merge(b.type, 1, Integer::sum);
		LightVsBlight.LOGGER.info("LVB STATUS t={}s {} shards={} units={} buildings={}{}", playTicks / 20, f.side, f.shards, units, blds,
				harvesters.length() > 0 ? " | harvesters:" + harvesters : "");
	}

	/** Golems and Gluttons die out of sight: say so, with how many are left, at most every ten seconds. */
	private void tellHarvestersLost(Faction f) {
		if (f.harvestersGone == 0 || tick - f.harvestersToldAt < 200) return;
		int left = 0;
		for (Unit u : f.units) if (u.alive() && u.type.role == UnitType.Role.HARVESTER) left++;
		String one = f.side == Side.HEARTH ? "Copper Golem" : "Ember Glutton";
		announce(f, (f.harvestersGone == 1 ? one + " lost" : f.harvestersGone + " " + one + "s lost") + ": " + left + " left, room for " + f.harvesterRoom(),
				f.side == Side.HEARTH ? "entity.iron_golem.damage" : "entity.magma_cube.hurt");
		f.harvestersGone = 0;
		f.harvestersToldAt = tick;
	}

	private void onBuildingComplete(Building b) {
		Faction f = b.faction;
		if (b.type == BuildingType.DEPOT || b.type == BuildingType.BASTION_VAULT) event(f.side + " finished a " + b.type);
		if (b.type == BuildingType.DEPOT || b.type == BuildingType.BASTION_VAULT) {
			Unit g = spawnUnit(f, b.type == BuildingType.DEPOT ? UnitType.COPPER_GOLEM : UnitType.EMBER_GLUTTON, b.door());
			if (g != null) g.orderHarvest();
		}
		if (f.commander != null && b.type != BuildingType.PYLON && b.type != BuildingType.HEART_NODE && b.type != BuildingType.PORTAL) {
			announce(f, b.type.displayName + " online", "");
		}
	}

	public boolean deploy(Unit u) {
		if (u.type.role != UnitType.Role.DEPLOYER) return false;
		BuildingType yard = yardOf(u.faction.side);
		int cx = (int) Math.floor(u.pos().x), cz = (int) Math.floor(u.pos().z);
		String err = canPlace(u.faction, yard, cx, cz);
		if (err != null) {
			// try a few nearby spots before giving up
			outer:
			for (int r = 2; r <= 10; r += 2) {
				for (int a = 0; a < 8; a++) {
					int tx = cx + (int) Math.round(Math.cos(a * Math.PI / 4) * r);
					int tz = cz + (int) Math.round(Math.sin(a * Math.PI / 4) * r);
					if (canPlace(u.faction, yard, tx, tz) == null) {
						cx = tx;
						cz = tz;
						err = null;
						break outer;
					}
				}
			}
		}
		if (err != null) {
			announce(u.faction, "Can't deploy here: " + err, "entity.villager.no");
			return false;
		}
		u.mob.discard();
		unitsByEntity.remove(u.mob.getId());
		u.faction.units.remove(u);
		Building b = place(u.faction, yard, cx, cz);
		u.faction.basePos = b.center();
		switch (u.faction.side) {
			case HEARTH -> announce(u.faction, "Town Hall deploying", "block.bell.use");
			case NETHER -> announce(u.faction, "The Great Portal opens", "block.portal.trigger");
			default -> announce(u.faction, "The Heart awakens", "entity.warden.heartbeat");
		}
		return true;
	}

	// =================================================================== economy & production

	private void updateGrid(Faction f) {
		if (f.side == Side.HEARTH) {
			List<Building> nodes = new ArrayList<>();
			List<Building> candidates = new ArrayList<>();
			for (Building b : f.buildings) {
				if (b.destroyed || !b.complete) continue;
				if (b.type == BuildingType.TOWN_HALL) nodes.add(b);
				else if (b.type == BuildingType.PYLON) candidates.add(b);
			}
			boolean grew = true;
			while (grew) {
				grew = false;
				Iterator<Building> it = candidates.iterator();
				while (it.hasNext()) {
					Building c = it.next();
					for (Building n : nodes) {
						double dx = n.centerX() - c.centerX(), dz = n.centerZ() - c.centerZ();
						if (dx * dx + dz * dz <= GRID_RADIUS * GRID_RADIUS) {
							nodes.add(c);
							it.remove();
							grew = true;
							break;
						}
					}
				}
			}
			gridNodes.put(f.side, nodes);
			int made = 0, used = 0;
			for (Building b : f.buildings) {
				if (b.destroyed) continue;
				boolean connected = b.type == BuildingType.TOWN_HALL || b.type.isWall() || nodes.contains(b) || connectedToGrid(nodes, b);
				b.active = connected;
				if (!b.complete || !connected) continue;
				if (b.type == BuildingType.TOWN_HALL) made += b.type.power;
				else if (b.type.power > 0) made += b.type.power;
				else used -= b.type.power;
			}
			f.powerMade = made;
			f.powerUsed = used;
			if (f.lowPower() && tick % 400 == 0 && f.commander != null) announce(f, "Low power. Build another Windmill.", "block.beacon.deactivate");
		} else {
			for (Building b : new ArrayList<>(f.buildings)) {
				if (b.destroyed) continue;
				if (b.type.isConstructionYard()) {
					b.active = true;
				} else if (b.type.creepRadius > 0) {
					b.active = territory.isFed(f, b.centerX(), b.centerZ()) || territory.sourceRadius(b) > 1;
				} else {
					b.active = territory.isFed(f, b.centerX(), b.centerZ());
					if (!b.active && b.complete && tick % 20 == 0) b.hp -= 2; // starving
					if (b.hp <= 0) destroyBuilding(b);
				}
			}
		}
	}

	private boolean connectedToGrid(List<Building> nodes, Building b) {
		for (Building n : nodes) {
			if (b.distanceTo(new Vec3(n.centerX(), 0, n.centerZ())) <= GRID_RADIUS) return true;
		}
		return false;
	}

	private void tickSidebar(Faction f) {
		if (f.building == null) return;
		if (!f.prereqsMet(f.building)) return; // paused until prerequisites return
		f.buildingProgress += (f.lowPower() ? 1 : 2) * f.speedMult;
		if (f.buildingProgress >= f.building.buildTicks * 2) {
			f.readyToPlace = f.building;
			f.building = null;
			f.buildingProgress = 0;
			announce(f, "Construction complete: place your " + f.readyToPlace.displayName, "entity.player.levelup");
		}
	}

	/** The restless dead (v0.35): a Graveyard raises a zombie for nothing every so often while the army is small, so the Blight can always come back. */
	public static final int RESTLESS_SECONDS = (int) Tune.f("graves.free", 25f), RESTLESS_ARMY = (int) Tune.f("graves.army", 12f);

	/** One tick of a Graveyard's free zombies; returns the population it added. */
	private int restless(Faction f, Building b) {
		int army = 0;
		for (Unit u : f.units) if (u.alive() && !u.aiIgnore && u.type.damage > 0 && u.type.role != UnitType.Role.DEPLOYER) army += Math.max(1, u.type.pop);
		if (army >= RESTLESS_ARMY) {
			b.restlessTicks = 0;
			return 0;
		}
		b.restlessTicks += f.research.contains(Research.GRAVE_TIDE) ? 2 : 1;
		if (b.restlessTicks < RESTLESS_SECONDS * 20) return 0;
		b.restlessTicks = 0;
		Unit u = spawnUnit(f, UnitType.ZOMBIE, b.door());
		if (u == null) return 0;
		f.trained.merge("RESTLESS", 1, Integer::sum);
		Fx.burst(level, ParticleTypes.SCULK_SOUL, u.pos().add(0, 0.5, 0), 10, 0.4, 0.03);
		if (b.rally != null) u.orderMove(b.rally, true);
		return u.type.pop;
	}

	private void tickProduction(Faction f) {
		int alivePop = 0;
		for (Unit u : f.units) alivePop += u.type.pop;
		for (Building b : new ArrayList<>(f.buildings)) {
			if (!b.complete || b.destroyed || !b.active) continue;
			// research
			if (b.researching != null) {
				b.researchProgress += (f.lowPower() ? 0.5f : 1f) * f.speedMult;
				if (b.researchProgress >= b.researching.ticks) {
					f.research.add(b.researching);
					event(f.side + " researched " + b.researching.name());
					announce(f, b.researching.displayName + " researched", "entity.player.levelup");
					onResearched(f, b.researching);
					if (b.researching == Research.IRON_HELMS) {
						for (Unit u : f.units) if (u.type.isUndead()) u.mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
						for (Unit u : f.units) {
							List<Mob> rs = u.type == UnitType.SKELETON_HORSEMAN ? riders.get(u.mob.getId()) : null;
							if (rs != null) for (Mob r : rs) r.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
						}
					}
					b.researching = null;
					b.researchProgress = 0;
				}
			}
			if (b.type == BuildingType.GRAVEYARD && RESTLESS_SECONDS > 0 && phase == Phase.PLAYING && !duelMode) alivePop += restless(f, b);
			UnitType front = b.queue.peek();
			if (front == null) continue;
			if (f.levelling && b.type.isConstructionYard()) continue; // busy upgrading
			if (front.nightOnly() && !night) continue; // phantoms only answer the call after dark
			if (front.limit() > 0) {
				int alive = 0;
				for (Unit u : f.units) if (u.type == front) alive++;
				if (alive >= front.limit()) continue;
			}
			if (alivePop + front.pop > Faction.POP_CAP) continue;
			float speed = 1f;
			if (f.lowPower()) speed *= 0.5f;
			speed *= f.speedMult;
			if (f.side == Side.HEARTH && night && front.isVillager() && !f.research.contains(Research.NIGHT_WATCH)) speed *= 0.65f;
			if (b.type == BuildingType.GRAVEYARD && f.research.contains(Research.GRAVE_TIDE) || b.type == BuildingType.BROOD_NEST && f.research.contains(Research.BLOODRUSH)) speed *= 1.4f;
			if ((b.type == BuildingType.BASTION || b.type == BuildingType.HOGLIN_PEN) && f.research.contains(Research.WAR_DRUMS)) speed *= 1.3f;
			b.queueProgress += speed;
			if (b.queueProgress >= front.buildTicks) {
				b.queue.poll();
				b.queueProgress = 0;
				Unit u = spawnUnit(f, front, b.door());
				if (u != null) {
					alivePop += front.pop;
					if (u.type.role != UnitType.Role.HARVESTER && b.rally != null) {
						double spread = 2.5;
						u.orderMove(b.rally.add((random.nextDouble() - 0.5) * spread, 0, (random.nextDouble() - 0.5) * spread), false);
					}
					if (f.commander != null) announce(f, front.displayName + " ready", "");
				}
			}
		}
	}

	private void tickSuperweapons(Faction f) {
		for (Building b : f.buildings) {
			if (!b.type.isSuperweapon() || !b.complete || b.destroyed || !b.active) continue;
			if (f.lowPower()) continue;
			if (b.charge < Building.SUPER_CHARGE_TICKS) {
				b.charge++;
				// Repeaters: a quarter faster (an extra tick every fourth)
				if (b.type == BuildingType.BEACON_LANCE && f.research.contains(Research.REPEATERS) && tick % 4 == 0) b.charge++;
				if (b.charge >= Building.SUPER_CHARGE_TICKS) {
					b.charge = Building.SUPER_CHARGE_TICKS;
					announce(f, b.type.displayName + " ready. Select it and click Fire.", "block.beacon.power_select");
					announce(f.enemy(), "Warning: enemy " + b.type.displayName + " is ready", "block.bell.use");
				}
			}
		}
	}

	/** Ticks until the faction's first charging superweapon is ready, or -1 (none, offline, or already ready). */
	private static int superTicksLeft(Faction f) {
		if (f == null) return -1;
		int best = -1;
		for (Building b : f.buildings) {
			if (!b.type.isSuperweapon() || !b.complete || b.destroyed || !b.active) continue;
			if (b.charge >= Building.SUPER_CHARGE_TICKS) continue;
			int left = Building.SUPER_CHARGE_TICKS - b.charge;
			if (best < 0 || left < best) best = left;
		}
		return best;
	}

	public boolean fireSuperweapon(Faction f, Vec3 at) {
		for (Building b : f.buildings) {
			if (b.type.isSuperweapon() && b.complete && !b.destroyed && b.charge >= Building.SUPER_CHARGE_TICKS) {
				b.charge = 0;
				Vec3 target = new Vec3(at.x, surfaceY((int) Math.floor(at.x), (int) Math.floor(at.z)), at.z);
				event(f.side + " fired the " + b.type + " at " + whatIsAt(f.enemy(), target));
				if (b.type == BuildingType.BEACON_LANCE) {
					strikes.add(new Strike(b.type, f, target, tick + 50));
					announce(f.enemy(), "Warning: Beacon Lance incoming!", "block.beacon.activate");
				} else if (b.type == BuildingType.WITHER_ALTAR) {
					startWither(f, target);
				} else {
					strikes.add(new Strike(b.type, f, target, tick));
				}
				return true;
			}
		}
		return false;
	}

	/** The Wither's visit: the boss hovers over the target and rains skulls on the area for 20 seconds. */
	private record WitherRaid(Faction owner, Vec3 at, Mob boss, int untilTick, double turn) {}

	/** How far from the middle of its target the Wither roams, and how far from itself its skulls land. */
	private static final double WITHER_ROAM = Tune.f("wither.roam", 7f), WITHER_RAIN = 5;

	/** Where the Wither is now: loops over the whole area, wide and close by turns, about 5 blocks a second. */
	private Vec3 witherAt(WitherRaid w) {
		double a = w.turn() + tick * 0.045, out = WITHER_ROAM * (0.6 + 0.4 * Math.sin(tick * 0.031 + w.turn() * 3));
		return w.at().add(Math.cos(a) * out, 11 + Math.sin(tick * 0.09) * 0.8, Math.sin(a) * out);
	}

	private final List<WitherRaid> withers = new ArrayList<>();

	/** Screenshot runs only. */
	void showWither(Faction f, Vec3 at) {
		startWither(f, at);
	}

	private void startWither(Faction f, Vec3 at) {
		Mob boss = EntityTypes.WITHER.create(level, EntitySpawnReason.TRIGGERED);
		if (boss != null) {
			boss.snapTo(at.add(0, 11, 0));
			boss.setNoAi(true);
			boss.setPersistenceRequired();
			level.addFreshEntity(boss);
		}
		withers.add(new WitherRaid(f, at, boss, tick + 20 * (f.research.contains(Research.WITHER_ROSES) ? 30 : 20), random.nextDouble() * Math.PI * 2));
		Fx.sound(level, at, SoundEvents.WITHER_SPAWN, 10f, 1f);
		announce(f, "The Wither descends", "");
		announce(f.enemy(), "The Wither! Get out from under it", "entity.wither.spawn");
	}

	private void tickWithers() {
		Iterator<WitherRaid> it = withers.iterator();
		while (it.hasNext()) {
			WitherRaid w = it.next();
			if (tick >= w.untilTick()) {
				if (w.boss() != null && !w.boss().isRemoved()) {
					Fx.burst(level, ParticleTypes.LARGE_SMOKE, w.boss().position().add(0, 2, 0), 60, 1.5, 0.05);
					w.boss().discard();
				}
				it.remove();
				continue;
			}
			Vec3 above = w.at();
			if (WITHER_ROAM > 0) {
				above = witherAt(w);
				Mob boss = w.boss();
				if (boss != null && !boss.isRemoved()) {
					// it glides in from the middle, where it came down
					Vec3 from = boss.position(), step = above.subtract(from);
					if (step.length() > 0.45) step = step.normalize().scale(0.45);
					boss.setPos(from.add(step));
					float yaw = (float) (Math.toDegrees(Math.atan2(step.z, step.x)) - 90);
					boss.setYRot(yaw);
					boss.setYBodyRot(yaw);
					boss.setYHeadRot(yaw);
					above = boss.position();
				}
			}
			if (tick % 8 != 0) continue;
			double a = random.nextDouble() * Math.PI * 2, d = Math.sqrt(random.nextDouble()) * (WITHER_ROAM > 0 ? WITHER_RAIN : 10);
			double x = above.x + Math.cos(a) * d, z = above.z + Math.sin(a) * d;
			Vec3 hit = new Vec3(x, surfaceY((int) Math.floor(x), (int) Math.floor(z)), z);
			Vec3 from = w.boss() != null ? w.boss().getEyePosition() : w.at().add(0, 11, 0);
			Fx.line(level, ParticleTypes.SMOKE, from, hit, 0.8);
			Fx.burst(level, ParticleTypes.EXPLOSION, hit.add(0, 0.5, 0), 2, 0.6, 0);
			Fx.burst(level, ParticleTypes.SOUL, hit.add(0, 0.5, 0), 6, 1.0, 0.03);
			Fx.sound(level, hit, SoundEvents.WITHER_SHOOT, 2f, 1f);
			Faction foe = w.owner().enemy();
			for (Faction o : unitOwners()) {
				if (o == w.owner()) continue;
				for (Unit u : new ArrayList<>(o.units)) {
					if (!u.alive() || u.pos().distanceTo(hit) > 3.5) continue;
					((EntityAccessor) u.mob).lvb$setInvulnerableTime(0);
					u.mob.hurtServer(level, level.damageSources().magic(), 9f);
					u.mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.WITHER, 80,
							w.owner().research.contains(Research.WITHER_ROSES) ? 2 : 1, false, true));
				}
			}
			if (foe != null) for (Building b : new ArrayList<>(foe.buildings)) if (b.distanceTo(hit) <= 3) damageBuilding(b, 45 * SUPER_BLD, w.owner());
		}
	}

	private void tickStrikes() {
		Iterator<Strike> it = strikes.iterator();
		while (it.hasNext()) {
			Strike s = it.next();
			if (s.weapon() == BuildingType.BEACON_LANCE && tick < s.fireTick() && tick % 4 == 0) {
				Fx.column(level, ParticleTypes.END_ROD, s.at().x, s.at().y, s.at().z, 30, 1);
			}
			if (tick < s.fireTick()) continue;
			it.remove();
			if (s.weapon() == BuildingType.BEACON_LANCE) beaconStrike(s);
			else eclipse(s);
		}
	}

	private void beaconStrike(Strike s) {
		Vec3 at = s.at();
		Fx.column(level, ParticleTypes.END_ROD, at.x, at.y, at.z, 60, 6);
		for (int i = 0; i < 3; i++) Fx.burst(level, ParticleTypes.EXPLOSION_EMITTER, at.add((i - 1) * 3, 1, 0), 1, 0, 0);
		Fx.burst(level, ParticleTypes.FIREWORK, at.add(0, 2, 0), 120, 4, 0.3);
		Fx.sound(level, at, SoundEvents.LIGHTNING_BOLT_THUNDER, 10f, 0.8f);
		Fx.sound(level, at, SoundEvents.BEACON_ACTIVATE, 6f, 0.6f);
		double radius = 8;
		for (Faction f : factions.values()) {
			for (Unit u : new ArrayList<>(f.units)) {
				double d = u.pos().distanceTo(at);
				if (d <= radius && u.alive()) {
					((EntityAccessor) u.mob).lvb$setInvulnerableTime(0);
					u.mob.hurtServer(level, level.damageSources().magic(), 260f * (float) (1 - 0.6 * d / radius));
				}
			}
			for (Building b : new ArrayList<>(f.buildings)) {
				if (b.distanceTo(at) <= 6 && f != s.owner()) damageBuilding(b, 900 * SUPER_BLD, s.owner());
			}
		}
	}

	/** v0.24: the Eclipse tears at buildings and slows what it catches (before, it only put the lights out). */
	/** Superweapons against buildings: most of the way up with their health (v0.35), so they still bring some down. */
	private static final float SUPER_BLD = Tune.f("super.bld", 1.5f);
	public static final boolean ECLIPSE_TEARS = Tune.f("eclipse.new", 1f) > 0;
	public static final int ECLIPSE_PULSES = (int) Tune.f("eclipse.pulses", 15f), ECLIPSE_PULSE_TICKS = 40;
	/** Seconds the dark holds. */
	public static final int ECLIPSE_DARK = 120;
	public static final double ECLIPSE_TEAR_RADIUS = Tune.f("eclipse.radius", 11f);
	public static final float ECLIPSE_BUILDING_DAMAGE = Tune.f("eclipse.bld", 55f), ECLIPSE_UNIT_DAMAGE = Tune.f("eclipse.unit", 12f);

	private record Tearing(Faction owner, Vec3 at, int start, int pulses) {}

	private final List<Tearing> tearings = new ArrayList<>();

	/** The deep breaks through under an Eclipse: fifteen shrieks in 30 seconds, each hurting every enemy building and unit near the middle. */
	private void tickEclipses() {
		Iterator<Tearing> it = tearings.iterator();
		while (it.hasNext()) {
			Tearing t = it.next();
			int age = tick - t.start();
			if (age >= t.pulses() * ECLIPSE_PULSE_TICKS) {
				it.remove();
				continue;
			}
			if (age % ECLIPSE_PULSE_TICKS != 0) continue;
			Fx.sound(level, t.at(), SoundEvents.WARDEN_SONIC_BOOM, 6f, 0.6f);
			for (int i = 0; i < 10; i++) {
				double a = random.nextDouble() * Math.PI * 2, d = Math.sqrt(random.nextDouble()) * ECLIPSE_TEAR_RADIUS;
				double x = t.at().x + Math.cos(a) * d, z = t.at().z + Math.sin(a) * d;
				int y = surfaceY((int) Math.floor(x), (int) Math.floor(z));
				Fx.burst(level, ParticleTypes.SCULK_SOUL, x, y + 0.5, z, 8, 0.4, 0.12);
				if (i < 4) Fx.burst(level, ParticleTypes.SONIC_BOOM, x, y + 1.5, z, 1, 0, 0);
			}
			Faction foe = t.owner().enemy();
			if (foe == null) continue;
			for (Unit u : new ArrayList<>(foe.units)) {
				double d = Math.hypot(u.pos().x - t.at().x, u.pos().z - t.at().z);
				if (!u.alive() || d > ECLIPSE_TEAR_RADIUS) continue;
				((EntityAccessor) u.mob).lvb$setInvulnerableTime(0);
				u.mob.hurtServer(level, level.damageSources().magic(), ECLIPSE_UNIT_DAMAGE * (float) (1 - 0.5 * d / ECLIPSE_TEAR_RADIUS));
			}
			for (Building b : new ArrayList<>(foe.buildings)) {
				double d = b.distanceTo(t.at());
				if (d > ECLIPSE_TEAR_RADIUS) continue;
				float dmg = ECLIPSE_BUILDING_DAMAGE * SUPER_BLD * (float) (1 - 0.5 * d / ECLIPSE_TEAR_RADIUS);
				damageBuilding(b, dmg, t.owner());
				t.owner().razed.merge("ECLIPSE", dmg, Float::sum);
			}
		}
	}

	private void eclipse(Strike s) {
		Vec3 at = s.at();
		setTimeOfDay(14000);
		boolean longNight = s.owner().research.contains(Research.LONG_NIGHT);
		territory.darkZones.add(new Territory.DarkZone(at.x, at.z, 24, tick + 20 * (longNight ? ECLIPSE_DARK * 3 / 2 : ECLIPSE_DARK)));
		if (ECLIPSE_TEARS) tearings.add(new Tearing(s.owner(), at, tick + 1, longNight ? ECLIPSE_PULSES * 4 / 3 : ECLIPSE_PULSES));
		Fx.burst(level, ParticleTypes.LARGE_SMOKE, at.add(0, 3, 0), 300, 12, 0.05);
		Fx.burst(level, ParticleTypes.SCULK_SOUL, at.add(0, 2, 0), 200, 12, 0.05);
		Fx.sound(level, at, SoundEvents.WITHER_SPAWN, 10f, 0.7f);
		announce(s.owner(), "The Eclipse falls. The deep tears at everything under it, and the dark holds for two minutes.", "");
		announce(s.owner().enemy(), "Eclipse! The ground is tearing our buildings apart, and the dark slows and drains our units", "entity.elder_guardian.curse");
	}

	public int gateToggles;
	/** Creep cells per Starshard per second: the creep drinks from the land it covers. */
	public static final double CREEP_PER_SHARD = 450.0;
	/** Most the creep can earn per second, however far it spreads. */
	public static final double CREEP_INCOME_CAP = Tune.f("creep.cap", 5.0f);

	/** Starshard a second each Bastion Vault earns by bartering (counted up to 3 vaults), and the Great Portal's own. */
	public static final double VAULT_BARTER = 0, PORTAL_BARTER = 0; // v0.17: off, the Ember Glutton carries the economy

	/** The Nether's piglins barter: a small steady income from its vaults and the Great Portal (called once a second). */
	private void netherIncome() {
		Faction nether = faction(Side.NETHER);
		if (nether == null || nether.constructionYard() == null) return;
		int vaults = 0;
		for (Building b : nether.buildings) if (b.type == BuildingType.BASTION_VAULT && b.complete && b.active && !b.destroyed) vaults++;
		if (PORTAL_BARTER + VAULT_BARTER > 0) nether.earn(PORTAL_BARTER + VAULT_BARTER * Math.min(3, vaults));
	}

	/** The Heart's own Starshard a second, whatever the creep: it carries the Blight through its first minutes and hardly counts later (v0.35). */
	public static final float HEART_INCOME = Tune.f("heart.flow", 3f);

	private void creepIncome() {
		Faction blight = faction(Side.BLIGHT);
		if (blight == null || blight.constructionYard() == null) return;
		blight.earn(Math.min(CREEP_INCOME_CAP, territory.creepCount() / CREEP_PER_SHARD), "creep");
		Building heart = blight.constructionYard();
		if (HEART_INCOME > 0 && heart.complete) blight.earn(HEART_INCOME, "heart");
	}

	/** Blight income from creep and The Heart, per minute (shown in the sidebar). */
	public int creepIncomePerMinute() {
		return (int) Math.round((Math.min(CREEP_INCOME_CAP, territory.creepCount() / CREEP_PER_SHARD) + HEART_INCOME) * 60);
	}

	private void setGate(Building b, boolean closed) {
		for (int dy = 1; dy <= 2; dy++) {
			level.setBlock(b.origin.above(dy), (closed ? Blocks.IRON_BARS : Blocks.AIR).defaultBlockState(), 3);
		}
		b.gateClosed = closed;
	}

	/** Gates stay open for your own units and slam shut whenever an enemy is within 9 blocks. */
	private void tickGates() {
		for (Building b : buildings) {
			if (b.type != BuildingType.GATE || !b.complete || b.destroyed) continue;
			boolean enemyNear = false;
			for (Unit e : b.faction.enemy().units) {
				if (e.alive() && !e.type.isFlyer() && b.distanceTo(e.pos()) <= 9) {
					enemyNear = true;
					break;
				}
			}
			boolean shut = enemyNear || b.gateLocked;
			if (shut != b.gateClosed) {
				setGate(b, shut);
				gateToggles++;
				Fx.sound(level, b.center(), shut ? SoundEvents.IRON_DOOR_CLOSE : SoundEvents.IRON_DOOR_OPEN, 1.5f, 0.8f);
			}
		}
	}

	private final Map<Building, List<Unit>> nestSpiders = new HashMap<>();

	/** Web Nests slow Hearth units around them and keep a few Cave Spiders hatched. */
	private void tickWebNests() {
		nestSpiders.keySet().removeIf(b -> b.destroyed);
		for (Building b : buildings) {
			if (b.type != BuildingType.WEB_NEST || !b.complete || b.destroyed || !b.active) continue;
			for (Unit e : b.faction.enemy().units) {
				if (e.alive() && !e.type.isFlyer() && b.distanceTo(e.pos()) <= b.type.attackRange) {
					e.mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.SLOWNESS, 30, 1, false, true));
					if (random.nextInt(4) == 0) Fx.burst(level, ParticleTypes.ITEM_COBWEB, e.pos().add(0, 0.5, 0), 3, 0.3, 0.01);
				}
			}
			List<Unit> spiders = nestSpiders.computeIfAbsent(b, k -> new ArrayList<>());
			spiders.removeIf(u -> !u.alive());
			if (spiders.size() < 3 && tick % 200 == 0) {
				Unit s = spawnUnit(b.faction, UnitType.CAVE_SPIDER, b.door());
				if (s != null) {
					s.anchor = b.door().add((random.nextDouble() - 0.5) * 6, 0, 2 + random.nextDouble() * 3);
					spiders.add(s);
				}
			}
		}
	}

	private void tickDefenses() {
		for (Building b : new ArrayList<>(buildings)) {
			if (b.type.attackDamage <= 0 || !b.complete || b.destroyed || !b.active) continue;
			if (b.type == BuildingType.LANTERN_TOWER && (b.faction.lowPower() || territory.isDarkened(b.centerX(), b.centerZ()))) continue;
			if (b.type == BuildingType.BRAZIER && territory.isDarkened(b.centerX(), b.centerZ())) continue; // the Eclipse snuffs braziers too
			if (b.attackCooldown > 0) {
				b.attackCooldown--;
				continue;
			}
			boolean rods = b.type == BuildingType.BRAZIER && b.faction.research.contains(Research.BLAZE_RODS);
			boolean twin = b.type == BuildingType.BONE_SPIRE && b.faction.research.contains(Research.TWIN_SPINES);
			double reach = b.type.attackRange + (rods ? 4 : 0) + (twin ? 3 : 0);
			Unit first = towerTarget(b, reach, null);
			if (first == null) continue;
			b.attackCooldown = b.type.attackCooldown;
			towerShot(b, first, rods);
			Unit second = twin ? towerTarget(b, reach, first) : null;
			if (second != null) towerShot(b, second, false);
		}
	}

	/** The nearest enemy unit a tower reaches, other than one it has already picked. */
	private Unit towerTarget(Building b, double reach, Unit not) {
		Unit target = null;
		double best = reach;
		for (Unit u : b.faction.enemy().units) {
			if (!u.alive() || u == not) continue;
			double d = b.distanceTo(u.pos());
			if (d <= best) {
				best = d;
				target = u;
			}
		}
		return target;
	}

	/** Towers hit this much harder with every level (v0.35; they never grew before). */
	private static final float TOWER_LEVEL = Tune.f("tower.level", 0.25f);

	private void towerShot(Building b, Unit target, boolean rods) {
		Vec3 from = b.top();
		Vec3 to = target.pos().add(0, target.mob.getBbHeight() * 0.6, 0);
		Side bs = b.faction.side;
		Fx.line(level, bs == Side.HEARTH ? ParticleTypes.END_ROD : bs == Side.NETHER ? ParticleTypes.FLAME : ParticleTypes.SCULK_SOUL, from, to, 0.7);
		Fx.sound(level, from, bs == Side.HEARTH ? SoundEvents.AMETHYST_BLOCK_CHIME : bs == Side.NETHER ? SoundEvents.BLAZE_SHOOT : SoundEvents.SKELETON_SHOOT,
				1.5f, 1.4f);
		if (bs == Side.NETHER && !territory.isWet(target.pos().x, target.pos().z)) target.mob.igniteForSeconds(3);
		((EntityAccessor) target.mob).lvb$setInvulnerableTime(0);
		float before = target.mob.getHealth();
		float grow = 1f + TOWER_LEVEL * b.faction.level;
		if (b.type == BuildingType.BONE_SPIRE && b.faction.research.contains(Research.BARBED_SPIRES)) grow *= 1.6f;
		if (b.type == BuildingType.LANTERN_TOWER && b.faction.research.contains(Research.LANTERN_OIL)) grow *= 1.5f;
		target.mob.hurtServer(level, level.damageSources().magic(), (b.type.attackDamage + (rods ? 3 : 0)) * grow);
		b.faction.dealt.merge("TOWER", Math.max(0, before - target.mob.getHealth()), Float::sum);
		if (!target.alive() && target.type.cost > 0) b.faction.killValue.merge("TOWER", target.type.cost, Integer::sum);
	}

	private final java.util.Map<Integer, Integer> lastShriek = new java.util.HashMap<>();

	/** Shriekers scream (and point the Blight commander there) when Hearth units come close. */
	private void tickShriekers() {
		for (Building b : buildings) {
			if (b.destroyed || !b.complete || b.type != BuildingType.SHRIEKER) continue;
			Unit intruder = null;
			for (Unit u : b.faction.enemy().units) {
				if (u.alive() && u.pos().distanceTo(b.center()) < 24) {
					intruder = u;
					break;
				}
			}
			if (intruder == null) continue;
			if (tick - lastShriek.getOrDefault(b.id, -10000) < 20 * 20) continue;
			lastShriek.put(b.id, tick);
			Fx.sound(level, b.center(), SoundEvents.SCULK_SHRIEKER_SHRIEK, 3f, 1f);
			level.sendParticles(ParticleTypes.SCULK_SOUL, true, true,
					b.center().x, b.center().y + 5, b.center().z, 12, 0.4, 0.6, 0.4, 0.05);
			announce(b.faction, "A Shrieker hears the Hearth nearby", "");
			focusHint(b.faction, intruder.pos());
		}
	}

	// =================================================================== messaging

	public void announce(Faction f, String text, String sound) {
		if (f == null || f.commander == null) return;
		ServerPlayer p = server.getPlayerList().getPlayer(f.commander);
		if (p != null) Net.send(p, new Net.EventPayload("announce", text, sound == null ? "" : sound, 0, 0));
	}

	private static void tell(ServerPlayer p, String kind, String text, double x, double z) {
		if (p != null) Net.send(p, new Net.EventPayload(kind, text, "", x, z));
	}

	public void focusHint(Faction f, Vec3 where) {
		// Reserved for a "jump to alert" key; the client remembers the last alert position.
		if (f == null || f.commander == null) return;
		ServerPlayer p = server.getPlayerList().getPlayer(f.commander);
		if (p != null) Net.send(p, new Net.EventPayload("alert", "", "", where.x, where.z));
	}

	void sendViews() {
		for (Map.Entry<UUID, Side> e : commanders.entrySet()) {
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			if (p == null) continue;
			Net.send(p, new Net.StatePayload(buildView(faction(e.getValue()))));
		}
	}

	public MatchView buildView(Faction f) {
		MatchView v = new MatchView();
		v.arenaMinX = x0;
		v.arenaMinZ = z0;
		v.arenaSize = SIZE;
		v.baseY = baseY;
		v.side = f.side.ordinal();
		v.phase = phase.name();
		v.shards = f.shards;
		// For the Blight, "power made" carries its creep income per minute instead.
		v.powerMade = f.side == Side.BLIGHT ? creepIncomePerMinute() : f.side == Side.NETHER ? 0 : f.powerMade;
		v.powerUsed = f.powerUsed;
		v.night = night;
		v.timeSeconds = playTicks / 20;
		int pop = 0;
		for (Unit u : f.units) pop += u.type.pop;
		v.popUsed = pop;
		v.popCap = Faction.POP_CAP;
		int charge = -1;
		for (Building b : f.buildings) {
			if (b.type.isSuperweapon() && b.complete) charge = Math.max(charge, b.charge * 100 / Building.SUPER_CHARGE_TICKS);
		}
		v.superCharge = charge;
		v.superTicksLeft = superTicksLeft(f);
		v.enemySuperTicksLeft = superTicksLeft(f.enemy());
		v.enemySide = f.enemy() == null ? -1 : f.enemy().side.ordinal();
		v.rainstorms = rainstorms;
		v.powersAgainst = f.powersAgainst;
		v.level = f.level;
		v.levelProgress = f.levelling ? Math.min(1f, f.levelProgress / (Tech.seconds(f.side, f.level + 1) * 20f)) : -1f;
		v.stormSeconds = f.side == Side.BLIGHT && f.level >= Tech.STORM_LEVEL ? Math.max(0, (f.stormReadyAt - tick + 19) / 20) : -1;
		v.charged = chargedCreepers(f);
		v.rainSeconds = f.side == Side.HEARTH && f.level >= Tech.RAIN_LEVEL ? Math.max(0, (f.rainReadyAt - tick + 19) / 20) : -1;
		v.breachSeconds = f.side == Side.NETHER && f.level >= Tech.BREACH_LEVEL ? Math.max(0, (f.breachReadyAt - tick + 19) / 20) : -1;
		v.groundCells = territory.groundCount(f.side);
		v.readyBuilding = f.readyToPlace == null ? "" : f.readyToPlace.name();
		v.buildingInProgress = f.building == null ? "" : f.building.name();
		v.buildingProgress = f.building == null ? 0 : Math.min(1f, f.buildingProgress / (float) (f.building.buildTicks * 2));
		for (Research r : f.research) v.research.add(r.name());
		for (Building b : f.buildings) if (b.researching != null) v.researching.add(b.researching.name());
		for (BuildingType t : BuildingType.values()) if (f.canBuild(t)) v.availableBuildings.add(t.name());
		for (UnitType t : UnitType.values()) if (f.canTrain(t)) v.availableUnits.add(t.name());
		for (UnitType t : UnitType.values()) {
			if (t.side != f.side || !t.trainable()) continue;
			int count = 0;
			float progress = 0;
			for (Building b : f.buildings) {
				for (UnitType q : b.queue) if (q == t) count++;
				if (b.queue.peek() == t) progress = Math.max(progress, b.queueProgress / t.buildTicks);
			}
			if (count > 0) v.unitQueues.add(new MatchView.QueueEntry(t.name(), count, progress));
		}
		for (Unit u : neutral.units) {
			if (u.alive() && vision.canSee(f.side, u.pos().x, u.pos().z)) v.units.add(new MatchView.UnitEntry(u.mob.getId(), u.type.ordinal(), Side.NEUTRAL.ordinal()));
		}
		for (Faction any : factions.values()) {
			for (Unit u : any.units) {
				if (!u.alive()) continue;
				if (any != f && !vision.canSee(f.side, u.pos().x, u.pos().z)) continue; // in the fog
				v.units.add(new MatchView.UnitEntry(u.mob.getId(), u.type.ordinal(), any.side.ordinal()));
			}
			for (Building b : any.buildings) {
				if (b.destroyed || !vision.knowsBuilding(f.side, b)) continue;
				int status = !b.complete ? MatchView.BuildingEntry.STATUS_BUILDING : (b.active && !(b.faction.lowPower() && b.type.power < 0)) ? MatchView.BuildingEntry.STATUS_OK : MatchView.BuildingEntry.STATUS_OFFLINE;
				float qp = b.queue.isEmpty() ? (b.researching != null ? b.researchProgress / b.researching.ticks : 0) : b.queueProgress / b.queue.peek().buildTicks;
				int bcharge = b.type.isSuperweapon() ? b.charge * 100 / Building.SUPER_CHARGE_TICKS : -1;
				v.buildings.add(new MatchView.BuildingEntry(b.id, b.type.ordinal(), any.side.ordinal(), b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ(),
						Math.max(0, Math.round(b.hp)), Math.round(b.maxHp()), b.complete ? 1f : b.placed / (float) Math.max(1, b.template.size()), status,
						b.queue.size() + (b.researching != null ? 1 : 0), qp, bcharge, (b.greedy ? 1 : 0) | (b.gateLocked ? 2 : 0) | (b.relightAt >= 0 ? 4 : 0) | (b.repairing ? 8 : 0)));
			}
		}
		for (Sites.Site s : sites.list) {
			v.sites.add(new MatchView.SiteEntry(s.kind.ordinal(), s.center.getX(), s.center.getY(), s.center.getZ(),
					s.owner == null ? -1 : s.owner.ordinal(), s.capturing == null ? -1 : s.capturing.ordinal(),
					(float) Math.min(1, s.progress / s.kind.seconds), s.contested, s.kind != Sites.Kind.OUTPOST && s.owner == f.side ? sites.giftWait(s) : s.guards.size(), (float) s.kind.radius,
					(s.contacted.contains(f.side) ? MatchView.SiteEntry.TALKED : 0) | (s.provoked.contains(f.side) ? MatchView.SiteEntry.HOSTILE : 0)
							| (s.kind == Sites.Kind.OUTPOST && s.cleared ? MatchView.SiteEntry.RUINED : 0)));
		}
		v.mercs = sites.canHire(f);
		if (v.mercs) {
			v.mercWait = new int[Sites.Band.values().length];
			v.harvesters = f.harvesters();
			v.harvesterRoom = Faction.roomEach(f.side) > 0 && f.side != Side.BLIGHT ? f.harvesterRoom() : 0;
			for (Sites.Band b : Sites.Band.values()) v.mercWait[b.ordinal()] = sites.hireWait(f, b);
		}
		v.speed = speed;
		v.paused = paused;
		v.pauseNote = pauseNote;
		v.waiting = MatchManager.waitingForPlayer();
		v.enemyName = versus && f.enemy() != null ? names.getOrDefault(f.enemy().side, "") : "";
		for (Territory.DarkZone d : territory.darkZones) {
			v.darkZones.add(new MatchView.DarkZoneEntry((float) d.x(), (float) d.z(), (float) d.radius(), Math.max(0, (d.untilTick() - tick) / 20)));
		}
		v.fog = vision.packed(f.side);
		v.fogCells = vision.enabled ? vision.cells() : 0;
		for (StarshardField field : fields) {
			v.fields.add(new MatchView.FieldEntry(field.core.getX(), field.core.getY(), field.core.getZ(), field.ripeCount(), field.crystals.size(), field.isDormant(tick)));
		}
		return v;
	}

	// =================================================================== commander orders

	public Building buildingById(int id) {
		for (Building b : buildings) if (b.id == id && !b.destroyed) return b;
		return null;
	}

	public void handleAction(ServerPlayer player, Faction f, Net.ActionPayload a) {
		if (phase != Phase.PLAYING) return;
		List<Unit> selected = new ArrayList<>();
		for (int id : a.ids()) {
			Unit u = unitById(id);
			if (u != null && u.faction == f) selected.add(u);
		}
		double px = Math.max(x0 + 2, Math.min(x0 + SIZE - 3, a.x()));
		double pz = Math.max(z0 + 2, Math.min(z0 + SIZE - 3, a.z()));
		Vec3 point = new Vec3(px, surfaceY((int) Math.floor(px), (int) Math.floor(pz)), pz);
		boolean order = Unit.HEED && java.util.Set.of("move", "amove", "attack", "stop", "harvest", "board").contains(a.action());
		java.util.Set<Unit> fighting = new java.util.HashSet<>();
		if (order) for (Unit u : selected) if (u.inCombat()) fighting.add(u);
		act(player, f, a, selected, point);
		if (order) for (Unit u : selected) u.heed(fighting.contains(u));
	}

	private void act(ServerPlayer player, Faction f, Net.ActionPayload a, List<Unit> selected, Vec3 point) {
		switch (a.action()) {
			case "move", "amove" -> {
				boolean attack = a.action().equals("amove");
				List<Unit> movers = new ArrayList<>();
				for (Unit u : selected) {
					if (u.type.role == UnitType.Role.HARVESTER && !attack) {
						u.orderMove(point, false);
					} else {
						movers.add(u);
					}
				}
				int cols = (int) Math.ceil(Math.sqrt(movers.size()));
				double spacing = 1.8;
				for (int i = 0; i < movers.size(); i++) {
					int r = i / Math.max(1, cols), c = i % Math.max(1, cols);
					double ox = (c - (cols - 1) / 2.0) * spacing;
					double oz = (r - (cols - 1) / 2.0) * spacing;
					movers.get(i).orderMove(point.add(ox, 0, oz), attack);
				}
			}
			case "attack" -> {
				Unit target = a.target() >= 0 ? unitById(a.target()) : null;
				Building tb = a.building() >= 0 ? buildingById(a.building()) : null;
				for (Unit u : selected) {
					if (tb != null && tb.faction == f) {
						if (u.type.role == UnitType.Role.REPAIRER) u.orderRepair(tb);
						else u.orderMove(tb.approachPoint(u.pos()), false);
					} else if (target != null && target.faction == f) {
						// right-clicking one of our own: medics stay with it and keep it healed or patched up
						if (u == target) continue;
						if (u.isMedic()) u.orderFollow(target);
						else u.orderMove(target.pos(), false);
					} else if (target != null && target.faction != f) {
						u.orderAttack(target);
					} else if (tb != null) {
						u.orderAttack(tb);
					}
				}
			}
			case "stop" -> selected.forEach(Unit::orderStop);
			case "harvest" -> {
				for (Unit u : selected) if (u.type.role == UnitType.Role.HARVESTER) u.orderHarvest();
			}
			case "deploy" -> {
				for (Unit u : selected) if (u.type.role == UnitType.Role.DEPLOYER) deploy(u);
			}
			case "queue_building" -> {
				BuildingType t = BuildingType.byName(a.arg());
				if (t == null || !f.canBuild(t)) return;
				if (f.building != null || f.readyToPlace != null) {
					announce(f, "Already building. Place or cancel the current structure first.", "entity.villager.no");
					return;
				}
				if (f.spend(t.cost)) {
					f.building = t;
					f.buildingProgress = 0;
					announce(f, "Building " + t.displayName, "");
				}
			}
			case "cancel_building" -> {
				BuildingType t = f.building != null ? f.building : f.readyToPlace;
				if (t != null) {
					f.shards += t.cost;
					f.building = null;
					f.readyToPlace = null;
					f.buildingProgress = 0;
					announce(f, "Construction cancelled", "");
				}
			}
			case "place" -> {
				BuildingType t = f.readyToPlace;
				if (t == null) return;
				int cx = (int) Math.floor(a.x()), cz = (int) Math.floor(a.z());
				String err = canPlace(f, t, cx, cz);
				if (err != null) {
					announce(f, "Can't build there: " + err, "entity.villager.no");
					return;
				}
				f.readyToPlace = null;
				place(f, t, cx, cz);
				tell(player, "placed", "", cx, cz);
			}
			case "place_check" -> {
				// the outline under the mouse asks whether its spot would do, so it never shows green where a click is refused
				if (f.readyToPlace == null) return;
				int cx = (int) Math.floor(a.x()), cz = (int) Math.floor(a.z());
				String err = canPlace(f, f.readyToPlace, cx, cz);
				tell(player, "placeable", err == null ? "" : err, cx, cz);
			}
			case "queue_unit" -> {
				UnitType t = UnitType.byName(a.arg());
				if (t == null || !f.canTrain(t)) return;
				int times = Math.max(1, Math.min(5, a.target()));
				for (int i = 0; i < times; i++) {
					if (f.pop() + t.pop > Faction.POP_CAP) {
						announce(f, "Population limit reached", "entity.villager.no");
						return;
					}
					if (!f.hasRoomFor(t)) {
						announce(f, "No room for more: each " + (f.side == Side.HEARTH ? "Depot keeps " : "Bastion Vault keeps ") + Faction.roomEach(f.side) + " " + t.displayName + "s", "entity.villager.no");
						return;
					}
					Building best = null;
					for (Building b : f.buildings) {
						if (b.type == t.producer && b.complete && !b.destroyed && (best == null || b.queue.size() < best.queue.size())) best = b;
					}
					if (best == null || best.queue.size() >= 10) return;
					if (!f.spend(t.cost)) return;
					best.queue.add(t);
				}
			}
			case "cancel_unit" -> {
				UnitType t = UnitType.byName(a.arg());
				if (t == null) return;
				for (Building b : f.buildings) {
					// remove the last queued one of this type; only the one being built loses its progress
					int pos = b.queue.size() - 1;
					Iterator<UnitType> it = b.queue.descendingIterator();
					while (it.hasNext()) {
						if (it.next() == t) {
							it.remove();
							f.shards += t.cost;
							if (pos == 0) b.queueProgress = 0;
							return;
						}
						pos--;
					}
				}
			}
			case "wall" -> {
				String arg = a.arg();
				BuildingType wt = BuildingType.WALL;
				if (arg.startsWith("GATE:")) {
					wt = BuildingType.GATE;
					arg = arg.substring(5);
				} else if (arg.startsWith("WALL:")) {
					arg = arg.substring(5);
				}
				if (!f.canBuild(wt)) return;
				String[] end = arg.split(",");
				if (end.length != 2) return;
				try {
					int x2 = (int) Math.floor(Double.parseDouble(end[0])), z2 = (int) Math.floor(Double.parseDouble(end[1]));
					int n = placeWall(f, wt, (int) Math.floor(a.x()), (int) Math.floor(a.z()), x2, z2);
					if (n == 0) announce(f, "Can't build a " + wt.displayName.toLowerCase() + " there", "entity.villager.no");
				} catch (NumberFormatException ignored) {
				}
			}
			case "load" -> {
				boolean anyShip = false;
				for (Unit ship : selected) {
					if (ship.type.role != UnitType.Role.TRANSPORT) continue;
					anyShip = true;
					int loaded = ship.loadNearby(selected);
					announce(f, loaded > 0 ? loaded + " unit" + (loaded == 1 ? "" : "s") + " boarded" : "Nothing to load: bring infantry within 10 blocks", "");
				}
				if (!anyShip) {
					// only infantry selected: send them to the nearest airship of ours
					Unit ship = null;
					double best = Double.MAX_VALUE;
					for (Unit s : f.units) {
						if (s.type.role != UnitType.Role.TRANSPORT || !s.alive() || selected.isEmpty()) continue;
						double d = s.pos().distanceTo(selected.get(0).pos());
						if (d < best) {
							best = d;
							ship = s;
						}
					}
					if (ship == null) {
						announce(f, "You have no transport to board", "");
					} else {
						int n = 0;
						for (Unit u : selected) {
							if (u.type.canBeLoaded()) {
								u.orderBoard(ship);
								n++;
							}
						}
						announce(f, n > 0 ? n + " unit" + (n == 1 ? "" : "s") + " heading for the transport" : "Only infantry can board", "");
					}
				}
			}
			case "board" -> {
				Unit ship = unitById(a.target());
				if (ship == null || ship.faction != f || ship.type.role != UnitType.Role.TRANSPORT) return;
				int n = 0;
				for (Unit u : selected) {
					if (u.type.canBeLoaded()) {
						u.orderBoard(ship);
						n++;
					}
				}
				if (n == 0) announce(f, "Only infantry can board", "");
			}
			case "unload" -> {
				for (Unit ship : selected) if (ship.type.role == UnitType.Role.TRANSPORT) ship.unload();
			}
			case "toggle_lock" -> {
				Building b = buildingById(a.building());
				if (b != null && b.faction == f && b.type == BuildingType.GATE) {
					b.gateLocked = !b.gateLocked;
					announce(f, b.gateLocked ? "Gate locked: it stays shut for everyone" : "Gate unlocked: it opens for your units", "");
				}
			}
			case "toggle_greedy" -> {
				Building b = buildingById(a.building());
				if (b != null && b.faction == f && b.type == BuildingType.TAP && f.research.contains(Research.GREEDY_ROOTS)) {
					b.greedy = !b.greedy;
					announce(f, b.greedy ? "Greedy Roots: this Tap now drinks unripe crystals" : "Greedy Roots off: drinking ripe crystals only", "");
				}
			}
			case "rally" -> {
				Building b = buildingById(a.building());
				if (b != null && b.faction == f) b.rally = point;
			}
			case "research" -> {
				Building b = buildingById(a.building());
				Research r = Research.byName(a.arg());
				if (b == null || b.faction != f || r == null || r.building != b.type || !b.complete || b.researching != null || f.research.contains(r)) return;
				if (f.level < r.level) {
					announce(f, r.displayName + " needs the " + Tech.name(f.side, r.level) + " level", "entity.villager.no");
					return;
				}
				for (Building o : f.buildings) {
					if (o.researching == r) return; // already under way elsewhere
				}
				if (f.spend(r.cost)) {
					b.researching = r;
					b.researchProgress = 0;
					announce(f, "Researching " + r.displayName, "");
				}
			}
			case "levelup" -> startLevelUp(f);
			case "cancel_levelup" -> cancelLevelUp(f);
			case "relight" -> relight(f, buildingById(a.building()));
			case "rain" -> {
				String err = rainstorm(f, point);
				if (err != null) announce(f, err, "entity.villager.no");
			}
			case "storm" -> {
				String err = stormCall(f, point);
				if (err != null) announce(f, err, "entity.villager.no");
				// only the spot was wrong: it stays ready in the player's hand
				if (err != null && err.startsWith("No creepers")) tell(player, "again", "STORM", point.x, point.z);
			}
			case "breach" -> {
				String err = portalBreach(f, point);
				if (err != null) announce(f, err, "entity.villager.no");
				if (err != null && f.level >= Tech.BREACH_LEVEL && tick >= f.breachReadyAt) tell(player, "again", "BREACH", point.x, point.z);
			}
			case "superweapon" -> {
				if (!fireSuperweapon(f, point)) announce(f, "Superweapon not ready", "entity.villager.no");
			}
			case "repair" -> {
				if (a.building() >= 0) {
					Building b = buildingById(a.building());
					if (b != null && b.faction == f && (b.repairing || b.canRepair())) b.repairing = !b.repairing;
				} else {
					int n = 0;
					for (Building b : f.buildings) {
						if (!b.canRepair()) continue;
						b.repairing = true;
						n++;
					}
					announce(f, n == 0 ? "Nothing needs repair" : "Repairing " + n + " building" + (n == 1 ? "" : "s"), "");
				}
			}
			case "sell" -> {
				Building b = buildingById(a.building());
				if (b != null && b.faction == f && !b.type.isConstructionYard()) {
					f.shards += b.type.cost / 2;
					destroyBuilding(b);
				}
			}
			case "speed" -> {
				try {
					setSpeed(Float.parseFloat(a.arg()));
					if (versus) announce(f.enemy(), names.get(f.side) + " set the game speed to " + speed + "x", "");
				} catch (NumberFormatException ignored) {
				}
			}
			case "pause" -> {
				if (MatchManager.waitingForPlayer()) return; // the pause ends when they're back
				if (versus && paused) announce(f.enemy(), names.get(f.side) + " resumed the game", "");
				setPaused(!paused, versus ? names.get(f.side) + " paused the game" : "");
			}
			case "hire" -> {
				Sites.Band band = null;
				for (Sites.Band x : Sites.Band.values()) if (x.name().equals(a.arg())) band = x;
				String err = band == null ? "Unknown mercenaries" : sites.hire(f, band, a.x() == 0 && a.z() == 0 ? null : point);
				if (err != null) announce(f, err, "");
			}
			default -> {}
		}
	}
}
