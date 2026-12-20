package ru.heeyyooy.modcompat.mixin;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla normally copies the horse's orientation to its passenger after positioning them.
 * Keep a player passenger's independently changed aim instead. The override is only active while
 * yaw/pitch differ from the horse; once the rider returns to the horse's orientation, vanilla
 * passenger rotation resumes automatically.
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
    private void modcompat$keepIndependentPlayerAim(Entity passenger, CallbackInfo ci) {
        Entity vehicle = (Entity) (Object) this;
        if (!(vehicle instanceof AbstractHorse) || !(passenger instanceof Player)) {
            return;
        }

        float yawDifference = Math.abs(Mth.wrapDegrees(passenger.getYRot() - vehicle.getYRot()));
        float pitchDifference = Math.abs(passenger.getXRot() - vehicle.getXRot());
        if (yawDifference > MODCOMPAT$INDEPENDENT_ANGLE_EPSILON
                || pitchDifference > MODCOMPAT$INDEPENDENT_ANGLE_EPSILON) {
            ci.cancel();
        }
    }
}
