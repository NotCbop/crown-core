package com.github.NGoedix.videoplayer.replay.format;

import java.io.IOException;

/**
 * One player's whole game. Everything can be asked for any tick in any order; the position and angles also between
 * ticks. Coordinates are the world's own.
 */
public final class Track {

    public static final int SNEAK = 1, SPRINT = 1 << 1, SWIM = 1 << 2, GLIDE = 1 << 3, ON_GROUND = 1 << 4, INVISIBLE = 1 << 5,
            ON_FIRE = 1 << 6;
    /** Set only on the tick it begins; ask {@link #since} how long ago that was. */
    public static final int HURT = 1 << 7, SWING = 1 << 8;
    public static final int DEAD = 1 << 9, USING = 1 << 10;
    /** The recording client could see this player. Without it nothing else about the tick means anything. */
    public static final int PRESENT = 1 << 11;
    /** The swing or the item in use is in the off hand. */
    public static final int OFFHAND = 1 << 12;
    public static final int RIDING = 1 << 13, SPECTATOR = 1 << 14, GLOWING = 1 << 15;

    /** Further than this in one tick is a teleport, not a move. */
    static final double SNAP = 8;
    static final double POS = 512;
    static final float TURN = 4096f / 360f;
    private static final float HEALTH = 4f;
    private static final int X = 0, Y = 1, Z = 2, YAW = 3, PITCH = 4, BODY = 5, HEAD = 6, FLAGS = 7, HP = 8, COLUMNS = 9;

    public int firstTick = -1;
    /** The last tick this player was seen, inclusive; -1 when never. */
    public int lastTick = -1;

    private final double ox, oy, oz;
    private final Samples s;
    private final GearTrack gear;

    /** The origin is the replay header's: positions are kept relative to it so they stay small and exact. */
    public Track(double originX, double originY, double originZ) {
        this(originX, originY, originZ, new Samples(COLUMNS), new GearTrack());
    }

    private Track(double ox, double oy, double oz, Samples s, GearTrack gear) {
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
        this.s = s;
        this.gear = gear;
    }

    // ---- writing ----

    /** One tick, in order. {@link #PRESENT} is added by itself. */
    public void add(int tick, double x, double y, double z, float yaw, float pitch, float bodyYaw, float headYaw, float health, int flags) {
        if (firstTick < 0) firstTick = tick;
        lastTick = tick;
        int last = s.size() - 1;
        s.add(tick, pos(x - ox), pos(y - oy), pos(z - oz), turn(yaw, last < 0 ? 0 : s.get(last, YAW)), turn(pitch, 0),
                turn(bodyYaw, last < 0 ? 0 : s.get(last, BODY)), turn(headYaw, last < 0 ? 0 : s.get(last, HEAD)),
                flags | PRESENT, Math.round(health * HEALTH));
    }

    /** From this tick on the player is out of sight, until the next {@link #add}. */
    public void gone(int tick) {
        int last = s.size() - 1;
        if (last < 0 || s.get(last, FLAGS) == 0) return;
        int[] row = new int[COLUMNS];
        for (int c = 0; c < COLUMNS; c++) row[c] = s.get(last, c);
        row[FLAGS] = 0;
        s.add(tick, row);
    }

    /** @param slot ordinal of {@code EquipmentSlot}: main hand, off hand, feet, legs, chest, head */
    public void gear(int tick, int slot, Gear item) {
        gear.set(tick, slot, item);
    }

    static int pos(double v) {
        return (int) Math.round(Math.max(-4e6, Math.min(4e6, v)) * POS);
    }

    /** Written as the turn nearest to the one before, so blending two ticks never spins the long way round. */
    static int turn(float degrees, int near) {
        int v = Math.round((Float.isFinite(degrees) ? degrees % 360f : 0f) * TURN);
        return v + Math.round((near - v) / 4096f) * 4096;
    }

    // ---- reading ----

    /** Seen at this tick. */
    public boolean present(int tick) {
        return (flags(tick) & PRESENT) != 0;
    }

    public double x(double tick) {
        return ox + at(X, tick) / POS;
    }

    public double y(double tick) {
        return oy + at(Y, tick) / POS;
    }

    public double z(double tick) {
        return oz + at(Z, tick) / POS;
    }

    /** Degrees, not wrapped: neighbours are always the short way apart. */
    public float yaw(double tick) {
        return (float) (at(YAW, tick) / TURN);
    }

    public float pitch(double tick) {
        return (float) (at(PITCH, tick) / TURN);
    }

    public float bodyYaw(double tick) {
        return (float) (at(BODY, tick) / TURN);
    }

    public float headYaw(double tick) {
        return (float) (at(HEAD, tick) / TURN);
    }

    public int flags(int tick) {
        int row = tick > lastTick ? -1 : s.row(tick);
        return row < 0 ? 0 : s.get(row, FLAGS);
    }

    public boolean has(int tick, int flag) {
        return (flags(tick) & flag) != 0;
    }

    /** Ticks since {@code flag} was last set, looking back at most {@code within}; -1 when it was not. For {@link #HURT} and {@link #SWING}. */
    public float since(int flag, double tick, int within) {
        int now = (int) Math.floor(tick);
        for (int t = now; t >= 0 && t >= now - within; t--) if (has(t, flag)) return (float) (tick - t);
        return -1f;
    }

    public float health(int tick) {
        int row = s.row(tick);
        return row < 0 ? 0f : s.get(row, HP) / HEALTH;
    }

    public Gear gear(int tick, int slot) {
        return gear.get(tick, slot);
    }

    public String itemId(int tick, int slot) {
        return gear(tick, slot).id();
    }

    public boolean glint(int tick, int slot) {
        return gear(tick, slot).glint();
    }

    private double at(int column, double tick) {
        return blend(s, column, tick, FLAGS);
    }

    /**
     * A column between two ticks. Holds still when the thing jumped or was out of sight on either side.
     *
     * @param flags the column whose {@link #PRESENT} tells whether it was in sight
     */
    static double blend(Samples s, int column, double tick, int flags) {
        if (s.size() == 0) return 0;
        int t = (int) Math.floor(tick);
        int a = s.row(t);
        if (a < 0) return s.get(0, column);
        int b = s.next(a, t);
        double f = tick - t;
        if (a == b || f <= 0 || ((s.get(a, flags) & s.get(b, flags)) & PRESENT) == 0) return s.get(a, column);
        double dx = s.get(b, X) - (double) s.get(a, X), dy = s.get(b, Y) - (double) s.get(a, Y), dz = s.get(b, Z) - (double) s.get(a, Z);
        if (dx * dx + dy * dy + dz * dz > SNAP * SNAP * POS * POS) return s.get(a, column);
        return s.get(a, column) + (s.get(b, column) - (double) s.get(a, column)) * f;
    }

    void write(Bytes out) {
        out.signed(firstTick);
        out.signed(lastTick);
        s.write(out);
        gear.write(out);
    }

    static Track read(Bytes in, ReplayHeader h) throws IOException {
        int first = in.signed(), last = in.signed();
        Track t = new Track(h.originX, h.originY, h.originZ, Samples.read(in, COLUMNS), GearTrack.read(in));
        t.firstTick = first;
        t.lastTick = last;
        return t;
    }
}
