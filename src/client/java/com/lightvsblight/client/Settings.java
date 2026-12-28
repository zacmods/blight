package com.lightvsblight.client;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import com.lightvsblight.LightVsBlight;

import net.fabricmc.loader.api.FabricLoader;

/** The player's own settings, kept on their computer in config/lightvsblight-client.properties. */
public final class Settings {
	private Settings() {}

	public enum Music {
		SOUNDTRACK("Shardfall soundtrack"),
		MINECRAFT("Minecraft's music"),
		OFF("No music");

		public final String label;

		Music(String label) {
			this.label = label;
		}

		public Music next(int dir) {
			Music[] all = values();
			return all[Math.floorMod(ordinal() + dir, all.length)];
		}
	}

	/** What plays during a match. Outside matches the mod never touches the music. */
	public static Music music = Music.SOUNDTRACK;
	/** The battle layer of the layered tracks fades in when fighting breaks out near your units. */
	public static boolean battleMusic = true;
	/** Short music cues: match start, victory, defeat, nightfall, daybreak, superweapons, base under attack. */
	public static boolean stingers = true;
	/** The name of each new song shows for a few seconds. */
	public static boolean songNames = true;
	/** The last skirmish setup (side, AI difficulty, day length, starting Starshard, fog), in MatchSettings' wire format. */
	public static String skirmish = com.lightvsblight.game.MatchSettings.defaults(com.lightvsblight.game.Side.HEARTH).encode();

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("lightvsblight-client.properties");
	}

	public static void load() {
		Path f = file();
		if (!Files.exists(f)) return;
		Properties p = new Properties();
		try (Reader r = Files.newBufferedReader(f)) {
			p.load(r);
		} catch (Exception e) {
			LightVsBlight.LOGGER.warn("Could not read {}", f, e);
			return;
		}
		try {
			music = Music.valueOf(p.getProperty("music", music.name()));
		} catch (IllegalArgumentException ignored) {
		}
		battleMusic = Boolean.parseBoolean(p.getProperty("battleMusic", "true"));
		stingers = Boolean.parseBoolean(p.getProperty("stingers", "true"));
		songNames = Boolean.parseBoolean(p.getProperty("songNames", "true"));
		skirmish = p.getProperty("skirmish", skirmish);
	}

	public static void save() {
		Properties p = new Properties();
		p.setProperty("music", music.name());
		p.setProperty("battleMusic", Boolean.toString(battleMusic));
		p.setProperty("stingers", Boolean.toString(stingers));
		p.setProperty("songNames", Boolean.toString(songNames));
		p.setProperty("skirmish", skirmish);
		try {
			Files.createDirectories(file().getParent());
			try (Writer w = Files.newBufferedWriter(file())) {
				p.store(w, "Shardfall client settings (music: SOUNDTRACK, MINECRAFT or OFF)");
			}
		} catch (Exception e) {
			LightVsBlight.LOGGER.warn("Could not save {}", file(), e);
		}
	}
}
