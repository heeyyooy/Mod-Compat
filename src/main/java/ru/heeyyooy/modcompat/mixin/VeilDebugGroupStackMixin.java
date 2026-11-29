package ru.heeyyooy.modcompat.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SpatialGuiState;
import ru.heeyyooy.modcompat.compat.VeilDebugGroupState;

/**
 * Guards Veil 4.3.2's GL debug-group stack against unmatched profiler pops while
 * Spatial GUI is rendering a screen. This does not change rendering or physics.
 */
@Pseudo
@Mixin(targets = "foundry.veil.api.client.render.ext.VeilDebug$2", remap = false)
public abstract class VeilDebugGroupStackMixin {

    @Inject(method = "pushDebugGroup", at = @At("HEAD"), remap = false)
    private void modCompat$trackDebugGroupPush(CharSequence message, CallbackInfo ci) {
        if (RenderSystem.isOnRenderThread()) {
            VeilDebugGroupState.onPush();
        }
    }

    @Inject(method = "popDebugGroup", at = @At("HEAD"), cancellable = true, remap = false)
    private void modCompat$guardDebugGroupPop(CallbackInfo ci) {
        if (RenderSystem.isOnRenderThread()
                && !VeilDebugGroupState.onPop(SpatialGuiState.isActiveOrClosing())) {
            ci.cancel();
        }
    }
}
