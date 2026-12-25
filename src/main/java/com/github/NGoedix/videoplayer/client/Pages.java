package com.github.NGoedix.videoplayer.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/** Crown's own pages. Everything registered here is reachable from the pause menu and with {@code /crowncore <id>}. */
public final class Pages {

    /**
     * @param about one short line for the menu
     * @param icon  a name from {@code kit.Icon}
     * @param menu  listed in the pause menu
     */
    public record Page(String id, String title, String about, String icon, boolean menu, Function<Screen, Screen> open) {}

    private static final Map<String, Page> ALL = new LinkedHashMap<>();

    private Pages() {}

    public static void add(String id, String title, String about, String icon, boolean menu, Function<Screen, Screen> open) {
        ALL.put(id, new Page(id, title, about, icon, menu, open));
    }

    public static Map<String, Page> all() {
        return ALL;
    }

    /** Opens a page over whatever is on screen now. */
    public static boolean open(String id) {
        Page page = ALL.get(id);
        if (page == null) return false;
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(page.open().apply(mc.screen));
        return true;
    }
}
