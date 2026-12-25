package com.github.NGoedix.videoplayer.replay.ui;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Every key of the replay controls, drawn as keys. */
final class KeyHelp {

    private record Line(String does, String... keys) {}

    private static final int COLUMN = 188, ROW = 16;

    private final Spots spots;
    private final Motion.Glide open = new Motion.Glide(300f, 0f);
    private final List<Line> lines;
    private boolean low;
    boolean wanted;

    KeyHelp(Spots spots) {
        this.spots = spots;
        Options o = Minecraft.getInstance().options;
        lines = List.of(
                new Line("Play and pause", "Space"),
                new Line("Five seconds", "Left", "Right"),
                new Line("Ten seconds", "J", "L"),
                new Line("One tick", ",", "."),
                new Line("Skip between events", "Down", "Up"),
                new Line("Slower and faster", "-", "+"),
                new Line("Next player", "Tab"),
                new Line("Fly, follow, their view", "1", "2", "3"),
                new Line("Fly around", name(o.keyUp.getTranslatedKeyMessage()), name(o.keyLeft.getTranslatedKeyMessage()),
                        name(o.keyDown.getTranslatedKeyMessage()), name(o.keyRight.getTranslatedKeyMessage())),
                new Line("Fly down and up", "Q", "E"),
                new Line("Look around", "Right drag"),
                new Line("Fly speed or distance", "Wheel"),
                new Line("Add a camera spot", "K"),
                new Line("Play the camera path", "P"),
                new Line("Hide everything", name(o.keyToggleGui.getTranslatedKeyMessage())),
                new Line("Leave", "Esc", "Esc"));
    }

    private static String name(Component key) {
        String s = key.getString();
        return s.length() > 7 ? s.substring(0, 7) : s;
    }

    /** How far the panel has taken the place of what stands along the top; only in a low window. */
    float covering() {
        return low ? open.get() : 0f;
    }

    void draw(GuiGraphics g, int screenWidth, int bottom, float alpha) {
        float p = open.to(wanted ? 1f : 0f), a = alpha * Math.min(1f, p * 1.4f);
        if (a <= 0.02f) return;
        int columns = screenWidth >= COLUMN * 2 + 30 ? 2 : 1, rows = (lines.size() + columns - 1) / columns;
        int w = columns * COLUMN + 10, h = rows * ROW + 20;
        float fit = Math.min(1f, Math.min((screenWidth - 8) / (float) w, (bottom - 8) / (float) (h + 8)));
        int x = Math.round((screenWidth - w * fit) / 2f), y = Math.max(8, Math.round((bottom - h * fit) / 2f));
        low = y < 34;
        g.nextStratum();
        g.pose().pushMatrix();
        g.pose().translate(x, y + (Motion.reduced() ? 0f : (1f - p) * 12f));
        g.pose().scale(fit, fit);
        Kit.panel(g, 0, 0, w, h, Ink.ROYAL, a);
        Kit.titlePlate(g, "Keys", 10, -6, a, -1f);
        for (int i = 0; i < lines.size(); i++) line(g, lines.get(i), 10 + i / rows * COLUMN, 14 + i % rows * ROW, a);
        g.pose().popMatrix();
        if (p > 0.9f) spots.add("help_panel", x, y, Math.round(w * fit), Math.round(h * fit), null, () -> wanted = false);
    }

    private static void line(GuiGraphics g, Line line, int x, int y, float a) {
        int at = x;
        for (String key : line.keys) {
            Component t = Type.title(key);
            int w = Math.max(13, Type.width(t) + 8);
            Kit.cut(g, at, y, w, 13, 1, Kit.ALL, Ink.a(a, Ink.dark(Ink.ROYAL, 0.72f)), Ink.a(a, Ink.dark(Ink.ROYAL, 0.72f)));
            Kit.cut(g, at + 1, y + 1, w - 2, 10, 1, Kit.ALL, Ink.a(a, Ink.CREAM), Ink.a(a, 0xD9E4FF));
            Type.plain(g, t, at + w / 2f, y + 2, Ink.a(a, Ink.NIGHT), Type.CENTER);
            at += w + 2;
        }
        Type.on(g, Type.body(line.does), at + 4, y + 2, Ink.a(a, Ink.CREAM), Ink.ROYAL, Type.LEFT);
    }
}
