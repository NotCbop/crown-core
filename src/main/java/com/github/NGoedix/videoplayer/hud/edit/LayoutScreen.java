package com.github.NGoedix.videoplayer.hud.edit;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.hud.HudLayout;
import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.scoreboard.BroadcastBoard;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The layout editor: every Crown element at its real place over the world, filled with pretend data, to be dragged,
 * resized and switched off. What the elements are is in {@link Element}, the tools in {@link ToolStrip}.
 */
final class LayoutScreen extends CrownScreen {

    private static final float SIZE_STEP = 0.05f;
    /** How far from a corner the mouse still takes hold of it. */
    private static final int GRAB = 6;
    private static final int CROSSHAIR = 9;
    private static final long SAVE_AFTER = 700;

    private enum Gesture { NONE, MOVE, RESIZE }

    /** The game looked at last, when no event says better. */
    private static String lastGame = "skb";

    private final List<Element> elements = new ArrayList<>();
    private final Set<Element> broken = new HashSet<>();
    private final History history = new History(elements);
    private final Marks.Guide guideX = new Marks.Guide(true), guideY = new Marks.Guide(false);
    private Preview preview;
    private GamePicker picker;
    private ToolStrip strip;
    private boolean guiWasHidden;

    private List<Element> shown = List.of();
    private Element selected;
    private long selectedAt;
    private long gameAt;
    private long changedAt = -1;

    private Gesture gesture = Gesture.NONE;
    private double grabX, grabY;
    private int corner;
    private float fixedX, fixedY, baseW, baseH;
    private Float stuckX, stuckY;

    LayoutScreen(Screen parent) {
        super("Move the HUD", parent, Backdrop.CLEAR);
        elements.add(new BoardElement());
        elements.add(new KillFeedElement());
        for (HudPiece piece : Hud.pieces()) elements.add(new PieceElement(piece));
    }

    // ---- opening and closing ----

    @Override
    public void added() {
        super.added();
        Games.Game live = Games.of(CrownState.event().game());
        if (live != null) lastGame = live.id();
        preview = new Preview();
        preview.show(lastGame);
        gameAt = Motion.now();
        Hud.editing = true;
        BroadcastBoard.editing = true;
        // The scoreboard is drawn by the game's own HUD, which F1 would hide.
        guiWasHidden = minecraft.options.hideGui;
        minecraft.options.hideGui = false;
    }

    @Override
    public void removed() {
        endGesture();
        Hud.editing = false;
        BroadcastBoard.editing = false;
        save();
        minecraft.options.hideGui = guiWasHidden;
        preview.close();
    }

    @Override
    protected void build() {
        picker = addRenderableWidget(new GamePicker(width, Games.of(lastGame), this::showGame));
        strip = new ToolStrip(this, this::addRenderableWidget);
    }

    private void showGame(Games.Game game) {
        lastGame = game.id();
        preview.show(lastGame);
        gameAt = Motion.now();
        if (selected != null && selected.game() != null) select(null);
    }

    private void save() {
        changedAt = -1;
        for (Element e : elements) e.save();
        HudLayout.save();
    }

    // ---- drawing ----

    @Override
    protected void paint(GuiGraphics g, int mouseX, int mouseY, long now) {
        if (changedAt >= 0 && gesture == Gesture.NONE && now - changedAt > SAVE_AFTER) save();
        if (minecraft.level == null) page(g, width, height, 1f);
        preview.run(() -> {
            measure();
            dim(g, arrive(0));
            for (Element e : shown) if (e != selected) drawElement(g, e, now);
            if (selected != null) drawElement(g, selected, now);
        });
        guideX.draw(g, stuckX);
        guideY.draw(g, stuckY);
        drawMarks(g, mouseX, mouseY, now);
        boolean dragging = gesture != Gesture.NONE;
        picker.avoid(dragging && selected.y < GamePicker.H + 10
                && selected.x < picker.getX() + picker.getWidth() + 10 && selected.x + selected.w > picker.getX() - 10);
        strip.paint(g, selected, dragging, arrive(2), now);
    }

