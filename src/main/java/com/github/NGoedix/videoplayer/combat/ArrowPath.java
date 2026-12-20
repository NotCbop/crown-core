package com.github.NGoedix.videoplayer.combat;

import net.minecraft.world.phys.Vec3;

import java.util.function.BinaryOperator;

/** Air flight only. Advance in vanilla tick order, interpolate the fractional final step. */
final class ArrowPath {
    static final long TICK = 50_000_000L;
    static final long TIMEOUT = 12 * TICK;
    private Vec3 start;
    private Vec3 velocity;
    private int tick;
    private Vec3 obstruction;
    private ArrowPath confirmed;
    private long confirmedAt;
    private Vec3 last;

    ArrowPath(Vec3 start, Vec3 velocity) {
        this.start = start;
        this.last = start;
        this.velocity = velocity;
    }

    Vec3 velocity() { return confirmed == null ? velocity : confirmed.velocity; }
    Vec3 last() { return last; }
    boolean stopped() { return confirmed == null ? obstruction != null : confirmed.obstruction != null; }

    // During the launch delay a crossing player keeps moving. Limit the extrapolation
    // to horizontal motion over six ticks and at most one player width.
    Vec3 playerLead(long age, Vec3 step) {
        double ticks = Math.min(6, (confirmed == null ? age : confirmedAt) / (double) TICK);
        Vec3 lead = new Vec3(step.x * ticks, 0, step.z * ticks);
        return lead.lengthSqr() > 0.36 ? lead.normalize().scale(0.6) : lead;
    }

    void confirm(long age, Vec3 origin, Vec3 motion) {
        confirmed = new ArrowPath(origin, motion);
        confirmedAt = age;
    }

    Vec3 sample(long age, BinaryOperator<Vec3> clip) {
        if (confirmed == null) return last = advance(age, clip);
        // The server starts its arrow later. Compare equal flight ages, never the delayed
        // entity's current position. Only launch error (spread, power, origin) is blended.
        Vec3 actual = confirmed.advance(age, clip);
        double t = Math.clamp((age - confirmedAt) / (2.0 * TICK), 0.0, 1.0);
        Vec3 next = t == 1 ? actual : advance(age, clip).lerp(actual, t * t * (3 - 2 * t));
        if (next.subtract(last).dot(confirmed.velocity) < 0) return last;
        // The interpolated segment can cross a corner even if neither path did.
        Vec3 hit = clip.apply(last, next);
        return last = hit == null ? next : hit;
    }

    private Vec3 advance(long age, BinaryOperator<Vec3> clip) {
        if (obstruction != null) return obstruction;
        while (tick < age / TICK) {
            Vec3 end = start.add(velocity);
            Vec3 hit = clip.apply(start, end);
            if (hit != null) return obstruction = hit;
            start = end;
            velocity = velocity.scale(0.99F).add(0, -0.05, 0);
            tick++;
        }
        Vec3 end = start.add(velocity.scale((age % TICK) / (double) TICK));
        Vec3 hit = clip.apply(start, end);
        if (hit != null) return obstruction = hit;
        return end;
    }

}
