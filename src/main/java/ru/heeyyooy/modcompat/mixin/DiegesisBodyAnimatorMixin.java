package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.DiegesisEmfAnimationCompat;

/**
 * Synchronizes EMF's player CEM animation with Diegesis' active player-body animations.
 * The hook is optional because Diegesis is an optional dependency of Mod Compat.
 */
@Pseudo
@Mixin(targets = "com.pockyl.diegesis.impl.client.body.BodyAnimator", remap = false)
public abstract class DiegesisBodyAnimatorMixin {

    @Inject(method = "frame()V", at = @At("TAIL"), remap = false)
    private void modCompat$syncEmfPlayerAnimation(CallbackInfo ci) {
        DiegesisEmfAnimationCompat.syncBodyAnimations(this);
    }

    @Inject(method = "clear()V", at = @At("TAIL"), remap = false, require = 0)
    private void modCompat$releaseEmfPlayerAnimation(CallbackInfo ci) {
        DiegesisEmfAnimationCompat.resumeAll();
    }
}
