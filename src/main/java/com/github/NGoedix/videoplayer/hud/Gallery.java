package com.github.NGoedix.videoplayer.hud;

import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownButton;
import com.github.NGoedix.videoplayer.kit.widget.CrownChoice;
import com.github.NGoedix.videoplayer.kit.widget.CrownField;
import com.github.NGoedix.videoplayer.kit.widget.CrownSlider;
import com.github.NGoedix.videoplayer.kit.widget.CrownTabs;
import com.github.NGoedix.videoplayer.kit.widget.CrownToggle;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/** Every surface and control of the kit on one page, for checking the look ({@code /crowncore demo kit}). */
public final class Gallery extends CrownScreen {

    private Gallery() {
        super("Crown kit", null, Backdrop.PAGE);
    }

    public static void register() {
        Scenes.add("kit", "Kit gallery", () -> Minecraft.getInstance().setScreen(new Gallery()));
    }

    @Override
    protected void build() {
        addRenderableWidget(CrownButton.gold(20, 44, 110, "Watch replay", "play", () -> {}));
        addRenderableWidget(CrownButton.enamel(136, 44, 100, "Settings", "gear", () -> {}));
        addRenderableWidget(CrownButton.enamel(242, 44, 90, 20, 0xC23B3B, "Leave", "exit", () -> {}));
        addRenderableWidget(new CrownToggle(20, 74, "Reduced motion", true, v -> {}));
        addRenderableWidget(new CrownToggle(62, 74, "Off", false, v -> {}));
        addRenderableWidget(new CrownSlider(106, 74, 150, "Size", 50, 200, 5, 120, Ink.BRIGHT, v -> (int) v + "%", v -> {}));
        addRenderableWidget(new CrownChoice(266, 73, 130, "Order", 0, v -> {}, "Teammates first", "Everyone still in"));
        addRenderableWidget(new CrownField(20, 96, 150, "search", "Find a player", "", v -> {}));
        addRenderableWidget(new CrownTabs(180, 96, List.of(new CrownTabs.Tab("Teams", "teams"), new CrownTabs.Tab("Players", "person"),
                new CrownTabs.Tab("Records", "star")), 0, v -> {}));
    }

    @Override
    protected void paint(GuiGraphics g, int mouseX, int mouseY, long now) {
        titlePlate(g, 20);
        int y = 126, i = 0;
        for (Teams.Look t : Teams.all()) {
            int x = 20 + (i % 2) * 150, ry = y + (i / 2) * 15;
            Kit.strip(g, x, ry, 144, 13, t.rgb(), 1f, 8);
            Teams.emblem(g, t.id(), "", x + 2, ry + 2, 9, i % 3 == 2, 1f);
            Type.on(g, Type.title(t.name()), x + 15, ry + 3, Ink.solid(Ink.textOn(t.rgb())), t.rgb(), Type.LEFT);
            Type.on(g, Type.title(Type.number(9400 - i * 613L)), x + 134, ry + 3, Ink.solid(Ink.WHITE), t.rgb(), Type.RIGHT);
            i++;
        }
        Kit.panel(g, 326, 126, 150, 74, Ink.ROYAL, 1f);
        Kit.titlePlate(g, "Sky Battle", 334, 121, 1f, -1f);
        Type.gold(g, "1,842", 336, 146, 2, 1f, Type.LEFT);
        Type.on(g, Type.body("Border shrinks in 0:42"), 336, 172, Ink.solid(Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.LEFT);
        Kit.gauge(g, 336, 184, 130, 7, 0.62f, Ink.GOLD, Ink.ROYAL, 1f);
        Kit.pips(g, 440, 148, 3, 2, 1f, Ink.ROYAL);
        Kit.panel(g, 326, 208, 150, 40, Ink.NIGHT, 1f);
        String[] icons = {"skull", "kills", "assists", "coin", "star", "medal_gold", "crown", "clock", "flag", "ice", "eye", "gear", "warning", "play"};
        for (int k = 0; k < icons.length; k++) Icon.draw(g, icons[k], 332 + (k % 14) * 10, 213, 1f);
        for (int k = 0; k < 8; k++) Icon.large(g, icons[k], 332 + k * 17, 226, 1f);
        int k = 0;
        for (Games.Game game : Games.ALL) {
            game.drawChecker(g, 20 + (k % 8) * 38, 206 + (k / 8) * 22, 34, 18, 0, 1f);
            game.drawIcon(g, 29 + (k % 8) * 38, 207 + (k / 8) * 22, 16, 1f);
            k++;
        }
        Games.of("skb").drawLogo(g, 330, 252, 124, 76, 1f);
        Kit.frame(g, width - 120, 20, 104, 90, 1f, arrive(2));
        footnote(g, "Every surface and control of the kit on one page.");
    }
}
