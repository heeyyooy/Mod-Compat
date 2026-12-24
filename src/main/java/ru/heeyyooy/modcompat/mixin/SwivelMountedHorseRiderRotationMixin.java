package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.MountedHorseCombatState;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * AbstractHorse.positionRider applies the mount's orientation to its passenger after placing it.
 * During independent Swivel aiming, preserve the local rider's camera-facing model pose instead.
 *
 * While first-person Free Look is returning, the player's base rotation stays on the horse
 * heading (so Swivel has a stable return target), while the head/body continue following the
 * interpolated camera direction until the transition finishes.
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
                || rider != Minecraft.getInstance().player
                || !MountedHorseCombatState.isActive(horse, rider)) {
            return;
        }

        Vec2 aim = MountedHorseCombatState.aimRotation(horse, rider);
        if (aim == null) {
            return;
        }

        if (SwivelAimBridge.isMountedFirstPersonFreeLookActive(rider)
                && !SwivelAimBridge.isMountedFirstPersonFreeLookLooking(rider)) {
            // Keep the actual entity yaw at the base horse direction during Free Look's
            // smooth return; only the visible head/body follow the interpolated camera.
            Vec2 base = MountedHorseCombatState.controlledRotation(horse, rider);
            if (base != null) {
                rider.setYRot(base.y);
                rider.setXRot(base.x);
                rider.yRotO = base.y;
                rider.xRotO = base.x;
            }
            rider.setYHeadRot(aim.y);
            rider.setYBodyRot(aim.y);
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
