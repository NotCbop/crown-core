package com.github.NGoedix.videoplayer.replay.play;

import com.github.NGoedix.videoplayer.mixin.ReplayWalkAccessor;
import net.minecraft.world.entity.WalkAnimationState;

/** Leg movement by replay time: the same curve the game uses per tick, but for any part of a tick and any speed. */
final class Stride {

    private double position, speed;

    /**
     * @param moved   blocks per tick right now
     * @param ticks   replay ticks since the last frame; {@code jumped} means they were skipped, not played
     * @param partial what the renderer will take off again for the current game tick
     */
    void frame(WalkAnimationState walk, double moved, double ticks, boolean jumped, float partial) {
        double target = Math.min(moved * 4, 1);
        speed = jumped ? target : speed + (target - speed) * (1 - Math.pow(0.6, ticks));
        if (!jumped) position += speed * ticks;
        ReplayWalkAccessor access = (ReplayWalkAccessor) walk;
        access.crown$speedOld((float) speed);
        access.crown$speed((float) speed);
        access.crown$position((float) (position + speed * (1 - partial)));
    }
}
