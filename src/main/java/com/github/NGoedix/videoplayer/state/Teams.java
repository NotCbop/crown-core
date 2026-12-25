package com.github.NGoedix.videoplayer.state;

import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.kit.Ink;
import net.minecraft.client.gui.GuiGraphics;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** The ten teams' classic look. The server's own names, colours and icons (seasonal ones) win when it sends them. */
public final class Teams {

    public record Look(String id, int number, String name, int rgb) {}

    private static final Map<String, Look> ALL = new LinkedHashMap<>();
    private static final Look NEUTRAL = new Look("", 0, "No team", Ink.ROYAL);

    static {
        add("red", "Red Rabbits", 0xFF5555);
        add("orange", "Orange Ocelots", 0xFFAA00);
        add("yellow", "Yellow Yaks", 0xF5D43B);
        add("lime", "Lime Llamas", 0x6FDE4B);
        add("green", "Green Geckos", 0x00AA33);
        add("cyan", "Cyan Coyotes", 0x00BB99);
        add("aqua", "Aqua Axolotls", 0x4CC9F0);
        add("blue", "Blue Bats", 0x4F82F7);
        add("purple", "Purple Pandas", 0x8F45F5);
        add("pink", "Pink Parrots", 0xF765D3);
    }

    private Teams() {}

    private static void add(String id, String name, int rgb) {
        ALL.put(id, new Look(id, ALL.size() + 1, name, rgb));
    }

    /** By colour name ("red") or website id ("red-rabbits"). */
    public static Look look(String id) {
        if (id == null) return NEUTRAL;
        String key = id.toLowerCase(Locale.ROOT);
        int dash = key.indexOf('-');
        return ALL.getOrDefault(dash > 0 ? key.substring(0, dash) : key, NEUTRAL);
    }

    public static Iterable<Look> all() {
        return ALL.values();
    }

    /**
     * The team's head from the pack in a square cell (sharp at 8, 9, 16 and any larger size). A team the server gave a
     * seasonal icon shows that one, so a reindeer is never drawn as a rabbit. {@code out} uses the pack's grey version.
     */
    public static void emblem(GuiGraphics g, CrownState.Team team, float x, float y, float cell, boolean out, float alpha) {
        String path = team == null ? null : Art.glyph(team.icon());
        if (path == null || !path.startsWith("_fonts/team")) path = "_fonts/team/" + look(team == null ? null : team.id()).id();
        emblemAt(g, path, x, y, cell, out, alpha);
    }

    /**
     * By colour name.
     *
     * @param season "", "christmas" or "halloween" (the website's event themes)
     */
    public static void emblem(GuiGraphics g, String id, String season, float x, float y, float cell, boolean out, float alpha) {
        String set = "christmas".equals(season) ? "team_winter" : "halloween".equals(season) ? "team_halloween" : "team";
        emblemAt(g, "_fonts/" + set + "/" + look(id).id(), x, y, cell, out, alpha);
    }

    private static void emblemAt(GuiGraphics g, String path, float x, float y, float cell, boolean out, float alpha) {
        if (path.endsWith("/")) path = "_fonts/team/spectator";
        else if (out) path += path.startsWith("_fonts/team/") ? "_gray" : "_spec_gray";
        Art.crisp(g, path, x, y, 16, cell, Ink.a(alpha, Ink.WHITE));
    }
}
