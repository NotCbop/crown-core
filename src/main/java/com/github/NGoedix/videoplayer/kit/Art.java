package com.github.NGoedix.videoplayer.kit;

import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix3x2fStack;

import java.util.HashMap;
import java.util.Map;

/**
 * Pictures from the event's own resource pack. The mod draws no art of its own: a path such as {@code _fonts/coin} is
 * the pack's {@code mcc:textures/_fonts/coin.png} while the server's pack is loaded (so seasonal changes show), and
 * otherwise the copy bundled by {@code tools/sync_pack_art.py}.
 */
public final class Art {

    private static final Map<String, Identifier> FOUND = new HashMap<>();

    private Art() {}

    public static void register() {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public Identifier getFabricId() {
                return Draw.id("pack_art");
            }

            @Override
            public void onResourceManagerReload(ResourceManager manager) {
                FOUND.clear();
            }
        });
    }

    /** Texture of a picture in the pack, by its path under {@code assets/mcc/textures} without {@code .png}. */
    public static Identifier pack(String path) {
        return FOUND.computeIfAbsent(path, p -> {
            Identifier live = Identifier.fromNamespaceAndPath("mcc", "textures/" + p + ".png");
            return Minecraft.getInstance().getResourceManager().getResource(live).isPresent()
                    ? live : Draw.id("textures/pack/" + p + ".png");
        });
    }

    /**
     * Draws a square picture ({@code texels} wide) in a cell of {@code cell} GUI pixels at the nearest size where every
     * texel covers whole screen pixels, centred in the cell. 16 px art therefore stays sharp at any GUI scale.
     */
    public static void crisp(GuiGraphics g, String path, float x, float y, int texels, float cell, int argb) {
        crisp(g, pack(path), x, y, texels, texels, cell, cell, argb);
    }

    /** The same for a picture of any shape: the largest whole-pixel size that is about as big as {@code w x h}. */
    public static void crisp(GuiGraphics g, Identifier texture, float x, float y, int texW, int texH, float w, float h, int argb) {
        crisp(g, texture, x, y, 0, 0, texW, texH, texW, texH, w, h, argb);
    }

    /** The same for a part of a picture. */
    public static void crisp(GuiGraphics g, Identifier texture, float x, float y, int u, int v, int uw, int vh,
                             int texW, int texH, float w, float h, int argb) {
        if ((argb >>> 24) == 0) return;
        float px = screenPixels(g);
        float fit = Math.min(w / uw, h / vh) * px;
        // 0.62 rounds a little early towards the bigger size: a 9 px cell at GUI scale 3 gets 32 real pixels, not 16
        float steps = fit < 1f ? 1f / Math.max(1f, Math.round(1f / fit)) : (float) Math.floor(fit + 0.38f);
        float s = steps / px;
        // the sum is snapped, not just the centring: a cell at 3.5 would put every texel edge on half a screen pixel
        float left = snap((x + (w - uw * s) / 2f) * px) / px, top = snap((y + (h - vh * s) / 2f) * px) / px;
        Draw.image(g, texture, left, top, uw * s, vh * s, u, v, uw, vh, texW, texH, argb);
    }

    /** To whole pixels, exact halves always down: odd sizes hit them often, and icons in a row must agree. */
    private static float snap(float pixels) {
        return (float) Math.floor(pixels + 0.49f);
    }

    /** Real screen pixels per unit of the current pose. */
    private static float screenPixels(GuiGraphics g) {
        Matrix3x2fStack pose = g.pose();
        float scale = (float) Math.sqrt(pose.m00() * pose.m00() + pose.m01() * pose.m01());
        return Math.max(0.01f, scale * Minecraft.getInstance().getWindow().getGuiScale());
    }
}
