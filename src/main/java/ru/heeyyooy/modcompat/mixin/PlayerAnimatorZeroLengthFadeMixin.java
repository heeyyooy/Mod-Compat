package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Spell Engine uses an animation's beginTick as the PlayerAnimator fade-in
 * duration. Both More RPG Library Burstcrack clips have beginTick == 0, so
 * Spell Engine creates an AbstractFadeModifier with length == 0. PlayerAnimator
 * then evaluates (time + tickDelta) / length, producing NaN at the start of
 * the cast/release animation and passing invalid transforms into EMF/CEM models.
 *
 * Give zero-length fades a one-tick duration at construction time. Keep the
 * calculateProgress guard as a defensive fallback for any modifier whose
 * length is changed after construction.
 */
@Pseudo
@Mixin(targets = "dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier", remap = false)
public abstract class PlayerAnimatorZeroLengthFadeMixin {
    @Shadow
    protected int length;

    @Inject(
            method = "<init>(I)V",
            at = @At("TAIL"),
            remap = false,
            require = 0
    )
    private void modcompat$normalizeZeroLengthFade(int length, CallbackInfo ci) {
        if (this.length <= 0) {
            this.length = 1;
        }
    }

    @Inject(
            method = "calculateProgress(F)F",
            at = @At("HEAD"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private void modcompat$avoidZeroLengthFadeNaN(float tickDelta, CallbackInfoReturnable<Float> cir) {
        if (this.length <= 0) {
            cir.setReturnValue(Float.POSITIVE_INFINITY);
        }
    }
}
