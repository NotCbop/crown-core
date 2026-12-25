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
 * stop with its logo, question marks for the ones nobody has picked yet, and Dodgebolt at the end. When there is no room
 * for everything the coming games merge first, then the oldest ones fold away.
 */
final class Route {

    private enum Kind { FOLDED, DONE, HERE, COMING, FINALE }

    /** @param place where your team came in, 0 when that is not known */
    private record Stop(Kind kind, Games.Game game, String name, int place) {
        Stop(Kind kind, Games.Game game, String name) {
            this(kind, game, name, 0);
        }
    }

    /** Extra room above the big stop for the plate on its edge. */
    private static final int PLATE = 5;
    private static final int COMING_RGB = 0x1B3E94;

    private final int x, y, w, h;
    /** Too narrow for the road itself and for medals: only the stops, with the places in letters. */
    private final boolean narrow;
    private final int indent;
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
        narrow = w < 125;
        indent = narrow ? 0 : 17;
        tile = narrow ? 16 : w < 145 ? 18 : 24;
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
        // Past the last game the server counts one too many, whether or not every game was played.
        boolean over = phase == Phase.FINISHED || finale || (total > 0 && here == null && (done.size() >= total || e.num() > e.of()));
        // Usually the same; the host may have skipped a number.
        int comingFrom = Math.max(done.size() + 2, e.num() + 1);

