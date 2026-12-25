package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Between the rounds: one island per round, worn down once it was played, with your place on top. */
final class RocketSpleefRounds {

    private static final int STEP = 58;
    private static final int TOP = 35;

    private final RocketSpleefIsland[] islands = new RocketSpleefIsland[3];
    private GameData data = GameData.EMPTY;
    private List<String> maps = List.of();
    private List<String> places = List.of();
    private boolean over;
    private int total;
    private UUID subject;

    int round() {
        return Math.max(1, maps.size());
    }

    void update(GameData data, long now) {
        int before = playedRounds();
        this.data = data;
        maps = data.all().strings("m");
        over = data.all().s("s", "").equals("break");
        total = data.all().i("tot", 0);
        look(Spectate.subject());
        // Another match: its islands are whole again.
        if (playedRounds() < before) Arrays.fill(islands, null);
        for (int i = 0; i < islands.length; i++) {
            boolean unknown = i >= round();
            if (islands[i] == null || islands[i].outline() && !unknown) {
                islands[i] = new RocketSpleefIsland(101 + i, unknown, played(i) ? 11 : 20, now);
            } else if (played(i)) {
                islands[i].setLeft(11, now);
            }
        }
    }

    private boolean played(int i) {
        return i < playedRounds();
    }

    private int playedRounds() {
        return round() - (over ? 0 : 1);
    }

    private void look(UUID who) {
        subject = who;
        places = data.player(who).strings("pl");
    }

    private int place(int i) {
        return CrownState.hideScores() || i >= places.size() ? 0 : (int) Double.parseDouble(places.get(i));
    }

    void draw(GuiGraphics g, int width, float alpha, int surface, long now) {
        if (!Spectate.subject().equals(subject)) look(Spectate.subject());
        for (int i = 0; i < islands.length; i++) {
            if (islands[i] == null) continue;
            int x = width / 2 + (i - 1) * STEP;
            // An outline kept at its first moment stays an outline: these rounds have not been decided.
            islands[i].draw(g, x, TOP, alpha, played(i) && i < round() - 1, islands[i].outline() ? 0 : now);
            if (played(i)) {
                Icon.place(g, place(i), x - 8, TOP - 17, alpha, surface);
            } else if (i == round() - 1) {
                CrownState.Player me = CrownState.player(subject);
                if (me == null) continue;
                Heads.framed(g, me.id(), me.name(), x - 9, TOP - 18, 16, me.teamInfo() == null ? Ink.ROYAL : me.teamInfo().rgb(), false, alpha);
            }
        }
    }

    /** The one sentence below the islands. */
    void line(GuiGraphics g, int width, int y, float alpha, int surface) {
        Type.on(g, Type.fit(sentence(), Type.TITLE, width - 16), width / 2f, y + 5, Ink.a(alpha, Ink.CREAM), surface, Type.CENTER);
    }

    private String sentence() {
        if (!over) return maps.isEmpty() ? "Get your rockets ready" : maps.getLast() + " is next";
        int place = place(round() - 1);
        if (place == 1) return who() + " made it to the end";
        if (place > 1 && total > place) return who() + " outlasted " + Type.count(total - place, "player", "players");
        return "Round " + round() + " is over";
    }

    private String who() {
        if (Spectate.watching() == null) return "You";
        CrownState.Player p = CrownState.player(subject);
        return p == null ? "They" : p.shownName();
    }
}
