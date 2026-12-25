package com.github.NGoedix.videoplayer.recap;

import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownChoice;
import com.github.NGoedix.videoplayer.kit.widget.CrownTabs;
import com.github.NGoedix.videoplayer.kit.widget.CrownWidget;
import com.github.NGoedix.videoplayer.kit.widget.Scroll;
import com.github.NGoedix.videoplayer.recap.RecapData.PlayerLine;
import com.github.NGoedix.videoplayer.recap.RecapData.TeamLine;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The full results of every game so far: the teams as a race, all players in any order you like. */
final class RecapScreen extends CrownScreen {

    private enum Order {
        COINS("coin", "Coins", Comparator.comparingLong(PlayerLine::coins).reversed()),
        KILLS("kills", "Kills", Comparator.comparingInt(PlayerLine::kills).reversed()),
        ASSISTS("assists", "Assists", Comparator.comparingInt(PlayerLine::assists).reversed()),
        DEATHS("skull", "Deaths", Comparator.comparingInt(PlayerLine::deaths).reversed()),
        TEAM("teams", "Team", Comparator.comparing(PlayerLine::team));

        final String icon, label;
        final Comparator<PlayerLine> by;

        Order(String icon, String label, Comparator<PlayerLine> by) {
            this.icon = icon;
            this.label = label;
            this.by = by;
        }

        long value(PlayerLine p) {
            return switch (this) {
                case KILLS -> p.kills();
                case ASSISTS -> p.assists();
                case DEATHS -> p.deaths();
                default -> p.coins();
            };
        }
    }

    private static final int TOP = 40, ROW = 17, COLUMN = 38, SIDE_W = 140;
    /** Kept while the game runs: whoever sorts by kills once wants it next time too. */
    private static Order order = Order.COINS;
    private static int tab;
    private static boolean wholeEvent = true;

    private final Scroll scroll = new Scroll();
    private final Ladder ladder = new Ladder();
    private final Map<UUID, Motion.Glide> rows = new HashMap<>();
    private List<PlayerLine> sorted = List.of();
    private List<Order> columns = List.of();
    private int index = Recap.history().size() - 1;
    private int left, listW, listH;
    /** 2 on a big screen: logo and race are drawn twice as large instead of leaving half of it empty. */
    private int size = 1;
    /** What the widgets were made for; results can arrive while the page is open. */
    private RecapData built;
    private int builtGames;

    RecapScreen(Screen parent) {
        super("Results", parent, Backdrop.PAGE);
    }

    private RecapData data() {
        List<RecapData> all = Recap.history();
        return all.isEmpty() ? null : all.get(Math.max(0, Math.min(index, all.size() - 1)));
    }

    // ---- widgets ----

    @Override
    protected void build() {
        builtGames = Recap.history().size();
        index = Math.max(0, Math.min(index, builtGames - 1));
        RecapData d = built = data();
        boolean side = width >= 440;
        size = width >= 860 && height >= 480 ? 2 : 1;
        left = side ? 20 + SIDE_W * size + 18 : 14;
        listW = width - left - 26;
        listH = height - TOP - 14;
        if (d == null) return;
        if (Recap.history().size() > 1) {
            String[] names = Recap.history().stream().map(RecapData::gameName).toArray(String[]::new);
            if (side) addRenderableWidget(new CrownChoice(20, height - 34, SIDE_W * size, "Game", index, this::pick, names));
        }
        if (d.covered()) return;
        addRenderableWidget(new CrownTabs(left, 0, List.of(new CrownTabs.Tab("Teams", "teams"), new CrownTabs.Tab("Players", "person")), tab, i -> {
            tab = i;
            scroll.toTop();
            rebuildWidgets();
        }));
        if (tab == 0) {
            int w = Math.min(120, listW - 150);
            addRenderableWidget(new CrownChoice(left + listW - w, 6, w, "Show", wholeEvent ? 0 : 1, i -> wholeEvent = i == 0, "Whole event", "This game"));
        } else {
            sortKeys(d);
        }
    }

    @Override
    public void tick() {
        if (data() == built && Recap.history().size() == builtGames) return;
        rows.clear();
        rebuildWidgets();
    }

    private void pick(int i) {
        index = i;
        rows.clear();
        scroll.toTop();
        rebuildWidgets();
    }

