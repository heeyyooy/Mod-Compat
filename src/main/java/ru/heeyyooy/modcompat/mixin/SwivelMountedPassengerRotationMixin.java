package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * AbstractHorse.positionRider copies the horse's bodyYaw to every LivingEntity passenger
 * after placing them. During an aimed action, restore the rider's independent body/head yaw
 * immediately after that copy. The rider's position and the horse's own rotation are untouched.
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
        if (passenger != Minecraft.getInstance().player
                || !(passenger instanceof LivingEntity living)
                || passenger.getVehicle() != (Entity) (Object) this
                || !SwivelAimBridge.isMountedCombatActive(passenger)) {
            return;
        }

        float riderYaw = passenger.getYRot();
        living.setYBodyRot(riderYaw);
        living.setYHeadRot(riderYaw);
    }
}
