package com.github.NGoedix.videoplayer.hud.edit;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownButton;
import com.github.NGoedix.videoplayer.kit.widget.CrownToggle;
import com.github.NGoedix.videoplayer.kit.widget.CrownWidget;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The editor's tools: the selected element's name on a gold plate with its switch and size, or the tools for the whole
 * layout when nothing is selected. Sits at the bottom, moves to the top when the selection is down there, and slides
 * off the screen while something is dragged close to it.
 */
final class ToolStrip {

    private static final int H = 38;
    private static final int PLATE_OVER = 6;
    private static final int PAD = 8;
    private static final int SIZE_W = 34;
    private static final long SAY = 3200;
    private static final long SURE = 3500;

    private final LayoutScreen screen;
    private final CrownToggle power;
    private final ToolButton smaller, bigger, reset, copy, paste, resetAll, undo, redo;
    private final CrownButton done;
    private final List<CrownWidget> all;

    private final Motion.Glide width = new Motion.Glide(320f);
    private final Motion.Glide dock = new Motion.Glide(420f);
    private final Motion.Glide away = new Motion.Glide(260f, 0f);
    private final Motion.Glide shownSize = new Motion.Glide(220f);
    private Element shownFor;
    private long changedAt = -10_000;
    private String said = "";
    private long saidAt = -SAY;
    private long askedAt = -SURE;
    private int x, y, w;
    private int sizeX;

    ToolStrip(LayoutScreen screen, Consumer<CrownWidget> add) {
        this.screen = screen;
        boolean tight = screen.width < 560;
        power = new CrownToggle(0, 0, "Show it while you play", true, screen::switchSelected);
        smaller = ToolButton.word("-", "Smaller, or scroll down", () -> screen.stepSize(-1));
        bigger = ToolButton.word("+", "Bigger, or scroll up", () -> screen.stepSize(1));
        reset = ToolButton.word("Reset", "Back to where it was made to be", screen::resetSelected);
        copy = ToolButton.word(tight ? "Copy" : "Copy layout", "As a short code to keep or share", screen::copyLayout);
        paste = ToolButton.word(tight ? "Paste" : "Paste layout", "Use the code you copied", screen::pasteLayout);
        resetAll = ToolButton.word("Reset all", "Put everything back", this::askResetAll);
        undo = ToolButton.arrow(false, "Undo", screen::undo);
        redo = ToolButton.arrow(true, "Redo", screen::redo);
        done = CrownButton.gold(0, 0, 42, "Done", null, screen::onClose);
        done.setHeight(ToolButton.H);
        all = List.of(power, smaller, bigger, reset, copy, paste, resetAll, undo, redo, done);
        all.forEach(add);
    }

    /** One line of news in the strip for a few seconds. */
    void say(String text) {
        said = text;
        saidAt = Motion.now();
    }

    private void askResetAll() {
        if (Motion.now() - askedAt < SURE) {
            askedAt = -SURE;
            screen.resetAll();
        } else {
            askedAt = Motion.now();
        }
    }

    boolean contains(double px, double py) {
        return px >= x && px < x + w && py >= y - PLATE_OVER && py < y + H;
    }

    /** Places everything for this frame and paints the panel; the controls draw themselves afterwards. */
    void paint(GuiGraphics g, Element selected, boolean dragging, float arrive, long now) {
        if (selected != shownFor) {
            shownFor = selected;
            changedAt = now;
            askedAt = -SURE;
            saidAt = -SAY;
            if (selected != null) shownSize.snap(selected.size());
        }
        place(selected, dragging, arrive);
        controls(selected, now);

        g.nextStratum();
        Kit.panel(g, x, y, w, H, Ink.NIGHT, 1f, 4, Kit.DIAGONAL, true);
        float glint = (now - changedAt) / 800f;
        String name = selected == null ? "Your layout" : selected.title;
        int plate = Kit.titlePlate(g, name, x + PAD, y - PLATE_OVER, 1f, glint <= 1f && !Motion.reduced() ? glint : -1f);
        int from = x + PAD + plate + 7, room = x + w - 6 - from;
        boolean warns = hovered() == null && news(now) == null && selected != null && screen.covering(selected) != null;
        int ink = warns ? Ink.WARN : Ink.quietOn(Ink.NIGHT);
        if (room > 20) Type.on(g, Type.fit(line(selected, now), Type.body("").getStyle().getFont(), room), from, y + 5, Ink.solid(ink), Ink.NIGHT, Type.LEFT);
        if (selected != null && selected.sizable()) {
            String size = Math.round(shownSize.to(selected.size()) * 100f) + "%";
            Kit.well(g, sizeX, y + 18, SIZE_W, 14, Ink.ROYAL, 1f);
            Type.on(g, Type.title(size), sizeX + SIZE_W / 2f, y + 21, Ink.solid(Ink.CREAM), Ink.DEEP, Type.CENTER);
        }
    }

