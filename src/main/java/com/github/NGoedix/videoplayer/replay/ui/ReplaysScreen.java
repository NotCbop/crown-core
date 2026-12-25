package com.github.NGoedix.videoplayer.replay.ui;

import com.github.NGoedix.videoplayer.hud.Notices;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownButton;
import com.github.NGoedix.videoplayer.kit.widget.CrownChoice;
import com.github.NGoedix.videoplayer.kit.widget.CrownField;
import com.github.NGoedix.videoplayer.kit.widget.Scroll;
import com.github.NGoedix.videoplayer.replay.format.Replay;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader;
import com.github.NGoedix.videoplayer.replay.format.ReplayStore;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** All recorded games, as a drawer full of tickets. */
final class ReplaysScreen extends CrownScreen {

    private static final String STARRED = "*";
    private static final long UNDO = 7000;
    private static final int MARGIN = 14, CHIP = 21, SORT = 118;

    /** Made-up entries; null for the real ones on disk. */
    private final List<ReplayStore.Entry> samples;
    private List<Ticket> all = new ArrayList<>();
    private List<Ticket> shown = new ArrayList<>();
    private final Set<Games.Game> games = new LinkedHashSet<>();
    private final Map<String, Motion.Glide> chips = new HashMap<>();
    private final Scroll scroll = new Scroll();
    private boolean loaded;

    private String game = "", query = "";
    private int order;

    private Ticket gone;
    private long goneAt;

    private int listTop, listBottom, columns, ticketW, chipsX, chipsY;
    private boolean oneRow;
    /** Chosen with the arrow keys. */
    private Ticket chosen;
    private CrownButton undo;
    private CrownField find;
    private CrownChoice sorting;

    ReplaysScreen(Screen parent) {
        this(parent, null);
    }

    ReplaysScreen(Screen parent, List<ReplayStore.Entry> samples) {
        super("Replays", parent, Backdrop.PAGE);
        this.samples = samples;
        take(samples != null ? samples : ReplayStore.cached());
        loaded = samples != null;
    }

    @Override
    public void added() {
        super.added();
        if (samples == null) refresh(ReplayStore::list);
    }

    /** Leaving the page makes a deletion final. */
    @Override
    public void removed() {
        bury();
    }

    // ---- the replays ----

    private void refresh(Supplier<CompletableFuture<List<ReplayStore.Entry>>> work) {
        work.get().whenCompleteAsync((entries, error) -> {
            loaded = true;
            if (error != null) Notices.push("warning", "That did not work", "The replay folder could not be changed.");
            else take(entries);
            // The first list of a session comes after the page was laid out, and brings the games' chips.
            if (minecraft.screen == this && oneRow != fitsOneRow()) rebuildWidgets();
        }, minecraft);
    }

    /** Keeps the tickets of files that are still there, so they glide instead of blinking. */
    private void take(List<ReplayStore.Entry> entries) {
        Map<Path, Ticket> before = new HashMap<>();
        for (Ticket t : all) before.put(t.entry.path(), t);
        all = new ArrayList<>();
        games.clear();
        for (ReplayStore.Entry e : entries) {
            Ticket old = before.get(e.path());
            Ticket t = old != null && old.header == e.header() ? old : new Ticket(e);
            if (old != null && old != t) t.starred = old.starred;
            all.add(t);
            if (t.game != null) games.add(t.game);
        }
        sift();
    }

    private void sift() {
        List<Ticket> out = new ArrayList<>();
        for (Ticket t : all) {
            if (gone != null && gone.entry.path().equals(t.entry.path())) continue;
            boolean kind = game.isEmpty() || game.equals(STARRED) && t.starred || t.game != null && t.game.id().equals(game);
            // Always asked: it also decides which player the ticket shows.
            if (t.matches(query) && kind) out.add(t);
        }
        Comparator<Ticket> newest = Comparator.comparingLong((Ticket t) -> t.header.startedAt).reversed();
        out.sort(switch (order) {
            case 1 -> newest.reversed();
            case 2 -> Comparator.comparingInt((Ticket t) -> t.header.ticks).reversed().thenComparing(newest);
            case 3 -> Comparator.comparingInt((Ticket t) -> t.header.myPlace <= 0 || CrownState.hideScores() ? 99 : t.header.myPlace).thenComparing(newest);
            default -> newest;
        });
        shown = out;
    }

    private void watch(Ticket t) {
        if (samples != null) {
            Scenes.start("replay.sample");
        } else if (minecraft.level != null) {
            go(new LeaveToWatch(this, t.entry));
        } else {
            Replays.open(t.entry);
        }
    }

