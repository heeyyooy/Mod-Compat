package ru.heeyyooy.modcompat.mixin;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.DragonFlightState;

/**
 * Prevents Swivel from activating its OrbitCamera while the local player rides a FAUNA mount.
 * The saved SwivelConfig.enabled setting is not modified; normal behavior resumes after dismount.
 */
@Pseudo
@Mixin(targets = "dev.swivel.client.SwivelRuntime", remap = false)
public abstract class SwivelDragonFlightMixin {
    @Unique
    private static boolean modcompat$loggedActiveSuppression;

    @Unique
    private static boolean modcompat$loggedWantedSuppression;

    @Unique
    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Keep Swivel's public active-state query consistent for other compatibility callers.
     * This alone is not the activation gate; wanted() below handles the actual camera state.
     */
    @Inject(method = "active()Z", at = @At("RETURN"), cancellable = true, remap = false)
    private static void modcompat$hideOrbitActiveStateWhileMounted(
            CallbackInfoReturnable<Boolean> cir) {
        if (DragonFlightState.isRidingDragon()) {
            cir.setReturnValue(false);
            if (!modcompat$loggedActiveSuppression) {
                LOGGER.info("[Mod Compat] SwivelRuntime.active() is suppressed while riding a FAUNA mount.");
                modcompat$loggedActiveSuppression = true;
            }
        } else {
            modcompat$loggedActiveSuppression = false;
        }
    }

    /**
     * SwivelRuntime.updateState() calls wanted() every frame. When wanted() is false and the
     * OrbitCamera is active, Swivel itself calls ORBIT.deactivate(). This is the actual camera
     * activation gate; overriding active() alone does not stop updateState() from reactivating it.
     */
    @Inject(method = "wanted(Lnet/minecraft/client/Minecraft;)Z",
            at = @At("RETURN"), cancellable = true, remap = false)
    private static void modcompat$preventOrbitActivationWhileMounted(
            Minecraft minecraft,
            CallbackInfoReturnable<Boolean> cir) {
        if (DragonFlightState.isRidingDragon()) {
            cir.setReturnValue(false);
            if (!modcompat$loggedWantedSuppression) {
                LOGGER.info("[Mod Compat] SwivelRuntime.wanted() is forced false while mounted; Swivel updateState() deactivates Orbit Camera.");
                modcompat$loggedWantedSuppression = true;
            }
        } else {
            modcompat$loggedWantedSuppression = false;
        }
    }
}
