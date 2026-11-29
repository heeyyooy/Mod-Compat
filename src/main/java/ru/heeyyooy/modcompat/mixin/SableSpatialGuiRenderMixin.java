package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SpatialGuiState;

/**
 * Prevents Sable's Veil-backed sub-level render passes from running inside Spatial GUI's 3D screen mode.
 *
 * The workaround only suspends Sable's client-side sub-level visuals while the screen is active or closing.
 * Sable physics and the regular world renderer remain enabled.
 */
@Pseudo
@Mixin(
        targets = "dev.ryanhcode.sable.sublevel.render.dispatcher.VanillaSubLevelRenderDispatcher",
        remap = false
)
public abstract class SableSpatialGuiRenderMixin {

    @Inject(method = "renderSectionLayer", at = @At("HEAD"), cancellable = true, remap = false)
    private void modCompat$skipSubLevelSectionLayer(CallbackInfo ci) {
        if (SpatialGuiState.isActiveOrClosing()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderAfterSections", at = @At("HEAD"), cancellable = true, remap = false)
    private void modCompat$skipSingleBlockSubLevels(CallbackInfo ci) {
        if (SpatialGuiState.isActiveOrClosing()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderBlockEntities", at = @At("HEAD"), cancellable = true, remap = false)
    private void modCompat$skipSubLevelBlockEntities(CallbackInfo ci) {
        if (SpatialGuiState.isActiveOrClosing()) {
            ci.cancel();
        }
    }
}
