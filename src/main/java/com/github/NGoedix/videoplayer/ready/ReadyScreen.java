package com.github.NGoedix.videoplayer.ready;

import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownButton;
import com.github.NGoedix.videoplayer.kit.widget.Scroll;
import com.github.NGoedix.videoplayer.state.CrownState;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.FontDescription;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * "Ready for the event?": the answer in big letters, your own face walking a course past everything that was checked,
 * and under it one card per problem with the button that solves it.
 */
final class ReadyScreen extends CrownScreen {

    private static final int EDGE = 20, BUTTON = 112, GAP = 5, COLUMN_GAP = 14;
    private static final long WALK = 1300, REFRESH = 2000;

    private final ReadyDemo.Pretend pretend;
    private final Course course = new Course();
    private final Scroll scroll = new Scroll();
    private final Motion.Glide middle = new Motion.Glide(420f);
    private final Motion.Glide tile = new Motion.Glide(420f);
    private final long[] passed = new long[Check.Station.values().length];
    private final Motion.Glide[] light = new Motion.Glide[passed.length];

    private Report shown;
    private List<Report.Problem> problems = List.of();
    private final List<CrownButton> buttons = new ArrayList<>();
    private long walkStart, walkEnd, asked;
    private boolean arrived;

    /** @param pretend a demo's facts, null for this computer's */
    ReadyScreen(Screen parent, ReadyDemo.Pretend pretend) {
        super("Ready for the event?", parent, Backdrop.PAGE);
        this.pretend = pretend;
        for (int i = 0; i < light.length; i++) light[i] = new Motion.Glide(200f, 0f);
    }

    @Override
    public void added() {
        super.added();
        // Coming back from a page that fixed something: look again without walking the whole way.
        if (pretend == null) look();
    }

    @Override
    protected void build() {
        addRenderableWidget(CrownButton.enamel(width - EDGE - BUTTON, height - 25, BUTTON, "Check again", "refresh", this::again));
        rebuildButtons();
        middle.snap(middleTarget());
        tile.snap(tileTarget());
    }

    private void again() {
        look();
        walk();
    }

    private void look() {
        asked = Motion.now();
        if (pretend == null) ReadyCheck.refresh();
    }

    private void walk() {
        walkStart = Motion.now();
        arrived = false;
        Arrays.fill(passed, 0);
    }

    // ---- keeping up with the result ----

    private void update(long now) {
        if (now - asked > REFRESH) look();
        Report fresh = pretend != null ? pretend.report() : ReadyCheck.report();
        if (fresh == null || fresh == shown) return;
        Report was = shown;
        shown = fresh;
        if (was == null) {
            rebuild();
            middle.snap(middleTarget());
            tile.snap(tileTarget());
            walkStart = Math.max(now, openedAt() + 250);
            return;
        }
        for (int i = 0; i < passed.length; i++) {
            if (passed[i] > 0 && fresh.checks().get(i).level() != was.checks().get(i).level()) passed[i] = now;
        }
        if (!titles(fresh.problems()).equals(titles(problems))) rebuild();
    }

    private static List<String> titles(List<Report.Problem> problems) {
        return problems.stream().map(p -> p.fix().title() + p.fix().button()).toList();
    }

    private void rebuild() {
        problems = shown.problems();
        rebuildButtons();
    }

    /** The cards' buttons take clicks like any widget but are drawn by {@link #cards}, clipped to the list. */
    private void rebuildButtons() {
        for (CrownButton b : buttons) if (b != null) removeWidget(b);
        buttons.clear();
        for (Report.Problem p : problems) {
            Check.Fix fix = p.fix();
            CrownButton b = fix.button() == null ? null
                    : CrownButton.enamel(0, 0, BUTTON, 20, Ink.ROYAL, fix.button(), fix.icon(), () -> fix.action().accept(this));
            buttons.add(b);
            if (b != null) {
                b.visible = false;
                addWidget(b);
            }
        }
    }

    // ---- layout ----

    private boolean small() {
        return width < 480 || height < 300;
    }

    private int letters() {
        return small() ? 2 : 3;
    }

    /** The answer may be bigger still when it is the only thing to read. */
    private int answerLetters() {
        return !small() && arrived && problems.isEmpty() ? 4 : letters();
    }

    /** The foot of the page with your team and the event: tall, flat, or left out. */
    private enum Foot { TALL, FLAT, NONE }

