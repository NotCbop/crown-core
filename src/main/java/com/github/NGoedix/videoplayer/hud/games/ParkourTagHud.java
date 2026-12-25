package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.hud.games.ParkourTagRound.Chase;
import com.github.NGoedix.videoplayer.hud.games.ParkourTagRound.Stage;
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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Parkour Tag: the card is the chase itself. Red-handed while you hunt, the game's violet while you run; the hunt in
 * the other dome runs along underneath, because the round goes to whichever hunter is done first.
 */
public final class ParkourTagHud extends GameHud {

    /** The magenta of the pack's tagging hand, and the darker square of the game's checker. */
    private static final int HUNTING = 0xA81B52;
    private static final int RUNNING = 0x504AAE;
    private static final int WIDTH = 172;
    private static final int HEIGHT = 90;
    /** What the plate can hold beside the opponent's emblem. */
    private static final int TITLE_ROOM = WIDTH - 58;

    private final ParkourTagDemo demo = new ParkourTagDemo();

    public ParkourTagHud() {
        super("pkt");
    }

    @Override
    public List<HudPiece> pieces() {
        CrownState.listen(new Records());
        Scenes.add("hud.pkt.run", "Parkour Tag HUD, running", () -> startDemo(ParkourTagDemo.Start.RUN));
        Scenes.add("hud.pkt.end", "Parkour Tag HUD, round over", () -> startDemo(ParkourTagDemo.Start.END));
        Scenes.add("hud.pkt.domes", "Parkour Tag HUD, break round", () -> startDemo(ParkourTagDemo.Start.BREAK));
        return List.of(new Card());
    }

    private void startDemo(ParkourTagDemo.Start start) {
        demo.next(start);
        Demo.start(game);
    }