    private void measure() {
        List<Element> now = new ArrayList<>();
        for (Element e : elements) {
            if (broken.contains(e) || e.game() != null && !e.game().equals(lastGame)) continue;
            try {
                if (e.measure(width, height)) now.add(e);
            } catch (RuntimeException x) {
                giveUp(e, x);
            }
        }
        shown = now;
        if (selected != null && !shown.contains(selected) && gesture == Gesture.NONE) select(null);
    }

    /** A light shade over the world, left out where the scoreboard lies underneath. */
    private void dim(GuiGraphics g, float p) {
        int c = Ink.a(0.30f * p, 0x081230);
        Element board = elements.get(0);
        if (!shown.contains(board)) {
            g.fill(0, 0, width, height, c);
            return;
        }
        int x0 = Math.round(board.x), y0 = Math.round(board.y), x1 = Math.round(board.x + board.w), y1 = Math.round(board.y + board.h);
        g.fill(0, 0, width, y0, c);
        g.fill(0, y1, width, height, c);
        g.fill(0, y0, x0, y1, c);
        g.fill(x1, y0, width, y1, c);
    }

    private void drawElement(GuiGraphics g, Element e, long now) {
        float p = e.game() == null ? arrive(1) : Motion.out(Motion.progress(now, gameAt, 60, 460));
        float slide = Motion.reduced() ? 0f : (1f - p) * (e.x + e.w / 2f > width / 2f ? 14f : -14f);
        g.nextStratum();
        g.pose().pushMatrix();
        g.pose().translate(slide, 0f);
        try {
            e.draw(g, e.on() ? p : 0.32f * p, now);
        } catch (RuntimeException x) {
            giveUp(e, x);
        } finally {
            g.pose().popMatrix();
        }
    }

    private void giveUp(Element e, RuntimeException x) {
        broken.add(e);
        Reference.LOGGER.error("'" + e.key + "' could not be shown in the layout editor", x);
    }

    private void drawMarks(GuiGraphics g, int mouseX, int mouseY, long now) {
        g.nextStratum();
        boolean free = gesture == Gesture.NONE && !overTools(mouseX, mouseY);
        int hotCorner = gesture == Gesture.RESIZE ? corner : free ? cornerAt(mouseX, mouseY) : -1;
        Element under = free && hotCorner < 0 ? pick(mouseX, mouseY) : null;
        for (Element e : shown) {
            if (!e.on()) Marks.hidden(g, e, arrive(1));
            if (e == selected) continue;
            boolean warn = covering(e) != null;
            if (warn) Marks.warning(g, e, arrive(2));
            if (warn || e == under) Marks.hinted(g, e, arrive(2), warn ? Ink.WARN : Ink.CREAM);
        }
        if (selected != null) {
            boolean warn = covering(selected) != null;
            Marks.selected(g, selected, Motion.out(Motion.progress(now, selectedAt, 0, 260)), warn, hotCorner);
            if (warn) Marks.warning(g, selected, 1f);
        }
        if (hotCorner >= 0) g.requestCursor(CursorTypes.CROSSHAIR);
        else if (gesture == Gesture.MOVE || under != null && under.movable()) g.requestCursor(CursorTypes.RESIZE_ALL);
    }

    // ---- what the tools ask ----

    History history() {
        return history;
    }

    /** What is on the screen right now, bottom to top. */
    List<Element> shown() {
        return shown;
    }

    /** What of the game itself this element would hide, or null. Pieces that place themselves know what they do. */
    String covering(Element e) {
        if (!e.on() || !e.movable()) return null;
        if (e.touches(width / 2f - CROSSHAIR, height / 2f - CROSSHAIR, 2 * CROSSHAIR, 2 * CROSSHAIR)) return "crosshair";
        if (e.touches(width / 2f - Snap.HOTBAR_HALF, height - Snap.BARS_H, 2 * Snap.HOTBAR_HALF, Snap.BARS_H)) return "hotbar";
        return null;
    }

    /** Why the element would not show up in play, or null when it does. */
    String switchedOff(Element e) {
        if (!e.on()) return "Hidden while you play";
        if (!(e instanceof PieceElement)) return null;
        boolean off = !CrownConfig.hud.get() || e.game() != null && !CrownConfig.gameHud.get();
        return off ? "Switched off in Settings" : null;
    }

