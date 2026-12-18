package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Makes Spell Engine's active player-target refresh use the Orbit Camera aim, not the
 * movement-driven body rotation. The exact five-argument overload is the one used by
 * ClientCastController for active casts; targeting the descriptor avoids its four-argument
 * overload, which has a different callback signature.
 */
@Pseudo
@Mixin(targets = "net.spell_engine.internals.target.SpellTarget", remap = false)
public abstract class SpellEngineSwivelTargetMixin {
    private static final String MODCOMPAT$TARGET_METHOD =
            "findTargets(Lnet/minecraft/world/entity/LivingEntity;"
                    + "Lnet/minecraft/core/Holder;"
                    + "Lnet/spell_engine/internals/target/SpellTarget$SearchResult;"
                    + "ZF)Lnet/spell_engine/internals/target/SpellTarget$SearchResult;";

    @Inject(method = MODCOMPAT$TARGET_METHOD, at = @At("HEAD"), remap = false, require = 0)
    private static void modcompat$beginOrbitCameraTargeting(
            LivingEntity caster,
            @Coerce Object spellEntry,
            @Coerce Object previous,
            boolean filterInvalidTargets,
            float resolvedRange,
            CallbackInfoReturnable<?> cir) {
        SwivelAimBridge.beginSpellTargeting(caster);
    }

    @Inject(method = MODCOMPAT$TARGET_METHOD, at = @At("RETURN"), remap = false, require = 0)
    private static void modcompat$finishOrbitCameraTargeting(
            LivingEntity caster,
            @Coerce Object spellEntry,
            @Coerce Object previous,
            boolean filterInvalidTargets,
            float resolvedRange,
            CallbackInfoReturnable<?> cir) {
        SwivelAimBridge.endSpellTargeting(caster);
    }
}
