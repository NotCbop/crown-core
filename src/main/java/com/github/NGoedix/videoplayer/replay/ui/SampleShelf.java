package com.github.NGoedix.videoplayer.replay.ui;

import com.github.NGoedix.videoplayer.replay.format.ReplayHeader;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Actor;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.TeamInfo;
import com.github.NGoedix.videoplayer.replay.format.ReplayStore;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Made-up replays for looking at the list without having played; watching one shows the sample replay. */
final class SampleShelf {

    private static final String[] NAMES = {"Mapleleaf", "Tinfoil", "Quillfish", "Bramble", "Osprey", "Pancake", "Nightjar", "Saltbox",
            "Kestrel9", "Marlow", "Juniper_", "Ottergeist", "Fennel", "Cobblepot", "Wrenfield", "Plumtart", "Halibut", "Sprocket",
            "TheLongestName16", "Dandelion", "Biscotti", "Foxglove", "Rutabaga", "Moonpie", "Gravel", "Thistle", "Pickles", "Noodle",
            "Corvid", "Teacup", "Larkspur", "Muffin", "Acorn", "Driftwood", "Papaya", "Snowcap", "Hazelnut", "Lantern", "Gizmo", "Clover"};

    private SampleShelf() {}

    static List<ReplayStore.Entry> create() {
        List<ReplayStore.Entry> out = new ArrayList<>();
        out.add(entry("skb", "Floating Orchard", 1, 21, 40, 742, 3, 4, 2, true, 24));
        out.add(entry("bb", "Marketplace", 1, 21, 22, 868, 3, 3, 1, false, 19));
        out.add(entry("tgttos", "", 1, 21, 4, 655, 3, 2, 7, false, 17));
        out.add(entry("ar", "Coral Coast", 1, 20, 47, 538, 3, 1, 4, false, 12));
        out.add(entry("sg", "Old Harbour", 8, 21, 55, 1124, 2, 8, 3, true, 41));
        out.add(entry("sot", "Vault of Echoes", 8, 21, 20, 1290, 2, 7, 10, false, 52));
        out.add(entry("hitw", "", 8, 20, 58, 421, 2, 6, 5, false, 9));
        out.add(entry("md", "Boiler Room", 41, 20, 31, 803, 1, 5, 6, false, 22));
        out.add(entry("db", "The Dome", 41, 22, 6, 397, 1, 9, 1, true, 8));
        out.add(entry("gr", "", 400, 19, 48, 944, 0, 0, 0, false, 15));
        return out;
    }

    private static ReplayStore.Entry entry(String game, String map, int daysAgo, int hour, int minute, int seconds, int event, int number,
                                           int place, boolean starred, int megabytes) {
        ReplayHeader h = new ReplayHeader();
        h.game = game;
        h.gameName = Games.name(game);
        h.event = event == 0 ? "" : "Crown Championship " + event;
        h.number = number;
        h.of = number == 9 ? 9 : 8;
        h.map = map;
        h.startedAt = LocalDate.now().minusDays(daysAgo).atTime(LocalTime.of(hour, minute)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        h.ticks = seconds * 20;
        h.myPlace = place;
        h.starred = starred;
        int seed = game.hashCode() & 0xFFFF, rank = 0;
        List<Teams.Look> looks = new ArrayList<>();
        Teams.all().forEach(looks::add);
        for (Teams.Look look : looks) {
            // Everybody's place is shuffled per game, with the sample player's team (red) where the ticket says it was.
            int at = (rank * 7 + seed) % 10 + 1, red = seed % 10 + 1;
            if (place > 0) at = look.id().equals("red") ? place : at == place ? red : at;
            h.teams.add(new TeamInfo(look.id(), look.name(), look.rgb(), 1000 - at * 60L, place == 0 ? 0 : at));
            rank++;
        }
        for (int i = 0; i < NAMES.length; i++) {
            Teams.Look look = looks.get(i / 4);
            UUID id = UUID.nameUUIDFromBytes(("crown sample " + i).getBytes(StandardCharsets.UTF_8));
            h.actors.add(new Actor(i, id, NAMES[i], look.id(), look.rgb()));
        }
        h.self = h.actors.get(0).id();
        return new ReplayStore.Entry(Path.of("sample-" + game), h, (long) megabytes << 20);
    }
}
