package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.DragonFlightState;

/**
 * Temporarily disables Swivel's Orbit Camera runtime while the player rides a flying FAUNA mount.
 * Swivel's saved configuration is not changed.
 */
@Pseudo
@Mixin(targets = "dev.swivel.client.SwivelRuntime", remap = false)
public abstract class SwivelDragonFlightMixin {
    @Inject(method = "active", at = @At("RETURN"), cancellable = true, remap = false)
    private static void modcompat$disableOrbitCameraDuringDragonFlight(
            CallbackInfoReturnable<Boolean> cir) {
        if (DragonFlightState.isRidingFlyingDragon()) {
            cir.setReturnValue(false);
        }
    }
}
