package com.github.NGoedix.videoplayer.replay.play;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * The replay camera: flying by hand, circling a player, looking through a player's eyes, or running along a path of
 * keyframes. Worked out once per frame from real time, so it moves smoothly at any playback speed and while paused.
 */
public final class Camera {

    public enum Mode { FREE, FOLLOW, POV, PATH }

    /** One point of a camera path. {@code tick} is the moment of the replay at which the camera is exactly there. */
    public record Keyframe(double tick, double x, double y, double z, float yaw, float pitch, float fov) {}

    private static final double MIN_SPEED = 1, MAX_SPEED = 120;
    private static final double MIN_DISTANCE = 1.5, MAX_DISTANCE = 40;
    /** Real seconds without mouse movement before the follow camera drifts back behind the player. */
    private static final double DRIFT_AFTER = 2;

    private final ReplayPlayer player;
    private final Lens lens;
    private final List<Keyframe> path = new ArrayList<>();

    private Mode mode = Mode.FREE;
    private int actor = -1;
    private double x, y, z;
    private float yaw, pitch;
    private double fov;
    private double flySpeed = 14;
    private double vx, vy, vz;
    private double distance = 5, shownDistance = 5;
    private double focusX, focusY, focusZ;
    private float orbitYaw, orbitPitch = 18;
    private double idle;
    private double eye = 1.62;
    private boolean snap = true;
    private double driveForward, driveSide, driveUp;

    Camera(ReplayPlayer player, Lens lens) {
        this.player = player;
        this.lens = lens;
        this.fov = userFov();
    }

    Lens lens() {
        return lens;
    }

    // ---- choosing ----------------------------------------------------------------------------------------------

    public Mode mode() {
        return mode;
    }

    /** The followed or looked-through actor, -1 when flying or on a path. */
    public int actor() {
        return mode == Mode.FOLLOW || mode == Mode.POV ? actor : -1;
    }

    /** Fly on from where the camera is now. */
    public void free() {
        mode = Mode.FREE;
        vx = vy = vz = 0;
        fov = userFov();
    }

    public void follow(int actorIndex) {
        if (!player.has(actorIndex)) return;
        boolean same = mode == Mode.FOLLOW;
        actor = actorIndex;
        mode = Mode.FOLLOW;
        fov = userFov();
        idle = 0;
        if (!same) {
            Ghost ghost = player.ghost(actorIndex);
            orbitYaw = ghost.getYRot();
            snap = true;
        }
    }

    public void pov(int actorIndex) {
        if (!player.has(actorIndex)) return;
        actor = actorIndex;
        mode = Mode.POV;
        fov = userFov();
        snap = true;
    }

    /** The next player who is still in the game; starts following when flying. */
    public void next() {
        cycle(1);
    }

    public void previous() {
        cycle(-1);
    }

    private void cycle(int step) {
        int count = player.ghosts().size();
        if (count == 0) return;
        int at = actor < 0 ? (step > 0 ? -1 : 0) : actor;
        for (int i = 1; i <= count; i++) {
            int candidate = Math.floorMod(at + step * i, count);
            if (!player.alive(candidate)) continue;
            if (mode == Mode.POV) pov(candidate);
            else follow(candidate);
            return;
        }
    }

    // ---- steering ----------------------------------------------------------------------------------------------

    /** Turns the view by degrees, for screens that keep the cursor (dragging). In the game itself the mouse does this. */
    public void look(double yawBy, double pitchBy) {
        if (yawBy == 0 && pitchBy == 0) return;
        if (mode == Mode.FREE) {
            yaw += (float) yawBy;
            pitch = Mth.clamp(pitch + (float) pitchBy, -90, 90);
        } else if (mode == Mode.FOLLOW) {
            orbitYaw += (float) yawBy;
            orbitPitch = Mth.clamp(orbitPitch + (float) pitchBy, -85, 85);
            idle = 0;
        }
    }

    /** Flies for a frame as if keys were held (-1..1 each); for screens, where the movement keys are not read. */
    public void drive(double forward, double right, double up) {
        driveForward = forward;
        driveSide = right;
        driveUp = up;
    }

    /** Mouse wheel: fly speed when flying, distance when following. */
    public void scroll(double notches) {
        if (mode == Mode.FREE) flySpeed(flySpeed * Math.pow(1.15, notches));
        else if (mode == Mode.FOLLOW) distance(distance * Math.pow(0.88, notches));
    }

    /** Blocks per second. */
    public double flySpeed() {
        return flySpeed;
    }

    public void flySpeed(double blocksPerSecond) {
        flySpeed = Mth.clamp(blocksPerSecond, MIN_SPEED, MAX_SPEED);
    }

    public double distance() {
        return distance;
    }

    public void distance(double blocks) {
        distance = Mth.clamp(blocks, MIN_DISTANCE, MAX_DISTANCE);
    }

