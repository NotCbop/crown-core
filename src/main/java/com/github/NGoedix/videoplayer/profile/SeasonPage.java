package com.github.NGoedix.videoplayer.profile;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.Teams;
import com.github.NGoedix.videoplayer.web.PlayerProfile.HistoryEntry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.FontDescription;

import java.util.List;

/** The climb: the place at every event as one line, first place at the top. */
final class SeasonPage extends Page {

    private static final int PAPER = 0x1B2F6E;
    private static final int X0 = 36, X1 = 190, Y0 = 34, Y1 = 116, MOST = 10;

    private Career shown;
    private List<HistoryEntry> line = List.of();
    private int players = 10;
    private int best;
    private int picked = -1;
    private long firstSeen;

    SeasonPage(Album album) {
        super(album);
    }

    @Override
    String title() {
        return "Event by event";
    }

    @Override
    int paper() {
        return PAPER;
    }

    @Override
    void arrived(long now) {
        if (firstSeen == 0) firstSeen = now;
    }

    private void read() {
        shown = album.career;
        List<HistoryEntry> all = shown.ranked;
        line = all.subList(Math.max(0, all.size() - MOST), all.size());
        players = 10;
        best = 0;
        for (int i = 0; i < line.size(); i++) {
            players = Math.max(players, line.get(i).of());
            if (line.get(i).place() <= line.get(best).place()) best = i;
        }
        picked = -1;
    }

    @Override
    void paint(GuiGraphics g, float mx, float my, long now) {
        if (shown != album.career) read();
        heading(g, "");
        if (line.isEmpty()) {
            Type.paragraph(g, Type.body("Nothing here yet. Every event adds a place to this page, starting with the first."), 30, 84, W - 60,
                    Ink.solid(Ink.quietOn(PAPER)), Ink.shadowOn(PAPER), 2);
            return;
        }
        int hit = at(mx, my);
        if (hit >= 0) picked = hit;
        float drawn = firstSeen == 0 ? 0f : Motion.inOut(Motion.progress(now, firstSeen, 100, 1000));
        ruler(g);
        path(g, drawn);
        yours(g, drawn);
        points(g, drawn);
        card(g, line.get(picked < 0 ? best : picked));
    }

    private int at(float mx, float my) {
        if (line.isEmpty() || !in(mx, my, X0 - 10, Y0 - 12, X1 - X0 + 20, Y1 - Y0 + 34)) return -1;
        int nearest = 0;
        for (int i = 1; i < line.size(); i++) if (Math.abs(x(i) - mx) < Math.abs(x(nearest) - mx)) nearest = i;
        return nearest;
    }

    private float x(int i) {
        return line.size() == 1 ? (X0 + X1) / 2f : Math.round(X0 + 6 + i * (X1 - X0 - 12) / (float) (line.size() - 1));
    }

    private float y(int place) {
        return Math.round(Y0 + (Math.min(place, players) - 1) * (Y1 - Y0) / (float) (players - 1));
    }

    private void ruler(GuiGraphics g) {
        for (int place = 1; place <= players; place = place == 1 ? 10 : place + 10) {
            float y = y(place);
            Draw.rect(g, X0 - 4, y, X1 - X0 + 8, 1, Ink.a(place == 1 ? 0.55f : 0.16f, Ink.WHITE));
            if (place == 1) Icon.draw(g, "crown", 20, y - 4, 1f);
            else Type.on(g, Type.title(Type.ordinal(place)), X0 - 8, y - 4, Ink.solid(Ink.quietOn(PAPER)), PAPER, Type.RIGHT);
        }
    }

    private void path(GuiGraphics g, float drawn) {
        float reach = drawn * (line.size() - 1);
        for (int i = 0; i + 1 < line.size() && i < reach; i++) {
            float part = Math.min(1f, reach - i), ax = x(i), ay = y(line.get(i).place());
            float bx = Motion.lerp(ax, x(i + 1), part), by = Motion.lerp(ay, y(line.get(i + 1).place()), part);
            Draw.line(g, ax, ay + 1, bx, by + 1, 4f, Ink.a(0.9f, Ink.dark(PAPER, 0.6f)));
            Draw.line(g, ax, ay, bx, by, 2f, Ink.solid(Ink.GOLD));
        }
    }

