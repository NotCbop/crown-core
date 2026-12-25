package com.github.NGoedix.videoplayer.replay.ui;

import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownButton;
import com.github.NGoedix.videoplayer.replay.format.ReplayStore;
import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/** A replay plays in a world of its own, which means leaving this one. Nobody should do that by accident mid-event. */
final class LeaveToWatch extends CrownScreen {

    private final ReplayStore.Entry entry;
    private final Ticket ticket;
    private final boolean here;
    private boolean opening;
    private int top;

    LeaveToWatch(Screen parent, ReplayStore.Entry entry) {
        super("Watch a replay", parent, Backdrop.PAGE);
        this.entry = entry;
        ticket = new Ticket(entry);
        ticket.plain = true;
        here = ReplayPlayer.canPlayHere(entry.header());
    }

    @Override
    protected void build() {
        top = Math.max(46, height / 2 - 70);
        int y = top + Ticket.HEIGHT + 52, w = here ? 376 : 252, x = (width - w) / 2;
        addRenderableWidget(CrownButton.gold(x, y, 148, "Leave and watch", "exit", () -> Replays.leaveAndOpen(entry)));
        if (here) addRenderableWidget(CrownButton.enamel(x + 154, y, 118, "Watch it here", "play", this::watchHere));
        addRenderableWidget(CrownButton.enamel(x + w - 98, y, 98, "Not now", null, this::onClose));
    }

    private void watchHere() {
        if (opening) return;
        opening = true;
        Replays.openHere(entry).whenComplete((done, error) -> opening = false);
    }

    @Override
    protected void paint(GuiGraphics g, int mouseX, int mouseY, long now) {
        titlePlate(g, 20);
        int w = Math.min(440, width - 40);
        ticket.draw(g, (width - w) / 2, top, w, false, "", arrive(1));
        String text = here ? "You are standing in this arena, so it can also play right here. Otherwise you leave the server and can join again afterwards."
                : "The replay plays in its own world, so you leave the server for it. You can join again afterwards.";
        Type.paragraph(g, Type.body(text), (width - w) / 2f + 4, top + Ticket.HEIGHT + 14, w - 8, Ink.a(arrive(2), Ink.CREAM), Ink.shadowOn(Ink.ROYAL), 2);
        Kit.diamond(g, (width - w) / 2 - 8, top + Ticket.HEIGHT / 2 - 4, 9, arrive(2));
    }
}
