package ru.heeyyooy.modcompat.mixin;

import com.mojang.logging.LogUtils;
import net.minecraft.client.gui.screens.Screen;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.DragonFlightState;

/**
 * One central policy for all Spatial GUI screens: while the local player rides
 * a FAUNA / Book of Dragons mount, no screen is eligible for 3D presentation.
 *
 * This applies to vanilla inventories and third-party screens alike (EMI,
 * QuestLog, and any other mod screen). Spatial GUI's saved configuration is
 * never modified; ordinary 3D behavior resumes after dismount.
 */
@Pseudo
@Mixin(targets = "org.tastytrash.spatialGUI.client.SpatialGUIClient", remap = false)
public abstract class SpatialGuiDragonRidingMixin {
    @Unique
    private static final Logger LOGGER = LogUtils.getLogger();

    @Unique
    private static boolean modcompat$loggedScreenSuppression;

    @Inject(
            method = "shouldHookScreen(Lnet/minecraft/client/gui/screens/Screen;)Z",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private static void modcompat$disableEverySpatialGuiScreenWhileMounted(
            Screen screen,
            CallbackInfoReturnable<Boolean> cir) {
        if (DragonFlightState.isRidingDragon()) {
            cir.setReturnValue(false);
            if (screen != null && !modcompat$loggedScreenSuppression) {
                LOGGER.info("[Mod Compat] Spatial GUI is bypassed for all screens while riding a FAUNA mount. Vanilla 2D screen retained for: {}.",
                        screen.getClass().getName());
                modcompat$loggedScreenSuppression = true;
            }
        } else {
            modcompat$loggedScreenSuppression = false;
        }
    }

    @Inject(method = "shouldHideHud()Z", at = @At("HEAD"), cancellable = true, remap = false)
    private static void modcompat$keepHudVisibleWhileMounted(CallbackInfoReturnable<Boolean> cir) {
        if (DragonFlightState.isRidingDragon()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "shouldHideHotbar()Z", at = @At("HEAD"), cancellable = true, remap = false)
    private static void modcompat$keepHotbarVisibleWhileMounted(CallbackInfoReturnable<Boolean> cir) {
        if (DragonFlightState.isRidingDragon()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "shouldHideCrosshair()Z", at = @At("HEAD"), cancellable = true, remap = false)
    private static void modcompat$keepCrosshairVisibleWhileMounted(CallbackInfoReturnable<Boolean> cir) {
        if (DragonFlightState.isRidingDragon()) {
            cir.setReturnValue(false);
        }
    }
}