    private void star(Ticket t) {
        t.starred = !t.starred;
        Sfx.ui(t.starred ? "ui_toggle_on" : "ui_toggle_off");
        if (samples == null) refresh(() -> ReplayStore.star(t.entry, t.starred));
        else sift();
    }

    /** Only takes it off the list; the file goes when the time to undo is over. */
    private void delete(Ticket t) {
        bury();
        gone = t;
        goneAt = Motion.now();
        Sfx.ui("ui_back");
        sift();
    }

    private void bury() {
        if (gone == null) return;
        ReplayStore.Entry entry = gone.entry;
        if (samples == null) refresh(() -> ReplayStore.delete(entry));
        all.removeIf(t -> t.entry.path().equals(entry.path()));
        gone = null;
    }

    private void undo() {
        gone = null;
        sift();
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        ReplayStore.disk().execute(() -> {
            int added = 0, wrong = 0;
            String name = "", trouble = "";
            for (Path f : files) {
                try {
                    ReplayHeader h = Replay.readHeader(f);
                    copyIn(f);
                    added++;
                    name = Words.name(h);
                } catch (IOException e) {
                    wrong++;
                    trouble = f.getFileName() + " is not a replay";
                }
            }
            if (added > 0) Notices.push("camera", added == 1 ? "Replay added" : added + " replays added", added == 1 ? name : "They are in the list now");
            if (!trouble.isEmpty()) Notices.push("warning", added == 0 ? "Nothing added" : wrong == 1 ? "One file left out" : wrong + " files left out", trouble);
        });
        refresh(ReplayStore::list);
    }

    private static void copyIn(Path from) throws IOException {
        Path folder = ReplayStore.folder();
        Files.createDirectories(folder);
        if (from.toAbsolutePath().getParent().equals(folder.toAbsolutePath())) return;
        String name = from.getFileName().toString();
        String base = name.endsWith(Replay.EXTENSION) ? name.substring(0, name.length() - Replay.EXTENSION.length()) : name;
        Path to = folder.resolve(base + Replay.EXTENSION);
        for (int n = 2; Files.exists(to); n++) to = folder.resolve(base + "_" + n + Replay.EXTENSION);
        Files.copy(from, to);
    }

    private void openFolder() {
        ReplayStore.disk().execute(() -> {
            try {
                Files.createDirectories(ReplayStore.folder());
                Util.getPlatform().openPath(ReplayStore.folder());
            } catch (IOException e) {
                Notices.push("warning", "No folder", "The replay folder could not be made.");
            }
        });
    }

    // ---- layout ----

    @Override
    protected void build() {
        int y = 36, field = fieldWidth();
        oneRow = fitsOneRow();
        chipsX = oneRow ? MARGIN + field + 12 : MARGIN;
        chipsY = oneRow ? y - 1 : y + 23;
        listTop = chipsY + (oneRow ? 26 : 23);
        listBottom = height - 32;
        columns = width >= 820 ? 2 : 1;
        ticketW = (width - 2 * MARGIN - 12 - (columns - 1) * 10) / columns;
        find = addRenderableWidget(new CrownField(MARGIN, y, field, "search", "Find a player", query, s -> {
            query = s;
            sift();
            scroll.toTop();
        }));
        sorting = addRenderableWidget(new CrownChoice(width - MARGIN - SORT, y + 1, SORT, "Order", order, i -> {
            order = i;
            sift();
        }, "Newest first", "Oldest first", "Longest first", "Best place first"));
        addRenderableWidget(CrownButton.enamel(width - MARGIN - 104, height - 27, 104, "Open folder", "chest", this::openFolder));
        undo = addRenderableWidget(CrownButton.gold(MARGIN, height - 27, 62, "Undo", null, this::undo));
        undo.visible = false;
    }

    private int fieldWidth() {
        return Math.max(100, Math.min(170, width / 4));
    }

    /** Whether the chips have room between the search and the order. */
    private boolean fitsOneRow() {
        return width - 2 * MARGIN - fieldWidth() - SORT - 24 >= (games.size() + 2) * CHIP;
    }

    private int rowsHeight() {
        return (shown.size() + columns - 1) / columns * Ticket.SPACING + 6;
    }

    // ---- painting ----

    @Override
    protected void paint(GuiGraphics g, int mouseX, int mouseY, long now) {
        if (gone != null && now - goneAt > UNDO) bury();
        undo.visible = gone != null;
        find.visible = sorting.visible = !all.isEmpty();
        titlePlate(g, MARGIN + 6);
        if (all.isEmpty() && loaded) {
            empty(g);
        } else {
            chips(g, mouseX, mouseY);
            list(g, mouseX, mouseY);
            if (shown.isEmpty() && loaded) nothingFound(g);
        }
        foot(g);
    }