    @Override
    public void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        demo.fill(g, teams, players, t);
    }

    private enum View { LINEUP, CHASE, DOMES }

    private final class Card extends Piece {

        private final ParkourTagLane ownLane = new ParkourTagLane(true);
        private final ParkourTagLane otherLane = new ParkourTagLane(false);
        private final ParkourTagLineup lineup = new ParkourTagLineup();
        private final ParkourTagDomes domes = new ParkourTagDomes();

        private final Motion.Glide hunting = new Motion.Glide(500f);
        private final Motion.Glide plate = new Motion.Glide(450f);
        private String title = "";
        private long titleAt;
        private View view;
        private View leaving;
        private long viewAt;
        private float elapsed;

        private ParkourTagRound round;
        /** What the picture shows: stays the old round while that picture fades out. */
        private ParkourTagRound drawn;
        private GameData drawnFrom;
        private GameData readFrom;
        private Map<UUID, CrownState.Player> readPlayers;
        private UUID readSubject;

        Card() {
            super("chase", "Parkour Tag");
        }

        @Override
        public int width() {
            return WIDTH;
        }

        @Override
        public int height() {
            return round != null && view == View.DOMES ? ParkourTagDomes.height(round) : HEIGHT;
        }

        /** On small windows the corner is under the end of the hotbar: then the card stands on top of hearts and food. */
        @Override
        public int bottomMargin() {
            return clearOfHotbar();
        }

        @Override
        public boolean wanted() {
            return super.wanted() && round().stage() != Stage.NONE && !round().arenas().isEmpty();
        }

        /** Read again only when the server said something new. */
        private ParkourTagRound round() {
            UUID subject = Spectate.subject();
            if (round == null || readFrom != data() || readPlayers != CrownState.players() || !subject.equals(readSubject)) {
                // On the way out the game's data is already gone: keep the last picture for the exit.
                if (round != null && !game.equals(data().id())) return round;
                readFrom = data();
                readPlayers = CrownState.players();
                readSubject = subject;
                round = ParkourTagRound.read(readFrom, subject);
            }
            return round;
        }

        @Override
        public void render(GuiGraphics g, float alpha, long now) {
            ParkourTagRound r = round();
            if (r.stage() == Stage.NONE || r.arenas().isEmpty()) return;
            show(viewOf(r), now);
            if (leaving == null) {
                drawn = r;
                drawnFrom = readFrom;
                readClock(r);
            }
            boolean hunter = r.own() != null && r.hunts();
            int surface = Ink.mix(RUNNING, HUNTING, hunting.to(hunter ? 1f : 0f));
            Kit.panel(g, 0, 7, WIDTH, height() - 7, surface, alpha, 4, Kit.DIAGONAL, true);
            header(g, r, alpha, now);
            float in = leaving == null ? Motion.outCubic(Motion.progress(now, viewAt, 0, 320)) : 1f - Motion.progress(now, viewAt, 0, 160);
            content(g, drawn, surface, alpha * in, now);
        }

        private View viewOf(ParkourTagRound r) {
            if (r.own() == null) return View.DOMES;
            return r.stage() == Stage.PICK ? View.LINEUP : View.CHASE;
        }

        /** The old picture fades before the new one arrives, so the two never lie over each other. */
        private void show(View wanted, long now) {
            if (view == null) {
                view = wanted;
                viewAt = now;
            } else if (leaving != null) {
                if (now - viewAt < 160) return;
                view = wanted;
                leaving = null;
                viewAt = now;
            } else if (view != wanted) {
                leaving = view;
                viewAt = now;
            }
        }

        private void content(GuiGraphics g, ParkourTagRound r, int surface, float alpha, long now) {
            if (alpha < 0.02f) return;
            if (view == View.DOMES) {
                domes.draw(g, r, drawnFrom, WIDTH, surface, alpha);
            } else if (r.own() == null) {
                return;
            } else if (view == View.LINEUP) {
                lineup.draw(g, r, drawnFrom, WIDTH, surface, alpha);
            } else {
                chases(g, r, surface, alpha, now);
            }
        }

        private void chases(GuiGraphics g, ParkourTagRound r, int surface, float alpha, long now) {
            boolean over = r.stage() == Stage.END;
            ownLane.draw(g, r.own(), r.subject().id(), 21, elapsed, over, surface, alpha, now);
            Kit.well(g, 4, 61, WIDTH - 8, 25, surface, alpha);
            otherLane.owner(r.hunts() ? "Theirs" : "Ours");
            otherLane.draw(g, r.other(), r.subject().id(), 63, elapsed, over, Ink.dark(surface, 0.4f), alpha, now);
        }

        // ---- the clock ----

        /** How long the runners have been running. The clock is gone for a moment around each end of the round. */
        private void readClock(ParkourTagRound r) {
            if (r.stage() == Stage.END) {
                elapsed = ParkourTagRound.LENGTH_MS;
            } else if (r.stage() != Stage.LIVE) {
                elapsed = 0f;
            } else {
                CrownState.Timer timer = CrownState.timer();
                // Until the first good reading the countdown's own clock may still be up.
                boolean ours = elapsed > 0f || timer.totalMs() >= 45_000;
                if (timer.shown() && ours) elapsed = Ink.clamp01(1f - timer.left() / (float) ParkourTagRound.LENGTH_MS) * ParkourTagRound.LENGTH_MS;
            }
        }

        // ---- the plate ----

        private void header(GuiGraphics g, ParkourTagRound r, float alpha, long now) {
            String text = title(r);
            if (!text.equals(title)) {
                title = text;
                titleAt = now;
            }
            CrownState.Team rival = r.own() == null ? null : r.hunts() ? r.own().prey() : r.own().hunters();
            Component line = Type.fit(title, Type.TITLE, TITLE_ROOM);
            int w = Math.round(plate.to(Type.width(line) + 25));
            float in = Motion.progress(now, titleAt, 60, 260);
            float glint = Motion.progress(now, titleAt, 200, 700);
            Kit.plate(g, 8, 0, w, 15, alpha, Kit.BOTTOM, glint >= 1f || Motion.reduced() ? -1f : glint);
            Kit.plateText(g, line, 25, 3, alpha * in, Type.LEFT);
            Icon.sized(g, r.own() == null ? "eye" : r.hunts() ? "hunter" : "runner", 5, -1, 16f, alpha);
            if (rival != null) Teams.emblem(g, rival, WIDTH - 20, 1, 16, false, alpha);
        }

        private String title(ParkourTagRound r) {
            if (r.own() == null) return r.subject() == null || r.subject().teamInfo() == null ? "All arenas" : "Break round";
            if (!r.result().isEmpty()) return r.result().equals("W") ? "Round won" : r.result().equals("L") ? "Round lost" : "Round drawn";
            boolean me = r.subject().isMe();
            CrownState.Player hunter = r.own().hunter();
            if (r.hunts()) return me ? huntTitle(r.own().prey().name()) : firstFitting(r.subject().shownName() + " hunts", r.subject().shownName());
            if (r.stage() == Stage.PICK) {
                CrownState.Player ours = r.other().hunter();
                return ours == null ? "Who hunts?" : firstFitting(ours.shownName() + " hunts", ours.shownName());
            }
            if (!me) return firstFitting(r.subject().shownName() + " runs", r.subject().shownName());
            return hunter == null ? "Run" : firstFitting("Run from " + hunter.shownName(), "Run!");
        }
    }

    /** Some seasonal team names are long; the article goes first. */
    private static String huntTitle(String team) {
        return firstFitting("Hunt the " + team, "Hunt " + team, team);
    }

    /** The longest wording the plate has room for, so that no name is ever cut. */
    private static String firstFitting(String... wordings) {
        for (String s : wordings) if (Type.width(Type.title(s)) <= TITLE_ROOM) return s;
        return wordings[wordings.length - 1];
    }

    /** Hands your finished hunts and the game's totals to the personal records. */
    private static final class Records implements CrownState.Listener {

        @Override
        public void onGame(GameData was, GameData now) {
            if (!"pkt".equals(now.id()) || Demo.active()) return;
            // The last round is counted in the same moment the results begin, after the phase has been told.
            if (CrownState.phase() == CrownState.Phase.RESULTS) totals(now.me());
            ParkourTagRound r = ParkourTagRound.read(now, CrownState.selfId());
            if (!r.hunts() || r.own() == null || !r.own().timed()) return;
            ParkourTagRound before = ParkourTagRound.read(was, CrownState.selfId());
            if (before.own() != null && before.hunts() && !before.own().done()) {
                PersonalBests.report("pkt", "hunt", "Fastest full hunt", r.own().lastTagMs(), true);
            }
        }

        @Override
        public void onEvent(CrownState.Event was, CrownState.Event now) {
            if (!"pkt".equals(now.game()) || now.phase() != CrownState.Phase.RESULTS || was.phase() == now.phase() || Demo.active()) return;
            totals(CrownState.game().me());
        }

        private static void totals(GameData.Bag me) {
            if (me.i("tg", 0) > 0) PersonalBests.report("pkt", "tags", "Most tags in a game", me.i("tg", 0), false);
            if (me.i("sv", 0) > 0) PersonalBests.report("pkt", "survived", "Most rounds survived", me.i("sv", 0), false);
        }
    }
}
