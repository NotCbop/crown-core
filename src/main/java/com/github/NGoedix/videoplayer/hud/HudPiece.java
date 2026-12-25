package com.github.NGoedix.videoplayer.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.HumanoidArm;

/**
 * One movable part of the Crown HUD. It draws itself at 0,0 in its natural size; {@link Hud} puts it where the player
 * wants it, scales it and glides it in and out. Keep {@link #width()}/{@link #height()} honest: the editor and the
 * edge alignment use them.
 */
public abstract class HudPiece {

    /** Half the width of the hotbar, and the height of it with hearts, hunger and the armour and air above them; both with some air. */
    protected static final int HOTBAR_HALF = 95, ABOVE_HOTBAR = 52;
    private static final int BOTTOM = 4;
    /** The same with the off-hand slot at its side; that one is only as tall as the hotbar itself. */
    private static final int OFFHAND_HALF = 124, ABOVE_OFFHAND = 26;

    /** Key in the saved layout; never change it once shipped. */
    public final String id;
    /** Shown in the layout editor, e.g. "Team panel". */
    public final String title;

    protected HudPiece(String id, String title) {
        this.id = id;
        this.title = title;
    }

    public abstract int width();

    public abstract int height();

    /** Should it be on screen right now? The HUD handles the fade, so this may flip at any time. */
    public abstract boolean wanted();

    /**
     * @param alpha 0..1, already includes the entrance fade
     * @param now   {@code Motion.now()} of this frame
     */
    public abstract void render(GuiGraphics g, float alpha, long now);

    /** What the layout editor shows when there is no live data; most pieces draw the same thing from demo state. */
    public void renderPreview(GuiGraphics g, float alpha, long now) {
        render(g, alpha, now);
    }

    /** Only relevant in this game ("skb"), or null. The editor groups pieces by it. */
    public String game() {
        return null;
    }

    /** Default place: 0 = left/top edge, 1 = right/bottom edge, in between = that share of the free room. */
    public float defaultX() {
        return 0f;
    }

    public float defaultY() {
        return 0.3f;
    }

    /** Pieces that place themselves (full-width banners) return false: the editor then only offers on/off. */
    public boolean movable() {
        return true;
    }

    /** Vertical room (GUI px) to keep from the bottom edge, e.g. to stay above the hotbar. */
    public int bottomMargin() {
        return BOTTOM;
    }

    /** {@link #bottomMargin()} for a panel in a lower corner: beside the hotbar where it fits, otherwise above it. */
    protected final int clearOfHotbar() {
        return clearOf(HOTBAR_HALF, ABOVE_HOTBAR, width());
    }

    /**
     * The same for anything in the bottom middle.
     *
     * @param half   how far it reaches to each side, {@code height} how far up, in GUI px
     * @param widest this piece's width at its widest, so that it does not jump while its width changes
     */
    protected final int clearOf(int half, int height, int widest) {
        int gui = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        float left = Hud.left(this, widest, gui), right = left + widest * Hud.scale(this);
        if (left < gui / 2f + half && right > gui / 2f - half) return height;
        boolean atRight = left > gui / 2f;
        float gap = atRight ? left - gui / 2f : gui / 2f - right;
        return gap < OFFHAND_HALF && offhandSlot(atRight) ? Math.min(height, ABOVE_OFFHAND) : BOTTOM;
    }

    /** The slot is there while the off hand holds something, on the other side of the main hand. */
    private static boolean offhandSlot(boolean atRight) {
        LocalPlayer me = Minecraft.getInstance().player;
        return me != null && !me.getOffhandItem().isEmpty() && atRight == (me.getMainArm() == HumanoidArm.LEFT);
    }
}
