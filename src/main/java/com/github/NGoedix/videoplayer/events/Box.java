package com.github.NGoedix.videoplayer.events;

/** A place on the page, in GUI pixels. */
record Box(int x, int y, int w, int h) {

    static final Box NONE = new Box(0, 0, 0, 0);

    int right() {
        return x + w;
    }

    int bottom() {
        return y + h;
    }
}
