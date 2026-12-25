package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Map;
import java.util.UUID;

/**
 * Draws the {@link BattleBoxDuel}: two halves that are each other's half turn, the gold seam between them and the
 * gold plate that names the moment. A new opponent's half slides in from the edge and meets the seam.
 */
final class BattleBoxCard {

    static final int W = 160, H = 66;

    /** How long the result stays up before the next opponent takes the other half. */
    private static final long RESULT_MS = 3500;
    private static final int TOP = 10, HALF_H = 54;
    private static final int PLATE_Y = 2;

    private final BattleBoxSide left = new BattleBoxSide(false, W, TOP, HALF_H);
    private final BattleBoxSide right = new BattleBoxSide(true, W, TOP, HALF_H);

    private BattleBoxDuel duel;
    /** What was on screen last, still needed while the card leaves. */
    private BattleBoxDuel drawn;
    private GameData seenGame;
    private Map<UUID, CrownState.Player> seenPlayers;
    private Iterable<CrownState.Team> seenTeams;
    private UUID seenSubject;
    private long overAt;

    /** 1 while the "vs" is up, 0 while the two scores stand in its place. */
    private final Motion.Glide versus = new Motion.Glide(500f, 1f);
    private final Motion.Glide plateWidth = new Motion.Glide(420f);
    private String label = "", labelWas = "";
    private long labelAt;

    boolean ready() {
        refresh();
        return duel != null;
    }

    private void refresh() {
        UUID subject = Spectate.subject();
        if (CrownState.game() == seenGame && CrownState.players() == seenPlayers && CrownState.teams() == seenTeams
                && subject.equals(seenSubject)) return;
        seenGame = CrownState.game();
        seenPlayers = CrownState.players();
        seenTeams = CrownState.teams();
        seenSubject = subject;
        BattleBoxDuel now = BattleBoxDuel.read();
        // Keep the last picture for the way out.
        if (now == null) {
            if (!seenGame.id().equals("bb") || seenGame.all().s("ph", "").isEmpty()) duel = null;
            return;
        }
        boolean over = now.stage() == BattleBoxDuel.Stage.OVER;
        if (!over) overAt = 0;
        else if (overAt == 0) overAt = Motion.now();
        duel = now;
    }

    void render(GuiGraphics g, float alpha, long now) {
        BattleBoxDuel d = duel;
        if (d == null && drawn == null) return;
        if (d == null) d = drawn;
        drawn = d;

        BattleBoxDuel.Stop next = d.next();
        boolean over = d.stage() == BattleBoxDuel.Stage.OVER;
        boolean ahead = over && next != null && now - overAt > RESULT_MS;
        boolean scores = !ahead && d.right() != null && d.stage() != BattleBoxDuel.Stage.VERSUS;
        int outcome = ahead ? 0 : d.outcome();

        left.show(ahead ? d.own() : d.left(), d.leftBlocks(), d.rightBlocks(), outcome, now);
        right.show(ahead ? next.team() : d.right(), d.rightBlocks(), d.leftBlocks(), -outcome, now);
        label(label(d, over, ahead, next), now);
        float vs = versus.to(scores ? 0f : 1f);

        Kit.cut(g, 1, TOP + 2, W, HALF_H, 4, Kit.DIAGONAL, Ink.a(alpha * 0.26f, 0x050914), Ink.a(alpha * 0.26f, 0x050914));
        right.surface(g, alpha, now);
        left.surface(g, alpha, now);
        seam(g, alpha);
        right.content(g, alpha, vs, now);
        left.content(g, alpha, vs, now);
        if (right.occupied()) versus(g, alpha, vs);
        plate(g, alpha, now);
    }

    private static String label(BattleBoxDuel d, boolean over, boolean ahead, BattleBoxDuel.Stop next) {
        if (ahead) return next.team() == null ? "Break next" : "Up next";
        if (d.onBreak()) return "Break round";
        if (!over) return "Round " + d.round();
        if (d.own() == null) return "Round over";
        return d.outcome() > 0 ? "Round won" : d.outcome() < 0 ? "Round lost" : "Round drawn";
    }

    private void label(String text, long now) {
        if (text.equals(label)) return;
        labelWas = label;
        label = text;
        labelAt = now;
    }

    /** The gold line the halves meet on. */
    private void seam(GuiGraphics g, float alpha) {
        band(g, -2.5f, 2.5f, TOP, TOP + HALF_H, Ink.a(alpha, Ink.GOLD_OUTLINE));
        band(g, -1.5f, 1.5f, TOP + 1, TOP + HALF_H - 1, Ink.a(alpha, Ink.GOLD_WARM));
        band(g, -1.5f, -0.5f, TOP + 1, TOP + HALF_H - 1, Ink.a(alpha, Ink.GOLD_LIGHT));
    }

    private static void band(GuiGraphics g, float from, float to, float y0, float y1, int argb) {
        float a = BattleBoxSide.seamX(W, TOP, HALF_H, y0), b = BattleBoxSide.seamX(W, TOP, HALF_H, y1);
        Draw.quad(g, argb, a + from, y0, b + from, y1, b + to, y1, a + to, y0);
    }

    private void versus(GuiGraphics g, float alpha, float vs) {
        float a = alpha * Ink.clamp01(vs * 1.6f - 0.6f);
        if (a < 0.02f) return;
        int w = 27, x = W / 2 - 13, y = TOP + 16;
        Kit.plate(g, x, y, w, 15, a, Kit.ALL, -1f);
        Kit.plateText(g, Type.title("vs"), x + w / 2f + 0.5f, y + 3, a, Type.CENTER);
    }

    private void plate(GuiGraphics g, float alpha, long now) {
        int textW = Type.width(Type.title(label));
        int w = Math.round(plateWidth.to(textW + 25) / 2f) * 2;
        int x = W / 2 - w / 2;
        float glint = labelWas.isEmpty() ? -1f : Motion.progress(now, labelAt, 150, 650);
        Kit.plate(g, x, PLATE_Y, w, 15, alpha, Kit.BOTTOM, glint >= 1f || Motion.reduced() ? -1f : glint);
        float in = Motion.progress(now, labelAt, 120, 260), out = 1f - Motion.progress(now, labelAt, 0, 130);
        float mid = W / 2f + 5f;
        if (out > 0f && !labelWas.isEmpty()) Kit.plateText(g, Type.title(labelWas), mid, PLATE_Y + 3, alpha * out, Type.CENTER);
        Kit.plateText(g, Type.title(label), mid, PLATE_Y + 3, alpha * in, Type.CENTER);
        Games.of("bb").drawIcon(g, x - 4, PLATE_Y - 2, 16, alpha);
    }
}
