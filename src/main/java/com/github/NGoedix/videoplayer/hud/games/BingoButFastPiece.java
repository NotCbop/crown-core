package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.moments.Moments;
import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * The team's bingo card: finished tiles carry the team's head as a stamp, a closed line turns to gold, and
 * the tiles that get the team to its next line are listed on a slip that slides out from behind the card.
 */
final class BingoButFastPiece {

    static final int WIDTH = 176, HEIGHT = 102;

    private static final int PITCH = 17, CELL = 16, GRID = 84;
    private static final int CARD_X = WIDTH - GRID - 6, CARD_Y = 5;
    private static final int GRID_X = CARD_X + 3, GRID_Y = HEIGHT - 3 - GRID;
    private static final int SLIP_W = CARD_X + 6, MAX_ROWS = 3;
    /** Room for the rows under the strip, and without it: long tasks need the strip's place. */
    private static final int MAX_ROWS_H = 63, TALL_ROWS_H = 83;
    /** The slip's height without its rows. */
    private static final int SLIP_TRIM = 13;
    private static final int WORDS_X = 24, WORDS_W = CARD_X - WORDS_X - 1;

    /** The checker of the game's own strip, dark enough for the items to stand out. */
    private static final int BOARD = 0x0B2F63, TILE = 0x164F96, TILE_ALT = 0x114381;
    private static final Component[] LETTERS = {Type.title("B"), Type.title("i"), Type.title("n"), Type.title("g"), Type.title("o")};

    private static final long STAMP_MS = 360, LINE_MS = 320, DEAL_MS = 320, NEWS_MS = 5000;
    /** How long a spectator without a player to follow looks at each team's card. */
    private static final long TURN_MS = 8000;
    private static final long INVENTORY_MS = 250;

    private final BingoButFastCard card = new BingoButFastCard();
    private final BingoButFastMap ownMap = new BingoButFastMap();
    private final long[] stampedAt = new long[BingoButFastCard.TILES];
    private final long[] lineAt = new long[BingoButFastCard.LINES.length];
    private final int[] inHand = new int[BingoButFastCard.TILES];

    private String team = "";
    private int stamps = -1;
    /** A new card was read and has not been drawn yet. */
    private boolean dealt;
    private long dealtAt;
    private long inventoryAt;

    private int wanted;
    private int[] rows = {};
    private Component slipTitle = Type.title("");
    private long rowsAt;
    private final Motion.Glide slipOut = new Motion.Glide(420f, 0f);
    private final Motion.Glide slipHeight = new Motion.Glide(420f, 0f);

    private final Motion.Glide newsOut = new Motion.Glide(380f, 0f);
    /** How far the strip stands above the bottom edge: always clear of the slip. */
    private final Motion.Glide newsRise = new Motion.Glide(260f, 0f);
    private long newsAt;
    private int newsTile = -1;
    private UUID newsBy;

    /** Nothing to draw: the server's tasks could not be read. */
    boolean blank(GameData data) {
        dealt |= card.read(data, WORDS_W);
        return card.blank();
    }

    void render(GuiGraphics g, GameData data, float alpha, long now) {
        dealt |= card.read(data, WORDS_W);
        if (dealt) {
            dealt = false;
            dealtAt = now;
            stamps = -1;
        }
        CrownState.Team shown = shownTeam(now);
        boolean own = shown != null && shown.equals(CrownState.myTeam());
        update(data, shown, own, now);

        if (shown != null && stamps >= 0) {
            makeRoom();
            slip(g, alpha, now);
            news(g, shown, own, alpha, now);
        }
        Kit.panel(g, CARD_X, CARD_Y, WIDTH - CARD_X, HEIGHT - CARD_Y, BOARD, alpha, 3, Kit.DIAGONAL, false);
        if (card.printed()) {
            tiles(g, shown, alpha, now);
            workers(g, shown, alpha);
        } else {
            back(g, alpha);
        }
        header(g, alpha, now);
    }

    // ---- what is on the card ----

    /** The watched player's team, else yours; staff and spectators see every team's card in turn. */
    private static CrownState.Team shownTeam(long now) {
        CrownState.Player subject = CrownState.player(Spectate.subject());
        CrownState.Team team = subject != null ? subject.teamInfo() : Spectate.watching() == null ? CrownState.myTeam() : null;
        List<CrownState.Team> all = CrownState.teams();
        if (team != null || all.isEmpty()) return team;
        return all.stream().sorted(Comparator.comparingInt(CrownState.Team::number)).toList().get((int) (now / TURN_MS % all.size()));
    }

