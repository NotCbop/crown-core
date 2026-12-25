package com.github.NGoedix.videoplayer.pause;

import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownButton;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;

/** Asks once before a player walks out on a running game. */
final class LeaveScreen extends CrownScreen {

    static final int RED = 0xC23B3B;
    private static final int W = 244, H = 104;

    private CrownButton stay;
    private CrownButton leave;

    LeaveScreen(Screen parent) {
        super("Leave the event?", parent, Backdrop.VEIL);
    }

    /** What the game's own Disconnect button does, including its reminder about an unsent player report. */
    static void disconnect(Minecraft mc, Screen from) {
        mc.getReportingContext().draftReportHandled(mc, from,
                () -> mc.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE), true);
    }

    @Override
    protected void build() {
        int x = (width - W) / 2, y = (height - H) / 2;
        stay = addRenderableWidget(CrownButton.gold(x + 14, y + H - 32, 116, "Stay", "check", this::onClose));
        leave = addRenderableWidget(CrownButton.enamel(x + 138, y + H - 32, 92, 20, RED, "Leave", "exit", () -> disconnect(minecraft, this)));
    }

    @Override
    protected void paint(GuiGraphics g, int mouseX, int mouseY, long now) {
        float p = arrive(0);
        stay.setArrival(arrive(2));
        leave.setArrival(arrive(3));
        CrownState.Team mine = CrownState.myTeam();
        int rgb = mine == null ? Ink.ROYAL : Ink.dark(mine.rgb(), 0.42f);
        g.pose().pushMatrix();
        g.pose().translate((width - W) / 2f, (height - H) / 2f + (Motion.reduced() ? 0f : (1f - p) * 10f));
        Kit.panel(g, 0, 0, W, H, rgb, p, 5, Kit.DIAGONAL, true);
        Kit.titlePlate(g, getTitle().getString(), 14, -6, p, -1f);
        if (mine != null) Teams.emblem(g, mine, 14, 20, 32, false, p);
        int tx = mine == null ? 16 : 56;
        Games.Game game = CrownState.event().gameInfo();
        String on = game == null ? "A game is still on." : game.name() + " is still on.";
        Type.on(g, Type.title(on), tx, 24, Ink.a(p, Ink.CREAM), rgb, Type.LEFT);
        Type.paragraph(g, Type.body(mine == null ? "You can come back at any time." : "Your team plays on without you."),
                tx, 38, W - tx - 10, Ink.a(p, Ink.quietOn(rgb)), Ink.shadowOn(rgb), 1);
        g.pose().popMatrix();
    }
}