    private record Plan(int tile, Foot foot) {}

    /** The largest course and foot that leave every card in view; the cards come first. */
    private Plan plan() {
        int inner = width - 2 * EDGE;
        for (Foot foot : Foot.values()) {
            if (foot != Foot.NONE && (!Lineup.known() || width < 560 || foot == Foot.FLAT && !Lineup.flatFits(inner))) continue;
            for (int size : new int[]{64, 40, 26}) {
                if (size == 64 && width < 860 || size == 40 && width < 560) continue;
                if (spare(size, foot) >= 0) return new Plan(size, foot);
            }
        }
        return new Plan(26, Foot.NONE);
    }

    private int footHeight(Foot foot) {
        return foot == Foot.NONE ? 0 : Lineup.height(width - 2 * EDGE, foot == Foot.FLAT);
    }

    /** What is above the foot of the page, or above the footnote without one. */
    private int bottom(Foot foot) {
        return height - 36 - (foot == Foot.NONE ? 0 : footHeight(foot) + 16);
    }

    private int courseTop() {
        return 40 + (!small() && problems.isEmpty() ? 4 : letters()) * 8 + 26;
    }

    private int cardsWidth() {
        return width - 2 * EDGE - 8;
    }

    /** Side by side in a wide window, where a single column would be mostly empty. */
    private int columns() {
        return width >= 860 && problems.size() > 1 ? 2 : 1;
    }

    private int cardWidth() {
        return (cardsWidth() - (columns() - 1) * COLUMN_GAP) / columns();
    }

    /** Cards next to each other are equally high. */
    private int rowHeight(int row) {
        int high = 0;
        for (int i = row * columns(); i < Math.min(problems.size(), (row + 1) * columns()); i++) high = Math.max(high, cardHeight(i));
        return high;
    }

    private int cardsHeight() {
        int total = 0;
        for (int row = 0; row * columns() < problems.size(); row++) total += rowHeight(row) + GAP;
        return total;
    }

    /** Room left over when the course is drawn with tiles of this size. */
    private int spare(int size, Foot foot) {
        return bottom(foot) - courseTop() - Course.height(size) - (problems.isEmpty() ? 0 : cardsHeight() + 8);
    }

    private float tileTarget() {
        return plan().tile();
    }

    private float middleTarget() {
        Plan plan = plan();
        int size = plan.tile();
        return courseTop() + Math.max(0, spare(size, plan.foot())) / (problems.isEmpty() ? 2 : 3) + (Course.height(size) - Course.words(size)) / 2f;
    }

    private int cardsTop() {
        int size = Math.round(tile.get()), block = Course.height(size);
        return Math.round(middle.get() - (block - Course.words(size)) / 2f) + block + 6;
    }

    // ---- painting ----

