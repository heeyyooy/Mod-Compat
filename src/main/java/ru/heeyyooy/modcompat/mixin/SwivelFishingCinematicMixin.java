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
import ru.heeyyooy.modcompat.compat.AfkFishingCinematicState;

/**
 * Disables Swivel's Orbit Camera only while Ji AFK Cinematic runs its fishing cutscene.
 * Swivel's wanted() method is the actual activation gate and deactivates ORBIT when false.
 */
@Pseudo
@Mixin(targets = "dev.swivel.client.SwivelRuntime", remap = false)
public abstract class SwivelFishingCinematicMixin {
    @Unique
    private static final Logger LOGGER = LogUtils.getLogger();

    @Unique
    private static boolean modcompat$loggedFishingSuppression;

    @Inject(method = "active()Z", at = @At("RETURN"), cancellable = true, remap = false)
    private static void modcompat$hideOrbitActiveStateDuringFishing(
            CallbackInfoReturnable<Boolean> cir) {
        if (modcompat$isFishingCinematicActive()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "wanted(Lnet/minecraft/client/Minecraft;)Z",
            at = @At("RETURN"), cancellable = true, remap = false)
    private static void modcompat$preventOrbitActivationDuringFishing(
            Minecraft minecraft,
            CallbackInfoReturnable<Boolean> cir) {
        if (modcompat$isFishingCinematicActive()) {
            cir.setReturnValue(false);
        }
    }

    @Unique
    private static boolean modcompat$isFishingCinematicActive() {
        boolean active = AfkFishingCinematicState.isActive();
        if (active && !modcompat$loggedFishingSuppression) {
            LOGGER.info("[Mod Compat] Swivel Orbit Camera is suppressed during the Ji AFK Cinematic fishing scene.");
            modcompat$loggedFishingSuppression = true;
        } else if (!active) {
            modcompat$loggedFishingSuppression = false;
        }
        return active;
    }
}
