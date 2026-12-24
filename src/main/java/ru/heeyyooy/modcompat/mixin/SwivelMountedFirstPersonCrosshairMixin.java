package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Keeps the crosshair visible while using Swivel Free Look in first person on horseback.
 * Irons' Artifice can still replace the vanilla crosshair with its own gun/scope reticle.
 */
@Pseudo
@Mixin(targets = "dev.swivel.client.SwivelRuntime", remap = false)
public abstract class SwivelMountedFirstPersonCrosshairMixin {
    @Inject(
            method = "crosshair(Z)Z",
            at = @At("RETURN"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private static void modcompat$keepMountedFreeLookCrosshairVisible(
            boolean vanilla,
            CallbackInfoReturnable<Boolean> cir) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.options.hideGui
                && SwivelAimBridge.isMountedFirstPersonFreeLookActive(minecraft.player)) {
            cir.setReturnValue(true);
        }
    }
}
