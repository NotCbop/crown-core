package com.github.NGoedix.videoplayer.pause;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.CrownState.Phase;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The evening as a road from top to bottom: the games behind you with your team's place, the one you are in as a big
 * stop with its logo, closed gates for the ones nobody has picked yet, and Dodgebolt at the end. When there is no room
 * for everything the gates merge first, then the oldest games fold away.
 */
final class Route {

    private enum Kind { FOLDED, DONE, HERE, GATE, FINALE }

    private record Stop(Kind kind, Games.Game game, String name) {}

    private static final int INDENT = 17;
    /** Extra room above the big stop for the plate on its edge. */
    private static final int PLATE = 5;
    private static final int GATE_RGB = 0x1B3E94;

    private final int x, y, w, h;
    private List<Stop> stops = List.of();
    private CrownState.Event event;
    private Phase phase;
    /** Width of the picture at the head of a row. */
    private final int tile;
    private int rowH, gap, hereH;

    Route(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.tile = w < 145 ? 18 : 24;
    }

    // ---- what is on the road ----

    private void plan(CrownState.Event e) {
        if (e == event && e.phase() == phase) return;
        event = e;
        phase = e.phase();
        boolean finale = phase == Phase.DODGEBOLT || "db".equals(e.game());
        List<String> done = new ArrayList<>(e.played());
        Games.Game here = e.gameInfo();
        // The server lists the game that is on (or was just voted for) as the last one played.
        if (!done.isEmpty() && here != null && here == Games.of(done.getLast())) done.removeLast();
        else if (here == null && phase == Phase.VOTING && !done.isEmpty() && done.size() >= e.num()) here = Games.of(done.removeLast());
        int total = Math.max(e.of(), done.size());
        boolean over = phase == Phase.FINISHED || finale || (total > 0 && done.size() >= total && here == null);
        int gatesFrom = done.size() + (over ? 1 : 2);

        rowH = Math.max(12, Math.min(18, h / 16));
        gap = h < 170 ? 2 : 3;
        int hereMin = Math.max(56, Math.min(h * 2 / 5, 90));
        int fold = 0;
        boolean merge = false;
        while (true) {
            stops = list(e, done, here, fold, merge, over, finale, gatesFrom, total);
            int need = hereMin + PLATE + (stops.size() - 1) * (rowH + gap);
            if (need <= h) break;
            if (!merge && total - gatesFrom >= 1 && !over) merge = true;
            else if (fold < done.size()) fold += fold == 0 ? 2 : 1;
            else break;
        }
        spread(hereMin);
    }

    private static List<Stop> list(CrownState.Event e, List<String> done, Games.Game here, int fold, boolean merge,
                                   boolean over, boolean finale, int gatesFrom, int total) {
        List<Stop> out = new ArrayList<>();
        int skip = Math.min(fold, done.size());
        if (skip > 0) out.add(new Stop(Kind.FOLDED, null, Type.count(skip, "game before", "games before")));
        for (String id : done.subList(skip, done.size())) {
            Games.Game game = Games.of(id);
            out.add(new Stop(Kind.DONE, game, game == null ? id : game.name()));
        }
        if (finale || over) {
            out.add(new Stop(Kind.HERE, Games.of("db"), "Dodgebolt"));
            return out;
        }
        out.add(new Stop(Kind.HERE, here, here == null ? "" : here.name()));
        if (merge && gatesFrom < total) {
            out.add(new Stop(Kind.GATE, null, "Games " + gatesFrom + " to " + total));
        } else {
            for (int n = gatesFrom; n <= total; n++) out.add(new Stop(Kind.GATE, null, "Game " + n));
        }
        out.add(new Stop(Kind.FINALE, Games.of("db"), "Dodgebolt"));
        return out;
    }

