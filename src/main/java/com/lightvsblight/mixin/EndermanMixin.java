package com.lightvsblight.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.lightvsblight.game.MatchManager;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enderman;

/**
 * An Enderman teleports to a random spot in daylight, and when a tower or the Eclipse hurts it: in a match that threw it out
 * of its attack again and again, up to 64 blocks at a time. In the arena it only blinks when Unit.blink says so.
 */
@Mixin(Enderman.class)
public abstract class EndermanMixin {
	@Inject(method = "teleport()Z", at = @At("HEAD"), cancellable = true)
	private void lvb$staysInTheRanks(CallbackInfoReturnable<Boolean> cir) {
		if (((Entity) (Object) this).level().dimension().equals(MatchManager.ARENA)) cir.setReturnValue(false);
	}
}
