package com.github.NGoedix.videoplayer.replay.record;

import com.github.NGoedix.videoplayer.replay.format.EntityTrack;
import com.github.NGoedix.videoplayer.replay.format.Gear;
import com.github.NGoedix.videoplayer.replay.format.Track;
import com.mojang.math.Transformation;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionfc;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;

/** Everything that is not a player. Client thread only until the recording is finished. */
final class EntityRecorder {

    private static final int MAX_ALIVE = 2048, MAX_TOTAL = 30_000;
    static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.FEET, EquipmentSlot.LEGS,
            EquipmentSlot.CHEST, EquipmentSlot.HEAD};
    /** Nothing to see, or (floating text) words that are not part of the game. */
    private static final Set<EntityType<?>> SKIP = Set.of(EntityType.TEXT_DISPLAY, EntityType.INTERACTION, EntityType.MARKER,
            EntityType.EXPERIENCE_ORB, EntityType.AREA_EFFECT_CLOUD, EntityType.LIGHTNING_BOLT);

    private static final class Live {
        final Entity entity;
        final EntityTrack track;
        final ItemStack[] items = new ItemStack[SLOTS.length];
        int seen, hurt;

        Live(Entity entity, EntityTrack track) {
            this.entity = entity;
            this.track = track;
            Arrays.fill(items, ItemStack.EMPTY);
        }
    }

    private final double ox, oy, oz;
    private final ToIntFunction<Entity> actorOf;
    private final List<EntityTrack> all = new ArrayList<>();
    private final Int2ObjectMap<Live> alive = new Int2ObjectOpenHashMap<>();

    /** @param actorOf index of the player an entity is, -1 for others */
    EntityRecorder(double ox, double oy, double oz, ToIntFunction<Entity> actorOf) {
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
        this.actorOf = actorOf;
    }

    void tick(ClientLevel level, int tick) {
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof Player || e.getId() < 0 || e.isRemoved() || SKIP.contains(e.getType())) continue;
            // A display has no picture until its first own tick.
            if (e instanceof Display d && d.renderState() == null) continue;
            Live l = alive.get(e.getId());
            BlockState block = blockOf(e);
            if (l != null && (l.entity != e || l.track.block != block)) {
                l.track.removeTick = tick;
                alive.remove(e.getId());
                l = null;
            }
            if (l == null) {
                if (alive.size() >= MAX_ALIVE || all.size() >= MAX_TOTAL) continue;
                l = begin(e, block, tick);
            }
            l.seen = tick;
            sample(l, tick, level.registryAccess());
        }
        ObjectIterator<Live> it = alive.values().iterator();
        while (it.hasNext()) {
            Live l = it.next();
            if (l.seen == tick) continue;
            l.track.removeTick = tick;
            it.remove();
        }
    }

    /** The world went away: nothing in it is left. */
    void close(int tick) {
        for (Live l : alive.values()) l.track.removeTick = tick;
        alive.clear();
    }

    List<EntityTrack> tracks() {
        return all;
    }

    private Live begin(Entity e, BlockState block, int tick) {
        EntityTrack t = new EntityTrack(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString(), tick, ox, oy, oz);
        t.block = block;
        Entity owner = e instanceof Projectile p ? p.getOwner() : e instanceof PrimedTnt tnt ? tnt.getOwner() : null;
        if (owner != null) t.owner = actorOf.applyAsInt(owner);
        Live l = new Live(e, t);
        all.add(t);
        alive.put(e.getId(), l);
        return l;
    }

    private static BlockState blockOf(Entity e) {
        if (e instanceof FallingBlockEntity f) return f.getBlockState();
        if (e instanceof PrimedTnt t) return t.getBlockState();
        if (e instanceof AbstractMinecart m) return m.getDisplayBlockState();
        if (e instanceof Display.BlockDisplay d && d.blockRenderState() != null) return d.blockRenderState().blockState();
        return Blocks.AIR.defaultBlockState();
    }

    private static void sample(Live l, int tick, HolderLookup.Provider registries) {
        Entity e = l.entity;
        int flags = (e.isOnFire() ? Track.ON_FIRE : 0) | (e.isInvisible() ? Track.INVISIBLE : 0) | (e.onGround() ? Track.ON_GROUND : 0)
                | (e.isCurrentlyGlowing() ? Track.GLOWING : 0);
        float yaw = e.getYRot(), head = yaw;
        if (e instanceof LivingEntity living) {
            yaw = living.yBodyRot;
            head = living.yHeadRot;
            if (living.hurtTime > l.hurt) flags |= Track.HURT;
            if (living.isDeadOrDying()) flags |= Track.DEAD;
            l.hurt = living.hurtTime;
            for (int i = 0; i < SLOTS.length; i++) gear(l, tick, i, living.getItemBySlot(SLOTS[i]), registries);
        }
        l.track.add(tick, e.getX(), e.getY(), e.getZ(), yaw, e.getXRot(), head, flags);

        if (e instanceof Display d) display(l, tick, d, registries);
        else if (e instanceof ItemEntity item) gear(l, tick, 0, item.getItem(), registries);
        else if (e instanceof ItemSupplier thrown) gear(l, tick, 0, thrown.getItem(), registries);
        else if (e instanceof ItemFrame frame) gear(l, tick, 0, frame.getItem(), registries);
    }

    private static void display(Live l, int tick, Display d, HolderLookup.Provider registries) {
        Display.RenderState state = d.renderState();
        l.track.billboard = state.billboardConstraints().getSerializedName();
        l.track.brightness = state.brightnessOverride();
        Transformation t = state.transformation().get(d.calculateInterpolationProgress(1f));
        float[] v = new float[EntityTrack.TRANSFORM];
        put(v, 0, t.getTranslation());
        put(v, 3, t.getLeftRotation());
        put(v, 7, t.getScale());
        put(v, 10, t.getRightRotation());
        l.track.transform(tick, v);
        if (d instanceof Display.ItemDisplay item && item.itemRenderState() != null) {
            l.track.itemContext = item.itemRenderState().itemTransform().getSerializedName();
            gear(l, tick, 0, item.itemRenderState().itemStack(), registries);
        }
    }

    private static void put(float[] v, int at, Vector3fc a) {
        v[at] = a.x();
        v[at + 1] = a.y();
        v[at + 2] = a.z();
    }

    private static void put(float[] v, int at, Quaternionfc q) {
        v[at] = q.x();
        v[at + 1] = q.y();
        v[at + 2] = q.z();
        v[at + 3] = q.w();
    }

    private static void gear(Live l, int tick, int slot, ItemStack now, HolderLookup.Provider registries) {
        if (Gear.looksSame(l.items[slot], now)) return;
        l.items[slot] = now.copy();
        l.track.gear(tick, slot, Gear.of(now, registries));
    }
}
