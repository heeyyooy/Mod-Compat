package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/** Keeps the rendered head and body aligned with the rider's unchanged mounted heading. */
@Mixin(LivingEntity.class)
public abstract class SwivelMountedAttackLivingRotationMixin {
    @Inject(method = "setYHeadRot(F)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void modcompat$keepMountedHeadYaw(float yaw, CallbackInfo ci) {
        if (SwivelAimBridge.shouldSuppressMountedAttackRotation((LivingEntity) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "setYBodyRot(F)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void modcompat$keepMountedBodyYaw(float yaw, CallbackInfo ci) {
        if (SwivelAimBridge.shouldSuppressMountedAttackRotation((LivingEntity) (Object) this)) {
            ci.cancel();
        }
    }
}
