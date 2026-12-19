package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.playeranimator.PlayerAnimatorAnimationAccess;

/**
 * Restore the vanilla arm baseline on the first frame after a PlayerAnimator
 * clip ends. The active-frame baseline is normalized inside AnimationApplier,
 * immediately before Knuckle position transforms are evaluated.
 */
@Mixin(PlayerModel.class)
public abstract class ForcemasterKnuckleArmPivotMixin {
    @Inject(
            method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
            at = @At("TAIL"),
            require = 0
    )
    private void modcompat$restoreKnuckleArmYPivotsAfterAnimation(
            LivingEntity entity,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks,
            float netHeadYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        if (!ModList.get().isLoaded("forcemaster_rpg")
                || !(entity instanceof Player)
                || PlayerAnimatorAnimationAccess.isAnimationActive(entity)) {
            return;
        }

        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        model.rightArm.y = 2.0F;
        model.leftArm.y = 2.0F;
        model.rightSleeve.y = 2.0F;
        model.leftSleeve.y = 2.0F;
    }
}
