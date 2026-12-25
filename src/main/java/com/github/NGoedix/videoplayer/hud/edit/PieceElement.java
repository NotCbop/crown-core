package com.github.NGoedix.videoplayer.hud.edit;

import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.hud.HudLayout;
import com.github.NGoedix.videoplayer.hud.HudPiece;
import net.minecraft.client.gui.GuiGraphics;

/** One of Crown's own HUD pieces. */
final class PieceElement extends Element {

    private final HudPiece piece;

    PieceElement(HudPiece piece) {
        super(piece.id, piece.title);
        this.piece = piece;
    }

    @Override
    String game() {
        return piece.game();
    }

    @Override
    boolean movable() {
        return piece.movable();
    }

    @Override
    boolean sizable() {
        return piece.movable();
    }

    @Override
    boolean measure(int guiW, int guiH) {
        float s = Hud.scale(piece);
        w = piece.width() * s;
        h = piece.height() * s;
        x = Hud.left(piece, guiW);
        y = Hud.top(piece, guiH);
        return w >= 1f && h >= 1f;
    }

    /** Like {@link Hud#draw}, whose slide would push a half-visible (switched off) piece out of its place. */
    @Override
    void draw(GuiGraphics g, float alpha, long now) {
        float s = Hud.scale(piece);
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(s, s);
        try {
            piece.renderPreview(g, alpha, now);
        } finally {
            g.pose().popMatrix();
        }
    }

    @Override
    void moveTo(float left, float top, int guiW, int guiH) {
        Hud.moveTo(piece, left, top, guiW, guiH);
        measure(guiW, guiH);
    }

    @Override
    float size() {
        return HudLayout.of(piece).scale;
    }

    @Override
    void size(float value) {
        HudLayout.setScale(HudLayout.of(piece), value);
        w = piece.width() * Hud.scale(piece);
        h = piece.height() * Hud.scale(piece);
    }

    @Override
    boolean on() {
        return HudLayout.of(piece).on;
    }

    @Override
    Spot spot() {
        HudLayout.Place p = HudLayout.of(piece);
        return new Spot(p.x, p.y, p.scale, p.on);
    }

    @Override
    void spot(Spot s) {
        HudLayout.Place p = HudLayout.of(piece);
        p.x = clamp(s.x(), 0f, 1f);
        p.y = clamp(s.y(), 0f, 1f);
        HudLayout.setScale(p, s.scale());
        p.on = s.on();
    }

    @Override
    Spot home() {
        return new Spot(piece.defaultX(), piece.defaultY(), 1f, true);
    }

    @Override
    void save() {
        // all pieces share one file, written once by the editor
    }
}
