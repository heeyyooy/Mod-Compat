package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.InteracticPickupInputBridge;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Gives Interactic's right-click pickup one complete input press.
 * A held click that has already picked up an item cannot fall through into
 * vanilla food use on the next startUseItem call.
 */
@Mixin(Minecraft.class)
public abstract class InteracticPickupActionMixin {
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void modcompat$beginPickupAction(CallbackInfo ci) {
        Minecraft minecraft = (Minecraft) (Object) this;

        if (InteracticPickupInputBridge.shouldBlockHeldUse(minecraft)) {
            ci.cancel();
            return;
        }

        // Probe without the pickup scope first: its own raycast may use Swivel,
        // but must not send a second aim sync before Interactic's real pickup raycast.
        InteracticPickupInputBridge.markPickupPressIfTargeted(minecraft);

        // Mark only Interactic's actual raycast below, which performs the pickup.
        SwivelAimBridge.beginPickupAction();
    }

    @Inject(method = "startUseItem", at = @At("RETURN"))
    private void modcompat$endPickupAction(CallbackInfo ci) {
        SwivelAimBridge.endPickupAction();
    }
}
