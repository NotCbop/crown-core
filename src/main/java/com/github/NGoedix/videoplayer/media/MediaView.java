package com.github.NGoedix.videoplayer.media;

import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.kit.Type;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

/**
 * A picture on screen, mounted like the event's team cards: an enamel card slides in, the white linework draws itself
 * around it, the picture is uncovered along a slant and the caption drops out on a gold plate. Render thread only.
 */
final class MediaView {

    private static final long IN = 460, WIPE_AT = 170, WIPE = 620, LINES = 760, PLATE_AT = 520, PLATE = 380, GLINT_AT = 860, GLINT = 900;
    private static final long FADE = 520, OUT = 240;
    /** Height of the steps in the slanted edge that uncovers the picture. */
    private static final int STEP = 4;

    private static int made;

    private final MediaRequest request;
    private final Picture picture;
    private final Identifier id = Draw.id("media/" + ++made);
    private final PictureTexture texture;
    private final long start;
    private long leaveAt;
    private int shownFrame = -1;
    /** The caption at the width it was last fitted to. */
    private Component caption;
    private int captionRoom = -1;
    /** Where the card was drawn last. */
    private MediaPlace drawn;

    MediaView(MediaRequest request, Picture picture, long now) {
        this.request = request;
        this.picture = picture;
        this.start = now;
        this.leaveAt = now + request.ms();
        this.texture = new PictureTexture(picture);
        Minecraft.getInstance().getTextureManager().register(id, texture);
        Sfx.event(request.place() == MediaRequest.Place.FULL ? "title" : "sticker");
    }

    void leave(long now) {
        leaveAt = Math.min(leaveAt, now);
    }

    /** Until it leaves; a full screen picture covers everything. */
    boolean covers(long now, float x, float y, float w, float h) {
        if (now >= leaveAt || drawn == null) return false;
        if (request.place() == MediaRequest.Place.FULL) return true;
        return x < drawn.x() + drawn.w() && x + w > drawn.x() && y < drawn.y() + drawn.h() + 8 && y + h > drawn.y();
    }

    boolean over(long now) {
        return now > leaveAt + OUT;
    }

    /** Frees the texture. Not from inside a frame that already drew it. */
    void close() {
        Minecraft.getInstance().getTextureManager().release(id);
    }

    void render(GuiGraphics g, long now) {
        if (over(now)) return;
        upload(now);
        boolean still = request.fade() || Motion.reduced();
        float in = Motion.progress(now, start, 0, still ? FADE : IN);
        float out = Motion.in(Motion.progress(now, leaveAt, 0, OUT));
        float alpha = (still ? Motion.smooth(in) : Math.min(1f, in * 3f)) * (1f - out);
        if (alpha <= 0.01f) return;
        int guiW = g.guiWidth(), guiH = g.guiHeight();
        MediaPlace room = MediaPlace.room(request, guiW, guiH);
        Fit fit = Fit.of(picture.srcW(), picture.srcH(), room.w(), room.h(), Minecraft.getInstance().getWindow().getGuiScale());
        MediaPlace card = MediaPlace.card(request, fit.w(), fit.h(), guiW, guiH);
        drawn = card;
        float away = still ? 0f : (1f - Motion.out(in)) * 26f + out * 12f;
        g.nextStratum();
        if (request.place() == MediaRequest.Place.FULL) CrownScreen.veil(g, guiW, guiH, alpha);
        g.pose().pushMatrix();
        try {
            move(g, away);
            mount(g, card, alpha, still ? 1f : Motion.progress(now, start, WIPE_AT, LINES));
            paint(g, card, fit, alpha, still ? 1f : Motion.progress(now, start, WIPE_AT, WIPE));
            if (!request.caption().isEmpty()) plate(g, card, guiW, guiH, alpha, still, now);
        } finally {
            g.pose().popMatrix();
        }
    }

    /** Slides in from the nearest edge. */
    private void move(GuiGraphics g, float away) {
        switch (request.place()) {
            case TOP -> g.pose().translate(0f, -away);
            case LEFT -> g.pose().translate(-away, 0f);
            case RIGHT, CORNER -> g.pose().translate(away, 0f);
            default -> g.pose().translate(0f, away);
        }
    }

    private void mount(GuiGraphics g, MediaPlace c, float alpha, float lines) {
        if (request.place() == MediaRequest.Place.FULL) {
            Kit.frame(g, c.x() - 9, c.y() - 9, c.w() + 18, c.h() + 18, alpha, lines);
            return;
        }
        Kit.panel(g, c.x(), c.y(), c.w(), c.h(), Ink.ROYAL, alpha, 5, Kit.DIAGONAL, true);
        Kit.frame(g, c.x() + 4, c.y() + 4, c.w() - 8, c.h() - 8, alpha, lines);
    }

    // ---- the picture ----

