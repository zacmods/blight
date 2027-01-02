package com.lightvsblight.client;

import com.lightvsblight.client.music.MusicDirector;
import com.lightvsblight.game.Side;
import com.lightvsblight.net.Net;
import com.mojang.blaze3d.platform.InputConstants;

import org.lwjgl.sdl.SDLScancode;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.Vec3;

public class LightVsBlightClient implements ClientModInitializer {
	public static final KeyMapping OPEN_COMMANDER = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.lightvsblight.commander", InputConstants.Type.KEYBOARD, SDLScancode.SDL_SCANCODE_K, KeyMapping.Category.MISC));

	@Override
	public void onInitializeClient() {
		Settings.load();
		ClientPlayNetworking.registerGlobalReceiver(Net.StatePayload.TYPE, (payload, context) -> {
			ClientMatch.view = payload.view();
			ClientMatch.side = Side.values()[payload.view().side];
			ClientMatch.active = true;
		});

		ClientPlayNetworking.registerGlobalReceiver(Net.EventPayload.TYPE, (payload, context) -> {
			Minecraft mc = context.client();
			switch (payload.kind()) {
				case "start" -> {
					ClientMatch.reset();
					ClientMatch.active = true;
					Side s = Side.byName(payload.text());
					if (s != null) ClientMatch.side = s;
					CommanderCamera.focus(payload.x(), payload.z());
					CommanderCamera.height = 40;
					CommanderCamera.yawIndex = 0;
					ClientMatch.announce("You are the " + ClientMatch.side.displayName);
					mc.gui.setScreen(new CommanderScreen());
					MusicDirector.onMatchStart();
				}
				case "setup" -> {
					if (!ClientMatch.active) mc.gui.setScreen(new SkirmishScreen());
				}
				case "versus" -> {
					if (ClientMatch.active) return;
					SkirmishScreen s = new SkirmishScreen();
					mc.gui.setScreen(s);
					s.versus();
				}
				case "lobby" -> {
					boolean was = ClientLobby.mine();
					ClientLobby.update(payload.text());
					if (ClientLobby.mine() && !was && !ClientMatch.active && !(mc.gui.screen() instanceof LobbyScreen)) mc.gui.setScreen(new LobbyScreen());
					else if (!ClientLobby.exists() && mc.gui.screen() instanceof LobbyScreen) mc.gui.setScreen(null);
				}
				case "notice" -> {
					if (mc.gui.screen() instanceof SkirmishScreen s) s.message = payload.text();
				}
				case "preparing" -> {
					if (mc.gui.screen() instanceof SkirmishScreen) mc.gui.setScreen(null);
				}
				case "focus" -> {
					CommanderCamera.focus(payload.x(), payload.z());
					CommanderCamera.height = 30;
				}
				case "placed" -> {
					if (mc.gui.screen() instanceof CommanderScreen s) s.placed();
				}
				case "placeable" -> {
					if (mc.gui.screen() instanceof CommanderScreen s) s.placeable((int) payload.x(), (int) payload.z(), payload.text());
				}
				case "again" -> {
					if (mc.gui.screen() instanceof CommanderScreen s) s.again(payload.text());
				}
				case "alert" -> {
					ClientMatch.lastAlert = new Vec3(payload.x(), 0, payload.z());
					MusicDirector.onAlert();
				}
				case "announce" -> {
					ClientMatch.announce(payload.text());
					playSound(payload.sound());
				}
				case "end" -> {
					ClientMatch.endText = payload.text();
					ClientMatch.endShownAt = System.currentTimeMillis();
					// the soundtrack's victory/defeat stinger replaces the plain end sound
					if (!MusicDirector.onEnd("VICTORY".equals(payload.text()))) playSound(payload.sound());
				}
				case "closed" -> {
					MusicDirector.onClosed();
					CanopyHider.restoreAll();
					ClientMatch.reset();
					if (mc.gui.screen() instanceof CommanderScreen) mc.gui.setScreen(null);
				}
				default -> {}
			}
		});

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			ClientShots.tick(mc);
			if (VersusTest.ON) VersusTest.tick(mc);
			if (SpeedTest.ON) SpeedTest.tick(mc);
			if (!mc.isPaused()) MusicDirector.tick(mc);
			while (OPEN_COMMANDER.consumeClick()) {
				if (ClientMatch.active && !(mc.gui.screen() instanceof CommanderScreen)) {
					mc.gui.setScreen(new CommanderScreen());
				} else if (!ClientMatch.active && mc.gui.screen() == null && mc.player != null) {
					openSetup(mc);
				}
			}
			if (mc.gui.screen() instanceof CommanderScreen) NightSight.apply(mc);
			else NightSight.restore(mc);
			if (mc.gui.screen() instanceof CommanderScreen screen) {
				if (!ClientMatch.active) {
					mc.gui.setScreen(null);
				} else {
					screen.tickCamera();
					CommanderCamera.apply(mc);
					if (mc.level != null && mc.level.getGameTime() % 8 == 0) CanopyHider.update(mc, screen.basis(), screen.cursorHit());
				}
			} else if (CanopyHider.hasHidden()) {
				CanopyHider.restoreAll(); // trees come back when you leave the commander view
			}
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			NightSight.restore(client);
			MusicDirector.onClosed();
			CanopyHider.forget();
			ClientMatch.reset();
			ClientLobby.clear();
		});
	}

	/** Outside a match, K sets up a skirmish, or goes to the one-on-one lobby you're in or could join. */
	static void openSetup(Minecraft mc) {
		mc.gui.setScreen(ClientLobby.mine() || ClientLobby.canJoin() ? new LobbyScreen() : new SkirmishScreen());
	}

	private static void playSound(String id) {
		if (id == null || id.isEmpty()) return;
		try {
			SoundEvent event = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.parse(id));
			if (event != null) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, 1.0F, 1.0F));
		} catch (Exception ignored) {
		}
	}
}
