package com.github.NGoedix.videoplayer.loading;

import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;

import java.util.List;

/**
 * The composition of the loading screen: the game's logo standing on a broad sash of its checker pattern that climbs
 * across the screen, the map and the evening's road of games below it, the team card on the right, a tip, and the same
 * checker filling the floor as the progress. One instance per showing.
 */
final class TitleCard {

    /** How much the sash climbs per pixel to the right. */
    private static final float CLIMB = -0.15f;
    private static final int FLOOR = 20;
    /** The tip strip's lower edge above the floor, and its usual height. */
    private static final int TIP_GAP = 12, TIP_H = 19;
    private static final int ROAD_H = 19, WIDE_ROAD_H = 46;
    private static final long TIP_MS = 5200, TIP_IN_MS = 420, TIP_OUT_MS = 220;

    private final Games.Game game;
    private final String title;
    private final String subtitle;
    private final long start;
    private final int firstTip;
    /** The game's lettered logo; the pack has the one of TGTTOS under its short name. */
    private final Identifier logo;
    private final Motion.Glide tipWidth = new Motion.Glide(420f);

    TitleCard(Games.Game game, String title, String subtitle, long start, int firstTip) {
        this.game = game;
        this.title = title;
        this.subtitle = subtitle;
        this.start = start;
        this.firstTip = firstTip;
        this.logo = game == null ? null : Art.pack("_fonts/" + game.file());
    }

    int colour() {
        return game == null ? Ink.ROYAL : game.rgb();
    }

    /**
     * @param filled  how much of the time has passed, may go over 1
     * @param leaving 0..1 while it fades out
     */
    void draw(GuiGraphics g, int w, int h, long now, float filled, float leaving, float alpha) {
        boolean details = CrownConfig.loadingInfo.get();
        int margin = w >= 560 ? 30 : 20;
        int logoH = Math.round(h * 0.42f), logoW = Math.min(Math.round(logoH * 124f / 76f), w * 2 / 5);
        int logoMid = margin + logoW / 2;
        int sashH = Math.round(h * 0.15f);
        float sashMid = h * 0.045f + logoH * 0.80f;
        float away = Motion.reduced() ? 0f : Motion.in(leaving) * 26f;

        ground(g, w, h, sashMid - CLIMB * logoMid, alpha);
        sash(g, w, sashMid - sashH / 2f - CLIMB * logoMid, sashH, now, alpha);

        g.pose().pushMatrix();
        g.pose().translate(-away, 0);
        logo(g, margin, Math.round(h * 0.045f), logoW, logoH, now, alpha);
        int cardY = Math.max(24, Math.min(Math.round(h * 0.27f), h - FLOOR - 36 - TeamCard.height()));
        int textTop = Math.round(sashMid + sashH / 2f - CLIMB * (logoMid - margin)) + Math.round(h * 0.035f);
        words(g, margin, textTop, w, h, cardY + TeamCard.height(), now, details, alpha);
        g.pose().popMatrix();

        if (details) {
            int cardW = Math.clamp(Math.round(w * 0.33f), 176, 208);
            float p = Motion.progress(now, start, 260, 620);
            g.pose().pushMatrix();
            g.pose().translate(Motion.slide(p, 30) + away, 0);
            TeamCard.draw(g, game, w - margin - cardW, cardY, cardW, now, start, alpha * Motion.smooth(p));
            g.pose().popMatrix();
            tip(g, margin, w, h - FLOOR - TIP_GAP, now, alpha);
        }
        floor(g, w, h, Ink.clamp01(filled), now, alpha);
    }

    // ---- surfaces ----

    /** Dark enamel in the game's colour under the sash: solid behind the words at the left, glass over the video further right. */
    private void ground(GuiGraphics g, int w, int h, float edge, float alpha) {
        int rgb = colour();
        int top = Ink.mix(Ink.NIGHT, Ink.dark(rgb, 0.62f), 0.72f), low = Ink.mix(Ink.INK, Ink.dark(rgb, 0.80f), 0.6f);
        Draw.quad(g, 0, edge, Ink.a(alpha * 0.78f, top), 0, h, Ink.a(alpha * 0.88f, low),
                w, h, Ink.a(alpha * 0.52f, low), w, edge + CLIMB * w, Ink.a(alpha * 0.18f, top));
        // the team cards' beam of light, falling the other way than the sash climbs
        int beam = Ink.a(alpha * 0.10f, Ink.light(rgb, 0.4f));
        float x0 = w * 0.62f, x1 = w * 0.80f, lean = h * 0.30f;
        Draw.quad(g, beam, x0, edge + CLIMB * x0, x0 - lean, h, x1 - lean, h, x1, edge + CLIMB * x1);
    }

