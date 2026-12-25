package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.records.PersonalBests;
import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Teams;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Meltdown: the arena seen from above, melting from the outside in, with the seconds that matter to you next to it and
 * your team as faces that freeze and thaw.
 */
public final class MeltdownHud extends GameHud {

    /** The demo scene being shown, and the one the next start of the demo is for. */
    private MeltdownDemo.Show show = MeltdownDemo.Show.ROUND, chosen = MeltdownDemo.Show.ROUND;
    private float shownFor = Float.MAX_VALUE;

    public MeltdownHud() {
        super("md");
    }

    @Override
    public List<HudPiece> pieces() {
        CrownState.listen(new Results());
        for (MeltdownDemo.Show s : MeltdownDemo.Show.values()) {
            if (s.scene == null) continue;
            Scenes.add("hud.md." + s.scene, "Meltdown HUD, " + s.title, () -> {
                chosen = s;
                Demo.start(game);
            });
        }
        return List.of(new Arena());
    }

    @Override
    public void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        if (t < shownFor) {
            show = chosen;
            chosen = MeltdownDemo.Show.ROUND;
        }
        shownFor = t;
        MeltdownDemo.fill(show, g, teams, players, t);
    }

    /** The freezes of a finished game may be a record. */
    private final class Results implements CrownState.Listener {
        @Override
        public void onEvent(CrownState.Event was, CrownState.Event now) {
            boolean over = was.phase() != CrownState.Phase.RESULTS && now.phase() == CrownState.Phase.RESULTS;
            if (!over || !game.equals(now.game()) || !game.equals(CrownState.game().id()) || Demo.active()) return;
            int freezes = CrownState.game().me().i("f", 0);
            if (freezes > 0) PersonalBests.report(game, "freezes", "Players frozen", freezes, false);
        }
    }

    /** What the big number says right now. */
    private record Reading(String caption, String big, int rgb, boolean danger) {}

    private final class Arena extends Piece {

        private static final int W = 172, H = 80;
        private static final int PANEL_X = 72, PANEL_Y = 7, LEFT = 86, RIGHT = 166;
        private static final int HOT = 0x9C1F12, QUIET = 0xCFEBFF;

        private final MeltdownArena arena = new MeltdownArena();
        private final MeltdownCrew crew = new MeltdownCrew();
        /** Where frozen players were last seen: ice does not walk, so they stay on the plan when out of sight. */
        private final Map<UUID, double[]> seenAt = new HashMap<>();
        private final Motion.Glide heat = new Motion.Glide(700f, 0f);

        private int round = -1;
        private long plateSince;
        private Reading now, before;
        private long turnedAt;

        private Arena() {
            super("arena", "Melting arena");
        }

        @Override
        public int width() {
            return W;
        }

        @Override
        public int height() {
            return H;
        }

        /** In small windows the corner reaches over the hotbar: then stand above it and the hunger bar. */
        @Override
        public int bottomMargin() {
            return clearOfHotbar();
        }

        @Override
        public void render(GuiGraphics g, float alpha, long time) {
            CrownState.Event event = CrownState.event();
            boolean live = event.phase() == CrownState.Phase.LIVE;
            if (event.round() != round) {
                round = event.round();
                plateSince = time;
                seenAt.clear();
                crew.clear();
            }
            arena.read(data(), CrownState.timer().left() / 1000f, live);

            UUID subject = Spectate.subject();
            CrownState.Player player = CrownState.player(subject);
            CrownState.Team team = player == null ? CrownState.myTeam() : CrownState.team(player.team());
            boolean playing = player != null && player.status() == CrownState.Status.ALIVE;
            double[] at = live && playing ? position(subject) : null;
            int here = at == null ? 0 : MeltdownArena.roomAt(at[0], at[1]);

            turn(read(player, playing && live ? crew.body(subject, time) : null, here), time);
            int surface = Ink.mix(Ink.NIGHT, HOT, heat.to(now.danger ? 1f : 0f));
            Kit.panel(g, PANEL_X, PANEL_Y, W - PANEL_X, H - PANEL_Y - 2, surface, alpha);
            plate(g, event, alpha, time);
            readings(g, surface, alpha, time);
            if (!live) frozen(g, subject, surface, alpha);
            if (team != null) {
                crew.draw(g, team.players(), subject, LEFT, 49, team.rgb(), surface, alpha, time);
            } else {
                emblems(g, alpha);
            }

            arena.draw(g, 0, 0, alpha, here);
            if (live && team != null) markers(g, team, subject, at, alpha);
        }

        // ---- the plan ----

        private void markers(GuiGraphics g, CrownState.Team team, UUID subject, double[] at, float alpha) {
            for (CrownState.Player p : team.players()) {
                if (p.id().equals(subject) || p.status() != CrownState.Status.ALIVE) continue;
                double[] pos = position(p.id());
                boolean frozen = data().player(p.id()).b("z", false);
                if (pos != null) MeltdownArena.marker(g, 0, 0, pos[0], pos[1], false, frozen, team.rgb(), alpha);
            }
            if (at != null) MeltdownArena.marker(g, 0, 0, at[0], at[1], true, false, team.rgb(), alpha);
        }

        /** Block coordinates of a player the client can see (or a frozen one it saw), else null. */
        private double[] position(UUID id) {
            GameData.Bag bag = data().player(id);
            Minecraft mc = Minecraft.getInstance();
            Player p = Demo.active() || mc.level == null ? null : mc.level.getPlayerByUUID(id);
            double[] pos = p != null ? new double[]{p.getX(), p.getZ()} : MeltdownDemo.position(bag);
            if (pos != null) seenAt.put(id, pos);
            else if (bag.b("z", false)) pos = seenAt.get(id);
            else seenAt.remove(id);
            return pos;
        }

        // ---- the number ----

        private Reading read(CrownState.Player player, MeltdownCrew.Body body, int here) {
            CrownState.Event event = CrownState.event();
            if (event.phase() == CrownState.Phase.COUNTDOWN) return calm("Doors open in", clock(CrownState.timer().left() / 1000f));
            if (event.phase() != CrownState.Phase.LIVE) return result(event, player);

            String winner = data().all().s("w", "");
            if (player != null && winner.equals(player.team())) return calm(player.isMe() ? "You survived" : "Survived", "Won");
            boolean core = here == MeltdownArena.CORE;
            float elapsed = arena.elapsed(here), left = (core ? MeltdownArena.MELT : MeltdownArena.CLOSED) - elapsed;
            boolean melting = elapsed > 0f && left > 0f, danger = melting && left < 22f;
            if (body != null && body.frozen && body.heat >= 0f) {
                float thaw = body.thawsIn();
                return thaw >= 0f ? new Reading("Thawing in", clock(thaw), Ink.WARN, danger)
                        : new Reading("Needs a heater", body.heat >= 5f ? Math.round(body.heat) + "%" : "Frozen", MeltdownArena.ICE_LIGHT, danger);
            }
            if (melting) {
                return new Reading(core ? "Floor gone in" : elapsed >= MeltdownArena.DOORS ? "Doors shut in" : "Get out in",
                        clock(left), danger ? Ink.GOLD_LIGHT : Ink.WARN, danger);
            }
            return calm("Teams left", Integer.toString(CrownState.teamsAlive()));
        }

        private Reading result(CrownState.Event event, CrownState.Player player) {
            int place = player == null || CrownState.hideScores() ? 0 : data().player(player.id()).i("pl", 0);
            if (place > 0) return calm(player.isMe() ? "You placed" : "Placed", Type.ordinal(place));
            return calm("Rounds done", event.round() + " of " + event.rounds());
        }

        private Reading calm(String caption, String big) {
            return new Reading(caption, big, Ink.GOLD, false);
        }

        private String clock(float seconds) {
            return Type.clock((long) (Math.max(0f, seconds) * 1000f));
        }

        /** Another caption is another subject: the old one leaves and the new one slides in. A new second just changes. */
        private void turn(Reading next, long time) {
            if (now != null && !now.caption.equals(next.caption)) {
                before = now;
                turnedAt = time;
            }
            now = next;
        }

        private void readings(GuiGraphics g, int surface, float alpha, long time) {
            float p = Motion.progress(time, turnedAt, 90, 420), gone = Motion.progress(time, turnedAt, 0, 160);
            if (before != null && gone < 1f) reading(g, before, surface, alpha * (1f - gone), -6f * Motion.in(gone));
            reading(g, now, surface, alpha * (before == null ? 1f : p), before == null ? 0f : Motion.slide(p, 10f));
        }

        private void reading(GuiGraphics g, Reading r, int surface, float alpha, float shift) {
            g.pose().pushMatrix();
            g.pose().translate(shift, 0f);
            Type.on(g, Type.body(r.caption), LEFT, 16, Ink.a(alpha, QUIET), surface, Type.LEFT);
            int edge = r.rgb == MeltdownArena.ICE_LIGHT ? MeltdownArena.ICE_EDGE : Ink.GOLD_OUTLINE;
            Type.big(g, Type.title(r.big), LEFT + 1, 26, 2, Ink.a(alpha, r.rgb), edge, Type.LEFT);
            g.pose().popMatrix();
        }

        // ---- the rest ----

        private void plate(GuiGraphics g, CrownState.Event event, float alpha, long time) {
            String round = "Round " + Math.max(1, event.round());
            Component text = Type.title(event.rounds() > 1 ? round + " of " + event.rounds() : round);
            int w = Type.width(text) + 16, x = W - 7 - w;
            float glint = Motion.progress(time, plateSince, 250, 900);
            Kit.plate(g, x, 0, w, 14, alpha, Kit.BOTTOM, glint < 1f ? glint : -1f);
            Kit.plateText(g, text, x + 8, 3, alpha, Type.LEFT);
        }

        /** Between rounds, next to the place: how many players this one has frozen in the game so far. */
        private void frozen(GuiGraphics g, UUID subject, int surface, float alpha) {
            int frozen = data().player(subject).i("f", 0);
            if (frozen == 0) return;
            Component text = Type.title("froze " + frozen);
            int x = RIGHT - Type.width(text);
            Type.on(g, text, x, 33, Ink.a(alpha, QUIET), surface, Type.LEFT);
            Icon.draw(g, "ice", x - 11, 32, alpha);
        }

        /** For viewers without a team: who is still in it. */
        private void emblems(GuiGraphics g, float alpha) {
            List<CrownState.Team> teams = CrownState.teams();
            for (int i = 0; i < Math.min(10, teams.size()); i++) {
                CrownState.Team t = teams.get(i);
                Teams.emblem(g, t, LEFT + 1 + i % 5 * 16, 45 + i / 5 * 15, 14, t.alive() == 0, alpha);
            }
        }
    }
}
