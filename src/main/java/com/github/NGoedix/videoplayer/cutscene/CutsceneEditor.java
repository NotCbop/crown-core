package com.github.NGoedix.videoplayer.cutscene;

import com.github.NGoedix.videoplayer.Reference;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.Optional;

/**
 * The client half of the cutscene editor ({@code cutscenes/editor.sk} on the server). The server owns the scene and
 * plays it; this only shows what it says and sends back what the mouse does, so there is nothing to keep in sync.
 * <ul>
 *   <li>in: {@link CutsceneMessage} with {@code k} = {@code scene} (everything on the timeline), {@code at} (the
 *       playhead) or {@code close};</li>
 *   <li>out: the packet vanilla sends for a dialog button, {@code cutscene:<action>} plus form fields. The script
 *       handles both the same way, and only listens to operators.</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class CutsceneEditor {

    /** The scene being edited, null while the editor is closed. */
    static CutsceneScene scene;
    static boolean playing;
    /** Looking through the scene's camera. */
    static boolean view;
    static float speed = 1f;

    private static double playhead = 1;
    private static long playheadAt;
    /** While the playhead is being dragged the server's (older) idea of it is ignored. */
    private static long holdUntil;
    private static int seekTo = -1;
    /**
     * The timeline should be on screen. Stays true when the server closes the screen, which it does whenever it moves
     * the player into the camera; only the player leaving it ({@link CutsceneEditScreen#onClose}) makes it false.
     */
    static boolean open;

    private CutsceneEditor() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(CutsceneMessage.TYPE,
                (payload, context) -> context.client().execute(() -> receive(payload.json())));
        ClientTickEvents.START_CLIENT_TICK.register(CutsceneEditor::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(CutsceneEditor::close));
        HudRenderCallback.EVENT.register((g, delta) -> renderHud(g));
    }

    private static void receive(String json) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            switch (CutsceneScene.text(o, "k")) {
                case "scene" -> {
                    if (scene == null) open = true;
                    scene = CutsceneScene.parse(o);
                }
                case "at" -> {
                    playing = o.get("play").getAsBoolean();
                    view = o.get("view").getAsBoolean();
                    speed = o.get("speed").getAsFloat();
                    if (now() >= holdUntil) {
                        playhead = o.get("t").getAsDouble();
                        playheadAt = now();
                    }
                }
                case "close" -> close();
                default -> { }
            }
        } catch (RuntimeException e) {
            Reference.LOGGER.warn("Could not read a cutscene message: {}", e.toString());
        }
    }

    private static void close() {
        scene = null;
        playing = false;
        view = false;
        open = false;
        seekTo = -1;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof CutsceneEditScreen) mc.setScreen(null);
    }

    private static void tick(Minecraft mc) {
        if (scene == null || mc.player == null) return;
        if (seekTo > 0) {
            // at most one jump per tick, however fast the mouse moves
            send("at/" + seekTo);
            seekTo = -1;
        }
        if (mc.screen != null) return;
        // the inventory is locked while editing, so its key brings the mouse back
        while (mc.options.keyInventory.consumeClick()) open = true;
        if (open) mc.setScreen(new CutsceneEditScreen());
    }

    /** The playhead in ticks, moving smoothly between two messages. */
    static double playhead() {
        if (!playing || scene == null || now() < holdUntil) return playhead;
        double ahead = Math.min(3, (now() - playheadAt) / 50.0) * speed;
        return Math.min(playhead + ahead, Math.max(playhead, scene.to()));
    }

    static void seek(double tick) {
        if (scene == null) return;
        playhead = Math.max(1, Math.min(scene.total(), Math.round(tick)));
        holdUntil = now() + 300;
        seekTo = (int) playhead;
    }

    static void send(String action) {
        send(action, Map.of());
    }

    static void send(String action, Map<String, String> fields) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return;
        Optional<Tag> form = Optional.empty();
        if (!fields.isEmpty()) {
            CompoundTag tag = new CompoundTag();
            fields.forEach(tag::putString);
            form = Optional.of(tag);
        }
        mc.getConnection().send(new ServerboundCustomClickActionPacket(
                Identifier.fromNamespaceAndPath("cutscene", action), form));
    }

    static long now() {
        return System.nanoTime() / 1_000_000L;
    }

    /** The small timeline at the top while flying around with the mouse caught. */
    private static void renderHud(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (scene == null || view || mc.screen != null || mc.options.hideGui) return;
        int w = Math.min(260, g.guiWidth() - 20);
        int x = (g.guiWidth() - w) / 2;
        g.fill(x - 5, 4, x + w + 5, 31, CutsceneEditScreen.PANEL);
        String time = CutsceneScene.seconds(playhead()) + " / " + CutsceneScene.seconds(scene.to()) + "s";
        g.drawString(mc.font, (playing ? "▶ " : "") + time, x, 8, 0xFFFFFFFF, false);
        String key = mc.options.keyInventory.getTranslatedKeyMessage().getString() + " = editor";
        g.drawString(mc.font, key, x + w - mc.font.width(key), 8, CutsceneEditScreen.DIM, false);
        double total = scene.total();
        g.fill(x, 21, x + w, 26, 0xFF30343C);
        for (CutsceneScene.Line l : scene.lines()) mark(g, x + l.tick() / total * w, CutsceneEditScreen.LINE);
        for (CutsceneScene.Cam c : scene.cams()) mark(g, x + c.tick() / total * w, CutsceneEditScreen.CAM);
        int at = (int) Math.round(x + Math.min(1, playhead() / total) * w);
        g.fill(at, 19, at + 1, 28, CutsceneEditScreen.HEAD);
    }

    private static void mark(GuiGraphics g, double x, int color) {
        int at = (int) Math.round(x);
        g.fill(at - 1, 21, at + 1, 26, color);
    }
}
