package com.github.NGoedix.videoplayer.events;

import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownButton;
import com.github.NGoedix.videoplayer.kit.widget.CrownField;
import com.github.NGoedix.videoplayer.kit.widget.CrownTabs;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.web.Archive;
import com.github.NGoedix.videoplayer.web.EventDetail;
import com.github.NGoedix.videoplayer.web.EventInfo;
import com.github.NGoedix.videoplayer.web.GameRecords;
import com.github.NGoedix.videoplayer.web.Loaded;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything Crown has played. Along the top hang the events of the chosen kind; the chosen one fills the page, and the
 * route of its games decides what the page is sorted by: the whole evening, one game, or the final.
 */
final class EventsScreen extends CrownScreen {

    private static final int MAIN = 0, MINIS = 1, RECORDS = 2;
    private static final int MARGIN = 16;
    /** How long an event has to stay chosen before it is asked for, so running along the rope asks for nothing. */
    private static final long SETTLE_MS = 160;
    private static final String FINAL = "db", TEAMS_VIEW = "view teams", PLAYERS_VIEW = "view players";

    private final boolean sample;
    private final PennantLine rope = new PennantLine(e -> choose(e, false));
    private final Track track = new Track(), recordTrack = new Track();
    private final TeamStage stage = new TeamStage();
    private final PlayerBoard board = new PlayerBoard();
    private final FinalView last = new FinalView();
    private final RecordsView records = new RecordsView();
    private final Hits hits = new Hits();
    private final Map<String, EventDetail> seen = new HashMap<>();
    private final EventInfo[] picked = new EventInfo[2];

    private List<EventInfo> known;
    private List<EventInfo> main = List.of(), minis = List.of();
    private List<Track.Stop> stops = List.of();
    private int tab = MAIN;
    private String game = "", record = RecordsView.PLAYERS, search = "";
    private boolean playersView;
    private long pickedAt, changedAt;
    private CrownField field;
    private CrownButton retry;
    private boolean compact, wide;
    private int header;
    private Box content = Box.NONE, teamBox = Box.NONE, playerBox = Box.NONE;

    /** @param sample shows invented events and goes back to the real ones when the page is closed */
    EventsScreen(Screen parent, boolean sample) {
        super("Past events", parent, Backdrop.PAGE);
        this.sample = sample;
    }

    /** Opens at a certain part, for the demo scenes. */
    EventsScreen at(String game, boolean records) {
        this.game = game;
        if (records) tab = RECORDS;
        return this;
    }

    /** Not in the constructor: this page also comes back from a player's album. */
    @Override
    public void added() {
        Archive.demo = sample;
        super.added();
    }

    /** The arrow keys belong to the events, also when a key opened this page. */
    @Override
    protected void setInitialFocus() {}

    @Override
    protected void build() {
        compact = height < 300;
        boolean icons = width >= 520;
        List<CrownTabs.Tab> tabs = List.of(new CrownTabs.Tab(icons ? "Main events" : "Main", icons ? "crown" : null),
                new CrownTabs.Tab("Minis", icons ? "star" : null), new CrownTabs.Tab("Records", icons ? "medal_gold" : null));
        addRenderableWidget(new CrownTabs(width - 12 - CrownTabs.width(tabs), 0, tabs, tab, this::turnTo));
        field = addRenderableWidget(new CrownField(0, 0, 120, "search", "Find a player or team", search, text -> search = text));
        retry = addRenderableWidget(CrownButton.gold(width / 2 - 50, height / 2 + 30, 100, "Try again", "refresh", this::askAgain));
        header = rope.place(compact ? 33 : 35, width, compact);
        if (picked[tab == MINIS ? 1 : 0] != null) rope.reveal(picked[tab == MINIS ? 1 : 0].id(), true);
        layout();
    }

    private void layout() {
        int top = tab == RECORDS ? (compact ? 78 : 92) : header + (compact ? 29 : 40);
        content = new Box(MARGIN, top, width - 2 * MARGIN, Math.max(40, height - 19 - top));
        wide = content.w() >= 560 && content.h() >= 170;
        stops = List.of();
        int inner = content.w() - 14, split = wide ? Math.round(inner * 0.57f) : content.w();
        teamBox = new Box(content.x(), content.y(), split, content.h());
        playerBox = wide ? new Box(content.x() + split + 14, content.y(), inner - split - 13, content.h()) : new Box(content.x(), content.y(), Math.min(430, content.w() - 14), content.h());
    }

    // ---- choices ----

    private void turnTo(int next) {
        tab = next;
        game = "";
        change();
        layout();
        if (tab != RECORDS) line();
    }

