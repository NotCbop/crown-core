package com.github.NGoedix.videoplayer.moments;

import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.UUID;

/**
 * Draws one moment: a leaning ribbon in the team's colour with the pack's winged emblem on its left end, two lines of
 * text and a small picture at the right that tells the rest (who is left, who was passed, how many there were).
 * The words and the layout are worked out once, when the moment gets its turn.
 */
final class MomentRibbon {

    private static final String BARS = "_fonts/action_bar/";
    /** Where the emblem sits in the pack's 128 px action bar pictures; below it is the bar's own text plate. */
    private static final int ART_U = 12, ART_V = 47, ART_W = 104, ART_H = 52;
    /** The wings of the pack's level-up bar. */
    private static final int WING_U = 22, WING_V = 43, WING_W = 84, WING_H = 14;

    private final Moment m;
    private final boolean big;
    private final int rgb;
    private final int bar, slant, emblemW, emblemH, socket;
    private final Component title, text;
    /** Between one and two, so that letters still cover whole screen pixels; exactly 2 in the large ribbon. */
    private final float titleScale;
    private final int textX, tailX, tailW, length;

    MomentRibbon(Moment m) {
        this.m = m;
        big = m.big();
        rgb = m.rgb();
        bar = big ? 36 : 28;
        slant = big ? 12 : 9;
        emblemW = big ? 104 : 78;
        emblemH = big ? 56 : 44;
        socket = big ? 94 : m.kind() == Moment.Kind.ROUND_WIN ? 80 : 66;
        int room = big ? 196 : 180;
        Component whole = Type.title(m.title());
        titleScale = titleScale(Type.width(whole), room);
        title = Type.fit(m.title(), Type.TITLE, (int) (room / titleScale));
        text = Type.fit(m.text(), FontDescription.DEFAULT, room);
        tailW = tailWidth();
        textX = socket + slant + 4;
        int words = Math.max((int) Math.ceil(Type.width(title) * titleScale), Type.width(text));
        words = Math.max(words, big ? 110 : 84);
        tailX = textX + words + 9;
        length = tailX + tailW + slant + (tailW > 0 ? 3 : 0);
    }

    private float titleScale(int width, int room) {
        if (big && width * 2 <= room) return 2f;
        float px = Minecraft.getInstance().getWindow().getGuiScale();
        float s = Math.round(px * 1.4f) / px;
        return width * s <= room ? s : 1f;
    }

    private int tailWidth() {
        return switch (m.kind()) {
            case LAST_STANDING, FLAWLESS -> m.faces().isEmpty() ? 0 : big ? 32 : 24;
            case OVERTAKE -> m.other() == null || m.team() == null ? 0 : 38;
            case CLUTCH -> m.value() < 2 ? 0 : big ? 26 : 22;
            case TEAM_WIPE -> m.other() == null ? 0 : 18;
            default -> 0;
        };
    }

    /** The emblem hangs out on the left, the blade a little on the right. */
    int width() {
        return overhang() + length + 7;
    }

    int height() {
        return emblemH;
    }

    private int overhang() {
        return (emblemW - socket) / 2 + 2;
    }

    // ---- the show ----

    void draw(GuiGraphics g, float alpha, long now, long start, long foldAt) {
        float fold = Motion.in(Motion.progress(now, foldAt, 0, Moments.FOLD));
        float open = Motion.out(Motion.progress(now, start, 0, Moments.OPEN)) * (1f - fold);
        float a = alpha * (Motion.reduced() ? open : 1f - fold * fold);
        if (a <= 0.02f) return;
        int x = overhang(), y = (emblemH - bar) / 2 + (big ? 2 : 1);
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        int reach = Math.round(length * (Motion.reduced() ? 1f : open));
        if (reach > 4) {
            ribbon(g, reach, a, now, start);
            words(g, reach, a, now, start);
        }
        g.pose().popMatrix();
        emblem(g, x + socket / 2f + slant / 2f, emblemH / 2f, a, now, start);
    }