    // ---- words ----

    private String line(Element selected, long now) {
        ToolButton under = hovered();
        if (now - askedAt < SURE) return "Click again to reset it all";
        String news = news(now);
        if (news != null) return news;
        if (under != null) return under.hint();
        if (power.visible && power.isHovered()) return power.isOn() ? "Shown while you play" : "Hidden while you play";
        if (selected == null) return "Click anything to move it";
        String covered = screen.covering(selected);
        if (covered != null) return "Covers the " + covered;
        String off = screen.switchedOff(selected);
        if (off != null) return off;
        if (!selected.movable()) return "It finds its own place";
        return selected.sizable() ? "Drag it, or pull a corner" : "Drag it to either side";
    }

    private String news(long now) {
        return now - saidAt < SAY ? said : null;
    }

    private ToolButton hovered() {
        for (CrownWidget c : all) if (c instanceof ToolButton b && b.visible && b.isHovered()) return b;
        return null;
    }

    // ---- placing ----

    private void place(Element selected, boolean dragging, float arrive) {
        int want = PAD * 2 + rowWidth(selected);
        w = Math.round(width.to(want));
        x = (screen.width - w) / 2;
        int bottom = screen.height - H - 4, top = GamePicker.H + PLATE_OVER + 6;
        boolean low = dragging || !covers(selected, bottom) || covers(selected, top);
        float at = dock.to(low ? bottom : top);
        boolean hide = dragging && selected != null && near(selected, Math.round(at), 14);
        float gone = Math.max(away.to(hide ? 1f : 0f), Motion.reduced() ? 0f : 1f - arrive);
        boolean below = at > screen.height / 2f;
        y = Math.round(at + gone * (below ? H + PLATE_OVER + 8 : -(H + top)));
    }

    /** Would the strip lie on the selection there, or on anything while nothing is selected? */
    private boolean covers(Element selected, int stripY) {
        if (selected != null) return near(selected, stripY, 2);
        for (Element e : screen.shown()) if (near(e, stripY, 0)) return true;
        return false;
    }

    private boolean near(Element e, int stripY, int margin) {
        return e.touches(x - margin, stripY - PLATE_OVER - margin, w + 2 * margin, H + PLATE_OVER + 2 * margin);
    }

    /** The row for this selection, left to right; null is a wider gap. */
    private List<CrownWidget> row(Element selected) {
        List<CrownWidget> row = new ArrayList<>();
        if (selected == null) {
            row.add(copy);
            row.add(paste);
            row.add(resetAll);
        } else {
            row.add(power);
            row.add(null);
            if (selected.sizable()) {
                row.add(smaller);
                row.add(bigger);
                row.add(null);
            }
            row.add(reset);
        }
        row.add(null);
        row.add(undo);
        row.add(redo);
        row.add(null);
        row.add(done);
        return row;
    }

    private int rowWidth(Element selected) {
        int sum = 0;
        for (CrownWidget c : row(selected)) sum += c == null ? 6 : c.getWidth() + 3 + (c == smaller ? SIZE_W + 3 : 0);
        return sum - 3;
    }

    private void controls(Element selected, long now) {
        List<CrownWidget> row = row(selected);
        for (CrownWidget c : all) c.visible = row.contains(c);
        boolean asks = now - askedAt < SURE;
        resetAll.face(asks ? "Sure?" : "Reset all", asks ? 0xC23B3B : Ink.ROYAL);
        undo.active = screen.history().canUndo();
        redo.active = screen.history().canRedo();
        if (selected != null) power.set(selected.on());
        float in = Motion.out(Motion.progress(now, changedAt, 60, 260));
        int cx = x + PAD;
        for (CrownWidget c : row) {
            if (c == null) {
                cx += 6;
                continue;
            }
            c.setPosition(cx, y + 17 + (c == power ? 1 : 0));
            c.setArrival(c == undo || c == redo || c == done ? 1f : in);
            cx += c.getWidth() + 3;
            if (c == smaller) {
                sizeX = cx;
                cx += SIZE_W + 3;
            }
        }
    }
}