        rowH = Math.max(12, Math.min(18, h / 16));
        gap = h < 170 ? 2 : 3;
        int hereMin = Math.max(56, Math.min(h * 2 / 5, 90));
        int fold = 0;
        boolean merge = false;
        while (true) {
            stops = list(e, done, here, fold, merge, over, finale, comingFrom, total);
            int need = hereMin + PLATE + (stops.size() - 1) * (rowH + gap);
            if (need <= h) break;
            if (!merge && total - comingFrom >= 1 && !over) merge = true;
            else if (fold < done.size()) fold += fold == 0 ? 2 : 1;
            else break;
        }
        spread(hereMin);
    }

    private static List<Stop> list(CrownState.Event e, List<String> done, Games.Game here, int fold, boolean merge,
                                   boolean over, boolean finale, int comingFrom, int total) {
        List<Stop> out = new ArrayList<>();
        int skip = Math.min(fold, done.size());
        if (skip > 0) out.add(new Stop(Kind.FOLDED, null, Type.count(skip, "game before", "games before")));
        for (int i = skip; i < done.size(); i++) {
            Games.Game game = Games.of(done.get(i));
            int place = i < e.places().size() ? e.places().get(i) : 0;
            out.add(new Stop(Kind.DONE, game, game == null ? done.get(i) : game.name(), place));
        }
        if (finale || over) {
            out.add(new Stop(Kind.HERE, Games.of("db"), "Dodgebolt"));
            return out;
        }
        out.add(new Stop(Kind.HERE, here, here == null ? "" : here.name()));
        if (merge && comingFrom < total) {
            out.add(new Stop(Kind.COMING, null, "Games " + comingFrom + " to " + total));
        } else {
            for (int n = comingFrom; n <= total; n++) out.add(new Stop(Kind.COMING, null, "Game " + n));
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
        if (!narrow) road(g, openedAt, now);
        int ry = y;
        for (int i = 0; i < stops.size(); i++) {
            Stop s = stops.get(i);
            if (s.kind == Kind.HERE && i > 0) ry += PLATE;
            float p = Motion.out(Motion.progress(now, openedAt, 60 + i * 40L, 520));
            g.pose().pushMatrix();
            g.pose().translate((p - 1f) * 18f, 0f);
            if (s.kind == Kind.HERE) here(g, s, x + indent, ry, w - indent, hereH, p);
            else row(g, s, x + indent, ry, w - indent, p);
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
                    Kit.rhombus(g, cx - 4, mid - 4, 9, Ink.a(grown, Ink.mix(COMING_RGB, Ink.WHITE, 0.55f)));
                    Kit.rhombus(g, cx - 3, mid - 3, 7, Ink.a(grown, Ink.INK));
                }
            }
            ry += (s.kind == Kind.HERE ? hereH : rowH) + gap;
        }
        Draw.end(g);
    }

    private void row(GuiGraphics g, Stop s, int rx, int ry, int rw, float p) {
        boolean coming = s.kind == Kind.COMING, folded = s.kind == Kind.FOLDED;
        int rgb = s.game == null ? COMING_RGB : Ink.dark(s.game.rgb(), 0.30f), slant = narrow ? 4 : 6;
        Kit.strip(g, rx + (folded ? 0 : tile), ry, rw - (folded ? 0 : tile), rowH, rgb, p, slant);
        if (!folded) emblem(g, s.game, rx, ry, p);
        int tx = rx + (folded ? 7 : tile + (narrow ? 2 : 5)), ty = ry + (rowH - 8) / 2 + (rowH % 2 == 0 ? 0 : 1);
        int end = rx + rw - (coming || folded ? 8 : mark(g, s, rx + rw, ry, ty, rgb, p));
        Type.on(g, Type.fit(s.name, Type.TITLE, end - tx), tx, ty, Ink.a(p, coming || folded ? Ink.quietOn(rgb) : Ink.CREAM), rgb, Type.LEFT);
    }

    /** The head of a row: the game's icon on its own colours, the pack's question mark while nobody has picked one. */
    private void emblem(GuiGraphics g, Games.Game game, int px, int py, float p) {
        int cell = Math.max(16, rowH);
        float ix = px + (tile - cell) / 2f, iy = py + Math.floorDiv(rowH - cell, 2);
        if (game == null) {
            Draw.rect(g, px, py, tile, rowH, Ink.a(p, Ink.ROYAL), Ink.a(p, Ink.dark(Ink.ROYAL, 0.15f)));
            Icon.sized(g, "unknown", ix, iy, cell, p);
        } else {
            game.drawChecker(g, px, py, tile, rowH, p);
            game.drawIcon(g, ix, iy, cell, p);
        }
    }

    /** What stands at the end of a row: your team's place, a check mark while that is not known, the cup of the finale. */
    private int mark(GuiGraphics g, Stop s, int right, int ry, int ty, int rgb, float p) {
        int cell = narrow ? 19 : 25, icon = ry + Math.floorDiv(rowH - 16, 2);
        if (s.kind == Kind.FINALE) {
            Icon.large(g, "crown_points", right - cell, icon, p);
        } else if (s.place == 0) {
            Icon.sized(g, "check", right - cell, icon, 16f, p * 0.8f);
        } else if (s.place <= 3 && !narrow && rowH >= 14) {
            Icon.large(g, s.place == 1 ? "medal_gold" : s.place == 2 ? "medal_silver" : "medal_bronze", right - cell, icon, p);
        } else {
            Component place = Type.title(Type.ordinal(s.place));
            int colour = Ink.a(p, s.place <= 3 ? Ink.GOLD_LIGHT : Ink.CREAM);
            if (narrow) Type.on(g, place, right - 3, ty, colour, rgb, Type.RIGHT);
            else Type.on(g, place, right - cell + 8, ty, colour, rgb, Type.CENTER);
            if (narrow) return Type.width(place) + 5;
        }
        return cell + (narrow ? 1 : 5);
    }

    // ---- where you are ----

    private void here(GuiGraphics g, Stop s, int bx, int by, int bw, int bh, float p) {
        CrownState.Event e = CrownState.event();
        int rgb = s.game == null ? Ink.ROYAL : Ink.dark(s.game.rgb(), 0.45f);
        Kit.panel(g, bx, by, bw, bh, rgb, p, 4, Kit.DIAGONAL, true);
        if (s.game != null) s.game.drawChecker(g, bx + 2, by + bh - 7, bw - 4 - 4, 4, p * 0.9f);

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
        Kit.titlePlate(g, heading(e, s), bx + 7, by - 5, p);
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
