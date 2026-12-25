package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * One team's railway from above, to scale: sleepers, two rails, five copper gates and whatever is rolling on it.
 * It remembers where things were so that they roll on between two messages from the server.
 */
final class RailroadRushLine {

    /** The gates' distance from the first rail in metres (the arena is the same length in all five layouts). */
    static final int[] GATES = {29, 128, 228, 328, 428};
    /** The buffers at the end of the line. */
    static final int END = 528;

    /** Oxidised copper, the gates' material. */
    private static final int COPPER = 0x5FC3A0;
    private static final int BALLAST = 0x3A1E05;
    private static final GameData.Bag NO_CARTS = new GameData.Bag(new JsonObject());

    /** A place on the line that keeps moving at an even pace, like a cart does. */
    static final class Roll {
        private float from, to;
        private long since;
        private float span = 600f;

        Roll(float at) {
            from = to = at;
        }

        /** @param target where the server last saw it */
        void to(float target, long now) {
            if (target == to) return;
            from = at(now);
            to = target;
            span = Math.max(250f, Math.min(1000f, now - since));
            since = now;
        }

        float at(long now) {
            return Motion.reduced() ? to : Motion.lerp(from, to, Ink.clamp01((now - since) / span));
        }
    }

    private static final class Cart {
        final Roll roll;
        final Motion.Glide shown = new Motion.Glide(260f, 0f);

        Cart(float at) {
            roll = new Roll(at);
        }
    }

    private final Map<String, Cart> carts = new HashMap<>();
    private final Motion.Glide top = new Motion.Glide(700f);
    private final Motion.Glide station = new Motion.Glide(900f);
    private final Motion.Glide running = new Motion.Glide(400f);
    private final Motion.Glide[] gateOpen = new Motion.Glide[GATES.length];
    private Roll gold;

    RailroadRushLine() {
        for (int i = 0; i < gateOpen.length; i++) gateOpen[i] = new Motion.Glide(500f);
    }

    /** Where the gate that keeps this team busy stands, or the end of the line behind the last one. */
    static int goal(int gates) {
        return gates < GATES.length ? GATES[Math.max(0, gates)] : END;
    }

    /** Metres of the station the team builds from: the last gate it opened. */
    private static int stationOf(int gates) {
        return gates <= 0 ? 0 : GATES[Math.min(gates, GATES.length) - 1];
    }

    /** Metres of the golden cart as drawn right now. */
    float gold(long now) {
        return gold == null ? 0f : gold.at(now);
    }

    /**
     * @param x,w    first rail and length of the line in pixels
     * @param own    drawn tall, with sleepers you can count, the TNT carts and the last breakdown
     * @param golden the golden carts are out
     */
    void draw(GuiGraphics g, CrownState.Team team, GameData.Bag data, int x, int y, int w, int h, boolean own,
              boolean golden, float alpha, long now) {
        int gates = data.i("l", 0);
        // Streamer mode: how far the others got would give the places away.
        boolean told = golden && data.has("d") && (own || !CrownState.hideScores());
        float ran = told ? roll(data.i("d", 0), now) : 0f;
        if (!golden) gold = null;
        float mode = running.to(told ? 1f : 0f);
        float home = station.to(stationOf(gates));
        float px = w / (float) END;

        g.pose().pushMatrix();
        g.pose().translate(0f, top.to(y));
        int bed = own ? 8 : 4, by = (h - bed) / 2;
        Draw.begin();
        track(g, x, by, w, bed, own, 0, w, BALLAST, 0.55f, alpha);
        track(g, x, by, w, bed, own, 0, Math.round(home * px), team.rgb(), 1f - 0.62f * mode, alpha);
        if (told) track(g, x, by, w, bed, own, 0, Math.round(ran * px), own ? Ink.GOLD_WARM : team.rgb(), mode, alpha);
        for (int i = 0; i < GATES.length; i++) {
            gate(g, x + Math.round(GATES[i] * px), h, own, gateOpen[i].to(i < gates ? 1f : 0f), i == gates, alpha);
        }
        Draw.end(g);
        if (own) {
            if (!golden && data.has("x")) breakdown(g, x + data.i("x", 0) * px, by, alpha);
            carts(g, golden ? NO_CARTS : data.bag("c"), x, px, h, alpha, now);
        }
        rider(g, team, x + Motion.lerp(home, ran, mode) * px, h, own, told, alpha);
        g.pose().popMatrix();
    }

