package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.MountedHorseCombatState;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Supplies the saved horse rotation to vanilla on both logical sides.
 * AbstractHorse.tickControlled uses getRiddenRotation before applying the rotation to the mount.
 */
@Mixin(value = AbstractHorse.class, priority = 2000)
public abstract class SwivelMountedHorseAttackMixin {
    @Inject(
            method = "getRiddenRotation(Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/phys/Vec2;",
            at = @At("HEAD"),
            cancellable = true,
            require = 1
    )
    private void modcompat$keepHorseHeadingDuringMountedAttack(
            LivingEntity rider,
            CallbackInfoReturnable<Vec2> cir
    ) {
        if (!(rider instanceof Player player)
                || SwivelAimBridge.shouldUseVanillaMountedControls((AbstractHorse) (Object) this)) {
            return;
        }

        Vec2 rotation = MountedHorseCombatState.controlledRotation(
                (AbstractHorse) (Object) this,
                player
        );
        if (rotation != null) {
            cir.setReturnValue(rotation);
        }
    }
}
