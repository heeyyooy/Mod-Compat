package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import ru.heeyyooy.modcompat.compat.MountedHorseCombatState;

/**
 * AbstractHorse.tickControlled applies the rider's yaw/pitch to the horse through
 * Entity.setRot. Replace those arguments on both logical sides while an aimed action
 * is active, so the server cannot rotate the authoritative horse toward the rider's aim.
 */
@Mixin(value = AbstractHorse.class, priority = 2000)
public abstract class SwivelMountedHorseTickControlledMixin {
    @ModifyArgs(
            method = "tickControlled(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/Vec3;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;setRot(FF)V"
            ),
            require = 1
    )
    private void modcompat$keepHorseHeadingDuringMountedCombat(Args args) {
        AbstractHorse horse = (AbstractHorse) (Object) this;
        if (!(horse.getControllingPassenger() instanceof Player rider)) {
            return;
        }

        Vec2 preserved = MountedHorseCombatState.controlledRotation(horse, rider);
        if (preserved == null) {
            return;
        }

        // Vanilla calls setRot(yaw, pitch); Vec2 stores (pitch, yaw).
        args.set(0, preserved.y);
        args.set(1, preserved.x);
    }
}
