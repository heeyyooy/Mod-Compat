package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.DragonFlightState;

/**
 * Keeps the player inventory in vanilla 2D while riding a flying Book of Dragons / FAUNA mount.
 * Other Spatial GUI screens remain unaffected.
 */
@Pseudo
@Mixin(targets = "org.tastytrash.spatialGUI.client.SpatialGUIClient", remap = false)
public abstract class SpatialGuiDragonInventoryMixin {
    @Inject(method = "shouldHookScreen", at = @At("HEAD"), cancellable = true, remap = false)
    private static void modcompat$keepInventoryInVanillaWhileDragonFlying(
            Screen screen,
            CallbackInfoReturnable<Boolean> cir) {
        if ((screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen)
                && DragonFlightState.isRidingFlyingDragon()) {
            cir.setReturnValue(false);
        }
    }
}