    private List<String> chipIds() {
        List<String> ids = new ArrayList<>(List.of("", STARRED));
        for (Games.Game one : Games.ALL) if (games.contains(one)) ids.add(one.id());
        return ids;
    }

    private void chips(GuiGraphics g, int mouseX, int mouseY) {
        float a = arrive(1);
        int x = chipsX, named = -1;
        String name = "";
        for (String id : chipIds()) {
            boolean over = mouseX >= x && mouseX < x + CHIP && mouseY >= chipsY - 2 && mouseY < chipsY + 21, on = id.equals(game);
            float up = chips.computeIfAbsent(id, k -> new Motion.Glide(200f, 0f)).to(on ? 1f : over ? 0.6f : 0f);
            Games.Game one = Games.of(id);
            g.pose().pushMatrix();
            g.pose().translate(x, chipsY + (Motion.reduced() ? 0f : -2f * up));
            int edge = Ink.a(a, on ? Ink.GOLD : Ink.dark(one == null ? Ink.ROYAL : one.rgb(), 0.6f));
            Kit.cut(g, 0, 0, 19, 19, 2, Kit.DIAGONAL, edge, edge);
            Pieces.checker(g, one, 1, 1, 17, 17, 2, Kit.DIAGONAL, 0f, a);
            float dim = a * (on || game.isEmpty() || over ? 1f : 0.55f);
            if (one != null) one.drawIcon(g, 1.5f, 1.5f, 16, dim);
            else Icon.sized(g, id.isEmpty() ? "ticket" : "star", 1.5f, 1.5f, 16, dim);
            g.pose().popMatrix();
            if (on) Kit.diamond(g, x + 6, chipsY + 16, 7, a);
            if (over) {
                named = x + 10;
                name = one != null ? one.name() : id.isEmpty() ? "Every replay" : "Starred";
            }
            x += CHIP;
        }
        if (named >= 0) Pieces.tag(g, name, named, chipsY - 5, width, a);
    }

    private void list(GuiGraphics g, int mouseX, int mouseY) {
        int w = width - 2 * MARGIN - 10, h = listBottom - listTop;
        float offset = scroll.begin(g, MARGIN - 4, listTop, w + 6, h, rowsHeight());
        Ticket on = scroll.over(mouseX, mouseY) ? at(mouseX, mouseY) : null;
        for (int i = 0; i < shown.size(); i++) {
            Ticket t = shown.get(i);
            float ty = t.place.to(5 + i / columns * Ticket.SPACING), tx = t.column.to(i % columns * (ticketW + 10));
            if (ty + Ticket.HEIGHT + 6 < offset || ty - 6 > offset + h) continue;
            float in = arrive(2 + Math.min(8, i));
            g.pose().pushMatrix();
            g.pose().translate(MARGIN + tx + (Motion.reduced() ? 0f : (1f - in) * 30f), listTop + ty);
            t.draw(g, 0, 0, ticketW, t == on || t == chosen, t == on ? part(t, mouseX, mouseY) : "", in);
            g.pose().popMatrix();
        }
        scroll.end(g, arrive(2));
    }

    private Ticket at(double mx, double my) {
        double y = scroll.inside(my) - listTop - 5, x = mx - MARGIN;
        if (x < 0 || y < 0 || y % Ticket.SPACING > Ticket.HEIGHT) return null;
        int column = (int) (x / (ticketW + 10));
        if (column >= columns || x - column * (ticketW + 10) > ticketW) return null;
        int i = (int) (y / Ticket.SPACING) * columns + column;
        return i < shown.size() ? shown.get(i) : null;
    }

    private String part(Ticket t, double mx, double my) {
        int i = shown.indexOf(t);
        return Ticket.part(ticketW, mx - MARGIN - i % columns * (ticketW + 10), (scroll.inside(my) - listTop - 5) % Ticket.SPACING);
    }

