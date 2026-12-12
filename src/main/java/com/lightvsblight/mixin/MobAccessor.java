package com.lightvsblight.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets us strip a vanilla mob's own AI so it only obeys the commander. */
@Mixin(Mob.class)
public interface MobAccessor {
	@Accessor("goalSelector")
	GoalSelector lvb$getGoalSelector();

	@Accessor("targetSelector")
	GoalSelector lvb$getTargetSelector();

	/** Magma cubes get an ordinary walking move control (theirs only follows a direction their stripped goals set). */
	@Mutable
	@Accessor("moveControl")
	void lvb$setMoveControl(net.minecraft.world.entity.ai.control.MoveControl control);
}
