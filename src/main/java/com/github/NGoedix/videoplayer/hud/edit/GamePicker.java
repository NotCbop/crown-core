package com.github.NGoedix.videoplayer.hud.edit;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownWidget;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.function.Consumer;

/**
 * Whose HUD is being arranged: a small enamel tab in the game's colour hanging from the top edge. The arrows step, a
 * click on the name opens a tray with every game's icon.
 */
final class GamePicker extends CrownWidget {

    static final int H = 20;
    private static final int W = 156;
    private static final int CELL_W = 28, CELL_H = 20, GAP = 3, PAD = 6;

    private final Consumer<Games.Game> chosen;
    private final int columns;
    private final Motion.Glide tray = new Motion.Glide(320f, 0f);
    private final Motion.Glide away = new Motion.Glide(260f, 0f);
    private Games.Game game;
    private Games.Game pointed;
    private boolean open;
    private int was;
    private long changedAt = -10_000;

    GamePicker(int screenW, Games.Game game, Consumer<Games.Game> chosen) {
        super((screenW - W) / 2, 0, W, H, "Game");
        this.game = game;
        this.was = game.rgb();
        this.chosen = chosen;
        this.columns = screenW < 270 ? 4 : 8;
    }

    boolean isOpen() {
        return open;
    }

    void close() {
        open = false;
    }

    /** Leaves the screen while something is dragged to the top. */
    void avoid(boolean hide) {
        if (hide) open = false;
        setY(-Math.round(away.to(hide ? 1f : 0f) * (H + 4)));
    }

    // ---- tray geometry ----

    private int trayW() {
        return columns * (CELL_W + GAP) - GAP + 2 * PAD;
    }

    private int trayH() {
        int rows = (Games.ALL.size() + columns - 1) / columns;
        return rows * (CELL_H + GAP) - GAP + 2 * PAD;
    }

    private int trayX() {
        return getX() + (W - trayW()) / 2;
    }

    private int trayY() {
        return getY() + H + 3;
    }

    private int cellX(int i) {
        return trayX() + PAD + (i % columns) * (CELL_W + GAP);
    }

    private int cellY(int i) {
        return trayY() + PAD + (i / columns) * (CELL_H + GAP);
    }

    private Games.Game at(double mx, double my) {
        for (int i = 0; open && i < Games.ALL.size(); i++) {
            if (mx >= cellX(i) && mx < cellX(i) + CELL_W && my >= cellY(i) && my < cellY(i) + CELL_H) return Games.ALL.get(i);
        }
        return null;
    }

    @Override
    public boolean isMouseOver(double mx, double my) {
        boolean tab = mx >= getX() && mx < getX() + W && my >= getY() && my < getY() + H;
        boolean below = open && mx >= trayX() && mx < trayX() + trayW() && my >= getY() + H && my < trayY() + trayH();
        return visible && (tab || below);
    }

    // ---- drawing ----

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = Motion.now();
        pointed = at(mouseX, mouseY);
        g.nextStratum();
        drawTray(g, tray.to(open ? 1f : 0f), now);
        Games.Game shown = pointed != null ? pointed : game;
        float p = Motion.out(Motion.progress(now, changedAt, 0, 360));
        int surface = Ink.light(Ink.mix(Ink.dark(was, 0.45f), Ink.dark(game.rgb(), 0.45f), p), 0.08f * hover());
        Kit.panel(g, getX(), getY() - 3, W, H + 3, surface, 1f, 4, Kit.BOTTOM, true);
        Icon.draw(g, "arrow_left", getX() + 6, getY() + 4.5f, 1f);
        Icon.draw(g, "arrow_right", getX() + W - 15, getY() + 4.5f, 1f);
        var name = Type.fit(shown.name(), Type.TITLE, W - 58);
        int left = getX() + (W - Type.width(name) - 20) / 2;
        shown.drawIcon(g, left, getY() + 1, 16, 1f);
        Type.on(g, name, left + 20, getY() + 5, Ink.solid(Ink.CREAM), surface, Type.LEFT);
        handleCursor(g);
    }

    private void drawTray(GuiGraphics g, float p, long now) {
        if (p < 0.02f) return;
        int x = trayX(), y = trayY(), w = trayW(), h = trayH();
        g.pose().pushMatrix();
        g.pose().translate(0f, Motion.reduced() ? 0f : (p - 1f) * 10f);
        Kit.panel(g, x, y, w, h, Ink.NIGHT, p, 4, Kit.DIAGONAL, true);
        for (int i = 0; i < Games.ALL.size(); i++) {
            Games.Game it = Games.ALL.get(i);
            int cx = cellX(i), cy = cellY(i);
            boolean mine = it == game, hot = it == pointed;
            if (mine) Draw.rect(g, cx - 1, cy - 1, CELL_W + 2, CELL_H + 2, Ink.a(p, Ink.GOLD));
            it.drawChecker(g, cx, cy, CELL_W, CELL_H, 0, p);
            if (hot) Draw.rect(g, cx, cy, CELL_W, CELL_H, Ink.a(0.22f * p, Ink.WHITE));
            it.drawIcon(g, cx + 6, cy + (hot ? 1 : 2), 16, p);
        }
        g.pose().popMatrix();
    }

    // ---- choosing ----

    private void choose(Games.Game next) {
        if (next == game) return;
        was = game.rgb();
        game = next;
        changedAt = Motion.now();
        chosen.accept(next);
    }

    private void step(int by) {
        choose(Games.ALL.get(Math.floorMod(Games.ALL.indexOf(game) + by, Games.ALL.size())));
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        Games.Game cell = at(event.x(), event.y());
        if (cell != null) {
            choose(cell);
            open = false;
        } else if (event.y() < getY() + H) {
            double in = event.x() - getX();
            if (in < 20) step(-1);
            else if (in >= W - 20) step(1);
            else open = !open;
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (!isMouseOver(mx, my) || scrollY == 0) return false;
        step(scrollY > 0 ? -1 : 1);
        return true;
    }
}
