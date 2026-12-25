package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A pretend end of a final: one round with shrinking ice, the break after it and the round that decides it all. */
final class DodgeboltDemo {

    /** Somebody is hit {@code at} seconds into the script; {@code a} tells whether the victim plays for team a. */
    private record Hit(float at, boolean a, int victim, int shooter) {}

    private static final float FLIGHT = 0.5f, AIM = 1.1f;
    private static final float LIVE_1 = 2.5f, OVER = 12f, WAIT = 15f, LIVE_2 = 16.5f, WON = 22f, END = 29f;
    private static final List<Hit> SCRIPT = List.of(
            new Hit(5f, false, 0, 1), new Hit(7f, true, 3, 2), new Hit(9f, false, 2, 1), new Hit(10.5f, false, 1, 0), new Hit(OVER, false, 3, 1),
            new Hit(17.8f, false, 1, 1), new Hit(18.9f, true, 0, 0), new Hit(20f, false, 3, 2), new Hit(21f, false, 0, 1), new Hit(WON, false, 2, 1));

    private static final List<DodgeboltField.Arrow> ARROWS = new ArrayList<>();
    private static final float[] FROM = new float[2], TO = new float[2];
    /** Who plays, and how far into the script it begins. */
    private record Cast(String a, String b, float from) {}

    /** Watching from the stands; every demo that does not ask for something else. */
    private static final Cast STANDS = new Cast("aqua", "purple", 0f);

    private static Cast cast = STANDS, next = STANDS;
    private static float last = Float.MAX_VALUE;

    private DodgeboltDemo() {}

    /** With you on the court. */
    static void play() {
        begin(new Cast("blue", "orange", 0f));
    }

    /** From the last shot on. */
    static void end() {
        begin(new Cast(STANDS.a, STANDS.b, WON - 1.5f));
    }

    private static void begin(Cast wanted) {
        next = wanted;
        Demo.start("db");
    }

    private static float clock() {
        return (Demo.seconds() + cast.from) % END;
    }

    static void fill(JsonObject g, JsonObject players) {
        float seconds = Demo.seconds();
        if (seconds < last) {
            cast = next;
            next = STANDS;
        }
        last = seconds;
        float t = clock();
        g.addProperty("a", cast.a);
        g.addProperty("b", cast.b);
        g.addProperty("sa", t >= WON ? 3 : t >= OVER ? 2 : 1);
        g.addProperty("sb", 1);
        g.addProperty("ph", t >= WON ? "won" : t >= LIVE_2 ? "live" : t >= WAIT ? "wait" : t >= OVER ? "over" : t >= LIVE_1 ? "live" : "wait");
        g.addProperty("lv", level(t));
        if (t >= OVER && t < WAIT || t >= WON) g.addProperty("w", cast.a);
        for (Demo.Member m : Demo.roster()) {
            int i = index(m);
            boolean out = i >= 0 && isOut(m.team.equals(cast.a), i, t);
            m.status = i < 0 ? "spec" : out ? "out" : "alive";
            if (i < 0) continue;
            JsonObject p = players.getAsJsonObject(m.id.toString());
            if (out) p.addProperty("o", 1);
            int hits = 0;
            for (Hit h : SCRIPT) if (h.at <= t && h.a != m.team.equals(cast.a) && h.shooter == i) hits++;
            if (hits > 0) p.addProperty("h", hits);
        }
    }

    private static int level(float t) {
        float start = t >= LIVE_2 ? LIVE_2 : LIVE_1;
        if (t >= WAIT && t < LIVE_2) return 0;
        int n = 0;
        for (Hit h : SCRIPT) if (h.at > start && h.at <= t && h.at != OVER && h.at != WON) n++;
        return n;
    }

    private static boolean isOut(boolean a, int index, float t) {
        float start = t >= WAIT ? WAIT : 0f;
        for (Hit h : SCRIPT) if (h.a == a && h.victim == index && h.at > start && h.at <= t) return true;
        return false;
    }

    /** Which of their team's four this is, -1 for the other teams. */
    private static int index(Demo.Member member) {
        if (!member.team.equals(cast.a) && !member.team.equals(cast.b)) return -1;
        int i = 0;
        for (Demo.Member m : Demo.roster()) {
            if (m == member) return i;
            if (m.team.equals(member.team)) i++;
        }
        return -1;
    }

    private static Demo.Member member(UUID id) {
        for (Demo.Member m : Demo.roster()) if (m.id.equals(id)) return m;
        return null;
    }

    static boolean locate(UUID id, float[] out) {
        Demo.Member m = member(id);
        int i = m == null ? -1 : index(m);
        float t = clock();
        if (i < 0 || t < LIVE_1 || t >= OVER && t < LIVE_2) return false;
        place(m.team.equals(cast.a), i, t, out);
        return true;
    }

    private static void place(boolean a, int i, float t, float[] out) {
        float tight = 1f - level(t) * 0.09f;
        float x = (6.5f + (i % 2 == 0 ? 3f : 0f) + 2.5f * (float) Math.sin(t * 1.3f + i * 2.1f)) * tight;
        out[0] = a ? x : -x;
        out[1] = ((i - 1.5f) * 5.2f + 2f * (float) Math.cos(t * 1.1f + i * 1.7f)) * tight;
    }

    static boolean carries(UUID id) {
        Demo.Member m = member(id);
        int i = m == null ? -1 : index(m);
        Hit next = next();
        float t = clock();
        // On the court you only know about your own arrow.
        if (cast.a.equals("blue") && !id.equals(CrownState.selfId())) return false;
        return i >= 0 && next != null && next.a != m.team.equals(cast.a) && next.shooter == i
                && t > next.at - FLIGHT - AIM && t < next.at - FLIGHT;
    }

    private static Hit next() {
        float t = clock();
        for (Hit h : SCRIPT) if (h.at > t) return h;
        return null;
    }

    static List<DodgeboltField.Arrow> arrows() {
        ARROWS.clear();
        float t = clock();
        if (t < LIVE_1 || t >= OVER && t < LIVE_2 || t >= WON) return ARROWS;
        ARROWS.add(lying(5.5f, 0f));
        Hit next = next();
        if (next == null || t < next.at - FLIGHT - AIM) {
            ARROWS.add(lying(-6f, 3f));
        } else if (t >= next.at - FLIGHT) {
            place(!next.a, next.shooter, next.at - FLIGHT, FROM);
            place(next.a, next.victim, next.at, TO);
            float p = (t - next.at + FLIGHT) / FLIGHT;
            DodgeboltField.Arrow arrow = lying(FROM[0] + (TO[0] - FROM[0]) * p, FROM[1] + (TO[1] - FROM[1]) * p);
            arrow.vx = (TO[0] - FROM[0]) / (FLIGHT * 20f);
            arrow.vz = (TO[1] - FROM[1]) / (FLIGHT * 20f);
            ARROWS.add(arrow);
        }
        return ARROWS;
    }

    private static DodgeboltField.Arrow lying(float x, float z) {
        DodgeboltField.Arrow arrow = new DodgeboltField.Arrow();
        arrow.x = x;
        arrow.z = z;
        return arrow;
    }
}
