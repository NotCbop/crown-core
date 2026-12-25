package com.github.NGoedix.videoplayer.killfeed;

import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.hud.Notices;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.recap.Recap;
import com.github.NGoedix.videoplayer.scoreboard.BroadcastBoard;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import com.github.NGoedix.videoplayer.tab.TabBoard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Draws the kill feed with plain vanilla {@code GuiGraphics}, reproducing Trident's look: rounded
 * team-coloured pills (same fill geometry), the {@code trident:killfeed/left|right} chevron sprites
 * tinted per side, the {@code mcc:hud} name font, inline player-head sprites, the kill-method glyph
 * and streak badges. Each side is built as a single component (head + name [+ icon]) and drawn once,
 * exactly like Trident's {@code KillBackground}.
 */
public final class KillFeedRenderer {

    private static final int BAR_H = 15;
    private static final int PAD = 4;
    private static final int RIGHT_PAD_LEFT = 2; // attacker / environmental inner-right padding
    private static final int CHEVRON_W = 8;
    private static final int ENTRY_GAP = 2;
    private static final int BADGE_W = 15;
    private static final int TEXT_TOP = 3;

    // Kill-streak fire (Trident's rampage_fire), shown instead of a numbered badge above 5 kills.
    private static final int FIRE_TEX_W = 22;
    private static final int FIRE_TEX_H = 10;
    private static final int FIRE_FRAMES = 60;        // 600px-tall strip / 10px per frame
    private static final long FIRE_FRAME_MS = 100L;   // 2 ticks per frame
    private static final int FIRE_SLOT_W = FIRE_TEX_W + 2;
    private static final int FIRE_STREAK_MIN = 6;     // streak above 5 -> fire
    private static final int STREAK_BADGE_MIN = 2;    // streak 2..5 -> numbered badge

    // Slide animation: each entry eases in from its screen edge over this duration, and eases back out
    // the same way when it expires. Package-visible so KillFeed knows when the slide-out has finished.
    static final long SLIDE_MS = 250L;

    private static final Identifier CHEVRON_LEFT = KillFeedAssets.crown("killfeed/left");
    private static final Identifier CHEVRON_RIGHT = KillFeedAssets.crown("killfeed/right");
    private static final Identifier FIRE_TEX = KillFeedAssets.crown("textures/killfeed/streaks/rampage_fire.png");

    /** The bundled copy of the pack's {@code mcc:hud}, so previews can be read without the event's pack. */
    private static final Identifier NAME_FONT = KillFeedAssets.crown("title");

    /** Rows of the game's own effect icons in the top right corner: helpful ones first, harmful ones below. */
    private static final int EFFECT_ROW = 26;
    private static final Motion.Glide TOP = new Motion.Glide(220f, 0f);

    private KillFeedRenderer() {}

    public static void render(GuiGraphics guiGraphics) {
        // The layout editor draws a sample in its place, and the player list needs the room.
        if (!KillFeed.shouldShow() || Hud.editing || TabBoard.covering() > 0.5f) return;
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        float away = Recap.covering();
        if (player == null || away >= 0.99f || mc.getDebugOverlay().showDebugScreen()) return;
        List<KillEntry> kills = KillFeed.entries();
        float top = Math.max(KillFeed.positionY, KillFeed.rightSide ? Math.max(belowEffects(player), Notices.bottom()) : 0);
        if (kills.isEmpty()) {
            TOP.snap(top);
            return;
        }
        float row = (BAR_H + ENTRY_GAP) * scale();
        int hidden = 0;
        float[] board = BroadcastBoard.bounds();
        if (board != null && besideEachOther(board, width(kills), guiGraphics.guiWidth()) && top < board[1] + board[3]) {
            int room = (int) ((board[1] - 2 - top) / row);
            boolean boardOnTop = board[1] - 2 - KillFeed.positionY < row;
            if (boardOnTop) {
                top = board[1] + board[3] + 4;
                // In a very small window there is no room under it either.
                room = (int) ((Hud.cornerTop() - 2 - top) / row);
            }
            hidden = Math.max(0, kills.size() - Math.max(0, room));
        }
        // The oldest make room. They are the top rows, so the others stay where they are and only the first gap closes.
        float shift = hidden > 0 && !KillFeed.reverseOrder ? Math.min(row * hidden, Math.max(0f, top - KillFeed.positionY)) : 0f;
        float y = TOP.to(top - shift) + shift;
        guiGraphics.pose().pushMatrix();
        guiGraphics.pose().translate((KillFeed.rightSide ? away : -away) * (width(kills) + 20), 0f);
        draw(guiGraphics, kills.subList(hidden, kills.size()), y);
        guiGraphics.pose().popMatrix();
    }

