package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Prevents Swivel from directly writing the Orbit Camera yaw into the local horse.
 * Rider yaw is intentionally not cancelled; passenger rotation is handled separately.
 */
@Mixin(Entity.class)
public abstract class SwivelMountedAttackRotationMixin {
    @Inject(method = "setYRot(F)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void modcompat$preserveHorseYawDuringMountedAction(float yaw, CallbackInfo ci) {
        Entity entity = (Entity) (Object) this;
        if (SwivelAimBridge.shouldUseVanillaMountedControls(entity)) {
            return;
        }
        if (SwivelAimBridge.shouldPreserveMountedVehicleYaw(entity)) {
            ci.cancel();
        }
    }
}
