package com.github.NGoedix.videoplayer.pause;

import com.github.NGoedix.videoplayer.client.Pages;
import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownButton;
import com.github.NGoedix.videoplayer.kit.widget.CrownTabs;
import com.github.NGoedix.videoplayer.kit.widget.CrownWidget;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.FontDescription;

import java.util.ArrayList;
import java.util.List;

/**
 * Esc on a Crown server: the evening's route on the left, the race for the finale on the right, and every way out of
 * here along the bottom. Minecraft's own menu stays one button away.
 */
final class CrownPauseScreen extends CrownScreen {

    private static final String RACE = "Race to the finale";
    private static final int BUTTON_H = 20, GAP = 4;
    private static final int MAX_W = 780, MAX_MAIN_H = 330;

    /** A button that is still to be placed. {@code about} shows when it is hovered; {@code page} buttons keep their words longest. */
    private record Entry(String label, String icon, String about, int rgb, boolean page, Runnable action) {
        /** @param words what {@link #wrap} settled on; with pictures only they stand closer, to stay on one row */
        int natural(int words) {
            return worded(this, words) ? Type.width(Type.title(label)) + 34 : words == 0 ? 23 : 26;
        }
    }

    private record Placed(CrownWidget widget, String caption) {}

    private final List<Placed> placed = new ArrayList<>();
    private Route route;
    private Race race;
    private CrownTabs tabs;
    private int tab;
    private int left, contentW, mainY, mainH, raceX;
    private String builtFor = "";
    private Placed captioned;
    private long captionAt;
    /** When there was first something to show; later than the opening if the event starts while the menu is open. */
    private long boardSince;

    CrownPauseScreen() {
        super("Crown Championship", null, Backdrop.VEIL);
    }

    // ---- layout ----

    @Override
    protected void build() {
        builtFor = shape();
        placed.clear();
        captioned = null;
        int margin = width < 400 ? 8 : 14;
        contentW = Math.min(width - margin * 2, MAX_W);
        left = (width - contentW) / 2;

        List<Entry> entries = entries();
        int goldW = contentW >= 560 ? 136 : contentW >= 420 ? 108 : 98;
        List<List<Entry>> rows = new ArrayList<>();
        int words = wrap(entries, contentW - goldW - 8, rows);
        int buttonsH = rows.size() * (BUTTON_H + GAP) - GAP;
        mainY = height < 270 ? 38 : 42;
        int space = height < 270 ? 13 : 17;
        int free = height - mainY - buttonsH - space - 10;
        mainH = Math.min(free, MAX_MAIN_H);
        mainY += (free - mainH) / 2;
        int buttonsY = mainY + mainH + space;

        BackPlate back = new BackPlate(left, buttonsY, goldW, buttonsH, this::onClose);
        addRenderableWidget(back);
        placed.add(new Placed(back, null));
        for (int i = 0; i < rows.size(); i++) row(rows.get(i), left + goldW + 8, buttonsY + i * (BUTTON_H + GAP), contentW - goldW - 8, words);
        route = null;
        race = null;
        tabs = null;
        if (CrownState.known()) board();
    }

    private void board() {
        if (boardSince == 0) boardSince = Motion.now();
        int routeW = Math.max(contentW >= 390 ? 136 : 112, Math.min(224, contentW * 31 / 100));
        route = new Route(left, mainY, routeW, mainH);
        raceX = left + routeW + (contentW < 420 ? 10 : 18);
        race = new Race(raceX, mainY, left + contentW - raceX, mainH);
        if (hasGameTab()) {
            tabs = new CrownTabs(raceX + 10, mainY + 1, List.of(new CrownTabs.Tab("Event", null), new CrownTabs.Tab("This game", null)), tab, this::choose);
            addRenderableWidget(tabs);
            race.byGame(tab == 1);
        } else {
            tab = 0;
        }
    }

