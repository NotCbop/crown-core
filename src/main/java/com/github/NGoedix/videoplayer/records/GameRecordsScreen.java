package com.github.NGoedix.videoplayer.records;

import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownButton;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;

import java.util.ArrayList;
import java.util.List;

/** One game's board up close: its plates on the shelf, and below it the history of the plate you picked. */
final class GameRecordsScreen extends CrownScreen {

    private static final int CLEAR_RGB = 0xA8323C;

    private final Shelf shelf;
    private final Games.Game game;
    private final List<PlaqueButton> plaques = new ArrayList<>();
    private Track chosen;
    private History history;
    private long chosenAt;
    private boolean asking;

    private int left, room, floor, panelTop, panelH, factsW, firstPlaque, pageSize;

    GameRecordsScreen(Screen parent, Shelf shelf, Games.Game game) {
        super(game.name(), parent, Backdrop.PAGE);
        this.shelf = shelf;
        this.game = game;
        List<Track> tracks = shelf.tracks(game.id());
        if (!tracks.isEmpty()) chosen = tracks.getFirst();
    }

    @Override
    protected void build() {
        room = Math.min(900, width - 40);
        left = (width - room) / 2;
        floor = showsLogo() ? 112 : 78;
        int under = Plank.HEIGHT + 12, buttons = 34;
        panelH = Math.min(380, height - floor - under - buttons);
        // On a tall screen the whole group moves down a little instead of hanging under the title.
        floor += Math.max(0, height - floor - under - panelH - buttons) * 2 / 5;
        panelTop = floor + under;
        factsW = Math.min(room >= 760 ? 250 : 200, room * 9 / 20);
        placePlaques();
        placeButtons();
        choose(chosen, false);
    }

    private boolean showsLogo() {
        return height >= 330 && width >= 420;
    }

    private void placePlaques() {
        plaques.clear();
        List<Track> tracks = shelf.tracks(game.id());
        int x = left + 8, end = left + room - 8 - (showsLogo() ? 132 : 0);
        boolean paged = totalWidth(tracks) > end - x;
        if (paged) x += 24;
        if (paged) end -= 24;
        pageSize = 0;
        for (int i = firstPlaque; i < tracks.size(); i++) {
            Plaque p = new Plaque(tracks.get(i), i == 0, 136);
            if (x + p.width > end && pageSize > 0) break;
            PlaqueButton b = addRenderableWidget(new PlaqueButton(p, x, floor, Plaque.enamel(game), t -> choose(t, true)));
            plaques.add(b);
            x += p.width + 5;
            pageSize++;
        }
        if (firstPlaque > 0) {
            addRenderableWidget(CrownButton.enamel(left + 4, floor - 22, 20, "", "arrow_left", () -> turn(firstPlaque - Math.max(1, pageSize))).spoken("Previous"));
        }
        if (firstPlaque + pageSize < tracks.size()) {
            addRenderableWidget(CrownButton.enamel(end + 4, floor - 22, 20, "", "arrow_right", () -> turn(firstPlaque + pageSize)).spoken("Next"));
        }
    }

    private int totalWidth(List<Track> tracks) {
        int total = 0;
        for (int i = 0; i < tracks.size(); i++) total += new Plaque(tracks.get(i), i == 0, 136).width + 5;
        return total;
    }

    private void turn(int first) {
        firstPlaque = Math.max(0, first);
        rebuildWidgets();
    }

    private void placeButtons() {
        int y = panelTop + panelH + 9;
        if (!asking) {
            addRenderableWidget(CrownButton.enamel(left + room - 116, y, 116, "Clear this game", "trash", () -> ask(true)));
            return;
        }
        addRenderableWidget(CrownButton.enamel(left + room - 88, y, 88, 20, CLEAR_RGB, "Clear it", "trash", this::forget));
        addRenderableWidget(CrownButton.gold(left + room - 88 - 8 - 88, y, 88, "Keep them", null, () -> ask(false)));
    }

    private void ask(boolean now) {
        asking = now;
        rebuildWidgets();
    }

    private void forget() {
        shelf.forget(game.id());
        PersonalBests.save(shelf);
        onClose();
    }

    private void choose(Track t, boolean animate) {
        if (animate && t == chosen) return;
        chosen = t;
        for (PlaqueButton b : plaques) b.setChosen(b.plaque.track == t);
        if (t == null) return;
        history = new History(t, game.rgb());
        history.place(left + factsW, panelTop + 9, room - factsW - 9, panelH - 18);
        if (animate) chosenAt = Motion.now();
    }

    // ---- painting ----

