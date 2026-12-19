package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Prevents Swivel or another client hook from changing the mounted rider's body rotation
 * while the player is actively attacking the entity under the Orbit Camera crosshair.
 */
@Mixin(Entity.class)
public abstract class SwivelMountedAttackRotationMixin {
    @Inject(method = "setYRot(F)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void modcompat$keepMountedRiderYaw(float yaw, CallbackInfo ci) {
        if (SwivelAimBridge.shouldSuppressMountedAttackRotation((Entity) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "setXRot(F)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void modcompat$keepMountedRiderPitch(float pitch, CallbackInfo ci) {
        if (SwivelAimBridge.shouldSuppressMountedAttackRotation((Entity) (Object) this)) {
            ci.cancel();
        }
    }
}
