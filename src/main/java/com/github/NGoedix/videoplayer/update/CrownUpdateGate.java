package com.github.NGoedix.videoplayer.update;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Optional;

/**
 * Keeps players with an outdated CrownCore out of a Crown server <em>before</em> they join.
 * <p>
 * The server hides the version it requires in its server-list ping: the MOTD ends in a single space whose
 * "insertion" (the shift-click text, which nothing ever shows) is {@code crowncore:<version>} or
 * {@code crowncore:<version>|<download url>} (written by {@code util/crownVersionPing.sk} from the
 * CrownChampionshipUtils config {@code mod-version.required}, only while its {@code action} is {@code kick}).
 * When this mod is older than that, the server-list entry is covered by barriers ({@code ServerEntryMixin}) and
 * joining opens an "update required" screen with the download link instead ({@code ConnectScreenMixin}).
 * <p>
 * The plugin's own check on join stays as the fallback (direct connect, a server list that was never refreshed, and
 * mod builds older than this one, which do not know about the marker).
 */
@Environment(EnvType.CLIENT)
public final class CrownUpdateGate {

    private static final String TAG = "crowncore:";
    private static final String DEFAULT_URL = "https://modrinth.com/mod/crown-core";

    public record Requirement(String version, String url) {}

    private static String own;

    private CrownUpdateGate() {}

    /** This mod's version, from fabric.mod.json. */
    public static String ownVersion() {
        if (own == null) {
            own = FabricLoader.getInstance().getModContainer(Reference.MOD_ID)
                    .map(c -> c.getMetadata().getVersion().getFriendlyString())
                    .orElse("0");
        }
        return own;
    }

    /** What the server asks for in its last ping, or null if it asks nothing. */
    public static Requirement requirement(ServerData data) {
        if (data == null || data.motd == null) return null;
        Optional<String> tag = data.motd.visit((style, text) -> {
            String insertion = style.getInsertion();
            return insertion != null && insertion.startsWith(TAG) ? Optional.of(insertion) : Optional.empty();
        }, Style.EMPTY);
        if (tag.isEmpty()) return null;
        String body = tag.get().substring(TAG.length()).trim();
        String version = body;
        String url = DEFAULT_URL;
        int bar = body.indexOf('|');
        if (bar >= 0) {
            version = body.substring(0, bar).trim();
            String u = body.substring(bar + 1).trim();
            if (u.startsWith("https://")) url = u;
        }
        if (!ReleaseCheck.readable(version)) return null;
        return new Requirement(version, url);
    }

    /** The requirement this mod fails, or null when it may join. */
    public static Requirement blocking(ServerData data) {
        Requirement r = requirement(data);
        if (r == null || compareVersions(ownVersion(), r.version()) >= 0) return null;
        UpdateNotice.askedForByServer(r.version());
        return r;
    }

    /** Compares "1.1.3"-style versions part by part (numbers as numbers; anything after a '-' or '+' is ignored). */
    static int compareVersions(String a, String b) {
        String[] pa = a.split("[-+]", 2)[0].split("\\.");
        String[] pb = b.split("[-+]", 2)[0].split("\\.");
        for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
            int x = i < pa.length ? leadingInt(pa[i]) : 0;
            int y = i < pb.length ? leadingInt(pb[i]) : 0;
            if (x != y) return Integer.compare(x, y);
        }
        return 0;
    }

    private static int leadingInt(String s) {
        int n = 0;
        int i = 0;
        while (i < s.length() && Character.isDigit(s.charAt(i)) && i < 9) {
            n = n * 10 + (s.charAt(i) - '0');
            i++;
        }
        return n;
    }

    private static String needs(Requirement r) {
        return StreamerMode.server() ? "This server needs a newer CrownCore."
                : "This server needs CrownCore " + r.version() + " or newer. You have " + ownVersion() + ".";
    }

    /** Instead of connecting: what is wrong, and the way to the download. */
    public static void showBlocked(Screen parent, Requirement r) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new ConfirmScreen(yes -> {
            mc.setScreen(parent);
            // Any server can put this in its ping, so an address that is not ours is shown and asked about first.
            if (yes && r.url().equals(DEFAULT_URL)) Util.getPlatform().openUri(r.url());
            else if (yes) ConfirmLinkScreen.confirmLinkNow(parent, r.url(), false);
        },
                Component.literal("CrownCore update required").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                Component.literal(needs(r) + "\n\nDownload the update, replace the old CrownCore jar in your mods folder"
                        + " and restart the game."),
                Component.literal("Get the update"),
                Component.literal("Back")));
    }

    /** The barrier over a server-list entry (x, y, width, height = the entry's content box). */
    public static void drawBlocked(GuiGraphics g, Font font, Requirement r, int x, int y, int w, int h) {
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0xD2160606);
        g.fill(x - 2, y - 2, x + w + 2, y - 1, 0xFFB02525);
        g.fill(x - 2, y + h + 1, x + w + 2, y + h + 2, 0xFFB02525);
        g.fill(x - 2, y - 1, x - 1, y + h + 1, 0xFFB02525);
        g.fill(x + w + 1, y - 1, x + w + 2, y + h + 1, 0xFFB02525);

        // a big barrier at each end, the left one over the server's icon
        ItemStack barrier = new ItemStack(Items.BARRIER);
        int size = Math.min(32, h);
        float scale = size / 16f;
        drawItem(g, barrier, x, y + (h - size) / 2f, scale);
        drawItem(g, barrier, x + w - size, y + (h - size) / 2f, scale);

        int tx = x + size + 4;
        g.drawString(font, Component.literal("CrownCore update required").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                tx, y + 1, 0xFFFFFFFF);
        g.drawString(font, StreamerMode.server() ? "This server needs a newer one."
                        : "You have " + ownVersion() + ", this server needs " + r.version() + ".",
                tx, y + 12, 0xFFD8C8C8);
        g.drawString(font, "Join for the download link.", tx, y + 22, 0xFFFFC83D);
    }

    private static void drawItem(GuiGraphics g, ItemStack stack, float x, float y, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.renderFakeItem(stack, 0, 0);
        g.pose().popMatrix();
    }
}