    /** The player's size, made to fit like the rest of the HUD. */
    private static float scale() {
        return KillFeed.scale * Hud.fit();
    }

    /** Whether the feed and the scoreboard share a side of the screen, so that one can run into the other. */
    private static boolean besideEachOther(float[] board, float width, int guiW) {
        float left = KillFeed.rightSide ? guiW - KillFeed.marginX - width : KillFeed.marginX;
        return left < board[0] + board[2] && left + width > board[0];
    }

    /** Room the game's effect icons take in the top right corner (GUI px). */
    public static int belowEffects(Player player) {
        int rows = 0;
        for (MobEffectInstance effect : player.getActiveEffects()) {
            if (effect.showIcon()) rows = Math.max(rows, effect.getEffect().value().isBeneficial() ? 1 : 2);
        }
        return rows * EFFECT_ROW;
    }

    /** Draws these kills where the feed sits; previews bring their own. Needs a player in a world. */
    public static void draw(GuiGraphics guiGraphics, List<KillEntry> entries) {
        draw(guiGraphics, entries, KillFeed.positionY);
    }

    private static void draw(GuiGraphics g, List<KillEntry> entries, float top) {
        if (entries.isEmpty()) return;
        float s = scale();
        int width = Math.round((g.guiWidth() - KillFeed.marginX) / s) + KillFeed.marginX;
        g.pose().pushMatrix();
        // Scaled around the edge it hangs on, so the distance to that edge stays the one that was picked.
        g.pose().translate(KillFeed.rightSide ? g.guiWidth() - KillFeed.marginX - (width - KillFeed.marginX) * s
                : KillFeed.marginX * (1f - s), top);
        g.pose().scale(s, s);
        draw(g, entries, Minecraft.getInstance().player.getName().getString(), width, 0);
        g.pose().popMatrix();
    }

    /**
     * Draws the given kills with the player's options in an area {@code screenWidth} wide, the first one {@code top}
     * pixels down. The settings page uses it for its sample feed.
     */
    public static void draw(GuiGraphics guiGraphics, List<KillEntry> entries, String self, int screenWidth, int top) {
        Font font = Minecraft.getInstance().font;
        List<KillEntry> ordered = new ArrayList<>(entries);
        if (KillFeed.reverseOrder) {
            java.util.Collections.reverse(ordered);
        }

        long now = System.currentTimeMillis();
        int y = top;
        for (KillEntry entry : ordered) {
            int width = entryWidth(font, entry, self);
            int baseX = KillFeed.rightSide ? screenWidth - width - KillFeed.marginX : KillFeed.marginX;
            int slide = slideOffset(entry, now, width, screenWidth, baseX);
            int x = KillFeed.rightSide ? baseX + slide : baseX - slide;
            renderEntry(guiGraphics, font, entry, self, x, y);
            y += BAR_H + ENTRY_GAP;
        }
    }

    /**
     * How far the entry is currently pushed toward its screen edge. A fresh kill eases in from the edge
     * to 0 (easeOutCubic); an expiring kill eases back out to fully off-edge (easeInCubic — the mirror).
     */
    private static int slideOffset(KillEntry entry, long now, int width, int screenWidth, int baseX) {
        int distance = KillFeed.rightSide ? (screenWidth - baseX) : (baseX + width);

        if (entry.removingAt != 0L) {
            long elapsed = now - entry.removingAt;
            if (elapsed <= 0) return 0;
            if (elapsed >= SLIDE_MS) return distance;
            float p = elapsed / (float) SLIDE_MS;
            float eased = p * p * p; // easeInCubic — accelerates back out toward the edge
            return Math.round(eased * distance);
        }

        long elapsed = now - entry.timestamp;
        if (elapsed >= SLIDE_MS || elapsed < 0) return 0;
        float p = elapsed / (float) SLIDE_MS;
        float eased = 1f - (1f - p) * (1f - p) * (1f - p); // easeOutCubic
        return Math.round((1f - eased) * distance);
    }

