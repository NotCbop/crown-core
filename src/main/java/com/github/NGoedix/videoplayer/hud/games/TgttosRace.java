package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Teams;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One TGTTOS round as the HUD draws it. The server's JSON is read once per update; between updates only the glides
 * move, so a frame costs no parsing.
 */
final class TgttosRace {

    enum Stage { WAITING, RUNNING, OVER }

    /** Somebody in the race. */
    static final class Runner {
        final UUID id;
        String name;
        String team;
        int rgb;
        /** Row and offset in the crowd, so that forty people start as a neat block. */
        int lane, column;
        boolean online;
        /** Finishing place, 0 while still on the way. */
        int place;
        long ms;
        /** When the arrival was seen, 0 for places that were there from the start. */
        long homeAt;
        float target;
        /** Where a teammate's face stands this frame, and how far that is from where they really are. */
        float stand;
        final Motion.Glide aside = new Motion.Glide(300f, 0f);
        final Motion.Glide way = new Motion.Glide(900f, 0f);

        Runner(UUID id) {
            this.id = id;
        }

        boolean home() {
            return place > 0;
        }
    }

    Stage stage = Stage.WAITING;
    int round, rounds, next, reward;
    String map = "";
    /** Everybody, in the server's order. */
    final List<Runner> runners = new ArrayList<>();
    /** Index 0 is first place; null where nobody has arrived yet. */
    Runner[] finish = new Runner[0];

    private final Map<UUID, Runner> byId = new HashMap<>();
    private GameData data;
    private Map<UUID, CrownState.Player> players;
    /** startX, startZ, endX, endZ; null when the server did not say. */
    private double[] course;

    void update(GameData latest, long now) {
        Map<UUID, CrownState.Player> roster = CrownState.players();
        // On the way out the game's data is already gone: the last picture stays for the exit.
        if (!latest.id().equals("tgttos") || latest == data && roster == players) return;
        boolean first = data == null;
        data = latest;
        players = roster;
        GameData.Bag g = latest.all();
        int newRound = g.i("r", CrownState.event().round());
        boolean fresh = first || newRound != round;
        round = newRound;
        rounds = g.i("rs", CrownState.event().rounds());
        next = Math.max(1, g.i("n", 1));
        reward = g.i("w", 0);
        map = g.s("m", CrownState.event().map());
        stage = Stage.values()[Math.max(0, Math.min(2, g.i("s", 0)))];
        course = readCourse(g.json().get("c"));
        readRunners(fresh, first, now);
    }

    /** Whatever comes next is not a continuation of this. */
    void clear() {
        data = null;
    }

    Runner runner(UUID id) {
        return id == null ? null : byId.get(id);
    }

    int home() {
        int n = 0;
        for (Runner r : finish) if (r != null) n++;
        return n;
    }

    /** Up to {@code max} other members of a runner's team. */
    List<Runner> mates(Runner of, int max) {
        List<Runner> out = new ArrayList<>(max);
        for (Runner r : runners) if (r != of && r.team.equals(of.team) && out.size() < max) out.add(r);
        return out;
    }

    /** Everybody close enough to be loaded is measured where they stand; the others stay where they were last seen. */
    void follow(Runner r) {
        ClientLevel level = Minecraft.getInstance().level;
        if (course == null || level == null || r.home() || stage != Stage.RUNNING) return;
        Player body = level.getPlayerByUUID(r.id);
        if (body == null) return;
        double dx = course[2] - course[0], dz = course[3] - course[1];
        double length = dx * dx + dz * dz;
        if (length >= 1) r.target = Ink.clamp01((float) (((body.getX() - course[0]) * dx + (body.getZ() - course[1]) * dz) / length));
    }

    private void readRunners(boolean fresh, boolean first, long now) {
        runners.clear();
        int slots = 0, last = 0;
        for (CrownState.Player p : players.values()) {
            if (p.team().isEmpty()) continue;
            Runner r = byId.computeIfAbsent(p.id(), Runner::new);
            read(r, p, fresh, first, now);
            r.lane = runners.size() / 8 % 3;
            r.column = runners.size() % 8 * 4 - 15 + r.lane % 2 * 2;
            if (r.online || r.home()) slots++;
            last = Math.max(last, r.place);
            runners.add(r);
        }
        byId.keySet().retainAll(players.keySet());
        int size = Math.max(slots, last);
        if (finish.length == size) Arrays.fill(finish, null);
        else finish = new Runner[size];
        for (Runner r : runners) if (r.home()) finish[r.place - 1] = r;
    }

    private void read(Runner r, CrownState.Player p, boolean fresh, boolean first, long now) {
        GameData.Bag bag = data.player(p.id());
        Teams.Look look = Teams.look(p.team());
        r.name = p.name();
        r.team = p.team();
        r.rgb = look.rgb();
        r.online = p.status() != CrownState.Status.OFFLINE;
        if (fresh) {
            r.place = 0;
            r.homeAt = 0;
            r.target = 0f;
        }
        int place = Math.max(0, bag.i("n", 0));
        if (place > 0 && r.place == 0 && !first) r.homeAt = now;
        r.place = place;
        r.ms = bag.l("ms", 0);
        // The way is only in demos: the server does not tell where the others are, see follow().
        if (place > 0) r.target = 1f;
        else if (bag.has("x")) r.target = Ink.clamp01(bag.f("x", 0f) / 20f);
    }

    private static double[] readCourse(JsonElement e) {
        if (!(e instanceof JsonArray a) || a.size() < 4) return null;
        double[] out = new double[4];
        for (int i = 0; i < 4; i++) out[i] = a.get(i).getAsDouble();
        return out;
    }
}
