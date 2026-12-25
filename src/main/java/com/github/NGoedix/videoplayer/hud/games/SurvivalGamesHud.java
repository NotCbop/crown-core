package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Games;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Survival Games: who is still standing, and the border closing in on them.
 *
 * <p>Keys from the collector: {@code g.st} stage of the timetable ({@link SurvivalGamesClock}, missing before the
 * start), {@code g.cap} the hearts left to everyone in overtime, {@code g.sq} the border is a square; {@code p.pl} the place
 * of a player who is out.
 */
public final class SurvivalGamesHud extends GameHud {

    public SurvivalGamesHud() {
        super("sg");
    }

    @Override
    public List<HudPiece> pieces() {
        Scenes.add("hud.sg.storm", "Survival Games, caught outside", () -> SurvivalGamesDemo.start(16f, false));
        Scenes.add("hud.sg.end", "Survival Games, last stand", () -> SurvivalGamesDemo.start(30f, false));
        Scenes.add("hud.sg.out", "Survival Games, eliminated", () -> SurvivalGamesDemo.start(24f, true));
        return List.of(new Arena());
    }

    @Override
    public void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        SurvivalGamesDemo.fill(g, players, t);
    }

    /** What there is to say right now: a line and the big words under it, red when you have to act this second. */
    private record Word(String caption, String big, int rgb, boolean danger) {}

    private final class Arena extends Piece {
        private static final int WIDTH = 170;
        private static final int HEIGHT = 84;
        private static final int PANEL_W = 166;
        private static final int PANEL_TOP = 4;
        private static final int PANEL_H = 78;
        private static final int LEFT = 5;
        private static final int HOT = 0xB3231A;

        private final int rgb = Games.of("sg").rgb();
        private final int surface = Ink.dark(rgb, 0.46f);
        private final SurvivalGamesClock clock = new SurvivalGamesClock();
        private final SurvivalGamesCrowd crowd = new SurvivalGamesCrowd();
        private final SurvivalGamesMap map = new SurvivalGamesMap();
        private final SurvivalGamesDrops drops = new SurvivalGamesDrops();
        private final Motion.Glide heat = new Motion.Glide(500f, 0f);

        private GameData shown = GameData.EMPTY;
        private Map<UUID, CrownState.Player> judged = Map.of();
        private CrownState.Player hunter;
        private Word word, before;
        private long wordAt;

        Arena() {
            super("arena", "Border and survivors");
        }

        @Override
        public int width() {
            return WIDTH;
        }

        @Override
        public int height() {
            return HEIGHT;
        }

        /** On a narrow screen there is no room beside the hotbar, so the piece goes above it and the hearts. */
        @Override
        public int bottomMargin() {
            return clearOfHotbar();
        }

        @Override
        public void render(GuiGraphics g, float alpha, long now) {
            // While it slides out the game's data is already gone: it leaves with the last picture.
            boolean fresh = wanted() || Hud.editing;
            if (fresh) {
                shown = data();
                clock.update(shown.all().i("st", -1));
                if (Demo.active()) clock.jump(SurvivalGamesDemo.second());
                findHunter();
                crowd.update(hunter == null ? null : hunter.id());
            }
            GameData.Bag all = shown.all();

            UUID subject = Spectate.subject();
            CrownState.Player player = CrownState.player(subject);
            CrownState.Team team = player == null ? null : player.teamInfo();
            boolean out = player == null || player.status() != CrownState.Status.ALIVE;
            boolean square = all.b("sq", false);
            SurvivalGamesMap.Spot spot = clock.started() ? spotOf(subject) : null;

            if (fresh || word == null) turn(wording(all, subject, out, spot, square), now);
            int field = Ink.mix(surface, HOT, heat.to(word.danger ? 1f : 0f));
            Kit.panel(g, 0, PANEL_TOP, PANEL_W, PANEL_H, field, alpha);
            words(g, field, alpha, now);
            crowd.render(g, LEFT, PANEL_TOP + 34, team == null ? "" : team.id(), field, alpha);
            map.render(g, WIDTH - SurvivalGamesMap.SIZE, 0, clock, square, spot, out, team == null ? Ink.CREAM : team.rgb(),
                    mates(player), crates(now), rgb, alpha);
        }

        // ---- top hunter ----

        /** Most kills of those still in it; on a tie whoever had them first keeps the crown. */
        private void findHunter() {
            Map<UUID, CrownState.Player> players = CrownState.players();
            if (players == judged) return;
            judged = players;
            UUID was = hunter == null ? null : hunter.id();
            CrownState.Player best = was == null ? null : players.get(was);
            if (best != null && best.status() != CrownState.Status.ALIVE) best = null;
            for (CrownState.Player p : players.values()) {
                if (p.status() == CrownState.Status.ALIVE && (best == null || p.kills() > best.kills())) best = p;
            }
            hunter = best == null || best.kills() == 0 ? null : best;
        }

        // ---- who and what is on the map ----

        private SurvivalGamesMap.Spot spotOf(UUID id) {
            if (Demo.active()) return id.equals(CrownState.selfId()) ? SurvivalGamesDemo.you() : null;
            Minecraft mc = Minecraft.getInstance();
            Player player = mc.level == null ? null : mc.level.getPlayerByUUID(id);
            if (player == null) return null;
            float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            Vec3 at = player.getPosition(partial);
            return new SurvivalGamesMap.Spot(at.x, at.z, player.getViewYRot(partial));
        }

        /** Only the team's own players: the map must not give an opponent away. */
        private List<SurvivalGamesMap.Spot> mates(CrownState.Player player) {
            if (player == null || !clock.started()) return List.of();
            if (Demo.active()) return SurvivalGamesDemo.mates();
            List<SurvivalGamesMap.Spot> out = new ArrayList<>(3);
            for (CrownState.Player mate : CrownState.members(player.team())) {
                if (mate.id().equals(player.id()) || mate.status() != CrownState.Status.ALIVE) continue;
                SurvivalGamesMap.Spot spot = spotOf(mate.id());
                if (spot != null) out.add(spot);
            }
            return out;
        }

        private List<SurvivalGamesMap.Crate> crates(long now) {
            if (!clock.started()) return List.of();
            return Demo.active() ? SurvivalGamesDemo.crates(clock.dropLandsIn()) : drops.around(clock.dropLandsIn(), now);
        }

        // ---- the words ----

        private Word wording(GameData.Bag all, UUID subject, boolean out, SurvivalGamesMap.Spot spot, boolean square) {
            if (!clock.started()) return new Word("Cages open soon", "Get ready", Ink.GOLD, false);
            if (out) {
                int place = CrownState.hideScores() ? 0 : shown.player(subject).i("pl", 0);
                return place > 0 ? new Word(subject.equals(CrownState.selfId()) ? "You finished" : "Finished", Type.ordinal(place), Ink.GOLD, false)
                        : new Word("Players left", String.valueOf(crowd.alive()), Ink.GOLD, false);
            }
            float away = spot == null ? -1f : spot.fromCentre(square);
            int over = (int) Math.ceil(away - clock.radius());
            if (over > 0) return new Word("Get back inside", Type.count(over, "block", "blocks"), Ink.GOLD_LIGHT, true);
            if (clock.stage() >= SurvivalGamesClock.LAST_STAND) {
                int cap = all.i("cap", 10);
                return cap < 10 ? new Word("Health limit", Type.count(cap, "heart", "hearts"), Ink.WARN, false)
                        : new Word("Border stays here", "Last ring", Ink.GOLD, false);
            }
            if (clock.stage() == 0) return new Word("No fighting yet", "Go loot", Ink.GOLD, false);
            if (spot == null) return new Word("Players left", String.valueOf(crowd.alive()), Ink.GOLD, false);
            int gap = (int) Math.ceil(away - clock.nextRadius());
            return gap > 0 ? new Word("To the next ring", Type.count(gap, "block", "blocks"), Ink.WARN, false)
                    : new Word("In the next ring", "Safe", Ink.GOOD, false);
        }

        /** Another caption is another subject: the old one leaves and the new one slides in. A new number just changes. */
        private void turn(Word next, long now) {
            if (word != null && !word.caption.equals(next.caption)) {
                before = word;
                wordAt = now;
            }
            word = next;
        }

        private void words(GuiGraphics g, int field, float alpha, long now) {
            float p = Motion.progress(now, wordAt, 90, 420), gone = Motion.progress(now, wordAt, 0, 160);
            if (before != null && gone < 1f) word(g, before, field, alpha * (1f - gone), 0f);
            word(g, word, field, before == null ? alpha : alpha * p, before == null ? 0f : Motion.slide(p, 10f));
        }

        private void word(GuiGraphics g, Word w, int field, float alpha, float shift) {
            g.pose().pushMatrix();
            g.pose().translate(shift, 0f);
            Type.on(g, Type.body(w.caption), LEFT, PANEL_TOP + 4, Ink.a(alpha, Ink.CREAM), field, Type.LEFT);
            Type.big(g, Type.title(w.big), LEFT + 1, PANEL_TOP + 14, 2, Ink.a(alpha, w.rgb), Ink.GOLD_OUTLINE, Type.LEFT);
            g.pose().popMatrix();
        }
    }
}