    private void sash(GuiGraphics g, int w, float left, int h, long now, float alpha) {
        float p = Motion.out(Motion.progress(now, start, 0, 760));
        int reach = Math.round((w + 8) * (Motion.reduced() ? 1f : p));
        // Double maths: a float of the clock would move in jumps.
        float scroll = Motion.reduced() ? 0f : (float) (((now - start) * 0.006) % 16.0);
        Checker.band(g, game, colour(), 0, left + 5, reach, h, CLIMB, 0f, 2, 0f, Ink.a(alpha * 0.35f, 0));
        Checker.band(g, game, colour(), 0, left, reach, h, CLIMB, 0f, 2, scroll, Ink.a(alpha, Ink.WHITE));

        g.pose().pushMatrix();
        g.pose().translate(0, left);
        g.pose().mul(new Matrix3x2f(1f, CLIMB, 0f, 1f, 0f, 0f));
        Draw.rect(g, 0, 0, reach, 2, Ink.a(alpha, Ink.light(colour(), 0.55f)));
        Draw.rect(g, 0, h - 2, reach, 2, Ink.a(alpha, Ink.dark(colour(), 0.42f)));
        // broken white linework, as on the team cards
        int white = Ink.a(alpha, Ink.WHITE);
        dash(g, reach, w * 0.46f, w * 0.30f, -8, white);
        dash(g, reach, w * 0.78f, 12, -8, white);
        dash(g, reach, 0, w * 0.20f, h + 5, white);
        dash(g, reach, w * 0.20f + 7, 12, h + 5, white);
        g.pose().popMatrix();
    }

    private static void dash(GuiGraphics g, int reach, float x, float w, float y, int argb) {
        float end = Math.min(reach, x + w);
        if (end > x) Draw.quad(g, argb, x, y, x + 2, y + 2, end + 2, y + 2, end, y);
    }

    // ---- left side ----

    private void logo(GuiGraphics g, int x, int y, int w, int h, long now, float alpha) {
        float p = Motion.progress(now, start, 140, 640);
        float a = alpha * Motion.smooth(p);
        g.pose().pushMatrix();
        g.pose().translate(-Motion.slide(p, 34), 0);
        if (game == null) {
            int size = Math.max(1, Math.round(h * 0.55f / 16f)) * 16;
            Art.crisp(g, "_fonts/crown", x, y + h * 0.86f - size, 16, size, Ink.a(a, Ink.WHITE));
        } else {
            // Game.drawLogo cuts the widest drawings off, so this takes all of it. The box is a whole number of pixels per
            // texel already: rounded later it would grow over the left edge of small windows.
            float px = Art.screenPixels(g);
            float k = Math.max(1, (int) (Math.min(w / 124f, h / 76f) * px + 0.38f)) / px;
            Art.crisp(g, logo, Math.max(4f, x + w / 2f - 72 * k), y + h / 2f - 44 * k, 14, 20, 144, 78, 170, 118,
                    144 * k, 78 * k, Ink.a(a, Ink.WHITE));
        }
        g.pose().popMatrix();
    }

    /** The map in big letters, then which game this is, what it is worth and the road of the evening. */
    private void words(GuiGraphics g, int x, int y, int w, int h, int cardEnd, long now, boolean details, float alpha) {
        CrownState.Event event = CrownState.event();
        boolean here = game != null && game == event.gameInfo();
        String map = here ? event.map() : "";
        boolean finale = game != null && game.kind() == Games.Kind.FINALE;
        boolean numbered = event.num() > 0 && event.of() > 0 && game != null && !finale;
        String count = finale ? "The final" : numbered ? "Game " + event.num() + " of " + event.of() : "";
        boolean ownTitle = !title.isEmpty() && (game == null || Games.of(title) != game);
        String head = ownTitle ? title : !map.isEmpty() ? map : !subtitle.isEmpty() ? subtitle : fallback(count);
        String under = ownTitle && !map.isEmpty() ? map : head.equals(subtitle) ? "" : subtitle;

        int room = Math.round(w * 0.56f) - x;
        float p = Motion.progress(now, start, 300, 560);
        g.pose().pushMatrix();
        g.pose().translate(-Motion.slide(p, 22), 0);
        Component big = Type.title(head);
        int scale = h >= 330 && Type.width(big) * 3 <= room ? 3 : 2;
        if (Type.width(big) * scale > room) big = Type.fit(head, Type.TITLE, room / scale);
        Type.big(g, big, x, y, scale, Ink.a(alpha * p, Ink.CREAM), Ink.dark(colour(), 0.82f), Type.LEFT);
        g.pose().popMatrix();
        if (!details) return;

        int rowY = y + 8 * scale + 9;
        p = Motion.progress(now, start, 400, 560);
        g.pose().pushMatrix();
        g.pose().translate(-Motion.slide(p, 22), 0);
        int at = x;
        String small = under.isEmpty() ? count.equals(head) ? "" : count : count.isEmpty() ? under : under + ", " + lower(count);
        if (!small.isEmpty()) {
            Component text = Type.body(small);
            Type.draw(g, text, at, rowY + 4, 1f, Ink.a(alpha * p, Ink.quietOn(colour())), Ink.INK, Type.LEFT);
            at += Type.width(text) + 10;
        }
        if (numbered && event.mult() > 1.01) worth(g, at, rowY, event.mult(), now, alpha * p);
        g.pose().popMatrix();
        if (!numbered || event.of() > 14) return;
        int end = h - FLOOR - TIP_GAP - TIP_H, wideTop = Math.max(rowY + 18, cardEnd);
        if (end - wideTop >= WIDE_ROAD_H) wideRoad(g, event, x, w - x, (wideTop + end) / 2, now, alpha);
        else if (rowY + 25 + ROAD_H <= end) road(g, event, x, rowY + 25, now, alpha);
    }