    private void sortKeys(RecapData d) {
        columns = new ArrayList<>();
        for (Order o : new Order[]{Order.COINS, Order.DEATHS, Order.ASSISTS, Order.KILLS}) {
            boolean used = o == Order.COINS;
            for (PlayerLine p : d.players()) used |= o.value(p) > 0;
            if (used && (columns.size() + 1) * COLUMN + 130 <= listW) columns.add(o);
        }
        if (!columns.contains(order) && order != Order.TEAM) order = Order.COINS;
        for (int i = 0; i < columns.size(); i++) addRenderableWidget(new SortKey(left + listW - 10 - (i + 1) * COLUMN, columns.get(i)));
        addRenderableWidget(new SortKey(left + listW - 10 - (columns.size() + 1) * COLUMN, Order.TEAM));
        sort(d);
    }

    private void sort(RecapData d) {
        if (d == null) return;
        sorted = new ArrayList<>(d.players());
        sorted.sort(order.by.thenComparing(Order.COINS.by));
    }

    /** A column's icon; the chosen one stands on a gold plate. */
    private final class SortKey extends CrownWidget {
        private final Order key;

        SortKey(int x, Order key) {
            super(x, 6, COLUMN - 2, 18, "Sort by " + key.label);
            this.key = key;
            setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Sort by " + key.label.toLowerCase(java.util.Locale.ROOT))));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            float a = arrive(2);
            if (order == key) Kit.plate(g, getX(), getY(), width, height, a, Kit.DIAGONAL, -1f);
            else Kit.panel(g, getX(), getY(), width, height, Ink.mix(Ink.DEEP, Ink.ROYAL, hover()), a, 3, Kit.DIAGONAL, false);
            Icon.large(g, key.icon, getX() + (width - 16) / 2f, getY() + 1, a);
            focusBrackets(g);
            handleCursor(g);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            choose();
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (!((InputWithModifiers) event).isSelection()) return false;
            playDownSound(minecraft.getSoundManager());
            choose();
            return true;
        }

        private void choose() {
            order = key;
            sort(data());
        }
    }

    // ---- painting ----

    @Override
    protected void paint(GuiGraphics g, int mouseX, int mouseY, long now) {
        RecapData d = data();
        if (width >= 440 || d == null || d.covered()) titlePlate(g, 20);
        if (d == null) {
            message(g, "No results yet", "They are kept here after each game of the event.");
            return;
        }
        if (width >= 440) side(g, d);
        if (d.covered()) {
            message(g, "Scores are hidden", d.hold() ? "Come back here once the finalists are known." : "Streamer mode covers places and coins.");
        } else if (tab == 0) {
            teams(g, d);
        } else {
            players(g, d, mouseX, mouseY);
        }
    }

    private void message(GuiGraphics g, String title, String text) {
        float a = arrive(1);
        int x = width >= 440 && data() != null ? left : 20, y = height / 2 - 20;
        Type.draw(g, Type.title(title), x, y, 2f, Ink.a(a, Ink.WHITE), Ink.shadowOn(Ink.ROYAL), Type.LEFT);
        Type.paragraph(g, Type.body(text), x, y + 24, width - x - 20, Ink.a(a, Ink.quietOn(Ink.ROYAL)), Ink.shadowOn(Ink.ROYAL), 2);
    }

