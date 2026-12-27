package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Consumes local-player mouse turn input during Free Look's smooth return. This direct guard
 * also covers mounted camera paths where another vehicle/rider rotation update may run between
 * Swivel's turnCamera callback and the next camera tick.
 */
@Mixin(value = Entity.class, priority = 3000)
public abstract class SwivelFreeLookReturnEntityTurnMixin {
    @Inject(
            method = "turn(DD)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private void modcompat$blockBaseRotationDuringFreeLookReturn(
            double yaw,
            double pitch,
            CallbackInfo ci) {
        Entity entity = (Entity) (Object) this;
        if (entity == Minecraft.getInstance().player
                && SwivelAimBridge.isFirstPersonFreeLookReturning(entity)) {
            ci.cancel();
        }
    }
}
