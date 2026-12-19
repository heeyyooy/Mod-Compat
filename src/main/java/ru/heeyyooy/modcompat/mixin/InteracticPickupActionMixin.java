package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.InteracticPickupInputBridge;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Detects a targeted Interactic pickup before its own startUseItem hook cancels
 * the vanilla action. The same held press cannot fall through into food use.
 */
@Mixin(value = Minecraft.class, priority = 2000)
public abstract class InteracticPickupActionMixin {
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void modcompat$beginPickupAction(CallbackInfo ci) {
        Minecraft minecraft = (Minecraft) (Object) this;

        if (InteracticPickupInputBridge.shouldBlockHeldUse(minecraft)) {
            ci.cancel();
            return;
        }

        // Probe before opening the Swivel pickup scope to avoid duplicate aim sync.
        InteracticPickupInputBridge.markPickupPressIfTargeted(minecraft);

        // Mark only Interactic's actual raycast below, which performs the pickup.
        SwivelAimBridge.beginPickupAction();
    }

    @Inject(method = "startUseItem", at = @At("RETURN"))
    private void modcompat$endPickupAction(CallbackInfo ci) {
        SwivelAimBridge.endPickupAction();
    }
}
