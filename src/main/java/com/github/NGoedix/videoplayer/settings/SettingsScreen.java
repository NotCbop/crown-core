package com.github.NGoedix.videoplayer.settings;

import com.github.NGoedix.videoplayer.client.Pages;
import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownButton;
import com.github.NGoedix.videoplayer.kit.widget.CrownField;
import com.github.NGoedix.videoplayer.kit.widget.CrownWidget;
import com.github.NGoedix.videoplayer.kit.widget.Scroll;
import com.github.NGoedix.videoplayer.killfeed.KillFeed;
import com.github.NGoedix.videoplayer.scoreboard.BroadcastBoard;
import com.github.NGoedix.videoplayer.settings.CrownConfig.Group;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;

/**
 * Every preference, a group at a time or by searching all of them. Next to the list is a window into the world with a
 * small copy of whatever the pointer is on, so a setting can be judged without leaving the page.
 */
final class SettingsScreen extends CrownScreen {

    private static final int TOP = 40, PAD = 8, LINE_H = 10, MOST_AIR = 20, NARROW = 150;
    /** The page comes back where it was left, but only for this session. */
    private static Group lastGroup = Group.INTERFACE;

    /** One line as laid out for the current width; a row without a line is a heading among search results. */
    private static final class Row {
        Line line;
        Group heading;
        int y, h, air;
        List<Component> about = List.of();
        CrownWidget control;
        ResetArrow reset;
        /** The sentence has the whole width under the control, instead of a column too narrow to read. */
        boolean under;
        final Motion.Glide over = new Motion.Glide(180f, 0f);
    }

    private final List<Line> lines = new ArrayList<>();
    private final List<Group> groups = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private final Scroll scroll = new Scroll();
    private final SettingsPicture picture = new SettingsPicture();
    private Group group = lastGroup;
    private String typed = "";
    private Line focus;
    private GroupIndex index;
    private CrownField field;
    private int listX, listW, listH, contentH, picX, picW, picH;
    /** The panel is only as tall as what is in it. */
    private final Motion.Glide panelH = new Motion.Glide(320f);
    private long filledAt;
    private long soundAt;

    SettingsScreen(Screen parent) {
        super("Settings", parent, Backdrop.CLEAR);
        collect();
    }

    private void collect() {
        for (CrownConfig.Option<?> o : CrownConfig.ALL) {
            if (o == CrownConfig.killFeedMax) lines.add(Line.toggle("killFeed", Group.KILL_FEED, "Show the kill feed",
                    "Who got whom, in the corner of the screen. The server can hide it in some games.", true,
                    () -> KillFeed.userEnabled, KillFeed::setUserEnabled));
            lines.add(Line.of(o));
            if (o == CrownConfig.gameFov) lines.add(Line.link("fovPages", Group.HUD, "Pick each game's field of view",
                    "Look at the world while you choose.", "Pick", () -> page("fov")));
            if (o == CrownConfig.hudScale) lines.add(Line.toggle("scoreboard", Group.HUD, "Crown scoreboard",
                    "The server's sidebar in Crown's look. Off brings the usual one back.", true,
                    () -> BroadcastBoard.userEnabled, BroadcastBoard::setUserEnabled));
        }
        lines.add(Line.link("tryHud", Group.HUD, "Try the HUD", "Every game's panels with pretend scores.", "Try", () -> page("try")));
        if (Pages.all().containsKey("layout")) lines.add(Line.link("layout", Group.HUD, "Move the HUD",
                "Drag each piece to where you want it.", "Move", () -> page("layout")));
        for (Group g : Group.values()) if (lines.stream().anyMatch(l -> l.group == g)) groups.add(g);
        if (!groups.contains(group)) group = groups.getFirst();
    }

    private void page(String id) {
        Pages.Page page = Pages.all().get(id);
        if (page != null) go(page.open().apply(this));
    }

    // ---- layout ----