    private void change(String kind, Runnable what) {
        history.begin();
        preview.run(what);
        if (history.end(kind)) changedAt = Motion.now();
    }

    void switchSelected(boolean on) {
        if (selected != null) change("", () -> selected.on(on));
    }

    void stepSize(int direction) {
        Element e = selected;
        if (e == null || !e.sizable() || !shown.contains(e)) return;
        change("size:" + e.key, () -> e.size(fitting(e, e.size() + direction * SIZE_STEP)));
    }

    /** A size that still fits on the screen. */
    private float fitting(Element e, float size) {
        float most = Math.min((width - 8) * e.size() / e.w, (height - 8) * e.size() / e.h);
        return Math.min(size, Math.max(HudLayout.MIN_SCALE, most));
    }

    void resetSelected() {
        if (selected != null) change("", () -> selected.spot(selected.home()));
    }

    void resetAll() {
        change("", () -> elements.forEach(e -> e.spot(e.home())));
        strip.say("Everything is back in place");
    }

    void undo() {
        if (gesture == Gesture.NONE && history.undo()) changedAt = Motion.now();
    }

    void redo() {
        if (gesture == Gesture.NONE && history.redo()) changedAt = Motion.now();
    }

    void copyLayout() {
        minecraft.keyboardHandler.setClipboard(LayoutCode.write(elements));
        strip.say("Copied, send it to anyone");
    }

    void pasteLayout() {
        Map<String, Spot> spots = LayoutCode.read(minecraft.keyboardHandler.getClipboard());
        if (spots == null) {
            Sfx.ui("ui_error");
            strip.say("That is not a layout code");
            return;
        }
        change("", () -> elements.forEach(e -> e.spot(spots.getOrDefault(e.key, e.home()))));
        strip.say("Layout pasted");
    }

    // ---- picking ----

    private void select(Element e) {
        if (e == selected) return;
        selected = e;
        selectedAt = Motion.now();
    }

    private boolean overTools(double x, double y) {
        return strip.contains(x, y) || picker.isMouseOver(x, y);
    }

    /** The topmost element there; the selected one wins, so Tab can reach something that lies underneath. */
    private Element pick(double x, double y) {
        if (selected != null && selected.has(x, y)) return selected;
        for (int i = shown.size() - 1; i >= 0; i--) if (shown.get(i).has(x, y)) return shown.get(i);
        return null;
    }

    /** Which corner of the selected element is there: 0 top left, 1 top right, 2 bottom left, 3 bottom right, or -1. */
    private int cornerAt(double x, double y) {
        if (selected == null || !selected.sizable()) return -1;
        for (int i = 0; i < 4; i++) {
            float cx = (i & 1) == 0 ? selected.x - 2 : selected.x + selected.w + 2;
            float cy = (i & 2) == 0 ? selected.y - 2 : selected.y + selected.h + 2;
            if (Math.abs(x - cx) <= GRAB && Math.abs(y - cy) <= GRAB) return i;
        }
        return -1;
    }