    /** Hands out the height that is left: to the big stop first, then to the rows, then to the gaps. */
    private void spread(int hereMin) {
        int rows = stops.size() - 1;
        int spare = Math.max(0, h - hereMin - PLATE - rows * (rowH + gap));
        int grow = Math.min(spare, 112 - Math.min(112, hereMin));
        hereH = hereMin + grow;
        spare -= grow;
        if (rows > 0) {
            int taller = Math.min(4, spare / rows);
            rowH += taller;
            spare -= taller * rows;
            int wider = Math.min(6, spare / rows);
            gap += wider;
            spare -= wider * rows;
        }
        hereH += spare;
    }

    // ---- painting ----

    void draw(GuiGraphics g, long openedAt, long now) {
        plan(CrownState.event());
        road(g, openedAt, now);
        int ry = y;
        for (int i = 0; i < stops.size(); i++) {
            Stop s = stops.get(i);
            if (s.kind == Kind.HERE && i > 0) ry += PLATE;
            float t = Motion.progress(now, openedAt, 60 + i * 40L, 520), p = Motion.out(t);
            g.pose().pushMatrix();
            g.pose().translate(-Motion.slide(t, 18f), 0f);
            if (s.kind == Kind.HERE) here(g, s, x + INDENT, ry, w - INDENT, hereH, p);
            else row(g, s, x + INDENT, ry, w - INDENT, p);
            g.pose().popMatrix();
            ry += (s.kind == Kind.HERE ? hereH : rowH) + gap;
        }
    }

    /** The line that joins the stops: solid behind you, broken ahead. */
    private void road(GuiGraphics g, long openedAt, long now) {
        float grown = Motion.out(Motion.progress(now, openedAt, 60, 900));
        int cx = x + 5, ry = y, last = -1;
        boolean ahead = false;
        Draw.begin();
        for (Stop s : stops) {
            if (s.kind == Kind.HERE && ry > y) ry += PLATE;
            int mid = ry + (s.kind == Kind.HERE ? hereH : rowH) / 2;
            if (last >= 0) {
                int white = Ink.a(grown * (ahead ? 0.45f : 0.9f), Ink.WHITE);
                if (!ahead) {
                    Draw.fill(g, cx - 1, last, cx + 1, mid, white);
                } else {
                    for (int dy = last + 3; dy < mid - 3; dy += 6) Draw.fill(g, cx - 1, dy, cx + 1, Math.min(dy + 3, mid - 3), white);
                }
            }
            last = mid;
            ahead |= s.kind == Kind.HERE;
            ry += (s.kind == Kind.HERE ? hereH : rowH) + gap;
        }
        ry = y;
        for (Stop s : stops) {
            if (s.kind == Kind.HERE && ry > y) ry += PLATE;
            int mid = ry + (s.kind == Kind.HERE ? hereH : rowH) / 2;
            switch (s.kind) {
                case HERE -> Kit.diamond(g, cx - 6, mid - 6, 13, grown);
                case DONE, FOLDED -> Kit.diamond(g, cx - 4, mid - 4, 9, grown);
                default -> {
                    Kit.rhombus(g, cx - 4, mid - 4, 9, Ink.a(grown, Ink.mix(GATE_RGB, Ink.WHITE, 0.55f)));
                    Kit.rhombus(g, cx - 3, mid - 3, 7, Ink.a(grown, Ink.INK));
                }
            }
            ry += (s.kind == Kind.HERE ? hereH : rowH) + gap;
        }
        Draw.end(g);
    }

