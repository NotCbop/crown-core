package com.github.NGoedix.videoplayer.replay.ui;

import com.github.NGoedix.videoplayer.client.Pages;
import com.github.NGoedix.videoplayer.hud.Notices;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.replay.format.Replay;
import com.github.NGoedix.videoplayer.replay.format.ReplayStore;
import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import com.github.NGoedix.videoplayer.replay.record.Recorder;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;

import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** The list of recorded games and the player's controls. */
public final class Replays {

    private Replays() {}

    public static void register() {
        Pages.add("replays", "Replays", "Every game you played, from any angle.", "camera", true, ReplaysScreen::new);
        Scenes.add("replays", "Replay list", () -> Minecraft.getInstance().setScreen(new ReplaysScreen(null, SampleShelf.create())));
        Scenes.add("replays.empty", "Replay list with nothing in it", () -> Minecraft.getInstance().setScreen(new ReplaysScreen(null, List.of())));
        OpeningPage.register();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!ReplayPlayer.active() || mc.screen != null) return;
            mc.setScreen(new ReplayDesk(ReplayPlayer.get()));
            OpeningPage.done();
        });
        Recorder.onSaved(Replays::saved);
    }

    private static void saved(Path file) {
        ReplayStore.disk().execute(() -> {
            try {
                Notices.push("camera", "Replay saved", Words.name(Replay.readHeader(file)));
            } catch (IOException e) {
                Notices.push("camera", "Replay saved", "Find it under Replays");
            }
        });
    }

    // ---- opening ----

    /** From the title screen, or after leaving: the controls lead back to the list. */
    static void open(ReplayStore.Entry entry) {
        OpeningPage.about(entry.header());
        ReplayPlayer.open(entry.path()).whenComplete((done, error) -> failed(entry, error));
    }

    static void leaveAndOpen(ReplayStore.Entry entry) {
        Minecraft mc = Minecraft.getInstance();
        mc.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
        Screen outside = mc.screen;
        mc.setScreen(new ReplaysScreen(outside));
        open(entry);
    }

    /** In the arena the player stands in, without leaving the server. */
    static CompletableFuture<Void> openHere(ReplayStore.Entry entry) {
        Minecraft mc = Minecraft.getInstance();
        return ReplayStore.open(entry).thenAcceptAsync(replay -> {
            // Went back while the file was being read.
            if (!(mc.screen instanceof LeaveToWatch)) throw new CancellationException();
            if (!ReplayPlayer.canPlayHere(entry.header())) throw new IllegalStateException("You are not in that arena any more.");
            ReplayPlayer.openHere(replay);
            mc.setScreen(null);
        }, mc).whenComplete((done, error) -> failed(entry, error));
    }

    private static void failed(ReplayStore.Entry entry, Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        if (cause == null || cause instanceof CancellationException) return;
        // The message of a missing or locked file is its whole path, which is nobody's business on a stream.
        boolean unreachable = cause instanceof FileSystemException || cause.getCause() instanceof FileSystemException;
        String why = unreachable ? "The file is gone or locked." : cause instanceof IOException || cause instanceof IllegalStateException ? cause.getMessage() : null;
        Notices.push("warning", Words.name(entry.header()) + " did not open", why == null ? "The file may be damaged." : why);
    }
}
