package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.MountedHorseCombatState;

/**
 * AbstractHorse copies its body yaw to passengers after positioning them.
 * Keep the rider's independent body/head rotation while shared mounted combat is active.
 * This mixin is common-side so the server and client maintain the same passenger pose.
 */
@Mixin(value = AbstractHorse.class, priority = 2000)
public abstract class SwivelMountedPassengerRotationMixin {
    @Inject(
            method = "positionRider(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity$MoveFunction;)V",
            at = @At("TAIL"),
            require = 0
    )
    private void modcompat$preserveRiderFacingAfterHorsePositionsPassenger(
            Entity passenger,
            Entity.MoveFunction moveFunction,
            CallbackInfo ci
    ) {
        Entity horse = (Entity) (Object) this;
        if (!(passenger instanceof Player rider)
                || rider.getVehicle() != horse
                || !MountedHorseCombatState.isActive(horse, rider)) {
            return;
        }

        var aim = MountedHorseCombatState.aimRotation((AbstractHorse) horse, rider);
        if (aim == null) {
            return;
        }

        rider.setXRot(aim.x);
        rider.xRotO = aim.x;
        rider.setYBodyRot(aim.y);
        rider.setYHeadRot(aim.y);
    }
}
