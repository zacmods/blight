package com.lightvsblight.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.lightvsblight.game.MatchManager;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/**
 * A commander's body is the camera: it crosses the map in one click on the minimap, and a slow computer sends several
 * ticks of scrolling at once. The server's "moved too quickly" check kept sending it back, so the view jumped about for
 * everybody but the player hosting the world, who is exempt.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerMixin {
	@Shadow
	public ServerPlayer player;

	@Inject(method = "shouldCheckPlayerMovement", at = @At("HEAD"), cancellable = true)
	private void lvb$cameraMovesFreely(CallbackInfoReturnable<Boolean> cir) {
		if (MatchManager.commanding(player)) cir.setReturnValue(false);
	}
}
