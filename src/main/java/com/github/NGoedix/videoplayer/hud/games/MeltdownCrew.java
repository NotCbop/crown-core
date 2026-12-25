package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import net.minecraft.client.gui.GuiGraphics;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The four of a team: warm faces, or blocks of ice that thaw from the bottom up while a heater stands next to them. */
final class MeltdownCrew {

    static final int HEAD = 16, CELL = HEAD + 2, GAP = 2, WIDTH = 4 * CELL + 3 * GAP, HEIGHT = 25;

    /** One heater thaws this many percent a second (games/meltdown/items.sk:300-328). */
    private static final float PER_HEATER = 10f;
    private static final int WARM = 0xFF8A2B;

    /** What we know about one player's ice, and where the picture of it has got to. */
    static final class Body {
        boolean frozen, warming;
        /** 0-100, or -1 when it is another team's secret. */
        float heat = -1f;
        private long warmSince;
        private float warmFrom;
        private int heaters = 1;
        private final Motion.Glide ice = new Motion.Glide(500f, 0f), warmth = new Motion.Glide(600f, 1f);

        private void read(GameData.Bag bag, CrownState.Vital vital, long now) {
            String word = vital == null ? "" : vital.extra();
            boolean was = warming;
            frozen = bag.b("z", false);
            warming = frozen && word.startsWith("warming");
            heat = !frozen || vital == null ? -1f : percent(word);
            if (warming && !was) {
                warmSince = now;
                warmFrom = heat;
                heaters = 1;
            } else if (warming && now - warmSince > 900) {
                heaters = Math.max(1, Math.min(4, Math.round((heat - warmFrom) * 1000f / (now - warmSince) / PER_HEATER)));
            }
        }

        /** "warming 40%" to 40. */
        private static float percent(String word) {
            int n = 0;
            for (int i = 0; i < word.length(); i++) {
                char c = word.charAt(i);
                if (c >= '0' && c <= '9') n = n * 10 + c - '0';
            }
            return Math.min(100, n);
        }

        /** Seconds until the ice is gone if the heaters stay, or -1 while nothing warms it. */
        float thawsIn() {
            return warming ? Math.max(0f, 100f - warmth.get() * 100f) / (PER_HEATER * heaters) : -1f;
        }
    }

    private final Map<UUID, Body> bodies = new HashMap<>();

    void clear() {
        bodies.clear();
    }

    Body body(UUID id, long now) {
        Body b = bodies.computeIfAbsent(id, k -> new Body());
        b.read(CrownState.game().player(id), CrownState.vital(id), now);
        return b;
    }

    /** Heads left to right, with a bar of body heat under the frozen ones; the gold diamond is the player the HUD is about. */
    void draw(GuiGraphics g, List<CrownState.Player> team, UUID subject, int x, int y, int rgb, int surface, float alpha, long now) {
        int n = Math.min(4, team.size());
        for (int i = 0; i < n; i++) {
            CrownState.Player p = team.get(i);
            Body b = body(p.id(), now);
            boolean out = p.status() != CrownState.Status.ALIVE;
            int cx = x + i * (CELL + GAP);
            float ice = b.ice.to(b.frozen && !out ? 1f : 0f);
            float warmth = b.warmth.to(out ? 0f : b.frozen ? Math.max(0f, b.heat) / 100f : 1f);
            Heads.framed(g, p.id(), p.name(), cx, y, HEAD, out ? surface : rgb, out, alpha);
            if (ice > 0.02f) block(g, cx, y, b.warmth.get(), alpha * ice);
            if (ice > 0.02f) Kit.gauge(g, cx, y + CELL + 2, CELL, 5, warmth, Ink.mix(MeltdownArena.ICE, WARM, warmth * 1.3f), surface, alpha * ice);
            if (p.id().equals(subject)) Kit.diamond(g, cx - 3, y - 3, 7, alpha);
        }
    }

    /** The game's ice cube around a head, clear again from the bottom up to {@code thawed}. */
    private static void block(GuiGraphics g, int x, int y, float thawed, float alpha) {
        float h = CELL * (1f - 0.86f * thawed);
        int edge = Ink.a(alpha, MeltdownArena.ICE_EDGE), light = Ink.a(alpha, MeltdownArena.ICE_LIGHT);
        Kit.cut(g, x - 1, y - 1, CELL + 2, 2, 1, Kit.TOP, edge, edge);
        Draw.rect(g, x - 1, y + 1, 2, h - 1, edge);
        Draw.rect(g, x + CELL - 1, y + 1, 2, h - 1, edge);
        Draw.rect(g, x, y, CELL, h, Ink.a(alpha * 0.42f, MeltdownArena.ICE), Ink.a(alpha * 0.66f, MeltdownArena.ICE_SHADE));
        Draw.rect(g, x, y, CELL, 2, light);
        Draw.rect(g, x, y, 1, h, light);
        // the bright ridge between the cube's two faces, and the light on them
        float ridge = Math.max(0f, h - 2f);
        Draw.rect(g, x + 7, y + 2, 1, ridge, Ink.a(alpha * 0.75f, Ink.WHITE));
        Draw.rect(g, x + 3, y + 4, 2, Math.min(4f, Math.max(0f, h - 5f)), Ink.a(alpha * 0.8f, Ink.WHITE));
        Draw.rect(g, x + 12, y + 3, 3, Math.min(2f, Math.max(0f, h - 4f)), Ink.a(alpha * 0.8f, Ink.WHITE));
        Draw.rect(g, x, y + h - 1, CELL, 1, Ink.a(alpha, Ink.WHITE));
    }
}