    private String fallback(String count) {
        return !count.isEmpty() ? count : game != null ? "Up next" : "Crown Championship";
    }

    /** The evening from edge to edge: every game played, this one large on gold, the open ones, and the crown it is all for. */
    private void wideRoad(GuiGraphics g, CrownState.Event event, int x, int right, int mid, long now, float alpha) {
        List<String> played = event.played();
        float px = Art.screenPixels(g), small = (float) Math.floor(22 * px / 16) * 16 / px, large = (float) Math.floor(27 * px / 16) * 16 / px;
        float from = x + small / 2f, step = (right - 16 - from) / event.of();
        int current = event.num() - 1;
        float p = Motion.out(Motion.progress(now, start, 480, 900));
        int open = Ink.mix(Ink.dark(colour(), 0.35f), Ink.NIGHT, 0.3f);
        Draw.rect(g, from, mid - 1, (right - 16 - from) * p, 2, Ink.a(alpha * 0.9f, open));
        Draw.rect(g, from, mid - 1, Math.min((right - 16 - from) * p, current * step), 2, Ink.a(alpha, Ink.GOLD));
        for (int i = 0; i <= event.of(); i++) {
            float a = alpha * Motion.progress(now, start, 480 + i * 45L, 260);
            int cx = Math.round(from + i * step);
            Games.Game past = i < current && i < played.size() ? Games.of(played.get(i)) : null;
            if (i == event.of()) {
                Art.crisp(g, "_fonts/crown", cx - 16, mid - 18, 16, 32, Ink.a(a, Ink.WHITE));
            } else if (i == current) {
                Kit.diamond(g, cx - 22, mid - 22, 45, a);
                game.drawIcon(g, cx - large / 2f, mid - large / 2f, large, a);
            } else if (past != null) {
                past.drawIcon(g, cx - small / 2f, mid - small / 2f, small, a);
            } else {
                Kit.rhombus(g, cx - 6, mid - 6, 13, Ink.a(a, Ink.light(colour(), 0.18f)));
                Kit.rhombus(g, cx - 4, mid - 4, 9, Ink.a(a, Ink.mix(Ink.NIGHT, Ink.dark(colour(), 0.6f), 0.5f)));
            }
        }
    }

    private static String lower(String s) {
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }

    /** The multiplier on a gold plate with a coin poking out of its left end. */
    private void worth(GuiGraphics g, int x, int y, double mult, long now, float alpha) {
        String times = mult == Math.rint(mult) ? String.valueOf((int) mult) : String.valueOf(mult);
        Component text = Type.title(times + "x coins");
        float glint = Motion.reduced() ? 1f : Motion.progress(now, start, 1000, 700);
        Kit.plate(g, x + 5, y, Type.width(text) + 24, 16, alpha, Kit.DIAGONAL, glint >= 1f ? -1f : glint);
        Kit.plateText(g, text, x + 20, y + 4, alpha, Type.LEFT);
        Icon.large(g, "coin", x - 1, y, alpha);
    }

