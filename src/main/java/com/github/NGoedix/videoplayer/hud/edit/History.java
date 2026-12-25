package com.github.NGoedix.videoplayer.hud.edit;

import com.github.NGoedix.videoplayer.kit.Motion;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Undo and redo over the whole layout. */
final class History {

    private static final int DEPTH = 100;
    /** Quick repeats of the same small step (nudges, wheel clicks) are undone together. */
    private static final long TOGETHER = 800;

    private final List<Element> elements;
    private final Deque<Map<String, Spot>> undo = new ArrayDeque<>();
    private final Deque<Map<String, Spot>> redo = new ArrayDeque<>();
    private Map<String, Spot> before;
    private String lastKind = "";
    private long lastAt;

    History(List<Element> elements) {
        this.elements = elements;
    }

    Map<String, Spot> capture() {
        Map<String, Spot> all = new LinkedHashMap<>();
        for (Element e : elements) all.put(e.key, e.spot());
        return all;
    }

    void begin() {
        before = capture();
    }

    /**
     * Ends what {@link #begin} started.
     *
     * @param kind names a small repeatable step, or "" for something that stands alone
     * @return whether anything changed
     */
    boolean end(String kind) {
        if (before == null) return false;
        Map<String, Spot> was = before;
        before = null;
        if (same(was, capture())) return false;
        long now = Motion.now();
        boolean joins = !kind.isEmpty() && kind.equals(lastKind) && now - lastAt < TOGETHER && redo.isEmpty();
        lastKind = kind;
        lastAt = now;
        redo.clear();
        if (!joins) {
            undo.push(was);
            if (undo.size() > DEPTH) undo.removeLast();
        }
        return true;
    }

    boolean canUndo() {
        return !undo.isEmpty();
    }

    boolean canRedo() {
        return !redo.isEmpty();
    }

    boolean undo() {
        return step(undo, redo);
    }

    boolean redo() {
        return step(redo, undo);
    }

    private boolean step(Deque<Map<String, Spot>> from, Deque<Map<String, Spot>> to) {
        if (from.isEmpty()) return false;
        to.push(capture());
        Map<String, Spot> target = from.pop();
        for (Element e : elements) e.spot(target.getOrDefault(e.key, e.spot()));
        lastKind = "";
        return true;
    }

    private static boolean same(Map<String, Spot> a, Map<String, Spot> b) {
        for (Map.Entry<String, Spot> e : a.entrySet()) if (!e.getValue().same(b.get(e.getKey()))) return false;
        return true;
    }
}
