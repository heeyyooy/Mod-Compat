package ru.heeyyooy.modcompat.mixin;

import java.util.function.Function;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.heeyyooy.modcompat.compat.emf.PlayerExtensionFaunaPoseBridge;

/**
 * Removes only FAUNA Engine's rider-pose pause predicate for the local player on
 * a Book of Dragons dragon. All other EMF pause predicates still execute normally.
 */
@Pseudo
@Mixin(
        targets = "traben.entity_model_features.utils.EMFAnimationPauseHandler",
        remap = false
)
public abstract class EMFFaunaPlayerPauseConditionMixin {

    @Redirect(
            method = "shouldAnimationsPause(Ltraben/entity_model_features/models/animation/state/EMFEntityRenderState;)Z",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/function/Function;apply(Ljava/lang/Object;)Ljava/lang/Object;",
                    remap = false
            ),
            remap = false,
            require = 1
    )
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Object modcompat$ignoreOnlyFaunaRiderPause(
            Function pauseCondition,
            Object emfEntity
    ) {
        if (PlayerExtensionFaunaPoseBridge.shouldIgnoreFaunaPauseCondition(
                pauseCondition,
                emfEntity
        )) {
            return Boolean.FALSE;
        }

        return pauseCondition.apply(emfEntity);
    }
}
