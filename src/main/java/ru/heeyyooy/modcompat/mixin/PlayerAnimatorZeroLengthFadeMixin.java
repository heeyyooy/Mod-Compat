package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Spell Engine uses PlayerAnimator fade-ins whose duration is the animation's beginTick.
 * Some skill animations (including Forcemaster Burstcrack) have beginTick == 0.
 * AbstractFadeModifier then evaluates (time + tickDelta) / length, which is 0 / 0
 * on the first frame and propagates NaN into player-model transforms consumed by EMF.
 *
 * A zero-length fade is already complete: return full progress and apply the animation
 * without blending. Positive-duration fades keep PlayerAnimator's original behavior.
 */
@Pseudo
@Mixin(targets = "dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier", remap = false)
public abstract class PlayerAnimatorZeroLengthFadeMixin {
    @Shadow
    protected int length;

    @Inject(
            method = "calculateProgress(F)F",
            at = @At("HEAD"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private void modcompat$avoidZeroLengthFadeNaN(float tickDelta, CallbackInfoReturnable<Float> cir) {
        if (this.length <= 0) {
            cir.setReturnValue(1.0F);
        }
    }
}
