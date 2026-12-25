package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.games.ParkourTagRound.Chase;
import com.github.NGoedix.videoplayer.hud.games.ParkourTagRound.Runner;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.gui.GuiGraphics;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** For a team on its break round and for spectators: every arena at once, runners against runners. */
final class ParkourTagDomes {

    private static final int ROW = 13;
    private static final int MIDDLE = 28;

    private final Map<UUID, Motion.Glide> out = new HashMap<>();

    static int height(ParkourTagRound round) {
        return 25 + Math.max(1, round.arenas().size()) * ROW;
    }

    void draw(GuiGraphics g, ParkourTagRound round, GameData data, int width, int surface, float alpha) {
        List<Chase[]> arenas = round.arenas();
        for (int i = 0; i < arenas.size(); i++) {
            Chase a = arenas.get(i)[0], b = arenas.get(i)[1];
            int y = 21 + i * ROW;
            int half = (width - 12 - MIDDLE) / 2;
            // a hunts b's runners, so each side shows its own runners next to its own colour
            side(g, b, data, 6, y, half, false, alpha);
            side(g, a, data, width - 6 - half, y, half, true, alpha);
            score(g, a, b, data, width / 2, y + 2, surface, alpha);
        }
    }

    /** @param chase the hunt this side's runners are fleeing from */
    private void side(GuiGraphics g, Chase chase, GameData data, int x, int y, int w, boolean right, float alpha) {
        CrownState.Team team = chase.prey();
        if (right) Kit.stripLeft(g, x, y, w, ROW - 1, team.rgb(), alpha, 5);
        else Kit.strip(g, x, y, w, ROW - 1, team.rgb(), alpha, 5);
        Teams.emblem(g, team, right ? x + w - 13 : x + 1, y - 1, 13, false, alpha);
        int i = 0;
        for (Runner r : chase.runners()) {
            int hx = right ? x + w - 26 - i * 11 : x + 16 + i * 11;
            float gone = out.computeIfAbsent(r.player().id(), k -> new Motion.Glide(500f)).to(r.running() ? 0f : 1f);
            ParkourTagLane.face(g, r.player(), hx, y + 1 + gone, 8, false, !r.running(), alpha);
            i++;
        }
    }

    /** Tags made, the side that already won its round in gold. */
    private static void score(GuiGraphics g, Chase a, Chase b, GameData data, int x, int y, int surface, float alpha) {
        if (a.runners().isEmpty() || b.runners().isEmpty()) {
            Icon.sized(g, "hunter", x - 5, y - 1, 10f, alpha * 0.8f);
            return;
        }
        number(g, a, data, x - 8, y, surface, alpha);
        number(g, b, data, x + 9, y, surface, alpha);
        Type.on(g, Type.title("-"), x + 1, y, Ink.a(alpha, Ink.quietOn(surface)), surface, Type.CENTER);
    }

    private static void number(GuiGraphics g, Chase chase, GameData data, int x, int y, int surface, float alpha) {
        boolean won = data.team(chase.hunters().id()).s("w", "").equals("W");
        Type.on(g, Type.title(Type.number(chase.caught())), x, y, Ink.a(alpha, won ? Ink.GOLD : Ink.CREAM), surface, Type.CENTER);
    }
}
