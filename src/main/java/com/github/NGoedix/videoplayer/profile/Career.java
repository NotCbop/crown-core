package com.github.NGoedix.videoplayer.profile;

import com.github.NGoedix.videoplayer.web.Dodgebolt;
import com.github.NGoedix.videoplayer.web.EventInfo;
import com.github.NGoedix.videoplayer.web.PlayerProfile;
import com.github.NGoedix.videoplayer.web.PlayerProfile.HistoryEntry;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** What the stickers and pages ask of a player's history, worked out once when the data arrives. */
final class Career {

    final PlayerProfile profile;
    /** Everything played, oldest first. */
    final List<HistoryEntry> events;
    /** The ones that count: no exhibitions, and only where a place was given. */
    final List<HistoryEntry> ranked;
    final int teams;
    final int sameTeam;
    final int topTenRun;
    final int climb;

    Career(PlayerProfile profile) {
        this.profile = profile;
        events = profile.history().reversed();
        ranked = events.stream().filter(h -> h.place() > 0 && (profile.mini() || h.event().canon())).toList();
        Map<String, Integer> worn = new HashMap<>();
        for (HistoryEntry h : events) if (!h.team().isEmpty()) worn.merge(h.team(), 1, Integer::sum);
        teams = worn.size();
        sameTeam = worn.values().stream().mapToInt(i -> i).max().orElse(0);
        int run = 0, longest = 0, up = 0;
        for (int i = 0; i < ranked.size(); i++) {
            int place = ranked.get(i).place();
            run = place <= 10 ? run + 1 : 0;
            longest = Math.max(longest, run);
            if (i > 0) up = Math.max(up, ranked.get(i - 1).place() - place);
        }
        topTenRun = longest;
        climb = up;
    }

    /** The highest value of one event. */
    int most(ToIntFunction<HistoryEntry> of) {
        return ranked.stream().mapToInt(of).max().orElse(0);
    }

    /** The first counted event that matches, null without one. */
    HistoryEntry first(Predicate<HistoryEntry> match) {
        for (HistoryEntry h : ranked) if (match.test(h)) return h;
        return null;
    }

    static boolean finalist(HistoryEntry h) {
        Dodgebolt d = h.event().dodgebolt();
        return h.champion() || d != null && !h.team().isEmpty() && (h.team().equals(d.first()) || h.team().equals(d.second()));
    }

    /** The team they played for last, "" when unknown. */
    String lastTeam() {
        for (HistoryEntry h : profile.history()) if (!h.team().isEmpty()) return h.team();
        return "";
    }

    /** This player's result in an event, null when they were not there. */
    HistoryEntry at(EventInfo event) {
        for (HistoryEntry h : events) if (h.event().id().equals(event.id())) return h;
        return null;
    }

    PlayerProfile.GameAverage game(String id) {
        for (PlayerProfile.GameAverage a : profile.games()) if (a.game().equals(id)) return a;
        return null;
    }

    /** Ids of every sticker they have. */
    Set<String> earned() {
        Set<String> ids = new HashSet<>();
        for (Sticker s : Sticker.ALL) if (s.has(this)) ids.add(s.id());
        return ids;
    }
}
