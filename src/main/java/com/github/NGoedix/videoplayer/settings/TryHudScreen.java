package com.github.NGoedix.videoplayer.settings;

import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownButton;
import com.github.NGoedix.videoplayer.kit.widget.Scroll;
import com.github.NGoedix.videoplayer.replay.ui.Pieces;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * A wall of game posters, and beside it the parts of the HUD that belong to no game. Picking one leaves the menu and
 * plays it in the world.
 */
final class TryHudScreen extends CrownScreen {

    private static final int TOP = 42, FOOT = 26, GAP = 6, COLUMNS = 4;
    private static final int MIN_POSTER = 34, MAX_POSTER = 112, MIN_STRIP = 18, MAX_STRIP = 64;
    /** Below this the strips no longer fit beside the posters and go under them. */
    private static final int SIDE_BY_SIDE = 340;
    private static final float LOGO = 124f / 76f;

    private static final class Entry {
        final Scenes.Offer offer;
        final Games.Game game;
        final Motion.Glide lift = new Motion.Glide(200f, 0f);
        int x, y, w, h;

        Entry(Scenes.Offer offer) {
            this.offer = offer;
            this.game = offer.scene().id().startsWith("hud.") ? Games.of(offer.scene().id().substring(4)) : null;
        }

        boolean has(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    private final List<Entry> entries = new ArrayList<>();
    private final Scroll scroll = new Scroll();
    private int listX, listW, contentH;
    private int selected = -1;
    /** Waiting for a yes, because a real event is on. */
    private Scenes.Offer asking;
    private long askedAt;

    TryHudScreen(Screen parent) {
        super("Try the HUD", parent, Backdrop.VEIL);
        for (Scenes.Offer offer : Scenes.offers()) entries.add(new Entry(offer));
    }

    // ---- layout ----

    @Override
    protected void build() {
        listW = Math.min(width - 36, 900);
        listX = (width - listW) / 2;
        layout();
        if (asking == null) return;
        int y = height / 2 + 14, w = 122;
        addRenderableWidget(CrownButton.gold(width / 2 - w - 4, y, w, "Show it anyway", null, () -> start(asking)));
        addRenderableWidget(CrownButton.enamel(width / 2 + 4, y, w, "Not now", null, this::cancel));
    }

    private void layout() {
        List<Entry> games = entries.stream().filter(e -> e.game != null).toList();
        List<Entry> parts = entries.stream().filter(e -> e.game == null).toList();
        boolean beside = listW >= SIDE_BY_SIDE;
        int sideW = beside ? Math.max(134, Math.min(250, listW * 32 / 100)) : listW;
        int wallW = beside ? listW - sideW - 14 : listW;
        int rows = (games.size() + COLUMNS - 1) / COLUMNS, room = height - TOP - FOOT - 8;
        int w = (wallW - GAP * (COLUMNS - 1)) / COLUMNS;
        int h = Math.max(MIN_POSTER, Math.min(Math.min(MAX_POSTER, w), (room - GAP * (rows - 1)) / Math.max(1, rows)));
        for (int i = 0; i < games.size(); i++) put(games.get(i), i % COLUMNS * (w + GAP), 4 + i / COLUMNS * (h + GAP), w, h);
        int wallH = rows * (h + GAP) - GAP, n = Math.max(1, parts.size());
        int stripH = beside ? Math.max(MIN_STRIP, Math.min(MAX_STRIP, (wallH + GAP) / n - GAP)) : 24;
        int top = beside ? 4 : wallH + 16;
        for (int i = 0; i < parts.size(); i++) {
            // Shares out the pixels a plain division would leave over, so both halves end on the same line.
            int y = beside && stripH < MAX_STRIP && stripH > MIN_STRIP ? i * (wallH + GAP) / n : i * (stripH + GAP);
            int next = beside && stripH < MAX_STRIP && stripH > MIN_STRIP ? (i + 1) * (wallH + GAP) / n : y + stripH + GAP;
            put(parts.get(i), beside ? wallW + 14 : 0, top + y, sideW, next - y - GAP);
        }
        contentH = 0;
        for (Entry e : entries) contentH = Math.max(contentH, e.y + e.h + 4);
    }

    private static void put(Entry e, int x, int y, int w, int h) {
        e.x = x;
        e.y = y;
        e.w = w;
        e.h = h;
    }

    // ---- choosing ----

    private void pick(Entry e) {
        Sfx.ui("ui_click");
        if (minecraft.level == null) return;
        if (HudTrial.realEvent()) {
            asking = e.offer;
            askedAt = Motion.now();
            rebuildWidgets();
        } else {
            start(e.offer);
        }
    }

    private void start(Scenes.Offer offer) {
        asking = null;
        HudTrial.start(offer, this);
    }

    private void cancel() {
        asking = null;
        rebuildWidgets();
    }

    // ---- drawing ----

    @Override
    protected void paint(GuiGraphics g, int mouseX, int mouseY, long now) {
        titlePlate(g, 16);
        int h = height - TOP - FOOT;
        float offset = scroll.begin(g, listX - 4, TOP, listW + 12, h, contentH);
        int over = asking == null && scroll.over(mouseX, mouseY) ? at(mouseX, mouseY) : -1;
        float dim = asking == null ? 1f : 0.35f;
        g.pose().pushMatrix();
        g.pose().translate(listX, TOP);
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            if (e.y + e.h < offset - 4 || e.y > offset + h) continue;
            float lift = e.lift.to(i == over || i == selected ? 1f : 0f);
            float a = arrive(1 + (e.game != null ? i / COLUMNS + i % COLUMNS : 3 + i % 8));
            g.pose().pushMatrix();
            g.pose().translate(e.x, e.y + (Motion.reduced() ? 0f : (1f - a) * 8f));
            if (e.game != null) poster(g, e, i == selected, lift, a * dim);
            else strip(g, e, i == selected, lift, a * dim);
            g.pose().popMatrix();
        }
        g.pose().popMatrix();
        scroll.end(g, arrive(2));
        footnote(g, minecraft.level == null ? "Join a world first, then pick something to see." : "Pretend teams and scores. Esc brings you back here.");
        if (asking != null) question(g, now);
    }

