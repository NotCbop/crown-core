package com.github.NGoedix.videoplayer.hud.edit;

/**
 * Where one element sits, as its own anchors (what {@code x} and {@code y} mean is up to the {@link Element}), so the
 * same spot works on another window size.
 */
record Spot(float x, float y, float scale, boolean on) {

    private static final float SAME = 0.0002f;

    boolean same(Spot o) {
        return on == o.on && Math.abs(x - o.x) < SAME && Math.abs(y - o.y) < SAME && Math.abs(scale - o.scale) < SAME;
    }
}
