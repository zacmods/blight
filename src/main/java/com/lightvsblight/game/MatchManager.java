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

	public static Match current() {
		return current;
	}

	public static void registerEvents() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (current == null) return;
			try {
				current.tick();
			} catch (Throwable t) {
				LightVsBlight.LOGGER.error("Light vs. Blight match crashed; ending it", t);
				finish(server);
				return;
			}
			if (current != null && current.phase == Match.Phase.DONE) finish(server);
		});

		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			if (current != null) finish(server);
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.getPlayer();
			boolean inMatch = current != null && current.commanders.containsKey(player.getUUID());
			if (!inMatch) restore(server, player);
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			if (current == null) return;
			ServerPlayer player = handler.getPlayer();
			if (current.commanders.containsKey(player.getUUID())) {
				// Their return trip is saved on disk; they'll be sent home when they log back in.
				current.commanders.remove(player.getUUID());
				if (current.commanders.isEmpty()) {
					current.cleanup();
					current = null;
				}
			}
		});

		ServerLivingEntityEvents.MOB_CONVERSION.register((previous, converted, params) -> {
			if (current != null) current.onConversion(previous, converted);
		});
	}

	// ------------------------------------------------------------ starting and ending

	public static String start(ServerPlayer player, Side side) {
		MinecraftServer server = player.level().getServer();
		if (current != null) return "A match is already running. Use /lvb leave to end it.";
		ServerLevel arena = server.getLevel(ARENA);
		if (arena == null) return "The arena dimension is missing. Is the mod's data pack enabled?";
		if (player.level().dimension().equals(ARENA)) return "You're already in the arena. Use /lvb leave first.";

		int[] origin = findArenaOrigin(arena, RandomSource.create());
		Match match = new Match(server, arena, origin[0], origin[1]);
		match.commanders.put(player.getUUID(), side);
		match.faction(side).commander = player.getUUID();
		current = match;

		saveRestore(server, player);
		Vec3 c = match.center();
		player.teleport(new TeleportTransition(arena, new Vec3(c.x, 200, c.z), Vec3.ZERO, 0f, 60f, TeleportTransition.DO_NOTHING));
		player.setGameMode(GameType.SPECTATOR);
		match.beginPreparing();
		Net.send(player, new Net.EventPayload("start", side.name(), "", c.x, c.z));
		return null;
	}

	/** Ends the match (if any) for everyone and sends commanders home. */
	public static void finish(MinecraftServer server) {
		Match m = current;
		current = null;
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
			finish(player.level().getServer());
		} else {
			restore(player.level().getServer(), player);
		}
	}

	public static void handleAction(ServerPlayer player, Net.ActionPayload payload) {
		Match m = current;
		if (m == null) return;
		Side side = m.commanders.get(player.getUUID());
		if (side == null) return;
		if (payload.action().equals("leave")) {
			finish(player.level().getServer());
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
				if (score > bestScore) {
					bestScore = score;
					bestX = ox;
					bestZ = oz;
				}
				if (landFrac >= 0.95 && std < 7) break;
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
				p.store(w, "Light vs. Blight: where to send commanders back to");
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
