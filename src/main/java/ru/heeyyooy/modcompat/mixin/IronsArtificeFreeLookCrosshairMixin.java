package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/** Hides Irons' Artifice's dynamic weapon reticle during on-foot Free Look. */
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
    private static void modcompat$hideDynamicGunReticle(
            GuiGraphics graphics,
            DeltaTracker deltaTracker,
            CallbackInfoReturnable<Boolean> cir) {
        if (SwivelAimBridge.isOnFootFirstPersonFreeLookPresentationActive(
                net.minecraft.client.Minecraft.getInstance().player)) {
            // false means Irons' Artifice did not draw/consume the vanilla crosshair.
            cir.setReturnValue(false);
        }
    }
}
