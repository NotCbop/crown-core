package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The flight along the islands: the one that crumbles, the one that is being shot to pieces, the one that is about to
 * appear, and the faces of your team where they really are, also in the air between two islands. Positions come from
 * the players this client sees anyway; the server only says where the islands stand.
 */
final class RocketSpleefCourse {

    private static final int STEP = 58;
    private static final int TOP = 35;
    /** Half an island on the scale where neighbouring islands are 1 apart. */
    private static final float HALF = RocketSpleefIsland.WIDTH / 2f / STEP;

    /** The least distance between two faces on that scale. */
    private static final float ROOM = 10.5f / STEP;

    private final TreeMap<Integer, RocketSpleefIsland> islands = new TreeMap<>();
    private final Map<UUID, Spot> spots = new HashMap<>();
    private final Motion.Glide camera = new Motion.Glide(900f);
    private final Motion.Glide waiting = new Motion.Glide(320f, 0f);
    private int newest;
    private long due = -1;
    /** The last known {@link #due}: it stays readable while the countdown fades out. */
    private long shownDue;
    private boolean last;

    /** Where a face is drawn, gliding after the player. */
    private static final class Spot {
        final Motion.Glide along = new Motion.Glide(260f);
        final Motion.Glide up = new Motion.Glide(260f);
        final Motion.Glide shown = new Motion.Glide(300f, 0f);
    }

    /** Position on the chain (island number, fractions are in between) and height above the ground in GUI px. */
    private record Place(float along, float up) {}

    int newest() {
        return newest;
    }

    boolean last() {
        return last;
    }

    void clear() {
        islands.clear();
        spots.clear();
        newest = 0;
    }

    void update(GameData data, long now) {
        GameData.Bag all = data.all();
        // Not told while no island is solid for a moment; the chain goes on from the last one.
        int n = all.i("n", newest);
        if (n < newest) clear();
        boolean fresh = newest == 0;
        newest = n;
        if (fresh) camera.snap(n);
        due = all.l("due", -1);
        if (due >= 0) shownDue = due;
        last = all.b("last", false);
        for (RocketSpleefIsland island : islands.values()) island.box = null;
        for (GameData.Bag bag : all.bags("is")) read(bag, now);
        for (RocketSpleefIsland island : islands.values()) {
            if (island.box == null) island.setLeft(0, now);
        }
        islands.values().removeIf(island -> island.gone(now));
    }

    private void read(GameData.Bag bag, long now) {
        int id = bag.i("i", 0), left = bag.i("r", 20);
        boolean outline = bag.b("p", false);
        RocketSpleefIsland island = islands.computeIfAbsent(id, k -> new RocketSpleefIsland(id, outline, left, now));
        if (!outline) island.solidify(now);
        island.setLeft(left, now);
        List<String> box = bag.strings("b");
        int[] at = new int[6];
        for (int i = 0; i < 6 && i < box.size(); i++) at[i] = (int) Double.parseDouble(box.get(i));
        island.box = at;
    }

    // ---- drawing ----

    void draw(GuiGraphics g, int width, float alpha, int surface, long now) {
        // Nothing comes after the last island, so it shares the middle with the one before it.
        boolean pair = last && due < 0 && islands.containsKey(newest - 1);
        float cam = camera.to(pair ? newest - 0.5f : newest);
        for (RocketSpleefIsland island : islands.values()) {
            float x = x(island.id, cam, width);
            if (x < -RocketSpleefIsland.WIDTH || x > width + RocketSpleefIsland.WIDTH) continue;
            float y = TOP;
            island.draw(g, x, y, alpha, island.id < newest, now);
            if (island.outline()) Icon.draw(g, "warning_orange", x - 4.5f, y - 13, alpha);
        }
        next(g, width, alpha, surface);
        faces(g, width, cam, alpha);
    }

    private static float x(float along, float cam, int width) {
        return width / 2f + (along - cam) * STEP;
    }

