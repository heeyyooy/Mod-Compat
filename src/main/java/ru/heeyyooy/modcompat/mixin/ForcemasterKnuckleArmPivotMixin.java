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
 * Forcemaster's Knuckle animations write absolute Y pivots to both arms.
 * PlayerAnimator's own default-pivot reset does not restore arm Y. Clean up
 * the leftover value after PlayerModel has completed setupAnim, but only when
 * PlayerAnimator no longer owns an active animation. Preserve vanilla's
 * crouching arm height (5.2) instead of forcing the standing height (2.0).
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
        float vanillaArmY = model.crouching ? 5.2F : 2.0F;

        model.rightArm.y = vanillaArmY;
        model.leftArm.y = vanillaArmY;
        model.rightSleeve.y = vanillaArmY;
        model.leftSleeve.y = vanillaArmY;
    }
}
