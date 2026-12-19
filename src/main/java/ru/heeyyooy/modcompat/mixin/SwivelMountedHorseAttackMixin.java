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
 * Keeps the horse on its captured pre-attack heading while allowing the mounted rider
 * to rotate independently toward an entity selected by the Orbit Camera crosshair.
 */
@Mixin(value = AbstractHorse.class, priority = 2000)
public abstract class SwivelMountedHorseAttackMixin {
    @Inject(method = "getRiddenRotation", at = @At("HEAD"), cancellable = true, require = 0)
    private void modcompat$keepHorseHeadingDuringMountedAttack(
            LivingEntity rider,
            CallbackInfoReturnable<Vec2> cir
    ) {
        Vec2 rotation = SwivelAimBridge.mountedHorseRiddenRotation(
                (Entity) (Object) this,
                rider
        );
        if (rotation != null) {
            cir.setReturnValue(rotation);
        }
    }
}
