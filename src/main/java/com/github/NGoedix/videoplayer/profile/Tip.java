package com.github.NGoedix.videoplayer.profile;

/** What a small card says about the thing under the mouse. {@code need} 0 = no progress bar. */
record Tip(String title, String text, int have, int need, Spot spot) {

    /**
     * The thing itself, which the card must not cover: it goes over or under it, or {@code beside} it.
     */
    record Spot(float x, float y, float w, float h, boolean beside) {}

    static Tip of(String title, String text, Spot spot) {
        return new Tip(title, text, 0, 0, spot);
    }

    Tip moved(float dx, float dy) {
        return new Tip(title, text, have, need, new Spot(spot.x + dx, spot.y + dy, spot.w, spot.h, spot.beside));
    }
}
