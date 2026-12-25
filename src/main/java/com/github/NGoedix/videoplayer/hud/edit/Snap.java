package com.github.NGoedix.videoplayer.hud.edit;

import com.github.NGoedix.videoplayer.scoreboard.BoardLayout;

import java.util.ArrayList;
import java.util.List;

/** Finds the line a dragged box wants to stick to, for one axis at a time. */
final class Snap {

    /** How close (GUI pixels) a box has to come. */
    private static final float REACH = 5f;
    /** Room left between two neighbours, and between a box and the screen's edge. */
    static final int GAP = 4;
    static final int HOTBAR_HALF = 91;
    static final int HOTBAR_H = 22;
    /** The hotbar with hearts, hunger and experience on top. */
    static final int BARS_H = 40;

    /**
     * @param part which part of the box goes there: 0 its start, 0.5 its middle, 1 its end
     * @param at   where that part ends up
     * @param line where the guide is drawn
     */
    private record Rule(float part, float at, float line) {}

    /** @param start the box's new left or top, {@code line} the guide that caused it */
    record Hit(float start, float line) {}

    private Snap() {}

    static Hit across(Element moved, float left, int guiW, List<Element> others) {
        List<Rule> rules = new ArrayList<>();
        screen(rules, moved, guiW);
        float hot = guiW / 2f - HOTBAR_HALF, hotEnd = guiW / 2f + HOTBAR_HALF;
        neighbour(rules, hot, hotEnd);
        for (Element o : others) neighbour(rules, o.x, o.x + o.w);
        return nearest(rules, left, moved.w);
    }

    static Hit down(Element moved, float top, int guiH, List<Element> others) {
        List<Rule> rules = new ArrayList<>();
        screen(rules, moved, guiH);
        rules.add(new Rule(1f, guiH - HOTBAR_H - GAP, guiH - HOTBAR_H));
        rules.add(new Rule(1f, guiH - BARS_H - GAP, guiH - BARS_H));
        for (Element o : others) neighbour(rules, o.y, o.y + o.h);
        return nearest(rules, top, moved.h);
    }

    private static void screen(List<Rule> rules, Element moved, int size) {
        int gap = moved instanceof BoardElement ? BoardLayout.MARGIN : GAP;
        rules.add(new Rule(0f, gap, gap));
        rules.add(new Rule(0.5f, size / 2f, size / 2f));
        rules.add(new Rule(1f, size - gap, size - gap));
    }

    private static void neighbour(List<Rule> rules, float from, float to) {
        rules.add(new Rule(0f, from, from));
        rules.add(new Rule(1f, to, to));
        rules.add(new Rule(0f, to + GAP, to));
        rules.add(new Rule(1f, from - GAP, from));
        rules.add(new Rule(0.5f, (from + to) / 2f, (from + to) / 2f));
    }

    private static Hit nearest(List<Rule> rules, float start, float size) {
        Hit best = null;
        float reach = REACH;
        for (Rule r : rules) {
            float snapped = r.at() - r.part() * size, d = Math.abs(snapped - start);
            if (d < reach) {
                reach = d;
                best = new Hit(snapped, r.line());
            }
        }
        return best;
    }
}
