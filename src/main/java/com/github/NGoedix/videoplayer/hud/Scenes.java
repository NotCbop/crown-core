package com.github.NGoedix.videoplayer.hud;

import com.github.NGoedix.videoplayer.loading.LoadingScreen;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Named demo scenes: every feature registers at least one that shows it filled with made-up but believable data, so
 * staff can check a HUD without running an event ({@code /crowncore demo <scene>}) and screenshots can be automated.
 */
public final class Scenes {

    public record Scene(String id, String title, Runnable start) {}

    /** A scene players find under "Try the HUD", with a name and a line short enough for its button. */
    public record Offer(Scene scene, String name, String about, String icon) {}

    private static final Map<String, Scene> ALL = new LinkedHashMap<>();
    private static final Map<String, Offer> OFFERS = new LinkedHashMap<>();

    private Scenes() {}

    /** @param start runs on the client thread, in a world */
    public static void add(String id, String title, Runnable start) {
        ALL.put(id, new Scene(id, title, start));
    }

    /** Puts a scene on the players' page too. All the others are for staff and stay behind the demo command. */
    public static void offer(String id, String name, String about, String icon) {
        OFFERS.put(id, new Offer(null, name, about, icon));
    }

    /** The offered scenes that exist, in the order they were offered. */
    public static List<Offer> offers() {
        List<Offer> out = new ArrayList<>();
        OFFERS.forEach((id, o) -> {
            Scene scene = ALL.get(id);
            if (scene != null) out.add(new Offer(scene, o.name, o.about, o.icon));
        });
        return out;
    }

    public static Map<String, Scene> all() {
        return ALL;
    }

    public static boolean start(String id) {
        Scene scene = ALL.get(id);
        if (scene == null) return false;
        LoadingScreen.endDemo();
        scene.start().run();
        return true;
    }
}
