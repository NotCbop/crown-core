package com.github.NGoedix.videoplayer.profile;

import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.state.Teams;
import com.github.NGoedix.videoplayer.web.Dodgebolt;
import com.github.NGoedix.videoplayer.web.EventInfo;
import com.github.NGoedix.videoplayer.web.PlayerProfile;
import com.github.NGoedix.videoplayer.web.PlayerProfile.Badge;
import com.github.NGoedix.videoplayer.web.PlayerProfile.GameAverage;
import com.github.NGoedix.videoplayer.web.PlayerProfile.HistoryEntry;
import com.github.NGoedix.videoplayer.web.Tier;
import net.minecraft.client.Minecraft;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Made-up careers for the demo scenes, shaped so that every part of the album has something to show. */
final class AlbumDemo {

    /** @param stuck stickers that are in the album already; the other earned ones get stuck in */
    record Shelf(Career career, Career you, boolean own, Set<String> stuck) {}

    private static final String[] GAMES = {"skb", "ar", "sg", "bm", "md", "gr", "bb", "tgttos", "hitw", "pkt"};

    private AlbumDemo() {}

    static void register() {
        Scenes.add("profile.mine", "Your sticker album", () -> show(true));
        Scenes.add("profile.other", "Another player's album", () -> show(false));
        Scenes.add("profile.new", "The album of a newcomer", AlbumDemo::showNewcomer);
    }

    private static void show(boolean own) {
        Minecraft mc = Minecraft.getInstance();
        UUID id = mc.getUser().getProfileId();
        var career = new Career(regular(id, mc.getUser().getName()), null,
                own ? new Career.Deeds(3, 0, 1) : null);
        if (own) {
            Set<String> old = career.earned();
            old.removeAll(Set.of("podium", "kills_10", "coins_3000", "events_10", "wipe", "game_md"));
            mc.setScreen(new AlbumScreen(mc.screen, id, mc.getUser().getName(), new Shelf(career, null, true, old)));
            return;
        }
        UUID other = new UUID(77, 5);
        var theirs = new Career(veteran(other), null, null);
        mc.setScreen(new AlbumScreen(mc.screen, other, "LongestNameEver_", new Shelf(theirs, career, false, Set.of())));
    }

    private static void showNewcomer() {
        Minecraft mc = Minecraft.getInstance();
        UUID id = mc.getUser().getProfileId();
        PlayerProfile none = new PlayerProfile("", id, mc.getUser().getName(), false, true, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false, 0,
                List.of(), List.of(), List.of(), 0, Tier.UNRANKED, 0, 0, 0, List.of(), List.of());
        mc.setScreen(new AlbumScreen(mc.screen, id, mc.getUser().getName(), new Shelf(
                new Career(none, null, Career.Deeds.NONE), null, true, Set.of())));
    }

    private static PlayerProfile regular(UUID id, String name) {
        int[] places = {34, 29, 31, 18, 22, 9, 12, 7, 3, 11};
        String[] teams = {"green", "lime", "pink", "blue", "blue", "yellow", "red", "aqua", "purple", "blue"};
        return career(id, name, places, teams, 1, 8, 61.7, Tier.A, 24, new double[]{1.42, 1.18, 1.10, 1.02, 1.21, 0.97, 0.88, 0.80, 0.74, 1.31}, List.of());
    }

    private static PlayerProfile veteran(UUID id) {
        int[] places = {14, 6, 9, 4, 2, 1, 5, 1, 3, 2, 8, 1};
        String[] teams = {"red", "orange", "red", "cyan", "aqua", "lime", "lime", "purple", "yellow", "pink", "green", "orange"};
        return career(id, "LongestNameEver_", places, teams, 5, 7, 87.4, Tier.S_PLUS, 1, new double[]{1.31, 1.52, 1.44, 1.38, 1.27, 1.22, 1.35, 1.05, 1.4, 1.11},
                List.of(new Badge("event_mvp", "Event MVP", "", 0xFBBF24)));
    }

    private static PlayerProfile career(UUID id, String name, int[] places, String[] teams, int wonA, int wonB, double score, Tier tier, int rank,
                                        double[] strengths, List<Badge> badges) {
        List<HistoryEntry> history = new ArrayList<>();
        int coins = 0, kills = 0, deaths = 0, wins = 0, best = 99;
        for (int i = 0; i < places.length; i++) {
            Teams.Look team = Teams.look(teams[i]);
            boolean champion = i == wonA || i == wonB;
            boolean winter = i == places.length - 1;
            EventInfo event = event(i + 3, winter, champion ? team : null);
            int earned = 3260 - places[i] * 58, k = Math.max(1, 14 - places[i] / 3), d = 6 + places[i] / 8;
            history.addFirst(new HistoryEntry(event, team.id(), team.name(), team.rgb(), earned, places[i], 40, k, d, champion ? 1 : 1 + places[i] / 5, champion));
            coins += earned;
            kills += k;
            deaths += d;
            wins += champion ? 1 : 0;
            best = Math.min(best, places[i]);
        }
        List<GameAverage> games = new ArrayList<>();
        for (int i = 0; i < GAMES.length; i++)
            games.add(new GameAverage(GAMES[i], 2 + i % 4, 240 * strengths[i], strengths[i], (int) (330 * strengths[i]), history.get(i).event()));
        games.sort((a, b) -> Double.compare(b.strength(), a.strength()));
        int n = places.length;
        return new PlayerProfile("demo-" + name, id, name, false, false, n, n, n * 8, best, wins, coins, coins / (double) n, kills, deaths,
                kills / (double) deaths, true, 27.5, games, history, List.of(), score, tier, rank, 212, rank, badges, List.of());
    }

    private static EventInfo event(int number, boolean winter, Teams.Look champion) {
        LocalDate date = LocalDate.of(2025, 11, 22).plusDays(number * 28L);
        Dodgebolt last = champion == null ? null : new Dodgebolt(champion.id(), champion.name(), 3, "none", "Nobody", 1);
        return new EventInfo("demo-" + number, "Crown Championship " + number + (winter ? ": Christmas Carnage" : ""), date,
                date.getMonth().getDisplayName(TextStyle.FULL, Locale.ROOT) + " " + date.getDayOfMonth() + ", " + date.getYear(),
                "Season 2", true, false, winter ? "christmas" : "", List.of(GAMES), last, true, true);
    }
}