    private void row(GuiGraphics g, Stop s, int rx, int ry, int rw, float p) {
        boolean closed = s.kind == Kind.GATE, folded = s.kind == Kind.FOLDED;
        int rgb = s.game == null ? GATE_RGB : Ink.dark(s.game.rgb(), 0.30f);
        Kit.strip(g, rx + (folded ? 0 : tile), ry, rw - (folded ? 0 : tile), rowH, rgb, closed || folded ? p * 0.8f : p, 6);
        if (closed) {
            gate(g, rx, ry, p);
        } else if (s.game != null) {
            s.game.drawChecker(g, rx, ry, tile, rowH, 0f, p);
            int cell = Math.max(16, rowH);
            s.game.drawIcon(g, rx + (tile - cell) / 2, ry + Math.floorDiv(rowH - cell, 2), cell, p);
        }
        int tx = rx + (folded ? 7 : tile + 5), ty = ry + (rowH - 8) / 2 + (rowH % 2 == 0 ? 0 : 1);
        int colour = closed || folded ? Ink.quietOn(rgb) : Ink.CREAM;
        Type.on(g, Type.fit(s.name, Type.TITLE, rw - (tx - rx) - (closed || folded ? 8 : rowH < 14 ? 26 : 30)), tx, ty, Ink.a(p, colour), rgb, Type.LEFT);
        int end = rx + rw - 25, icon = ry + Math.floorDiv(rowH - 16, 2);
        if (s.kind == Kind.FINALE) {
            Icon.large(g, "crown_points", end, icon, p);
        } else if (s.kind == Kind.DONE) {
            int place = CrownState.hideScores() ? 0 : Evening.place(s.game == null ? s.name : s.game.id());
            if (place > 0 && rowH < 14) Type.on(g, Type.title(Type.ordinal(place)), end + 8, ty, Ink.a(p, place <= 3 ? Ink.GOLD_LIGHT : Ink.CREAM), rgb, Type.CENTER);
            else if (place > 0) Icon.place(g, place, end, icon, p, rgb);
            else Icon.sized(g, "check", end, icon, 16f, p * 0.8f);
        }
    }

    /** A portcullis let down over a game nobody has picked yet. */
    private void gate(GuiGraphics g, int gx, int gy, float p) {
        Draw.begin();
        Draw.fill(g, gx, gy, gx + tile, gy + rowH, Ink.a(p, Ink.INK));
        int bar = Ink.a(p, 0x5E7FCB), shade = Ink.a(p, 0x2C4687);
        for (int bx = gx + 2; bx < gx + tile - 2; bx += 5) {
            Draw.fill(g, bx, gy, bx + 1, gy + rowH - 2, bar);
            Draw.fill(g, bx + 1, gy, bx + 2, gy + rowH - 3, shade);
        }
        Draw.fill(g, gx, gy + rowH / 3, gx + tile, gy + rowH / 3 + 2, shade);
        Draw.fill(g, gx, gy + rowH / 3, gx + tile, gy + rowH / 3 + 1, bar);
        Draw.end(g);
    }

    // ---- where you are ----

    private void here(GuiGraphics g, Stop s, int bx, int by, int bw, int bh, float p) {
        CrownState.Event e = CrownState.event();
        int rgb = s.game == null ? Ink.ROYAL : Ink.dark(s.game.rgb(), 0.45f);
        Kit.panel(g, bx, by, bw, bh, rgb, p, 4, Kit.DIAGONAL, true);
        if (s.game != null) s.game.drawChecker(g, bx + 2, by + bh - 7, bw - 4 - 4, 4, 0f, p * 0.9f);

        List<Fact> facts = facts(e, s);
        boolean wide = bh < 76 && bw >= 140;
        int textW = wide ? bw - 78 : bw - 10;
        int foot = by + bh - (s.game == null ? 6 : 10);
        // the picture is worth more than the last fact
        int room = foot - by - 12 - (wide ? 0 : 36);
        while (facts.size() > 1 && lines(facts, textW) * 12 > room) facts.removeLast();
        int lines = lines(facts, textW);
        if (wide) {
            picture(g, s, bx + 5, by + 9, 66, foot - by - 9, p);
            int ty = by + 12 + Math.max(0, (foot - by - 12 - lines * 12) / 2);
            facts(g, facts, bx + 73, ty, textW, rgb, p, false);
        } else {
            int top = by + 10, textY = foot - lines * 12;
            picture(g, s, bx + 6, top, bw - 12, textY - top - 2, p);
            facts(g, facts, bx + 5, textY + 1, textW, rgb, p, true);
        }
        Kit.titlePlate(g, heading(e, s), bx + 7, by - 5, p, -1f);
    }

