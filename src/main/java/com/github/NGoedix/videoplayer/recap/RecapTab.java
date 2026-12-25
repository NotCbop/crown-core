package com.github.NGoedix.videoplayer.recap;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** What the sequence folds into: a small tab at the edge that opens the full results, for a while. */
final class RecapTab extends HudPiece {

    private static final long STAY = 45_000;

    private RecapData data;
    private long until;

    RecapTab() {
        super("recap.tab", "Results tab");
    }

    void show(RecapData d) {
        data = d;
        until = Motion.now() + STAY;
    }

    void hide() {
        until = 0;
    }

    private Component line() {
        return Type.body("Press " + Recap.key.getTranslatedKeyMessage().getString());
    }

    @Override
    public int width() {
        return 32 + Math.max(Type.width(Type.title("Results")) + 18, Type.width(line())) + 8;
    }

    @Override
    public int height() {
        return 26;
    }

    @Override
    public boolean wanted() {
        return Motion.now() < until;
    }

    @Override
    public float defaultX() {
        // The kill feed and the scoreboard have the other side.
        return 0f;
    }

    @Override
    public float defaultY() {
        return 0.17f;
    }

    @Override
    public void renderPreview(GuiGraphics g, float alpha, long now) {
        if (data == null) data = RecapSamples.sample("skb", false);
        render(g, alpha, now);
    }

    @Override
    public void render(GuiGraphics g, float alpha, long now) {
        if (data == null) return;
        int w = width();
        Kit.panel(g, 0, 0, w, 26, Ink.ROYAL, alpha, 3, Kit.TR, true);
        Games.Game game = data.info();
        if (game != null) {
            game.drawChecker(g, 1, 1, 24, 24, 0f, alpha);
            game.drawIcon(g, 5, 5, 16, alpha);
        }
        Type.on(g, Type.title("Results"), 31, 5, Ink.a(alpha, Ink.WHITE), Ink.ROYAL, Type.LEFT);
        RecapData.TeamLine mine = data.covered() ? null : data.myTeam();
        if (mine != null) Icon.place(g, data.gamePlace(mine), w - 21, -4, alpha, Ink.ROYAL);
        Type.on(g, line(), 31, 15, Ink.a(alpha, Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.LEFT);
    }
}
