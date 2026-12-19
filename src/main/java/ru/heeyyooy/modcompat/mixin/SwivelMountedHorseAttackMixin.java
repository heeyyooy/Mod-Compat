package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Prevents Swivel's temporary rider-facing used for a side attack from steering the horse.
 * Normal Orbit Camera steering resumes as soon as the mounted attack window expires.
 */
@Mixin(value = AbstractHorse.class, priority = 2000)
public abstract class SwivelMountedHorseAttackMixin {
    @Inject(method = "getRiddenRotation", at = @At("HEAD"), cancellable = true, require = 0)
    private void modcompat$keepHorseHeadingDuringMountedAttack(
            LivingEntity rider,
            CallbackInfoReturnable<Vec2> cir
    ) {
        float lockedYaw = SwivelAimBridge.mountedAttackVehicleYaw(
                (Entity) (Object) this,
                rider
        );
        if (!Float.isFinite(lockedYaw)) {
            return;
        }

        // Match vanilla/Horseman's ridden pitch while keeping only the horse yaw independent.
        cir.setReturnValue(new Vec2(rider.getXRot() * 0.5F, lockedYaw));
    }
}