    /** The game's lettering on its own checker. */
    private static void poster(GuiGraphics g, Entry e, boolean picked, float lift, float a) {
        if (!Motion.reduced()) g.pose().translate(0f, -2f * lift);
        int shade = Ink.a(a * 0.30f, 0x050914);
        int edge = Ink.a(a, picked ? Ink.GOLD : Ink.mix(Ink.dark(e.game.rgb(), 0.68f), Ink.WHITE, lift));
        Kit.cut(g, 1, 2, e.w, e.h, 4, Kit.DIAGONAL, shade, shade);
        Kit.cut(g, 0, 0, e.w, e.h, 4, Kit.DIAGONAL, edge, edge);
        int rim = picked ? 2 : 1;
        Pieces.checker(g, e.game, rim, rim, e.w - 2 * rim, e.h - 2 * rim, 3, Kit.DIAGONAL, 0f, a);
        // The paint around the lettering reaches a little past its own box.
        float w = Math.min(e.w * 0.87f, (e.h - 2f) * LOGO), h = w / LOGO;
        e.game.drawLogo(g, Math.round((e.w - w) / 2f), Math.round((e.h - h) / 2f), w, h, a);
    }

    private static void strip(GuiGraphics g, Entry e, boolean picked, float lift, float a) {
        if (!Motion.reduced()) g.pose().translate(3f * lift, 0f);
        int rgb = Ink.mix(Ink.ROYAL, Ink.BRIGHT, 0.6f * lift);
        Kit.strip(g, 0, 0, e.w, e.h, rgb, a, Math.min(10, e.h / 3));
        if (picked) Draw.rect(g, 0, 0, 2, e.h, Ink.a(a, Ink.GOLD));
        boolean roomy = e.h >= 26;
        int cell = e.h >= 40 ? 24 : 16, tx = cell + 14;
        Icon.sized(g, e.offer.icon(), 7, (e.h - cell) / 2f, cell, a);
        Component about = Type.body(e.offer.about());
        boolean both = roomy && Type.width(about) <= e.w - tx - 14;
        int y = both ? (e.h - 20) / 2 : (e.h - 8) / 2;
        Type.on(g, Type.title(e.offer.name()), tx, y, Ink.a(a, Ink.CREAM), rgb, Type.LEFT);
        if (both) Type.on(g, about, tx, y + 12, Ink.a(a, Ink.quietOn(rgb)), rgb, Type.LEFT);
    }

