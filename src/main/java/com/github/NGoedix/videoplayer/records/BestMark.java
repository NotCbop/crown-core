package com.github.NGoedix.videoplayer.records;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** A small, silent strip under the boss bars when a best falls in the middle of a game: "9 kills, your best yet". */
final class BestMark extends HudPiece {

    private static final int HEIGHT = 15;
    private static final long STAY = 2600;

    private Component words = Type.title("9 kills");
    private final Component tail = Type.body("your best yet");
    private long shownAt = -STAY;

    BestMark() {
        super("records.mark", "Personal best");
    }

    void show(String text) {
        words = Type.fit(text, Type.TITLE, 170);
        shownAt = Motion.now();
    }

    @Override
    public int width() {
        return 23 + Type.width(words) + 6 + Type.width(tail) + 11;
    }

    @Override
    public int height() {
        return HEIGHT;
    }

    @Override
    public boolean wanted() {
        return Motion.now() - shownAt < STAY;
    }

    @Override
    public void render(GuiGraphics g, float alpha, long now) {
        int w = width(), left = 23 + Type.width(words) + 6;
        Kit.strip(g, 8, 1, w - 8, HEIGHT - 2, Ink.ROYAL, alpha, 7);
        Kit.plate(g, 0, -1, 19, HEIGHT + 2, alpha, Kit.DIAGONAL, -1f);
        Icon.large(g, "star", 1.5f, -0.5f, alpha);
        Type.on(g, words, 23, 4, Ink.a(alpha, Ink.WHITE), Ink.ROYAL, Type.LEFT);
        Type.on(g, tail, left, 4, Ink.a(alpha, Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.LEFT);
    }

    @Override
    public float defaultX() {
        return 0.5f;
    }

    /** Under the boss bars and a Crown moment; the game panels, the action bar and the kill feed stay free. */
    @Override
    public float defaultY() {
        return 0.34f;
    }
}
