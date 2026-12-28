package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.IronsArtificeMountedEmfArmPoseBridge;

/**
 * Captures Iron's Artifice's final HumanoidModel.ArmPose transforms after PlayerModel.setupAnim.
 * EMF Compat restores this snapshot after Player Extension's CEM pass, so the gun arms follow
 * the mounted player's Swivel Orbit orientation instead of remaining in the reins pose.
 *
 * Priority 2500 matches EMF Compat's own gun-pose integrations, which capture after PlayerAnimator.
 */
@Mixin(value = PlayerModel.class, priority = 2500)
public abstract class IronsArtificeMountedEmfArmPoseMixin {
    @Inject(
            method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
            at = @At("RETURN"),
            require = 1
    )
    private void modcompat$captureMountedIronsArtificeGunPose(
            LivingEntity entity,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks,
            float netHeadYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        IronsArtificeMountedEmfArmPoseBridge.captureMountedGunPose(
                entity,
                (PlayerModel<?>) (Object) this,
                ageInTicks
        );
    }
}
