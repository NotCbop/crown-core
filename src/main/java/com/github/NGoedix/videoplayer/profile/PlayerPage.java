package com.github.NGoedix.videoplayer.profile;

import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.Teams;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import com.github.NGoedix.videoplayer.web.PlayerProfile;
import com.github.NGoedix.videoplayer.web.PlayerProfile.HistoryEntry;
import com.github.NGoedix.videoplayer.web.Tier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The first page: who this is, in the colours of the team they played for last. */
final class PlayerPage extends Page {

    private static final int TEXT_X = 88, TEXT_W = 102, HEADS_X = 16, HEADS_Y = 177, HEADS_TITLE = HEADS_Y - 19, HEAD_STEP = 17, HEADS = 10, FACT_STEP = 11;

    private record Fact(String icon, String text) {}

    private Career shown;
    private List<Fact> facts = List.of();
    private List<HistoryEntry> worn = List.of();

    PlayerPage(Album album) {
        super(album);
    }

    @Override
    String title() {
        String known = album.career == null ? "" : album.career.profile.name();
        return !known.isEmpty() ? StreamerMode.shown(known) : album.name == null ? "Somebody" : StreamerMode.shown(album.name);
    }

    private int team() {
        String id = album.career == null ? "" : album.career.lastTeam();
        return id.isEmpty() ? Ink.ROYAL : Teams.look(id).rgb();
    }

    @Override
    int paper() {
        return Ink.dark(team(), 0.44f);
    }

    @Override
    void paint(GuiGraphics g, float mx, float my, long now) {
        if (shown != album.career) read();
        heading(g, "");
        portrait(g);
        if (!album.career.profile.known()) {
            newcomer(g);
            return;
        }
        float count = Motion.out(Motion.progress(now, album.since, 250, 900));
        int y = score(g, count);
        for (int i = 0; i < facts.size(); i++) {
            Fact f = facts.get(i);
            Icon.draw(g, f.icon, TEXT_X, y + i * FACT_STEP - 1, 1f);
            Type.on(g, Type.fit(f.text, FontDescription.DEFAULT, TEXT_W - 13), TEXT_X + 13, y + i * FACT_STEP,
                    Ink.solid(Ink.CREAM), paper(), Type.LEFT);
        }
        teams(g);
    }

    private void read() {
        shown = album.career;
        PlayerProfile p = shown.profile;
        List<Fact> list = new ArrayList<>();
        list.add(new Fact("flag", Type.count(p.events(), p.mini() ? "mini played" : "event played", p.mini() ? "minis played" : "events played")));
        if (p.wins() > 0) list.add(new Fact("bow", Type.count(p.wins(), "final won", "finals won")));
        if (p.bestPlace() > 0) list.add(new Fact("medal", "Best finish " + Type.ordinal(p.bestPlace())));
        list.add(new Fact("coin", Type.count(p.coins(), "coin", "coins")));
        if (p.tracksKills()) list.add(new Fact("kills", kills(p)));
        list.add(new Fact("star", album.count() + " of " + album.total() + " stickers"));
        facts = list;
        List<HistoryEntry> teams = shown.events.stream().filter(h -> !h.team().isEmpty()).toList();
        worn = teams.subList(Math.max(0, teams.size() - HEADS), teams.size());
    }

    /** With the ratio while there is room for it. */
    private static String kills(PlayerProfile p) {
        String kills = Type.count(p.kills(), "kill", "kills"), both = kills + ", " + String.format(Locale.ROOT, "%.2f", p.kd()) + " K/D";
        return Type.width(Type.body(both)) <= TEXT_W - 13 ? both : kills;
    }

    private void portrait(GuiGraphics g) {
        Kit.panel(g, 13, 36, 62, 92, team(), 1f, 5, Kit.DIAGONAL, true);
        PlayerProfile p = album.career.profile;
        SkinDoll.draw(g, p.uuid() != null ? p.uuid() : album.id, title(), 20, 26, 3);
        String last = album.career.lastTeam();
        if (!last.isEmpty()) Teams.emblem(g, last, album.career.profile.history().getFirst().event().theme(), 56, 108, 24, false, 1f);
    }

