package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Keeps a ridden horse's yaw independent from the rider's temporary Orbit Camera attack aim.
 * The rider rotation itself remains untouched so side attacks continue to face the crosshair.
 */
@Mixin(Entity.class)
public abstract class SwivelMountedAttackRotationMixin {
    @Inject(method = "setYRot(F)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void modcompat$preserveHorseYawDuringMountedAttack(float yaw, CallbackInfo ci) {
        Entity entity = (Entity) (Object) this;
        if (SwivelAimBridge.shouldPreserveMountedVehicleYaw(entity)) {
            ci.cancel();
            return;
        }

        SwivelAimBridge.captureMountedAttackHeading(entity);
    }

    @Inject(method = "setXRot(F)V", at = @At("HEAD"), require = 0)
    private void modcompat$captureHeadingBeforePitchChange(float pitch, CallbackInfo ci) {
        SwivelAimBridge.captureMountedAttackHeading((Entity) (Object) this);
    }
}