    /** Hangs the events of the chosen kind and picks the newest one that was played. */
    private void line() {
        List<EventInfo> events = tab == MINIS ? minis : main;
        rope.show(events);
        EventInfo now = picked[tab];
        if (now == null) for (EventInfo e : events) if (e.played()) now = e;
        if (now == null && !events.isEmpty()) now = events.getLast();
        if (now != null) choose(now, true);
    }

    private void choose(EventInfo e, boolean atOnce) {
        boolean same = e.equals(picked[tab]);
        if (!same && !atOnce) Sfx.ui("ui_click");
        if (!same) {
            pickedAt = atOnce ? 0 : Motion.now();
            if (!atOnce) minecraft.getNarrator().saySystemNow(e.name() + ", " + e.dateText());
            if (!game.equals(FINAL) && !e.games().contains(game)) game = "";
        }
        picked[tab] = e;
        stops = List.of();
        rope.reveal(e.id(), atOnce);
    }

    private void stop(String id) {
        if (id.equals(TEAMS_VIEW) || id.equals(PLAYERS_VIEW)) {
            boolean players = id.equals(PLAYERS_VIEW);
            if (game.equals(FINAL)) game = "";
            else if (players == playersView) return;
            playersView = players;
            change();
        } else {
            if (id.equals(game)) return;
            if (id.equals(FINAL) || game.equals(FINAL)) change();
            game = id;
        }
        Sfx.ui("ui_click");
    }

    /** Another kind of page: it slides in afresh. */
    private void change() {
        changedAt = Motion.now();
        last.restart();
        records.restart();
        stage.restart();
    }

    /** A click on a team looks up its players; the same team again shows everyone. */
    private void onlyTeam(String name) {
        Sfx.ui("ui_click");
        search = search.equals(name) ? "" : name;
        field.setValue(search);
        if (!wide && !search.isEmpty()) stop(PLAYERS_VIEW);
    }

    private void askAgain() {
        if (tab == RECORDS) Archive.records();
        else if (known == null || picked[tab] == null) Archive.events();
        else Archive.event(picked[tab].id());
    }

    // ---- painting ----

    @Override
    protected void paint(GuiGraphics g, int mouseX, int mouseY, long now) {
        hits.begin(mouseX, mouseY);
        field.visible = false;
        retry.visible = false;
        titlePlate(g, width >= 420 ? "Past events" : "Events", MARGIN);
        float in = Motion.out(Motion.progress(now, changedAt, 0, 320)) * arrive(2);
        g.pose().pushMatrix();
        g.pose().translate(0f, Motion.reduced() ? 0f : (1f - in) * 8f);
        if (tab == RECORDS) paintRecords(g, in, now);
        else paintEvents(g, in, now);
        g.pose().popMatrix();
    }

    @Override
    protected void paintOver(GuiGraphics g, int mouseX, int mouseY, long now) {
        hits.paintTip(g, width, height);
    }

    private void paintEvents(GuiGraphics g, float in, long now) {
        Loaded<List<EventInfo>> all = Archive.peekEvents();
        if (!all.ready()) {
            waiting(g, all, "Getting the list of events", in, now);
            return;
        }
        if (all.value() != known) sort(all.value());
        EventInfo e = picked[tab];
        if (e == null) {
            message(g, "Nothing here yet", tab == MINIS ? "No minis on the Crown website so far." : "No events on the Crown website so far.", in);
            return;
        }
        rope.paint(g, e.id(), hits, Math.max(openedAt(), changedAt), now);
        Loaded<EventDetail> loaded = detail(e, now);
        EventDetail detail = loaded == null ? seen.get(e.id()) : loaded.value();
        boolean teams = detail == null || !detail.teams().isEmpty();
        heading(g, e, teams, in);
        if (!e.played()) {
            message(g, e.dateText().isEmpty() ? "Still to come" : "Coming on " + e.dateText(), "The results appear here once it has been played.", in);
        } else if (detail != null) {
            results(g, detail, teams, in, now);
        } else if (loaded != null) {
            waiting(g, loaded, "Getting the results", in, now);
        }
        hint(g, loaded == null || loaded.error().isEmpty() ? all.error() : loaded.error(), detail != null);
    }

    private void sort(List<EventInfo> newestFirst) {
        boolean first = known == null;
        known = newestFirst;
        main = new ArrayList<>();
        minis = new ArrayList<>();
        List<EventInfo> inOrder = new ArrayList<>(newestFirst.reversed());
        inOrder.sort(EventText.OLDEST_FIRST);
        for (EventInfo e : inOrder) (e.mini() ? minis : main).add(e);
        for (EventInfo e : newestFirst) {
            for (int i = 0; i < picked.length; i++) if (picked[i] != null && picked[i].id().equals(e.id())) picked[i] = e;
        }
        stops = List.of();
        if (first || picked[tab] == null) line();
        else rope.show(tab == MINIS ? minis : main);
    }

