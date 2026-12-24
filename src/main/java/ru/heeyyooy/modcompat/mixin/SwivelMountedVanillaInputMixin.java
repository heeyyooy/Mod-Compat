package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Restores the player's live WASD direction for horse movement while RMB is held in Swivel.
 * AbstractHorse still applies its own vanilla movement factors to this unmodified key vector.
 */
@Mixin(AbstractHorse.class)
public abstract class SwivelMountedVanillaInputMixin {
    @ModifyVariable(
            method = "getRiddenInput(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            require = 1
    )
    private Vec3 modcompat$restoreVanillaMountedInput(Vec3 input) {
        return SwivelAimBridge.restoreVanillaMountedInput(
                (AbstractHorse) (Object) this,
                input
        );
    }
}
