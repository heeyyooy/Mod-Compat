package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Spell Engine adds melee forward momentum with Entity.push(x, y, z), using the player's body
 * yaw. Replace only the horizontal components during its melee activation callback.
 */
@Mixin(Entity.class)
public abstract class SpellEngineSwivelMeleeMomentumMixin {
    @ModifyVariable(
            method = "push(DDD)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            require = 0
    )
    private double modcompat$useOrbitAimForMeleeMomentumX(double original) {
        return SwivelAimBridge.spellEngineMeleeMomentumX(
                (Entity) (Object) this, original);
    }

    @ModifyVariable(
            method = "push(DDD)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 2,
            require = 0
    )
    private double modcompat$useOrbitAimForMeleeMomentumZ(double original) {
        return SwivelAimBridge.spellEngineMeleeMomentumZ(
                (Entity) (Object) this, original);
    }
}
