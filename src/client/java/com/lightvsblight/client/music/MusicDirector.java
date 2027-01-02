package com.lightvsblight.client.music;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;

import com.lightvsblight.LightVsBlight;
import com.lightvsblight.client.ClientMatch;
import com.lightvsblight.client.Settings;
import com.lightvsblight.game.Side;
import com.lightvsblight.net.MatchView;

import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Plays the Shardfall soundtrack during a match. The music itself lives in the optional "Shardfall
 * Music" download, which adds the lightvsblight:music.* sound events; without it (or with the setting on Minecraft's
 * music) the mod leaves Minecraft's own music alone.
 *
 * Rules: tracks shuffle with no repeats until the pool is used up; at nightfall and daybreak the current track
 * finishes and the next one comes from the night or day pool. Layered tracks fade their battle layer in when fighting
 * breaks out near your units. The first superweapon charge of the match (yours or the enemy's) gets Countdown, timed so
 * its last hit lands when the weapon is ready; it plays once per match, and later charges only get the cues. Stingers mark the start and the end of a match, and short cues (nightfall, daybreak,
 * superweapon ready, enemy superweapon, base under attack) play on top of the music, which dips under them.
 */
public final class MusicDirector {
	private MusicDirector() {}

	/** A track, and (for layered tracks) the battle layer that plays in sync with it. */
	private record Track(String id, String battleLayer) {}

	private static final List<Track> DAY = List.of(
			new Track("sculkwake", "sculkwake_battle"),
			new Track("kiln", "kiln_battle"), new Track("mycelium", "mycelium_battle"),
			new Track("iron_rain", null), new Track("cold_front", null),
			new Track("ironworks", null), new Track("foundry", null), new Track("lantern_line", null),
			new Track("watchfire", null), new Track("plowshare", null), new Track("gatehouse", null),
			new Track("hollow_heart", null), new Track("dust_roads", null), new Track("rot_engine", null),
			new Track("creeping", null),
			new Track("copper_groove", null), new Track("briefing", null), new Track("supply_line", null),
			new Track("breach", null), new Track("dead_reckoning", null), new Track("last_stand", null),
			// the Nether
			new Track("weight", null), new Track("pyre", null), new Track("signal", null), new Track("rite", null),
			new Track("brimstone", null), new Track("bastion", null), new Track("molten", "molten_battle"),
			new Track("tusk", null), new Track("lava_sea", null), new Track("warpath", null), new Track("banner", null),
			new Track("basalt", null),
			// batch 13 (music 1.3.0)
			new Track("shardfall", null), new Track("fault_line", null), new Track("hold_the_line", null),
			new Track("attrition", null), new Track("beacon", null), new Track("windmill", null),
			new Track("taproot", null), new Track("shrieker", null));
	private static final List<Track> NIGHT = List.of(
			new Track("night_watch", null), new Track("deep_dark", null), new Track("lamplight", null),
			new Track("embers", null), new Track("hollow_moon", null), new Track("sentry", null), new Track("ashfall", null),
			new Track("low_fire", null), new Track("soul_valley", null), new Track("wail", null), new Track("turning", null),
			new Track("fog_of_war", null));
	/** The first track of a match comes from here. */
	private static final List<String> OPENING = List.of("briefing", "dead_reckoning");
	/** Countdown comes as a full 4-minute version and shorter tails, for when a charge is already under way. */
	private static final int[] COUNTDOWN_SECONDS = {240, 180, 120, 60};

	private static final Random RANDOM = new Random();
	private static int tick;
	private static boolean installed;
	private static int checkedAt = Integer.MIN_VALUE / 2;

	private static MusicInstance track;
	private static MusicInstance battle;
	private static MusicInstance countdown;
	private static MusicInstance stinger;
	private static MusicInstance cue;
	private static int lastAttackCue = -100000;
	private static Boolean lastNight;
	private static int lastSuperCharge = -1;
	private static int lastEnemyLeft = -1;
	private static boolean enemySeen;
	private static int lastPowers = -1;
	private static final int[] countdownEndedAt = {-100000, -100000};
	private static String pendingStinger;
	private static int pendingStingerAt;
	private static int nextStartAt = -1;
	private static boolean opening;
	private static boolean ended;
	private static int battleUntil = -1;
	private static boolean loggedMode;

	private static final Deque<Track> dayBag = new ArrayDeque<>();
	private static final Deque<Track> nightBag = new ArrayDeque<>();
	private static String lastId = "";

	/** Countdown plays once per match (Zac: back to back for both sides, and again after each recharge, was too much).
	 *  Set when it starts, so a charge that stalls or a second superweapon never brings it back. */
	private static boolean countdownUsed;
	private static int pendingSide = -1;
	private static int pendingSeconds;
	private static int cdSide = -1;
	private static int cdSeconds;
	private static int cdLastLeft;
	private static int cdLastChange;

	private static String songTitle = "";
	private static long songAt;
	/** How long the name of a new song stays up, in milliseconds (the last part of it fading). */
	public static final long SONG_MS = 5000;

	/** Shows a track's name for a few seconds: "iron_rain" is Iron Rain, "countdown_120" Countdown, "fog_of_war" Fog of War. */
	public static void announceSong(String id) {
		StringBuilder t = new StringBuilder();
		for (String w : id.split("_")) {
			if (w.isEmpty() || Character.isDigit(w.charAt(0))) continue;
			if (t.length() > 0) t.append(' ');
			boolean small = t.length() > 0 && (w.equals("of") || w.equals("the") || w.equals("and"));
			t.append(small ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1));
		}
		songTitle = t.toString();
		songAt = System.currentTimeMillis();
	}

	/** The song that just came on, or "" when its name has been up long enough. */
	public static String newSong() {
		return songAge() < SONG_MS ? songTitle : "";
	}

	public static long songAge() {
		return System.currentTimeMillis() - songAt;
	}

	static Identifier id(String name) {
		return LightVsBlight.id("music." + name);
	}

	/** True when the music download is installed (its sound events are loaded). */
	public static boolean installed() {
		if (tick - checkedAt > 100) {
			checkedAt = tick;
			installed = Minecraft.getInstance().getSoundManager().getSoundEvent(id("ironworks")) != null;
		}
		return installed;
	}

	public static boolean soundtrackOn() {
		return ClientMatch.active && Settings.music == Settings.Music.SOUNDTRACK && installed();
	}

	/** Minecraft's own music is held back during a match unless the player chose it (or has no soundtrack). */
	public static boolean suppressVanilla() {
		return ClientMatch.active && (Settings.music == Settings.Music.OFF || soundtrackOn());
	}

	// ------------------------------------------------------------------ match events

	public static void onMatchStart() {
		stopAll(20);
		resetMatchState();
		checkedAt = Integer.MIN_VALUE / 2;
		LightVsBlight.LOGGER.info("LVB MUSIC: match start, setting {}, soundtrack {}", Settings.music,
				installed() ? "installed" : "not installed");
		loggedMode = true;
		if (!soundtrackOn()) return;
		opening = true;
		if (Settings.stingers) {
			stinger = play(factionVersion("stinger_start"), 1f);
			nextStartAt = tick + 160; // the first track fades in as the stinger rings out
		} else {
			nextStartAt = tick + 20;
		}
	}

	/** Returns true when a victory/defeat stinger will play (so the caller can skip its own end sound). */
	public static boolean onEnd(boolean won) {
		ended = true;
		fade(track, 30);
		fade(battle, 30);
		fade(countdown, 30);
		track = null;
		battle = null;
		countdown = null;
		if (soundtrackOn() && Settings.stingers) {
			pendingStinger = factionVersion(won ? "stinger_victory" : "stinger_defeat");
			pendingStingerAt = tick + 20;
			return true;
		}
		return false;
	}

	public static void onAlert() {
		battleUntil = Math.max(battleUntil, tick + 20 * 30);
		if (!ended && tick - lastAttackCue > 20 * 30) {
			lastAttackCue = tick;
			playCue("under_attack");
		}
	}

	/** A short cue on top of the music (the music dips under it). Skipped if one is already playing. */
	private static void playCue(String name) {
		if (!soundtrackOn() || !Settings.stingers || ended) return;
		if (alive(Minecraft.getInstance(), cue)) return;
		cue = play("cue_" + name, 1f);
	}

	/** The suffix of a faction's own sounds (the Gilded's keep the old "_nether"). */
	private static String suffix(Side s) {
		return s == Side.HEARTH ? "_hearth" : s == Side.BLIGHT ? "_blight" : s == Side.NETHER ? "_nether" : "";
	}

	/** Your faction's own version of a stinger (stinger_start_hearth ...) when the music download has it; otherwise the
	 *  shared one, so an older download still works. */
	private static String factionVersion(String name) {
		String n = name + suffix(ClientMatch.side);
		return Minecraft.getInstance().getSoundManager().getSoundEvent(id(n)) != null ? n : name;
	}

	/** The cue named after a side's superweapon: the Beacon Lance, the Eclipse, the Wither. */
	private static String superCue(Side s, boolean enemy) {
		String w = s == Side.HEARTH ? "lance" : s == Side.BLIGHT ? "eclipse" : s == Side.NETHER ? "wither" : null;
		if (w == null) return enemy ? "enemy_superweapon" : "superweapon_ready";
		return enemy ? cueOr("enemy_" + w, "enemy_superweapon") : cueOr(w + "_ready", "superweapon_ready");
	}

	/** The warning a side hears when an enemy power hits it (the Gilded's is the Rainstorm cue). */
	private static String powerCue(Side s) {
		return s == Side.NETHER ? cueOr("rainstorm", "under_attack") : cueOr("power" + suffix(s), "under_attack");
	}

	/** A cue, or its replacement when the download has it (the Wither's cues), falling back to the shared cue. */
	private static String cueOr(String special, String shared) {
		return Minecraft.getInstance().getSoundManager().getSoundEvent(id("cue_" + special)) != null ? special : shared;
	}

	/** Nightfall, daybreak, the superweapon moments and enemy powers, read off the match view. */
	private static void watchMoments(MatchView v) {
		boolean nether = ClientMatch.side == Side.NETHER;
		// the Nether ignores day and night, so a Nether player gets no nightfall/daybreak cue
		if (lastNight != null && v.night != lastNight && !nether) playCue(v.night ? "nightfall" : "daybreak");
		lastNight = v.night;
		// an enemy power hit you (Rainstorm, Portal Breach, Storm Call seen): your faction's warning
		if (lastPowers >= 0 && v.powersAgainst > lastPowers) playCue(powerCue(ClientMatch.side));
		lastPowers = v.powersAgainst;
		// your superweapon became ready (the Countdown's own final hit covers the first time): its own cue
		if (lastSuperCharge >= 0 && lastSuperCharge < 100 && v.superCharge >= 100 && tick - countdownEndedAt[0] > 200) {
			playCue(superCue(ClientMatch.side, false));
		}
		lastSuperCharge = v.superCharge;
		// the enemy's superweapon: when it's first known to be charging, and when it comes ready
		int e = v.enemySuperTicksLeft;
		String enemyCue = superCue(v.enemySide >= 0 && v.enemySide < Side.values().length ? Side.values()[v.enemySide] : null, true);
		if (e >= 0 && !enemySeen) {
			enemySeen = true;
			playCue(enemyCue);
		} else if (lastEnemyLeft >= 0 && lastEnemyLeft <= 60 && e < 0 && tick - countdownEndedAt[1] > 200) {
			playCue(enemyCue);
		}
		lastEnemyLeft = e;
	}

	public static void onClosed() {
		stopAll(40);
		resetMatchState();
	}

	private static void resetMatchState() {
		songTitle = "";
		ended = false;
		opening = false;
		nextStartAt = -1;
		battleUntil = -1;
		pendingStinger = null;
		pendingSide = -1;
		cdSide = -1;
		countdownUsed = false;
		lastNight = null;
		lastSuperCharge = -1;
		lastEnemyLeft = -1;
		enemySeen = false;
		lastPowers = -1;
		countdownEndedAt[0] = -100000;
		countdownEndedAt[1] = -100000;
	}

	// ------------------------------------------------------------------ every client tick (not while paused)

	public static void tick(Minecraft mc) {
		tick++;
		if (!soundtrackOn()) {
			if (track != null || battle != null || countdown != null || stinger != null || cue != null) stopAll(40);
			return;
		}
		if (!loggedMode) {
			LightVsBlight.LOGGER.info("LVB MUSIC: soundtrack on");
			loggedMode = true;
		}
		if (pendingStinger != null && tick >= pendingStingerAt) {
			stinger = play(pendingStinger, 1f);
			pendingStinger = null;
		}
		if (ended) return;
		MatchView v = ClientMatch.view;
		if (v == null) return;

		watchMoments(v);
		boolean ducked = alive(mc, cue);
		for (MusicInstance m : new MusicInstance[]{track, battle, countdown}) {
			if (m != null) m.duck(ducked);
		}

		if (tick % 20 == 0 && fighting(mc, v)) battleUntil = Math.max(battleUntil, tick + 20 * 8);
		boolean fight = Settings.battleMusic && tick < battleUntil;
		if (alive(mc, battle)) battle.fadeTo(fight ? 1f : 0f, fight ? 40 : 160);

		if (tickCountdown(mc, v)) return;

		if (alive(mc, track)) return;
		if (track != null) {
			track = null;
			fade(battle, 20);
			battle = null;
			nextStartAt = tick + 40;
		}
		if (nextStartAt < 0) nextStartAt = tick + 20;
		if (tick >= nextStartAt) startNext(v.night, fight);
	}

	private static void startNext(boolean night, boolean fight) {
		Track t;
		if (opening) {
			opening = false;
			String o = OPENING.get(RANDOM.nextInt(OPENING.size()));
			if (dayBag.isEmpty()) refill(dayBag, DAY);
			t = DAY.stream().filter(x -> x.id().equals(o)).findFirst().orElse(DAY.get(0));
			dayBag.removeIf(x -> x.id().equals(o));
		} else {
			t = draw(night ? nightBag : dayBag, night ? NIGHT : DAY);
		}
		track = play(t.id(), 0f);
		if (track == null) {
			nextStartAt = tick + 20 * 30; // try again later rather than hammering the sound engine
			return;
		}
		track.fadeTo(1f, 30);
		announceSong(t.id());
		if (t.battleLayer() != null) {
			battle = play(t.battleLayer(), 0f);
			if (battle != null) battle.fadeTo(fight ? 1f : 0f, 40);
		}
		lastId = t.id();
		nextStartAt = -1;
	}

	private static Track draw(Deque<Track> bag, List<Track> all) {
		if (bag.isEmpty()) refill(bag, all);
		return bag.poll();
	}

	private static void refill(Deque<Track> bag, List<Track> all) {
		// only tracks the installed music download has (an older download lacks the newer tracks)
		SoundManager sm = Minecraft.getInstance().getSoundManager();
		List<Track> l = new ArrayList<>();
		for (Track t : all) {
			if (sm.getSoundEvent(id(t.id())) != null) l.add(t);
		}
		if (l.isEmpty()) l.addAll(all);
		Collections.shuffle(l, RANDOM);
		if (l.size() > 1 && l.get(0).id().equals(lastId)) Collections.swap(l, 0, l.size() - 1);
		bag.addAll(l);
	}

	// ------------------------------------------------------------------ superweapon countdown

	/** Returns true while Countdown owns the music. */
	private static boolean tickCountdown(Minecraft mc, MatchView v) {
		int[] left = {v.superTicksLeft, v.enemySuperTicksLeft};
		if (cdSide >= 0) {
			int r = left[cdSide];
			if (r != cdLastLeft) {
				cdLastLeft = r;
				cdLastChange = tick;
			}
			int elapsed = tick - (countdown == null ? tick : countdown.startTick);
			boolean nearEnd = elapsed > cdSeconds * 20 - 200;
			boolean stalled = r > 0 && tick - cdLastChange > 60; // lost power: the charge stopped
			if ((r < 0 && !nearEnd) || stalled) {
				LightVsBlight.LOGGER.info("LVB MUSIC: countdown stands down ({})", stalled ? "charge stalled" : "superweapon gone");
				fade(countdown, 80);
				countdown = null;
				cdSide = -1;
				nextStartAt = tick + 100;
				return false;
			}
			if (!alive(mc, countdown)) {
				if (nearEnd) countdownEndedAt[cdSide] = tick;
				countdown = null;
				cdSide = -1;
				nextStartAt = tick + 60;
				return false;
			}
			return true;
		}
		if (countdownUsed) return false;
		if (pendingSide >= 0 && left[pendingSide] < 0) pendingSide = -1;
		if (pendingSide < 0) {
			for (int s = 0; s < 2 && pendingSide < 0; s++) {   // your own superweapon first, when both charge
				if (left[s] < 0) continue;
				for (int secs : COUNTDOWN_SECONDS) {
					if (secs * 20 <= left[s] + 10) {
						pendingSide = s;
						pendingSeconds = secs;
						break;
					}
				}
			}
		}
		if (pendingSide >= 0 && left[pendingSide] <= pendingSeconds * 20) {
			fade(track, 60);
			fade(battle, 60);
			track = null;
			battle = null;
			countdown = play("countdown_" + pendingSeconds, 1f);
			countdownUsed = true;
			if (countdown == null) {
				pendingSide = -1;
				return false;
			}
			announceSong("countdown");
			cdSide = pendingSide;
			cdSeconds = pendingSeconds;
			cdLastLeft = left[pendingSide];
			cdLastChange = tick;
			pendingSide = -1;
			LightVsBlight.LOGGER.info("LVB MUSIC: countdown ({} s) for the {} superweapon", cdSeconds, cdSide == 0 ? "own" : "enemy");
			return true;
		}
		return false;
	}

	// ------------------------------------------------------------------ helpers

	/** Fighting near you: an enemy unit within 14 blocks of one of your units or buildings. */
	private static boolean fighting(Minecraft mc, MatchView v) {
		if (mc.level == null) return false;
		List<Vec3> mine = new ArrayList<>();
		List<Vec3> theirs = new ArrayList<>();
		for (MatchView.UnitEntry u : v.units) {
			Entity e = mc.level.getEntity(u.entityId());
			if (e == null) continue;
			(ClientMatch.mine(u.side()) ? mine : theirs).add(e.position());
		}
		if (theirs.isEmpty()) return false;
		for (MatchView.BuildingEntry b : v.buildings) {
			if (ClientMatch.mine(b.side())) mine.add(new Vec3(b.centerX(), b.minY(), b.centerZ()));
		}
		for (Vec3 a : theirs) {
			for (Vec3 b : mine) {
				double dx = a.x - b.x, dz = a.z - b.z;
				if (dx * dx + dz * dz < 14 * 14) return true;
			}
		}
		return false;
	}

	private static MusicInstance play(String name, float startVolume) {
		SoundManager sm = Minecraft.getInstance().getSoundManager();
		MusicInstance m = new MusicInstance(name, SoundEvent.createVariableRangeEvent(id(name)), startVolume, tick);
		Object result = sm.play(m);
		if (String.valueOf(result).contains("NOT")) {
			LightVsBlight.LOGGER.warn("LVB MUSIC: could not start {} ({})", name, result);
			return null;
		}
		LightVsBlight.LOGGER.info("LVB MUSIC: playing {}", name);
		return m;
	}

	private static boolean alive(Minecraft mc, MusicInstance m) {
		if (m == null || m.isStopped()) return false;
		return mc.getSoundManager().isActive(m) || tick - m.startTick < 40;
	}

	private static void fade(MusicInstance m, int ticks) {
		if (m != null) m.fadeOutAndStop(ticks);
	}

	private static void stopAll(int ticks) {
		fade(track, ticks);
		fade(battle, ticks);
		fade(countdown, ticks);
		fade(stinger, ticks);
		fade(cue, ticks);
		cue = null;
		track = null;
		battle = null;
		countdown = null;
		stinger = null;
		pendingStinger = null;
		cdSide = -1;
		pendingSide = -1;
	}
}
