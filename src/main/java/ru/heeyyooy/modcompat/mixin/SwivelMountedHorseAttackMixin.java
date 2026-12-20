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
 * Freezes the controlled horse rotation during a mounted Orbit Camera attack.
 * The rider can still turn toward the selected target independently.
 */
@Mixin(value = AbstractHorse.class, priority = 2000)
public abstract class SwivelMountedHorseAttackMixin {
    @Inject(
            method = "getRiddenRotation(Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/phys/Vec2;",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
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