    @Override
    protected void build() {
        boolean words = width >= 540;
        int indexW = words ? 116 : 27;
        int rowH = Math.min(24, (height - TOP - 10) / groups.size());
        index = addRenderableWidget(new GroupIndex(TOP, indexW, rowH, words, groups, typed.isBlank() ? groups.indexOf(group) : -1, this::open));

        listX = indexW + 11;
        int room = width - listX - 14;
        picW = room >= 360 ? Math.min(340, Math.max(124, Math.round(room * 0.39f))) : 0;
        listW = Math.min(470, room - (picW > 0 ? picW + 16 : 0));
        listH = height - TOP - 12;
        picX = listX + listW + 16;
        picH = Math.min(picW * 9 / 16, listH - 60);

        int fieldW = Math.min(170, width / 3);
        field = addRenderableWidget(new CrownField(width - 14 - fieldW, 9, fieldW, "search", "Find a setting", typed, this::search));
        if (picW > 0) {
            int y = TOP + picH + 14;
            addRenderableWidget(CrownButton.enamel(picX, y, picW, "Try the HUD", "play", () -> page("try")));
            if (Pages.all().containsKey("layout"))
                addRenderableWidget(CrownButton.enamel(picX, y + 26, picW, "Move the HUD", "monitor", () -> page("layout")));
        }
        fill();
    }

    private void open(int i) {
        group = lastGroup = groups.get(i);
        typed = "";
        if (!field.getValue().isEmpty()) field.setValue("");
        turnTo();
    }

    private void search(String text) {
        if (text.equals(typed)) return;
        typed = text;
        index.set(typed.isBlank() ? groups.indexOf(group) : -1);
        turnTo();
    }

    private void turnTo() {
        focus = null;
        scroll.toTop();
        filledAt = Motion.now();
        fill();
    }

    /** Lays out the rows of the group, or of the search. */
    private void fill() {
        for (Row r : rows) {
            if (r.line == null) continue;
            removeWidget(r.control);
            removeWidget(r.reset);
        }
        rows.clear();
        contentH = 0;
        Group heading = null;
        for (Group g : groups) {
            if (typed.isBlank() && g != group) continue;
            for (Line line : lines) {
                if (line.group != g || !typed.isBlank() && !line.matches(typed)) continue;
                if (picW > 0 && typed.isBlank() && (line.key.equals("tryHud") || line.key.equals("layout"))) continue;
                if (!typed.isBlank() && heading != g) addHeading(heading = g);
                addRow(line);
            }
        }
        if (focus == null) for (Row r : rows) {
            if (r.line == null) continue;
            focus = r.line;
            break;
        }
        if (typed.isBlank()) spread();
    }