    // ---- mouse ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        picker.close();
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT || strip.contains(event.x(), event.y())) return true;
        corner = cornerAt(event.x(), event.y());
        if (corner >= 0) {
            startResize();
            return true;
        }
        select(pick(event.x(), event.y()));
        if (selected != null && selected.movable()) {
            gesture = Gesture.MOVE;
            grabX = event.x() - selected.x;
            grabY = event.y() - selected.y;
            history.begin();
        }
        return true;
    }

    private void startResize() {
        gesture = Gesture.RESIZE;
        Element e = selected;
        fixedX = (corner & 1) == 0 ? e.x + e.w : e.x;
        fixedY = (corner & 2) == 0 ? e.y + e.h : e.y;
        baseW = e.w / e.size();
        baseH = e.h / e.size();
        history.begin();
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        switch (gesture) {
            case NONE -> {
                return super.mouseDragged(event, dx, dy);
            }
            case MOVE -> preview.run(() -> move(event));
            case RESIZE -> preview.run(() -> resize(event));
        }
        return true;
    }

    private void move(MouseButtonEvent event) {
        Element e = selected;
        float left = (float) (event.x() - grabX), top = (float) (event.y() - grabY);
        Snap.Hit across = null, down = null;
        if (!event.hasShiftDown()) {
            List<Element> others = new ArrayList<>();
            for (Element o : shown) if (o != e && o.on()) others.add(o);
            across = Snap.across(e, left, width, others);
            down = Snap.down(e, top, height, others);
        }
        if (across != null) left = across.start();
        if (down != null) top = down.start();
        e.moveTo(Math.round(left), Math.round(top), width, height);
        // An element may keep its own distance from an edge: then the line it was after is not where it ended up.
        stuckX = across != null && Math.abs(e.x - left) < 1f ? (Float) across.line() : null;
        stuckY = down != null && Math.abs(e.y - top) < 1f ? (Float) down.line() : null;
    }

    private void resize(MouseButtonEvent event) {
        Element e = selected;
        if (baseW < 1f || baseH < 1f) return;
        boolean toLeft = (corner & 1) == 0, toTop = (corner & 2) == 0;
        double vx = (event.x() - fixedX) * (toLeft ? -1 : 1), vy = (event.y() - fixedY) * (toTop ? -1 : 1);
        // how far the mouse is from the corner that stays, along the box's diagonal
        float size = (float) ((vx * baseW + vy * baseH) / (baseW * baseW + baseH * baseH));
        e.size(fitting(e, Math.round(size / SIZE_STEP) * SIZE_STEP));
        e.moveTo(toLeft ? fixedX - e.w : fixedX, toTop ? fixedY - e.h : fixedY, width, height);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        boolean was = gesture != Gesture.NONE;
        endGesture();
        boolean handled = super.mouseReleased(event);
        // The keys belong to the selected element, not to the last button pressed.
        clearFocus();
        return was || handled;
    }

    private void endGesture() {
        if (gesture == Gesture.NONE) return;
        gesture = Gesture.NONE;
        stuckX = stuckY = null;
        if (history.end("")) changedAt = Motion.now();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) return true;
        if (scrollY == 0 || gesture != Gesture.NONE) return true;
        Element under = overTools(mouseX, mouseY) ? null : pick(mouseX, mouseY);
        if (under != null) select(under);
        stepSize(scrollY > 0 ? 1 : -1);
        return true;
    }

    // ---- keys ----

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (gesture != Gesture.NONE && !event.isEscape()) return true;
        if (event.isEscape() && picker.isOpen()) {
            picker.close();
            return true;
        }
        if (event.isCycleFocus()) {
            cycle(event.hasShiftDown() ? -1 : 1);
            return true;
        }
        return event.hasControlDownWithQuirk() ? shortcut(event) : elementKey(event) || super.keyPressed(event);
    }

    private boolean shortcut(KeyEvent event) {
        switch (event.key()) {
            case GLFW.GLFW_KEY_Z -> {
                if (event.hasShiftDown()) redo();
                else undo();
            }
            case GLFW.GLFW_KEY_Y -> redo();
            case GLFW.GLFW_KEY_C -> copyLayout();
            case GLFW.GLFW_KEY_V -> pasteLayout();
            default -> {
                return super.keyPressed(event);
            }
        }
        return true;
    }

    private boolean elementKey(KeyEvent event) {
        if (selected == null) return false;
        int by = event.hasShiftDown() ? 10 : 1;
        int dx = event.isLeft() ? -by : event.isRight() ? by : 0, dy = event.isUp() ? -by : event.isDown() ? by : 0;
        if (dx != 0 || dy != 0) {
            Element e = selected;
            if (e.movable()) change("nudge:" + e.key, () -> e.moveTo(e.x + dx, e.y + dy, width, height));
            return true;
        }
        switch (event.key()) {
            case GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> stepSize(1);
            case GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> stepSize(-1);
            case GLFW.GLFW_KEY_SPACE -> {
                switchSelected(!selected.on());
                Sfx.ui(selected.on() ? "ui_toggle_on" : "ui_toggle_off");
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void cycle(int by) {
        if (shown.isEmpty()) return;
        int at = shown.indexOf(selected);
        select(shown.get(at < 0 ? (by > 0 ? 0 : shown.size() - 1) : Math.floorMod(at + by, shown.size())));
    }
}
