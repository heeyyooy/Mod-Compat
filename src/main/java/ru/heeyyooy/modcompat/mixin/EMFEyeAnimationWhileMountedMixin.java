package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.heeyyooy.modcompat.compat.emf.PlayerExtensionEyeAnimationBridge;

/**
 * Prevents EMF pause hooks from suppressing only Player Extension X's eye-animation
 * groups while the local player rides a Book of Dragons dragon.
 */
@Pseudo
@Mixin(
        targets = "traben.entity_model_features.models.parts.EMFModelPartRoot",
        remap = false
)
public abstract class EMFEyeAnimationWhileMountedMixin {
    private static final String ANIMATION_RUNNER_METHOD =
            "lambda$receiveAnimationHandler$9("
                    + "Ltraben/entity_model_features/models/animation/EMFAnimationHandler;I)V";

    /**
     * Run only Player Extension X's face CEM tree without FAUNA's rider-pose pause.
     * animateNoPause still executes EMF's animation hooks; the existing redirect
     * below selectively lets the eye/pupil/blink groups continue.
     */
    @Inject(method = "animate()V", at = @At("HEAD"), cancellable = true, remap = false, require = 1)
    private void modcompat$animateMountedPlayerFace(CallbackInfo ci) {
        if (!PlayerExtensionEyeAnimationBridge.shouldAnimateMountedPlayerFace(this)) {
            return;
        }

        modcompat$animateNoPause();
        ci.cancel();
    }

    @Invoker(value = "animateNoPause", remap = false)
    protected abstract void modcompat$animateNoPause();

    @Redirect(
            method = ANIMATION_RUNNER_METHOD,
            at = @At(
                    value = "INVOKE",
                    target = "Ltraben/entity_model_features/EMFAnimationApi$EMFAnimationHook;"
                            + "onAnimationStart("
                            + "Ltraben/entity_model_features/EMFAnimationApi$EMFAnimationHook$AnimationContext;"
                            + "Z)Z",
                    remap = false
            ),
            remap = false,
            require = 1
    )
    private boolean modcompat$keepEyeAnimationActiveWhileMounted(
            @Coerce Object hook,
            @Coerce Object context,
            boolean alreadySkipped
    ) throws Throwable {
        return PlayerExtensionEyeAnimationBridge.onAnimationStart(
                hook,
                context,
                alreadySkipped
        );
    }
}