    private Loaded<EventDetail> detail(EventInfo e, long now) {
        if (now - pickedAt < SETTLE_MS) return null;
        Loaded<EventDetail> loaded = Archive.peekEvent(e.id());
        // Whether there are teams at all is only known now, and with it which stops the route needs.
        if (loaded.ready() && seen.put(e.id(), loaded.value()) == null) stops = List.of();
        return loaded;
    }

    /** The event's title and date on the left, its evening on the right. */
    private void heading(GuiGraphics g, EventInfo e, boolean teams, float alpha) {
        if (stops.isEmpty()) stops = stops(e, teams);
        int w = Track.width(stops), x = width - MARGIN - w, room = x - MARGIN - 12;
        if (e.played()) {
            List<String> lit = wide || !teams || game.equals(FINAL) ? List.of(game) : List.of(game, playersView ? PLAYERS_VIEW : TEAMS_VIEW);
            String near = track.paint(g, stops, x, header, lit, this::stop, hits, compact, alpha);
            if (!compact) Type.on(g, Type.body(near.isEmpty() ? chosen(e) : near), width - MARGIN, header + 28, Ink.a(alpha, Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.RIGHT);
        } else {
            room = width - 2 * MARGIN;
        }
        if (room < 50) return;
        Component title = Type.title(EventText.title(e));
        int scale = Type.width(title) * 2 <= room ? 2 : 1;
        if (Type.width(title) > room) title = Type.fit(EventText.shortName(e), Type.TITLE, room);
        Type.draw(g, title, MARGIN, header + (scale == 2 ? 0 : 4), scale, Ink.a(alpha, Ink.CREAM), Ink.dark(Ink.DEEP, 0.3f), Type.LEFT);
        String when = compact ? e.dateText() : EventText.subtitle(e);
        if (Type.width(Type.body(when)) > room) when = e.dateText();
        Type.on(g, Type.fit(when, Type.body("").getStyle().getFont(), room), MARGIN, header + (scale == 2 ? 20 : 16), Ink.a(alpha, Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.LEFT);
    }

    private List<Track.Stop> stops(EventInfo e, boolean teams) {
        List<Track.Stop> all = new ArrayList<>();
        if (!wide && teams) {
            all.add(new Track.Stop(TEAMS_VIEW, "", "teams", "Teams", true));
            all.add(new Track.Stop(PLAYERS_VIEW, "", "person", "Players", false));
        }
        all.add(new Track.Stop("", "", "crown", "The whole event", false));
        for (String id : e.games()) all.add(Track.Stop.game(id));
        if (e.dodgebolt() != null) all.add(new Track.Stop(FINAL, FINAL, "", "The Dodgebolt final", true));
        return all;
    }

    private String chosen(EventInfo e) {
        if (game.isEmpty()) return Type.count(e.games().size(), "game", "games") + " that evening";
        if (game.equals(FINAL)) return "The Dodgebolt final";
        return Games.name(game) + ", game " + (e.games().indexOf(game) + 1) + " of " + e.games().size();
    }

    private void results(GuiGraphics g, EventDetail detail, boolean teams, float in, long now) {
        if (game.equals(FINAL)) {
            if (detail.dodgebolt() != null) last.paint(g, detail, content, hits, in, now);
            else message(g, "No final on record", "The website has no Dodgebolt result for this event.", in);
            return;
        }
        if (teams && (wide || !playersView)) {
            stage.show(detail, game, teamBox);
            stage.paint(g, hits, this::onlyTeam, in, now);
        }
        if (teams && !wide && !playersView) return;
        Box b = teams ? playerBox : new Box(content.x() + (content.w() - Math.min(430, content.w() - 14)) / 2, content.y(), Math.min(430, content.w() - 14), content.h());
        field.visible = true;
        field.setAlpha(in);
        field.setArrival(in);
        field.setX(b.x() + 20);
        field.setY(b.y() + 5);
        field.setWidth(b.w() - 26);
        board.show(detail, game, search);
        board.paint(g, new Box(b.x(), b.y() + 23, b.w(), b.h() - 23), hits, in);
    }

    private void paintRecords(GuiGraphics g, float in, long now) {
        Loaded<GameRecords> all = Archive.peekRecords();
        if (!all.ready()) {
            waiting(g, all, "Going through every event for the best games", in, now);
            return;
        }
        List<Track.Stop> stands = RecordsView.stops(all.value());
        int beside = MARGIN + Track.width(stands) + 12;
        boolean room = width - beside >= 140;
        String near = recordTrack.paint(g, stands, MARGIN, 36, List.of(record), id -> {
            if (!id.equals(record)) Sfx.ui("ui_click");
            record = id;
        }, hits, !room, in);
        if (room && !near.isEmpty()) Type.on(g, Type.body(near), beside, 43, Ink.a(in, Ink.CREAM), Ink.DEEP, Type.LEFT);
        String title = RecordsView.title(record);
        int scale = compact ? 1 : 2;
        Type.draw(g, Type.title(title), MARGIN, compact ? 65 : 67, scale, Ink.a(in, Ink.CREAM), Ink.dark(Ink.DEEP, 0.3f), Type.LEFT);
        records.show(all.value(), record);
        records.paint(g, content, hits, in, now);
        hint(g, all.error(), true);
    }

    // ---- words for when there is nothing to draw ----

    private void waiting(GuiGraphics g, Loaded<?> loaded, String doing, float alpha, long now) {
        if (loaded.failed()) {
            message(g, "No results to show", loaded.error(), alpha);
            retry.visible = true;
            retry.setY(Math.min(height - 40, content.y() + content.h() / 2 + 14));
            return;
        }
        message(g, doing, "This takes a moment the first time.", alpha);
        int filled = Motion.reduced() ? 1 : (int) (now / 420 % 4);
        Kit.pips(g, width / 2 - 11, content.y() + content.h() / 2 + 20, 3, filled, alpha, Ink.ROYAL);
    }

    private void message(GuiGraphics g, String title, String text, float alpha) {
        int y = content.y() + content.h() / 2 - 24, scale = Type.width(Type.title(title)) * 2 < width - 40 ? 2 : 1;
        Type.draw(g, Type.title(title), width / 2f, y, scale, Ink.a(alpha, Ink.CREAM), Ink.dark(Ink.DEEP, 0.3f), Type.CENTER);
        Type.on(g, Type.body(text), width / 2f, y + 22, Ink.a(alpha, Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.CENTER);
    }

    private void hint(GuiGraphics g, String trouble, boolean something) {
        if (!something) return;
        String help = tab == RECORDS ? "Only main events count here. Click a player for their album."
                : width >= 480 ? "The arrow keys go through the events and their games. Click a player for their album." : "Click a player for their album.";
        footnote(g, trouble.isEmpty() ? help : width >= 520 ? "These results were saved earlier. " + trouble : "These results were saved earlier.");
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        boolean widget = super.mouseClicked(event, twice);
        // Only the search keeps the keyboard; after a click on a tab the arrow keys still belong to the events.
        if (!widget || getFocused() != field) setFocused(null);
        if (widget) return true;
        if (event.button() != 0) return false;
        if (tab == RECORDS) return records.scroll().press(event.x(), event.y()) || hits.click(event.x(), event.y());
        if (known != null && rope.press(event.y())) return true;
        if (field.visible && board.scroll().press(event.x(), event.y())) return true;
        return hits.click(event.x(), event.y());
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return rope.drag(dx) || board.scroll().drag(event.y()) || records.scroll().drag(event.y()) || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        rope.release(event.x());
        board.scroll().release();
        records.scroll().release();
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sideways, double amount) {
        if (tab == RECORDS) return records.scroll().wheel(x, y, amount);
        if (rope.over(y)) {
            rope.wheel(amount != 0 ? amount : sideways);
            return true;
        }
        return field.visible && board.scroll().wheel(x, y, amount);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        boolean free = getFocused() == null || !getFocused().isFocused();
        if (free && (event.isLeft() || event.isRight() || event.isUp() || event.isDown())) {
            step(event.isLeft() || event.isUp() ? -1 : 1, event.isLeft() || event.isRight());
            return true;
        }
        return super.keyPressed(event);
    }

    private void step(int by, boolean along) {
        if (along && tab != RECORDS) {
            EventInfo next = picked[tab] == null ? null : rope.step(picked[tab].id(), by);
            if (next != null) choose(next, false);
            return;
        }
        if (tab == RECORDS) {
            Loaded<GameRecords> all = Archive.peekRecords();
            if (all.ready()) record = neighbour(RecordsView.stops(all.value()), record, by);
        } else if (picked[tab] != null && picked[tab].played()) {
            stop(neighbour(stops.stream().filter(s -> !s.id().startsWith("view ")).toList(), game, by));
        }
    }

    private static String neighbour(List<Track.Stop> stops, String from, int by) {
        for (int i = 0; i < stops.size(); i++) {
            if (stops.get(i).id().equals(from)) return stops.get(Math.max(0, Math.min(stops.size() - 1, i + by))).id();
        }
        return from;
    }

    @Override
    public void onClose() {
        if (sample) Archive.demo = false;
        super.onClose();
    }
}
