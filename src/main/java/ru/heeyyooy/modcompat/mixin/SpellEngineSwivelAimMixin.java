package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Makes Spell Engine capture spell targets from the Swivel Orbit Camera crosshair.
 * RPG Series content mods use Spell Engine, so one hook covers their active spells.
 */
@Pseudo
@Mixin(targets = "net.spell_engine.client.casting.ClientCastController", remap = false)
public abstract class SpellEngineSwivelAimMixin {
    @Inject(method = "startSpellCast", at = @At("HEAD"), remap = false, require = 0)
    private void modcompat$beginOrbitAimForSpell(CallbackInfoReturnable<?> cir) {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            SwivelAimBridge.beginSpellCast(player);
        }
    }

    @Inject(method = "startSpellCast", at = @At("RETURN"), remap = false, require = 0)
    private void modcompat$finishOrbitAimForSpell(CallbackInfoReturnable<?> cir) {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            SwivelAimBridge.endSpellCast(player);
        }
    }
}
