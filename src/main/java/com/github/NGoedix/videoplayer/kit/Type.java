package com.github.NGoedix.videoplayer.kit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * Lettering. Titles, names and scores use {@link #title} (the event's own font), sentences use {@link #body}
 * (Minecraft's), the one big number or heading of an element uses {@link #big}. Write words in Title Case or sentence case;
 * nothing in the kit is ever all caps.
 */
public final class Type {

    /** The event's lettering, the same file as the server pack's {@code mcc:hud} (Pinch by ChevyRay, CC BY-SA). */
    public static final FontDescription TITLE = new FontDescription.Resource(Draw.id("title"));
    public static final int LEFT = 0;
    public static final int CENTER = 1;
    public static final int RIGHT = 2;

    private Type() {}

    public static Font font() {
        return Minecraft.getInstance().font;
    }

    public static MutableComponent title(String s) {
        return in(s, TITLE);
    }

    public static MutableComponent body(String s) {
        return Component.literal(s);
    }

    public static MutableComponent in(String s, FontDescription font) {
        return Component.literal(s).withStyle(Style.EMPTY.withFont(font));
    }

    public static int width(FormattedText c) {
        return font().width(c);
    }

    // ---- drawing ----

    /** Text with no shadow, e.g. dark lettering on gold. */
    public static void plain(GuiGraphics g, Component c, float x, float y, int argb, int align) {
        draw(g, c, x, y, 1f, argb, -1, align);
    }

    /**
     * Text standing on a coloured surface: light lettering gets a hard shadow in the surface's darker tone, dark
     * lettering (on yellow) a lit lower edge instead.
     */
    public static void on(GuiGraphics g, Component c, float x, float y, int argb, int surface, int align) {
        boolean dark = Ink.luma(argb & 0xFFFFFF) < 0.35f;
        draw(g, c, x, y, 1f, argb, dark ? Ink.light(surface, 0.45f) : Ink.shadowOn(surface), align);
    }

    /**
     * @param shadowRgb shadow colour, or -1 for none
     * @param align     {@link #LEFT}, {@link #CENTER} or {@link #RIGHT}: what {@code x} means
     */
    public static void draw(GuiGraphics g, Component c, float x, float y, float scale, int argb, int shadowRgb, int align) {
        if ((argb >>> 24) < 4) return;
        Font font = font();
        float w = font.width(c) * scale;
        float left = align == CENTER ? x - w / 2f : (align == RIGHT ? x - w : x);
        // Whole pixels at rest: only the caller's pose moves text by fractions.
        if (scale == 1f) left = Math.round(left);
        g.pose().pushMatrix();
        g.pose().translate(left, y);
        if (scale != 1f) g.pose().scale(scale, scale);
        if (shadowRgb != -1) {
            int shadow = (argb & 0xFF000000) | (shadowRgb & 0xFFFFFF);
            FormattedCharSequence flat = recolour(c.getVisualOrderText(), shadowRgb);
            g.pose().pushMatrix();
            g.pose().translate(1f, 1f);
            g.drawString(font, flat, 0, 0, shadow, false);
            g.pose().popMatrix();
        }
        g.drawString(font, c, 0, 0, argb, false);
        g.pose().popMatrix();
    }

    /**
     * The one big thing of an element: the event's lettering at a whole-number scale with a hard outline and a lower
     * lip, like the numbers on the pack's coin multiplier card. Gold by default: see {@link #gold}.
     */
    public static void big(GuiGraphics g, Component c, float x, float y, int scale, int argb, int outlineRgb, int align) {
        float alpha = (argb >>> 24) / 255f;
        if (alpha < 0.02f) return;
        Font font = font();
        FormattedCharSequence text = c.getVisualOrderText();
        float left = align == CENTER ? x - font.width(text) * scale / 2f : (align == RIGHT ? x - font.width(text) * scale : x);
        g.pose().pushMatrix();
        g.pose().translate(Math.round(left), y);
        g.pose().scale(scale, scale);
        Lettering.outlined(g, font.prepareText(recolour(text, outlineRgb), 0f, 0f, Ink.a(alpha, outlineRgb), false, false, 0),
                font.prepareText(text, 0f, 0f, argb, false, false, 0), 1f / scale);
        g.pose().popMatrix();
    }

    /** {@link #big} in the event's gold with its maroon edge. */
    public static void gold(GuiGraphics g, String s, float x, float y, int scale, float alpha, int align) {
        big(g, title(s), x, y, scale, Ink.a(alpha, Ink.GOLD), Ink.GOLD_OUTLINE, align);
    }

    private static FormattedCharSequence recolour(FormattedCharSequence seq, int rgb) {
        TextColor colour = TextColor.fromRgb(rgb & 0xFFFFFF);
        // Nearly always one style for all letters, so it is only made again when it changes.
        Style[] last = new Style[2];
        return sink -> seq.accept((i, style, cp) -> {
            if (style != last[0]) {
                last[0] = style;
                last[1] = style.withColor(colour);
            }
            return sink.accept(i, last[1], cp);
        });
    }

    /** Wrapped body text; returns the height used. */
    public static int paragraph(GuiGraphics g, Component c, float x, float y, int width, int argb, int shadowRgb, int lineGap) {
        List<FormattedCharSequence> lines = font().split(c, width);
        float ly = y;
        for (FormattedCharSequence line : lines) {
            g.pose().pushMatrix();
            g.pose().translate(x, ly);
            if (shadowRgb != -1) {
                g.pose().pushMatrix();
                g.pose().translate(1f, 1f);
                g.drawString(font(), recolour(line, shadowRgb), 0, 0, (argb & 0xFF000000) | (shadowRgb & 0xFFFFFF), false);
                g.pose().popMatrix();
            }
            g.drawString(font(), line, 0, 0, argb, false);
            g.pose().popMatrix();
            ly += font().lineHeight + lineGap;
        }
        return Math.round(ly - y);
    }

    /** Shortens to {@code maxWidth} with an ellipsis, in the given font. */
    public static MutableComponent fit(String s, FontDescription fontDesc, int maxWidth) {
        MutableComponent whole = in(s, fontDesc);
        if (width(whole) <= maxWidth) return whole;
        for (int n = s.length() - 1; n > 0; n--) {
            MutableComponent cut = in(s.substring(0, n).stripTrailing() + "...", fontDesc);
            if (width(cut) <= maxWidth) return cut;
        }
        return in("...", fontDesc);
    }

    // ---- wording of numbers ----

    /** 1842 -> "1,842". */
    public static String number(long n) {
        // By hand: String.format is slow, and numbers are written every frame.
        if (n > -1000 && n < 1000) return Long.toString(n);
        StringBuilder s = new StringBuilder(26).append(n);
        for (int i = s.length() - 3, first = n < 0 ? 1 : 0; i > first; i -= 3) s.insert(i, ',');
        return s.toString();
    }

    /** 3 -> "3rd". */
    public static String ordinal(int n) {
        int m = Math.abs(n) % 100;
        String end = m >= 11 && m <= 13 ? "th" : switch (m % 10) {
            case 1 -> "st";
            case 2 -> "nd";
            case 3 -> "rd";
            default -> "th";
        };
        return n + end;
    }

    /** Milliseconds as a countdown: "0:42", "12:05". Rounds up, like a clock that is still showing the second. */
    public static String clock(long ms) {
        long s = Math.max(0, (ms + 999) / 1000);
        return (s / 60) + ":" + two(s % 60);
    }

    /** Milliseconds as a lap/split time: "0:42.31". */
    public static String split(long ms) {
        ms = Math.max(0, ms);
        return (ms / 60000) + ":" + two((ms / 1000) % 60) + "." + two((ms % 1000) / 10);
    }

    private static String two(long n) {
        return n < 10 ? "0" + n : Long.toString(n);
    }

    /** "+3", "-2", "0" with a real sign. */
    public static String signed(long n) {
        return n > 0 ? "+" + number(n) : number(n);
    }

    /** "1 kill" / "3 kills". */
    public static String count(long n, String one, String many) {
        return number(n) + " " + (n == 1 ? one : many);
    }
}
