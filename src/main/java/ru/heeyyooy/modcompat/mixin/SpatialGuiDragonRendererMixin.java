package ru.heeyyooy.modcompat.mixin;

import net.neoforged.neoforge.client.event.ScreenEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.DragonFlightState;

/**
 * Covers a screen that Spatial GUI had already hooked before the player mounted.
 * Allow NeoForge to render it normally and suppress any remaining 3D close animation.
 */
@Pseudo
@Mixin(targets = "org.tastytrash.spatialGUI.render.SpatialGUIRenderer", remap = false)
public abstract class SpatialGuiDragonRendererMixin {
    @Inject(
            method = "onScreenRenderPre(Lnet/neoforged/neoforge/client/event/ScreenEvent$Render$Pre;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void modcompat$allowVanillaScreenRenderWhileMounted(
            ScreenEvent.Render.Pre event,
            CallbackInfo ci) {
        if (DragonFlightState.isRidingDragon()) {
            // Do not cancel ScreenEvent.Render.Pre; the normal 2D screen must render.
            ci.cancel();
        }
    }

    @Inject(method = "isClosing()Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void modcompat$stopSpatialGuiCloseAnimationWhileMounted(CallbackInfoReturnable<Boolean> cir) {
        if (DragonFlightState.isRidingDragon()) {
            cir.setReturnValue(false);
        }
    }
}
