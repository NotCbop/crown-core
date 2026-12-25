package com.github.NGoedix.videoplayer.scoreboard;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Streamer mode on the sidebar. The server writes its lines as finished text, so this finds the parts to hide in them:
 * places, coins and gaps; other players' names; links. A covered part leaves a quiet block of its own width, and the
 * standings rows give up their order too, because the order alone says who leads.
 */
final class BoardCover {

    /** A stretch of a line: its text, or null for a block. */
    record Part(Component text, int x, int width) {}

    private record Span(int from, int to, String instead) {}

    private static final int SCORES = 1, NAMES = 2, SERVER = 4;

    /** Ace Race: " 2. Name.....+1.23" (a gap), " 1. Name.....00:12.35" (a time). */
    private static final Pattern RACE = Pattern.compile("^\\s*(\\d{1,2})\\.\\s*(.+?)\\.{2,}[^0-9+:-]{0,3}([+-]?\\d[\\d:.]*)\\s*$");
    /** A member of your team under its row in the lobby: a head and a name, set in. */
    private static final Pattern MEMBER = Pattern.compile("^\\s{4,}(?:[^A-Za-z0-9_\\s]+\\s*)?([A-Za-z0-9_]{3,16})\\s*$");
    /** "TEAM COINS: 120". */
    private static final Pattern COINS = Pattern.compile("^.*\\bCOINS\\b[^:]*:\\s*(\\S.*?)\\s*$", Pattern.CASE_INSENSITIVE);
    /** Your places in the rounds so far: "[4] [1] [/]". */
    private static final Pattern ROUND_PLACE = Pattern.compile("\\[(\\d{1,2})]");
    private static final Pattern LINK = Pattern.compile("(?:https?://)?[A-Za-z0-9-]{3,}(?:\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,6}(?::\\d+)?(?:/\\S*)?");
    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9_]{3,16}");

    private BoardCover() {}

    /** Which choices are on; when it changes the lines have to be gone over again. */
    static int mode() {
        return (StreamerMode.scores() ? SCORES : 0) | (StreamerMode.names() ? NAMES : 0) | (StreamerMode.server() ? SERVER : 0);
    }

    static List<BoardLine> apply(List<BoardLine> lines, Font font) {
        int mode = mode();
        if (mode == 0) return lines;
        Set<String> names = (mode & NAMES) != 0 ? otherPlayers() : Set.of();
        for (BoardLine line : lines) line.parts = parts(line, spans(line, mode, names), font);
        return (mode & SCORES) != 0 ? unranked(lines) : lines;
    }

    static void draw(GuiGraphics g, Font font, BoardLine line, int x, float alpha) {
        int white = Math.round(alpha * 255f) << 24 | 0xFFFFFF;
        for (Part part : line.parts) {
            if (part.text() == null) StreamerMode.block(g, x + part.x(), 0, part.width(), 7, Ink.NIGHT, alpha);
            else g.drawString(font, part.text(), x + part.x(), 0, white, false);
        }
    }

    // ---- finding ----

    private static List<Span> spans(BoardLine line, int mode, Set<String> names) {
        List<Span> out = new ArrayList<>();
        if ((mode & SCORES) != 0) scores(line, out);
        if ((mode & NAMES) != 0) names(line, names, out);
        if ((mode & SERVER) != 0 && line.team == null) {
            Matcher m = LINK.matcher(line.plain);
            while (m.find()) out.add(new Span(m.start(), m.end(), null));
        }
        out.sort(Comparator.comparingInt(Span::from));
        return out;
    }

    private static void scores(BoardLine line, List<Span> out) {
        if (line.team != null) {
            if (line.place >= 0) {
                int from = line.plain.indexOf(Integer.toString(line.place));
                out.add(new Span(from, line.plain.indexOf('.', from) + 1, null));
            }
            out.add(new Span(line.numStart, line.numEnd, null));
            return;
        }
        Matcher m = RACE.matcher(line.plain);
        if (m.matches()) {
            out.add(new Span(m.start(1), m.end(1) + 1, null));
            out.add(new Span(m.start(3), m.end(3), null));
            return;
        }
        m = COINS.matcher(line.plain);
        if (m.matches()) out.add(new Span(m.start(1), m.end(1), null));
        m = ROUND_PLACE.matcher(line.plain);
        while (m.find()) out.add(new Span(m.start(1), m.end(1), null));
    }

    /** Names of players who are here, and whatever stands where these boards put a name: its owner may have left. */
    private static void names(BoardLine line, Set<String> known, List<Span> out) {
        if (line.team != null) return;
        Matcher race = RACE.matcher(line.plain), member = MEMBER.matcher(line.plain);
        int from = -1, to = -1;
        if (race.matches()) {
            from = race.start(2);
            to = race.end(2);
        } else if (member.matches()) {
            from = member.start(1);
            to = member.end(1);
        }
        Matcher m = WORD.matcher(line.plain);
        while (m.find()) {
            boolean named = m.start() >= from && m.end() <= to;
            if (!named && !known.contains(m.group())) continue;
            String shown = StreamerMode.shown(m.group());
            if (!shown.equals(m.group())) out.add(new Span(m.start(), m.end(), shown));
        }
    }

    /** Everybody but you, as the server may spell them: some boards write names in capitals. */
    private static Set<String> otherPlayers() {
        Minecraft mc = Minecraft.getInstance();
        String self = mc.getUser().getName();
        Set<String> out = new HashSet<>();
        for (CrownState.Player p : CrownState.players().values()) out.add(p.name());
        if (mc.getConnection() != null) {
            for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) out.add(info.getProfile().name());
        }
        out.removeIf(self::equalsIgnoreCase);
        for (String name : List.copyOf(out)) out.add(name.toUpperCase(Locale.ROOT));
        return out;
    }

    // ---- laying out ----

    private static List<Part> parts(BoardLine line, List<Span> spans, Font font) {
        if (spans.isEmpty()) return List.of();
        List<Part> out = new ArrayList<>();
        int at = 0;
        for (Span span : spans) {
            if (span.from() < at) continue;
            if (span.from() > at) out.add(text(line, at, span.from(), font));
            int x = width(line, span.from(), font), w = width(line, span.to(), font) - x;
            Component instead = span.instead() == null ? null
                    : Component.literal(span.instead()).withStyle(line.styleAt(span.from()));
            // the columns after it stay where they are, so a stand-in has to fit
            boolean fits = instead != null && font.width(instead) <= w;
            out.add(fits ? new Part(instead, x, w) : new Part(null, x, Math.max(1, w - 1)));
            at = span.to();
        }
        if (at < line.plain.length()) out.add(text(line, at, line.plain.length(), font));
        return out;
    }

    private static Part text(BoardLine line, int from, int to, Font font) {
        Component slice = line.slice(from, to);
        return new Part(slice, width(line, from, font), font.width(slice));
    }

    private static int width(BoardLine line, int to, Font font) {
        return to == 0 ? 0 : font.width(line.slice(0, to));
    }

    // ---- order ----

    /** A standings row and what the lobby lists under it: the members of your team. */
    private record Block(BoardLine head, List<BoardLine> under) {}

    /** The standings rows in an order that says nothing: yours first, the others by name. All other lines keep their places. */
    private static List<BoardLine> unranked(List<BoardLine> lines) {
        List<Block> blocks = new ArrayList<>();
        Map<Integer, Integer> lengths = new HashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).team == null) continue;
            int end = i + 1;
            while (end < lines.size() && lines.get(end).team == null && lines.get(end).plain.startsWith("    ")) end++;
            blocks.add(new Block(lines.get(i), lines.subList(i + 1, end)));
            lengths.put(i, end - i);
        }
        if (blocks.size() < 2) return lines;
        blocks.sort(Comparator.comparing((Block b) -> !own(b.head())).thenComparing(b -> b.head().team));

        List<BoardLine> out = new ArrayList<>(lines.size());
        int next = 0;
        for (int i = 0; i < lines.size(); i++) {
            Integer length = lengths.get(i);
            if (length == null) {
                out.add(lines.get(i));
                continue;
            }
            Block block = blocks.get(next++);
            out.add(block.head());
            out.addAll(block.under());
            i += length - 1;
        }
        return out;
    }

    /** Your team's row: the server marks it yellow. */
    private static boolean own(BoardLine line) {
        CrownState.Team mine = CrownState.myTeam();
        if (mine != null) return mine.name().equalsIgnoreCase(line.team);
        TextColor colour = line.styleAt(Math.max(0, line.plain.length() - line.plain.stripLeading().length())).getColor();
        return colour != null && (colour.getValue() == 0xFFFF00 || colour.getValue() == 0xFFFF55);
    }
}