    /** Your own places at the same events, as small gold diamonds. */
    private void yours(GuiGraphics g, float drawn) {
        if (album.you == null) return;
        boolean first = true;
        for (int i = 0; i < line.size() && i <= drawn * line.size(); i++) {
            HistoryEntry mine = album.you.at(line.get(i).event());
            if (mine == null || mine.place() < 1) continue;
            Kit.diamond(g, (int) x(i) - 3, (int) y(mine.place()) - 3, 7, 1f);
            if (first) Type.on(g, Type.title("You"), x(i), y(mine.place()) + 6, Ink.solid(Ink.CREAM), PAPER, Type.CENTER);
            first = false;
        }
    }

    private void points(GuiGraphics g, float drawn) {
        int chosen = picked < 0 ? best : picked;
        for (int i = 0; i < line.size(); i++) {
            if (i > drawn * (line.size() - 1) + 0.01f) break;
            HistoryEntry h = line.get(i);
            float x = x(i), y = y(h.place());
            if (i == chosen) Draw.rect(g, x - 0.5f, y, 1, Y1 + 8 - y, Ink.a(0.5f, Ink.GOLD));
            Teams.emblem(g, h.team(), h.event().theme(), x - 8, y - 8, 16, false, 1f);
            Type.on(g, Type.title(number(h)), x, Y1 + 11, Ink.solid(i == chosen ? Ink.GOLD : Ink.quietOn(PAPER)), PAPER, Type.CENTER);
        }
    }

    /** "Crown Championship 12: Winter" -> "12". */
    private static String number(HistoryEntry h) {
        String name = h.event().name();
        int from = 0;
        while (from < name.length() && !Character.isDigit(name.charAt(from))) from++;
        int to = from;
        while (to < name.length() && Character.isDigit(name.charAt(to))) to++;
        return from == to ? "" : name.substring(from, Math.min(to, from + 3));
    }

    private void card(GuiGraphics g, HistoryEntry h) {
        int rgb = h.team().isEmpty() ? Ink.ROYAL : Ink.dark(Teams.look(h.team()).rgb(), 0.30f), y = 142;
        Kit.panel(g, 10, y, W - 20, 54, rgb, 1f, 4, Kit.DIAGONAL, true);
        Teams.emblem(g, h.team(), h.event().theme(), 15, y + 11, 32, false, 1f);
        FontDescription body = FontDescription.DEFAULT;
        Type.on(g, Type.fit(eventName(h), Type.TITLE, 134), 54, y + 7, Ink.solid(Ink.CREAM), rgb, Type.LEFT);
        String place = Type.ordinal(h.place()) + " of " + h.of() + " with " + Type.number(h.coins()) + " coins";
        Type.on(g, Type.fit(place, body, 134), 54, y + 19, Ink.solid(Ink.CREAM), rgb, Type.LEFT);
        Type.on(g, Type.fit(teamLine(h), Type.TITLE, 134), 54, y + 30, Ink.solid(Ink.quietOn(rgb)), rgb, Type.LEFT);
        HistoryEntry mine = album.you == null ? null : album.you.at(h.event());
        String third = mine != null && mine.place() > 0 ? "You came " + Type.ordinal(mine.place())
                : h.event().tracksKills() ? Type.count(h.kills(), "kill", "kills") + ", " + Type.count(h.deaths(), "death", "deaths")
                : h.event().dateText();
        Type.on(g, Type.fit(third, body, 134), 54, y + 41, Ink.solid(mine != null ? Ink.GOLD : Ink.quietOn(rgb)), rgb, Type.LEFT);
        if (h.champion()) Icon.large(g, "crown", 23, y + 1, 1f);
    }

    /** Without room for all of it the event's own title is enough; its number is lit above. */
    private static String eventName(HistoryEntry h) {
        String name = h.event().name();
        int colon = name.indexOf(": ");
        return colon > 0 && Type.width(Type.title(name)) > 134 ? name.substring(colon + 2) : name;
    }

    private static String teamLine(HistoryEntry h) {
        if (h.team().isEmpty()) return "Without a team";
        if (h.champion()) return h.teamName() + " won it all";
        return h.teamPlace() > 0 ? h.teamName() + " came " + Type.ordinal(h.teamPlace()) : h.teamName();
    }
}
