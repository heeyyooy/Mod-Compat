package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Irons' Artifice draws a custom gun/scope reticle from its own GUI overlay.
 * Apply Swivel's configured Free Look crosshair policy to that reticle as well, so it
 * disappears under exactly the same setting as Minecraft's normal crosshair.
 */
@Pseudo
@Mixin(targets = "io.redspace.irons_artifice.client.gui.CrosshairRenderer", remap = false)
public abstract class IronsArtificeFreeLookCrosshairMixin {
    @Inject(
            method = "renderGunCrosshair(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)Z",
            at = @At("HEAD"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private static void modcompat$hideIronsReticleDuringFreeLook(
            GuiGraphics graphics,
            DeltaTracker deltaTracker,
            CallbackInfoReturnable<Boolean> cir) {
        if (SwivelAimBridge.shouldHideFreeLookCrosshair()) {
            cir.setReturnValue(false);
        }
    }
}
