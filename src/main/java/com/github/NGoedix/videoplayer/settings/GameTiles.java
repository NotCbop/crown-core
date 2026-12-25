package com.github.NGoedix.videoplayer.settings;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.NameTag;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownWidget;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.List;
import java.util.function.IntConsumer;

/** The sixteen games in two rows, each on its own checker pattern with the field of view picked for it below. */
final class GameTiles extends CrownWidget {

    static final int COLUMNS = 8;
    private static final int GAP = 4, FOOT = 13;
    private final int tileW, tileH;
    private final IntConsumer changed;
    private final Motion.Glide[] lift = new Motion.Glide[Games.ALL.size()];
    private int index;

    GameTiles(int x, int y, int w, int h, int index, IntConsumer changed) {
        super(x, y, w, h, "Games");
        this.tileW = (w - GAP * (COLUMNS - 1)) / COLUMNS;
        this.tileH = (h - GAP) / 2;
        this.index = index;
        this.changed = changed;
        for (int i = 0; i < lift.length; i++) lift[i] = new Motion.Glide(220f, 0f);
    }

    private int at(double mouseX, double mouseY) {
        int c = (int) ((mouseX - getX()) / (tileW + GAP)), r = (int) ((mouseY - getY()) / (tileH + GAP));
        int i = r * COLUMNS + c;
        return c >= 0 && c < COLUMNS && r >= 0 && i < Games.ALL.size() ? i : -1;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int over = isHovered() ? at(mouseX, mouseY) : -1;
        List<Games.Game> games = Games.ALL;
        for (int i = 0; i < games.size(); i++) {
            float up = lift[i].to(i == index ? 1f : i == over ? 0.5f : 0f);
            g.pose().pushMatrix();
            g.pose().translate(getX() + i % COLUMNS * (tileW + GAP), getY() + i / COLUMNS * (tileH + GAP) - (Motion.reduced() ? 0f : up * 2f));
            tile(g, games.get(i), i == index);
            g.pose().popMatrix();
        }
        focusBrackets(g);
        handleCursor(g);
        if (over >= 0 && over != index) NameTag.above(g, games.get(over).name(), getX() + over % COLUMNS * (tileW + GAP) + tileW / 2,
                getY() + over / COLUMNS * (tileH + GAP) - 4, Minecraft.getInstance().getWindow().getGuiScaledWidth(), alphaIn);
    }

    private void tile(GuiGraphics g, Games.Game game, boolean picked) {
        int own = GameFov.of(game.id()), top = tileH - FOOT;
        float a = alphaIn;
        int edge = picked ? Ink.GOLD : Ink.dark(Ink.NIGHT, 0.4f);
        Draw.rect(g, -1, -1, tileW + 2, tileH + 2, Ink.a(a, picked ? Ink.GOLD_OUTLINE : edge));
        if (picked) {
            Draw.rect(g, -2, -2, tileW + 4, tileH + 4, Ink.a(a, Ink.GOLD_OUTLINE));
            Draw.rect(g, -1, -1, tileW + 2, tileH + 2, Ink.a(a, Ink.GOLD_LIGHT), Ink.a(a, Ink.GOLD_UNDER));
        }
        game.drawChecker(g, 0, 0, tileW, top, 0f, a);
        game.drawIcon(g, (tileW - 16) / 2f, (top - 16) / 2f, 16, a);
        int foot = own == 0 ? Ink.NIGHT : Ink.dark(game.rgb(), 0.55f);
        Draw.rect(g, 0, top, tileW, FOOT, Ink.a(a, foot));
        // Your own number, quietly, where nothing was picked: every tile says what that game will look like.
        int shown = own == 0 ? Minecraft.getInstance().options.fov().get() : own;
        Type.on(g, Type.title(Integer.toString(shown)), tileW / 2f, top + 2, Ink.a(a, own == 0 ? Ink.light(Ink.NIGHT, 0.42f) : Ink.CREAM), foot, Type.CENTER);
    }

    private void choose(int i) {
        if (i < 0 || i >= Games.ALL.size() || i == index) return;
        index = i;
        changed.accept(i);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        choose(at(event.x(), event.y()));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isLeft()) choose(index - 1);
        else if (event.isRight()) choose(index + 1);
        else if (event.isUp()) choose(index - COLUMNS);
        else if (event.isDown()) choose(index + COLUMNS);
        else return false;
        return true;
    }
}
