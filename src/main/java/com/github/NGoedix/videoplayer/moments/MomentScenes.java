package com.github.NGoedix.videoplayer.moments;

import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import java.util.ArrayList;
import java.util.List;

/** {@code moment.<type>} for each kind and {@code moments} for all of them in turn, sent the way the plugin does it. */
final class MomentScenes {

    private static final long EVERY = 3500;

    private static final List<Runnable> TOUR = new ArrayList<>();
    private static int next = -1;
    private static long nextAt;

    private MomentScenes() {}

    static void register() {
        scene("team_wipe", "Another team is wiped out", () -> shot("team_wipe", "pink", "red", "",
                "Pink Parrots are out", "Oatmilk got the last one", 6));
        scene("own_wipe", "Your team is wiped out", () -> shot("team_wipe", "blue", "orange", "",
                "Your team is out", "Orange Ocelots got all four of you", 5));
        scene("last_standing", "You are the last of your team", () -> shot("last_standing", "blue", "", me(),
                "Last one left", "6 other teams still in", 0));
        scene("last_mate", "A teammate is the last one", () -> shot("last_standing", "blue", "", mate(),
                mate() + " is your last one", "6 other teams still in", 0));
        scene("clutch", "You win it alone", () -> shot("clutch", "blue", "red", me(),
                "You clutched it", "One against three on 1.5 hearts", 3));
        scene("clutch_other", "Somebody wins it alone", () -> shot("clutch", "yellow", "red", "OskarPlays",
                "OskarPlays clutched it", "One against two for Yellow Yaks", 2));
        scene("flawless", "A round without a loss", () -> shot("flawless", "blue", "", "",
                "Blue Bats lost nobody", "Round 2 won with all four standing", 0));
        scene("overtake", "Your team moves up", () -> shot("overtake", "blue", "aqua", "",
                "Past Aqua Axolotls", "Now 3rd in Sky Battle", 3));
        scene("round_win", "A round is won", () -> shot("round_win", "lime", "", "",
                "Lime Llamas win round 2", "Last team standing", 0));
        scene("personal_best", "A personal record", () -> Moments.show("personal_best", "Your best yet",
                "11 kills, two more than before", CrownState.myTeam()));
        Scenes.add("moment.queue", "Seven moments at once", () -> {
            prepare();
            for (String team : new String[]{"red", "pink", "green", "cyan", "purple"}) {
                shot("team_wipe", team, "", "", CrownState.team(team).name() + " are out", "4 teams left", 4);
            }
            shot("overtake", "blue", "aqua", "", "Past Aqua Axolotls", "Now 3rd in Sky Battle", 3);
            shot("last_standing", "blue", "", me(), "Last one left", "4 other teams still in", 0);
        });
        Scenes.add("moments", "Every Crown moment in turn", () -> {
            prepare();
            next = 0;
            nextAt = 0;
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> tour());
    }

    private static void scene(String id, String title, Runnable shot) {
        TOUR.add(shot);
        Scenes.add("moment." + id, title, () -> {
            next = -1;
            prepare();
            shot.run();
        });
    }

    private static void prepare() {
        if (!CrownState.known()) Demo.start("skb");
        Moments.clear();
    }

    private static void tour() {
        long now = Motion.now();
        if (next < 0 || now < nextAt) return;
        if (next == TOUR.size() || !CrownState.known()) {
            next = -1;
            return;
        }
        TOUR.get(next++).run();
        nextAt = now + EVERY;
    }

    private static String me() {
        CrownState.Player me = CrownState.me();
        return me == null ? "" : me.name();
    }

    private static String mate() {
        CrownState.Team team = CrownState.myTeam();
        if (team != null) for (CrownState.Player p : team.players()) if (!p.isMe()) return p.name();
        return "";
    }

    private static void shot(String type, String team, String other, String name, String title, String text, int value) {
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        o.addProperty("team", team);
        if (!other.isEmpty()) o.addProperty("other", other);
        CrownState.Player player = name.isEmpty() ? null : CrownState.playerByName(name);
        if (player != null) {
            o.addProperty("player", player.id().toString());
            o.addProperty("name", name);
        }
        o.addProperty("title", title);
        o.addProperty("text", text);
        if (value > 0) o.addProperty("value", value);
        CrownState.accept("moment", o.toString());
    }
}