    /** A short group in a tall window gets more air instead of leaving half the page empty. */
    private void spread() {
        int extra = rows.isEmpty() ? 0 : Math.max(0, Math.min(MOST_AIR, (listH - 12 - contentH) / rows.size())) & ~1;
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            r.y += i * extra;
            r.h += extra;
            r.air = extra / 2;
        }
        contentH += rows.size() * extra;
    }

    private void addHeading(Group g) {
        Row row = new Row();
        row.heading = g;
        row.y = contentH;
        row.h = 22;
        contentH += row.h;
        rows.add(row);
    }

    private void addRow(Line line) {
        Row row = new Row();
        row.line = line;
        row.y = contentH;
        row.control = line.control(Math.max(96, listW * 2 / 5), () -> touched(line));
        row.reset = new ResetArrow(line, () -> touched(line));
        int textW = inner() - row.control.getWidth() - ResetArrow.SIZE - PAD * 2 - 8;
        row.under = textW < NARROW && row.control.getWidth() > 60;
        if (row.under) textW = inner() - PAD * 2;
        List<Component> about = new ArrayList<>();
        for (FormattedText part : font.getSplitter().splitLines(line.about, textW, Style.EMPTY)) about.add(Type.body(part.getString().trim()));
        row.about = about;
        row.h = (row.under ? 32 : 28) + about.size() * LINE_H;
        contentH += row.h;
        addWidget(row.control);
        addWidget(row.reset);
        rows.add(row);
    }

    /** Width of the scrolled part: the panel without its edges and the scroll groove. */
    private int inner() {
        return listW - 8 - 12;
    }

    private void touched(Line line) {
        focus = line;
        picture.poke();
        if (line.key.equals("eventVolume")) soundAt = Motion.now() + 180;
    }

    // ---- drawing ----

    @Override
    protected void paint(GuiGraphics g, int mouseX, int mouseY, long now) {
        boolean window = picW > 0 && minecraft.level != null;
        backdrop(g, window);
        if (soundAt != 0 && now > soundAt) {
            soundAt = 0;
            Sfx.event("coin");
        }
        list(g, mouseX, mouseY, now);
        if (picW > 0) picture(g, window, now);
        titlePlate(g, 16);
        // With only pictures down the side, the list says which group it is.
        if (!index.words() && typed.isBlank()) Kit.titlePlate(g, group.title, listX + 10, TOP - 7, arrive(2), -1f);
        index.setArrival(arrive(1));
        field.setArrival(arrive(2));
    }

    /** The page, with a hole where the world shows through. */
    private void backdrop(GuiGraphics g, boolean window) {
        if (!window) {
            page(g, width, height, 1f);
            return;
        }
        pagePart(g, 0, 0, width, TOP);
        pagePart(g, 0, TOP + picH, width, height - TOP - picH);
        pagePart(g, 0, TOP, picX, picH);
        pagePart(g, picX + picW, TOP, width - picX - picW, picH);
    }

    private void pagePart(GuiGraphics g, int x, int y, int w, int h) {
        Draw.clip(g, x, y, w, h);
        page(g, width, height, 1f);
        Draw.unclip(g);
    }

    private void picture(GuiGraphics g, boolean window, long now) {
        float in = arrive(3);
        if (!window) Draw.rect(g, picX, TOP, picW, picH, Ink.solid(0x6FA9F2), Ink.solid(0xBFD9F7));
        else if (in < 1f) Draw.rect(g, picX, TOP, picW, picH, Ink.a(1f - in, Ink.ROYAL));
        if (focus != null) picture.draw(g, picX, TOP, picW, picH, focus, now);
        int edge = Ink.solid(Ink.dark(Ink.ROYAL, 0.70f));
        g.fill(picX - 1, TOP - 1, picX + picW + 1, TOP, edge);
        g.fill(picX - 1, TOP + picH, picX + picW + 1, TOP + picH + 1, edge);
        g.fill(picX - 1, TOP, picX, TOP + picH, edge);
        g.fill(picX + picW, TOP, picX + picW + 1, TOP + picH, edge);
        Kit.frame(g, picX - 5, TOP - 5, picW + 10, picH + 10, 1f, in);
    }

    private void list(GuiGraphics g, int mouseX, int mouseY, long now) {
        float in = arrive(2);
        int tall = Math.round(panelH.to(rows.isEmpty() ? Math.min(listH, 110) : Math.min(listH, contentH + 12)));
        Kit.panel(g, listX, TOP, listW, tall, Ink.DEEP, 1f, 4, Kit.DIAGONAL, true);
        int x = listX + 4, y = TOP + 6, w = inner(), h = tall - 12;
        if (rows.isEmpty()) nothing(g, tall, in);
        float offset = scroll.begin(g, x, y, w, h, contentH);
        int target = (int) Math.round(scroll.inside(0));
        boolean inside = scroll.over(mouseX, mouseY);
        int n = 0;
        for (Row row : rows) {
            // Also the ones out of sight: left where they were last drawn, they would catch clicks meant for another row.
            if (row.line != null) place(row, x + w, y - target);
            if (row.y + row.h < offset || row.y > offset + h) continue;
            float p = Motion.out(Motion.progress(now, Math.max(filledAt, openedAt()), 60 + n++ * 32L, 420));
            boolean over = inside && scroll.inside(mouseY) >= y + row.y && scroll.inside(mouseY) < y + row.y + row.h;
            if (over && row.line != null) focus = row.line;
            g.pose().pushMatrix();
            g.pose().translate(Motion.reduced() ? 0f : (1f - p) * -10f, y);
            if (row.line == null) heading(g, row, x, p);
            else words(g, row, x, w, p, over);
            g.pose().popMatrix();
            if (row.line != null) controls(g, row, target, p, mouseX, mouseY);
        }
        scroll.end(g, in);
        // What goes on below the edge fades out instead of being cut through a word.
        if (contentH - offset > h + 1) Draw.rect(g, x, y + h - 16, w, 16, Ink.a(0f, 0x10368C), Ink.a(0.95f, 0x10368C));
    }

    private void nothing(GuiGraphics g, int tall, float in) {
        int cx = listX + listW / 2, cy = TOP + tall / 2 + 2;
        Icon.sized(g, "search", cx - 16, cy - 34, 32, in * 0.8f);
        Type.on(g, Type.title("Nothing found"), cx, cy + 4, Ink.a(in, Ink.CREAM), Ink.DEEP, Type.CENTER);
        Type.on(g, Type.body("Try a shorter word."), cx, cy + 17, Ink.a(in, Ink.quietOn(Ink.DEEP)), Ink.DEEP, Type.CENTER);
    }

    private void heading(GuiGraphics g, Row row, int x, float p) {
        Icon.large(g, row.heading.icon, x + PAD - 2, row.y + 3, p);
        Type.on(g, Type.title(row.heading.title), x + PAD + 19, row.y + 8, Ink.a(p, Ink.GOLD), Ink.DEEP, Type.LEFT);
    }

    private void words(GuiGraphics g, Row row, int x, int w, float p, boolean over) {
        float h = row.over.to(over || getFocused() == row.control || getFocused() == row.reset ? 1f : 0f);
        if (h > 0.01f) Kit.strip(g, x, row.y + 1, w, row.h - 3, Ink.ROYAL, p * h * 0.55f, 7);
        if (row != rows.getLast()) g.fill(x + PAD, row.y + row.h - 1, x + w - PAD, row.y + row.h, Ink.a(p * 0.55f, Ink.dark(Ink.DEEP, 0.45f)));
        int tx = x + PAD + (Motion.reduced() ? 0 : Math.round(h * 2f));
        Component label = Type.fit(row.line.label, Type.TITLE, w - row.control.getWidth() - ResetArrow.SIZE - PAD * 2);
        Type.on(g, label, tx, row.y + 8 + row.air, Ink.a(p, Ink.CREAM), Ink.DEEP, Type.LEFT);
        int ty = row.y + (row.under ? 25 : 21) + row.air;
        for (Component line : row.about) {
            Type.on(g, line, tx, ty, Ink.a(p, Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.LEFT);
            ty += LINE_H;
        }
    }

    private static void place(Row row, int right, int top) {
        CrownWidget c = row.control;
        int middle = top + row.y + (row.under ? 12 + row.air : (row.h - 2) / 2);
        c.setPosition(right - PAD - c.getWidth(), middle - c.getHeight() / 2);
        row.reset.setPosition(c.getX() - ResetArrow.SIZE - 5, middle - ResetArrow.SIZE / 2);
    }

    /**
     * Controls sit at their real place on screen, so the mouse finds them, while the list around them is drawn
     * shifted: undo that shift for them.
     */
    private void controls(GuiGraphics g, Row row, int target, float p, int mouseX, int mouseY) {
        CrownWidget c = row.control;
        row.line.sync(c);
        c.setArrival(p);
        row.reset.setArrival(p);
        g.pose().pushMatrix();
        g.pose().translate(0f, target);
        c.render(g, mouseX, mouseY, 0f);
        row.reset.render(g, mouseX, mouseY, 0f);
        g.pose().popMatrix();
    }

    // ---- input ----

    /** Rows scrolled out of the panel are still widgets; they must not catch clicks meant for what covers them. */
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (scroll.press(event.x(), event.y())) return true;
        boolean inside = scroll.over(event.x(), event.y());
        rowsVisible(inside);
        try {
            if (super.mouseClicked(event, doubleClick)) return true;
            setFocused(null);
            return false;
        } finally {
            rowsVisible(true);
        }
    }

    private void rowsVisible(boolean visible) {
        for (Row r : rows) {
            if (r.line != null) r.control.visible = r.reset.visible = visible;
        }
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
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return scroll.wheel(mouseX, mouseY, scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape() && !typed.isBlank()) {
            field.setValue("");
            return true;
        }
        boolean used = super.keyPressed(event);
        for (Row r : rows) {
            if (r.line == null || getFocused() != r.control && getFocused() != r.reset) continue;
            scroll.show(r.y, r.h);
            focus = r.line;
        }
        return used;
    }
}
