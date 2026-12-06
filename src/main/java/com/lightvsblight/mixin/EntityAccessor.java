package com.lightvsblight.mixin;

import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets RTS damage ignore vanilla's half-second invulnerability so several attackers all land their hits. */
@Mixin(Entity.class)
public interface EntityAccessor {
	@Accessor("invulnerableTime")
	void lvb$setInvulnerableTime(int value);
}