    public void moveTo(double x, double y, double z, float yaw, float pitch) {
        free();
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = Mth.clamp(pitch, -90, 90);
    }

    public Vec3 position() {
        return new Vec3(x, y, z);
    }

    public float yaw() {
        return Mth.wrapDegrees(yaw);
    }

    public float pitch() {
        return pitch;
    }

    /** Vertical field of view in degrees. */
    public double fov() {
        return fov;
    }

    // ---- path --------------------------------------------------------------------------------------------------

    /** Keeps the current view as the camera's place at this moment of the replay; replaces a keyframe at the same tick. */
    public void addKeyframe() {
        addKeyframe(new Keyframe(player.tick(), x, y, z, yaw, pitch, (float) fov));
    }

    public void addKeyframe(Keyframe keyframe) {
        path.removeIf(k -> Math.abs(k.tick - keyframe.tick) < 1);
        path.add(keyframe);
        path.sort(Comparator.comparingDouble(Keyframe::tick));
    }

    public void removeKeyframe(int index) {
        if (index < 0 || index >= path.size()) return;
        path.remove(index);
        if (path.isEmpty() && mode == Mode.PATH) free();
    }

    public void clearPath() {
        path.clear();
        if (mode == Mode.PATH) free();
    }

    public List<Keyframe> path() {
        return Collections.unmodifiableList(path);
    }

    /** Plays the replay from the first keyframe with the camera on the path; flying takes over after the last one. */
    public void playPath() {
        if (path.isEmpty()) return;
        player.seek(path.get(0).tick);
        mode = Mode.PATH;
        player.play();
    }

    /** Puts the camera on the path at the current moment without starting playback, for scrubbing over it. */
    public void previewPath() {
        if (!path.isEmpty()) mode = Mode.PATH;
    }

    // ---- frame -------------------------------------------------------------------------------------------------

    void jumped() {
        snap = true;
    }

    /** @param dt real seconds since the last frame */
    void frame(double dt) {
        mouse();
        Ghost ghost = actor >= 0 && player.has(actor) ? player.ghost(actor) : null;
        switch (mode) {
            case FREE -> fly(dt);
            case FOLLOW -> orbit(ghost, dt);
            case POV -> eyes(ghost, dt);
            case PATH -> alongPath();
        }
        lens.place(x, y, z, yaw, pitch);
        driveForward = driveSide = driveUp = 0;
        snap = false;
    }

    /** The game turns its own player with the mouse. That player is not on screen, so the turn is taken from it. */
    private void mouse() {
        LocalPlayer viewer = Minecraft.getInstance().player;
        if (viewer == null) return;
        float dx = viewer.getYRot() - player.viewerYaw(), dy = viewer.getXRot() - player.viewerPitch();
        if (dx == 0 && dy == 0) return;
        look(dx, dy);
        viewer.setYRot(player.viewerYaw());
        viewer.setXRot(player.viewerPitch());
        viewer.yRotO = viewer.getYRot();
        viewer.xRotO = viewer.getXRot();
    }