    private void update(GameData data, CrownState.Team shown, boolean own, long now) {
        GameData.Bag sent = data.team(shown == null ? "" : shown.id());
        int fresh = !card.printed() || shown == null ? -1 : sent.has("m") ? sent.i("m", 0) : own ? ownMap.stamps(now) : -1;
        String id = shown == null ? "" : shown.id();
        if (!id.equals(team) || stamps < 0 || fresh < 0) {
            if (!id.equals(team)) {
                newsOut.snap(0f);
                slipOut.snap(0f);
            }
            team = id;
            showWhole(fresh, own, now);
        } else if (fresh != stamps) {
            add(fresh, sent, shown, own, now);
        }
        if (!own || Spectate.watching() != null) {
            Arrays.fill(inHand, 0);
        } else if (now - inventoryAt >= INVENTORY_MS) {
            inventoryAt = now;
            countInventory();
        }
    }

    /** Another card, or the first look at this one: its stamps run in quickly one after the other. */
    private void showWhole(int fresh, boolean own, long now) {
        stamps = fresh;
        newsTile = -1;
        int nth = 0;
        for (int i = 0; i < stampedAt.length; i++) if (fresh > 0 && BingoButFastCard.has(fresh, i)) stampedAt[i] = now + 30L * nth++;
        for (int i = 0; i < lineAt.length; i++) lineAt[i] = now + 30L * nth + 200;
        aim(own, now);
    }

    private void add(int fresh, GameData.Bag sent, CrownState.Team shown, boolean own, long now) {
        int before = stamps, added = fresh & ~before;
        stamps = fresh;
        for (int i = 0; i < stampedAt.length; i++) if (BingoButFastCard.has(added, i)) stampedAt[i] = now;
        for (int i = 0; i < lineAt.length; i++) {
            int line = BingoButFastCard.LINES[i];
            if ((fresh & line) == line && (before & line) != line) lineAt[i] = now + 260;
        }
        if (added != 0) {
            newsTile = sent.i("b", 31 - Integer.numberOfLeadingZeros(added));
            newsBy = uuid(sent.s("u", ""));
            newsAt = now;
            if (own && !Hud.editing) celebrate(before, fresh, shown);
        }
        aim(own, now);
    }

    /** Only the first line and the full card are worth interrupting for. */
    private static void celebrate(int before, int now, CrownState.Team team) {
        if (now == (1 << BingoButFastCard.TILES) - 1) {
            Moments.show("round_win", "Full card", "All 25 tiles stamped", team);
        } else if (BingoButFastCard.closedLines(before) == 0 && BingoButFastCard.closedLines(now) > 0) {
            Moments.show("round_win", "First line closed", "", team);
        }
    }

    /** Decides which tiles go on the slip. Further than three tiles from a line there is nothing to point at yet. */
    private void aim(boolean own, long now) {
        int nearest = stamps < 0 ? 0 : BingoButFastCard.toNearestLine(stamps);
        int next = nearest == 0 || nearest > MAX_ROWS ? 0 : BingoButFastCard.wanted(stamps, wanted);
        if (next == wanted) return;
        wanted = next;
        if (next == 0) return;
        Integer[] order = new Integer[Integer.bitCount(next)];
        for (int i = 0, n = 0; i < BingoButFastCard.TILES; i++) if (BingoButFastCard.has(next, i)) order[n++] = i;
        Arrays.sort(order, Comparator.comparingInt(i -> -BingoButFastCard.closes(stamps, i)));
        rows = fitting(order, own ? TALL_ROWS_H : MAX_ROWS_H);
        slipTitle = Type.title(nearest == 1 ? "Closes a line" : nearest + " from a line");
        rowsAt = now;
    }

    /** As many tasks as fit in full: one that is left out is still marked on the card, half a sentence helps nobody. */
    private int[] fitting(Integer[] order, int room) {
        int[] out = new int[Math.min(MAX_ROWS, order.length)];
        int n = 0, height = 0;
        for (int i : order) {
            int h = rowHeight(card.tile(i));
            if (n == out.length || n > 0 && height + h > room) continue;
            out[n++] = i;
            height += h;
        }
        return Arrays.copyOf(out, n);
    }