    @Override
    protected void paint(GuiGraphics g, int mouseX, int mouseY, long now) {
        titlePlate(g, left);
        float a = arrive(1);
        for (PlaqueButton b : plaques) b.setArrival(a);
        if (showsLogo()) game.drawLogo(g, left + room - 136, floor - 84, 132, 84, a);
        Plank.draw(g, game, "", left, floor, room, 0f, a);
        if (chosen == null) return;
        float in = arrive(2);
        g.pose().pushMatrix();
        g.pose().translate(0f, Motion.reduced() ? 0f : (1f - in) * 12f);
        Kit.panel(g, left, panelTop, room, panelH, Ink.NIGHT, in, 4, Kit.DIAGONAL, false);
        pointer(g, in);
        facts(g, now, in);
        if (PersonalBests.covered(chosen)) {
            Type.on(g, Type.body("Covered until the event is over"), left + factsW + 8, panelTop + 16,
                    Ink.a(in, Ink.quietOn(Ink.NIGHT)), Ink.NIGHT, Type.LEFT);
        } else {
            history.draw(g, Motion.inOut(Motion.progress(now, Math.max(chosenAt, openedAt() + 200), 0, 650)), in);
        }
        g.pose().popMatrix();
        if (asking) {
            Component ask = Type.fit("This clears your " + game.name() + " records for good.", FontDescription.DEFAULT, room - 196);
            Type.on(g, ask, left + 2, panelTop + panelH + 15, Ink.a(1f, Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.LEFT);
        }
    }

    /** A gold tab on the panel's edge under the chosen plate. */
    private void pointer(GuiGraphics g, float alpha) {
        for (PlaqueButton b : plaques) {
            if (b.plaque.track == chosen) Kit.diamond(g, b.getX() + b.getWidth() / 2 - 5, panelTop - 5, 11, alpha);
        }
    }

    private void facts(GuiGraphics g, long now, float alpha) {
        float in = Motion.out(Motion.progress(now, chosenAt, 0, 380)), a = alpha * in;
        int x = left + 13 + Math.round(Motion.slide(Motion.progress(now, chosenAt, 0, 380), 6f)), y = panelTop + 11, w = factsW - 22;
        Mark m = chosen.best();
        int quiet = Ink.a(a, Ink.quietOn(Ink.NIGHT));
        Type.on(g, Type.fit(chosen.label(), Type.TITLE, w), x, y, Ink.a(a, Ink.CREAM), Ink.NIGHT, Type.LEFT);
        String number = PersonalBests.covered(chosen) ? "Hidden" : chosen.kind.words(m.value());
        int scale = panelH >= 260 ? 8 : panelH >= 130 ? 4 : panelH >= 100 ? 3 : 2;
        while (scale > 2 && Type.width(Type.title(number)) * scale > w) scale--;
        Type.gold(g, number, x + 1, y + 14, scale, a, Type.LEFT);
        int line = y + 14 + scale * 8 + 11, end = panelTop + panelH - 10;
        String gain = chosen.before() == null || PersonalBests.covered(chosen) ? ""
                : sentence(chosen.kind.gain(m.value(), chosen.before().value()));
        for (String s : new String[]{gain, Wording.setWhere(m), m.event()}) {
            if (s.isEmpty() || line + 8 > end) continue;
            Type.on(g, Type.fit(s, FontDescription.DEFAULT, w), x, line, quiet, Ink.NIGHT, Type.LEFT);
            line += 12;
        }
        if (!PersonalBests.covered(chosen)) nextBest(g, x, line + 8, w, end, a);
    }

    /** The results right behind the best one, as many as there is room for. */
    private void nextBest(GuiGraphics g, int x, int y, int w, int end, float alpha) {
        int rows = Math.min(12, (end - y - 13) / 14);
        List<Mark> behind = chosen.behind();
        if (rows < 2 || behind.isEmpty()) return;
        int quiet = Ink.a(alpha, Ink.quietOn(Ink.NIGHT)), rule = Ink.a(alpha * 0.5f, Ink.light(Ink.NIGHT, 0.3f));
        Type.on(g, Type.title("Your next best"), x, y, Ink.a(alpha, Ink.CREAM), Ink.NIGHT, Type.LEFT);
        for (int i = 0; i < Math.min(rows, behind.size()); i++) {
            Mark m = behind.get(i);
            int top = y + 13 + i * 14;
            Component value = Type.title(chosen.kind.words(m.value()));
            Component when = Type.body(Wording.when(m.at()) + (m.map().isEmpty() ? "" : ", " + m.map()));
            if (Type.width(value) + Type.width(when) + 10 > w) when = Type.body(Wording.when(m.at()));
            g.fill(x, top, x + w, top + 1, rule);
            Type.on(g, value, x, top + 4, Ink.a(alpha, Ink.CREAM), Ink.NIGHT, Type.LEFT);
            Type.on(g, when, x + w, top + 4, quiet, Ink.NIGHT, Type.RIGHT);
        }
    }

    private static String sentence(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    @Override
    protected void paintOver(GuiGraphics g, int mouseX, int mouseY, long now) {
        if (chosen == null || PersonalBests.covered(chosen)) return;
        int i = history.at(mouseX, mouseY);
        if (i >= 0) history.tip(g, i, 1f);
    }
}