    private void choose(int index) {
        tab = index;
        race.byGame(index == 1);
    }

    private static boolean hasGameTab() {
        CrownState.Event e = CrownState.event();
        return !CrownState.hideScores() && e.phase().inGame() && e.phase() != CrownState.Phase.DODGEBOLT && !e.game().equals("db");
    }

    /** What the arrangement depends on; when it changes the page is laid out again. */
    private static String shape() {
        return CrownState.known() + " " + hasGameTab();
    }

    private List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        for (Pages.Page page : Pages.all().values()) {
            if (page.menu()) out.add(new Entry(page.title(), page.icon(), page.about(), Ink.ROYAL, true, () -> go(page.open().apply(this))));
        }
        out.add(new Entry("Options", "tools", "Minecraft's controls, video and sound", Ink.NIGHT, false, () -> go(new OptionsScreen(this, minecraft.options))));
        out.add(new Entry("Minecraft menu", "chest", "Advancements, statistics, server links", Ink.NIGHT, false, () -> go(new PauseScreen(true))));
        out.add(new Entry("Leave", "exit", "Disconnect from the server", LeaveScreen.RED, false, this::leave));
        return out;
    }

    /**
     * Splits the buttons over at most two rows. Words go when they do not fit: first those of Minecraft's own buttons,
     * then all of them.
     *
     * @return 2 everything has words, 1 only pages, 0 pictures only
     */
    private static int wrap(List<Entry> entries, int room, List<List<Entry>> rows) {
        for (int words = 2; ; words--) {
            rows.clear();
            List<Entry> row = new ArrayList<>();
            int used = 0;
            for (Entry e : entries) {
                int w = e.natural(words);
                if (!row.isEmpty() && used + GAP + w > room) {
                    rows.add(row);
                    row = new ArrayList<>();
                    used = 0;
                }
                used += (row.isEmpty() ? 0 : GAP) + w;
                row.add(e);
            }
            rows.add(row);
            if (rows.size() == 2) balance(rows, words, room);
            if (rows.size() <= 2 || words == 0) return words;
        }
    }

    /** Moves buttons down until both rows are about as full. */
    private static void balance(List<List<Entry>> rows, int words, int room) {
        List<Entry> top = rows.get(0), bottom = rows.get(1);
        while (top.size() > 1) {
            int moved = top.getLast().natural(words) + GAP;
            if (length(bottom, words) + moved > Math.min(room, length(top, words) - moved / 2)) return;
            bottom.addFirst(top.removeLast());
        }
    }

    private static int length(List<Entry> row, int words) {
        int used = -GAP;
        for (Entry e : row) used += e.natural(words) + GAP;
        return used;
    }

    private static boolean worded(Entry e, int words) {
        return words == 2 || (words == 1 && e.page);
    }

    /** One row, its buttons widened evenly until it is as wide as the page. Picture-only buttons keep their size. */
    private void row(List<Entry> row, int x, int y, int room, int words) {
        int stretchy = 0;
        for (Entry e : row) if (worded(e, words)) stretchy++;
        int spare = Math.max(0, room - length(row, words)), bx = x, share = stretchy == 0 ? row.size() : stretchy;
        for (Entry e : row) {
            boolean text = worded(e, words);
            int w = e.natural(words);
            if (text || stretchy == 0) {
                int extra = spare / share--;
                spare -= extra;
                w += extra;
            }
            CrownButton b = CrownButton.enamel(bx, y, w, BUTTON_H, e.rgb, text ? e.label : "", e.icon, e.action);
            if (!text) b.spoken(e.label);
            addRenderableWidget(b);
            placed.add(new Placed(b, text ? e.about : e.label));
            bx += w + GAP;
        }
    }

    private void leave() {
        if (CrownState.phase().inGame()) go(new LeaveScreen(this));
        else LeaveScreen.disconnect(minecraft, this);
    }

    @Override
    public void tick() {
        if (!builtFor.equals(shape())) rebuildWidgets();
    }

    // ---- painting ----

    @Override
    protected void paint(GuiGraphics g, int mouseX, int mouseY, long now) {
        for (int i = 0; i < placed.size(); i++) placed.get(i).widget.setArrival(arrive(4 + i / 2));
        String name = CrownState.known() ? CrownState.event().name() : getTitle().getString();
        titlePlate(g, Type.fit(name, Type.TITLE, (contentW - 30) / 2).getString(), left);
        if (route == null) {
            waiting(g);
            return;
        }
        long since = Math.max(boardSince, openedAt());
        route.draw(g, since, now);
        int header = tabs != null ? tabs.getWidth() + 10 : Type.width(Type.title(RACE)) + 28;
        race.draw(g, header, since, now);
        if (tabs == null) Kit.titlePlate(g, race.comparing() ? RACE : "The teams", raceX + 10, mainY - 5, arrive(2), -1f);
        else tabs.setArrival(arrive(2));
    }

    /** Nothing from the server yet: all sixteen games on their own colours, and a friendly word. */
    private void waiting(GuiGraphics g) {
        int cols = 8, tileW = Math.min(64, (contentW - 7 * 6) / cols), tileH = Math.max(20, Math.min(48, (mainH - 60) / 2));
        int wallW = cols * (tileW + 6) - 6, x = left + (contentW - wallW) / 2;
        int y = mainY + Math.max(0, (mainH - tileH * 2 - 6 - 44) / 2);
        for (int i = 0; i < Games.ALL.size(); i++) {
            Games.Game game = Games.ALL.get(i);
            float p = arrive(1 + i % cols);
            int tx = x + (i % cols) * (tileW + 6), ty = y + (i / cols) * (tileH + 6);
            Kit.panel(g, tx, ty, tileW, tileH, game.rgb(), p, 4, Kit.DIAGONAL, false);
            game.drawChecker(g, tx + 4, ty + 4, tileW - 8, tileH - 8, 0f, p);
            int cell = tileH >= 40 ? 32 : 16;
            game.drawIcon(g, tx + (tileW - cell) / 2, ty + (tileH - cell) / 2, cell, p);
        }
        int ty = y + tileH * 2 + 20;
        Type.draw(g, Type.title("No event right now"), left + contentW / 2f, ty, 2f, Ink.a(arrive(4), Ink.CREAM), Ink.INK, Type.CENTER);
        Type.on(g, Type.fit("The games and the standings show up here once one starts.", FontDescription.DEFAULT, contentW),
                left + contentW / 2f, ty + 24, Ink.a(arrive(5), Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.CENTER);
    }

    @Override
    protected void paintOver(GuiGraphics g, int mouseX, int mouseY, long now) {
        if (race != null) race.drawHover(g, mouseX, mouseY, width, height, now);
        Placed over = null;
        for (Placed b : placed) {
            if (b.caption != null && !b.caption.isEmpty() && (b.widget.isHovered() || over == null && b.widget.isFocused())) over = b;
        }
        if (over != captioned) {
            captioned = over;
            captionAt = now;
        }
        if (over != null) caption(g, over, Motion.out(Motion.progress(now, captionAt, 150, 220)));
    }

    /** One line about the button, above both rows so it never covers another one. */
    private void caption(GuiGraphics g, Placed b, float p) {
        var text = Type.body(b.caption);
        int w = Type.width(text) + 14;
        int x = Math.max(4, Math.min(width - w - 4, b.widget.getX() + (b.widget.getWidth() - w) / 2)), y = placed.getFirst().widget.getY() - 17;
        Kit.panel(g, x, y, w, 15, Ink.NIGHT, p, 2, Kit.DIAGONAL, false);
        Type.on(g, text, x + 7, y + 4, Ink.a(p, Ink.CREAM), Ink.NIGHT, Type.LEFT);
    }
}
