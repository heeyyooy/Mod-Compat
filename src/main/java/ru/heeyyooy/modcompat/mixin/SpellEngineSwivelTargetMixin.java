package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Makes every Spell Engine target refresh use the Orbit Camera aim, not the player's
 * movement-driven body rotation. Spell Engine refreshes targets while casting and charging.
 */
@Pseudo
@Mixin(targets = "net.spell_engine.internals.target.SpellTarget", remap = false)
public abstract class SpellEngineSwivelTargetMixin {
    @Inject(method = "findTargets", at = @At("HEAD"), remap = false, require = 0)
    private static void modcompat$beginOrbitCameraTargeting(
            LivingEntity caster,
            CallbackInfoReturnable<?> cir) {
        SwivelAimBridge.beginSpellTargeting(caster);
    }

    @Inject(method = "findTargets", at = @At("RETURN"), remap = false, require = 0)
    private static void modcompat$finishOrbitCameraTargeting(
            LivingEntity caster,
            CallbackInfoReturnable<?> cir) {
        SwivelAimBridge.endSpellTargeting(caster);
    }
}
