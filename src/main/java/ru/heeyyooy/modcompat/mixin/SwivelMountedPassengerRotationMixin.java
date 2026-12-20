package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Vanilla applies the vehicle's yaw back to its passenger after positioning them.
 * Cancel that one orientation sync only while the local rider is performing an aimed action.
 * Positioning and all normal passenger behavior remain vanilla.
 */
@Mixin(value = Entity.class, priority = 2000)
public abstract class SwivelMountedPassengerRotationMixin {
    @Inject(
            method = "onPassengerTurned(Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private void modcompat$keepCombatAimIndependent(Entity passenger, CallbackInfo ci) {
        Entity vehicle = (Entity) (Object) this;
        if (vehicle instanceof AbstractHorse
                && passenger == Minecraft.getInstance().player
                && passenger.getVehicle() == vehicle
                && SwivelAimBridge.isMountedCombatActive(passenger)) {
            ci.cancel();
        }
    }
}
