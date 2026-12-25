package com.github.NGoedix.videoplayer.ready;

import net.minecraft.client.gui.screens.Screen;

import java.util.List;
import java.util.function.Consumer;

/**
 * What one station of the check found.
 *
 * @param value two or three words under the station ("2.0.0", "48 ms")
 * @param about one sentence for whoever points at it
 * @param fixes what to do about it, empty when all is well
 */
record Check(Station station, Level level, String value, String about, List<Fix> fixes) {

    /** SKIP could not be looked at here. A NOTE is worth a look, only a FIX keeps you from being ready. */
    enum Level { SKIP, OK, NOTE, FIX }

    /** The stops, in the order you walk past them. */
    enum Station {
        VERSION("Version", "crown"), PACK("Pack", "pack"), MODS("Mods", "tools"), SCREEN("Screen", "monitor"),
        SPEED("Speed", "speed"), CONNECTION("Internet", "ping_5"), KEYS("Keys", "gear"), REPLAYS("Replays", "film");

        final String label;
        final String icon;

        Station(String label, String icon) {
            this.label = label;
            this.icon = icon;
        }
    }

    /**
     * One problem in plain words.
     *
     * @param button what the button that solves it says, null when only the player can
     * @param action gets the open page, so what it opens can come back to it
     */
    record Fix(Level level, String title, String advice, String button, String icon, Consumer<Screen> action) {
        static Fix byHand(Level level, String title, String advice) {
            return new Fix(level, title, advice, null, null, s -> {});
        }
    }

    static Check ok(Station station, String value, String about) {
        return new Check(station, Level.OK, value, about, List.of());
    }

    static Check skip(Station station, String value, String about) {
        return new Check(station, Level.SKIP, value, about, List.of());
    }

    /** As bad as the worst of {@code fixes}. */
    static Check trouble(Station station, String value, List<Fix> fixes) {
        Level worst = fixes.stream().anyMatch(f -> f.level() == Level.FIX) ? Level.FIX : Level.NOTE;
        return new Check(station, worst, value, fixes.getFirst().title() + ".", List.copyOf(fixes));
    }
}
