package com.github.NGoedix.videoplayer.combat;

import com.github.NGoedix.videoplayer.network.ArrowMessage;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.entity.state.ArrowRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.TippableArrowRenderState;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Client-thread only. The preview exists solely in the render list, never in the level. */
public final class ArrowPrediction {
    private static final List<Shot> shots = new ArrayList<>();
    private static final List<Echo> echoes = new ArrayList<>();
    private static ClientLevel world;
    private static long lease;
    private static int sequence;

    private ArrowPrediction() {}

    private static final class Shot {
        final int sequence;
        final long released;
        final ArrowPath path;
        int entityId;
        Arrow arrow;
        ArrowRenderState vanilla;
        Vec3 renderedPosition;
        Vec3 occlusion;
        Vec3 trailStart;
        final boolean fullDraw;

        Shot(int sequence, long released, ArrowPath path, boolean fullDraw) {
            this.sequence = sequence;
            this.released = released;
            this.path = path;
            this.fullDraw = fullDraw;
            this.trailStart = path.last();
        }

        void drawTrail() {
            Vec3 next = path.last();
            Vec3 motion = next.subtract(trailStart);
            if (occlusion == null && motion.lengthSqr() > 1e-6
                    && (arrow == null ? fullDraw : arrow.isCritArrow())) {
                for (int i = 0; i < 4; i++) {
                    Vec3 point = trailStart.lerp(next, i / 4.0);
                    world.addParticle(ParticleTypes.CRIT, point.x, point.y, point.z,
                            -motion.x, -motion.y + 0.2, -motion.z);
                }
            }
            trailStart = next;
        }
    }

