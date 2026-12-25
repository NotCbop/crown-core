package com.github.NGoedix.videoplayer.settings;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownButton;
import com.github.NGoedix.videoplayer.kit.widget.CrownChoice;
import com.github.NGoedix.videoplayer.kit.widget.CrownSlider;
import com.github.NGoedix.videoplayer.kit.widget.CrownToggle;
import com.github.NGoedix.videoplayer.kit.widget.CrownWidget;
import com.github.NGoedix.videoplayer.settings.CrownConfig.Group;
import com.github.NGoedix.videoplayer.settings.CrownConfig.Option;

import net.minecraft.client.Minecraft;

import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * One line of the settings page: words on the left, a control on the right. Most come straight from a
 * {@link Option}; the kill feed and scoreboard switches live in files of their own, and a few lines open a page.
 */
final class Line {

    private interface Maker {
        CrownWidget make(int width, Runnable touched);
    }

    final String key;
    final Group group;
    final String label;
    final String about;
    /** Room the control would like; the page may give a wide one less. */
    final int controlWidth;
    private final Maker maker;
    private final Consumer<CrownWidget> sync;
    private final BooleanSupplier untouched;
    private final Runnable reset;

    private Line(String key, Group group, String label, String about, int controlWidth, Maker maker,
                 Consumer<CrownWidget> sync, BooleanSupplier untouched, Runnable reset) {
        this.key = key;
        this.group = group;
        this.label = label;
        this.about = about;
        this.controlWidth = controlWidth;
        this.maker = maker;
        this.sync = sync;
        this.untouched = untouched;
        this.reset = reset;
    }

    // ---- kinds ----

    @SuppressWarnings("unchecked")
    static Line of(Option<?> option) {
        if (option.fallback instanceof Boolean) return toggle((Option<Boolean>) option);
        if (option.choices != null) return choice((Option<Integer>) option);
        return option.fallback instanceof Float ? volume((Option<Float>) option) : number((Option<Integer>) option);
    }

    private static Line toggle(Option<Boolean> o) {
        return toggle(o.key, o.group, o.label, o.about, o.fallback, o::get, o::set);
    }

    static Line toggle(String key, Group group, String label, String about, boolean fallback, BooleanSupplier get, Consumer<Boolean> set) {
        return new Line(key, group, label, about, 34,
                (w, touched) -> new CrownToggle(0, 0, label, get.getAsBoolean(), v -> {
                    set.accept(v);
                    touched.run();
                }),
                c -> ((CrownToggle) c).set(get.getAsBoolean()),
                () -> get.getAsBoolean() == fallback, () -> set.accept(fallback));
    }

    private static Line choice(Option<Integer> o) {
        return new Line(o.key, o.group, o.label, o.about, wordsWidth(o.choices),
                (w, touched) -> new CrownChoice(0, 0, w, o.label, o.get(), v -> {
                    o.set(v);
                    touched.run();
                }, o.choices),
                c -> ((CrownChoice) c).set(o.get()), o::isDefault, o::reset);
    }

    private static Line number(Option<Integer> o) {
        return new Line(o.key, o.group, o.label, o.about, 132,
                (w, touched) -> new CrownSlider(0, 0, w, o.label, o.min, reach(o), o.step, o.get(), Ink.BRIGHT, v -> words(o, (int) v), v -> {
                    o.set((int) Math.round(v));
                    touched.run();
                }),
                c -> ((CrownSlider) c).set(o.get()), o::isDefault, o::reset);
    }

    private static Line volume(Option<Float> o) {
        return new Line(o.key, o.group, o.label, o.about, 132,
                (w, touched) -> new CrownSlider(0, 0, w, o.label, o.min, o.max, o.step, o.get(), Ink.BRIGHT, v -> Math.round(v * 100) + "%", v -> {
                    o.set((float) v);
                    touched.run();
                }),
                c -> ((CrownSlider) c).set(o.get()), o::isDefault, o::reset);
    }

    /** A line that opens something. */
    static Line link(String key, Group group, String label, String about, String button, Runnable open) {
        return new Line(key, group, label, about, 76,
                (w, touched) -> CrownButton.enamel(0, 0, w, 18, Ink.ROYAL, button, null, open),
                c -> {}, () -> true, () -> {});
    }

    /** Room for the longest choice between its two arrows. */
    private static int wordsWidth(String[] words) {
        int w = 60;
        for (String s : words) w = Math.max(w, Type.width(Type.title(s)));
        return w + 34;
    }

    /** Distances may be stored for any screen, but the slider only needs to reach across this one. */
    private static double reach(Option<Integer> o) {
        var window = Minecraft.getInstance().getWindow();
        int room = o == CrownConfig.killFeedTop ? window.getGuiScaledHeight() - 40
                : o == CrownConfig.killFeedMargin ? window.getGuiScaledWidth() / 2 : (int) o.max;
        return Math.min(o.max, Math.max(room - room % (int) o.step, o.get()));
    }

    private static String words(Option<Integer> o, int v) {
        if (o == CrownConfig.killFeedSeconds && v == 0) return "Stays";
        return o.unit == null ? Integer.toString(v) : String.format(Locale.ROOT, o.unit, v);
    }

    // ---- use ----

    CrownWidget control(int width, Runnable touched) {
        return maker.make(Math.min(width, controlWidth), touched);
    }

    /** The value may change elsewhere (a command, the reset arrow): the control follows. */
    void sync(CrownWidget control) {
        sync.accept(control);
    }

    boolean untouched() {
        return untouched.getAsBoolean();
    }

    void reset() {
        reset.run();
    }

    /** Every word typed must appear somewhere in the line or its group's name. */
    boolean matches(String typed) {
        String all = (label + " " + about + " " + group.title).toLowerCase(Locale.ROOT);
        for (String word : typed.toLowerCase(Locale.ROOT).trim().split("\\s+")) if (!all.contains(word)) return false;
        return true;
    }
}
