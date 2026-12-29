package com.lightvsblight.game;

/**
 * How a skirmish is set up: chosen on the client's setup screen (or by /lvb skirmish) and fixed for the match.
 * Travels to the server as a short "key=value;..." string.
 */
public record MatchSettings(Side side, Difficulty difficulty, DayLength dayLength, int startShards, boolean fog, Forests forests, float speed,
		Side enemy) {

	/** Older callers: the usual opponent. */
	public MatchSettings(Side side, Difficulty difficulty, DayLength dayLength, int startShards, boolean fog, Forests forests, float speed) {
		this(side, difficulty, dayLength, startShards, fog, forests, speed, side.defaultEnemy());
	}

	/** The two sides of the match, west base first (the lower enum order). */
	public Side[] sides() {
		Side e = enemy == null || enemy == side || enemy == Side.NEUTRAL ? side.defaultEnemy() : enemy;
		return side.ordinal() < e.ordinal() ? new Side[]{side, e} : new Side[]{e, side};
	}

	public Side opponent() {
		return enemy == null || enemy == side || enemy == Side.NEUTRAL ? side.defaultEnemy() : enemy;
	}

	public MatchSettings withEnemy(Side e) {
		return new MatchSettings(side, difficulty, dayLength, startShards, fog, forests, speed, e);
	}

	/**
	 * What the AI gets at each level. Income and speed multiply what the AI side earns and how fast it builds, trains
	 * and researches (the human side is never changed). Waves: the first attack, the size of the first wave, how much
	 * each later wave grows, the cap, and the pause between waves.
	 */
	public enum Difficulty {
		EASY("Easy", 0.7f, 0.75f, 480, 5, 2, 14, 120, false, false),
		// v0.35: the AI plays far better than it did (it beats the old one nine times in ten on equal terms), so it earns less than
		// a person on Normal and Hard. In lab games it matched the old Normal at 60% income and passed the old Hard at 75%. Zac set 70% and 85% (v0.37).
		NORMAL("Normal", 0.7f, 1f, 300, 7, 3, 24, 60, true, true),
		HARD("Hard", 0.85f, 1f, 240, 8, 4, 32, 45, true, true),
		EXPERT("Expert", 1f, 1f, 210, 8, 4, 32, 45, true, true);

		public final String label;
		public final float income;
		public final float speed;
		public final int firstWaveSeconds;
		public final int waveBase;
		public final int waveGrowth;
		public final int waveCap;
		public final int waveGapSeconds;
		/** Builds a superweapon. */
		public final boolean superweapon;
		/** Uses the tricks: airship raids (Hearth) and Greedy Roots on contested fields (Blight). */
		public final boolean tricks;

		/**
		 * The AI's income. Easy has no superweapons, and the Blight misses its own most: on equal terms the Easy Hearth beat
		 * the Easy Blight in 87% of lab games and the Easy Gilded in 70%. So on Easy the other two come down to the Blight.
		 */
		public float incomeFor(Side side) {
			if (this != EASY) return income;
			return side == Side.HEARTH ? Tune.f("easy.hearth", 0.5f) : side == Side.NETHER ? Tune.f("easy.gilded", 0.6f) : income;
		}

		Difficulty(String label, float income, float speed, int firstWaveSeconds, int waveBase, int waveGrowth, int waveCap,
				int waveGapSeconds, boolean superweapon, boolean tricks) {
			this.label = label;
			this.income = income;
			this.speed = speed;
			this.firstWaveSeconds = firstWaveSeconds;
			this.waveBase = waveBase;
			this.waveGrowth = waveGrowth;
			this.waveCap = waveCap;
			this.waveGapSeconds = waveGapSeconds;
			this.superweapon = superweapon;
			this.tricks = tricks;
		}

		public String describe() {
			return switch (this) {
				case EASY -> "The AI earns 30% less (the Gilded 40%, the Hearth 50%), builds 25% slower, attacks first after 8 minutes with small waves every 2 minutes, "
						+ "and never builds a superweapon, flies airship raids, uses Greedy Roots, takes outposts or hires mercenaries.";
				case NORMAL -> "The AI earns 30% less than you. It leaves you 5 minutes to build up, then saves up an army and attacks when it thinks it can win.";
				case HARD -> "The AI earns 15% less than you and first attacks after 4 minutes.";
				case EXPERT -> "The AI plays on equal terms: the same income as you. First attack after 3.5 minutes.";
			};
		}
	}

	/** How fast the match's day/night clock runs (vanilla is about 10 minutes of day and 8 of night). */
	public enum DayLength {
		SHORT("Short", 2.0, "About 5 minutes of day and 4 of night."),
		NORMAL("Normal", 1.0, "About 10 minutes of day and 8 of night, as in vanilla."),
		LONG("Long", 2.0 / 3.0, "About 15 minutes of day and 12 of night.");

		public final String label;
		/** Clock ticks per game tick. */
		public final double rate;
		public final String description;

		DayLength(String label, double rate, String description) {
			this.label = label;
			this.rate = rate;
			this.description = description;
		}
	}

	/**
	 * How much of the battlefield's forest is left standing. Trees block the view from above and the units' paths, so
	 * by default most are felled when the battlefield is made (the arena is a far-off patch of its own, never your world).
	 */
	public enum Forests {
		THINNED("Thinned", 0.65, "About a third of the trees are left, none around bases, fields and sites, and no bushes or low branches."),
		NATURAL("Natural", 0, "Forests as Minecraft made them, without the bamboo: dense woods are slow going and hide units."),
		CLEARED("Cleared", 1, "Every tree and huge mushroom is felled: open ground everywhere.");

		public final String label;
		/** Share of trees felled. */
		public final double felled;
		public final String description;

		Forests(String label, double felled, String description) {
			this.label = label;
			this.felled = felled;
			this.description = description;
		}
	}

	public static final int[] SHARD_CHOICES = {1000, 2000, 5000};

	/** Game speed: 0.5x to 2x of normal, in quarter steps (Minecraft's tick rate, so everything speeds up together). */
	public static final float SPEED_MIN = 0.5f, SPEED_MAX = 2.0f;

	public static float snapSpeed(double s) {
		return (float) Math.max(SPEED_MIN, Math.min(SPEED_MAX, Math.round(s * 4) / 4.0));
	}

	public MatchSettings withSpeed(float s) {
		return new MatchSettings(side, difficulty, dayLength, startShards, fog, forests, snapSpeed(s), enemy);
	}

	public static MatchSettings defaults(Side side) {
		return new MatchSettings(side, Difficulty.NORMAL, DayLength.NORMAL, 2000, true, Forests.THINNED, 1f);
	}

	public MatchSettings withSide(Side s) {
		return new MatchSettings(s, difficulty, dayLength, startShards, fog, forests, speed, enemy == s ? s.defaultEnemy() : enemy);
	}

	public String encode() {
		return "side=" + side.name() + ";difficulty=" + difficulty.name() + ";day=" + dayLength.name() + ";shards=" + startShards
				+ ";fog=" + fog + ";forests=" + forests.name() + ";speed=" + speed + ";enemy=" + opponent().name();
	}

	/** Reads an encoded string; anything missing or unknown keeps its default. */
	public static MatchSettings decode(String s) {
		MatchSettings d = defaults(Side.HEARTH);
		Side side = d.side;
		Difficulty diff = d.difficulty;
		DayLength day = d.dayLength;
		int shards = d.startShards;
		boolean fog = d.fog;
		Forests forests = d.forests;
		float speed = d.speed;
		Side enemy = null;
		for (String part : s.split(";")) {
			int eq = part.indexOf('=');
			if (eq < 0) continue;
			String k = part.substring(0, eq).trim(), v = part.substring(eq + 1).trim();
			try {
				switch (k) {
					case "side" -> {
						Side found = Side.byName(v);
						if (found != null) side = found;
					}
					case "difficulty" -> diff = Difficulty.valueOf(v.toUpperCase(java.util.Locale.ROOT));
					case "day" -> day = DayLength.valueOf(v.toUpperCase(java.util.Locale.ROOT));
					case "shards" -> shards = Math.max(0, Math.min(100_000, Integer.parseInt(v)));
					case "fog" -> fog = Boolean.parseBoolean(v);
					case "forests" -> forests = Forests.valueOf(v.toUpperCase(java.util.Locale.ROOT));
					case "speed" -> speed = snapSpeed(Float.parseFloat(v));
					case "enemy" -> enemy = Side.byName(v);
					default -> {}
				}
			} catch (IllegalArgumentException ignored) {
			}
		}
		if (enemy == null || enemy == side) enemy = side.defaultEnemy();
		return new MatchSettings(side, diff, day, shards, fog, forests, speed, enemy);
	}

	/** The settings of the battlefield alone (a match between two players has no AI). */
	public String mapSummary() {
		return dayLength.label.toLowerCase(java.util.Locale.ROOT) + " days, " + startShards + " Starshard, fog " + (fog ? "on" : "off") + ", "
				+ forests.label.toLowerCase(java.util.Locale.ROOT) + " forests, speed " + speed + "x";
	}

	/** One line for logs and the start announcement. */
	public String summary() {
		return side.displayName + " vs " + opponent().displayName + ", " + difficulty.label + " AI, " + dayLength.label.toLowerCase(java.util.Locale.ROOT) + " days, " + startShards + " Starshard, fog "
				+ (fog ? "on" : "off") + ", " + forests.label.toLowerCase(java.util.Locale.ROOT) + " forests, speed " + speed + "x";
	}
}
