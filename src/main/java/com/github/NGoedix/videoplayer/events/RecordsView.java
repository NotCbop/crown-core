package com.github.NGoedix.videoplayer.events;

import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.Scroll;
import com.github.NGoedix.videoplayer.profile.Profiles;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import com.github.NGoedix.videoplayer.web.EventInfo;
import com.github.NGoedix.videoplayer.web.GameRecords;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The best anyone ever did: the holder on a stand under the game's logo, the chasers beside it, as long as their coins. */
final class RecordsView {

    static final String PLAYERS = "players", TEAMS = "teams";
    /** The first ten: one on the stand, nine beside it. */
    private static final int CHASERS = 9;

    /** A record of either kind. {@code uuid} and {@code team} say whose face goes with it. */
    private record Entry(UUID uuid, String name, String team, EventInfo event, int coins, boolean person) {}

    private final Scroll scroll = new Scroll();
    private String shown = "";
    private GameRecords from;
    private List<Entry> entries = List.of();
    private long since;

    static List<Track.Stop> stops(GameRecords records) {
        List<Track.Stop> stops = new ArrayList<>();
        stops.add(new Track.Stop(PLAYERS, "", "crown", "Best event by a player", true));
        stops.add(new Track.Stop(TEAMS, "", "teams", "Best event by a team", false));
        for (int i = 0; i < records.games().size(); i++) {
            String id = records.games().get(i).game();
            stops.add(new Track.Stop(id, id, "", Games.name(id), i > 0));
        }
        return stops;
    }

    static String title(String of) {
        return switch (of) {
            case PLAYERS -> "Best event by a player";
            case TEAMS -> "Best event by a team";
            default -> "Best game of " + Games.name(of);
        };
    }

    void restart() {
        since = Motion.now();
    }

    void show(GameRecords records, String of) {
        if (records == from && of.equals(shown)) return;
        from = records;
        shown = of;
        since = Motion.now();
        scroll.toTop();
        entries = new ArrayList<>();
        if (of.equals(TEAMS)) {
            for (GameRecords.TeamRecord t : records.teams()) entries.add(new Entry(null, t.name(), t.teamId(), t.event(), t.coins(), false));
            return;
        }
        List<GameRecords.PlayerRecord> list = records.players();
        for (GameRecords.GameTop top : records.games()) if (top.game().equals(of)) list = top.top();
        for (GameRecords.PlayerRecord p : list) entries.add(new Entry(p.uuid(), p.name(), p.team(), p.event(), p.coins(), true));
    }

    void paint(GuiGraphics g, Box b, Hits hits, float alpha, long now) {
        if (entries.isEmpty()) return;
        boolean wide = b.w() >= 380;
        int stand = wide ? Math.min(340, Math.round(b.w() * 0.42f)) : 0;
        int pitch = Math.max(20, Math.min(46, b.h() / CHASERS));
        if (wide) stand(g, new Box(b.x(), b.y(), stand, Math.min(b.h(), CHASERS * pitch - 2)), hits, alpha, now);
        int gap = wide ? 16 : 0, x = b.x() + stand + gap, w = b.w() - stand - gap - 14;
        int first = wide ? 1 : 0, count = entries.size() - first;
        Box list = new Box(x, b.y(), w, b.h());
        float offset = scroll.begin(g, x, b.y(), w, b.h(), count * pitch);
        for (int i = 0; i < count; i++) {
            Entry e = entries.get(first + i);
            int y = i * pitch;
            if (y - offset > b.h() || y + pitch < offset) continue;
            float in = Motion.out(Motion.progress(now, since, 60 + i * 35L, 460));
            boolean over = hits.within(list, x, b.y() + y - offset, w, pitch, click(e), null);
            g.pose().pushMatrix();
            g.pose().translate(x + (Motion.reduced() ? 0f : (1f - in) * 18f), b.y() + y);
            row(g, e, place(e), w, Math.min(28, pitch - 6), over, alpha * in);
            g.pose().popMatrix();
        }
        scroll.end(g, alpha);
    }

