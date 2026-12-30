package com.lightvsblight.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.lightvsblight.game.Shoulder;

import net.minecraft.world.entity.LivingEntity;

/**
 * A unit ordered out of a fight shoulders its way through the crowd: for a moment nobody can shove it back, while it still
 * pushes others aside. In a tight spot (between a building and a hillside) units jammed each other and none got out.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin implements Shoulder {
	@Unique
	private long lvb$shoulderUntil;

	@Override
	public void lvb$shoulder(long untilGameTime) {
		lvb$shoulderUntil = untilGameTime;
	}

	@Inject(method = "isPushable()Z", at = @At("HEAD"), cancellable = true)
	private void lvb$standsFirm(CallbackInfoReturnable<Boolean> cir) {
		if (lvb$shoulderUntil > 0 && ((LivingEntity) (Object) this).level().getGameTime() < lvb$shoulderUntil) cir.setReturnValue(false);
	}
}