    @Override
    protected void paint(GuiGraphics g, int mouseX, int mouseY, long now) {
        update(now);
        titlePlate(g, EDGE);
        course.place(width, Math.round(middle.to(middleTarget())), Math.round(tile.to(tileTarget())));
        int pointed = course.hit(mouseX, mouseY);
        Foot foot = plan().foot();
        String note = "Staff only see whether you are ready, and why.";
        if (shown != null) {
            float walker = walker(now);
            int card = cards(g, mouseX, mouseY, now);
            track(g, now, walker, card >= 0 ? problems.get(card).station().ordinal() : pointed);
            if (pointed >= 0 && passed[pointed] > 0) note = shown.checks().get(pointed).about();
        }
        answer(g, now);
        if (foot == Foot.NONE) {
            team(g);
        } else {
            Lineup.draw(g, EDGE, height - 36 - footHeight(foot), width - 2 * EDGE, footHeight(foot), foot == Foot.FLAT, answers(),
                    shown == null || !arrived ? null : shown.ready(), arrive(4));
        }
        boolean told = pointed >= 0 && shown != null && passed[pointed] > 0;
        Type.on(g, Type.fit(note, FontDescription.DEFAULT, width - BUTTON - 2 * EDGE - 12), EDGE, height - 19,
                Ink.a(arrive(3), told ? Ink.WHITE : Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.LEFT);
    }

    /** Moves the walker and ticks off what it passes; returns where it is. */
    private float walker(long now) {
        float t = Motion.reduced() ? 1f : Ink.clamp01((now - walkStart) / (float) WALK);
        float x = Motion.lerp(-14f, course.end(shown.ready()), Motion.smooth(t));
        for (int i = 0; i < passed.length; i++) {
            if (passed[i] > 0 || x < course.x(i)) continue;
            passed[i] = now;
            if (!Motion.reduced()) Sfx.ui("ui_slider_tick");
        }
        if (t >= 1f && !arrived) {
            arrived = true;
            walkEnd = now;
            Sfx.ui(shown.ready() ? "ready_ok" : "ready_fail");
        }
        return x;
    }

    private void track(GuiGraphics g, long now, float walker, int lit) {
        float a = arrive(2);
        course.line(g, walker, a);
        course.flag(g, shown.ready() ? a : a * 0.5f);
        for (int i = 0; i < passed.length; i++) {
            float done = passed[i] == 0 ? 0f : Motion.out(Motion.progress(now, passed[i], 0, 420));
            course.station(g, i, shown.checks().get(i), done, light[i].to(i == lit ? 1f : 0f), a);
        }
        CrownState.Team team = CrownState.myTeam();
        int face = course.face();
        g.pose().pushMatrix();
        g.pose().translate(walker - face / 2f - 1, course.lineY(walker) - face / 2f - 1);
        Heads.framed(g, CrownState.selfId(), minecraft.getUser().getName(), 0, 0, face, team == null ? Ink.GOLD : team.rgb(), false, a);
        g.pose().popMatrix();
    }

    private void answer(GuiGraphics g, long now) {
        int s = answerLetters(), y = 40;
        int fixes = shown == null ? 0 : shown.count(Check.Level.FIX), notes = shown == null ? 0 : shown.count(Check.Level.NOTE);
        // Gold is for the good news only.
        boolean ready = arrived && fixes == 0;
        String big, line, icon;
        if (shown == null || !arrived) {
            big = "Checking";
            line = "One moment.";
            icon = "hourglass";
        } else if (fixes > 0) {
            big = Type.count(fixes, "thing", "things") + " to fix";
            line = notes == 0 ? "Then you are ready." : "Then you are ready. " + remarks(notes, " more");
            icon = "warning_red";
        } else {
            big = "You're ready";
            line = notes == 0 ? "Everything works. There is nothing you need to do." : remarks(notes, "");
            icon = "check";
        }
        float p = shown == null || !arrived ? arrive(1) : Motion.out(Motion.progress(now, walkEnd, 0, 460));
        int cell = small() ? 16 : 32;
        g.pose().pushMatrix();
        g.pose().translate(Motion.reduced() ? 0f : (1f - p) * -10f, 0f);
        Icon.sized(g, icon, EDGE, y + (s * 8 - cell) / 2f, cell, p);
        Type.big(g, Type.title(big), EDGE + cell + 8, y, s, Ink.a(p, ready ? Ink.GOLD : Ink.WHITE), ready ? Ink.GOLD_OUTLINE : Ink.shadowOn(Ink.ROYAL), Type.LEFT);
        Type.on(g, Type.body(line), EDGE + 1, y + s * 8 + 9, Ink.a(p, Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.LEFT);
        g.pose().popMatrix();
    }

    private static String remarks(int notes, String more) {
        return notes == 1 ? "One" + more + " thing is worth a look." : notes + more + " things are worth a look.";
    }

    private Map<UUID, Boolean> answers() {
        return pretend != null ? pretend.team() : ReadyCheck.team();
    }

    /** Your team at the top right, on a page with no room for its foot: who has been found ready. Only while the staff is asking. */
    private void team(GuiGraphics g) {
        Map<UUID, Boolean> answers = answers();
        CrownState.Team team = CrownState.myTeam();
        if (team == null || answers.isEmpty()) return;
        List<CrownState.Player> members = team.players();
        int face = small() ? 16 : 24, step = face + 8, w = members.size() * step - 6;
        if (width - w < 300) return;
        float a = arrive(3);
        int x = width - EDGE - w, ready = 0;
        for (CrownState.Player p : members) {
            Boolean answer = answers.get(p.id());
            Heads.framed(g, p.id(), p.name(), x, 12, face, team.rgb(), false, answer == null ? a * 0.55f : a);
            Icon.draw(g, answer == null ? "clock" : answer ? "check" : "warning_red", x + face - 4, 12 + face - 4, a);
            if (Boolean.TRUE.equals(answer)) ready++;
            x += step;
        }
        Type.on(g, Type.title(ready + " of " + members.size() + " ready"), width - EDGE, 12 + face + 9, Ink.a(a, Ink.WHITE), Ink.ROYAL, Type.RIGHT);
    }

    /** One card per problem; returns the one under the pointer or -1. */
    private int cards(GuiGraphics g, int mouseX, int mouseY, long now) {
        if (problems.isEmpty()) return -1;
        int top = cardsTop(), w = cardWidth(), columns = columns();
        float scrolled = scroll.begin(g, EDGE - 8, top, cardsWidth() + 10, Math.max(30, bottom(plan().foot()) + 4 - top), cardsHeight() + 6 - GAP);
        // Back to screen coordinates: the buttons are real widgets and must be where they are drawn.
        g.pose().translate(0f, scrolled);
        int y = top + 4 - Math.round(scrolled), pointed = -1;
        for (int i = 0; i < problems.size(); i++) {
            int h = rowHeight(i / columns), x = EDGE + i % columns * (w + COLUMN_GAP);
            float p = arrived ? Motion.out(Motion.progress(now, walkEnd, 80 + i * 45L, 440)) : 0f;
            if (p > 0.5f && scroll.over(mouseX, mouseY) && mouseX >= x - 4 && mouseX < x + w && mouseY >= y && mouseY < y + h) pointed = i;
            card(g, i, x, y, w, h, p, mouseX, mouseY);
            if (i % columns == columns - 1) y += h + GAP;
        }
        scroll.end(g, arrived ? 1f : 0f);
        return pointed;
    }

    private int adviceWidth(int i) {
        return cardWidth() - 30 - (buttons.get(i) == null ? 10 : BUTTON + 18);
    }

    private int cardHeight(int i) {
        int lines = Type.font().split(Type.body(problems.get(i).fix().advice()), adviceWidth(i)).size();
        return 23 + lines * 10;
    }

    private void card(GuiGraphics g, int i, int left, int y, int w, int h, float p, int mouseX, int mouseY) {
        Report.Problem problem = problems.get(i);
        CrownButton button = buttons.get(i);
        int rgb = Course.colour(problem.fix().level()), slide = Motion.reduced() ? 0 : Math.round((1f - p) * 16f);
        int x = left + slide;
        Kit.panel(g, x, y, w, h, Ink.NIGHT, p, 3, Kit.DIAGONAL, false);
        // The station's own tile, so the card and the stop on the course are plainly the same thing.
        Kit.panel(g, x - 5, y + (h - 24) / 2, 24, 24, rgb, p, 3, Kit.DIAGONAL, false);
        Course.icon(g, problem.station(), problem.fix().level(), x - 1, y + (h - 24) / 2f + 4, 16, p);
        Type.on(g, Type.fit(problem.fix().title(), Type.TITLE, adviceWidth(i)), x + 26, y + 6, Ink.a(p, Ink.WHITE), Ink.NIGHT, Type.LEFT);
        Type.paragraph(g, Type.body(problem.fix().advice()), x + 26, y + 18, adviceWidth(i),
                Ink.a(p, Ink.quietOn(Ink.NIGHT)), Ink.shadowOn(Ink.NIGHT), 1);
        if (button == null) return;
        int by = y + (h - 20) / 2;
        button.setPosition(x + w - BUTTON - 7, by);
        button.setArrival(p);
        button.visible = p > 0.05f;
        // Half scrolled out of the list it may be seen but not pressed.
        button.active = scroll.over(x, by + 4) && scroll.over(x, by + 16);
        button.render(g, mouseX, mouseY, 0f);
    }

    // ---- input ----

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        return scroll.wheel(mouseX, mouseY, dy) || super.mouseScrolled(mouseX, mouseY, dx, dy);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return scroll.press(event.x(), event.y()) || super.mouseClicked(event, doubleClick);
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

    /** Tabbing to a card's button brings the card into view. */
    @Override
    public boolean keyPressed(KeyEvent event) {
        boolean used = super.keyPressed(event);
        int y = 0;
        for (int i = 0; i < problems.size(); i++) {
            int h = rowHeight(i / columns()) + GAP;
            if (buttons.get(i) != null && buttons.get(i).isFocused()) scroll.show(y, h + 4);
            if (i % columns() == columns() - 1) y += h;
        }
        return used;
    }
}
