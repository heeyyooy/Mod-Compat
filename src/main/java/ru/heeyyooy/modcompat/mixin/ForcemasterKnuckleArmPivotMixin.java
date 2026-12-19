package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forcemaster's one- and two-handed Knuckle PlayerAnimator clips animate the
 * absolute Y pivot of the player arms. PlayerAnimator's own PlayerModel reset
 * restores arm X/Z but omits arm Y, so the last animated Y value survives after
 * the clip ends and contaminates subsequent poses. Restore the vanilla arm
 * pivot before PlayerAnimator applies the current frame.
 */
@Mixin(PlayerModel.class)
public abstract class ForcemasterKnuckleArmPivotMixin {
    @Inject(
            method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
            at = @At("HEAD"),
            require = 0
    )
    private void modcompat$restoreKnuckleArmYPivots(
            LivingEntity entity,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks,
            float netHeadYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        if (!ModList.get().isLoaded("forcemaster_rpg")) {
            return;
        }

        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        model.rightArm.y = 2.0F;
        model.leftArm.y = 2.0F;
    }
}
