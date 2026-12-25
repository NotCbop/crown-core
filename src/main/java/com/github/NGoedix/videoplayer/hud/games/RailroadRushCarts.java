package com.github.NGoedix.videoplayer.hud.games;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.block.Blocks;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * The TNT carts on one team's lane, as far as this client sees them itself: where a team's carts are is nobody else's
 * business, so the server does not send it. A cart that vanishes close by while the gate stays shut has broken down.
 */
final class RailroadRushCarts {

    /** The arena (games/rrr/-arena.sk): the middle of the first rail and of lane 1, and how far apart the lanes are. */
    private static final double FIRST_RAIL = 31.5, FIRST_LANE = 105.5, LANES_APART = 46, HALF_LANE = 19;
    /** Beyond this a cart that is gone may only be out of sight. */
    private static final double NEAR = 40;
    /** The server's word that a gate opened may come after the cart that did it is gone. */
    private static final long DOUBT_MS = 900;

    private static final class Cart {
        double x, y, z;
        long goneAt;
    }

    private final Map<Integer, Cart> carts = new HashMap<>();
    private int lane = -1, gates = -1, brokeAt = -1;

    void clear() {
        carts.clear();
        lane = gates = brokeAt = -1;
    }

    /** Adds {@code c}, the metres of every cart by its number, and {@code x}, where the last one broke down. */
    void read(int team, int gatesOpen, JsonObject keys) {
        if (team != lane || gatesOpen != gates) clear();
        lane = team;
        gates = gatesOpen;
        look();
        long now = Util.getMillis();
        JsonObject rolling = new JsonObject();
        for (Iterator<Map.Entry<Integer, Cart>> it = carts.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Cart> e = it.next();
            Cart cart = e.getValue();
            int metres = Math.max(0, (int) Math.round(cart.x - FIRST_RAIL));
            if (cart.goneAt == 0) {
                rolling.addProperty(e.getKey().toString(), metres);
            } else if (now - cart.goneAt > DOUBT_MS) {
                brokeAt = metres;
                it.remove();
            }
        }
        if (!rolling.isEmpty()) keys.add("c", rolling);
        if (brokeAt >= 0) keys.addProperty("x", brokeAt);
    }

    private void look() {
        Minecraft mc = Minecraft.getInstance();
        Entity eyes = mc.getCameraEntity();
        if (mc.level == null || eyes == null) return;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof AbstractMinecart cart) || !cart.getDisplayBlockState().is(Blocks.TNT)) continue;
            if (Math.abs(e.getZ() - FIRST_LANE - LANES_APART * (lane - 1)) > HALF_LANE) continue;
            Cart seen = carts.computeIfAbsent(e.getId(), k -> new Cart());
            seen.x = e.getX();
            seen.y = e.getY();
            seen.z = e.getZ();
        }
        long now = Util.getMillis();
        carts.entrySet().removeIf(c -> {
            if (c.getValue().goneAt != 0 || mc.level.getEntity(c.getKey()) != null) return false;
            c.getValue().goneAt = now;
            return eyes.distanceToSqr(c.getValue().x, c.getValue().y, c.getValue().z) > NEAR * NEAR;
        });
    }
}
