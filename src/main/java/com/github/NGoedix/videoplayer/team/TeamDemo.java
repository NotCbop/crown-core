package com.github.NGoedix.videoplayer.team;

import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import java.util.ArrayList;
import java.util.List;

/** The panel without a server: three pretend teammates in a fight, and everything else that can happen to them. */
final class TeamDemo {

    /** Seconds until the fight starts over. */
    private static final float LOOP = 26f;

    private interface Script {
        /** Fills in the three teammates for second {@code t}. */
        void play(List<Part> mates, float t);
    }

    /** One teammate's role: the pretend player plus what {@link Demo} does not send. */
    private static final class Part {
        final Demo.Member member;
        float gold;
        String extra = "";

        Part(Demo.Member member) {
            this.member = member;
        }

        void is(String status, float health, float gold, String extra) {
            member.status = status;
            member.health = health;
            this.gold = gold;
            this.extra = extra;
        }
    }

    private static final List<Part> CAST = new ArrayList<>();
    private static Script script;
    private static boolean told;

    private TeamDemo() {}

    static void register() {
        Scenes.add("team", "Team panel in a fight", () -> start("skb", TeamPiece.FACES, true, true, TeamDemo::fight));
        Scenes.add("team.line", "Team panel, compact line", () -> start("skb", TeamPiece.LINE, true, true, TeamDemo::fight));
        Scenes.add("team.still", "Team panel, three moods", () -> start("skb", TeamPiece.FACES, true, true, TeamDemo::moods));
        Scenes.add("team.stillline", "Team panel, three moods, compact", () -> start("skb", TeamPiece.LINE, true, true, TeamDemo::moods));
        Scenes.add("team.frozen", "Team panel in Meltdown", () -> start("md", TeamPiece.FACES, true, false, TeamDemo::frozen));
        Scenes.add("team.hidden", "Team panel without hearts", () -> start("pkw", TeamPiece.FACES, false, false, TeamDemo::course));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> tick());
    }

    private static void start(String game, int style, boolean hearts, boolean distance, Script play) {
        CrownState.clear();
        Demo.start(game);
        CAST.clear();
        for (Demo.Member m : Demo.roster()) {
            if (m.team.equals("blue") && !m.id.equals(CrownState.selfId())) CAST.add(new Part(m));
        }
        script = play;
        told = hearts;
        play.play(CAST, 0f);
        TeamPanel.beginDemo(style, new TeamPanel.Rules(true, hearts, distance));
        Demo.push();
        sendVitals();
    }

    /** Runs after {@link Demo}'s own tick, so the hearts it just sent are replaced before they are drawn. */
    private static void tick() {
        if (script == null) return;
        if (!Demo.active() || CAST.size() < 3 || !Demo.roster().contains(CAST.getFirst().member)) {
            script = null;
            return;
        }
        script.play(CAST, Demo.seconds() % LOOP);
        sendVitals();
    }

    private static void sendVitals() {
        JsonObject all = new JsonObject();
        for (Part p : CAST) {
            JsonArray v = new JsonArray();
            v.add(told ? p.member.health : 0f);
            v.add(told ? 20f : 0f);
            v.add(p.gold);
            v.add(p.extra);
            all.add(p.member.id.toString(), v);
        }
        CrownState.accept("vitals", all.toString());
    }

    private static void fight(List<Part> mates, float t) {
        Part a = mates.get(0), b = mates.get(1), c = mates.get(2);
        a.is("alive", t < 6f ? 20f : t < 7f ? 13f : t < 14f ? 15f : 19f, t > 14f && t < 22f ? 4f : 0f, "");
        a.member.kills = t < 9f ? 2 : 3;
        b.is("alive", t < 7.5f ? 17f : t < 8.2f ? 9f : t < 15f ? 4f : t < 17f ? 9f : 14f, 0f, "");
        c.is(t < 11.6f ? "alive" : "out", t < 10f ? 12f : t < 11f ? 5f : t < 11.6f ? 0f : 20f, 0f, "");
    }

    private static void moods(List<Part> mates, float t) {
        mates.get(0).is("alive", 17f, 4f, "");
        mates.get(1).is("alive", 5f, 0f, "");
        mates.get(2).is("out", 20f, 0f, "");
    }

    private static void frozen(List<Part> mates, float t) {
        mates.get(0).is("alive", 20f, 0f, t < 5f ? "" : t < 9f ? "frozen" : t < 20f ? "warming " + (int) ((t - 9f) / 11f * 20f) * 5 + "%" : "");
        mates.get(1).is(t < 14f ? "alive" : "off", 16f, 0f, "");
        mates.get(2).is("alive", 11f, 0f, "");
    }

    private static void course(List<Part> mates, float t) {
        mates.get(0).is(t < 7f ? "alive" : "done", 20f, 0f, t < 2f ? "" : "ending");
        mates.get(1).is("alive", 20f, 0f, t < 5f ? "" : "bonus");
        mates.get(2).is(t < 11f ? "alive" : "off", 20f, 0f, "");
    }
}
