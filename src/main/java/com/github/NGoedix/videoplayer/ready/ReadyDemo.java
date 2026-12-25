package com.github.NGoedix.videoplayer.ready;

import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import net.minecraft.client.Minecraft;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The page with made-up facts, run through the real rules. */
final class ReadyDemo {

    /** What the page shows instead of this computer. */
    record Pretend(Report report, Map<UUID, Boolean> team) {}

    private static final String LINK = "https://modrinth.com/mod/crown-core";
    private static final long GB = 1L << 30;

    private ReadyDemo() {}

    static void register() {
        Scenes.add("ready.ok", "Ready check, all well", () -> open(good(), 3));
        Scenes.add("ready.notes", "Ready check, ready with a remark", () -> open(remarks(), 2));
        Scenes.add("ready.problems", "Ready check, things to fix", () -> open(bad(), 2));
    }

    private static void open(Report report, int answered) {
        Demo.start("");
        Map<UUID, Boolean> team = new HashMap<>();
        for (CrownState.Player p : CrownState.members("blue")) {
            if (team.size() == answered) break;
            team.put(p.id(), !p.isMe() || report.ready());
        }
        Minecraft.getInstance().setScreen(new ReadyScreen(null, new Pretend(report, team)));
    }

    private static Report good() {
        return new Report(List.of(
                Checks.version("2.0.0", "2.0.0", LINK),
                Checks.pack(new PackCheck.Result(PackCheck.State.LOADED, List.of()), true),
                Checks.mods(List.of()),
                Checks.screen(false, false),
                Checks.speed(143, 12, 4096),
                Checks.connection(48),
                Checks.keys(List.of()),
                Checks.replays(true, 212 * GB)), 48);
    }

    private static Report remarks() {
        return new Report(List.of(
                Checks.version("2.0.0", "2.0.0", LINK),
                Checks.pack(new PackCheck.Result(PackCheck.State.LOADED, List.of()), true),
                Checks.mods(List.of()),
                Checks.screen(true, false),
                Checks.speed(143, 12, 4096),
                Checks.connection(48),
                Checks.keys(List.of()),
                Checks.replays(true, 212 * GB)), 48);
    }

    private static Report bad() {
        return new Report(List.of(
                Checks.version("1.9.4", "2.0.0", LINK),
                Checks.pack(new PackCheck.Result(PackCheck.State.LOADED,
                        List.of(new PackCheck.Cover("Faithful 32x", PackCheck.Area.LETTERING))), true),
                Checks.mods(List.of(new Flagged("Auto Totem", "It swaps totems for you.", "remove"))),
                Checks.screen(false, false),
                Checks.speed(38, 24, 4096),
                Checks.connection(231),
                Checks.keys(List.of(new Checks.Clash("Right Arrow", "Watch the next player", "Zoom in"))),
                Checks.replays(true, 212 * GB)), 231);
    }
}
