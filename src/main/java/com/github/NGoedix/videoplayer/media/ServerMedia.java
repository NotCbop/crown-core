package com.github.NGoedix.videoplayer.media;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.client.CrownServer;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.loading.LoadingScreen;
import com.github.NGoedix.videoplayer.recap.Recap;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.Window;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.CompletableFuture;

/**
 * Pictures the event shows on everybody's screen: reveals, sponsors, winners. Driven by {@code media} messages from the
 * plugin's {@code /crown media}: {@code part} (a piece of a file), {@code preload}, {@code show} and {@code hide}.
 * One picture at a time, the rest wait in line. It only draws, so it never takes a key or a click.
 */
public final class ServerMedia {

    private static final int MAX_WAITING = 8;
    /** A picture that is not ready this long after its turn came is skipped. */
    private static final long PATIENCE_MS = 25_000;

    /** A picture in line. Only the first one is unpacked, so a long line costs no memory. */
    private static final class Waiting {
        final MediaRequest request;
        final CompletableFuture<byte[]> file;
        CompletableFuture<Picture> picture;
        long turnAt;

        Waiting(MediaRequest request, CompletableFuture<byte[]> file) {
            this.request = request;
            this.file = file;
        }
    }

    private static final MediaLibrary LIBRARY = new MediaLibrary();
    private static final Deque<Waiting> LINE = new ArrayDeque<>();
    private static MediaView view;

    private ServerMedia() {}

    public static void register() {
        CrownState.listen(new CrownState.Listener() {
            @Override
            public void onShot(String topic, JsonObject data) {
                if (topic.equals("media") && CrownServer.isPresent()) accept(data);
            }

            @Override
            public void onClear() {
                drop();
                LIBRARY.forget();
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> step());
        // A phase of its own, after every other piece of the HUD.
        Identifier last = Draw.id("media");
        HudRenderCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, last);
        HudRenderCallback.EVENT.register(last, (g, delta) -> render(g));
        MediaScenes.register();
    }

    /** One message from the server. Client thread. */
    static void accept(JsonObject o) {
        if (!CrownConfig.serverMedia.get()) return;
        switch (MediaRequest.text(o, "action")) {
            case "part" -> LIBRARY.part(o);
            case "preload" -> {
                String url = MediaRequest.text(o, "url");
                if (MediaFetch.allowed(url)) watch(LIBRARY.bytes("", url));
            }
            case "show" -> {
                MediaRequest request = MediaRequest.read(o);
                if (request == null || LINE.size() >= MAX_WAITING) return;
                LINE.addLast(new Waiting(request, watch(LIBRARY.bytes(request.id(), request.url()))));
            }
            case "hide" -> hide();
            default -> {}
        }
    }

    /** Sends everything away, the visible picture with its usual exit. */
    static void hide() {
        LINE.clear();
        if (view != null) view.leave(Motion.now());
    }

    /** Whether the picture on show lies over this part of the screen (GUI px), so that the HUD can make room. */
    public static boolean covers(float x, float y, float w, float h) {
        return view != null && view.covers(Motion.now(), x, y, w, h);
    }

    private static void drop() {
        LINE.clear();
        if (view != null) view.close();
        view = null;
    }

    private static CompletableFuture<byte[]> watch(CompletableFuture<byte[]> file) {
        file.exceptionally(e -> {
            Reference.LOGGER.warn("Could not get a picture for the event: {}", reason(e));
            return null;
        });
        return file;
    }

    /** Moves the line on: ends what is over, unpacks the next one and starts it as soon as the screen is free. */
    private static void step() {
        if (view == null && LINE.isEmpty()) return;
        long now = Motion.now();
        if (!CrownConfig.serverMedia.get()) hide();
        if (view != null) {
            if (LoadingScreen.isShowing()) view.leave(now);
            if (view.over(now)) {
                view.close();
                view = null;
            }
        }
        Waiting next = LINE.peekFirst();
        if (next == null) return;
        if (next.picture == null) next.picture = unpack(next);
        if (view != null || LoadingScreen.isShowing() || Recap.playing()) return;
        if (next.turnAt == 0) next.turnAt = now;
        if (next.picture.isDone()) {
            LINE.removeFirst();
            start(next, now);
        } else if (now - next.turnAt > PATIENCE_MS) {
            LINE.removeFirst();
        }
    }

    private static CompletableFuture<Picture> unpack(Waiting next) {
        Window window = Minecraft.getInstance().getWindow();
        MediaPlace room = MediaPlace.room(next.request, window.getGuiScaledWidth(), window.getGuiScaledHeight());
        float scale = window.getGuiScale();
        return next.file.thenApplyAsync(file ->
                MediaLibrary.io(() -> PictureDecoder.decode(file, room.w(), room.h(), scale)), LIBRARY.worker());
    }

    private static void start(Waiting next, long now) {
        try {
            view = new MediaView(next.request, next.picture.join(), now);
        } catch (RuntimeException e) {
            if (!next.file.isCompletedExceptionally()) {
                Reference.LOGGER.warn("Could not show a picture from the event: {}", reason(e));
            }
        }
    }

    private static String reason(Throwable e) {
        while (e.getCause() != null) e = e.getCause();
        return e.getMessage() == null ? e.toString() : e.getMessage();
    }

    private static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (view == null || mc.player == null || mc.options.hideGui) return;
        try {
            view.render(g, Motion.now());
        } catch (RuntimeException e) {
            Reference.LOGGER.error("A picture from the event failed and was taken down", e);
            // Not execute(), which would run at once: this frame may still paint the texture.
            mc.schedule(ServerMedia::drop);
        }
    }
}
