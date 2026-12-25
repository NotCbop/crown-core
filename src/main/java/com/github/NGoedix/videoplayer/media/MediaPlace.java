package com.github.NGoedix.videoplayer.media;

/** Boxes in GUI pixels: the room a picture may take, and where its card ends up on the screen. */
record MediaPlace(int x, int y, int w, int h) {

    /** Enamel around the picture, wide enough for the white linework to run in. */
    static final int MAT = 11;
    private static final int EDGE = 10;
    /** Half the hotbar with the off-hand slot, plus some air. */
    private static final int HOTBAR = 128;

    /** The most room the picture itself gets ({@code x} and {@code y} are 0). */
    static MediaPlace room(MediaRequest r, int guiW, int guiH) {
        if (r.place() == MediaRequest.Place.FULL) {
            return new MediaPlace(0, 0, Math.max(40, guiW - 48), Math.max(30, guiH - 44 - below(r, guiH)));
        }
        float w = Math.min(guiW * r.size(), guiW - 2f * (MAT + EDGE));
        float h = guiH * Math.min(r.place().tall, r.size() * 1.6f);
        return new MediaPlace(0, 0, Math.max(24, Math.round(w)), Math.max(24, Math.round(h)));
    }

    /** The card around a picture of the given size; in full mode just the picture's own box. */
    static MediaPlace card(MediaRequest r, float picW, float picH, int guiW, int guiH) {
        int pw = (int) Math.ceil(picW), ph = (int) Math.ceil(picH);
        if (r.place() == MediaRequest.Place.FULL) {
            return new MediaPlace((guiW - pw) / 2, (guiH - ph - Math.max(0, below(r, guiH) - 6)) / 2, pw, ph);
        }
        int w = Math.max(64, pw + 2 * MAT), h = Math.max(44, ph + 2 * MAT);
        int hang = r.caption().isEmpty() ? 0 : 8;
        return switch (r.place()) {
            case TOP -> new MediaPlace((guiW - w) / 2, Math.min(30, Math.max(4, guiH - h - 60)), w, h);
            case LEFT -> new MediaPlace(EDGE, sideTop(h, guiH), w, h);
            case RIGHT -> new MediaPlace(guiW - w - EDGE, sideTop(h, guiH), w, h);
            case CORNER -> new MediaPlace(guiW - w - EDGE,
                    guiH - h - hang - (w + EDGE > guiW / 2 - HOTBAR ? 52 : EDGE), w, h);
            default -> new MediaPlace((guiW - w) / 2, Math.max(4, (guiH - h - hang) / 2 - 8), w, h);
        };
    }

    /** Whole-number size of the caption on a reveal: about the same share of the screen at every GUI scale. */
    static int lettering(int guiH) {
        return Math.max(1, Math.round(guiH / 180f));
    }

    /** Room for the caption under a picture in full mode. */
    private static int below(MediaRequest r, int guiH) {
        return r.caption().isEmpty() ? 0 : 8 + 10 * lettering(guiH);
    }

    private static int sideTop(int h, int guiH) {
        return Math.max(4, (guiH - h) / 2 - 12);
    }
}
