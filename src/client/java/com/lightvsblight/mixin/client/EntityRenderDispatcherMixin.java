package com.lightvsblight.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.lightvsblight.client.ClientFog;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;

/** Fog of war: enemy units the commander can't see aren't drawn. */
@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private <E extends Entity> void lvb$hideInFog(E entity, Frustum frustum, double camX, double camY, double camZ, float partialTick,
			CallbackInfoReturnable<Boolean> cir) {
		if (ClientFog.hidden(entity)) cir.setReturnValue(false);
	}
}
