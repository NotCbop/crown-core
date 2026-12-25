package com.github.NGoedix.videoplayer.tab;

import com.github.NGoedix.videoplayer.state.CrownState;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.util.Util;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** What only the game's own list knows: who is here without a team, and everybody's connection. */
final class Crowd {

    record Guest(UUID id, String name, boolean staff) {}

    /** Entries that are not account names are decoration some plugins put in the list. */
    private static final Pattern ACCOUNT = Pattern.compile("\\w{2,16}");
    private static final long REFRESH_MS = 500;

    private List<Guest> guests = List.of();
    private long readAt;
    /** Pretend people for the demo scenes, null on a server. */
    private List<Guest> demoGuests;
    private Map<UUID, Integer> demoPing = Map.of();

    void demo(List<Guest> people, Map<UUID, Integer> ping) {
        demoGuests = people;
        demoPing = ping;
        readAt = 0;
    }

    /** Staff first, then by name. */
    List<Guest> guests() {
        long now = Util.getMillis();
        if (readAt != 0 && now - readAt < REFRESH_MS) return guests;
        readAt = now;
        return guests = demoGuests != null ? demoGuests : read();
    }

    private static List<Guest> read() {
        List<Guest> out = new ArrayList<>();
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) return out;
        for (PlayerInfo info : connection.getListedOnlinePlayers()) {
            GameProfile profile = info.getProfile();
            CrownState.Player p = CrownState.player(profile.id());
            if (p == null) p = CrownState.playerByName(profile.name());
            if (p != null && CrownState.team(p.team()) != null) continue;
            if (!ACCOUNT.matcher(profile.name()).matches()) continue;
            PlayerTeam team = info.getTeam();
            out.add(new Guest(profile.id(), profile.name(), team != null && team.getName().equalsIgnoreCase("admin")));
        }
        out.sort(Comparator.comparing((Guest a) -> !a.staff()).thenComparing(Guest::name, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    /** Bars 1..5 the way the game counts them, 0 when the player is not connected. */
    int bars(UUID id) {
        int ms;
        if (demoGuests != null) {
            ms = demoPing.getOrDefault(id, -1);
        } else {
            var connection = Minecraft.getInstance().getConnection();
            PlayerInfo info = connection == null ? null : connection.getPlayerInfo(id);
            ms = info == null ? -1 : info.getLatency();
        }
        if (ms < 0) return 0;
        return ms < 150 ? 5 : ms < 300 ? 4 : ms < 600 ? 3 : ms < 1000 ? 2 : 1;
    }
}
