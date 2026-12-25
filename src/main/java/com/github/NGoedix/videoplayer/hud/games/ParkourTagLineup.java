package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.FontDescription;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Before the round: the team lined up with the hunts everybody has left, because running out of good hunters is how
 * this game is lost, and under it the way through the rounds so far.
 */
final class ParkourTagLineup {

    private static final int HUNTS = 4;

    private final Map<UUID, Motion.Glide> steps = new HashMap<>();

    void draw(GuiGraphics g, ParkourTagRound round, GameData data, int width, int surface, float alpha) {
        CrownState.Team team = round.hunts() ? round.own().hunters() : round.own().prey();
        List<CrownState.Player> members = team.players();
        int n = Math.max(1, Math.min(5, members.size()));
        int pitch = Math.min(40, (width - 12) / n);
        int x = (width - pitch * n) / 2;
        for (int i = 0; i < n && i < members.size(); i++) {
            member(g, members.get(i), data, round, x + pitch * i, pitch, surface, alpha);
        }
        CrownState.Player enemy = enemyHunter(round);
        String line = enemy != null ? enemyLine(enemy.shownName(), round.hunts(), width - 16) : "Everyone can hunt " + HUNTS + " times";
        Type.on(g, Type.fit(line, FontDescription.DEFAULT, width - 16), width / 2f, 51,
                Ink.a(alpha, enemy != null ? Ink.CREAM : Ink.quietOn(surface)), surface, Type.CENTER);
        road(g, round, data, team, width, surface, alpha);
    }

    /** Their hunter is after you only while you run; when you hunt, after the rest of your team. */
    private static String enemyLine(String name, boolean weHunt, int room) {
        String full = name + (weHunt ? " hunts your team" : " hunts you");
        return Type.width(Type.body(full)) <= room ? full : name + " hunts";
    }

    private static CrownState.Player enemyHunter(ParkourTagRound round) {
        return round.hunts() ? round.other().hunter() : round.own().hunter();
    }

    private void member(GuiGraphics g, CrownState.Player p, GameData data, ParkourTagRound round, int x, int pitch, int surface, float alpha) {
        GameData.Bag bag = data.player(p.id());
        boolean hunter = bag.s("r", "").equals("h");
        int left = hunts(p);
        float up = steps.computeIfAbsent(p.id(), k -> new Motion.Glide(450f, 0f)).to(hunter ? 1f : 0f);
        float hx = x + (pitch - 18) / 2f, hy = 21 - up * 2f;
        boolean me = round.subject().id().equals(p.id());
        ParkourTagLane.face(g, p, hx, hy, 16, me, left == 0 && !hunter, alpha);
        if (up > 0.02f) Icon.sized(g, "hunter", hx + 10, hy + 8 + (1f - up) * 5f, 12f, alpha * up);
        if (left >= 0) Kit.pips(g, x + (pitch - (HUNTS * 8 - 1)) / 2, 41, HUNTS, left, alpha, surface);
    }

    /** The server tells only their own team; -1 when it does not say. */
    private static int hunts(CrownState.Player p) {
        return Math.min(HUNTS, OwnTeam.data("pkt").player(p.id()).i("hl", -1));
    }

    /** One stop a round: whom they met and how it went, a gold setting for now, empty ones for what is to come. */
    private void road(GuiGraphics g, ParkourTagRound round, GameData data, CrownState.Team team, int width, int surface, float alpha) {
        List<ParkourTagRound.Past> past = ParkourTagRound.road(data, team);
        int total = Math.max(past.size() + 1, Math.min(40, data.all().i("of", 0)));
        int well = Ink.dark(surface, 0.45f);
        Kit.well(g, 5, 62, width - 10, 24, surface, alpha);
        float pitch = Math.min(18f, (width - 22f) / total);
        float x = width / 2f - pitch * total / 2f;
        Draw.rect(g, x + pitch / 2f, 81, pitch * (total - 1), 1, Ink.a(alpha, Ink.light(well, 0.25f)));
        for (int i = 0; i < total; i++) {
            int cx = Math.round(x + pitch * (i + 0.5f));
            if (i < past.size()) {
                stop(g, past.get(i), cx, well, alpha);
            } else if (i == past.size()) {
                Teams.emblem(g, round.hunts() ? round.own().prey() : round.own().hunters(), cx - 8, 62, 16, false, alpha);
                Kit.rhombus(g, cx - 3, 78, 7, Ink.a(alpha, Ink.WHITE));
                Kit.rhombus(g, cx - 2, 79, 5, Ink.a(alpha, surface));
            } else {
                Kit.rhombus(g, cx - 2, 79, 5, Ink.a(alpha, Ink.light(well, 0.25f)));
            }
        }
    }

    private static void stop(GuiGraphics g, ParkourTagRound.Past past, int cx, int well, float alpha) {
        boolean won = past.result().equals("W");
        CrownState.Team met = CrownState.team(past.opponent());
        if (met != null) Teams.emblem(g, met, cx - 5, 66, 10, !won, alpha);
        if (won) {
            Kit.diamond(g, cx - 3, 78, 7, alpha);
        } else {
            int rgb = past.result().equals("L") ? Ink.BAD : Ink.light(well, 0.55f);
            Kit.rhombus(g, cx - 3, 78, 7, Ink.a(alpha, Ink.dark(rgb, 0.6f)));
            Kit.rhombus(g, cx - 2, 79, 5, Ink.a(alpha, rgb));
        }
    }
}