    // --- Content components (head + name [+ method icon]) ---

    private static MutableComponent attackerContent(KillEntry entry, String self) {
        MutableComponent c = entry.attacker.head();
        c.append(nameComponent(entry.attacker.name, self));
        c.append(Component.literal(" ").append(entry.method.icon()));
        return c;
    }

    private static MutableComponent victimContent(KillEntry entry, String self) {
        return entry.victim.head().append(nameComponent(entry.victim.name, self));
    }

    private static MutableComponent nameComponent(String name, String self) {
        boolean isSelf = self.equals(name);
        String text = (isSelf && KillFeed.showYouInKill ? " (YOU) " : " ") + StreamerMode.shown(name).toUpperCase(Locale.ROOT);
        return KillFeedAssets.withFont(Component.literal(text), NAME_FONT)
                .withStyle(Style.EMPTY.withColor(0xFFFFFF));
    }

    // --- Measuring ---

    /** Room these kills take: the widest one, and all of them stacked. */
    public static int width(List<KillEntry> entries) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return 0;
        String self = minecraft.player.getName().getString();
        int width = 0;
        for (KillEntry entry : entries) width = Math.max(width, entryWidth(minecraft.font, entry, self));
        return Math.round(width * scale());
    }

    public static int height(List<KillEntry> entries) {
        return Math.round(Math.max(0, entries.size() * (BAR_H + ENTRY_GAP) - ENTRY_GAP) * scale());
    }

    private static int entryWidth(Font font, KillEntry entry, String self) {
        int width = 0;
        if (entry.attacker != null) {
            if (entry.hasAssist) width += BADGE_W;
            width += streakSlotWidth(entry);
            width += PAD + font.width(attackerContent(entry, self)) + RIGHT_PAD_LEFT;
        } else {
            width += PAD + font.width(entry.method.icon()) + RIGHT_PAD_LEFT;
        }
        width += CHEVRON_W;
        width += PAD + font.width(victimContent(entry, self)) + PAD;
        return width;
    }

    // --- Drawing ---

    private static void renderEntry(GuiGraphics g, Font font, KillEntry entry, String self, int x, int y) {
        int attackerRgb = entry.attacker != null ? entry.attacker.color : 0x606060;
        int victimRgb = entry.victim.color;
        int attackerAlpha = entry.attacker != null && self.equals(entry.attacker.name) ? 192 : 128;
        int victimAlpha = self.equals(entry.victim.name) ? 192 : 128;
        if (entry.attacker != null && attackerAlpha == 128 && victimAlpha == 128 && attackerRgb == victimRgb) {
            victimAlpha = 96;
        }
        int attackerColor = KillFeedAssets.color(attackerRgb, attackerAlpha);
        int victimColor = KillFeedAssets.color(victimRgb, victimAlpha);

        int cursor = x;

        if (entry.attacker != null) {
            if (entry.hasAssist) {
                drawAssistBadge(g, attackerColor, cursor, y);
                cursor += BADGE_W;
            }
            if (entry.streak >= FIRE_STREAK_MIN) {
                drawFireBadge(g, cursor, y);
                cursor += FIRE_SLOT_W;
            } else if (entry.streak >= STREAK_BADGE_MIN) {
                drawStreakBadge(g, attackerColor, entry.streak, cursor, y);
                cursor += BADGE_W;
            }
            MutableComponent content = attackerContent(entry, self);
            int leftW = PAD + font.width(content) + RIGHT_PAD_LEFT;
            fillRoundedLeft(g, cursor, y, leftW, attackerColor);
            g.drawString(font, content, cursor + PAD, y + TEXT_TOP, 0xFFFFFFFF);
            cursor += leftW;
        } else {
            int leftW = PAD + font.width(entry.method.icon()) + RIGHT_PAD_LEFT;
            fillRoundedLeft(g, cursor, y, leftW, attackerColor);
            g.drawString(font, entry.method.icon(), cursor + PAD, y + TEXT_TOP, 0xFFFFFFFF);
            cursor += leftW;
        }

        drawChevron(g, cursor, y, attackerColor, victimColor);
        cursor += CHEVRON_W;

        MutableComponent victim = victimContent(entry, self);
        int victimW = PAD + font.width(victim) + PAD;
        fillRoundedRight(g, cursor, y, victimW, victimColor);
        g.drawString(font, victim, cursor + PAD, y + TEXT_TOP, 0xFFFFFFFF);
    }

    private static void drawChevron(GuiGraphics g, int x, int y, int attackerColor, int victimColor) {
        g.blitSprite(RenderPipelines.GUI_TEXTURED, CHEVRON_LEFT, x, y, CHEVRON_W, BAR_H, attackerColor);
        g.blitSprite(RenderPipelines.GUI_TEXTURED, CHEVRON_RIGHT, x, y, CHEVRON_W, BAR_H, victimColor);
    }

    /** Layout width reserved for the kill-streak indicator: 0 (none), a numbered badge, or the fire. */
    private static int streakSlotWidth(KillEntry entry) {
        if (entry.attacker == null) return 0;
        if (entry.streak >= FIRE_STREAK_MIN) return FIRE_SLOT_W;
        if (entry.streak >= STREAK_BADGE_MIN) return BADGE_W;
        return 0;
    }

    private static void drawStreakBadge(GuiGraphics g, int color, int streak, int x, int y) {
        int by = y + BAR_H - 9;
        fillRoundedAll(g, x, by, 13, 9, color);
        int coerced = Math.max(1, Math.min(5, streak));
        // Bundled in this mod under crown: (streak1..5, 13x9) — see assets/crown/textures/killfeed/streaks.
        Identifier tex = KillFeedAssets.crown("textures/killfeed/streaks/streak" + coerced + ".png");
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, by, 0.0F, 0.0F, 13, 9, 13, 9);
    }

    /** Animated rampage fire (22x10), stepped through the 60-frame vertical strip by wall-clock time. */
    private static void drawFireBadge(GuiGraphics g, int x, int y) {
        int frame = (int) ((System.currentTimeMillis() / FIRE_FRAME_MS) % FIRE_FRAMES);
        float v = frame * FIRE_TEX_H;
        // +2 nudges the flame toward the attacker pill so it sits right against the kill.
        g.blit(RenderPipelines.GUI_TEXTURED, FIRE_TEX, x + 2, y + 3, 0.0F, v,
                FIRE_TEX_W, FIRE_TEX_H, FIRE_TEX_W, FIRE_TEX_H * FIRE_FRAMES);
    }

    private static void drawAssistBadge(GuiGraphics g, int color, int x, int y) {
        int by = y + BAR_H - 9;
        fillRoundedAll(g, x, by, 13, 9, color);
        Minecraft minecraft = Minecraft.getInstance();
        String self = minecraft.player.getName().getString();
        g.drawString(minecraft.font, new PlayerRef(self).head(), x + 2, by + 1, 0xFFFFFFFF);
    }

    // Rounded fills, matching Trident's GraphicsExtensions exactly.
    private static void fillRoundedLeft(GuiGraphics g, int x, int y, int w, int color) {
        g.fill(x, y + 1, x + 1, y + BAR_H - 1, color);
        g.fill(x + 1, y, x + w, y + BAR_H, color);
    }

    private static void fillRoundedRight(GuiGraphics g, int x, int y, int w, int color) {
        g.fill(x, y, x + w - 1, y + BAR_H, color);
        g.fill(x + w - 1, y + 1, x + w, y + BAR_H - 1, color);
    }

    private static void fillRoundedAll(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + 1, y, x + w - 1, y + h, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }
}
