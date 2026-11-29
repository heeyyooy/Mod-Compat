package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.VeilDebugGroupState;

/**
 * Guards Veil 4.3.x's GL debug-group stack against profiler pop calls without a
 * matching render-thread push. This only affects OpenGL diagnostics, not rendering.
 */
@Pseudo
@Mixin(targets = "foundry.veil.api.client.render.ext.VeilDebug$2", remap = false)
public abstract class VeilDebugGroupStackMixin {

    @Inject(method = "pushDebugGroup", at = @At("HEAD"), remap = false)
    private void modCompat$trackDebugGroupPush(CharSequence message, CallbackInfo ci) {
        VeilDebugGroupState.onPush();
    }

    @Inject(method = "popDebugGroup", at = @At("HEAD"), cancellable = true, remap = false)
    private void modCompat$guardDebugGroupPop(CallbackInfo ci) {
        if (!VeilDebugGroupState.onPop()) {
            ci.cancel();
        }
    }
}
