package com.github.NGoedix.videoplayer.records;

import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.Scroll;
import com.github.NGoedix.videoplayer.state.Games;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A trophy shelf: one board per game with the game standing on it, your main number next to it in gold and the others in
 * the game's colour.
 * Boards with something on them come first. Click one, or walk there with the arrow keys, for its history.
 */
final class RecordsScreen extends CrownScreen {

    private static final int ROW = 62, GAP = 16, ICON = 32;

    /** One board and what stands on it. */
    private static final class Board {
        final Games.Game game;
        final List<Plaque> plaques = new ArrayList<>();
        final Motion.Glide lift = new Motion.Glide(220f, 0f);
        int more, left;

        Board(Games.Game game) {
            this.game = game;
        }
    }

    private final Shelf shelf;
    private final Set<Track> fresh = new HashSet<>();
    private final Scroll scroll = new Scroll();
    private final List<Board> boards = new ArrayList<>();
    private int columns, boardW, left, listTop, listH;
    private int selected = -1;
    private Component summary = Component.empty();
    private boolean brief;

    RecordsScreen(Screen parent, Shelf shelf) {
        super("My records", parent, Backdrop.PAGE);
        this.shelf = shelf;
        for (String game : shelf.played()) for (Track t : shelf.tracks(game)) if (shelf.isNew(t)) fresh.add(t);
    }

    @Override
    protected void build() {
        int room = Math.min(860, width - 28 - 18);
        columns = room >= 500 ? 2 : 1;
        boardW = (room - GAP * (columns - 1)) / columns;
        left = (width - 14 - room) / 2 + 2;
        listTop = 38;
        listH = height - listTop - 8;
        boards.clear();
        for (Games.Game game : Games.ALL) boards.add(fill(new Board(game)));
        boards.sort(Comparator.comparing(b -> b.plaques.isEmpty()));
        brief = boards.stream().anyMatch(b -> b.more > 0 && b.left < 42);
        summary = Type.fit(summaryText(), net.minecraft.network.chat.FontDescription.DEFAULT, width - 200);
    }

    private Board fill(Board board) {
        int room = boardW - ICON - 14;
        for (Track t : shelf.tracks(board.game.id())) {
            Plaque p = new Plaque(t, board.plaques.isEmpty(), board.plaques.isEmpty() ? 136 : 100);
            room -= p.width + 4;
            if (room < 0) {
                board.more++;
            } else {
                board.plaques.add(p);
                board.left = room;
            }
        }
        return board;
    }

    private String summaryText() {
        if (!fresh.isEmpty()) return Wording.records(fresh.size()) + (width >= 480 ? " since your last visit, marked with a star" : " since last time");
        Map.Entry<String, Track> latest = shelf.latest();
        if (latest == null) return "Finish a game and your first numbers go up here.";
        Track t = latest.getValue();
        if (PersonalBests.covered(t)) return "Your newest is in " + Games.name(latest.getKey()) + ".";
        return "Your newest is " + Wording.inList(t) + " in " + Games.name(latest.getKey()) + ", " + Wording.when(t.best().at()) + ".";
    }

