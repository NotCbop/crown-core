package com.github.NGoedix.videoplayer.mixin;

import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(WalkAnimationState.class)
public interface ReplayWalkAccessor {
    @Accessor("speedOld")
    void crown$speedOld(float speed);

    @Accessor("speed")
    void crown$speed(float speed);

    @Accessor("position")
    void crown$position(float position);
}
