package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Lets Better Combat build its mounted attack hitbox from Orbit Camera aim without
 * changing the real rider rotation that steers the horse.
 *
 * Better Combat is optional; @Pseudo keeps this mixin inert when it is not installed.
 */
@Pseudo
@Mixin(targets = "net.bettercombat.client.collision.TargetFinder", remap = false)
public abstract class BetterCombatMountedOrbitTargetMixin {
    @ModifyArg(
            method = "findAttackTargetResult",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/bettercombat/client/collision/OrientedBoundingBox;<init>(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;FF)V",
                    remap = false
            ),
            index = 2,
            remap = false,
            require = 0
    )
    private static float modcompat$useOrbitPitchForMountedHitbox(float originalPitch) {
        return SwivelAimBridge.mountedOrbitAttackPitch(originalPitch);
    }

    @ModifyArg(
            method = "findAttackTargetResult",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/bettercombat/client/collision/OrientedBoundingBox;<init>(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;FF)V",
                    remap = false
            ),
            index = 3,
            remap = false,
            require = 0
    )
    private static float modcompat$useOrbitYawForMountedHitbox(float originalYaw) {
        return SwivelAimBridge.mountedOrbitAttackYaw(originalYaw);
    }
}
