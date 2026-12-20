package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Corrects crosshair picking only while riding a horse with Swivel Orbit Camera active.
 * The standard GameRenderer result is left untouched in all other situations.
 */
@Mixin(GameRenderer.class)
public abstract class SwivelMountedOrbitPickingMixin {
    @Inject(method = "pick(F)V", at = @At("TAIL"), require = 0)
    private void modcompat$pickFromMountedOrbitCamera(float partialTicks, CallbackInfo ci) {
        SwivelAimBridge.updateMountedOrbitCrosshair(partialTicks);
    }
}
