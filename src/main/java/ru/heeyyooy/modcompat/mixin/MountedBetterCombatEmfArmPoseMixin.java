package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.MountedBetterCombatEmfPoseBridge;

/**
 * Runs after Player Animator (priority 2000) and EMF Compat: Better Combat (priority 2500).
 * It refreshes EMF Compat's arm snapshot with the already-applied Player Animator attack pose,
 * preventing the earlier vanilla horse-reins pose from being restored over the resource pack.
 */
@Mixin(value = PlayerModel.class, priority = 1000)
public abstract class MountedBetterCombatEmfArmPoseMixin {
    @Inject(
            method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
            at = @At("RETURN"),
            require = 1
    )
    private void modcompat$refreshMountedBetterCombatArmPose(
            LivingEntity entity,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks,
            float netHeadYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        MountedBetterCombatEmfPoseBridge.captureMountedAttackPose(
                entity,
                (PlayerModel<?>) (Object) this
        );
    }
}
