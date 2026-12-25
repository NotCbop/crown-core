package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.state.CrownState;
import net.minecraft.util.Util;

/**
 * The fixed timetable of Survival Games (its -border.sk): 15 stages in which the border waits (odd) or closes in (even).
 * The server only says which stage it is; the event clock counts to the end of that stage, so the two together give
 * the second and from it the border's exact size, without a message every second.
 */
final class SurvivalGamesClock {

    /** The second each stage ends at, counting down from 660. */
    private static final int[] ENDS = {630, 511, 481, 421, 391, 331, 301, 271, 241, 211, 181, 151, 121, 61, 1};
    private static final int START = 660;
    /** Border radius before the first and after each of the six shrinks. */
    private static final float[] RADII = {277.5f, 250f, 210f, 155f, 65f, 13f, 10f};
    private static final int LAST_SHRINK = 12;
    static final int LAST_STAND = 13;
    static final int OVERTIME = 14;

    private static final int[] DROP_CALLS = {421, 361, 271, 121};
    /** The crate sinks 108 blocks at 2 blocks a second. */
    static final float FALL_SECONDS = 54f;

    private int stage = -1;
    private long stageAt;
    private float second = START;
    private long secondAt;

    static int stageAt(float second) {
        int stage = 0;
        while (stage < OVERTIME && second <= ENDS[stage]) stage++;
        return stage;
    }

    /** Takes the server's stage ({@code -1} before the start) and works out the second. */
    void update(int newStage) {
        long now = Util.getMillis();
        if (newStage != stage) {
            // The clock of the new stage may arrive a moment after the stage itself.
            boolean followed = stage >= 0 && newStage == stage + 1;
            stage = Math.min(newStage, OVERTIME);
            stageAt = followed ? now : 0;
            second = begin();
            secondAt = now;
        }
        if (stage < 0) return;
        CrownState.Timer timer = CrownState.timer();
        if (timer.running() && now - stageAt > 600) {
            second = ENDS[stage] + timer.left() / 1000f;
        } else {
            // The host's pause stops the shown clock but not the border.
            second -= (now - secondAt) / 1000f;
        }
        second = Math.max(ENDS[stage], Math.min(begin(), second));
        secondAt = now;
    }

    /** Sets a second directly, for the demo. */
    void jump(float to) {
        stage = stageAt(to);
        second = to;
    }

    private int begin() {
        return stage <= 0 ? START : ENDS[stage - 1];
    }

    int stage() {
        return stage;
    }

    boolean started() {
        return stage >= 0;
    }

    boolean shrinking() {
        return stage >= 2 && stage <= LAST_SHRINK && stage % 2 == 0;
    }

    /** The border now, in blocks from the middle. */
    float radius() {
        int ring = Math.max(0, Math.min(RADII.length - 1, stage / 2));
        if (!shrinking()) return RADII[ring];
        float t = Ink.clamp01((begin() - second) / (begin() - ENDS[stage]));
        return RADII[ring - 1] + (RADII[ring] - RADII[ring - 1]) * t;
    }

    /** The size it had when this stage began; the map keeps that in view so the closing can be seen. */
    float stageRadius() {
        return shrinking() ? RADII[stage / 2 - 1] : radius();
    }

    /** Where the border stops next, or -1 after the last shrink. */
    float nextRadius() {
        if (stage < 0 || stage > LAST_SHRINK) return -1f;
        return RADII[shrinking() ? stage / 2 : stage / 2 + 1];
    }

    /** Seconds until the crate that is in the air lands. */
    float dropLandsIn() {
        for (int i = DROP_CALLS.length - 1; i >= 0; i--) {
            if (second <= DROP_CALLS[i]) return Math.max(0f, second - DROP_CALLS[i] + FALL_SECONDS);
        }
        return 0f;
    }
}
