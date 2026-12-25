package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.state.Demo;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Who and what is on the court, taken from the entities this client can see anyway: nothing about positions or who
 * carries an arrow is asked from the server, so the picture never tells a finalist more than their own eyes do.
 */
final class DodgeboltField {

    /** The arena's middle; the picture counts blocks from here. */
    private static final double MID_X = 0.5, MID_Z = 1.5;
    private static final AABB PIT = new AABB(-17, 58, -15, 18, 78, 18);
    /** The bubble the server puts over whoever carries an arrow; it is hidden from the finalists themselves. */
    private static final int CARRIES = 0xE03F;
    private static final long LOOK_EVERY_MS = 100;

    /** An arrow on the ice or in the air, with its speed in blocks per tick. */
    static final class Arrow {
        float x, z, vx, vz;

        boolean flying() {
            return vx * vx + vz * vz > 0.04f;
        }
    }

    private final Map<UUID, Player> people = new HashMap<>();
    private final Map<UUID, Boolean> carrying = new HashMap<>();
    private final List<Entity> arrowEntities = new ArrayList<>();
    private final List<Arrow> arrows = new ArrayList<>();
    private long lookedAt;

    void look(long now) {
        if (Demo.active() || now - lookedAt < LOOK_EVERY_MS) return;
        lookedAt = now;
        people.clear();
        carrying.clear();
        arrowEntities.clear();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        for (Player p : mc.level.players()) {
            if (!PIT.contains(p.position())) continue;
            people.put(p.getUUID(), p);
            boolean has = p == mc.player ? p.getInventory().contains(s -> s.is(Items.ARROW)) : showsArrow(p);
            if (has) carrying.put(p.getUUID(), true);
        }
        arrowEntities.addAll(mc.level.getEntitiesOfClass(AbstractArrow.class, PIT));
        arrowEntities.addAll(mc.level.getEntitiesOfClass(ItemEntity.class, PIT, e -> e.getItem().is(Items.ARROW)));
    }

    private static boolean showsArrow(Player p) {
        for (Entity e : p.getPassengers()) {
            if (e instanceof Display.TextDisplay text && text.textRenderState() != null
                    && text.textRenderState().text().getString().indexOf(CARRIES) >= 0) return true;
        }
        return false;
    }

    /** Puts the player's place in blocks from the middle into {@code out}; false when this client cannot see them. */
    boolean locate(UUID id, float[] out) {
        if (Demo.active()) return DodgeboltDemo.locate(id, out);
        Player p = people.get(id);
        if (p == null || p.isRemoved()) return false;
        Vec3 at = p.getPosition(partialTick());
        out[0] = (float) (at.x - MID_X);
        out[1] = (float) (at.z - MID_Z);
        return true;
    }

    boolean carries(UUID id) {
        return Demo.active() ? DodgeboltDemo.carries(id) : carrying.containsKey(id);
    }

    List<Arrow> arrows() {
        if (Demo.active()) return DodgeboltDemo.arrows();
        int n = 0;
        for (Entity e : arrowEntities) {
            if (e.isRemoved()) continue;
            if (n == arrows.size()) arrows.add(new Arrow());
            Arrow a = arrows.get(n++);
            Vec3 at = e.getPosition(partialTick()), v = e.getDeltaMovement();
            a.x = (float) (at.x - MID_X);
            a.z = (float) (at.z - MID_Z);
            a.vx = (float) v.x;
            a.vz = (float) v.z;
        }
        while (arrows.size() > n) arrows.removeLast();
        return arrows;
    }

    void forget() {
        people.clear();
        carrying.clear();
        arrowEntities.clear();
        arrows.clear();
    }

    private static float partialTick() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
    }
}
