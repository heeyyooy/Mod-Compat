package ru.heeyyooy.modcompat.mixin;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Vanilla applies the vehicle's orientation back to its passenger after positioning them.
 * Allow a player passenger to keep an independently changed yaw/pitch while mounted combat aim
 * is active. The angle-difference fallback also preserves the server-side passenger rotation after
 * the client's aim packet arrives; once the rider returns to the horse's heading, vanilla resumes.
 */
@Mixin(value = Entity.class, priority = 2000)
public abstract class SwivelMountedPassengerRotationMixin {
    private static final float MODCOMPAT$INDEPENDENT_ANGLE_EPSILON = 0.5F;

    @Inject(
            method = "onPassengerTurned(Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private void modcompat$keepCombatAimIndependent(Entity passenger, CallbackInfo ci) {
        Entity vehicle = (Entity) (Object) this;
        if (!(vehicle instanceof AbstractHorse) || !(passenger instanceof Player)) {
            return;
        }

        boolean actionActive = passenger == net.minecraft.client.Minecraft.getInstance().player
                && passenger.getVehicle() == vehicle
                && SwivelAimBridge.isMountedCombatActive(passenger);
        float yawDifference = Math.abs(Mth.wrapDegrees(passenger.getYRot() - vehicle.getYRot()));
        float pitchDifference = Math.abs(passenger.getXRot() - vehicle.getXRot());

        if (actionActive
                || yawDifference > MODCOMPAT$INDEPENDENT_ANGLE_EPSILON
                || pitchDifference > MODCOMPAT$INDEPENDENT_ANGLE_EPSILON) {
            ci.cancel();
        }
    }
}