    private record Echo(ArrowMessage message, long received) {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ArrowMessage.TYPE, (msg, context) ->
                receive(context.client(), msg));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (world == null) return;
            long now = System.nanoTime();
            if (client.level != world || now - lease >= 0 || client.player == null || !client.player.isAlive()) {
                reset();
                return;
            }
            shots.removeIf(s -> s.arrow == null ? now - s.released >= ArrowPath.TIMEOUT
                    : s.arrow.isRemoved() || now - s.released >= 10_000_000_000L);
            echoes.removeIf(e -> now - e.received > 4 * ArrowPath.TICK);
            for (Shot shot : shots) shot.drawTrail();
        });
        ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (level != world || shots.isEmpty() || !(entity instanceof Arrow arrow)
                    || arrow.getOwner() != Minecraft.getInstance().player) return;
            for (Shot shot : shots) {
                if (shot.entityId == arrow.getId()) {
                    shot.arrow = arrow;
                    shot.path.confirm(System.nanoTime() - shot.released, arrow.position(), arrow.getDeltaMovement());
                    return;
                }
            }
            // Unexpected spawn order or a plugin replaced the projectile. Prefer vanilla.
            shots.removeIf(s -> s.arrow == null && s.entityId == 0);
        });
    }

    public static boolean hasPreview(AbstractArrow arrow) {
        for (Shot shot : shots) if (shot.arrow == arrow) return true;
        return false;
    }

    private static void reset() {
        world = null;
        shots.clear();
        echoes.clear();
    }

    private static void receive(Minecraft client, ArrowMessage msg) {
        long now = System.nanoTime();
        if (msg.sequence() == 0) {
            if (world != client.level || msg.entityId() != 1) reset();
            if (msg.entityId() == 1 && !client.isLocalServer()) {
                world = client.level;
                lease = now + 3_000_000_000L;
            }
            return;
        }
        if (world == null || client.level != world) return;
        for (var it = shots.iterator(); it.hasNext();) {
            Shot shot = it.next();
            if (shot.sequence != msg.sequence() || shot.entityId != 0) continue;
            // Purpur plays the vanilla release even if a bow/launch event was cancelled.
            // A missing marker timeout (-1) has no corresponding sound.
            if (msg.entityId() >= 0 && now - shot.released < ArrowPath.TIMEOUT) echoes.add(new Echo(msg, now));
            if (msg.entityId() <= 0 || now - shot.released >= ArrowPath.TIMEOUT) {
                it.remove();
                return;
            }
            shot.entityId = msg.entityId();
            return;
        }
    }

    public static void release(Player player) {
        Minecraft client = Minecraft.getInstance();
        long now = System.nanoTime();
        if (world == null || client.level != world || now - lease >= 0 || player != client.player
                || !player.isAlive() || player.isSpectator() || player.isInWater() || shots.size() >= 8
                || !player.isUsingItem() || !player.getUseItem().is(Items.BOW)
                || !player.getProjectile(player.getUseItem()).is(Items.ARROW)
                || !ClientPlayNetworking.canSend(ArrowMessage.TYPE)) return;
        float power = BowItem.getPowerForTime(player.getTicksUsingItem());
        if (power < 0.1F) return;

        // Crown disables relative projectile velocity. Do not add shooter movement or roll spread.
        Vec3 origin = player.getEyePosition().add(0, -0.1F, 0);
        Vec3 velocity = player.getLookAngle().normalize().scale(power * 3.0F);
        sequence = sequence == Integer.MAX_VALUE ? 1 : sequence + 1;
        shots.add(new Shot(sequence, now, new ArrowPath(origin, velocity), power == 1.0F));
        // RELEASE_USE_ITEM carries no aim. Flush the current view before the marker and release.
        client.getConnection().send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(),
                player.onGround(), player.horizontalCollision));
        ClientPlayNetworking.send(ArrowMessage.release(sequence));
        player.playSound(SoundEvents.ARROW_SHOOT, 1.0F, 1.0F / 1.4F + power * 0.5F);
    }

    public static boolean consumeEcho(ClientboundSoundPacket packet) {
        if (echoes.isEmpty() || packet.getSound().value() != SoundEvents.ARROW_SHOOT
                || packet.getSource() != SoundSource.PLAYERS) return false;
        for (var it = echoes.iterator(); it.hasNext();) {
            Echo echo = it.next();
            ArrowMessage m = echo.message;
            if (System.nanoTime() - echo.received <= 4 * ArrowPath.TICK
                    && packet.getX() * 8 == m.soundX() && packet.getY() * 8 == m.soundY()
                    && packet.getZ() * 8 == m.soundZ()) {
                it.remove();
                return true;
            }
        }
        return false;
    }

    private static Vec3 clip(Vec3 from, Vec3 to) {
        var hit = world.clipIncludingBorder(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, Minecraft.getInstance().player));
        return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
    }

    private static Vec3 playerInPath(Vec3 from, Vec3 to, ArrowPath path, long age) {
        Player shooter = Minecraft.getInstance().player;
        Vec3 closest = null;
        for (Player other : world.players()) {
            if (other == shooter || !other.isAlive() || other.isSpectator()
                    || other.isInvisibleTo(shooter) || !shooter.canHarmPlayer(other)) continue;
            // Include the latest received position, which the rendered player may still be
            // interpolating towards. Only occlude the model. Never send or announce a hit.
            Vec3 step = other.position().subtract(other.xo, other.yo, other.zo);
            var box = other.getBoundingBox().expandTowards(other.getInterpolation().position()
                    .subtract(other.position())).expandTowards(path.playerLead(age, step)).inflate(0.3);
            Vec3 hit = box.clip(from, to).orElse(null);
            if (hit != null && (closest == null || from.distanceToSqr(hit) < from.distanceToSqr(closest))) {
                closest = hit;
            }
        }
        return closest;
    }

    public static void render(Camera camera, LevelRenderState output) {
        if (shots.isEmpty() || world != Minecraft.getInstance().level || Minecraft.getInstance().player == null) return;
        long now = System.nanoTime();
        for (var it = shots.iterator(); it.hasNext();) {
            Shot shot = it.next();
            long age = now - shot.released;
            Arrow arrow = shot.arrow;
            ArrowRenderState state = shot.vanilla;
            shot.vanilla = null;
            shot.renderedPosition = null;
            if (arrow == null && age >= ArrowPath.TIMEOUT) continue;
            if (arrow != null && (arrow.isRemoved() || arrow.isInWater()
                    || arrow.getDeltaMovement().dot(shot.path.velocity()) < 0 && arrow.shakeTime == 0)) {
                it.remove();
                continue;
            }

            Vec3 from = shot.path.last();
            Vec3 p = shot.path.sample(age, ArrowPrediction::clip);
            Vec3 v = shot.path.velocity();
            if (shot.occlusion == null) shot.occlusion = playerInPath(from, p, shot.path, age);
            if (shot.occlusion != null) {
                // A near miss becomes visible again once the actual arrow clears the player.
                if (arrow != null && arrow.position().subtract(shot.occlusion).dot(v.normalize()) > 0.8) {
                    it.remove();
                } else if (state != null) {
                    output.entityRenderStates.remove(state);
                }
                continue;
            }
            if (camera.position().distanceToSqr(p) < 0.16) {
                if (state != null) output.entityRenderStates.remove(state);
                continue;
            }
            if (state == null) {
                if (arrow != null) continue; // Respect vanilla culling.
                state = new TippableArrowRenderState();
                state.entityType = EntityType.ARROW;
                output.entityRenderStates.add(state);
            }
            shot.renderedPosition = p;
            state.x = p.x;
            state.y = p.y;
            state.z = p.z;
            state.distanceToCameraSq = camera.position().distanceToSqr(p);
            state.lightCoords = LevelRenderer.getLightColor(world, BlockPos.containing(p));
            state.yRot = (float) Math.toDegrees(Math.atan2(v.x, v.z));
            state.xRot = (float) Math.toDegrees(Math.atan2(v.y, v.horizontalDistance()));
        }
    }

    // The debug renderer runs after render-state extraction. Use that exact sample,
    // including before spawn, and skip previews hidden by a player or by culling.
    public static void drawDebugBoxes() {
        if (shots.isEmpty() || world != Minecraft.getInstance().level) return;
        for (Shot shot : shots) {
            Vec3 p = shot.renderedPosition;
            if (p == null || (shot.arrow != null && shot.arrow.isInvisible())) continue;
            Gizmos.cuboid(EntityType.ARROW.getDimensions().makeBoundingBox(p), GizmoStyle.stroke(0xFF36E1FF));
            Gizmos.point(p, 0xFF36E1FF, 2.0F);
        }
    }

    // The entity renderer owns the arrow after spawn. Only adjust its disposable render state.
    public static void reconcile(Arrow arrow, EntityRenderState state) {
        if (shots.isEmpty() || world != arrow.level() || !(state instanceof ArrowRenderState rendered)) return;
        for (Shot shot : shots) {
            if (shot.arrow == arrow) {
                shot.vanilla = rendered;
                return;
            }
        }
    }
}