    /** Equal coins share a place. */
    private int place(Entry e) {
        int better = 0;
        for (Entry other : entries) if (other.coins() > e.coins()) better++;
        return better + 1;
    }

    private static String shown(Entry e) {
        return e.person() ? StreamerMode.shown(e.name()) : e.name();
    }

    private static Runnable click(Entry e) {
        return e.person() ? () -> Profiles.open(e.uuid(), e.name()) : null;
    }

    private void row(GuiGraphics g, Entry e, int place, int w, int h, boolean over, float alpha) {
        int rgb = Teams.look(e.team()).rgb();
        if (over && e.person()) rgb = Ink.light(rgb, 0.12f);
        int text = Ink.a(alpha, Ink.textOn(rgb)), ty = 1 + (h - 7) / 2;
        Type.on(g, Type.title(Integer.toString(place)), 14, ty, Ink.a(alpha, Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.RIGHT);
        String when = EventText.shortName(e.event());
        int whenW = w < 260 ? 42 : 48, room = w - 26 - whenW;
        int need = Type.width(Type.title(shown(e))) + 82;
        int length = Math.min(room, Math.max(need, Math.round(room * e.coins() / (float) Math.max(1, entries.getFirst().coins()))));
        Kit.strip(g, 26, 1, length, h, rgb, alpha, 8);
        int size = h >= 26 ? 24 : 16;
        face(g, e, 18, 1 + (h + 1 - size) / 2, size, alpha);
        // The name comes first: on a narrow strip the coin steps aside before a letter is lost.
        Component number = Type.title(Type.number(e.coins()));
        int space = length - 18 - size - Type.width(number);
        boolean coin = Type.width(Type.title(shown(e))) <= space - 11;
        if (coin) Icon.draw(g, "coin", 26 + length - 20, ty - 1, alpha);
        Type.on(g, number, 26 + length - (coin ? 23 : 11), ty, text, rgb, Type.RIGHT);
        Type.on(g, Type.fit(shown(e), Type.TITLE, coin ? space - 11 : space), 23 + size, ty, text, rgb, Type.LEFT);
        Type.on(g, Type.body(when), w, ty, Ink.a(alpha, Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.RIGHT);
    }

    private static void face(GuiGraphics g, Entry e, float x, float y, int size, float alpha) {
        if (e.person()) Heads.draw(g, e.uuid(), e.name(), x, y, size, alpha);
        else Teams.emblem(g, e.team(), e.event().theme(), x, y, size, false, alpha);
    }

    private void stand(GuiGraphics g, Box b, Hits hits, float alpha, long now) {
        Entry best = entries.getFirst();
        Games.Game game = Games.of(shown);
        int rgb = Teams.look(best.team()).rgb(), text = Ink.a(alpha, Ink.textOn(rgb));
        int band = game == null ? 0 : Math.max(24, Math.min(58, b.h() / 4)), top = b.y() + (game == null ? 0 : 8);
        int h = b.h() - (top - b.y());
        Kit.panel(g, b.x(), top, b.w(), h, rgb, alpha, 4, Kit.DIAGONAL, true);
        if (game != null) {
            Kit.cut(g, b.x() + 1, top + 1, b.w() - 2, 9, 4, Kit.TR, Ink.a(alpha, Ink.light(game.rgb(), 0.25f)), Ink.a(alpha, game.rgb()));
            game.drawChecker(g, b.x() + 1, top + 5, b.w() - 2, band - 4, 0f, alpha);
            g.fill(b.x() + 1, top + 1 + band, b.right() - 1, top + 2 + band, Ink.a(alpha, Ink.dark(rgb, 0.6f)));
            int lh = band >= 44 ? 76 : 38, lw = lh == 76 ? 124 : 62;
            game.drawLogo(g, b.x() + (b.w() - lw) / 2f, top + 1 + (band - lh) / 2f, lw, lh, alpha);
        }
        float in = Motion.out(Motion.progress(now, since, 0, 520));
        int left = top + band, free = h - band;
        if (free >= 215) {
            poster(g, best, b, left, free, rgb, text, in, alpha);
            hits.add(b.x(), top, b.w(), h, click(best), null);
            return;
        }
        int head = free >= 110 ? 64 : free >= 76 ? 48 : 32;
        int x = b.x() + 14, y = left + Math.max(8, (free - head - (free >= 130 ? 34 : 0)) / 2);
        hits.add(b.x(), top, b.w(), h, click(best), null);
        Kit.cut(g, x - 2, y - 2, head + 4, head + 4, 2, Kit.DIAGONAL, Ink.a(alpha, Ink.dark(rgb, 0.65f)), Ink.a(alpha, Ink.dark(rgb, 0.65f)));
        face(g, best, x, y, head, alpha);
        Icon.sized(g, "medal_gold", x + head - 10, y + head - 12, 16, alpha);
        int tx = x + head + 12, room = b.right() - tx - 8;
        String name = shown(best);
        int scale = Type.width(Type.title(name)) * 2 <= room ? 2 : 1;
        int ty = y + (head - scale * 8 - 34) / 2 + 2;
        Type.draw(g, Type.fit(name, Type.TITLE, room / scale), tx, ty, scale, text, Ink.textOn(rgb) == Ink.CREAM ? Ink.shadowOn(rgb) : Ink.light(rgb, 0.45f), Type.LEFT);
        Type.gold(g, Type.number(counting(best, in)), tx, ty + scale * 8 + 6, 3, alpha, Type.LEFT);
        if (free < 130) return;
        story(g, best, x - 2, y + head + 12, b.w() - 24, rgb, alpha);
    }

    /** A tall stand: the face big on top, then the name, the number and the evening it happened. */
    private static void poster(GuiGraphics g, Entry best, Box b, int top, int free, int rgb, int text, float in, float alpha) {
        int head = free >= 330 ? 128 : free >= 250 ? 96 : 80, big = free >= 330 ? 6 : 4, room = b.w() - 32;
        int scale = free >= 330 && Type.width(Type.title(shown(best))) * 3 <= room ? 3 : Type.width(Type.title(shown(best))) * 2 <= room ? 2 : 1;
        int gap = free >= 330 ? 14 : 9, tall = head + scale * 8 + big * 8 + 22 + 3 * gap;
        int x = b.x() + 18, y = top + Math.max(10, (free - tall) / 2);
        Kit.cut(g, x - 2, y - 2, head + 4, head + 4, 2, Kit.DIAGONAL, Ink.a(alpha, Ink.dark(rgb, 0.65f)), Ink.a(alpha, Ink.dark(rgb, 0.65f)));
        face(g, best, x, y, head, alpha);
        Icon.sized(g, "medal_gold", x + head - 18, y + head - 22, 32, alpha);
        y += head + gap;
        Type.draw(g, Type.fit(shown(best), Type.TITLE, room / scale), x - 2, y, scale, text, Ink.textOn(rgb) == Ink.CREAM ? Ink.shadowOn(rgb) : Ink.light(rgb, 0.45f), Type.LEFT);
        y += scale * 8 + gap;
        Type.gold(g, Type.number(counting(best, in)), x - 1, y, big, alpha, Type.LEFT);
        story(g, best, x - 2, y + big * 8 + gap, room, rgb, alpha);
    }

    private static int counting(Entry e, float in) {
        return Math.round(e.coins() * (Motion.reduced() ? 1f : 0.7f + 0.3f * in));
    }

    /** Goes on where the big number ends: "coins with Blue Bats at Crown Championship 1, September 5". */
    private static void story(GuiGraphics g, Entry best, int x, int y, int w, int rgb, float alpha) {
        boolean pale = Ink.textOn(rgb) != Ink.CREAM;
        String team = best.person() && !best.team().isEmpty() ? "coins with " + teamName(best) + "\nat " : "coins\nat ";
        Type.paragraph(g, Type.body(team + EventText.title(best.event()) + ", " + best.event().dateText()), x, y, w,
                Ink.a(alpha, Ink.textOn(rgb)), pale ? -1 : Ink.shadowOn(rgb), 2);
    }

    /** Classic name: the records do not carry what the team was called that evening. */
    private static String teamName(Entry e) {
        return Teams.look(e.team()).name();
    }

    Scroll scroll() {
        return scroll;
    }
}