    private void fly(double dt) {
        double forward = driveForward, side = driveSide, up = driveUp;
        boolean fast = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null) {
            Options o = mc.options;
            forward += axis(o.keyUp, o.keyDown);
            side += axis(o.keyRight, o.keyLeft);
            up += axis(o.keyJump, o.keyShift);
            fast = o.keySprint.isDown();
        }
        double length = Math.sqrt(forward * forward + side * side + up * up);
        double speed = length < 1e-4 ? 0 : flySpeed * (fast ? 2.5 : 1) / Math.max(1, length);
        double sin = Math.sin(Math.toRadians(yaw)), cos = Math.cos(Math.toRadians(yaw));
        double ease = 1 - Math.exp(-dt * 11);
        vx += ((-sin * forward - cos * side) * speed - vx) * ease;
        vy += (up * speed - vy) * ease;
        vz += ((cos * forward - sin * side) * speed - vz) * ease;
        x += vx * dt;
        y += vy * dt;
        z += vz * dt;
    }

    private static double axis(KeyMapping plus, KeyMapping minus) {
        return (plus.isDown() ? 1 : 0) - (minus.isDown() ? 1 : 0);
    }

    private void orbit(Ghost ghost, double dt) {
        if (ghost == null) {
            free();
            return;
        }
        double tx = ghost.getX(), ty = ghost.getY() + ghost.getEyeHeight() + 0.15, tz = ghost.getZ();
        // A respawn or teleport is a cut, not a swoop across the map.
        boolean cut = snap || new Vec3(tx - focusX, ty - focusY, tz - focusZ).lengthSqr() > 20 * 20;
        double ease = cut ? 1 : 1 - Math.exp(-dt * 14);
        focusX += (tx - focusX) * ease;
        focusY += (ty - focusY) * (cut ? 1 : 1 - Math.exp(-dt * 9));
        focusZ += (tz - focusZ) * ease;

        idle += dt;
        if (idle > DRIFT_AFTER && player.playing()) {
            double drift = 1 - Math.exp(-dt * 1.1 * Math.min(1, idle - DRIFT_AFTER));
            orbitYaw += (float) (Mth.wrapDegrees(ghost.getYRot() - orbitYaw) * drift);
        }
        yaw = orbitYaw;
        pitch = orbitPitch;

        Vec3 focus = new Vec3(focusX, focusY, focusZ);
        Vec3 back = Vec3.directionFromRotation(pitch, yaw).scale(-1);
        double room = roomBehind(focus, back, distance);
        // Walls push the camera in at once and let it out slowly.
        shownDistance = cut || room < shownDistance ? room : shownDistance + (room - shownDistance) * (1 - Math.exp(-dt * 5));
        x = focus.x + back.x * shownDistance;
        y = focus.y + back.y * shownDistance;
        z = focus.z + back.z * shownDistance;
    }

    private double roomBehind(Vec3 from, Vec3 back, double wanted) {
        double room = wanted;
        for (int i = 0; i < 8; i++) {
            Vec3 start = from.add(((i & 1) * 2 - 1) * 0.12, ((i >> 1 & 1) * 2 - 1) * 0.12, ((i >> 2 & 1) * 2 - 1) * 0.12);
            HitResult hit = lens.level().clip(new ClipContext(start, start.add(back.scale(wanted)), ClipContext.Block.VISUAL,
                    ClipContext.Fluid.NONE, lens));
            if (hit.getType() != HitResult.Type.MISS) room = Math.min(room, hit.getLocation().distanceTo(start) - 0.1);
        }
        return Math.max(0.4, room);
    }

    private void eyes(Ghost ghost, double dt) {
        if (ghost == null) {
            free();
            return;
        }
        eye = snap ? ghost.getEyeHeight() : eye + (ghost.getEyeHeight() - eye) * (1 - Math.exp(-dt * 14));
        x = ghost.getX();
        y = ghost.getY() + eye;
        z = ghost.getZ();
        yaw = ghost.getYRot();
        pitch = ghost.getXRot();
        orbitYaw = yaw;
    }

    private void alongPath() {
        Keyframe last = path.get(path.size() - 1);
        double t = player.tick();
        if (player.playing() && t > last.tick) {
            place(last);
            free();
            return;
        }
        Keyframe at = at(path, t);
        place(at);
        fov = at.fov;
    }

    private void place(Keyframe k) {
        x = k.x;
        y = k.y;
        z = k.z;
        yaw = k.yaw;
        pitch = Mth.clamp(k.pitch, -90, 90);
    }

    /**
     * A point on the smooth curve through all keyframes (cubic Hermite; the slope at a keyframe is the average speed
     * around it, so unevenly spaced keyframes don't make the camera lurch). Yaw always takes the short way round.
     */
    static Keyframe at(List<Keyframe> path, double t) {
        Keyframe first = path.get(0), last = path.get(path.size() - 1);
        if (t <= first.tick || path.size() == 1) return first;
        if (t >= last.tick) return last;
        int i = 0;
        while (path.get(i + 1).tick <= t) i++;
        Keyframe a = path.get(i), b = path.get(i + 1);
        Keyframe before = i > 0 ? path.get(i - 1) : null, after = i + 2 < path.size() ? path.get(i + 2) : null;
        double span = b.tick - a.tick, u = (t - a.tick) / span;
        double[] out = new double[6];
        for (int c = 0; c < 6; c++) {
            double from = value(a, c, a), to = value(b, c, a);
            double slope = to - from;
            double in = before == null ? slope : (to - value(before, c, a)) / (b.tick - before.tick) * span;
            double exit = after == null ? slope : (value(after, c, b) + to - value(b, c, b) - from) / (after.tick - a.tick) * span;
            double u2 = u * u, u3 = u2 * u;
            out[c] = (2 * u3 - 3 * u2 + 1) * from + (u3 - 2 * u2 + u) * in + (3 * u2 - 2 * u3) * to + (u3 - u2) * exit;
        }
        return new Keyframe(t, out[0], out[1], out[2], (float) out[3], (float) out[4], (float) out[5]);
    }

    /** One component of a keyframe; its yaw is unrolled to lie within half a turn of {@code near}'s. */
    private static double value(Keyframe k, int component, Keyframe near) {
        return switch (component) {
            case 0 -> k.x;
            case 1 -> k.y;
            case 2 -> k.z;
            case 3 -> near.yaw + Mth.wrapDegrees(k.yaw - near.yaw);
            case 4 -> k.pitch;
            default -> k.fov;
        };
    }

    private static double userFov() {
        return Minecraft.getInstance().options.fov().get();
    }
}
