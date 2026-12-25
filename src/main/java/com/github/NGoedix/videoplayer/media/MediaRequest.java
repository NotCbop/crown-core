package com.github.NGoedix.videoplayer.media;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.Locale;

/**
 * One picture the server wants on screen, already held to this client's limits.
 *
 * @param id      SHA-256 of a file the server sent, or "" when {@code url} is used
 * @param url     https address of the picture, or ""
 * @param size    share of the screen's width it may take, 0..1
 * @param ms      how long it stays, entrance included
 * @param fade    fade in place instead of sliding
 * @param caption one line for the gold plate, or ""
 */
record MediaRequest(String id, String url, Place place, float size, long ms, boolean fade, String caption) {

    /** Where it sits; {@code tall} is the most of the screen's height the picture may take there. */
    enum Place {
        CENTER(0.60f), FULL(1f), TOP(0.42f), LEFT(0.56f), RIGHT(0.56f), CORNER(0.42f);

        final float tall;

        Place(float tall) {
            this.tall = tall;
        }

        static Place of(String name) {
            for (Place p : values()) if (p.name().equals(name.toUpperCase(Locale.ROOT))) return p;
            return CENTER;
        }
    }

    static final long MIN_MS = 1_500, MAX_MS = 60_000;
    private static final int MAX_CAPTION = 80;

    /** Null when the message names no usable picture. */
    static MediaRequest read(JsonObject o) {
        String id = text(o, "id"), url = text(o, "url");
        if (!MediaLibrary.isId(id)) id = "";
        if (id.isEmpty() && !MediaFetch.allowed(url)) return null;
        Place place = Place.of(text(o, "place"));
        float widest = place == Place.CENTER || place == Place.FULL ? 0.9f : 0.5f;
        float size = Math.max(0.08f, Math.min(widest, (float) number(o, "size", 30) / 100f));
        long ms = Math.max(MIN_MS, Math.min(MAX_MS, (long) number(o, "ms", 6_000)));
        String caption = text(o, "caption").replaceAll("[\\p{Cntrl}§]", " ").strip();
        if (caption.length() > MAX_CAPTION) caption = caption.substring(0, MAX_CAPTION).stripTrailing();
        return new MediaRequest(id, id.isEmpty() ? url : "", place, size, ms, number(o, "fade", 0) > 0, caption);
    }

    static String text(JsonObject o, String key) {
        return o.get(key) instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
    }

    static double number(JsonObject o, String key, double fallback) {
        return o.get(key) instanceof JsonPrimitive p && p.isNumber() ? p.getAsDouble() : fallback;
    }
}
