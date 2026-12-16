package ru.heeyyooy.modcompat.mixin;

import com.mojang.logging.LogUtils;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.DragonFlightState;

/**
 * Keeps the player inventory in vanilla 2D whenever riding a Book of Dragons / FAUNA mount.
 * Other Spatial GUI screens remain unaffected.
 */
@Pseudo
@Mixin(targets = "org.tastytrash.spatialGUI.client.SpatialGUIClient", remap = false)
public abstract class SpatialGuiDragonInventoryMixin {
    @Unique
    private static boolean modcompat$loggedInventorySuppression;

    @Unique
    private static final Logger LOGGER = LogUtils.getLogger();

    @Inject(method = "shouldHookScreen", at = @At("HEAD"), cancellable = true, remap = false)
    private static void modcompat$keepInventoryInVanillaWhileDragonRiding(
            Screen screen,
            CallbackInfoReturnable<Boolean> cir) {
        boolean mounted = DragonFlightState.isRidingDragon();
        boolean playerInventory = screen instanceof InventoryScreen
                || screen instanceof CreativeModeInventoryScreen;

        if (mounted && playerInventory) {
            cir.setReturnValue(false);
            if (!modcompat$loggedInventorySuppression) {
                LOGGER.info("[Mod Compat] Spatial GUI inventory hook is active: player inventory stays in vanilla 2D while riding a FAUNA dragon.");
                modcompat$loggedInventorySuppression = true;
            }
        } else if (!mounted) {
            modcompat$loggedInventorySuppression = false;
        }
    }
}