    /** Leaning like the event's own light facets, it opens from the emblem with a gold blade as its front edge. */
    private void ribbon(GuiGraphics g, int reach, float a, long now, long start) {
        Draw.begin();
        int deep = Ink.dark(rgb, 0.70f);
        lean(g, 1, 2, reach + 6, bar, slant, Ink.a(a * 0.28f, 0x050914), Ink.a(a * 0.28f, 0x050914));
        lean(g, -1, -1, reach + 2, bar + 2, slant, Ink.a(a, deep), Ink.a(a, deep));
        lean(g, 0, 0, reach, bar, slant, Ink.a(a, Ink.light(rgb, 0.06f)), Ink.a(a, Ink.dark(rgb, 0.16f)));
        beam(g, textX + (length - textX) * 0.34f, 20, reach, a * 0.16f);
        beam(g, textX + (length - textX) * 0.34f + 26, 7, reach, a * 0.16f);
        float glint = Motion.progress(now, start, 420, 620);
        if (glint > 0f && glint < 1f && !Motion.reduced()) {
            beam(g, socket + Motion.inOut(glint) * (length - socket), 12, reach, a * 0.45f * (1f - glint * 0.6f));
        }
        Draw.fill(g, slant, 0, reach + slant, 1, Ink.a(a, Ink.light(rgb, 0.36f)));
        Draw.fill(g, 0, bar - 1, reach, bar, Ink.a(a, Ink.dark(rgb, 0.40f)));

        int dark = Math.min(socket, reach);
        lean(g, 0, 0, dark, bar, slant, Ink.a(a, Ink.dark(rgb, 0.56f)), Ink.a(a, Ink.dark(rgb, 0.68f)));
        if (reach > socket + 4) blade(g, socket, a, 0);
        blade(g, reach + 2, a, 1);
        Draw.end(g);
    }

    /** A slim gold bar with the lean of the ribbon; {@code grow} makes it stick out above and below. */
    private void blade(GuiGraphics g, int x, float a, int grow) {
        int h = bar + 2 * grow;
        int line = Ink.a(a, Ink.GOLD_OUTLINE);
        lean(g, x - 1, -grow, 5, h, slant, line, line);
        lean(g, x, -grow, 3, h, slant, Ink.a(a, Ink.GOLD), Ink.a(a, Ink.GOLD_UNDER));
        lean(g, x, -grow, 1, h, slant, Ink.a(a, Ink.GOLD_LIGHT), Ink.a(a, Ink.GOLD));
    }

    /** Parallelogram leaning to the right in whole pixels, {@code x} being its lower left corner. */
    private static void lean(GuiGraphics g, int x, int y, int w, int h, int slant, int top, int bottom) {
        Draw.begin();
        for (int r = 0; r < h; r++) {
            int in = Math.round(slant * (h - 1 - r) / (float) (h - 1));
            Draw.fill(g, x + in, y + r, x + in + w, y + r + 1, top == bottom ? top : Kit.lerp(top, bottom, r / (float) h));
        }
        Draw.end(g);
    }

    /** A band of light across the ribbon, cut off where the ribbon ends for now. */
    private void beam(GuiGraphics g, float x, float w, int reach, float a) {
        float end = Math.min(x + w, reach);
        if (end <= x) return;
        int light = Ink.a(a, Ink.light(rgb, 0.8f));
        Draw.quad(g, light, x + slant, 1, x, bar - 1, end, bar - 1, end + slant, 1);
    }

    private void words(GuiGraphics g, int reach, float a, long now, long start) {
        int right = Math.min(reach + slant, length + slant);
        if (right <= textX) return;
        boolean lightRibbon = Ink.luma(rgb) > 0.74f;
        int ink = Ink.textOn(rgb), quiet = lightRibbon ? Ink.dark(rgb, 0.78f) : Ink.luma(rgb) > 0.5f ? Ink.CREAM : Ink.quietOn(rgb);
        Draw.clip(g, textX - 2, -4, right - textX + 2, bar + 8);
        float in = Motion.progress(now, start, 140, 420), later = Motion.progress(now, start, 230, 420);
        float x = textX;
        if (titleScale == 2f) {
            slid(g, in, () -> Type.big(g, title, x, 5, 2, Ink.a(a * in, Ink.CREAM), Ink.dark(rgb, 0.72f), Type.LEFT));
            slid(g, later, () -> Type.on(g, text, x, 24, Ink.a(a * later, quiet), rgb, Type.LEFT));
        } else {
            int tall = Math.round(8 * titleScale), top = m.text().isEmpty() ? (bar - tall) / 2 : (bar - tall - 9) / 2;
            int shadow = Ink.luma(ink) < 0.35f ? Ink.light(rgb, 0.45f) : Ink.shadowOn(rgb);
            slid(g, in, () -> Type.draw(g, title, x, top, titleScale, Ink.a(a * in, ink), shadow, Type.LEFT));
            slid(g, later, () -> Type.on(g, text, x, top + tall + 2, Ink.a(a * later, quiet), rgb, Type.LEFT));
        }
        tail(g, a, now, start);
        Draw.unclip(g);
    }

    private static void slid(GuiGraphics g, float p, Runnable draw) {
        g.pose().pushMatrix();
        g.pose().translate(-Motion.slide(p, 12f), 0f);
        draw.run();
        g.pose().popMatrix();
    }

    // ---- the picture on the right ----

