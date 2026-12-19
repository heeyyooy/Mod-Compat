package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Captures the pre-aim rider and horse headings before Swivel changes the rider rotation.
 * The rotation itself is deliberately allowed so the rider can face a side target.
 */
@Mixin(Entity.class)
public abstract class SwivelMountedAttackRotationMixin {
    @Inject(method = "setYRot(F)V", at = @At("HEAD"), require = 0)
    private void modcompat$captureHeadingBeforeYawChange(float yaw, CallbackInfo ci) {
        SwivelAimBridge.captureMountedAttackHeading((Entity) (Object) this);
    }

    @Inject(method = "setXRot(F)V", at = @At("HEAD"), require = 0)
    private void modcompat$captureHeadingBeforePitchChange(float pitch, CallbackInfo ci) {
        SwivelAimBridge.captureMountedAttackHeading((Entity) (Object) this);
    }
}