    @Override
    protected void paint(GuiGraphics g, int mouseX, int mouseY, long now) {
        titlePlate(g, 20);
        float a = arrive(1);
        Type.on(g, summary, width - 18, 14, Ink.a(a, Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.RIGHT);
        int rows = (boards.size() + columns - 1) / columns;
        int hovered = at(mouseX, mouseY);
        float offset = scroll.begin(g, left - 4, listTop, columns * boardW + GAP * (columns - 1) + 8, listH, rows * ROW - 3);
        for (int i = 0; i < boards.size(); i++) {
            int row = i / columns, y = listTop + row * ROW;
            if (y + ROW < listTop + offset || y > listTop + offset + listH) continue;
            float in = arrive(1 + row);
            Board b = boards.get(i);
            float lift = b.lift.to(i == hovered || i == selected ? 1f : 0f);
            g.pose().pushMatrix();
            g.pose().translate(0f, Motion.reduced() ? 0f : (1f - in) * 14f);
            draw(g, b, left + (i % columns) * (boardW + GAP), y + ROW - Plank.HEIGHT - 6, lift, i, in);
            g.pose().popMatrix();
        }
        scroll.end(g, a);
        if (hovered >= 0 && !boards.get(hovered).plaques.isEmpty()) g.requestCursor(CursorTypes.POINTING_HAND);
    }

    private void draw(GuiGraphics g, Board b, int x, int floor, float lift, int index, float alpha) {
        boolean empty = b.plaques.isEmpty();
        if (lift > 0.01f && !empty) light(g, b.game, x, floor, lift * alpha);
        Plank.draw(g, b.game, b.game.name(), x, floor, boardW, empty ? 0.62f : 0f, alpha);
        float up = Motion.reduced() ? 0f : Math.round(lift * 2f);
        b.game.drawIcon(g, x + 4, floor - ICON + 1 - (empty ? 0 : up), ICON, empty ? 0.38f * alpha : alpha);
        if (empty) {
            Type.on(g, Type.body("Not played yet"), x + ICON + 14, floor - 13, Ink.a(alpha * (0.6f + 0.4f * lift), Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.LEFT);
            return;
        }
        int px = x + ICON + 12;
        for (Plaque p : b.plaques) {
            float glint = fresh.contains(p.track) ? Motion.progress(Motion.now(), openedAt(), 500 + index * 60L, 900) : -1f;
            p.draw(g, px, floor, Plaque.enamel(b.game), p == b.plaques.getFirst(), fresh.contains(p.track), alpha, glint > 0f && glint < 1f ? glint : -1f);
            px += p.width + 4;
        }
        if (b.more > 0 && px + 14 < x + boardW) {
            Component more = Type.body(brief ? "+" + b.more : b.more + " more");
            Type.on(g, more, px + 3, floor - 13, Ink.a(alpha, Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.LEFT);
        }
    }

    /** The lamp over the board you point at. */
    private void light(GuiGraphics g, Games.Game game, int x, int floor, float alpha) {
        int tint = Ink.mix(game.rgb(), Ink.WHITE, 0.45f);
        int top = Ink.a(0f, tint), bottom = Ink.a(alpha * 0.30f, tint);
        Draw.quad(g, x + 26, floor - 42, top, x, floor, bottom, x + boardW, floor, bottom, x + boardW - 26, floor - 42, top);
    }

    // ---- choosing ----

    private int at(double mouseX, double mouseY) {
        if (!scroll.over(mouseX, mouseY)) return -1;
        int column = (int) Math.floor((mouseX - left) / (boardW + GAP));
        if (column < 0 || column >= columns || mouseX - left - column * (boardW + GAP) > boardW) return -1;
        int row = (int) Math.floor((scroll.inside(mouseY) - listTop) / ROW), i = row * columns + column;
        return i >= 0 && i < boards.size() ? i : -1;
    }

    private void open(int index) {
        if (index < 0 || index >= boards.size() || boards.get(index).plaques.isEmpty()) return;
        go(new GameRecordsScreen(this, shelf, boards.get(index).game));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick) || scroll.press(event.x(), event.y())) return true;
        int i = event.button() == 0 ? at(event.x(), event.y()) : -1;
        if (i < 0 || boards.get(i).plaques.isEmpty()) return false;
        Sfx.ui("ui_click");
        selected = -1;
        open(i);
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
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        return scroll.wheel(mouseX, mouseY, dy) || super.mouseScrolled(mouseX, mouseY, dx, dy);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int step = switch (event.key()) {
            case GLFW.GLFW_KEY_RIGHT -> 1;
            case GLFW.GLFW_KEY_LEFT -> -1;
            case GLFW.GLFW_KEY_DOWN -> columns;
            case GLFW.GLFW_KEY_UP -> -columns;
            default -> 0;
        };
        if (step != 0) {
            selected = selected < 0 ? 0 : Math.max(0, Math.min(boards.size() - 1, selected + step));
            scroll.show(selected / columns * ROW, ROW);
            minecraft.getNarrator().saySystemNow(spoken(boards.get(selected)));
            return true;
        }
        if (selected >= 0 && event.isSelection()) {
            open(selected);
            return true;
        }
        return super.keyPressed(event);
    }

    private static String spoken(Board b) {
        return b.game.name() + ", " + (b.plaques.isEmpty() ? "not played yet" : Wording.phrase(b.plaques.getFirst().track));
    }

    @Override
    public void removed() {
        shelf.seenAt = System.currentTimeMillis();
        PersonalBests.save(shelf);
    }
}
