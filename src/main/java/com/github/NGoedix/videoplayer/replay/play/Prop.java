package com.github.NGoedix.videoplayer.replay.play;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.mixin.ReplayDisplayInvoker;
import com.github.NGoedix.videoplayer.replay.format.EntityTrack;
import com.github.NGoedix.videoplayer.replay.format.Gear;
import com.github.NGoedix.videoplayer.replay.format.Track;
import com.mojang.math.Transformation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.util.Mth;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.UUID;

/**
 * Anything recorded that is not a player: arrows, TNT, boats, animals, dropped items, displays. The real entity type is
 * used for its looks and moved by hand; it is in the level only while the recording had it.
 */
final class Prop {

    final EntityTrack track;
    private final int id;
    private final Stride stride = new Stride();
    private final Gear[] worn = new Gear[EquipmentSlot.values().length];
    private Entity entity;
    private boolean broken;
    private float[] transform;

    Prop(EntityTrack track, int id) {
        this.track = track;
        this.id = id;
    }

    void frame(ClientLevel level, double t, double passed, boolean jumped, float partial) {
        if (!track.alive(t) || broken) {
            remove();
            return;
        }
        if (entity == null && !spawn(level)) return;
        int tick = Mth.floor(t), flags = track.flags(tick);
        dress(tick);
        entity.setPos(track.x(t), track.y(t), track.z(t));
        entity.setYRot(track.yaw(t));
        entity.setXRot(track.pitch(t));
        entity.setOldPosAndRot();
        entity.setInvisible((flags & Track.INVISIBLE) != 0);
        entity.setSharedFlagOnFire((flags & Track.ON_FIRE) != 0);
        entity.setOnGround((flags & Track.ON_GROUND) != 0);
        if (entity instanceof PrimedTnt tnt && track.removeTick != Integer.MAX_VALUE) tnt.setFuse(track.removeTick - tick);
        if (entity instanceof LivingEntity living) {
            living.yHeadRot = living.yHeadRotO = track.headYaw(t);
            living.yBodyRot = living.yBodyRotO = track.yaw(t);
            double dx = track.x(t) - track.x(t - 1), dz = track.z(t) - track.z(t - 1);
            stride.frame(living.walkAnimation, Math.sqrt(dx * dx + dz * dz), passed, jumped, partial);
            living.hurtTime = Math.max(0, 10 - ticksSince(tick, Track.HURT, true, 10));
            living.deathTime = ticksSince(tick, Track.DEAD, false, 20);
        }
    }

    /** How many ticks back from this one the flag first is ({@code set}) or is not; at most {@code most}. */
    private int ticksSince(int tick, int flag, boolean set, int most) {
        int n = 0;
        while (n < most && ((track.flags(tick - n) & flag) != 0) != set) n++;
        return n;
    }

    /** Displays blend towards their next shape from one game tick to the next; nothing else has to happen. */
    void tick(double t) {
        if (!(entity instanceof Display display)) return;
        float[] now = track.transform(t);
        if (now != null && !Arrays.equals(now, transform)) {
            transform = now;
            ReplayDisplayInvoker access = (ReplayDisplayInvoker) display;
            access.crown$transformation(new Transformation(new Vector3f(now[0], now[1], now[2]),
                    new Quaternionf(now[3], now[4], now[5], now[6]), new Vector3f(now[7], now[8], now[9]),
                    new Quaternionf(now[10], now[11], now[12], now[13])));
            access.crown$interpolation(1);
            access.crown$delay(0);
        }
        display.tick();
    }

    boolean is(Entity other) {
        return entity == other;
    }

    void remove() {
        if (entity == null) return;
        entity.discard();
        entity.onClientRemoval();
        entity = null;
        transform = null;
        Arrays.fill(worn, null);
    }

    private boolean spawn(ClientLevel level) {
        try {
            Identifier key = Identifier.tryParse(track.type);
            EntityType<?> type = key == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElse(null);
            entity = type == null || type == EntityType.PLAYER ? null : type.create(level, EntitySpawnReason.LOAD);
            if (entity == null) {
                broken = true;
                return false;
            }
            if (entity instanceof Display || entity instanceof FallingBlockEntity) load(ItemStack.EMPTY);
            entity.setId(id);
            entity.setUUID(UUID.randomUUID());
            entity.noPhysics = true;
            entity.setPos(track.x(track.spawnTick), track.y(track.spawnTick), track.z(track.spawnTick));
            if (entity instanceof ItemFrame frame) hang(frame);
            level.addEntity(entity);
            return true;
        } catch (RuntimeException e) {
            Reference.LOGGER.warn("Replay: cannot show a {}", track.type, e);
            broken = true;
            entity = null;
            return false;
        }
    }

    /** A frame learns which wall it hangs on from the packet that adds it; the recorded angles tell the side. */
    private void hang(ItemFrame frame) {
        float pitch = track.pitch(track.spawnTick);
        Direction side = pitch < -45 ? Direction.UP : pitch > 45 ? Direction.DOWN : Direction.fromYRot(track.yaw(track.spawnTick));
        frame.recreateFromPacket(new ClientboundAddEntityPacket(id, frame.getUUID(), frame.getX(), frame.getY(), frame.getZ(),
                0, 0, frame.getType(), side.get3DDataValue(), Vec3.ZERO, 0));
    }

    private void dress(int tick) {
        int slots = entity instanceof LivingEntity ? worn.length : 1;
        for (int i = 0; i < slots; i++) {
            Gear gear = track.gear(tick, i);
            if (gear.equals(worn[i])) continue;
            boolean nothing = worn[i] == null && gear.empty();
            worn[i] = gear;
            if (nothing) continue;
            ItemStack stack = gear.toStack(entity.level().registryAccess());
            if (entity instanceof LivingEntity living) living.setItemSlot(EquipmentSlot.values()[i], stack);
            else if (entity instanceof ItemEntity item) item.setItem(stack);
            else if (entity instanceof ThrowableItemProjectile thrown) thrown.setItem(stack);
            else if (entity instanceof ItemFrame frame) frame.setItem(stack, false);
            else if (entity instanceof Display.ItemDisplay) load(stack);
        }
    }

    /** Some looks can only be set the way a saved world does it. */
    private void load(ItemStack item) {
        RegistryOps<Tag> ops = entity.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        CompoundTag tag = new CompoundTag();
        BlockState.CODEC.encodeStart(ops, track.block).ifSuccess(state -> {
            tag.put("block_state", state);
            tag.put("BlockState", state);
        });
        if (!item.isEmpty()) ItemStack.CODEC.encodeStart(ops, item).ifSuccess(stack -> tag.put("item", stack));
        if (!track.itemContext.isEmpty()) tag.putString("item_display", track.itemContext);
        if (!track.billboard.isEmpty()) tag.putString("billboard", track.billboard);
        if (track.brightness >= 0) {
            CompoundTag light = new CompoundTag();
            light.putInt("block", track.brightness >> 4 & 15);
            light.putInt("sky", track.brightness >> 20 & 15);
            tag.put("brightness", light);
        }
        entity.load(TagValueInput.create(ProblemReporter.DISCARDING, entity.registryAccess(), tag));
        transform = null;
    }
}
