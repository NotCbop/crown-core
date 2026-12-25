package com.github.NGoedix.videoplayer.replay.play;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.network.syncher.SynchedEntityData;

/** What the game looks through during a replay. Never part of the level; its position is the eye itself. */
final class Lens extends Entity {

    Lens(Level level) {
        super(EntityType.MARKER, level);
        noPhysics = true;
        refreshDimensions();
    }

    /** No interpolation: the replay camera is worked out for the exact moment of every frame. */
    void place(double x, double y, double z, float yaw, float pitch) {
        setPosRaw(x, y, z);
        setYRot(yaw);
        setXRot(pitch);
        setOldPosAndRot();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return EntityDimensions.fixed(0, 0).withEyeHeight(0);
    }

    @Override
    public void tick() {}

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {}
}