    /** Where the next island will be: how long until it is announced. Shooting up the current one brings it on sooner. */
    private void next(GuiGraphics g, int width, float alpha, int surface) {
        boolean coming = islands.containsKey(newest + 1);
        float a = alpha * waiting.to(coming || newest == 0 || due < 0 ? 0f : 1f);
        if (a <= 0.02f) return;
        float x = width / 2f + STEP;
        Type.on(g, Type.body(last ? "Falls in" : "Next in"), x, 31, Ink.a(a, Ink.quietOn(surface)), surface, Type.CENTER);
        long left = Math.max(0, CrownState.timer().left() - shownDue);
        Type.big(g, Type.title(left > 0 ? Type.clock(left) : "Now"), x, 42, 2, Ink.a(a, Ink.CREAM), Ink.dark(surface, 0.6f), Type.CENTER);
    }

    // ---- players ----

    /** The watched player (or you) stands on an island that is about to crumble. */
    boolean leftBehind() {
        CrownState.Player p = CrownState.player(Spectate.subject());
        if (p == null || p.status() != CrownState.Status.ALIVE) return false;
        Place at = place(p.id());
        return at != null && Math.round(at.along()) < newest;
    }

    private void faces(GuiGraphics g, int width, float cam, float alpha) {
        UUID subject = Spectate.subject();
        CrownState.Player me = CrownState.player(subject);
        if (me == null) return;
        List<CrownState.Player> team = new ArrayList<>(CrownState.members(me.team()));
        team.removeIf(p -> p.id().equals(subject));
        team.add(me);
        CrownState.Team look = me.teamInfo();
        int rgb = look == null ? Ink.ROYAL : look.rgb();
        Map<UUID, Place> places = spread(team);
        for (CrownState.Player p : team) {
            Place at = places.get(p.id());
            Spot spot = spots.computeIfAbsent(p.id(), k -> new Spot());
            boolean arriving = at != null && spot.shown.get() <= 0.02f;
            float shown = spot.shown.to(at == null ? 0f : 1f);
            if (arriving) {
                spot.along.snap(at.along());
                spot.up.snap(at.up());
            }
            float along = at == null ? spot.along.get() : spot.along.to(at.along());
            // Whoever goes out drops off the picture.
            float up = at == null ? spot.up.to(-30f) : spot.up.to(at.up());
            if (shown <= 0.02f) continue;
            face(g, p, x(along, cam, width), TOP - up, rgb, p == me, alpha * shown);
        }
    }

    /** Where everybody is, moved apart so that no face hides another, and down into the craters they stand in. */
    private Map<UUID, Place> spread(List<CrownState.Player> team) {
        List<UUID> ids = new ArrayList<>();
        List<Place> at = new ArrayList<>();
        for (CrownState.Player p : team) {
            Place place = p.status() == CrownState.Status.ALIVE ? place(p.id()) : null;
            if (place == null) continue;
            int i = 0;
            while (i < at.size() && at.get(i).along() < place.along()) i++;
            ids.add(i, p.id());
            at.add(i, place);
        }
        for (int round = 0; round < 8; round++) {
            for (int i = 1; i < at.size(); i++) {
                Place a = at.get(i - 1), b = at.get(i);
                float push = (ROOM - (b.along() - a.along())) / 2f;
                if (push <= 0f) continue;
                at.set(i - 1, new Place(a.along() - push, a.up()));
                at.set(i, new Place(b.along() + push, b.up()));
            }
        }
        Map<UUID, Place> out = new HashMap<>();
        long now = Motion.now();
        for (int i = 0; i < ids.size(); i++) {
            Place p = at.get(i);
            RocketSpleefIsland under = islands.get(Math.round(p.along()));
            float depth = under == null || p.up() != 0f ? 0f : under.depth((p.along() - under.id) * STEP, now);
            out.put(ids.get(i), new Place(p.along(), p.up() - depth));
        }
        return out;
    }

