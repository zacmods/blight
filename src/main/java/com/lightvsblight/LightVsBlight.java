package com.lightvsblight;

import com.lightvsblight.game.MatchManager;
import com.lightvsblight.game.Sounds;
import com.lightvsblight.game.StarshardBlocks;
import com.lightvsblight.net.Net;

import net.fabricmc.api.ModInitializer;

import net.minecraft.resources.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LightVsBlight implements ModInitializer {
	public static final String MOD_ID = "lightvsblight";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		Sounds.init();
		StarshardBlocks.init();
		Net.registerCommon();
		LvbCommands.register();
		MatchManager.registerEvents();
		LOGGER.info("Light vs. Blight loaded. Start a skirmish with /lvb skirmish hearth (or blight).");
	}
}
