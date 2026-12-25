package com.github.NGoedix.videoplayer.hud.edit;

import com.github.NGoedix.videoplayer.scoreboard.BoardLayout;
import com.github.NGoedix.videoplayer.scoreboard.BroadcastBoard;
import net.minecraft.client.gui.GuiGraphics;

/**
 * The scoreboard. The game's HUD keeps drawing it underneath the editor ({@link BroadcastBoard#editing}), so this only
 * knows its box.
 */
final class BoardElement extends Element {

    private static final int M = BoardLayout.MARGIN;
    private Spot saved = spot();

    BoardElement() {
        super("board", "Scoreboard");
    }

    @Override
    boolean fades() {
        return false;
    }

    @Override
    boolean measure(int guiW, int guiH) {
        float[] b = BroadcastBoard.bounds();
        if (b == null) return false;
        x = b[0];
        y = b[1];
        w = b[2];
        h = b[3];
        return true;
    }

    @Override
    void draw(GuiGraphics g, float alpha, long now) {}

    @Override
    void moveTo(float left, float top, int guiW, int guiH) {
        float roomX = guiW - 2 * M - w, roomY = guiH - 2 * M - h;
        if (roomX > 0.5f) BoardLayout.anchorX = clamp((left - M) / roomX, 0f, 1f);
        if (roomY > 0.5f) BoardLayout.anchorY = clamp((top - M) / roomY, 0f, 1f);
        x = M + BoardLayout.anchorX * roomX;
        y = Math.max(M, M + BoardLayout.anchorY * roomY);
    }

    @Override
    float size() {
        return BoardLayout.scale;
    }

    @Override
    void size(float value) {
        float was = BoardLayout.scale;
        BoardLayout.setScale(value);
        w *= BoardLayout.scale / was;
        h *= BoardLayout.scale / was;
    }

    @Override
    boolean on() {
        return BroadcastBoard.userEnabled;
    }

    @Override
    Spot spot() {
        return new Spot(BoardLayout.anchorX, BoardLayout.anchorY, BoardLayout.scale, BroadcastBoard.userEnabled);
    }

    @Override
    void spot(Spot s) {
        BoardLayout.anchorX = clamp(s.x(), 0f, 1f);
        BoardLayout.anchorY = clamp(s.y(), 0f, 1f);
        BoardLayout.setScale(s.scale());
        BroadcastBoard.userEnabled = s.on();
    }

    @Override
    Spot home() {
        return new Spot(1f, 0.5f, 1f, true);
    }

    /**
     * Switching is what saves the board's file, place and size included. Switching it off also takes the box down, so
     * that waits until the editor has closed.
     */
    @Override
    void save() {
        if (spot().same(saved) || BroadcastBoard.editing && !BroadcastBoard.userEnabled) return;
        saved = spot();
        BroadcastBoard.setUserEnabled(BroadcastBoard.userEnabled);
    }
}