    /** The one big number; coins for somebody without a Bar Score. Returns where the facts start. */
    private int score(GuiGraphics g, float count) {
        PlayerProfile p = album.career.profile;
        boolean ranked = p.tier() != Tier.UNRANKED && !p.mini();
        String big = ranked ? String.format(Locale.ROOT, "%.1f", p.barScore() * count) : Type.number(Math.round(p.average() * count));
        Type.gold(g, big, TEXT_X, 24, 3, 1f, Type.LEFT);
        if (!ranked) {
            Type.on(g, Type.body(p.mini() ? "coins in a mini" : "coins an event"), TEXT_X, 53, Ink.solid(Ink.quietOn(paper())), paper(), Type.LEFT);
            return 70;
        }
        tier(g, p.tier());
        Component rank = Type.title("Bar Score, " + Type.ordinal(p.rank()) + " of " + p.rankOf());
        if (Type.width(rank) > TEXT_W) rank = Type.title("Bar Score, " + Type.ordinal(p.rank()));
        Type.on(g, rank, TEXT_X, 53, Ink.solid(Ink.quietOn(paper())), paper(), Type.LEFT);
        Kit.gauge(g, TEXT_X, 65, TEXT_W, 6, (float) p.barScore() / 100f * count, p.tier().rgb, paper(), 1f);
        PlayerProfile you = album.you == null ? null : album.you.profile;
        if (you == null || you.tier() == Tier.UNRANKED) return 78;
        int at = TEXT_X + 1 + Math.round(Math.min(1f, (float) you.barScore() / 100f) * (TEXT_W - 2));
        Kit.diamond(g, at - 4, 63, 9, 1f);
        Type.on(g, Type.title("You"), Math.max(TEXT_X + 9, Math.min(at, TEXT_X + TEXT_W - 9)), 74, Ink.solid(Ink.CREAM), paper(), Type.CENTER);
        return 85;
    }

    private void tier(GuiGraphics g, Tier tier) {
        var letter = Type.title(tier.letter);
        int w = Type.width(letter) * 2 + 9, x = TEXT_X + TEXT_W - w, line = Ink.solid(Ink.dark(tier.rgb, 0.70f));
        Kit.cut(g, x, 23, w, 24, 4, Kit.DIAGONAL, line, line);
        Kit.cut(g, x + 1, 24, w - 2, 22, 3, Kit.DIAGONAL, Ink.solid(Ink.light(tier.rgb, 0.25f)), Ink.solid(tier.rgb));
        Type.draw(g, letter, x + 5, 28, 2f, Ink.solid(Ink.dark(tier.rgb, 0.72f)), Ink.light(tier.rgb, 0.55f), Type.LEFT);
    }

    private void teams(GuiGraphics g) {
        if (worn.isEmpty()) return;
        Type.on(g, Type.body(album.career.teams == 1 ? "Always on the same team" : album.own ? "Your teams, oldest first" : "Their teams, oldest first"), HEADS_X, HEADS_TITLE,
                Ink.solid(Ink.quietOn(paper())), paper(), Type.LEFT);
        Kit.well(g, 12, HEADS_Y - 3, W - 24, 23, paper(), 1f);
        for (int i = 0; i < worn.size(); i++) {
            HistoryEntry h = worn.get(i);
            Teams.emblem(g, h.team(), h.event().theme(), HEADS_X + i * HEAD_STEP, HEADS_Y, 16, false, 1f);
            if (h.champion()) Icon.draw(g, "crown", HEADS_X + i * HEAD_STEP + 4, HEADS_Y - 8, 1f);
        }
    }

    private void newcomer(GuiGraphics g) {
        String text = album.own ? "Nothing here yet. Play your first event and your score, best finish, coins and kills go on this page."
                : "No events here yet. Maybe the name is spelled differently on the Crown website?";
        Type.paragraph(g, Type.body(text), TEXT_X, 40, TEXT_W, Ink.solid(Ink.CREAM), Ink.shadowOn(paper()), 2);
        if (!album.own) return;
        Type.on(g, Type.body("Your teams will line up here"), HEADS_X, HEADS_TITLE, Ink.solid(Ink.quietOn(paper())), paper(), Type.LEFT);
        Kit.well(g, 12, HEADS_Y - 3, W - 24, 23, paper(), 1f);
        int i = 0;
        for (Teams.Look team : Teams.all()) Teams.emblem(g, team.id(), "", HEADS_X + i++ * HEAD_STEP, HEADS_Y, 16, true, 0.6f);
    }

    @Override
    Tip tip(float mx, float my) {
        if (!in(mx, my, HEADS_X, HEADS_Y - 6, worn.size() * HEAD_STEP, 24)) return null;
        int i = (int) ((mx - HEADS_X) / HEAD_STEP);
        HistoryEntry h = worn.get(i);
        return Tip.of(h.teamName(), h.event().name() + (h.champion() ? ".\nWon the final" : ""),
                new Tip.Spot(HEADS_X + i * HEAD_STEP, HEADS_Y - 8, 16, 26, false));
    }
}