    /** The game itself, and how your team did in it. */
    private void side(GuiGraphics g, RecapData d) {
        float a = arrive(1);
        Games.Game game = d.info();
        g.pose().pushMatrix();
        g.pose().translate(20, TOP);
        g.pose().scale(size, size);
        if (game != null) game.drawLogo(g, (SIDE_W - 124) / 2f, 0, 124, 76, a);
        int cx = SIDE_W / 2, y = 82;
        String when = d.num() > 0 ? "Game " + d.num() + " of " + d.of() : d.gameName();
        Type.on(g, Type.title(when), cx, y, Ink.a(a, Ink.CREAM), Ink.ROYAL, Type.CENTER);
        if (!d.map().isEmpty()) {
            Type.on(g, Type.fit("on " + d.map(), net.minecraft.network.chat.FontDescription.DEFAULT, SIDE_W), cx, y + 12, Ink.a(a, Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.CENTER);
        }
        TeamLine mine = d.covered() ? null : d.myTeam();
        int room = (height - (Recap.history().size() > 1 ? 44 : 16) - TOP) / size;
        if (mine != null && room - y >= 90) {
            Type.gold(g, Type.ordinal(d.gamePlace(mine)), cx, y + 32, 3, a, Type.CENTER);
            Type.on(g, Type.fit(mine.name(), Type.TITLE, SIDE_W), cx, y + 62, Ink.a(a, Ink.WHITE), Ink.ROYAL, Type.CENTER);
            Type.on(g, Type.body("in this game"), cx, y + 74, Ink.a(a, Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.CENTER);
        }
        g.pose().popMatrix();
    }

    private void teams(GuiGraphics g, RecapData d) {
        int n = d.teams().size();
        int pitch = Math.max(12, Math.min(30, listH / size / Math.max(1, n)));
        double max = 1;
        for (TeamLine t : d.teams()) max = Math.max(max, wholeEvent ? t.total() : t.coins());
        String mine = d.me() == null ? "" : d.me().team();
        scroll.begin(g, left - 2, TOP - 4, listW + 6, listH + 6, n * pitch * size + 2);
        g.pose().pushMatrix();
        g.pose().translate(left, TOP);
        g.pose().scale(size, size);
        ladder.draw(g, d.teams(), mine, t -> wholeEvent ? t.total() : t.coins(), max, 0, 0, listW / size, Math.min(pitch - 3, 20), pitch, 1f,
                i -> arrive(1 + i), wholeEvent);
        g.pose().popMatrix();
        scroll.end(g, arrive(2));
        if (wholeEvent) Type.on(g, Type.body("from this game"), left + listW, TOP - 12, Ink.a(arrive(2), Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.RIGHT);
    }

    private void players(GuiGraphics g, RecapData d, int mouseX, int mouseY) {
        float offset = scroll.begin(g, left - 2, TOP - 2, listW + 4, listH + 4, sorted.size() * ROW + 2);
        for (int i = 0; i < sorted.size(); i++) {
            PlayerLine p = sorted.get(i);
            float y = rows.computeIfAbsent(p.id(), k -> new Motion.Glide(480f)).to(i * ROW);
            if (y + ROW < offset - 4 || y > offset + listH + 4) continue;
            player(g, d, p, i, y, arrive(1 + Math.min(12, i)));
        }
        scroll.end(g, arrive(2));
    }

    private void player(GuiGraphics g, RecapData d, PlayerLine p, int i, float y, float a) {
        TeamLine team = d.team(p.team());
        int rgb = team == null ? Ink.ROYAL : team.rgb();
        int ink = Ink.a(a, Ink.textOn(rgb)), w = listW - Ladder.PLACE_W;
        g.pose().pushMatrix();
        g.pose().translate(left + (Motion.reduced() ? 0f : (1f - a) * 14f), TOP + y);
        int place = 1;
        if (order == Order.TEAM) place = 0;
        else for (PlayerLine o : sorted) if (order.value(o) > order.value(p)) place++;
        Icon.place(g, place, 1, -1, a, Ink.ROYAL);
        g.pose().translate(Ladder.PLACE_W, 0f);
        if (p.isMe()) Kit.strip(g, -2, -1, w + 4, ROW - 1, Ink.GOLD, a, 9);
        Kit.strip(g, 0, 0, w, ROW - 3, rgb, a, 8);
        Heads.draw(g, p.id(), p.name(), 3, 3, 8, a);
        int numbers = columns.size() * COLUMN + 10;
        Type.on(g, Type.fit(p.shownName(), Type.TITLE, w - numbers - 34), 16, 4, ink, rgb, Type.LEFT);
        if (team != null) team.emblem(g, w - numbers - COLUMN / 2f - 5, 3, 9, a);
        for (int c = 0; c < columns.size(); c++) {
            Type.on(g, Type.title(Type.number(columns.get(c).value(p))), w - 10 - (c + 0.5f) * COLUMN - 1, 4, ink, rgb, Type.CENTER);
        }
        g.pose().popMatrix();
    }

    // ---- input ----

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY) || scroll.wheel(mouseX, mouseY, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return scroll.press(event.x(), event.y()) || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return scroll.drag(event.y()) || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        scroll.release();
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (Recap.key.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }
}
