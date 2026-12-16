package ru.heeyyooy.modcompat.mixin;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.DragonFlightState;

/**
 * Temporarily disables Swivel's Orbit Camera runtime whenever the player rides a FAUNA mount,
 * whether the mount is grounded or in flight. Swivel's saved configuration is not changed.
 */
@Pseudo
@Mixin(targets = "dev.swivel.client.SwivelRuntime", remap = false)
public abstract class SwivelDragonFlightMixin {
    @Unique
    private static boolean modcompat$loggedSuppression;

    @Unique
    private static final Logger LOGGER = LogUtils.getLogger();

    @Inject(method = "active", at = @At("RETURN"), cancellable = true, remap = false)
    private static void modcompat$disableOrbitCameraDuringDragonRide(
            CallbackInfoReturnable<Boolean> cir) {
        if (DragonFlightState.isRidingDragon()) {
            cir.setReturnValue(false);
            if (!modcompat$loggedSuppression) {
                LOGGER.info("[Mod Compat] Swivel Orbit Camera hook is active: camera input is returned to the mounted FAUNA dragon.");
                modcompat$loggedSuppression = true;
            }
        } else {
            modcompat$loggedSuppression = false;
        }
    }
}
