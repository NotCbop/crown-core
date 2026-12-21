package com.github.NGoedix.videoplayer.scoreboard;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * {@code /crownboard edit}: move and resize the scoreboard with the mouse. The board itself keeps being drawn by the
 * HUD underneath (a sample one when the server has no sidebar up, see {@link BroadcastBoard#editing}); this screen
 * only puts a frame with corner handles around it and turns what the mouse does into {@link BoardLayout}:
 * <ul>
 *   <li>drag the box to move it (it snaps to the edges and the middle of the screen);</li>
 *   <li>drag a corner to resize it, the opposite corner stays where it is;</li>
 *   <li>the mouse wheel or +/- also resize it, the arrow keys move it a pixel at a time (ten with Shift);</li>
 *   <li>Shift while dragging switches the snapping off.</li>
 * </ul>
 * Saved when the mouse is let go and when the screen closes.
 */
@Environment(EnvType.CLIENT)
public final class BoardEditScreen extends Screen {

    private static final int FRAME = 0xFFFFC83D;
    private static final int FRAME_HOT = 0xFFFFFFFF;
    private static final int GUIDE = 0x90FFC83D;
    /** How far from a corner the mouse still takes hold of it. */
    private static final int GRAB = 4;
    /** How close (gui pixels) the box has to come to an edge or the middle to snap to it. */
    private static final int SNAP = 4;
    private static final float SCALE_STEP = 0.05f;

    private static final Component HELP_1 = Component.literal("Drag the scoreboard to move it, a corner to resize it");
    private static final Component HELP_2 = Component.literal("Scroll or +/-: size   Arrows: nudge   Shift: no snapping");

    private enum Drag { NONE, MOVE, RESIZE }

    private static boolean openRequested;

    private Drag drag = Drag.NONE;
    // moving: where in the box the mouse took hold of it
    private double grabX;
    private double grabY;
    // resizing: the corner that stays put, which way the dragged one is from it, and the box's size at scale 1
    private float fixedX;
    private float fixedY;
    private int dirX;
    private int dirY;
    private float baseW;
    private float baseH;

    private BoardEditScreen() {
        super(Component.literal("Crown scoreboard layout"));
    }

    public static void register() {
        // A command runs while the chat screen is still closing (it sets the screen to none right after), so the
        // editor is opened on the next tick.
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!openRequested) return;
            openRequested = false;
            if (mc.level != null && mc.player != null) mc.setScreen(new BoardEditScreen());
        });
    }

    public static void open() {
        openRequested = true;
    }

    @Override
    protected void init() {
        BroadcastBoard.editing = true;
        // the board is part of the HUD: with F1 on there would be nothing to drag
        minecraft.options.hideGui = false;

        int y = 34;
        addRenderableWidget(Button.builder(Component.literal("Reset"), b -> {
            BoardLayout.reset();
            BoardToggle.save();
        }).bounds(width / 2 - 82, y, 80, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .bounds(width / 2 + 2, y, 80, 20).build());
    }

    @Override
    public void removed() {
        BroadcastBoard.editing = false;
        BoardToggle.save();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // no blur, no dimming: the point is to see the board where it will be while playing
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int helpW = Math.max(font.width(HELP_1), font.width(HELP_2)) + 12;
        g.fill(width / 2 - helpW / 2, 4, width / 2 + helpW / 2, 58, 0x90000000);
        g.drawCenteredString(font, HELP_1, width / 2, 9, 0xFFFFFFFF);
        g.drawCenteredString(font, HELP_2, width / 2, 21, 0xFFB8C0CC);
        super.render(g, mouseX, mouseY, partialTick);

        float[] b = BroadcastBoard.bounds();
        if (b == null) return;
        int x0 = Math.round(b[0]) - 1;
        int y0 = Math.round(b[1]) - 1;
        int x1 = Math.round(b[0] + b[2]) + 1;
        int y1 = Math.round(b[1] + b[3]) + 1;

        // guide lines while it sits on the middle of the screen
        if (drag == Drag.MOVE) {
            if (Math.abs(b[0] + b[2] / 2f - width / 2f) < 1f) g.fill(width / 2, 0, width / 2 + 1, height, GUIDE);
            if (Math.abs(b[1] + b[3] / 2f - height / 2f) < 1f) g.fill(0, height / 2, width, height / 2 + 1, GUIDE);
        }

        int corner = drag == Drag.RESIZE ? heldCorner() : (drag == Drag.NONE ? cornerAt(b, mouseX, mouseY) : -1);
        boolean inside = mouseX >= x0 && mouseX < x1 && mouseY >= y0 && mouseY < y1;
        boolean hot = drag == Drag.MOVE || (drag == Drag.NONE && corner < 0 && inside);

        int frame = hot ? FRAME_HOT : FRAME;
        g.fill(x0, y0, x1, y0 + 1, frame);
        g.fill(x0, y1 - 1, x1, y1, frame);
        g.fill(x0, y0 + 1, x0 + 1, y1 - 1, frame);
        g.fill(x1 - 1, y0 + 1, x1, y1 - 1, frame);
        for (int i = 0; i < 4; i++) {
            int cx = (i & 1) == 0 ? x0 : x1 - 1;
            int cy = (i & 2) == 0 ? y0 : y1 - 1;
            g.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFF000000);
            g.fill(cx - 1, cy - 1, cx + 2, cy + 2, i == corner ? FRAME_HOT : FRAME);
        }

        // the size, above the box (under it when there is no room)
        String size = Math.round(BoardLayout.scale * 100f) + "%";
        int labelW = font.width(size) + 6;
        int labelX = Math.max(1, Math.min(width - labelW - 1, (x0 + x1) / 2 - labelW / 2));
        int labelY = y0 - 13 >= 0 ? y0 - 13 : y1 + 2;
        g.fill(labelX, labelY, labelX + labelW, labelY + 11, 0xC0000000);
        g.drawString(font, size, labelX + 3, labelY + 2, 0xFFFFFFFF, false);

        if (corner >= 0) g.requestCursor(CursorTypes.CROSSHAIR);
        else if (hot) g.requestCursor(CursorTypes.RESIZE_ALL);
    }

    /** Which corner is under the mouse: 0 top left, 1 top right, 2 bottom left, 3 bottom right; -1 for none. */
    private static int cornerAt(float[] b, double mouseX, double mouseY) {
        for (int i = 0; i < 4; i++) {
            float cx = (i & 1) == 0 ? b[0] : b[0] + b[2];
            float cy = (i & 2) == 0 ? b[1] : b[1] + b[3];
            if (Math.abs(mouseX - cx) <= GRAB && Math.abs(mouseY - cy) <= GRAB) return i;
        }
        return -1;
    }

    private int heldCorner() {
        return (dirX > 0 ? 1 : 0) | (dirY > 0 ? 2 : 0);
    }

    // ------------------------------------------------------------------ mouse

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        float[] b = BroadcastBoard.bounds();
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT || b == null) return false;

        int corner = cornerAt(b, event.x(), event.y());
        if (corner >= 0) {
            drag = Drag.RESIZE;
            dirX = (corner & 1) != 0 ? 1 : -1;
            dirY = (corner & 2) != 0 ? 1 : -1;
            fixedX = dirX > 0 ? b[0] : b[0] + b[2];
            fixedY = dirY > 0 ? b[1] : b[1] + b[3];
            baseW = b[2] / BoardLayout.scale;
            baseH = b[3] / BoardLayout.scale;
            return true;
        }
        if (event.x() >= b[0] && event.x() < b[0] + b[2] && event.y() >= b[1] && event.y() < b[1] + b[3]) {
            drag = Drag.MOVE;
            grabX = event.x() - b[0];
            grabY = event.y() - b[1];
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (drag == Drag.MOVE) {
            float[] b = BroadcastBoard.bounds();
            if (b == null) return true;
            float w = b[2];
            float h = b[3];
            float left = (float) (event.x() - grabX);
            float top = (float) (event.y() - grabY);
            if (!event.hasShiftDown()) {
                int m = BoardLayout.MARGIN;
                if (Math.abs(left + w / 2f - width / 2f) <= SNAP) left = width / 2f - w / 2f;
                else if (left - m <= SNAP) left = m;
                else if (width - m - (left + w) <= SNAP) left = width - m - w;
                if (Math.abs(top + h / 2f - height / 2f) <= SNAP) top = height / 2f - h / 2f;
                else if (top - m <= SNAP) top = m;
                else if (height - m - (top + h) <= SNAP) top = height - m - h;
            }
            BoardLayout.place(left, top, w, h, width, height);
            return true;
        }
        if (drag == Drag.RESIZE) {
            if (baseW < 1f || baseH < 1f) return true;
            // how far the mouse is from the fixed corner, measured along the box's diagonal
            double vx = (event.x() - fixedX) * dirX;
            double vy = (event.y() - fixedY) * dirY;
            float scale = (float) ((vx * baseW + vy * baseH) / (baseW * baseW + baseH * baseH));
            if (!event.hasShiftDown()) scale = Math.round(scale / SCALE_STEP) * SCALE_STEP;
            // (never bigger than the screen)
            int m = BoardLayout.MARGIN;
            float fit = Math.min((width - 2 * m) / baseW, (height - 2 * m) / baseH);
            BoardLayout.setScale(Math.min(scale, Math.max(BoardLayout.MIN_SCALE, fit)));
            float w = baseW * BoardLayout.scale;
            float h = baseH * BoardLayout.scale;
            BoardLayout.place(dirX > 0 ? fixedX : fixedX - w, dirY > 0 ? fixedY : fixedY - h, w, h, width, height);
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (drag != Drag.NONE) {
            drag = Drag.NONE;
            BoardToggle.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && drag == Drag.NONE) step(scrollY > 0 ? 1 : -1);
        return true;
    }

    // ------------------------------------------------------------------ keys

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (drag == Drag.NONE) {
            int by = event.hasShiftDown() ? 10 : 1;
            int dx = event.isLeft() ? -by : (event.isRight() ? by : 0);
            int dy = event.isUp() ? -by : (event.isDown() ? by : 0);
            if (dx != 0 || dy != 0) {
                float[] b = BroadcastBoard.bounds();
                if (b != null) BoardLayout.place(b[0] + dx, b[1] + dy, b[2], b[3], width, height);
                return true;
            }
            int key = event.key();
            if (key == GLFW.GLFW_KEY_EQUAL || key == GLFW.GLFW_KEY_KP_ADD) {
                step(1);
                return true;
            }
            if (key == GLFW.GLFW_KEY_MINUS || key == GLFW.GLFW_KEY_KP_SUBTRACT) {
                step(-1);
                return true;
            }
        }
        return super.keyPressed(event);
    }

    /** One step bigger or smaller, staying where it is anchored. */
    private static void step(int direction) {
        BoardLayout.setScale(Math.round(BoardLayout.scale / SCALE_STEP + direction) * SCALE_STEP);
    }
}
