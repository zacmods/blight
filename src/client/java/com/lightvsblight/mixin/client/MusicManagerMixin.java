package com.lightvsblight.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.lightvsblight.client.music.MusicDirector;

import net.minecraft.client.sounds.MusicManager;

/** Holds Minecraft's own music back during a match while the soundtrack plays (or the player chose no music). */
@Mixin(MusicManager.class)
public abstract class MusicManagerMixin {
	@Shadow
	public abstract void stopPlaying();

	@Unique
	private boolean lvb$held;

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void lvb$holdVanillaMusic(CallbackInfo ci) {
		if (MusicDirector.suppressVanilla()) {
			if (!lvb$held) {
				lvb$held = true;
				stopPlaying();
			}
			ci.cancel();
		} else {
			lvb$held = false;
		}
	}
}
