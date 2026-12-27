package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/** Hides Iron's Artifice's ammunition counter during on-foot first-person Free Look only. */
@Pseudo
@Mixin(targets = "io.redspace.irons_artifice.client.gui.AmmoCountHudOverlay", remap = false)
public abstract class IronsArtificeFreeLookAmmoHudMixin {
    @Inject(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private static void modcompat$hideAmmoCounterDuringFreeLook(
            GuiGraphics graphics,
            DeltaTracker deltaTracker,
            CallbackInfo ci) {
        if (SwivelAimBridge.isOnFootFirstPersonFreeLookPresentationActive(Minecraft.getInstance().player)) {
            ci.cancel();
        }
    }
}
