package com.github.NGoedix.videoplayer.replay.ui;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Actor;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Mark;
import com.github.NGoedix.videoplayer.replay.play.Camera;
import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The whole game as one picture to scrub on: every team is a layer as thick as it has players left, so eliminations
 * step the hill down and the winner's colour is what remains. Marks stand above it, camera spots hang below.
 */
final class Timeline {

    static final int MARKS = 10, BAND = 13, HEIGHT = MARKS + BAND + 4;
    private static final int LINES = 5;

    private enum Drag { NONE, SEEK, SPOT }

    /** Marks too close together to tell apart share one picture. */
    private record Cluster(int x, List<Mark> marks) {}

    private final ReplayPlayer player;
    private final Story story;
    private final Motion.Glide from = new Motion.Glide(220f, 0f), to;
    private double wantFrom, wantTo;

    private int x, y, w;
    private List<Cluster> clusters = List.of();
    private double clusteredFrom = -1, clusteredTo;
    private int clusteredX, clusteredW;

    private Drag drag = Drag.NONE;
    private Camera.Keyframe held;
    private double heldTick;
    private int tickSound;

    Timeline(ReplayPlayer player, Story story) {
        this.player = player;
        this.story = story;
        wantTo = story.header.ticks;
        to = new Motion.Glide(220f, (float) wantTo);
    }

    boolean dragging() {
        return drag != Drag.NONE;
    }

    private double xOf(double tick) {
        return x + (tick - from.get()) / Math.max(1, to.get() - from.get()) * w;
    }

    private double tickAt(double mx) {
        return from.get() + (mx - x) / w * (to.get() - from.get());
    }

    private boolean over(double mx, double my) {
        return mx >= x - 4 && mx < x + w + 4 && my >= y && my < y + HEIGHT;
    }

    // ---- drawing ----

    void draw(GuiGraphics g, int x, int y, int w, float alpha) {
        this.x = x;
        this.y = y;
        this.w = w;
        follow();
        from.to((float) wantFrom);
        to.to((float) wantTo);
        gather();
        band(g, y + MARKS, alpha);
        marks(g, alpha);
        spots(g, alpha);
        head(g, alpha);
    }

    /** Zoomed in, the view keeps the playhead inside while playing. */
    private void follow() {
        double t = player.tick(), span = wantTo - wantFrom;
        if (!player.playing() || dragging() || span >= story.header.ticks) return;
        if (t > wantTo - span * 0.1 || t < wantFrom) look(t - span * 0.15, span);
    }

    private void band(GuiGraphics g, int top, float alpha) {
        Kit.cut(g, x - 2, top - 1, w + 4, BAND + 2, 2, Kit.DIAGONAL, Ink.a(alpha, 0x0A1536), Ink.a(alpha, 0x0A1536));
        Draw.clip(g, x, top, w, BAND);
        int all = Math.max(1, story.players);
        for (Story.Stretch s : story.stretches) {
            int x0 = (int) Math.round(xOf(s.from())), x1 = (int) Math.round(xOf(s.to()));
            if (x1 <= x0 || x1 < x || x0 > x + w) continue;
            int under = 0;
            for (int side : story.byStaying) {
                int n = s.in()[side];
                if (n == 0) continue;
                int y1 = top + BAND - Math.round(under * BAND / (float) all), y0 = top + BAND - Math.round((under + n) * BAND / (float) all);
                g.fill(x0, y0, x1, y1, Ink.a(alpha, story.sides.get(side).rgb()));
                if (y1 - y0 > 2) g.fill(x0, y1 - 1, x1, y1, Ink.a(alpha * 0.35f, 0x0A1536));
                under += n;
            }
        }
        // What is still to come lies in the shade.
        int head = (int) Math.round(xOf(player.tick()));
        if (head < x + w) g.fill(Math.max(x, head), top, x + w, top + BAND, Ink.a(alpha * 0.45f, 0x0A1536));
        for (Mark m : story.marks) {
            if (!m.kind().equals(Mark.ROUND)) continue;
            int rx = (int) Math.round(xOf(m.tick()));
            if (m.tick() > 0) g.fill(rx - 1, top, rx + 1, top + BAND, Ink.a(alpha, 0x0A1536));
        }
        Draw.unclip(g);
    }

