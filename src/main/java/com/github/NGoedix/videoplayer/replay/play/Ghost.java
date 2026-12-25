package com.github.NGoedix.videoplayer.replay.play;

import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.replay.format.Gear;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Actor;
import com.github.NGoedix.videoplayer.replay.format.Track;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.PlayerTeam;

import java.util.Arrays;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * A recorded player. It exists only on this client and never thinks for itself: every frame it is posed for the exact
 * moment of the replay, so playing, pausing, slow motion and jumping all look the same.
 */
final class Ghost extends RemotePlayer {

    private static final int SWING_TICKS = 6, HURT_TICKS = 10, DEATH_TICKS = 20, USE_LOOK_BACK = 80;

    final Actor actor;
    final Track track;
    private final Component shownName;
    private final Supplier<PlayerSkin> skin;
    private final Stride stride = new Stride();
    private final Gear[] worn = new Gear[EquipmentSlot.values().length];

    private boolean shown, burning, gliding, riding, wet, looking;
    private float swim;

    Ghost(ClientLevel level, Actor actor, Track track, int id) {
        super(level, new GameProfile(actor.id(), actor.name(), textures(actor)));
        this.actor = actor;
        this.track = track;
        // The real player may be in this level too, and an id can only be taken once.
        setId(id);
        setUUID(UUID.randomUUID());
        shownName = Component.literal(StreamerMode.shown(actor.name())).withColor(Ink.light(actor.rgb(), 0.45f) & 0xFFFFFF);
        skin = actor.skin().isEmpty() ? () -> Heads.skin(actor.id(), actor.name())
                : Minecraft.getInstance().getSkinManager().createLookup(getGameProfile(), false);
        Arrays.fill(worn, Gear.NONE);
    }

    private static PropertyMap textures(Actor actor) {
        if (actor.skin().isEmpty()) return PropertyMap.EMPTY;
        String signature = actor.skinSignature().isEmpty() ? null : actor.skinSignature();
        return new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", actor.skin(), signature)));
    }

    /** In sight, in the game and not dead. */
    boolean aliveAt(int tick) {
        int flags = track.flags(tick);
        return (flags & Track.PRESENT) != 0 && (flags & (Track.DEAD | Track.SPECTATOR)) == 0;
    }

    /**
     * @param t       the moment, in replay ticks
     * @param passed  replay ticks played since the last frame, 0 while paused
     * @param jumped  the moment was picked, not played up to
     * @param looking the camera is inside this head
     * @param partial how far the game is into its own tick
     */
    void frame(double t, double passed, boolean jumped, boolean looking, float partial) {
        int tick = Mth.floor(t), flags = track.flags(tick);
        this.looking = looking;

        double x = track.x(t), y = track.y(t), z = track.z(t);
        setPos(x, y, z);
        setYRot(Mth.wrapDegrees(track.yaw(t)));
        setXRot(track.pitch(t));
        setOldPosAndRot();
        yHeadRot = yHeadRotO = track.headYaw(t);
        yBodyRot = yBodyRotO = track.bodyYaw(t);

        double back = Math.max(track.firstTick, t - 1);
        double dx = track.x(back + 1) - track.x(back), dy = track.y(back + 1) - track.y(back), dz = track.z(back + 1) - track.z(back);
        setDeltaMovement(dx, dy, dz);
        setOnGround((flags & Track.ON_GROUND) != 0);
        stride.frame(walkAnimation, Math.sqrt(dx * dx + dz * dz), passed, jumped, partial);

        gliding = (flags & Track.GLIDE) != 0;
        riding = (flags & Track.RIDING) != 0;
        burning = (flags & Track.ON_FIRE) != 0;
        boolean sneaking = (flags & Track.SNEAK) != 0, swimming = (flags & Track.SWIM) != 0;
        setPose(gliding ? Pose.FALL_FLYING : swimming ? Pose.SWIMMING : sneaking ? Pose.CROUCHING : Pose.STANDING);
        setShiftKeyDown(sneaking);
        setSprinting((flags & Track.SPRINT) != 0);
        setInvisible((flags & Track.INVISIBLE) != 0);
        wet = swimming && level().getFluidState(blockPosition()).is(FluidTags.WATER);
        swim = jumped ? (swimming ? 1 : 0) : Mth.clamp(swim + (float) passed * (swimming ? 0.09f : -0.09f), 0, 1);
        fallFlyTicks = gliding ? lasting(Track.GLIDE, tick, 20) : 0;

        dress(tick);
        boolean offhand = (flags & Track.OFFHAND) != 0;
        swingingArm = offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        float swing = track.since(Track.SWING, t, SWING_TICKS);
        attackAnim = oAttackAnim = swing < 0 || swing >= SWING_TICKS ? 0 : swing / SWING_TICKS;
        use((flags & Track.USING) != 0, offhand, tick);

        float hurt = track.since(Track.HURT, t, HURT_TICKS);
        hurtDuration = HURT_TICKS;
        hurtTime = hurt < 0 || hurt >= HURT_TICKS ? 0 : HURT_TICKS - (int) hurt;
        int dead = (flags & Track.DEAD) == 0 ? 0 : lasting(Track.DEAD, tick, DEATH_TICKS);
        deathTime = dead;
        shown = (flags & Track.PRESENT) != 0 && (flags & Track.SPECTATOR) == 0 && dead < DEATH_TICKS;
    }

    /** For how many ticks in a row, this one included, a state has lasted; at most {@code most}. */
    private int lasting(int flag, int tick, int most) {
        int n = 0;
        while (n < most && track.has(tick - n, flag)) n++;
        return n;
    }

    private void dress(int tick) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            int i = slot.ordinal();
            Gear gear = track.gear(tick, i);
            if (gear.equals(worn[i])) continue;
            worn[i] = gear;
            equipment.set(slot, gear.toStack(level().registryAccess()));
        }
    }

    private void use(boolean using, boolean offhand, int tick) {
        setLivingEntityFlag(LIVING_ENTITY_FLAG_IS_USING, using);
        setLivingEntityFlag(LIVING_ENTITY_FLAG_OFF_HAND, using && offhand);
        useItem = using ? getItemInHand(getUsedItemHand()) : ItemStack.EMPTY;
        useItemRemaining = using ? useItem.getUseDuration(this) - lasting(Track.USING, tick, USE_LOOK_BACK) : 0;
    }

    // ---- what the renderer asks --------------------------------------------------------------------------------

    /** Called once per game tick instead of the usual player logic: only the cape and the elytra need it. */
    @Override
    public void tick() {
        avatarState().tick(position(), getDeltaMovement());
        updateBob();
        elytraAnimationState.tick();
    }

    @Override
    public boolean shouldRender(double camX, double camY, double camZ) {
        return shown && !looking;
    }

    @Override
    public PlayerSkin getSkin() {
        return skin.get();
    }

    @Override
    public Component getDisplayName() {
        return shownName;
    }

    @Override
    public Component belowNameDisplay() {
        return null;
    }

    @Override
    public PlayerTeam getTeam() {
        return null;
    }

    @Override
    public GameType gameMode() {
        return GameType.SURVIVAL;
    }

    @Override
    public boolean isModelPartShown(PlayerModelPart part) {
        return true;
    }

    @Override
    public float getSwimAmount(float partial) {
        return swim;
    }

    @Override
    public boolean isFallFlying() {
        return gliding;
    }

    @Override
    public boolean isInWater() {
        return wet;
    }

    @Override
    public boolean isOnFire() {
        return burning;
    }

    @Override
    public boolean isPassenger() {
        return riding;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }
}
