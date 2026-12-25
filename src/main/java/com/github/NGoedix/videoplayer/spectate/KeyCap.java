package com.github.NGoedix.videoplayer.spectate;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Type;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import org.lwjgl.glfw.GLFW;

/** A key as it looks on the keyboard, with the player's own binding on it. It goes down when the key does. */
final class KeyCap {

    static final int HEIGHT = 14;
    private static final int FACE = 0xFFF3D6;
    private static final int MAX_TEXT = 40;

    private final KeyMapping key;
    private String name = "";
    private Component text = Component.empty();
    private int width;

    KeyCap(KeyMapping key) {
        this.key = key;
    }

    /** False when the player removed the binding: then there is nothing to press. */
    boolean bound() {
        return !key.isUnbound();
    }

    int width() {
        refresh();
        return width;
    }

    /** The label only changes when the player rebinds the key. */
    private void refresh() {
        String now = label();
        if (now.equals(name)) return;
        name = now;
        text = Type.fit(now, FontDescription.DEFAULT, MAX_TEXT);
        width = Math.max(15, Type.width(text) + 8);
    }

    private String label() {
        return switch (KeyBindingHelper.getBoundKeyOf(key).getValue()) {
            case GLFW.GLFW_KEY_RIGHT -> "\u2192";
            case GLFW.GLFW_KEY_LEFT -> "\u2190";
            case GLFW.GLFW_KEY_UP -> "\u2191";
            case GLFW.GLFW_KEY_DOWN -> "\u2193";
            default -> key.getTranslatedKeyMessage().getString()
                    .replace("Right ", "R ").replace("Left ", "L ").replace("Keypad ", "Num ");
        };
    }

    void draw(GuiGraphics g, int x, int y, float alpha) {
        refresh();
        int line = Ink.a(alpha, Ink.GOLD_OUTLINE);
        Kit.cut(g, x, y + 1, width, HEIGHT - 1, 2, Kit.ALL, line, line);
        Kit.cut(g, x + 1, y + 2, width - 2, HEIGHT - 3, 1, Kit.ALL, Ink.a(alpha, 0xC79A5B), Ink.a(alpha, 0xC79A5B));
        int down = key.isDown() ? 2 : 0;
        Kit.cut(g, x, y + down, width, HEIGHT - 3, 2, Kit.ALL, line, line);
        Kit.cut(g, x + 1, y + 1 + down, width - 2, HEIGHT - 5, 1, Kit.ALL, Ink.a(alpha, Ink.WHITE), Ink.a(alpha, FACE));
        Type.plain(g, text, x + (width - Type.width(text) + 1) / 2, y + 2 + down, Ink.a(alpha, Ink.GOLD_OUTLINE), Type.LEFT);
    }
}
