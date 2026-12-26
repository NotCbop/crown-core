package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.client.RiptideFix;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Fixes MC-136249: riptiding through water with Depth Strider boots loses most of its speed.
 *
 * <p>In {@code LivingEntity#travelInWater} the horizontal velocity is multiplied by a friction
 * factor every tick: 0.8 normally (0.9 while sprinting). Depth Strider pulls that factor toward
 * 0.546, which means more drag, and makes up for it by raising the swim speed. Swimming comes out
 * faster, but a riptide launch gets almost nothing from swim speed and runs on momentum, so the
 * extra drag eats it.</p>
 *
 * <p>While the player is riptiding, this puts the friction factor back to what it would be
 * without Depth Strider. The swim-speed bonus is untouched, and Dolphin's Grace still overrides
 * the factor afterwards as usual. Same idea as Thijmer's Riptide Depth Strider Fix (CC0), based on
 * the analysis on the bug report. Player movement is computed on the client, so this works without
 * a server-side change. It is limited to the local player on a Crown server ({@link RiptideFix}).</p>
 */
@Mixin(LivingEntity.class)
public abstract class RiptideDepthStriderMixin {

    @Shadow protected int autoSpinAttackTicks;

    @Shadow protected abstract float getWaterSlowDown();

    // The first float local is the friction factor; it's final once the Depth Strider blend has
    // been stored, which happens just before getSpeed() is called.
    @ModifyVariable(
            method = "travelInWater(Lnet/minecraft/world/phys/Vec3;DZD)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getSpeed()F"),
            ordinal = 0
    )
    private float crown$undoRiptideDepthStriderDrag(float friction) {
        if (autoSpinAttackTicks <= 0 || !((Object) this instanceof LocalPlayer player) || !RiptideFix.active()) {
            return friction;
        }
        return player.isSprinting() ? 0.9F : getWaterSlowDown();
    }
}