    private void gather() {
        if (from.get() == clusteredFrom && to.get() == clusteredTo && x == clusteredX && w == clusteredW) return;
        clusteredFrom = from.get();
        clusteredTo = to.get();
        clusteredX = x;
        clusteredW = w;
        clusters = new ArrayList<>();
        for (Mark m : story.marks) {
            if (m.kind().equals(Mark.START) || m.kind().equals(Mark.END)) continue;
            int mx = (int) Math.round(xOf(m.tick()));
            if (mx < x - 2 || mx > x + w + 2) continue;
            Cluster last = clusters.isEmpty() ? null : clusters.get(clusters.size() - 1);
            if (last != null && mx - last.x < 9) last.marks.add(m);
            else clusters.add(new Cluster(mx, new ArrayList<>(List.of(m))));
        }
    }

    private void marks(GuiGraphics g, float alpha) {
        for (int i = 0; i < clusters.size(); i++) {
            Cluster c = clusters.get(i);
            Mark shown = shown(c);
            Actor about = story.header.actor(shown.actor());
            int rgb = about == null ? Ink.CREAM : about.rgb() & 0xFFFFFF;
            g.fill(c.x, y + 8, c.x + 1, y + MARKS, Ink.a(alpha, rgb));
            float a = alpha * (shown.tick() <= player.tick() + 1 ? 1f : 0.8f);
            Icon.draw(g, icon(shown), c.x - 4, y - 1, a);
            if (shown.kind().equals(Mark.ROUND)) {
                Component name = Type.title(shown.text());
                int room = (i + 1 < clusters.size() ? clusters.get(i + 1).x - 6 : x + w) - c.x - 7;
                if (Type.width(name) <= room) Type.on(g, name, c.x + 7, y, Ink.a(a, Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.LEFT);
            }
        }
    }

    private static Mark shown(Cluster c) {
        Mark best = c.marks.get(0);
        for (Mark m : c.marks) if (weight(m) > weight(best)) best = m;
        return best;
    }

    private static int weight(Mark m) {
        return switch (m.kind()) {
            case Mark.ROUND -> 3;
            case Mark.MOMENT -> 2;
            case Mark.KILL -> 1;
            default -> 0;
        };
    }

    private static String icon(Mark m) {
        return switch (m.kind()) {
            case Mark.KILL -> "kills";
            case Mark.OUT -> "skull";
            case Mark.ROUND -> "flag";
            case Mark.MOMENT -> "star";
            default -> "diamond_green";
        };
    }

    private void spots(GuiGraphics g, float alpha) {
        int at = y + MARKS + BAND - 3;
        List<Camera.Keyframe> path = player.camera().path();
        for (int i = 0; i < path.size(); i++) {
            double kx = xOf(path.get(i).tick());
            if (i > 0) {
                float before = (float) Math.max(x, xOf(path.get(i - 1).tick())), now = (float) Math.min(x + w, kx);
                Draw.rect(g, before, at + 3, now - before, 1, Ink.a(alpha, Ink.GOLD));
            }
            if (kx >= x - 2 && kx <= x + w + 2) diamond(g, kx, at, alpha);
        }
        if (held != null) diamond(g, xOf(heldTick), at, alpha);
    }

    private static void diamond(GuiGraphics g, double cx, int top, float alpha) {
        Kit.diamond(g, (int) Math.round(cx) - 3, top, 7, alpha);
    }

    private void head(GuiGraphics g, float alpha) {
        double hx = xOf(player.tick());
        if (hx < x - 1 || hx > x + w + 1) return;
        g.pose().pushMatrix();
        g.pose().translate((float) Math.max(x, Math.min(x + w, hx)), y + MARKS);
        g.fill(-2, -3, 2, BAND + 3, Ink.a(alpha, Ink.GOLD_OUTLINE));
        g.fill(-1, -2, 1, BAND + 2, Ink.a(alpha, Ink.WHITE));
        Kit.diamond(g, -4, -7, 9, alpha);
        g.pose().popMatrix();
    }

    /** What is under the mouse: the story of a mark, or the time and who was left. */
    void tip(GuiGraphics g, int mx, int my, int screenWidth, int bottom) {
        if (drag == Drag.SEEK) return;
        if (drag == Drag.SPOT) {
            Pieces.tag(g, Words.time(heldTick / 20), (int) Math.round(xOf(heldTick)), bottom, screenWidth, 1f);
            return;
        }
        if (!over(mx, my)) return;
        Cluster c = my < y + MARKS ? cluster(mx) : null;
        if (c != null) {
            card(g, c, screenWidth, bottom);
            return;
        }
        double t = Math.max(0, Math.min(story.header.ticks - 1, tickAt(mx)));
        String round = story.round(t);
        int left = story.total(t);
        Pieces.tag(g, (round.isEmpty() ? "" : round + ", ") + Words.time(t / 20) + ", " + (left == 0 ? "nobody" : left) + " still in",
                mx, bottom, screenWidth, 1f);
    }

    private Cluster cluster(double mx) {
        for (Cluster c : clusters) if (Math.abs(c.x + 0.5 - mx) <= 5) return c;
        return null;
    }

    private void card(GuiGraphics g, Cluster c, int screenWidth, int bottom) {
        int lines = Math.min(LINES, c.marks.size()), more = c.marks.size() - lines;
        int text = 0;
        for (int i = 0; i < lines; i++) text = Math.max(text, Type.width(Type.body(Words.mark(story.header, c.marks.get(i)))));
        int width = text + 64, height = 8 + lines * 12 + (more > 0 ? 11 : 0);
        int left = Math.max(3, Math.min(screenWidth - width - 3, c.x - width / 2)), top = bottom - height;
        g.nextStratum();
        Kit.panel(g, left, top, width, height, Ink.NIGHT, 1f, 3, Kit.DIAGONAL, false);
        for (int i = 0; i < lines; i++) {
            Mark m = c.marks.get(i);
            int ly = top + 6 + i * 12;
            Type.on(g, Type.title(Words.time(m.tick() / 20.0)), left + 28, ly, Ink.solid(Ink.GOLD), Ink.NIGHT, Type.RIGHT);
            Actor about = story.header.actor(m.actor()), other = story.header.actor(m.other());
            if (about != null) Heads.draw(g, about.id(), about.name(), left + 33, ly, 8, 1f);
            else Icon.draw(g, icon(m), left + 32, ly - 1, 1f);
            Type.on(g, Type.body(Words.mark(story.header, m)), left + 45, ly, Ink.solid(Ink.CREAM), Ink.NIGHT, Type.LEFT);
            if (other != null && other != about) {
                Heads.draw(g, other.id(), other.name(), left + 48 + Type.width(Type.body(Words.mark(story.header, m))), ly, 8, 1f);
            }
        }
        if (more > 0) Type.on(g, Type.body("and " + more + " more"), left + 45, top + 6 + lines * 12, Ink.solid(Ink.quietOn(Ink.NIGHT)), Ink.NIGHT, Type.LEFT);
    }

    // ---- the mouse ----

    boolean press(double mx, double my) {
        if (!over(mx, my)) return false;
        Cluster c = my < y + MARKS ? cluster(mx) : null;
        if (c != null) {
            Sfx.ui("ui_click");
            player.seek(story.jump(shown(c)));
            return true;
        }
        int spot = my >= y + MARKS + BAND - 5 ? spotAt(mx) : -1;
        if (spot >= 0) {
            held = player.camera().path().get(spot);
            heldTick = held.tick();
            player.camera().removeKeyframe(spot);
            drag = Drag.SPOT;
            return true;
        }
        drag = Drag.SEEK;
        seek(mx);
        return true;
    }

    private int spotAt(double mx) {
        List<Camera.Keyframe> path = player.camera().path();
        for (int i = 0; i < path.size(); i++) if (Math.abs(xOf(path.get(i).tick()) - mx) <= 4.5) return i;
        return -1;
    }

    private void seek(double mx) {
        double t = tickAt(mx);
        player.seek(t);
        int second = (int) (t / 20);
        if (second != tickSound) Sfx.ui("replay_scrub");
        tickSound = second;
    }

    void drag(double mx) {
        if (drag == Drag.SEEK) seek(mx);
        else if (drag == Drag.SPOT) heldTick = Math.max(0, Math.min(story.header.ticks - 1, tickAt(mx)));
    }

    /** Also lets go of a camera spot when the screen closes under it. */
    void release() {
        if (held != null) {
            player.camera().addKeyframe(new Camera.Keyframe(heldTick, held.x(), held.y(), held.z(), held.yaw(), held.pitch(), held.fov()));
        }
        held = null;
        drag = Drag.NONE;
    }

    /** Zooms around the mouse, from the whole game down to ten seconds. */
    boolean wheel(double mx, double my, double notches) {
        if (!over(mx, my) || notches == 0) return false;
        double at = tickAt(mx), part = (mx - x) / w;
        double span = Math.max(Math.min(200, story.header.ticks), Math.min(story.header.ticks, (wantTo - wantFrom) * Math.pow(0.8, notches)));
        look(at - part * span, span);
        return true;
    }

    private void look(double start, double span) {
        wantFrom = Math.max(0, Math.min(story.header.ticks - span, start));
        wantTo = wantFrom + span;
    }
}
