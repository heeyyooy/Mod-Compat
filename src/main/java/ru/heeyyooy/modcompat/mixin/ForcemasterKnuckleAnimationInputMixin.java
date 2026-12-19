package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.model.geom.ModelPart;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forcemaster's one- and two-handed Knuckle clips animate the arm POSITION.y
 * channel. PlayerAnimator's PlayerModel reset restores arm X/Z but leaves Y
 * untouched. AnimationApplier uses the current ModelPart position as the
 * fallback value for missing translation frames, so a previous frame's arm Y
 * can feed back into the next frame and corrupt the return-to-pose interpolation.
 *
 * Reset the arm's vanilla baseline immediately before PlayerAnimator evaluates
 * the transform. Explicit animation keyframes still override this baseline.
 */
@Pseudo
@Mixin(targets = "dev.kosmx.playerAnim.impl.animation.AnimationApplier", remap = false)
public abstract class ForcemasterKnuckleAnimationInputMixin {
    @Inject(
            method = "updatePart(Ljava/lang/String;Lnet/minecraft/client/model/geom/ModelPart;)V",
            at = @At("HEAD"),
            remap = false,
            require = 0
    )
    private void modcompat$resetKnuckleArmYBeforeTransform(
            String partName,
            ModelPart part,
            CallbackInfo ci
    ) {
        if (!ModList.get().isLoaded("forcemaster_rpg")) {
            return;
        }

        if ("rightArm".equals(partName) || "leftArm".equals(partName)) {
            part.y = 2.0F;
        }
    }
}
