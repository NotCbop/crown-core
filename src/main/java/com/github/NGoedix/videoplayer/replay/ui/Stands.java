package com.github.NGoedix.videoplayer.replay.ui;

import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Actor;
import com.github.NGoedix.videoplayer.replay.play.Camera;
import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/**
 * Everybody in the game, sitting on the edge of the controls in blocks by team. Whoever is out at this moment turns
 * grey and sinks behind the team's rail, and comes back up when the replay is wound back.
 */
final class Stands {

    private static final int RAIL = 4;

    private final ReplayPlayer player;
    private final Story story;
    private final Spots spots;
    private final Motion.Glide[] sunk;

    private int size, step, gap, rowHeight;
    private final List<List<Story.Side>> rows = new ArrayList<>();

    Stands(ReplayPlayer player, Story story, Spots spots) {
        this.player = player;
        this.story = story;
        this.spots = spots;
        sunk = new Motion.Glide[story.header.actors.size()];
        for (int i = 0; i < sunk.length; i++) sunk[i] = new Motion.Glide(320f, 0f);
    }

    /** Chooses head size and rows for the room there is; returns the height. */
    int layout(int width, int screenHeight) {
        rows.clear();
        if (story.sides.isEmpty()) return 0;
        int heads = story.players, gaps = story.sides.size() - 1;
        if (screenHeight >= 300 && heads * 18 + gaps * 5 <= width) sizes(16, 18, 5);
        else if (heads * 10 + gaps * 5 <= width) sizes(8, 10, 5);
        else sizes(8, 9, 3);
        List<Story.Side> row = new ArrayList<>();
        int used = 0;
        for (Story.Side s : story.sides) {
            int w = s.players().size() * step + gap;
            if (!row.isEmpty() && used + w - gap > width) {
                rows.add(row);
                row = new ArrayList<>();
                used = 0;
            }
            row.add(s);
            used += w;
        }
        rows.add(row);
        return rows.size() * rowHeight;
    }

    private void sizes(int size, int step, int gap) {
        this.size = size;
        this.step = step;
        this.gap = gap;
        rowHeight = size + 2 + RAIL;
    }

    void draw(GuiGraphics g, int x, int y, int width, float alpha) {
        for (int r = 0; r < rows.size(); r++) {
            List<Story.Side> row = rows.get(r);
            int w = -gap;
            for (Story.Side s : row) w += s.players().size() * step + gap;
            int left = x + (width - w) / 2;
            for (Story.Side s : row) {
                block(g, s, left, y + r * rowHeight, alpha);
                left += s.players().size() * step + gap;
            }
        }
    }

    private void block(GuiGraphics g, Story.Side side, int x, int y, float alpha) {
        int w = side.players().size() * step, rail = y + size + 2;
        for (int i = 0; i < side.players().size(); i++) seat(g, side, side.players().get(i), x + i * step + (step - size) / 2, y + 1, alpha);
        g.fill(x - 1, rail - 1, x + w + 1, rail + RAIL + 2, Ink.a(alpha, Ink.dark(side.rgb(), 0.7f)));
        g.fill(x, rail, x + w, rail + RAIL + 2, Ink.a(alpha, side.rgb()));
        g.fill(x, rail, x + w, rail + 1, Ink.a(alpha, Ink.light(side.rgb(), 0.4f)));
    }

    private void seat(GuiGraphics g, Story.Side side, Actor a, int x, int y, float alpha) {
        String id = "head" + a.index();
        Camera camera = player.camera();
        boolean in = story.in(a.index(), player.tick()), chosen = camera.actor() == a.index();
        float down = sunk[a.index()].to(in ? 0f : 1f), up = Math.max(spots.hover(id), chosen ? 1f : 0f);
        g.pose().pushMatrix();
        g.pose().translate(x, y + down * size * 0.38f - up * 2f);
        int edge = chosen ? Ink.GOLD : Ink.dark(side.rgb(), 0.66f);
        Kit.cut(g, -1, -1, size + 2, size + 3, 1, Kit.TOP, Ink.a(alpha, edge), Ink.a(alpha, edge));
        Heads.draw(g, a.id(), a.name(), 0, 0, size, Ink.a(alpha, Ink.mix(Ink.WHITE, 0x56607C, down)));
        if (chosen && camera.mode() == Camera.Mode.POV) Icon.draw(g, "eye", size / 2f - 4.5f, -11, alpha);
        else if (chosen) Kit.diamond(g, size / 2 - 3, -9, 7, alpha);
        g.pose().popMatrix();
        spots.add(id, x - (step - size) / 2, y - 2, step, size + 4, null, () -> camera.follow(a.index()), () -> camera.pov(a.index()));
    }

    /** The name plate over the head the mouse is on. */
    void tip(GuiGraphics g, int top, int screenWidth, int mouseX) {
        for (Story.Side side : story.sides) {
            for (Actor a : side.players()) {
                if (!spots.over("head" + a.index())) continue;
                boolean in = story.in(a.index(), player.tick());
                int left = story.leftAt(a.index(), player.tick());
                String line = in ? "Click to follow, twice for their view" : left >= 0 ? "Out since " + Words.time(left / 20.0) : "Out";
                int w = Math.max(Type.width(Type.title(StreamerMode.shown(a.name()))) + 20, Type.width(Type.body(line)) + 14);
                int x = Math.max(3, Math.min(screenWidth - w - 3, mouseX - w / 2)), y = top - 31;
                g.nextStratum();
                Kit.panel(g, x, y, w, 27, Ink.NIGHT, 1f, 3, Kit.DIAGONAL, false);
                Kit.strip(g, x + 1, y + 2, w - 8, 12, side.rgb(), 1f, 6);
                Type.on(g, Type.title(StreamerMode.shown(a.name())), x + 6, y + 4, Ink.solid(Ink.textOn(side.rgb())), side.rgb(), Type.LEFT);
                Type.on(g, Type.body(line), x + 6, y + 16, Ink.solid(Ink.quietOn(Ink.NIGHT)), Ink.NIGHT, Type.LEFT);
                return;
            }
        }
    }
}
