package com.github.NGoedix.videoplayer.scoreboard;

import com.github.NGoedix.videoplayer.client.CrownServer;
import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.media.ServerMedia;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import org.joml.Matrix3x2fStack;
import org.joml.Vector2f;

import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The sidebar, drawn like a sports broadcast standings box instead of the vanilla one. It shows exactly what the
 * server put on the scoreboard (the game's own lines, fonts and colours), but:
 * <ul>
 *   <li>the box has rounded pixel corners, a darker title band and an accent line in your team's colour;</li>
 *   <li>it slides in and out instead of popping, and resizes smoothly; a new layout (another game) deals its lines
 *       in one after the other;</li>
 *   <li>team standings rows are followed by team, not by line: when a team overtakes another the rows slide past each
 *       other, and the climber gets a light sweep in its colour (gold for a new leader);</li>
 *   <li>when a team's points change, the number counts up or down to the new value.</li>
 * </ul>
 * It only takes over on Crown servers ({@link CrownServer}), and both the server ({@code board on|off} on
 * {@code crown:play}) and the player ({@code /crownboard on|off}) can switch it back to the client's sidebar.
 * The player can also move and resize it ({@code /crownboard edit}, {@link BoardEditScreen}, {@link BoardLayout}).
 * Hooked in by {@code GuiSidebarMixin}.
 */
@Environment(EnvType.CLIENT)
public final class BroadcastBoard {

    /** Server switch ({@code board on|off}); back on after a disconnect. */
    public static boolean serverEnabled = true;
    /** The player's own switch ({@code /crownboard}), saved by {@link BoardToggle}. */
    public static boolean userEnabled = true;
    /**
     * Set while {@link BoardEditScreen} is open: the board is drawn wherever the player is (Crown server or not,
     * switched on or not), with a sample when there is no sidebar, so there is always something to drag.
     */
    public static boolean editing;

    // ---- timings, ms ----
    private static final int DEBOUNCE_MS = 60;          // lines arrive one packet at a time: wait for the set to settle
    private static final int DEBOUNCE_MAX_MS = 250;
    private static final int PANEL_IN_MS = 300;
    private static final int PANEL_OUT_MS = 200;
    private static final int ACCENT_DELAY_MS = 120;
    private static final int ACCENT_MS = 320;
    private static final int ROW_IN_MS = 230;
    private static final int ROW_STAGGER_MS = 30;
    private static final int ROW_FADE_MS = 160;
    private static final int ROW_OUT_MS = 160;
    private static final int MOVE_MS = 460;
    private static final int COUNT_MS = 700;
    private static final int SWEEP_MS = 560;
    private static final int MARK_MS = 1600;

    // ---- look ----
    private static final int ROW_H = 9;
    private static final int TITLE_H = 11;
    private static final int PAD = 3;
    private static final int PANEL_RGB = 0x0B0D12;
    private static final float TITLE_ALPHA = 0.72f;
    private static final float BODY_ALPHA = 0.50f;
    private static final int GOLD = 0xFFC83D;
    private static final int DEFAULT_ACCENT = 0xFFC83D;

    // the game's own order: highest score first, then by name
    private static final Comparator<PlayerScoreEntry> ORDER = Comparator
            .comparingInt((PlayerScoreEntry e) -> e.value()).reversed()
            .thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER);

    /** The sidebar as it comes from the scoreboard: cheap to read every frame and to compare. */
    private record Raw(Component title, List<Component> names, List<Component> scores) {}

    /** What is on screen. */
    private static Raw shownRaw;
    private static Component title;
    private static List<BoardLine> lines = List.of();
    private static List<String> shownKeys = List.of();
    private static int contentWidth;
    /** What streamer mode covered when the lines were read ({@link BoardCover#mode()}). */
    private static int shownCover;

    private static Raw pending;
    private static long pendingSince;
    private static long pendingFirst;

    private static final Map<String, RowState> ROWS = new LinkedHashMap<>();

    private static long showAt = -1;
    private static long hideAt = -1;
    private static long lastFrame = -1;
    private static float panelW;
    private static float panelH;
    private static boolean sized;

    // where the box was drawn last (screen position and scaled size), for the layout editor
    private static float boundsX;
    private static float boundsY;
    private static float boundsW;
    private static float boundsH;
    private static long boundsAt = -1;
    /** Out of the way of a picture from the event, 0..1. */
    private static final Motion.Glide ASIDE = new Motion.Glide(420f, 0f);
    /** How far a long board moves up for the game's panel below it. */
    private static final Motion.Glide LIFT = new Motion.Glide(420f, 0f);

    private static Raw sample;

    private BroadcastBoard() {}

    public static void register() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            serverEnabled = true;
            reset();
        });
    }

    public static void setServerEnabled(boolean value) {
        serverEnabled = value;
        if (!value) reset();
    }

    public static void setUserEnabled(boolean value) {
        userEnabled = value;
        if (!value) reset();
        BoardToggle.save();
    }

    private static boolean active() {
        return serverEnabled && userEnabled && CrownServer.isPresent();
    }

    private static void reset() {
        shownRaw = null;
        pending = null;
        lines = List.of();
        shownKeys = List.of();
        title = null;
        ROWS.clear();
        showAt = -1;
        hideAt = -1;
        sized = false;
        boundsAt = -1;
    }

    /**
     * Where the box is on screen right now: left, top, width, height (as drawn, scale included). Null when it is not
     * being drawn.
     */
    public static float[] bounds() {
        if (boundsAt < 0 || now() - boundsAt > 250) return null;
        return new float[]{boundsX, boundsY, boundsW, boundsH};
    }

    private static long now() {
        return System.nanoTime() / 1_000_000L;
    }

    // ------------------------------------------------------------------ entry point

    private record Sidebar(Scoreboard board, String self, Objective objective) {}
    private static final ThreadLocal<Sidebar> HUD_SIDEBAR = new ThreadLocal<>();
    private static final boolean DAWN = FabricLoader.getInstance().isModLoaded("dawn");
    private static final StackWalker CALLERS = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    private static final MethodType DAWN_VISIBILITY = MethodType.methodType(boolean.class, Minecraft.class);

    /**
     * Other clients can draw a second sidebar before or after the vanilla sidebar hook. Read the
     * real objective at the start of each HUD pass, then hide its slots from other layers.
     * Never clear the actual slots or interfere with packet handling, ticks or other threads.
     */
    public static void withSidebar(Runnable drawHud) {
        Minecraft mc = Minecraft.getInstance();
        if ((!active() && !editing) || mc.level == null || mc.player == null || HUD_SIDEBAR.get() != null) {
            drawHud.run();
            return;
        }

        Scoreboard board = mc.level.getScoreboard();
        String self = mc.player.getScoreboardName();
        HUD_SIDEBAR.set(new Sidebar(board, self, sidebarObjective(board, self)));
        try {
            drawHud.run();
        } finally {
            HUD_SIDEBAR.remove();
        }
    }

    public static boolean ownsSidebar(Scoreboard board) {
        Sidebar sidebar = HUD_SIDEBAR.get();
        if (sidebar != null) return sidebar.board() == board;
        if (!DAWN || !active()) return false;

        // Dawn also draws in GameRenderer before Gui.render. Only inspect calls on
        // the render thread for the current world's board while Crown Board is on.
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread() || mc.player == null || mc.level == null || mc.level.getScoreboard() != board) {
            return false;
        }
        return CALLERS.walk(frames -> frames
                .skip(1) // ownsSidebar
                .dropWhile(f -> f.getDeclaringClass() == Scoreboard.class)
                .findFirst()
                .map(BroadcastBoard::isDawnVisibilityCheck)
                .orElse(false));
    }

    private static boolean isDawnVisibilityCheck(StackWalker.StackFrame caller) {
        // Dawn obfuscates method names. Its visibility check takes Minecraft and
        // returns boolean. Let its Objective lookup keep the cache fresh for /crownboard off.
        String name = caller.getClassName();
        return (name.startsWith("net.digitalingot.feather.") || name.startsWith("gg.dawn.feather."))
                && DAWN_VISIBILITY.equals(caller.getMethodType());
    }

    /**
     * Called instead of the game's sidebar drawing. Returns false to leave the sidebar to the game (not a Crown
     * server, switched off, not in a world).
     */
    public static boolean render(GuiGraphics g) {
        Sidebar sidebar = HUD_SIDEBAR.get();
        if (sidebar == null) {
            if (shownRaw != null) reset();
            return false;
        }

        long now = now();
        float dt = lastFrame < 0 ? 16f : Math.min(100f, now - lastFrame);
        lastFrame = now;
        Font font = Minecraft.getInstance().font;
        Objective objective = sidebar.objective();
        // (the layout editor needs something to show even when the server has no sidebar up)
        Raw raw = objective != null ? read(objective, font) : (editing ? sample(font) : null);

        if (raw == null) {
            if (shownRaw == null) return true;
            if (hideAt < 0) hideAt = now;
            if (now - hideAt >= PANEL_OUT_MS) {
                reset();
                return true;
            }
        } else {
            if (shownRaw == null) {
                commit(raw, font, now, true);
            } else {
                if (hideAt >= 0) {
                    // it came back while sliding out: slide it in again
                    hideAt = -1;
                    showAt = now;
                }
                if (BoardCover.mode() != shownCover) {
                    commit(raw, font, now, false);
                } else if (raw.equals(shownRaw)) {
                    pending = null;
                } else if (raw.title().equals(shownRaw.title()) && raw.names().size() == lines.size()
                        && keysOf(parse(raw, font)).equals(shownKeys)) {
                    // Only the text changed (a timer ticking, points going up): show it right away. Waiting for the
                    // board to settle is only for rows coming, going or changing places - a timer that changes every
                    // tick never settles, and was shown four times a second.
                    commit(raw, font, now, false);
                } else {
                    if (pending == null) pendingFirst = now;
                    if (!raw.equals(pending)) {
                        pending = raw;
                        pendingSince = now;
                    }
                    if (now - pendingSince >= DEBOUNCE_MS || now - pendingFirst >= DEBOUNCE_MAX_MS) {
                        commit(pending, font, now, false);
                    }
                }
            }
        }

        draw(g, font, sidebar.board(), sidebar.self(), now, dt);
        return true;
    }

    /** The same objective the game would show: the one for the player's team colour, else the sidebar's. */
    private static Objective sidebarObjective(Scoreboard sb, String self) {
        Objective objective = null;
        PlayerTeam team = sb.getPlayersTeam(self);
        if (team != null) {
            DisplaySlot slot = DisplaySlot.teamColorToSlot(team.getColor());
            if (slot != null) objective = sb.getDisplayObjective(slot);
        }
        return objective != null ? objective : sb.getDisplayObjective(DisplaySlot.SIDEBAR);
    }

    private static Raw read(Objective objective, Font font) {
        Scoreboard sb = objective.getScoreboard();
        NumberFormat format = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
        List<PlayerScoreEntry> entries = sb.listPlayerScores(objective).stream()
                .filter(e -> !e.isHidden())
                .sorted(ORDER)
                .limit(15)
                .toList();
        List<Component> names = new ArrayList<>(entries.size());
        List<Component> scores = new ArrayList<>(entries.size());
        for (PlayerScoreEntry e : entries) {
            names.add(PlayerTeam.formatNameForTeam(sb.getPlayersTeam(e.owner()), e.ownerName()));
            scores.add(e.formatValue(format));
        }
        return new Raw(objective.getDisplayName(), names, scores);
    }

    /** A made-up board for the layout editor, about the size of a real one. */
    private static Raw sample(Font font) {
        if (sample != null) return sample;
        List<Component> names = new ArrayList<>();
        names.add(Component.literal(" Game 3/8: ").append(Component.literal("Sky Battle").withStyle(ChatFormatting.AQUA)));
        names.add(Component.literal(" Round ends in: ").append(Component.literal("02:30").withStyle(ChatFormatting.YELLOW)));
        names.add(Component.empty());
        names.add(Component.literal(" Teams").withStyle(ChatFormatting.GRAY));
        Object[][] teams = {
                {"Red Rabbits", ChatFormatting.RED, 1840}, {"Blue Bats", ChatFormatting.BLUE, 1615},
                {"Lime Llamas", ChatFormatting.GREEN, 1390}, {"Pink Parrots", ChatFormatting.LIGHT_PURPLE, 1120},
                {"Aqua Axolotls", ChatFormatting.AQUA, 905}, {"Yellow Yaks", ChatFormatting.YELLOW, 760}};
        for (int i = 0; i < teams.length; i++) {
            String head = " " + (i + 1) + ". ";
            String team = (String) teams[i][0];
            String points = teams[i][2].toString();
            // dots up to the same width on every row, the way the server lines its rows up
            StringBuilder dots = new StringBuilder("..");
            while (font.width(head + team + dots + points) < 124) dots.append('.');
            names.add(Component.literal(head)
                    .append(Component.literal(team).withStyle((ChatFormatting) teams[i][1]))
                    .append(Component.literal(dots.toString()).withStyle(ChatFormatting.DARK_GRAY))
                    .append(points));
        }
        names.add(Component.empty());
        names.add(Component.literal(" Your coins: ").append(Component.literal("312").withStyle(ChatFormatting.GOLD)));
        List<Component> scores = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) scores.add(Component.empty());
        sample = new Raw(Component.literal("CROWN").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), names, scores);
        return sample;
    }

    // ------------------------------------------------------------------ what changed

    private static List<BoardLine> parse(Raw raw, Font font) {
        List<BoardLine> out = new ArrayList<>(raw.names().size());
        for (int i = 0; i < raw.names().size(); i++) {
            out.add(BoardLine.of(raw.names().get(i), raw.scores().get(i), font));
        }
        return BoardCover.apply(out, font);
    }

    /** What each row is followed by: standings rows by their team, everything else by where it is. */
    private static List<String> keysOf(List<BoardLine> ls) {
        List<String> keys = new ArrayList<>(ls.size());
        Set<String> used = new HashSet<>();
        for (int i = 0; i < ls.size(); i++) {
            BoardLine line = ls.get(i);
            String key = line.team != null ? "team:" + line.team : "line:" + i;
            if (!used.add(key)) key = "line:" + i;
            used.add(key);
            keys.add(key);
        }
        return keys;
    }

    private static void commit(Raw raw, Font font, long now, boolean first) {
        List<BoardLine> next = parse(raw, font);
        List<String> keys = keysOf(next);
        Set<String> used = new HashSet<>(keys);
        int spacer = font.width(": ");
        int width = font.width(raw.title());
        for (BoardLine line : next) {
            width = Math.max(width, line.nameWidth + (line.scoreWidth > 0 ? spacer + line.scoreWidth : 0));
        }

        int known = 0;
        for (String key : keys) {
            RowState st = ROWS.get(key);
            if (st != null && st.leavingAt < 0) known++;
        }
        // a different layout altogether (another game, or just shown): deal the lines in one after the other
        boolean fresh = first || known * 2 < keys.size() || (title != null && !title.equals(raw.title()));
        if (first) {
            showAt = now;
            hideAt = -1;
            sized = false;
        }
        if (fresh) ROWS.clear();

        for (int i = 0; i < next.size(); i++) {
            BoardLine line = next.get(i);
            String key = keys.get(i);
            RowState st = ROWS.get(key);
            if (st == null || st.leavingAt >= 0) {
                st = new RowState(i, fresh ? now + (long) i * ROW_STAGGER_MS : now, fresh);
                ROWS.put(key, st);
            } else {
                if (st.toIdx != i) {
                    st.fromIdx = st.idx(now);
                    st.toIdx = i;
                    st.moveStart = now;
                }
                BoardLine old = st.line;
                if (line.team != null && old != null && old.team != null) {
                    if (line.coins >= 0 && old.coins >= 0 && line.coins != old.coins) {
                        // count from what is on screen right now (it may still be counting) to the new total
                        st.countFrom = st.coins(now);
                        st.countStart = now;
                    }
                    if (line.place > 0 && old.place > 0 && line.place < old.place) {
                        st.sweepAt = now;
                        st.sweepColor = line.place == 1 ? GOLD : (line.teamColor >= 0 ? line.teamColor : 0xFFFFFF);
                    }
                }
            }
            st.line = line;
        }
        // what is no longer there fades out where it was
        for (Map.Entry<String, RowState> e : ROWS.entrySet()) {
            if (used.contains(e.getKey())) continue;
            RowState st = e.getValue();
            if (st.leavingAt < 0) {
                st.leaveIdx = st.idx(now);
                st.leavingAt = now;
            }
        }

        shownRaw = raw;
        shownCover = BoardCover.mode();
        pending = null;
        title = raw.title();
        lines = next;
        shownKeys = keys;
        contentWidth = width;
    }

    // ------------------------------------------------------------------ drawing

    private static void draw(GuiGraphics g, Font font, Scoreboard sb, String self, long now, float dt) {
        float targetW = contentWidth;
        float targetH = lines.size() * ROW_H;
        if (!sized) {
            panelW = targetW;
            panelH = targetH;
            sized = true;
        } else {
            float k = 1f - (float) Math.exp(-dt / 70f);
            panelW += (targetW - panelW) * k;
            panelH += (targetH - panelH) * k;
            if (Math.abs(targetW - panelW) < 0.2f) panelW = targetW;
            if (Math.abs(targetH - panelH) < 0.2f) panelH = targetH;
        }

        int guiW = g.guiWidth();
        int guiH = g.guiHeight();
        // The box is laid out in its own coordinates, top left corner at 0,0: title band, accent line + gap, the rows,
        // bottom padding. Where it goes on screen and how big is the player's choice (BoardLayout).
        int left = 0;
        int top = 0;
        int textLeft = PAD;
        int boxW = Math.round(panelW) + PAD * 2;
        int right = boxW;
        int accentY = top + TITLE_H;
        int bodyTop = accentY + 2;
        int bottom = Math.round(bodyTop + panelH);
        int bodyBottom = bottom + 2;

        // The default is against the right edge, the whole box centred on the middle of the screen: where the
        // "vanilla" sidebar sat in the owner's own client (measured from screenshots, 2026-12-17; something there
        // centres it). Plain vanilla puts it a little higher (bottom = middle + a third of the lines).
        float scale = BoardLayout.scale * Hud.fit();
        float screenW = boxW * scale;
        float screenH = bodyBottom * scale;
        float boxX = BoardLayout.x(guiW, screenW);
        float boxY = BoardLayout.y(guiH, screenH);
        boolean lifts = !editing && BoardLayout.atHome();
        boxY = Math.max(BoardLayout.MARGIN, boxY - LIFT.to(lifts ? Math.max(0f, boxY + screenH + 2 - Hud.cornerTop()) : 0f));
        // on whole screen pixels, or the text goes soft
        boxX = Hud.onScreenPixel(boxX);
        boxY = Hud.onScreenPixel(boxY);
        boundsX = boxX;
        boundsY = boxY;
        boundsW = screenW;
        boundsH = screenH;
        boundsAt = now;

        // in and out over the side of the screen it is nearest to
        float out = 0f;
        if (hideAt >= 0) {
            out = easeInCubic(clamp01((now - hideAt) / (float) PANEL_OUT_MS));
        } else if (showAt >= 0) {
            float p = clamp01((now - showAt) / (float) PANEL_IN_MS);
            out = 1f - easeOutCubic(p);
            if (now - showAt > PANEL_IN_MS + ACCENT_DELAY_MS + ACCENT_MS) showAt = -1;
        }
        out = Math.max(out, ASIDE.to(!editing && ServerMedia.covers(boxX, boxY, screenW, screenH) ? 1f : 0f));
        float slide = boxX + screenW / 2f < guiW / 2f ? -(boxX + screenW + 8) * out : (guiW - boxX + 8) * out;

        g.nextStratum();
        g.pose().pushMatrix();
        g.pose().translate(boxX + slide, boxY);
        g.pose().scale(scale, scale);

        // the box
        fillRoundedTop(g, left, top, right, accentY, argb(TITLE_ALPHA, PANEL_RGB));
        fillRoundedBottom(g, left, accentY + 1, right, bodyBottom, argb(BODY_ALPHA, PANEL_RGB));
        g.fill(left, accentY, right, accentY + 1, argb(BODY_ALPHA, PANEL_RGB));
        // the accent line grows out from the middle when the box comes in
        float grow = showAt >= 0 ? easeOutCubic(clamp01((now - showAt - ACCENT_DELAY_MS) / (float) ACCENT_MS)) : 1f;
        // (the bottom row of the title band, edge to edge)
        int half = Math.round(boxW / 2f * grow);
        int mid = left + boxW / 2;
        if (half > 0) {
            g.fill(Math.max(left, mid - half), accentY - 1, Math.min(right, mid + half), accentY,
                    0xFF000000 | accentColor(sb, self));
        }

        if (title != null) {
            int titleW = font.width(title);
            g.drawString(font, title, textLeft + Math.round((panelW - titleW) / 2f), top + 2, -1, false);
        }

        // The rows: still ones first, then the ones going down, then the ones climbing. A row on the move passes
        // over the others: wherever it is, the rows under it are simply not drawn (rather than covered with a
        // background of its own, which would make it darker than the rest of the box).
        boolean clipped = clip(g, left, accentY + 1, right, bodyBottom);
        List<RowState> order = new ArrayList<>(ROWS.values());
        order.sort(Comparator.comparingInt(st -> layer(st, now)));
        for (int i = 0; i < order.size(); i++) {
            RowState st = order.get(i);
            int layer = layer(st, now);
            float y = bodyTop + rowIdx(st, now) * ROW_H;
            // what is left of this row's strip once the rows drawn over it are taken away
            List<float[]> spans = new ArrayList<>();
            spans.add(new float[]{y - 1, y + ROW_H - 1});
            for (int j = i + 1; j < order.size(); j++) {
                RowState over = order.get(j);
                if (layer(over, now) <= layer || now < over.bornAt) continue;
                float oy = bodyTop + rowIdx(over, now) * ROW_H;
                spans = cut(spans, oy - 1, oy + ROW_H - 1);
            }
            for (float[] s : spans) {
                if (!clip(g, left, s[0], right, s[1])) continue;
                drawRow(g, font, st, now, left, right, textLeft, bodyTop, boxW);
                g.disableScissor();
            }
        }
        if (clipped) g.disableScissor();

        g.pose().popMatrix();

        ROWS.values().removeIf(st -> st.leavingAt >= 0 && now - st.leavingAt >= ROW_OUT_MS);
    }

    /** Which rows are drawn over which: 0 still, 1 going down, 2 climbing. */
    private static int layer(RowState st, long now) {
        if (st.leavingAt >= 0 || !st.moving(now)) return 0;
        return st.toIdx < st.fromIdx ? 2 : 1;
    }

    private static float rowIdx(RowState st, long now) {
        return st.leavingAt >= 0 ? st.leaveIdx : st.idx(now);
    }

    /** {@code spans} with {@code a}..{@code b} taken out. */
    private static List<float[]> cut(List<float[]> spans, float a, float b) {
        List<float[]> out = new ArrayList<>(spans.size() + 1);
        for (float[] s : spans) {
            if (b <= s[0] || a >= s[1]) {
                out.add(s);
                continue;
            }
            if (a > s[0]) out.add(new float[]{s[0], a});
            if (b < s[1]) out.add(new float[]{b, s[1]});
        }
        return out;
    }

    private static void drawRow(GuiGraphics g, Font font, RowState st, long now,
                                int left, int right, int textLeft, int bodyTop, int boxW) {
        if (now < st.bornAt) return;
        float alpha;
        float dx = 0f;
        if (st.leavingAt >= 0) {
            alpha = 1f - clamp01((now - st.leavingAt) / (float) ROW_OUT_MS);
        } else if (st.slideIn) {
            float p = clamp01((now - st.bornAt) / (float) ROW_IN_MS);
            alpha = easeOutCubic(p);
            dx = (1f - easeOutCubic(p)) * 12f;
        } else {
            alpha = clamp01((now - st.bornAt) / (float) ROW_FADE_MS);
        }
        if (alpha <= 0.02f || st.line == null) return;

        float idx = st.leavingAt >= 0 ? st.leaveIdx : st.idx(now);
        g.pose().pushMatrix();
        g.pose().translate(dx, bodyTop + idx * ROW_H);

        // the climber: a light sweep across, and a mark on the left that fades
        if (st.sweepAt >= 0 && !st.line.parts.isEmpty()) st.sweepAt = -1;
        if (st.sweepAt >= 0) {
            long t = now - st.sweepAt;
            if (t >= MARK_MS) {
                st.sweepAt = -1;
            } else {
                float pm = t / (float) MARK_MS;
                g.fill(left, -1, left + 2, ROW_H - 1, argb((1f - pm) * alpha, st.sweepColor));
                if (t < SWEEP_MS) {
                    float ps = t / (float) SWEEP_MS;
                    int bandX = left + Math.round(-16 + (boxW + 16) * easeOutCubic(ps));
                    g.fill(Math.max(left, bandX), -1, Math.min(right, bandX + 16), ROW_H - 1,
                            argb(0.28f * (1f - ps) * alpha, st.sweepColor));
                }
            }
        }

        int color = argb(alpha, 0xFFFFFF);
        BoardLine line = st.line;
        long shown = st.coins(now);
        if (!line.parts.isEmpty()) {
            BoardCover.draw(g, font, line, textLeft, alpha);
        } else if (line.team != null && line.coins >= 0 && shown != line.coins) {
            // counting: the points drawn by hand, right-aligned where the real number ends. The dots stop short of
            // the number (counting down it can be wider than the new one)
            Component suffix = line.suffix();
            Component number = line.number(shown);
            int sufX = textLeft + line.nameWidth - font.width(suffix);
            int numX = sufX - font.width(number);
            if (clip(g, textLeft, -2, numX - 1, ROW_H + 2)) {
                g.drawString(font, line.prefix(), textLeft, 0, color, false);
                g.disableScissor();
            }
            g.drawString(font, number, numX, 0, color, false);
            g.drawString(font, suffix, sufX, 0, color, false);
        } else {
            g.drawString(font, line.name, textLeft, 0, color, false);
        }
        if (line.scoreWidth > 0) {
            g.drawString(font, line.score, right - PAD - line.scoreWidth, 0, color, false);
        }
        g.pose().popMatrix();
    }

    /** Your team's colour, for the accent line (Crown yellow when you have none). */
    private static int accentColor(Scoreboard sb, String self) {
        PlayerTeam team = sb.getPlayersTeam(self);
        if (team != null) {
            ChatFormatting f = team.getColor();
            Integer rgb = f.getColor();
            if (rgb != null && f != ChatFormatting.WHITE && f != ChatFormatting.RESET) return rgb & 0xFFFFFF;
        }
        return DEFAULT_ACCENT;
    }

    // ------------------------------------------------------------------ one row's motion

    private static final class RowState {
        float fromIdx;
        float toIdx;
        long moveStart = -1;
        final long bornAt;
        final boolean slideIn;
        long leavingAt = -1;
        float leaveIdx;
        BoardLine line;
        long countFrom;
        long countStart = -1;
        long sweepAt = -1;
        int sweepColor;

        RowState(int idx, long bornAt, boolean slideIn) {
            this.fromIdx = idx;
            this.toIdx = idx;
            this.bornAt = bornAt;
            this.slideIn = slideIn;
        }

        float idx(long now) {
            if (moveStart < 0) return toIdx;
            float p = (now - moveStart) / (float) MOVE_MS;
            if (p >= 1f) {
                moveStart = -1;
                return toIdx;
            }
            return fromIdx + (toIdx - fromIdx) * easeInOutCubic(p);
        }

        boolean moving(long now) {
            return moveStart >= 0 && now - moveStart < MOVE_MS;
        }

        /** The points to show right now (counting to the new total after a change). */
        long coins(long now) {
            if (line == null) return 0;
            if (countStart < 0 || line.coins < 0) return line.coins;
            float p = (now - countStart) / (float) COUNT_MS;
            if (p >= 1f) {
                countStart = -1;
                return line.coins;
            }
            return countFrom + Math.round((line.coins - countFrom) * (double) easeOutCubic(p));
        }
    }

    // ------------------------------------------------------------------ helpers

    /**
     * Clips to a rectangle given in the coordinates being drawn in; false (and nothing to undo) when nothing of it is
     * left. {@code GuiGraphics.enableScissor} does the same but floors both the corner and the size to whole pixels,
     * which is fine at size 1 and cuts the bottom off the letters at any other. Here the edges are rounded one by one,
     * so two strips that share an edge still meet exactly, with no gap and no overlap. Down, an edge is rounded a
     * little late: under it is the next row's empty top pixel, over it the tails of this row's letters.
     */
    private static boolean clip(GuiGraphics g, float x0, float y0, float x1, float y1) {
        Matrix3x2fStack pose = g.pose();
        Vector2f a = pose.transformPosition(x0, y0, new Vector2f());
        Vector2f b = pose.transformPosition(x1, y1, new Vector2f());
        int ax = Math.round(a.x);
        int ay = Math.round(a.y + 0.25f);
        int bx = Math.round(b.x);
        int by = Math.round(b.y + 0.25f);
        if (bx <= ax || by <= ay) return false;
        pose.pushMatrix();
        pose.identity();
        g.enableScissor(ax, ay, bx, by);
        pose.popMatrix();
        return true;
    }

    // the box, with corners rounded by two pixels (the look of the kill feed's pills, one size up)
    private static void fillRoundedTop(GuiGraphics g, int x0, int y0, int x1, int y1, int c) {
        g.fill(x0 + 2, y0, x1 - 2, y0 + 1, c);
        g.fill(x0 + 1, y0 + 1, x1 - 1, y0 + 2, c);
        g.fill(x0, y0 + 2, x1, y1, c);
    }

    private static void fillRoundedBottom(GuiGraphics g, int x0, int y0, int x1, int y1, int c) {
        g.fill(x0, y0, x1, y1 - 2, c);
        g.fill(x0 + 1, y1 - 2, x1 - 1, y1 - 1, c);
        g.fill(x0 + 2, y1 - 1, x1 - 2, y1, c);
    }

    private static int argb(float alpha, int rgb) {
        int a = (int) (clamp01(alpha) * 255f);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    private static float easeOutCubic(float p) {
        float q = 1f - p;
        return 1f - q * q * q;
    }

    private static float easeInCubic(float p) {
        return p * p * p;
    }

    private static float easeInOutCubic(float p) {
        return p < 0.5f ? 4f * p * p * p : 1f - (float) Math.pow(-2f * p + 2f, 3) / 2f;
    }
}
