package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.InteracticFoodPickupBridge;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Gives Interactic pickup first refusal on right-click when the player is holding food.
 * Without this early check Minecraft can begin eating before Interactic reaches its
 * normal item-raycast injection.
 */
@Mixin(Minecraft.class)
public abstract class InteracticPickupActionMixin {
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void modcompat$beginPickupAction(CallbackInfo ci) {
        Minecraft minecraft = (Minecraft) (Object) this;
        SwivelAimBridge.beginPickupAction();

        if (InteracticFoodPickupBridge.tryHandleFoodPickup(minecraft)) {
            // The early raycast consumes the pickup scope and aims at the exact item.
            // Close it explicitly because cancelling here skips the RETURN injection.
            SwivelAimBridge.endPickupAction();
            ci.cancel();
            return;
        }

        // If the probe found no item (or the feature is disabled), its raycast hook
        // may have consumed the scope. Restore it for Interactic's original injection.
        SwivelAimBridge.beginPickupAction();
    }

    @Inject(method = "startUseItem", at = @At("RETURN"))
    private void modcompat$endPickupAction(CallbackInfo ci) {
        SwivelAimBridge.endPickupAction();
    }
}
