package com.github.NGoedix.videoplayer.web;

/**
 * What is known right now, for a screen that draws every frame.
 *
 * @param value   the last known data, null while there is none yet
 * @param loading true while something newer is on its way
 * @param error   why the last try failed, "" when it did not; with a value it means the value may be old
 */
public record Loaded<T>(T value, boolean loading, String error) {

    public boolean ready() {
        return value != null;
    }

    /** Nothing to show and nothing coming: draw {@link #error()}. */
    public boolean failed() {
        return value == null && !loading;
    }
}