    private void tail(GuiGraphics g, float a, long now, long start) {
        switch (m.kind()) {
            case LAST_STANDING, FLAWLESS -> group(g, a, now, start);
            case OVERTAKE -> pass(g, a, now, start);
            case CLUTCH -> skulls(g, a, now, start);
            case TEAM_WIPE -> {
                if (m.other() != null) {
                    float p = Motion.progress(now, start, 420, 360);
                    slid(g, p, () -> Teams.emblem(g, m.other(), tailX, (bar - 16) / 2f, 16f, false, a * p));
                }
            }
            default -> {
            }
        }
    }

    /** The team's four faces; in a last stand they go dark one after another until one is left. */
    private void group(GuiGraphics g, float a, long now, long start) {
        List<Moment.Face> faces = m.faces();
        float px = Art.screenPixels(g);
        float size = Math.max(1f, (float) Math.floor((big ? 14f : 10.5f) * px / 8f)) * 8f / px;
        float step = Math.round(size) + 2f;
        int cols = (faces.size() + 1) / 2, rows = faces.size() > 1 ? 2 : 1;
        float left = tailX + (tailW - cols * step + 2f) / 2f, top = (bar - rows * step + 2f) / 2f;
        for (int i = 0; i < faces.size(); i++) {
            Moment.Face f = faces.get(i);
            // Filled so that the hero is at the upper left.
            float x = left + (i / rows) * step, y = top + (i % rows) * step;
            boolean flawless = m.kind() == Moment.Kind.FLAWLESS;
            float p = Motion.progress(now, start, flawless ? 420 + i * 110 : 300, flawless ? 240 : 200);
            float gone = f.standing() ? 0f : Motion.progress(now, start, 560 + i * 170, 220);
            int edge = f.standing() ? Ink.mix(Ink.dark(rgb, 0.66f), Ink.GOLD, p) : Ink.dark(rgb, 0.66f);
            Draw.rect(g, x - 1, y - 1, size + 2, size + 2, Ink.a(a * p, edge));
            face(g, f.id(), f.name(), x, y, size, Ink.a(a * p, Ink.mix(Ink.WHITE, 0x46506E, gone)));
            if (gone > 0f) Icon.sized(g, "cross", x + size / 2f - 4.5f, y + size / 2f - 4.5f, 9f, a * gone);
        }
    }