    private static void face(GuiGraphics g, CrownState.Player p, float x, float y, int rgb, boolean subject, float alpha) {
        g.pose().pushMatrix();
        g.pose().translate(x - 5f, y - 10f);
        Heads.framed(g, p.id(), p.name(), 0, 0, 8, rgb, false, alpha);
        if (subject) Kit.diamond(g, 1, -8, 7, alpha);
        g.pose().popMatrix();
    }

    private Place place(UUID id) {
        GameData.Bag own = CrownState.game().player(id);
        // Only the demo sends this: its players are not in the world.
        if (own.has("at")) {
            float along = own.f("at", 0);
            float air = Math.abs(along - Math.round(along)) - HALF;
            return new Place(along, air > 0f ? air * 60f : 0f);
        }
        var level = Minecraft.getInstance().level;
        Player p = level == null ? null : level.getPlayerByUUID(id);
        return p == null ? null : place(p.getX(), p.getY(), p.getZ());
    }

    /** Over an island: how far along it. Between islands: how far from one to the other. */
    private Place place(double px, double py, double pz) {
        RocketSpleefIsland near = null, second = null;
        double nearest = Double.MAX_VALUE, next = Double.MAX_VALUE;
        for (RocketSpleefIsland island : islands.values()) {
            if (island.box == null) continue;
            double away = away(island.box, px, pz);
            // On a tie the newer island counts: the old one crumbles.
            if (away <= nearest) {
                second = near;
                next = nearest;
                near = island;
                nearest = away;
            } else if (away < next) {
                second = island;
                next = away;
            }
        }
        if (near == null) return null;
        if (second == null || nearest <= 0.0) return new Place(near.id + lean(near, px, pz), lift(near.box[1], near.box[4], py));
        float t = (float) (nearest / Math.max(0.001, nearest + next));
        float dir = Math.signum(second.id - near.id);
        float low = Motion.lerp(near.box[1], second.box[1], t), high = Motion.lerp(near.box[4], second.box[4], t);
        return new Place(near.id + dir * (HALF + t * (Math.abs(second.id - near.id) - 2 * HALF)), lift(low, high, py));
    }

    private static double away(int[] box, double px, double pz) {
        double dx = Math.max(0, Math.max(box[0] - px, px - box[3] - 1));
        double dz = Math.max(0, Math.max(box[2] - pz, pz - box[5] - 1));
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** -HALF..HALF: towards the previous or the next island. */
    private float lean(RocketSpleefIsland island, double px, double pz) {
        RocketSpleefIsland other = islands.get(island.id + 1);
        float dir = 1f;
        if (other == null || other.box == null) {
            other = islands.get(island.id - 1);
            dir = -1f;
        }
        if (other == null || other.box == null) return 0f;
        int[] a = island.box, b = other.box;
        double cx = (a[0] + a[3] + 1) / 2.0, cz = (a[2] + a[5] + 1) / 2.0;
        double tx = (b[0] + b[3] + 1) / 2.0 - cx, tz = (b[2] + b[5] + 1) / 2.0 - cz;
        double len = Math.max(1, Math.sqrt(tx * tx + tz * tz));
        tx /= len;
        tz /= len;
        double reach = Math.max(1, Math.abs(tx) * (a[3] - a[0] + 1) / 2.0 + Math.abs(tz) * (a[5] - a[2] + 1) / 2.0);
        double k = ((px - cx) * tx + (pz - cz) * tz) / reach;
        return dir * (float) Math.max(-1, Math.min(1, k)) * HALF * 0.85f;
    }

    /** Above the island's highest block a face floats, below its lowest one it sinks. */
    private static float lift(float low, float high, double py) {
        double off = py > high + 2 ? (py - high - 2) * 0.35 : py < low ? (py - low) * 0.6 : 0;
        return (float) Math.max(-20, Math.min(8, off));
    }
}