    private static String heading(CrownState.Event e, Stop s) {
        if (s.game != null && s.game.id().equals("db")) return "The finale";
        return e.of() > 0 ? "Game " + Math.min(Math.max(1, e.num()), e.of()) + " of " + e.of() : "Now";
    }

    private void picture(GuiGraphics g, Stop s, int px, int py, int pw, int ph, float p) {
        if (ph < 14) return;
        if (s.game != null) {
            s.game.drawLogo(g, px, py, pw, ph, p);
            return;
        }
        int cell = Math.min(48, Math.min(pw, ph));
        Icon.sized(g, picture(phase), px + (pw - cell) / 2, py + (ph - cell) / 2, cell, p);
    }

    private static String picture(Phase phase) {
        return switch (phase) {
            case DOME, VOTING -> "dome";
            case INTRO -> "flag";
            default -> "home";
        };
    }

    /** One small fact with its picture; the clock's text is read while drawing. */
    private record Fact(String icon, Component text, boolean title) {
        int width() {
            return (icon == null ? 0 : 12) + Type.width(text);
        }
    }

    private static List<Fact> facts(CrownState.Event e, Stop s) {
        List<Fact> out = new ArrayList<>(5);
        CrownState.Timer timer = CrownState.timer();
        boolean clock = timer.shown() && e.phase() != Phase.FINISHED;
        if (clock) out.add(new Fact("clock", Type.title(Type.clock(timer.left())), true));
        if (s.game == null) {
            out.add(new Fact(null, Type.body(switch (e.phase()) {
                case INTRO -> "The event is starting";
                case DOME -> "Decision Dome";
                case VOTING -> "Voting for a game";
                case BREAK -> "Short break";
                default -> "Next game soon";
            }), false));
            return out;
        }
        if (e.rounds() > 1 && e.round() > 0 && e.phase().inGame()) out.add(new Fact("flag", Type.body("Round " + e.round() + " of " + e.rounds()), false));
        if (!e.map().isEmpty() && e.phase().inGame()) out.add(new Fact("map", Type.body(e.map()), false));
        if (e.mult() > 1 && !s.game.id().equals("db")) {
            String times = e.mult() == Math.rint(e.mult()) ? String.valueOf((int) e.mult()) : String.valueOf(e.mult());
            out.add(new Fact("coin", Type.body(times + "x coins"), false));
        }
        return out;
    }

    private static int lines(List<Fact> facts, int width) {
        int n = facts.isEmpty() ? 0 : 1, used = 0;
        for (Fact f : facts) {
            int fw = f.width();
            if (used > 0 && used + 7 + fw > width) {
                n++;
                used = 0;
            }
            used += (used > 0 ? 7 : 0) + fw;
        }
        return n;
    }

    /** Facts one after another, wrapped; each line centred when {@code centred}. */
    private static void facts(GuiGraphics g, List<Fact> facts, int fx, int fy, int width, int surface, float p, boolean centred) {
        int i = 0;
        while (i < facts.size()) {
            int used = facts.get(i).width(), end = i + 1;
            while (end < facts.size() && used + 7 + facts.get(end).width() <= width) used += 7 + facts.get(end++).width();
            int cx = centred ? fx + (width - used) / 2 : fx;
            for (; i < end; i++) {
                Fact f = facts.get(i);
                int tx = cx;
                if (f.icon != null) {
                    Icon.draw(g, f.icon, cx, fy - 1, p);
                    tx += 12;
                }
                Type.on(g, f.text, tx, fy, Ink.a(p, f.title ? Ink.GOLD_LIGHT : Ink.CREAM), surface, Type.LEFT);
                cx += f.width() + 7;
            }
            fy += 12;
        }
    }
}
