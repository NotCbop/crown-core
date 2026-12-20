package com.github.NGoedix.videoplayer.combat;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.function.BinaryOperator;

import static org.junit.jupiter.api.Assertions.*;

class ArrowPathTest {
    private static final BinaryOperator<Vec3> AIR = (a,b) -> null;

    @Test void immediateFlightThenGravityAndDrag() {
        ArrowPath p = new ArrowPath(Vec3.ZERO, new Vec3(3,0,0));
        assertEquals(1.5, p.sample(ArrowPath.TICK / 2, AIR).x);
        Vec3 afterTwo = p.sample(2 * ArrowPath.TICK, AIR);
        assertEquals(5.97, afterTwo.x, 1e-6);
        assertEquals(-0.05, afterTwo.y, 1e-6);
        assertEquals(afterTwo, p.sample(2 * ArrowPath.TICK, AIR));
    }

    @Test void slowFramesCannotSkipAWall() {
        ArrowPath p = new ArrowPath(Vec3.ZERO, new Vec3(0,0,3));
        Vec3 wall = new Vec3(0,0,5);
        assertEquals(wall, p.sample(6 * ArrowPath.TICK, (a,b) -> a.z < 5 && b.z >= 5 ? wall : null));
        assertEquals(wall, p.sample(7 * ArrowPath.TICK, AIR));
    }

    @Test void sameSpeedAcrossLateConfirmation() {
        Vec3 forward = new Vec3(0,0,3);
        for (int latency : new int[]{0,20,50,100,200,300,500}) {
            ArrowPath shot = new ArrowPath(Vec3.ZERO, forward);
            ArrowPath reference = new ArrowPath(Vec3.ZERO, forward);
            for (long ms = 0; ms <= 1000; ms += 5) {
                long age = ms * 1_000_000;
                if (ms == latency) shot.confirm(age, Vec3.ZERO, forward);
                assertEquals(reference.sample(age, AIR), shot.sample(age, AIR));
            }
        }
    }

    @Test void blendsSpreadAtSameAgeWithoutRewinding() {
        ArrowPath shot = new ArrowPath(Vec3.ZERO, new Vec3(0,0,3));
        Vec3 actual = new Vec3(0.03,0,2.96);
        ArrowPath reference = new ArrowPath(Vec3.ZERO, actual);
        double previous = shot.sample(5 * ArrowPath.TICK, AIR).z;
        shot.confirm(5 * ArrowPath.TICK, Vec3.ZERO, actual);
        for (long ms = 260; ms <= 490; ms += 10) {
            Vec3 next = shot.sample(ms * 1_000_000, AIR);
            assertTrue(next.z > previous);
            if (ms >= 350) assertEquals(reference.sample(ms * 1_000_000, AIR), next);
            previous = next.z;
        }
    }

    @Test void crossingPlayerLeadUsesLaunchDelayAndStaysBounded() {
        ArrowPath shot = new ArrowPath(Vec3.ZERO, new Vec3(0,0,3));
        Vec3 step = new Vec3(0.09,0.4,0);
        assertEquals(new Vec3(0.18,0,0), shot.playerLead(2 * ArrowPath.TICK, step));
        assertEquals(0.54, shot.playerLead(10 * ArrowPath.TICK, step).x, 1e-6);
        assertEquals(0.6, shot.playerLead(5 * ArrowPath.TICK, new Vec3(8,0,4)).length(), 1e-6);
        shot.confirm(ArrowPath.TICK, Vec3.ZERO, new Vec3(0,0,3));
        assertEquals(0.09, shot.playerLead(8 * ArrowPath.TICK, step).x, 1e-6);
        assertEquals(Vec3.ZERO, shot.playerLead(8 * ArrowPath.TICK, Vec3.ZERO));
    }

    @Test void bothPreviewAndCorrectionStopAtWall() {
        ArrowPath shot = new ArrowPath(Vec3.ZERO, new Vec3(0,0,3));
        Vec3 wall = new Vec3(0,0,3.5);
        BinaryOperator<Vec3> clip = (a,b) -> a.z < wall.z && b.z >= wall.z ? wall : null;
        assertEquals(wall, shot.sample(4 * ArrowPath.TICK, clip));
        shot.confirm(5 * ArrowPath.TICK, Vec3.ZERO, new Vec3(0,0,2.98));
        assertEquals(wall, shot.sample(8 * ArrowPath.TICK, clip));
        assertTrue(shot.stopped());
    }
}