    private void upload(long now) {
        int frame = picture.frameAt(now - start);
        if (frame == shownFrame) return;
        shownFrame = frame;
        texture.show(picture.frames()[frame]);
    }

    private void paint(GuiGraphics g, MediaPlace c, Fit fit, float alpha, float p) {
        float scale = Minecraft.getInstance().getWindow().getGuiScale();
        float x = c.x() + Math.round((c.w() - fit.w()) / 2f * scale) / scale;
        float y = c.y() + Math.round((c.h() - fit.h()) / 2f * scale) / scale;
        int white = Ink.a(alpha, Ink.WHITE);
        if (p >= 1f) {
            Draw.image(g, id, x, y, fit.w(), fit.h(), 0, 0, picture.px(), picture.py(), picture.px(), picture.py(), white);
        } else {
            uncover(g, x, y, fit.w(), fit.h(), white, alpha, Motion.outCubic(p));
        }
    }

    /** The picture up to a slanted edge that travels to the right, in pixel steps like every slant of the kit. */
    private void uncover(GuiGraphics g, float x, float y, float w, float h, int white, float alpha, float p) {
        int rows = Math.max(1, Math.round(h / STEP));
        float lean = Math.min(h * 0.5f, w * 0.4f), edge = p * (w + lean);
        int px = picture.px(), py = picture.py();
        for (int i = 0; i < rows; i++) {
            int v0 = i * py / rows, v1 = (i + 1) * py / rows;
            int u = Math.round(Ink.clamp01((edge - lean * i / rows) / w) * px);
            if (u <= 0 || v1 <= v0) continue;
            float top = y + h * v0 / py, tall = h * (v1 - v0) / py, wide = w * u / px;
            Draw.image(g, id, x, top, wide, tall, 0, v0, u, v1 - v0, px, py, white);
            if (u < px) {
                float light = Math.min(wide, 10f);
                Draw.rectH(g, x + wide - light, top, light, tall, Ink.a(0f, Ink.WHITE), Ink.a(alpha * 0.75f, Ink.WHITE));
            }
        }
    }

    // ---- the caption ----

    /** The plate hangs over the card's lower edge; on a reveal its lettering grows with the picture. */
    private void plate(GuiGraphics g, MediaPlace c, int guiW, int guiH, float alpha, boolean still, long now) {
        float in = still ? 1f : Motion.progress(now, start, PLATE_AT, PLATE);
        if (in <= 0f) return;
        MediaRequest.Place place = request.place();
        boolean stage = place == MediaRequest.Place.FULL || place == MediaRequest.Place.CENTER;
        int size = stage ? lettering(c, guiW, guiH) : 1;
        int pad = 10 * size, most = Math.max(stage ? Math.round(guiW * 0.8f) : 0, c.w() - 8) - 2 * pad;
        if (captionRoom != most / size) {
            captionRoom = most / size;
            caption = Type.fit(request.caption(), Type.TITLE, captionRoom);
        }
        int w = Type.width(caption) * size + 2 * pad, h = 5 + 10 * size;
        int x = stage ? c.x() + (c.w() - w) / 2 : c.x() + 12;
        if (!stage && x + w > c.x() + c.w() - 4) x = c.x() + (c.w() - w) / 2;
        int y = c.y() + c.h() + (place == MediaRequest.Place.FULL ? 2 : size == 1 ? -9 : -11);
        float a = alpha * Math.min(1f, in * 2.5f);
        float glint = still ? -1f : Motion.progress(now, start, GLINT_AT, GLINT);
        g.pose().pushMatrix();
        g.pose().translate(0f, Motion.slide(in, -10f));
        Kit.plate(g, x, y, w, h, a, Kit.BOTTOM, glint > 0f && glint < 1f ? glint : -1f);
        Type.draw(g, caption, x + pad, y + (size == 1 ? 3 : 2 * size + 1), size, Ink.a(a, Ink.GOLD_OUTLINE), Ink.GOLD_LIGHT, Type.LEFT);
        g.pose().popMatrix();
    }

    /** Whole-number size of the caption that suits a card this big and still fits on one line. */
    private int lettering(MediaPlace c, int guiW, int guiH) {
        int width = Type.width(Type.title(request.caption()));
        int most = Math.clamp(c.w() / 85, 1, MediaPlace.lettering(guiH));
        while (most > 1 && width * most + 20 * most > Math.max(c.w(), guiW * 0.7f)) most--;
        return most;
    }

    private static final class PictureTexture extends DynamicTexture {
        PictureTexture(Picture p) {
            super("Crown event picture", p.px(), p.py(), false);
            sampler = RenderSystem.getSamplerCache().getClampToEdge(p.smooth() ? FilterMode.LINEAR : FilterMode.NEAREST);
        }

        void show(int[] pixels) {
            MemoryUtil.memIntBuffer(getPixels().getPointer(), pixels.length).put(0, pixels);
            upload();
        }
    }
}
