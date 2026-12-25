package com.github.NGoedix.videoplayer.replay.format;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;

/** Anything that moves and is not a player: arrows, TNT, boats, minecarts, animals, dropped items, displays, falling blocks. */
public final class EntityTrack {

    private static final int X = 0, Y = 1, Z = 2, YAW = 3, PITCH = 4, HEAD = 5, FLAGS = 6, COLUMNS = 7;
    /** Translation 3, left rotation 4 (xyzw), scale 3, right rotation 4. */
    public static final int TRANSFORM = 14;
    private static final float FINE = 4096f;

    /** "minecraft:arrow". */
    public final String type;
    public final int spawnTick;
    /** The first tick it is no longer there. */
    public int removeTick = Integer.MAX_VALUE;
    /** Index of the player who shot or lit it, -1 when unknown. */
    public int owner = -1;
    /** What a falling block or a block display is made of; air for everything else. */
    public BlockState block = Blocks.AIR.defaultBlockState();
    /** Displays: "ground", "fixed", "head"... (serialized {@code ItemDisplayContext}), "" for the rest. */
    public String itemContext = "";
    /** Displays: "fixed", "vertical", "horizontal", "center"; "" for the rest. */
    public String billboard = "";
    /** Displays: packed light, -1 for the light of the place. */
    public int brightness = -1;

    private final double ox, oy, oz;
    private Samples s = new Samples(COLUMNS);
    private Samples transform = new Samples(TRANSFORM);
    private GearTrack gear = new GearTrack();

    public EntityTrack(String type, int spawnTick, double originX, double originY, double originZ) {
        this.type = type;
        this.spawnTick = spawnTick;
        ox = originX;
        oy = originY;
        oz = originZ;
    }

    // ---- writing ----

    /** @param flags of {@link Track}: ON_FIRE, INVISIBLE, ON_GROUND, HURT, DEAD, GLOWING */
    public void add(int tick, double x, double y, double z, float yaw, float pitch, float headYaw, int flags) {
        int last = s.size() - 1;
        s.add(tick, Track.pos(x - ox), Track.pos(y - oy), Track.pos(z - oz), Track.turn(yaw, last < 0 ? 0 : s.get(last, YAW)),
                Track.turn(pitch, last < 0 ? 0 : s.get(last, PITCH)), Track.turn(headYaw, last < 0 ? 0 : s.get(last, HEAD)),
                flags | Track.PRESENT);
    }

    /** @param t {@link #TRANSFORM} numbers */
    public void transform(int tick, float[] t) {
        int[] row = new int[TRANSFORM];
        for (int i = 0; i < TRANSFORM; i++) row[i] = Math.round(t[i] * FINE);
        transform.add(tick, row);
    }

    /** Slot 0 is also the item of a dropped item, a thrown item or an item display. */
    public void gear(int tick, int slot, Gear item) {
        gear.set(tick, slot, item);
    }

    // ---- reading ----

    public boolean alive(double tick) {
        return tick >= spawnTick && tick < removeTick;
    }

    public double x(double tick) {
        return ox + at(X, tick) / Track.POS;
    }

    public double y(double tick) {
        return oy + at(Y, tick) / Track.POS;
    }

    public double z(double tick) {
        return oz + at(Z, tick) / Track.POS;
    }

    /** For animals and armor stands this is the body; the head has its own. */
    public float yaw(double tick) {
        return (float) (at(YAW, tick) / Track.TURN);
    }

    public float pitch(double tick) {
        return (float) (at(PITCH, tick) / Track.TURN);
    }

    public float headYaw(double tick) {
        return (float) (at(HEAD, tick) / Track.TURN);
    }

    public int flags(int tick) {
        int row = s.row(tick);
        return row < 0 ? 0 : s.get(row, FLAGS);
    }

    public Gear gear(int tick, int slot) {
        return gear.get(tick, slot);
    }

    /** A display's transform, {@link #TRANSFORM} numbers with unit rotations; null for everything else. */
    public float[] transform(double tick) {
        if (transform.size() == 0) return null;
        int t = (int) Math.floor(tick);
        int a = Math.max(0, transform.row(t)), b = transform.next(a, t);
        float f = a == b ? 0f : (float) (tick - t);
        float[] out = new float[TRANSFORM];
        for (int i = 0; i < 3; i++) {
            out[i] = mix(a, b, i, f, 1);
            out[7 + i] = mix(a, b, 7 + i, f, 1);
        }
        rotation(out, a, b, 3, f);
        rotation(out, a, b, 10, f);
        return out;
    }

    private float mix(int a, int b, int column, float f, int sign) {
        float from = transform.get(a, column) / FINE;
        return from + (sign * transform.get(b, column) / FINE - from) * f;
    }

    private void rotation(float[] out, int a, int b, int column, float f) {
        float dot = 0;
        for (int i = 0; i < 4; i++) dot += (transform.get(a, column + i) / FINE) * (transform.get(b, column + i) / FINE);
        float length = 0;
        for (int i = 0; i < 4; i++) {
            float v = out[column + i] = mix(a, b, column + i, f, dot < 0 ? -1 : 1);
            length += v * v;
        }
        if (length < 1e-6f) {
            out[column + 3] = 1f;
            return;
        }
        length = (float) Math.sqrt(length);
        for (int i = 0; i < 4; i++) out[column + i] /= length;
    }

    private double at(int column, double tick) {
        return Track.blend(s, column, tick, FLAGS);
    }

    void write(Bytes out, BlockPalette palette) {
        out.text(type);
        out.varint(spawnTick);
        out.varint(removeTick);
        out.signed(owner);
        out.varint(palette.id(block));
        out.text(itemContext);
        out.text(billboard);
        out.signed(brightness);
        s.write(out);
        transform.write(out);
        gear.write(out);
    }

    static EntityTrack read(Bytes in, ReplayHeader h, BlockPalette palette) throws IOException {
        in.charge(400);
        EntityTrack e = new EntityTrack(in.text(), in.varint(), h.originX, h.originY, h.originZ);
        e.removeTick = in.varint();
        e.owner = in.signed();
        e.block = palette.state(palette.check(in.varint()));
        e.itemContext = in.text();
        e.billboard = in.text();
        e.brightness = in.signed();
        e.s = Samples.read(in, COLUMNS);
        e.transform = Samples.read(in, TRANSFORM);
        e.gear = GearTrack.read(in);
        return e;
    }
}
