package com.github.NGoedix.videoplayer.tab;

import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;

import java.util.List;

/**
 * Where everything goes, worked out from the room there is. Coordinates are relative to the ladder's own pose, which
 * is twice as big on a screen where the interface is tiny.
 */
record Plan(int zoom, int x, int w, int top, int rungsTop, int rungH, int ownExtra, int[] tops, int footerY,
            int nameW, int cells, int cellsX, int cellW, int gainW, int coinW, boolean bigOwn) {

    static final int HEADER = 20, FOOTER = 13, SLANT = 8;
    /** Room for the places that stick out on the left. */
    static final int OUT = 20;
    /** Where the team's name starts: after its head. */
    static final int NAME_X = 25;
    private static final int MAX_W = 700, MAX_RUNG = 26, MIN_RUNG = 13, TIGHT = 17, MAX_EXTRA = 12;

    int rungBottom(int slot, boolean own) {
        return tops[slot] + rungH + (own ? ownExtra : 0);
    }

    /** The rungs are so low that there is no room between them: only your own two gaps are told, inside your rung. */
    boolean tight() {
        return rungH < TIGHT;
    }

    /** Where the gaps between teams end on the right. */
    int linkRight() {
        return w - SLANT - 2;
    }

    /** Where the names of the players have to end. */
    int cellsEnd() {
        return cellsX + cells * cellW - 4;
    }

    /** The edge the coins are lined up on. */
    int right() {
        return w - SLANT - 4;
    }

    /**
     * @param ownSlot  the slot of your team, -1 without one
     * @param ownLines lines under the names in your own rung, 0 to 2
     */
    static Plan of(int guiW, int guiH, List<CrownState.Team> teams, int ownSlot, int ownLines, int cells, boolean hidden, boolean gains) {
        int zoom = guiW >= 1500 && guiH >= 800 ? 2 : 1;
        guiW /= zoom;
        guiH /= zoom;
        int w = Math.min(MAX_W, guiW - (guiW >= 600 ? 56 : OUT + 8)), x = Math.max(OUT, (guiW - w) / 2);

        // Height: the largest rungs that fit, then what is left is shared out as distance between them.
        int n = teams.size(), top = 5, bottom = guiH >= 320 ? 40 : 4;
        int room = guiH - top - HEADER - 5 - 5 - FOOTER - bottom;
        int ownExtra = ownSlot < 0 ? 0 : ownLines == 2 ? 16 : ownLines == 1 ? 10 : 6;
        int h = MAX_RUNG;
        while (h > MIN_RUNG && need(n, h, ownExtra) > room) h--;
        // Low rungs tell your two gaps inside your own, above and below its coins.
        if (h < TIGHT && ownSlot >= 0 && !hidden) ownExtra = 16;
        int gap = gapFor(h), spare = Math.max(0, room - need(n, h, ownExtra));
        int[] tops = new int[Math.max(1, n)];
        int y = top + HEADER + 5, rungsTop = y;
        double weights = 0;
        for (int i = 0; i + 1 < n; i++) weights += weight(teams, i);
        for (int i = 0; i < n; i++) {
            tops[i] = y;
            int extra = hidden || weights <= 0 || i + 1 >= n ? 0 : (int) Math.min(MAX_EXTRA, spare * weight(teams, i) / weights);
            y += h + (i == ownSlot ? ownExtra : 0) + (i + 1 < n ? gap + extra : 0);
        }
        int footerY = n == 0 ? y : y + 5;
        // A short list hangs a little lower instead of clinging to the top edge.
        int drop = Math.max(0, Math.min(40, (guiH - bottom - footerY - FOOTER) / 3));
        for (int i = 0; i < tops.length; i++) tops[i] += drop;

        // Width: names of players matter most, so the gain goes first when it gets tight, then the team's name.
        int nameW = 0, coinW = 0, gainW = 0;
        long most = 0;
        for (CrownState.Team t : teams) {
            nameW = Math.max(nameW, Type.width(Type.title(t.name())));
            most = Math.max(most, t.coins());
            if (gains && t.game() != 0) gainW = Math.max(gainW, Type.width(Type.title(Type.signed(t.game()))) + 7);
        }
        if (h < TIGHT) gainW = 0;
        nameW = Math.min(nameW, 84) + 8;
        if (!hidden) coinW = Type.width(Type.title(Type.number(most))) + 12;
        boolean big = w >= 400 && ownSlot >= 0 && !hidden;
        int own = big ? Type.width(Type.title(Type.number(teams.get(ownSlot).coins()))) * 2 + 2 + (gainW > 0 ? gainW + 3 : 0) : 0;
        int edge = SLANT + 4;
        int right = Math.max(coinW + gainW, own) + edge;
        cells = Math.max(1, cells);
        int cell = (w - NAME_X - nameW - right - 4) / cells;
        if (cell < 50 && gainW > 0 && h >= TIGHT) {
            gainW = 0;
            right = coinW + edge;
            big = false;
            cell = (w - NAME_X - nameW - right - 4) / cells;
        }
        if (cell < 62) {
            nameW = 0;
            cell = (w - NAME_X - right - 4) / cells;
        }
        return new Plan(zoom, x, w, top + drop, rungsTop + drop, h, ownExtra, tops, footerY + drop,
                nameW, cells, NAME_X + nameW, cell, gainW, coinW, big);
    }

    private static int need(int n, int h, int ownExtra) {
        return n * h + ownExtra + Math.max(0, n - 1) * gapFor(h);
    }

    private static int gapFor(int h) {
        return h < TIGHT ? 2 : 3;
    }

    /** Root of the gap in coins, so one runaway team does not eat all the distance. */
    private static double weight(List<CrownState.Team> teams, int i) {
        return Math.sqrt(Math.max(0, teams.get(i).coins() - teams.get(i + 1).coins()));
    }
}
