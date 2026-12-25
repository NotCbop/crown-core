package com.github.NGoedix.videoplayer.records;

import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.Minecraft;

/** Demo scenes; all of them work on {@link SampleShelf} and never touch the player's file. */
final class RecordScenes {

    private RecordScenes() {}

    static void register() {
        Scenes.add("records", "My records", () -> open(SampleShelf.create()));
        Scenes.add("records.empty", "My records, nothing yet", () -> open(new Shelf()));
        Scenes.add("records.game", "My records in Sky Battle", () -> {
            Shelf sample = SampleShelf.create();
            Minecraft.getInstance().setScreen(new GameRecordsScreen(new RecordsScreen(null, sample), sample, Games.of("skb")));
        });
        Scenes.add("records.mark", "A best falls during a game", () -> {
            Demo.start("skb");
            PersonalBests.mark("10 kills");
        });
        Scenes.add("records.new", "Two new bests after a game", RecordScenes::celebrate);
    }

    private static void open(Shelf shelf) {
        Minecraft.getInstance().setScreen(new RecordsScreen(null, shelf));
    }

    private static void celebrate() {
        Demo.start("skb");
        PersonalBests.dropNews();
        PersonalBests.report("skb", Wording.KILLS, "Most kills", 12, Kind.COUNT);
        PersonalBests.report("skb", Wording.COINS, "Most coins", 604, Kind.COUNT);
        PersonalBests.celebrate();
    }
}