    private int at(double mouseX, double mouseY) {
        double x = mouseX - listX, y = scroll.inside(mouseY) - TOP;
        for (int i = 0; i < entries.size(); i++) if (entries.get(i).has(x, y)) return i;
        return -1;
    }

    /** Drawn with the page, so its two buttons come out on top of it. */
    private void question(GuiGraphics g, long now) {
        float p = Motion.out(Motion.progress(now, askedAt, 0, 360));
        int w = 268, x = (width - w) / 2, y = height / 2 - 36;
        g.pose().pushMatrix();
        g.pose().translate(0f, Motion.reduced() ? 0f : (1f - p) * 10f);
        Kit.panel(g, x, y, w, 80, Ink.ROYAL, p, 5, Kit.DIAGONAL, true);
        Icon.large(g, "warning", x + 12, y + 12, p);
        Type.on(g, Type.title("A real event is on"), x + 34, y + 12, Ink.a(p, Ink.CREAM), Ink.ROYAL, Type.LEFT);
        Type.on(g, Type.body("Pretend scores would cover yours."), x + 34, y + 25, Ink.a(p, Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.LEFT);
        g.pose().popMatrix();
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (asking != null) return false;
        if (scroll.press(event.x(), event.y())) return true;
        int i = event.button() == 0 && scroll.over(event.x(), event.y()) ? at(event.x(), event.y()) : -1;
        if (i >= 0) pick(entries.get(i));
        return i >= 0;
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
        return asking == null && scroll.wheel(mouseX, mouseY, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (asking != null) {
            if (!event.isEscape()) return super.keyPressed(event);
            cancel();
            return true;
        }
        if (event.isDown()) step(0, 1);
        else if (event.isUp()) step(0, -1);
        else if (event.isRight()) step(1, 0);
        else if (event.isLeft()) step(-1, 0);
        else if (event.isSelection() && selected >= 0) pick(entries.get(selected));
        else return super.keyPressed(event);
        if (selected >= 0) scroll.show(entries.get(selected).y, entries.get(selected).h);
        return true;
    }

    /** To the nearest one that way: posters and strips have different heights, so counting rows would not do. */
    private void step(int dx, int dy) {
        if (entries.isEmpty()) return;
        if (selected < 0) {
            selected = 0;
            return;
        }
        Entry from = entries.get(selected);
        double best = Double.MAX_VALUE;
        for (int i = 0; i < entries.size(); i++) {
            Entry to = entries.get(i);
            double x = to.x + to.w / 2.0 - from.x - from.w / 2.0, y = to.y + to.h / 2.0 - from.y - from.h / 2.0;
            double ahead = x * dx + y * dy, aside = Math.abs(x * dy) + Math.abs(y * dx);
            boolean level = dx != 0 ? to.y < from.y + from.h && to.y + to.h > from.y : to.x < from.x + from.w && to.x + to.w > from.x;
            if (ahead <= 1 || !level || ahead + aside * 2 >= best) continue;
            best = ahead + aside * 2;
            selected = i;
        }
    }
}
