package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.state.GameData;
import net.minecraft.world.phys.Vec3;

/**
 * The part of the sky that is still safe, worked out from the clock with the server's own rules
 * (sky_battle/code/border.sk), so it moves smoothly without anything being sent while it closes.
 */
record SkyBattleArena(double x, double z, double radius, double ceilingFrom, double ceilingTo, double floorFrom, double floorTo) {

    /** Seconds left on the clock when the walls, and later the ceiling and floor, begin to move. */
    static final int WALLS = 210, CEILING = 150;

    /** Null while the server has not described the map. */
    static SkyBattleArena of(GameData.Bag g) {
        double r = g.d("r", 0), up = g.d("u1", 0), down = g.d("d1", 0);
        return r <= 0 || up <= down ? null
                : new SkyBattleArena(g.d("x", 0.5), g.d("z", 0.5), r, up, g.d("u2", up), down, g.d("d2", down));
    }

    /** How open the walls are, 1 to 0. */
    static float walls(float seconds) {
        return Ink.clamp01(seconds / WALLS);
    }

    /** How far the ceiling and floor still are from where they end, 1 to 0. */
    static float height(float seconds) {
        return Ink.clamp01(seconds / CEILING);
    }

    double ceiling(float seconds) {
        return ceilingTo + (ceilingFrom - ceilingTo) * height(seconds);
    }

    double floor(float seconds) {
        return floorTo + (floorFrom - floorTo) * height(seconds);
    }

    /** 0 at the first floor, 1 at the first ceiling. */
    float level(double y) {
        return Ink.clamp01((float) ((y - floorFrom) / (ceilingFrom - floorFrom)));
    }

    double fromMiddle(Vec3 p) {
        return Math.hypot(p.x - x, p.z - z);
    }

    /** Blocks past the nearest edge; negative while inside. */
    double outside(Vec3 p, float seconds) {
        double wall = fromMiddle(p) - radius * walls(seconds);
        return Math.max(wall, Math.max(p.y - ceiling(seconds), floor(seconds) - p.y));
    }
}
