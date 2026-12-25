package com.github.NGoedix.videoplayer.settings;

import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownButton;
import com.github.NGoedix.videoplayer.kit.widget.CrownSlider;
import com.github.NGoedix.videoplayer.kit.widget.CrownToggle;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/**
 * Picks a field of view for each game. The page is the view itself: the world fills the screen as it would look in the
 * chosen game, and everything to set it with sits in a dock along the bottom.
 */
final class FovScreen extends CrownScreen {

    private static final int DOCK = 118;
    /** Slices the wedge's round end is made of. */
    private static final int FAN = 8;
    private int picked = firstGame();
    private CrownSlider slider;
    private CrownButton same;
    private CrownToggle use;
    private GameTiles tiles;
    private int dockX, dockY, dockW, sideX, sideW;
    private final Motion.Glide angle = new Motion.Glide(320f);

    FovScreen(Screen parent) {
        super("Field of view", parent, Backdrop.CLEAR);
    }

    /** The game being played comes up first: that is the one you want to change. */
    private static int firstGame() {
        Games.Game now = CrownState.event().gameInfo();
        return now == null ? 0 : Games.ALL.indexOf(now);
    }

    private Games.Game game() {
        return Games.ALL.get(picked);
    }

    private int own() {
        return minecraft.options.fov().get();
    }

    /** What is on show: the one picked for the game, else the player's own. */
    private int value() {
        int v = GameFov.of(game().id());
        return v == 0 ? own() : v;
    }

    @Override
    protected void build() {
        dockW = Math.min(width - 20, 720);
        dockX = (width - dockW) / 2;
        dockY = height - DOCK - 8;
        sideW = Math.max(128, Math.min(210, dockW * 34 / 100));
        sideX = dockX + dockW - sideW - 10;
        int tilesW = sideX - dockX - 22;
        tiles = addRenderableWidget(new GameTiles(dockX + 10, dockY + 18, tilesW, 90, picked, i -> {
            picked = i;
            slider.set(value());
            show();
        }));
        slider = addRenderableWidget(new CrownSlider(sideX, dockY + 66, sideW, "Field of view", GameFov.MIN, GameFov.MAX, 1, value(), Ink.GOLD,
                v -> "", v -> choose((int) v)));
        same = addRenderableWidget(CrownButton.enamel(sideX, dockY + 86, sideW, 20, Ink.ROYAL, "Same as mine", null, () -> choose(0)));
        use = addRenderableWidget(new CrownToggle(width - 14 - 34, 10, "Use these", CrownConfig.gameFov.get(), CrownConfig.gameFov::set));
        show();
    }

    private void choose(int value) {
        GameFov.pick(game().id(), value);
        // Nobody picks one to have it ignored.
        if (value != 0) CrownConfig.gameFov.set(true);
        use.set(CrownConfig.gameFov.get());
        slider.set(value());
        show();
    }

    private void show() {
        int v = GameFov.of(game().id());
        same.active = v != 0;
        GameFov.preview(v);
    }

    @Override
    public void removed() {
        GameFov.preview(-1);
    }

    @Override
    protected void paint(GuiGraphics g, int mouseX, int mouseY, long now) {
        if (minecraft.level == null) page(g, width, height, 1f);
        titlePlate(g, 16);
        float in = arrive(1);
        use.setArrival(in);
        var words = Type.title("Use these in games");
        int ww = Type.width(words);
        Kit.stripLeft(g, width - 14 - 34 - ww - 26, 6, ww + 80, 22, Ink.NIGHT, in, 10);
        Type.on(g, words, width - 14 - 34 - 8, 13, Ink.a(in, Ink.CREAM), Ink.NIGHT, Type.RIGHT);

        Kit.panel(g, dockX, dockY, dockW, DOCK, Ink.DEEP, in, 5, Kit.DIAGONAL, true);
        Kit.titlePlate(g, game().name(), dockX + 12, dockY - 6, in, -1f);
        tiles.setArrival(arrive(2));
        slider.setArrival(arrive(3));
        same.setArrival(arrive(3));
        g.fill(sideX - 7, dockY + 12, sideX - 6, dockY + DOCK - 12, Ink.a(in * 0.7f, Ink.dark(Ink.DEEP, 0.45f)));
        wedge(g, arrive(3));
    }

    /** Your head from above with the part of the world it sees; the two edges open and close with the angle. */
    private void wedge(GuiGraphics g, float a) {
        float deg = angle.to(value());
        int cx = sideX + 46, cy = dockY + 52;
        float reach = 42f, half = (float) Math.toRadians(deg / 2f);
        float dx = (float) Math.sin(half) * reach, dy = (float) Math.cos(half) * reach;
        int near = Ink.a(a * 0.75f, Ink.GOLD), far = Ink.a(a * 0.12f, Ink.GOLD);
        for (int i = 0; i < FAN; i++) {
            double from = half * (2.0 * i / FAN - 1), mid = half * (2.0 * (i + 0.5) / FAN - 1), to = half * (2.0 * (i + 1) / FAN - 1);
            Draw.quad(g, cx, cy, near, cx + (float) Math.sin(from) * reach, cy - (float) Math.cos(from) * reach, far,
                    cx + (float) Math.sin(mid) * reach, cy - (float) Math.cos(mid) * reach, far,
                    cx + (float) Math.sin(to) * reach, cy - (float) Math.cos(to) * reach, far);
        }
        int line = Ink.a(a, Ink.WHITE);
        Draw.line(g, cx, cy, cx + dx, cy - dy, 1.4f, line);
        Draw.line(g, cx, cy, cx - dx, cy - dy, 1.4f, line);
        var user = minecraft.getUser();
        Heads.framed(g, user.getProfileId(), user.getName(), cx - 9, cy - 9, 16, Ink.ROYAL, false, a);
        boolean mine = GameFov.of(game().id()) == 0;
        int right = sideX + sideW - 4;
        Type.big(g, Type.title(Integer.toString(Math.round(deg))), right, dockY + 20, 3, Ink.a(a, mine ? Ink.CREAM : Ink.GOLD),
                mine ? Ink.dark(Ink.DEEP, 0.6f) : Ink.GOLD_OUTLINE, Type.RIGHT);
        Type.on(g, Type.body(mine ? "your own" : "yours is " + own()), right, dockY + 51, Ink.a(a, Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.RIGHT);
    }
}