    private float roll(int metres, long now) {
        if (gold == null) gold = new Roll(0f);
        gold.to(metres, now);
        return gold.at(now);
    }

    /** The part of the track from {@code from} to {@code to}; the sleepers stay put while it grows. */
    private static void track(GuiGraphics g, int x, int y, int w, int h, boolean own, int from, int to, int rgb,
                              float strength, float alpha) {
        to = Math.min(to, w);
        if (to <= from || strength < 0.02f) return;
        float a = alpha * strength;
        int step = own ? 4 : 3;
        Draw.begin();
        Draw.fill(g, x + from, y, x + to, y + h, Ink.a(a, Ink.dark(rgb, 0.45f)));
        int sleeper = Ink.a(a, Ink.dark(rgb, 0.12f));
        for (int sx = (from + step - 1) / step * step; sx < to; sx += step) {
            Draw.fill(g, x + sx, y, x + Math.min(sx + step / 2, to), y + h, sleeper);
        }
        int rail = Ink.a(a, Ink.light(rgb, 0.42f));
        int in = own ? 1 : 0;
        Draw.fill(g, x + from, y + in, x + to, y + in + 1, rail);
        Draw.fill(g, x + from, y + h - 1 - in, x + to, y + h - in, rail);
        Draw.end(g);
    }

    /** Two copper leaves that draw back to the sides of the lane when a cart has blown them open. */
    private static void gate(GuiGraphics g, int x, int h, boolean own, float open, boolean next, float alpha) {
        Draw.begin();
        float a = alpha * (next ? 1f : 0.72f) * (1f - 0.45f * open);
        int w = own ? 3 : 2;
        int leaf = Math.round((h / 2f) * (1f - 0.78f * open));
        int body = Ink.a(a, COPPER), dark = Ink.a(a, Ink.dark(COPPER, 0.5f));
        Draw.fill(g, x, 0, x + w - 1, leaf, body);
        Draw.fill(g, x + w - 1, 0, x + w, leaf, dark);
        Draw.fill(g, x, h - leaf, x + w - 1, h, body);
        Draw.fill(g, x + w - 1, h - leaf, x + w, h, dark);
        Draw.end(g);
    }

    private static void breakdown(GuiGraphics g, float x, int bedTop, float alpha) {
        Icon.sized(g, "cross", x - 4.5f, bedTop - 0.5f, 9f, alpha);
    }

    private void carts(GuiGraphics g, GameData.Bag seen, int x, float px, int h, float alpha, long now) {
        for (String id : seen.json().keySet()) {
            carts.computeIfAbsent(id, k -> new Cart(seen.i(k, 0))).roll.to(seen.i(id, 0), now);
        }
        for (Iterator<Map.Entry<String, Cart>> it = carts.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Cart> e = it.next();
            Cart cart = e.getValue();
            float p = cart.shown.to(seen.has(e.getKey()) ? 1f : 0f);
            if (p <= 0.02f && !seen.has(e.getKey())) {
                it.remove();
                continue;
            }
            Icon.sized(g, "bomb", x + cart.roll.at(now) * px - 5f, h / 2f - 5f, 10f, alpha * p);
        }
    }

    /** The team's head at its station, or on the golden cart; your own golden cart is the game's. */
    private void rider(GuiGraphics g, CrownState.Team team, float x, int h, boolean own, boolean golden, float alpha) {
        float cell = own ? 16f : 7f;
        float left = x - cell / 2f, up = (h - cell) / 2f;
        if (own && golden) {
            float cart = running.get();
            Teams.emblem(g, team, left, up, cell, false, alpha * (1f - cart));
            Games.of("rrr").drawIcon(g, left, up - 1f, cell, alpha * cart);
        } else {
            Teams.emblem(g, team, left, up, cell, false, alpha);
        }
    }
}