    /** A face at any size; the caller picks one that gives whole screen pixels. */
    private static void face(GuiGraphics g, UUID id, String name, float x, float y, float size, int argb) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(size / 8f, size / 8f);
        Heads.draw(g, id, name, 0, 0, 8, argb);
        g.pose().popMatrix();
    }

    /** Two team heads change places: yours comes from behind and ends up in front. */
    private void pass(GuiGraphics g, float a, long now, long start) {
        float in = Motion.progress(now, start, 320, 260);
        float go = Motion.inOut(Motion.progress(now, start, 620, 620));
        float y = (bar - 16) / 2f;
        float back = tailX, front = tailX + 20;
        Teams.emblem(g, m.other(), Motion.lerp(front, back, go), y, 16f, false, a * in * (1f - 0.45f * go));
        Teams.emblem(g, m.team(), Motion.lerp(back, front, go), y, 16f, false, a * in);
    }

    /** One skull for everybody they stood against. */
    private void skulls(GuiGraphics g, float a, long now, long start) {
        if (tailW == 0) return;
        int n = Math.min(4, m.value());
        int step = big ? 13 : 11, rows = n > 1 ? 2 : 1, cols = (n + 1) / 2;
        float cell = big ? 11f : 9f;
        float top = (bar - rows * step + step - cell) / 2f;
        for (int i = 0; i < n; i++) {
            float p = Motion.progress(now, start, 520 + i * 120, 220);
            int inRow = i < cols ? cols : n - cols;
            float left = tailX + (tailW - inRow * step + step - cell) / 2f + i % cols * step;
            Icon.sized(g, "skull", left, top + i / cols * step - Motion.slide(p, 5f), cell, a * p);
        }
    }

    // ---- the picture in front ----

    private void emblem(GuiGraphics g, float cx, float cy, float a, long now, long start) {
        float p = Motion.progress(now, start, 60, 420);
        String game = CrownState.event().game();
        switch (m.kind()) {
            case TEAM_WIPE -> {
                clash(g, game.equals("md") ? "multi_freeze" : "rampage", cx, cy, a, p);
                if (m.team() == null) return;
                float grey = Motion.progress(now, start, 700, 420), in = Motion.progress(now, start, 200, 260);
                // In step with the emblem, which is drawn smaller at some GUI scales.
                float cell = 36f * scale(g, ART_W, ART_H, emblemW, emblemH), y = cy + cell / 6f;
                Teams.emblem(g, m.team(), cx - cell / 2f, y - cell / 2f, cell, true, a * in);
                Teams.emblem(g, m.team(), cx - cell / 2f, y - cell / 2f, cell, false, a * in * (1f - grey));
            }
            case LAST_STANDING -> {
                clash(g, "triple_kill", cx, cy, a, p);
                portrait(g, cx, cy, a, now, start);
            }
            case CLUTCH -> {
                clash(g, "quadra_kill", cx, cy, a, p);
                portrait(g, cx, cy, a, now, start);
            }
            case FLAWLESS -> {
                float rise = Motion.slide(p, 12f);
                Art.crisp(g, Art.pack("stickers/icon/full_deck"), cx - 24, cy - 22 + rise, 58, 60, 48f, 44f, Ink.a(a * p, Ink.WHITE));
            }
            case ROUND_WIN -> crest(g, cx, cy, a, now, start);
            case OVERTAKE -> whole(g, "lap_complete", cx - Motion.slide(p, 18f), cy, a * p);
            case PERSONAL_BEST -> whole(g, "personal_record", cx, cy - Motion.slide(p, 12f), a * p);
        }
    }

    /** The winged swords come in from both sides and cross. */
    private void clash(GuiGraphics g, String art, float cx, float cy, float a, float p) {
        float s = scale(g, ART_W, ART_H, emblemW, emblemH), apart = Motion.slide(p, 16f);
        Identifier texture = Art.pack(BARS + art + "/7");
        float w = ART_W / 2f * s, y = snap(g, cy - ART_H * s / 2f), x = snap(g, cx);
        int half = ART_W / 2, tint = Ink.a(a * Math.min(1f, p * 1.8f), Ink.WHITE);
        Draw.image(g, texture, x - w - apart, y, w, ART_H * s, ART_U, ART_V, half, ART_H, 128, 128, tint);
        Draw.image(g, texture, x + apart, y, w, ART_H * s, ART_U + half, ART_V, half, ART_H, 128, 128, tint);
    }

    private void whole(GuiGraphics g, String art, float cx, float cy, float a) {
        float s = scale(g, ART_W, ART_H, emblemW, emblemH);
        Draw.image(g, Art.pack(BARS + art + "/7"), snap(g, cx - ART_W * s / 2f), snap(g, cy - ART_H * s / 2f), ART_W * s, ART_H * s,
                ART_U, ART_V, ART_W, ART_H, 128, 128, Ink.a(a, Ink.WHITE));
    }

    /** The hero's face where the swords cross. */
    private void portrait(GuiGraphics g, float cx, float cy, float a, long now, long start) {
        if (m.player() == null) return;
        float p = Motion.progress(now, start, 260, 260);
        float size = 24f * scale(g, ART_W, ART_H, emblemW, emblemH);
        float x = snap(g, cx - size / 2f), y = snap(g, cy - size / 4f);
        Draw.rect(g, x - 2, y - 2, size + 4, size + 4, Ink.a(a * p, Ink.GOLD_OUTLINE));
        Draw.rect(g, x - 1, y - 1, size + 2, size + 2, Ink.a(a * p, Ink.GOLD_LIGHT), Ink.a(a * p, Ink.GOLD_WARM));
        face(g, m.player(), m.name(), x, y, size, Ink.a(a * p, Ink.WHITE));
    }

    /** Gold wings spread behind the winners' head, then the crown comes down on it. */
    private void crest(GuiGraphics g, float cx, float cy, float a, long now, long start) {
        float spread = Motion.progress(now, start, 160, 420), in = Motion.progress(now, start, 60, 300);
        float s = scale(g, WING_W, WING_H, emblemW, emblemH), w = WING_W / 2f * s, y = snap(g, cy - 3f);
        float fold = Motion.slide(spread, 14f);
        Identifier wings = Art.pack("_fonts/level_up/18");
        int half = WING_W / 2, tint = Ink.a(a * spread, Ink.WHITE);
        Draw.image(g, wings, snap(g, cx) - w + fold, y, w, WING_H * s, WING_U, WING_V, half, WING_H, 128, 128, tint);
        Draw.image(g, wings, snap(g, cx) - fold, y, w, WING_H * s, WING_U + half, WING_V, half, WING_H, 128, 128, tint);
        Teams.emblem(g, m.team(), cx - 12, cy - 9, 24f, false, a * in);
        float crown = Motion.progress(now, start, 480, 320);
        Icon.sized(g, "crown_points", cx - 8, cy - 22 - Motion.slide(crown, 9f), 16f, a * crown);
    }

    /** The largest size about as big as the box at which every texel covers whole screen pixels. */
    private static float scale(GuiGraphics g, int texW, int texH, float w, float h) {
        float px = Art.screenPixels(g), fit = Math.min(w / texW, h / texH) * px;
        return (fit < 1f ? 1f / Math.round(1f / fit) : (float) Math.floor(fit + 0.38f)) / px;
    }

    private static float snap(GuiGraphics g, float v) {
        float px = Art.screenPixels(g);
        return Math.round(v * px) / px;
    }
}