    private void nothingFound(GuiGraphics g) {
        String text = !query.isBlank() ? "Nobody called " + query.strip() + " in these replays" : game.equals(STARRED) ? "No starred replays yet"
                : "No replay of that game any more";
        Type.on(g, Type.title(text), width / 2f, (listTop + listBottom) / 2f - 12, Ink.solid(Ink.CREAM), Ink.ROYAL, Type.CENTER);
        if (game.equals(STARRED) && query.isBlank()) {
            Type.on(g, Type.body("A star keeps a replay when old ones make room."), width / 2f, (listTop + listBottom) / 2f + 3,
                    Ink.solid(Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.CENTER);
        }
    }

    /** A blank ticket, and what will be printed on it. */
    private void empty(GuiGraphics g) {
        float a = arrive(1);
        int w = Math.min(330, width - 2 * MARGIN), h = 78, x = (width - w) / 2, y = Math.max(62, (height - h) / 2 - 8), stub = 78;
        boolean records = CrownConfig.recordReplays.get();
        Kit.panel(g, x + stub, y, w - stub, h, Ink.ROYAL, a, 5, Kit.ALL, true);
        Kit.panel(g, x, y, stub, h, Ink.DEEP, a, 5, Kit.ALL, false);
        for (int dy = 9; dy < h - 9; dy += 5) g.fill(x + stub - 1, y + dy, x + stub + 1, y + dy + 3, Ink.a(a, 0x0E2F7C));
        Icon.sized(g, "film", x + stub / 2f - 24, y + h / 2f - 24, 48, a);
        Kit.titlePlate(g, records ? "Nothing here yet" : "Recording is off", x + stub + 12, y - 5, a, -1f);
        Type.paragraph(g, Type.body(records ? "CrownCore records every Crown game you play, on this computer only. Your next game will be waiting here."
                        : "Your games are not being kept. You can switch that on in the settings, under Replays."),
                x + stub + 14, y + 20, w - stub - 28, Ink.a(a, Ink.CREAM), Ink.shadowOn(Ink.ROYAL), 2);
    }

    private void foot(GuiGraphics g) {
        int y = height - 21, room = width - 2 * MARGIN - 114;
        if (gone != null) {
            Type.on(g, Type.fit(Words.name(gone.header) + " is deleted.", FontDescription.DEFAULT, room - 70), MARGIN + 70, y,
                    Ink.solid(Ink.CREAM), Ink.DEEP, Type.LEFT);
            return;
        }
        long bytes = 0;
        for (Ticket t : all) bytes += t.entry.size();
        String count = all.isEmpty() ? "" : Type.count(all.size(), "replay", "replays") + ", " + Words.size(bytes) + ". ";
        String drop = "Drop a replay file on the window to add it.";
        if (Type.width(Type.body(count + drop)) > room) drop = "";
        Type.on(g, Type.body(count + drop), MARGIN, y, Ink.a(arrive(3), Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.LEFT);
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        setFocused(null);
        chosen = null;
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT || all.isEmpty()) return false;
        double mx = event.x(), my = event.y();
        if (scroll.press(mx, my)) return true;
        if (my >= chipsY - 2 && my < chipsY + 21 && mx >= chipsX) {
            int i = (int) ((mx - chipsX) / CHIP);
            List<String> ids = chipIds();
            if (i < ids.size()) {
                game = ids.get(i).equals(game) ? "" : ids.get(i);
                Sfx.ui("ui_click");
                sift();
                scroll.toTop();
                return true;
            }
        }
        Ticket t = scroll.over(mx, my) ? at(mx, my) : null;
        if (t == null) return false;
        switch (part(t, mx, my)) {
            case "star" -> star(t);
            case "trash" -> delete(t);
            default -> {
                Sfx.ui("ui_click");
                watch(t);
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return scroll.drag(event.y()) || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        scroll.release();
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        return super.mouseScrolled(mx, my, sx, sy) || scroll.wheel(mx, my, sy);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (gone != null && event.key() == GLFW.GLFW_KEY_Z && event.hasControlDownWithQuirk()) {
            undo();
            return true;
        }
        if (event.isUp() || event.isDown()) {
            choose(event.isUp() ? -columns : columns);
            return true;
        }
        if (getFocused() != null || !shown.contains(chosen)) return super.keyPressed(event);
        if (event.isSelection()) watch(chosen);
        else if (event.key() == GLFW.GLFW_KEY_DELETE) delete(chosen);
        else if (event.key() == GLFW.GLFW_KEY_S) star(chosen);
        else if (columns > 1 && (event.isLeft() || event.isRight())) choose(event.isLeft() ? -1 : 1);
        else return super.keyPressed(event);
        return true;
    }

    /** Moves the choice through the tickets; the search and the order let go of the keys. */
    private void choose(int by) {
        if (shown.isEmpty()) return;
        int at = shown.indexOf(chosen), to = at < 0 ? 0 : Math.max(0, Math.min(shown.size() - 1, at + by));
        setFocused(null);
        chosen = shown.get(to);
        scroll.show(to / columns * Ticket.SPACING, Ticket.SPACING + 6);
    }
}
