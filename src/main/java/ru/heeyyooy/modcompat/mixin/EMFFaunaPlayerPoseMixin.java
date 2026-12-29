package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.emf.PlayerExtensionFaunaPoseBridge;

/**
 * Synchronizes FAUNA's dragon rider pose with the player parts rendered by EMF.
 * EMFAnimationHook is an abstract class in EMF 3.3.17, so this uses direct
 * injections around the actual CEM animation pass instead of a Java Proxy.
 */
@Pseudo
@Mixin(
        targets = "traben.entity_model_features.models.parts.EMFModelPartRoot",
        remap = false
)
public abstract class EMFFaunaPlayerPoseMixin {

    @Inject(method = "animate()V", at = @At("HEAD"), remap = false, require = 0)
    private void modcompat$beginFaunaRiderPoseTransfer(CallbackInfo ci) {
        PlayerExtensionFaunaPoseBridge.beginAnimation(this);
    }

    @Inject(method = "animate()V", at = @At("RETURN"), remap = false, require = 0)
    private void modcompat$endFaunaRiderPoseTransfer(CallbackInfo ci) {
        PlayerExtensionFaunaPoseBridge.endAnimation(this);
    }
}