    /** Every game of the evening in order: played ones by their icon, this one on gold, the rest still open. */
    private void road(GuiGraphics g, CrownState.Event event, int x, int y, long now, float alpha) {
        int step = event.of() > 8 ? 13 : 18, mid = y + 9;
        List<String> played = event.played();
        float p = Motion.out(Motion.progress(now, start, 480, 700));
        int current = event.num() - 1, spread = event.of() > 8 ? 6 : 0;
        int length = (event.of() - 1) * step + 2 * spread + 10;
        Draw.rect(g, x + 4, mid - 1, length * p, 2, Ink.a(alpha * 0.8f, Ink.mix(Ink.dark(colour(), 0.35f), Ink.NIGHT, 0.3f)));
        for (int i = 0; i < event.of(); i++) {
            float a = alpha * Motion.progress(now, start, 480 + i * 45L, 260);
            // the gold marker is wider than a step on a long evening, so its neighbours make room
            int cx = x + 9 + i * step + (i > current ? 2 * spread : i == current ? spread : 0);
            Games.Game past = i < current && i < played.size() ? Games.of(played.get(i)) : null;
            if (i == current) {
                Kit.diamond(g, cx - 12, mid - 12, 25, a);
                game.drawIcon(g, cx - 7, mid - 7, 15, a);
            } else if (past != null) {
                past.drawIcon(g, cx - 6, mid - 6, 12, a);
            } else {
                Kit.rhombus(g, cx - 3, mid - 3, 7, Ink.a(a, Ink.light(colour(), 0.18f)));
                Kit.rhombus(g, cx - 2, mid - 2, 5, Ink.a(a, Ink.mix(Ink.NIGHT, Ink.dark(colour(), 0.6f), 0.5f)));
            }
        }
    }

    // ---- bottom ----

    /** One piece of advice at a time, on a strip that comes out of the left edge. {@code bottom} is its lower edge. */
    private void tip(GuiGraphics g, int margin, int w, int bottom, long now, float alpha) {
        List<String> tips = Tips.of(game);
        long since = now - start - 520;
        if (since < 0) return;
        int turn = (int) (since / TIP_MS);
        long into = since % TIP_MS;
        Component text = Type.body(tips.get((firstTip + turn) % tips.size()));
        int room = w - margin - 44, textW = Type.width(text);
        int lines = textW > room ? 2 : 1, h = 9 + lines * 10;
        float open = Motion.out(Motion.progress(now, start, 520, 520));
        int full = margin + Math.min(textW, room) + 38;
        int stripW = Math.round(tipWidth.to(full) * (Motion.reduced() ? 1f : open));
        int y = bottom - h, rgb = Ink.mix(Ink.dark(colour(), 0.48f), Ink.DEEP, 0.22f);
        Kit.strip(g, 0, y + 2, stripW, h, 0x050914, alpha * 0.3f, h / 2);
        Kit.strip(g, 0, y, stripW, h, rgb, alpha, h / 2);
        Icon.large(g, "info", margin - 3, y + (h - 16) / 2f, alpha * open);

        float in = Motion.progress(into, 0, turn == 0 ? 380 : 160, TIP_IN_MS);
        float out = into > TIP_MS - TIP_OUT_MS ? (into - TIP_MS + TIP_OUT_MS) / (float) TIP_OUT_MS : 0f;
        float a = alpha * in * (1f - out);
        g.pose().pushMatrix();
        g.pose().translate(Motion.slide(in, 10), 0);
        Type.paragraph(g, text, margin + 18, y + 6, room, Ink.a(a, Ink.CREAM), Ink.shadowOn(rgb), 1);
        g.pose().popMatrix();
    }

    /** The floor: dark checker that lights up from the left as the time passes, with the game's icon at the front. */
    private void floor(GuiGraphics g, int w, int h, float filled, long now, float alpha) {
        int y = h - FLOOR, rgb = colour();
        float scroll = Motion.reduced() ? 0f : (float) ((16.0 - ((now - start) * 0.012) % 16.0) % 16.0);
        Checker.band(g, game, rgb, 0, y, w, FLOOR, 0f, 0f, 1, scroll, Ink.a(alpha, 0x4A4A55));
        float front = 14 + filled * (w - 34);
        int lit = (int) front;
        Checker.band(g, game, rgb, -FLOOR / 2f, y, lit + FLOOR / 2, FLOOR, 0f, -0.5f, 1, scroll, Ink.a(alpha, Ink.WHITE));
        Draw.rect(g, 0, y - 2, w, 2, Ink.a(alpha, Ink.dark(rgb, 0.72f)));
        Draw.rect(g, 0, y, front, 1, Ink.a(alpha, Ink.light(rgb, 0.55f)));
        // gold lip along the slanted front, then the game itself
        Draw.quad(g, Ink.a(alpha, Ink.GOLD_EDGE), front - 1, y, front + 3, y, front + 3 - FLOOR / 2f, h, front - 1 - FLOOR / 2f, h);
        g.pose().pushMatrix();
        g.pose().translate(front - 10, y - 5);
        Kit.plate(g, 0, 0, 24, 23, alpha, Kit.ALL, -1f);
        if (game != null) game.drawIcon(g, 4, 3, 16, alpha);
        else Icon.large(g, "crown", 4, 3, alpha);
        g.pose().popMatrix();
    }
}