    private int rowsHeight() {
        int h = 0;
        for (int i : rows) h += rowHeight(card.tile(i));
        return h;
    }

    private int rowHeight(BingoButFastCard.Tile tile) {
        return tile == null ? 0 : Math.max(CELL, tile.words().size() * 9) + (tile.words().size() > 2 ? 4 : 3);
    }

    /** The server wants one full stack, so it is your biggest stack that counts. */
    private void countInventory() {
        Arrays.fill(inHand, 0);
        if (Minecraft.getInstance().player == null) return;
        Inventory inventory = Minecraft.getInstance().player.getInventory();
        for (int i = 0; i < inHand.length; i++) {
            BingoButFastCard.Tile tile = card.tile(i);
            if (tile == null || !tile.held() || tile.icon().isEmpty()) continue;
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (stack.is(tile.icon().getItem())) inHand[i] = Math.max(inHand[i], stack.getCount());
            }
        }
    }

    private static UUID uuid(String s) {
        try {
            return s.isEmpty() ? null : UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ---- the card ----

    private static int cellX(int i) {
        return GRID_X + i % BingoButFastCard.SIZE * PITCH;
    }

    private static int cellY(int i) {
        return GRID_Y + i / BingoButFastCard.SIZE * PITCH;
    }

    /** One letter above each column, as on any bingo card. */
    private void header(GuiGraphics g, float alpha, long now) {
        float glint = card.printed() ? Motion.progress(now, dealtAt, 200, 900) : -1f;
        Kit.plate(g, CARD_X + 2, 0, WIDTH - CARD_X - 4, 14, alpha, Kit.BOTTOM, glint < 1f && !Motion.reduced() ? glint : -1f);
        for (int i = 0; i < LETTERS.length; i++) Kit.plateText(g, LETTERS[i], cellX(i) + CELL / 2f, 3, alpha, Type.CENTER);
    }

    /** Before the cards are dealt they lie face down: empty tiles under the game's icon. */
    private static void back(GuiGraphics g, float alpha) {
        Draw.begin();
        for (int i = 0; i < BingoButFastCard.TILES; i++) {
            Draw.fill(g, cellX(i), cellY(i), cellX(i) + CELL, cellY(i) + CELL, Ink.a(alpha, i % 2 == 0 ? TILE : TILE_ALT));
        }
        Draw.end(g);
        Games.of("bbf").drawIcon(g, GRID_X + 18, GRID_Y + 18, 48, alpha);
    }

    private void tiles(GuiGraphics g, CrownState.Team shown, float alpha, long now) {
        for (int i = 0; i < BingoButFastCard.TILES; i++) {
            int x = cellX(i), y = cellY(i);
            float dealt = Motion.progress(now, dealtAt, 45L * (i % 5 + i / 5), DEAL_MS);
            boolean stamped = shown != null && stamps > 0 && BingoButFastCard.has(stamps, i);
            float stamp = stamped ? Motion.progress(now, stampedAt[i], 0, STAMP_MS) : 0f;
            int ground = i % 2 == 0 ? TILE : TILE_ALT;
            g.fill(x, y, x + CELL, y + CELL, Ink.a(alpha, ground));
            BingoButFastCard.Tile tile = card.tile(i);
            if (stamp < 1f && tile != null) {
                item(g, tile.icon(), x, y, Motion.out(dealt), alpha * (1f - stamp));
                if (inHand[i] > 0 && inHand[i] < tile.amount()) progress(g, x, y, inHand[i] / (float) tile.amount(), alpha);
            }
            if (stamp > 0f) stamp(g, shown, x, y, stamp, gold(i, now), alpha);
            else if (BingoButFastCard.has(wanted, i)) mark(g, x, y, alpha * Motion.progress(now, rowsAt, 0, 300));
        }
    }

    /** Items cannot be drawn see-through, so they grow in and out instead of fading. */
    private static void item(GuiGraphics g, ItemStack icon, float x, float y, float size, float alpha) {
        if (icon.isEmpty()) {
            Icon.sized(g, "star", x, y, CELL, alpha * size);
            return;
        }
        float s = size * Math.min(1f, alpha * 1.25f);
        if (s < 0.1f) return;
        g.pose().pushMatrix();
        g.pose().translate(x + CELL / 2f, y + CELL / 2f);
        if (s < 1f) g.pose().scale(s, s);
        g.pose().translate(-CELL / 2f, -CELL / 2f);
        g.renderFakeItem(icon, 0, 0);
        g.pose().popMatrix();
    }

    private static void stamp(GuiGraphics g, CrownState.Team team, int x, int y, float p, float gold, float alpha) {
        int rgb = Ink.light(team.rgb(), 0.5f);
        int top = Ink.mix(Ink.light(rgb, 0.16f), Ink.GOLD_LIGHT, gold), bottom = Ink.mix(rgb, Ink.GOLD_WARM, gold);
        float a = alpha * Math.min(1f, p * 2f);
        // the gold also fills the gaps around the tile, so that the tiles of a line join up
        if (gold > 0f) g.fill(x - 1, y - 1, x + CELL + 1, y + CELL + 1, Ink.a(a * gold, Ink.GOLD));
        Draw.rect(g, x, y, CELL, CELL, Ink.a(a, top), Ink.a(a, bottom));
        g.fill(x, y, x + CELL, y + 1, Ink.a(a, Ink.light(top, 0.6f)));
        g.fill(x, y + CELL - 1, x + CELL, y + CELL, Ink.a(a, Ink.dark(bottom, 0.3f)));
        float s = Motion.reduced() ? 1f : Motion.lerp(1.7f, 1f, Motion.out(p));
        g.pose().pushMatrix();
        g.pose().translate(x + CELL / 2f, y + CELL / 2f);
        g.pose().scale(s, s);
        Teams.emblem(g, team, -CELL / 2f, -CELL / 2f, CELL, false, a);
        g.pose().popMatrix();
    }

    /** White brackets in the corners of a tile to go for; gold is for lines that are closed. */
    private static void mark(GuiGraphics g, int x, int y, float alpha) {
        int white = Ink.a(alpha, Ink.WHITE);
        int r = x + CELL, b = y + CELL;
        for (int cx : new int[]{x, r - 4}) {
            g.fill(cx, y, cx + 4, y + 1, white);
            g.fill(cx, b - 1, cx + 4, b, white);
        }
        for (int cy : new int[]{y + 1, b - 4}) {
            g.fill(x, cy, x + 1, cy + 3, white);
            g.fill(r - 1, cy, r, cy + 3, white);
        }
    }

    private static void progress(GuiGraphics g, int x, int y, float value, float alpha) {
        Kit.gauge(g, x + 1, y + CELL - 5, CELL - 2, 4, value, Ink.GOOD, BOARD, alpha);
    }

    /** Faces of teammates on the counted task they are in the middle of. */
    private void workers(GuiGraphics g, CrownState.Team shown, float alpha) {
        if (shown == null) return;
        int[] onTile = new int[BingoButFastCard.TILES];
        for (CrownState.Player p : shown.players()) {
            CrownState.Vital vital = CrownState.vital(p.id());
            if (vital == null || vital.extra().isEmpty()) continue;
            int i = card.counted(vital.extra());
            if (i < 0 || stamps >= 0 && BingoButFastCard.has(stamps, i)) continue;
            int x = cellX(i), y = cellY(i);
            if (onTile[i] == 0) progress(g, x, y, Integer.parseInt(vital.extra().substring(0, vital.extra().indexOf('/'))) / (float) card.tile(i).amount(), alpha);
            Heads.framed(g, p.id(), p.name(), x + CELL - 8 - 7 * onTile[i]++, y - 2, 8, shown.rgb(), false, alpha);
        }
    }

    /** How far a stamped tile has turned to gold: a closed line does so tile by tile. */
    private float gold(int tile, long now) {
        float most = 0f;
        for (int i = 0; i < lineAt.length; i++) {
            int line = BingoButFastCard.LINES[i];
            if ((stamps & line) != line || !BingoButFastCard.has(line, tile)) continue;
            int nth = Integer.bitCount(line & (1 << tile) - 1);
            most = Math.max(most, Motion.progress(now, lineAt[i], 80L * nth, LINE_MS));
        }
        return most;
    }

    // ---- beside the card ----

    /** The strip goes up before the slip comes out, and comes down only after it has gone. */
    private void makeRoom() {
        float height = slipHeight.to(rowsHeight() + SLIP_TRIM);
        float needed = wanted == 0 ? 0f : rowsHeight() + SLIP_TRIM + 8f;
        if (newsOut.get() < 0.05f) newsRise.snap(needed);
        boolean clear = newsRise.to(needed) > needed - 3f;
        if (slipOut.to(wanted != 0 && clear ? 1f : 0f) > 0.05f) newsRise.snap(Math.max(newsRise.get(), height + 8f));
    }

    private void slip(GuiGraphics g, float alpha, long now) {
        float out = slipOut.get();
        int h = Math.round(slipHeight.get());
        if (out <= 0.01f) return;
        g.pose().pushMatrix();
        g.pose().translate(Math.round((1f - out) * SLIP_W), 0f);
        int y = HEIGHT - h;
        float a = alpha * Math.min(1f, out * 2f);
        Kit.panel(g, 0, y, SLIP_W, h, Ink.NIGHT, a, 3, Kit.BL, false);
        float text = a * Motion.progress(now, rowsAt, 60, 260);
        int ry = y + 11;
        for (int i : rows) {
            BingoButFastCard.Tile tile = card.tile(i);
            int rowH = rowHeight(tile);
            // while the slip is still growing, a row waits until there is room for it
            if (tile != null && ry + rowH <= HEIGHT + 1) row(g, tile, i == rows[0], ry, rowH, text);
            ry += rowH;
        }
        int plate = Type.width(slipTitle) + 14;
        Kit.plate(g, 5, y - 6, plate, 14, a, Kit.BOTTOM, -1f);
        Kit.plateText(g, slipTitle, 12, y - 3, a, Type.LEFT);
        g.pose().popMatrix();
    }

    private void row(GuiGraphics g, BingoButFastCard.Tile tile, boolean first, int y, int h, float alpha) {
        if (!first) g.fill(5, y - 2, CARD_X - 4, y - 1, Ink.a(alpha * 0.8f, Ink.light(Ink.NIGHT, 0.14f)));
        int lines = tile.words().size();
        int iy = y + (h - 3 - CELL) / 2;
        item(g, tile.icon(), 5, iy, 1f, alpha);
        if (tile.count() > 1) Type.on(g, Type.title(Integer.toString(tile.count())), 23, iy + 9, Ink.a(alpha, Ink.WHITE), Ink.INK, Type.RIGHT);
        int ty = y + (h - 2 - lines * 9) / 2 + (lines == 1 ? 1 : 0);
        for (Component line : tile.words()) {
            Type.on(g, line, WORDS_X, ty, Ink.a(alpha, Ink.CREAM), Ink.NIGHT, Type.LEFT);
            ty += 9;
        }
    }

    /** Who stamped the last tile; for a card that is not yours, whose it is in between. */
    private void news(GuiGraphics g, CrownState.Team shown, boolean own, float alpha, long now) {
        CrownState.Player by = CrownState.player(newsBy);
        boolean recent = newsTile >= 0 && by != null && now - newsAt < NEWS_MS && (wanted == 0 || rowsHeight() <= MAX_ROWS_H);
        float out = newsOut.to(recent || !own ? 1f : 0f);
        if (out <= 0.01f) return;
        float a = alpha * Math.min(1f, out * 2f);
        g.pose().pushMatrix();
        g.pose().translate((1f - out) * 40f, Math.round(HEIGHT - newsRise.get() - 18f));
        Kit.strip(g, 9, 2, CARD_X - 6, 14, shown.rgb(), a, 0);
        int ink = Ink.a(a, Ink.textOn(shown.rgb()));
        boolean tile = by != null && newsTile >= 0 && card.tile(newsTile) != null && (recent || own);
        if (tile) {
            Heads.framed(g, by.id(), by.name(), 0, 0, 16, shown.rgb(), false, a);
            // a long name takes the item's place: the stamp itself shows which tile it was
            boolean room = Type.width(Type.title(by.shownName())) <= CARD_X - 41;
            Type.on(g, Type.fit(by.shownName(), Type.TITLE, CARD_X - 23), 21, 5, ink, shown.rgb(), Type.LEFT);
            if (room) item(g, card.tile(newsTile).icon(), CARD_X - 19, 1, 1f, a);
        } else {
            Teams.emblem(g, shown, 1, 0, 18, false, a);
            Type.on(g, Type.fit(shown.name(), Type.TITLE, CARD_X - 23), 21, 5, ink, shown.rgb(), Type.LEFT);
        }
        g.pose().popMatrix();
    }
}
