package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.GameData;
import com.google.gson.JsonElement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The printed side of the bingo card, and the arithmetic of its twelve lines. */
final class BingoButFastCard {

    static final int SIZE = 5, TILES = 25;
    /** Five rows, five columns, two diagonals; one bit per tile, row by row. */
    static final int[] LINES = new int[12];

    static {
        for (int i = 0; i < SIZE; i++) {
            line(i, i * SIZE, 1);
            line(SIZE + i, i, SIZE);
        }
        line(10, 0, SIZE + 1);
        line(11, SIZE - 1, SIZE - 1);
    }

    /**
     * @param amount how many are needed, 1 for tasks without a count
     * @param held   the count is a stack in the inventory
     * @param count  the "16x" of the name, drawn on the item like the size of a stack; 0 without one
     * @param words  the rest of the name, on as many lines of the slip as it needs
     */
    record Tile(ItemStack icon, String name, int amount, boolean held, int count, List<Component> words) {}

    /** "16x Coal", "Break 16x Sand". */
    private static final Pattern COUNT = Pattern.compile("\\b(\\d{1,3})x ");

    private final Tile[] tiles = new Tile[TILES];
    private JsonElement source;
    private boolean printed;

    private static void line(int index, int first, int step) {
        for (int i = 0; i < SIZE; i++) LINES[index] |= 1 << first + i * step;
    }

    /** Takes over the server's card; does nothing while it stays the same. True when a new one was dealt. */
    boolean read(GameData data, int wordsWidth) {
        JsonElement now = data.all().json().get("c");
        if (now == source) return false;
        boolean same = now != null && now.equals(source);
        source = now;
        if (same) return false;
        printed = false;
        Arrays.fill(tiles, null);
        List<GameData.Bag> sent = data.all().bags("c");
        for (int i = 0; i < Math.min(TILES, sent.size()); i++) {
            GameData.Bag b = sent.get(i);
            String name = b.s("n", "");
            if (name.isEmpty()) continue;
            Matcher count = COUNT.matcher(name);
            boolean counted = count.find();
            tiles[i] = new Tile(icon(b.s("i", "")), name, b.i("a", 1), b.b("h", false),
                    counted ? Integer.parseInt(count.group(1)) : 0, wrap(counted ? count.replaceFirst("") : name, wordsWidth));
            printed = true;
        }
        return printed;
    }

    /** False until the cards are dealt. */
    boolean printed() {
        return printed;
    }

    /** The server has sent something, but no task could be read from it. */
    boolean blank() {
        return source != null && !printed;
    }

    /** Null for an empty tile. */
    Tile tile(int i) {
        return tiles[i];
    }

    private static ItemStack icon(String id) {
        Identifier key = id.isEmpty() ? null : Identifier.tryParse(id);
        return key == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(key).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    private static List<Component> wrap(String name, int width) {
        List<Component> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : name.split(" ")) {
            String longer = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && Type.width(Type.body(longer)) > width) {
                out.add(Type.fit(line.toString(), FontDescription.DEFAULT, width));
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(longer);
            }
        }
        out.add(Type.fit(line.toString(), FontDescription.DEFAULT, width));
        return List.copyOf(out);
    }

    // ---- lines ----

    static boolean has(int stamps, int tile) {
        return (stamps & 1 << tile) != 0;
    }

    static int closedLines(int stamps) {
        int n = 0;
        for (int line : LINES) if ((stamps & line) == line) n++;
        return n;
    }

    private static int missing(int stamps, int line) {
        return Integer.bitCount(LINES[line] & ~stamps);
    }

    /** How many tiles the nearest open line still needs; 0 when every line is closed. */
    static int toNearestLine(int stamps) {
        int best = 0;
        for (int i = 0; i < LINES.length; i++) {
            int m = missing(stamps, i);
            if (m > 0 && (best == 0 || m < best)) best = m;
        }
        return best;
    }

    /**
     * The tiles worth doing next, one bit each: every tile that closes a line by itself, or else what one nearest line
     * still needs. {@code before} is the last answer: of two lines that are equally near, the one shown stays.
     */
    static int wanted(int stamps, int before) {
        int nearest = toNearestLine(stamps), first = 0, all = 0;
        if (nearest == 0) return 0;
        for (int i = 0; i < LINES.length; i++) {
            if (missing(stamps, i) != nearest) continue;
            int open = LINES[i] & ~stamps;
            all |= open;
            if (first == 0 || (open & ~before) == 0 && (first & ~before) != 0) first = open;
        }
        return nearest == 1 ? all : first;
    }

    /** Lines a tile would close right now. */
    static int closes(int stamps, int tile) {
        return closedLines(stamps | 1 << tile) - closedLines(stamps);
    }

    /** The tile a teammate's "12/32 dirt" is about, or -1. */
    int counted(String amountAndWord) {
        int slash = amountAndWord.indexOf('/'), space = amountAndWord.indexOf(' ');
        if (slash <= 0 || space < slash) return -1;
        String of = amountAndWord.substring(slash + 1, space), word = amountAndWord.substring(space);
        for (int i = 0; i < TILES; i++) {
            Tile t = tiles[i];
            if (t != null && t.amount() > 1 && of.equals(String.valueOf(t.amount())) && t.name().toLowerCase(Locale.ROOT).endsWith(word)) return i;
        }
        return -1;
    }
}
