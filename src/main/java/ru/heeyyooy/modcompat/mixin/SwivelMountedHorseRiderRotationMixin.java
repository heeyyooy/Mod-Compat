package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.MountedHorseCombatState;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Prevents the local rider's first-person hand rig from following a camera yaw that passes
 * behind the horse. The camera and mounted shot ray remain free to rotate independently;
 * the rider's local body stays aligned with the horse, avoiding vanilla passenger yaw clamps.
 */
@Pseudo
@Mixin(value = AbstractHorse.class, priority = 1200)
public abstract class SwivelMountedHorseRiderRotationMixin {
    @Inject(
            method = "positionRider(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity$MoveFunction;)V",
            at = @At("TAIL"),
            require = 0
    )
    private void modcompat$preserveIndependentRiderAim(
            Entity passenger,
            Entity.MoveFunction moveFunction,
            CallbackInfo ci) {
        AbstractHorse horse = (AbstractHorse) (Object) this;
        if (!(passenger instanceof Player rider)
                || !horse.level().isClientSide
                || rider != Minecraft.getInstance().player) {
            return;
        }

        // In first-person Free Look the camera/shot direction is independent from rider body
        // yaw. Do not rotate the passenger through the horse's rear-facing clamp: it causes
        // abrupt first-person arm/weapon rig changes near the side/rear boundary.
        if (SwivelAimBridge.isMountedFirstPersonFreeLookActive(rider)) {
            float baseYaw = horse.getYRot();
            float basePitch = horse.getXRot();
            rider.setYRot(baseYaw);
            rider.setXRot(basePitch);
            rider.yRotO = baseYaw;
            rider.xRotO = basePitch;
            rider.setYHeadRot(baseYaw);
            rider.setYBodyRot(baseYaw);
            return;
        }

        if (!MountedHorseCombatState.isActive(horse, rider)) {
            return;
        }

        var aim = MountedHorseCombatState.aimRotation(horse, rider);
        if (aim == null) {
            return;
        }

        rider.setYRot(aim.y);
        rider.setXRot(aim.x);
        rider.yRotO = aim.y;
        rider.xRotO = aim.x;
        rider.setYHeadRot(aim.y);
        rider.setYBodyRot(aim.y);
    }
}
