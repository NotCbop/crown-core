package com.github.NGoedix.videoplayer.mixin;

import com.mojang.math.Transformation;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Display.class)
public interface ReplayDisplayInvoker {
    @Invoker("setTransformation")
    void crown$transformation(Transformation transformation);

    @Invoker("setTransformationInterpolationDuration")
    void crown$interpolation(int ticks);

    @Invoker("setTransformationInterpolationDelay")
    void crown$delay(int ticks);
}
