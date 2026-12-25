package com.github.NGoedix.videoplayer.scoreboard;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.StringDecomposer;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One line of the sidebar exactly as the game would draw it (its name and score components), plus what it says when
 * it is a team standings row. Those are recognised by their shape, the way the server's scoreboard writes them
 * ({@code scoreboardManager.sk}, {@code scoreboards/hub.sk}):
 * <pre>  " 1. &lt;icon&gt; &lt;team name&gt;.......1234&lt;coin&gt;"</pre>
 * with {@code " - "} or {@code " → "} in place of the placement, and {@code "???"} for hidden scores. Anything else is
 * a plain line and is drawn as it comes.
 */
final class BoardLine {

    // At least two dots before the points, and nothing with ':' or '.' after them: Ace Race's race rows look much the
    // same (" 1. Name.....00:12.35", " 2. Name.....+1.23") but carry a time, and must stay plain lines.
    private static final Pattern STANDING = Pattern.compile(
            "^\\s*(?:(\\d{1,2})\\.|-|\u2192)\\s*(.+?)\\.{2,}[^0-9?.:]{0,3}(\\d{1,15}|\\?{3})[^0-9:.]*$");

    record Run(String text, Style style) {}

    final Component name;
    final Component score;
    final int nameWidth;
    final int scoreWidth;
    final String plain;
    private final List<Run> runs;

    /** The team on a standings row; null on any other line. */
    final String team;
    /** Its placement, -1 when the row shows none. */
    final int place;
    /** Its points, -1 when hidden ("???"). */
    final long coins;
    /** Where the points sit in {@link #plain}. */
    final int numStart;
    final int numEnd;
    /** The team's colour (0xRRGGBB), -1 when the name has none. */
    final int teamColor;

    /** The line in pieces when streamer mode covers something in it (see {@link BoardCover}); else empty. */
    List<BoardCover.Part> parts = List.of();

    private Component prefix;
    private Component suffix;

    private BoardLine(Component name, Component score, Font font) {
        this.name = name;
        this.score = score;
        this.nameWidth = font.width(name);
        this.scoreWidth = font.width(score);

        // The text as it is drawn: legacy "§x" codes applied and taken out. They matter here: the board library
        // names each line after a colour code ("§0".."§f") that ends up at the end of the line, and a digit in it
        // used to be read as the team's points.
        List<Run> parts = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        StringBuilder run = new StringBuilder();
        Style[] runStyle = {null};
        StringDecomposer.iterateFormatted(name, Style.EMPTY, (index, style, codePoint) -> {
            if (runStyle[0] != null && !style.equals(runStyle[0])) {
                parts.add(new Run(run.toString(), runStyle[0]));
                run.setLength(0);
            }
            runStyle[0] = style;
            run.appendCodePoint(codePoint);
            sb.appendCodePoint(codePoint);
            return true;
        });
        if (run.length() > 0) parts.add(new Run(run.toString(), runStyle[0]));
        this.runs = parts;
        this.plain = sb.toString();

        String team = null;
        int place = -1;
        long coins = -1;
        int numStart = -1;
        int numEnd = -1;
        int teamColor = -1;
        Matcher m = STANDING.matcher(plain);
        if (m.matches()) {
            team = m.group(2).strip();
            if (m.group(1) != null) place = Integer.parseInt(m.group(1));
            String num = m.group(3);
            if (!num.startsWith("?")) {
                try {
                    coins = Long.parseLong(num);
                } catch (NumberFormatException e) {
                    coins = -1;
                }
            }
            numStart = m.start(3);
            numEnd = m.end(3);
            // the team's colour: that of the last letter of its name
            TextColor c = styleAt(m.end(2) - 1).getColor();
            if (c != null) teamColor = c.getValue() & 0xFFFFFF;
            if (team.isEmpty()) team = null;
        }
        this.team = team;
        this.place = place;
        this.coins = coins;
        this.numStart = numStart;
        this.numEnd = numEnd;
        this.teamColor = teamColor;
    }

    static BoardLine of(Component name, Component score, Font font) {
        return new BoardLine(name, score, font);
    }

    /** The style of the character at {@code index} of {@link #plain}. */
    Style styleAt(int index) {
        int at = 0;
        for (Run r : runs) {
            if (index < at + r.text().length()) return r.style();
            at += r.text().length();
        }
        return runs.isEmpty() ? Style.EMPTY : runs.get(runs.size() - 1).style();
    }

    /** Characters {@code from}..{@code to} of the line, each keeping its own style. */
    Component slice(int from, int to) {
        MutableComponent out = Component.empty();
        int at = 0;
        for (Run r : runs) {
            int a = Math.max(from, at);
            int b = Math.min(to, at + r.text().length());
            if (a < b) out.append(Component.literal(r.text().substring(a - at, b - at)).withStyle(r.style()));
            at += r.text().length();
        }
        return out;
    }

    /** Everything before the points (placement, team, dots). */
    Component prefix() {
        if (prefix == null) prefix = slice(0, numStart);
        return prefix;
    }

    /** Everything after the points (the coin icon). */
    Component suffix() {
        if (suffix == null) suffix = slice(numEnd, plain.length());
        return suffix;
    }

    /** {@code value} drawn the way the points on this line are. */
    Component number(long value) {
        return Component.literal(Long.toString(value)).withStyle(styleAt(numStart));
    }
}
