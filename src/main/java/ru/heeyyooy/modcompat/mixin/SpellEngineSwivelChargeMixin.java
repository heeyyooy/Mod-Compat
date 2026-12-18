package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/** Synchronizes the final Orbit Camera direction before Spell Engine releases a charged spell. */
@Pseudo
@Mixin(targets = "net.spell_engine.client.casting.ClientCastController", remap = false)
public abstract class SpellEngineSwivelChargeMixin {
    @Inject(method = "releaseCharge", at = @At("HEAD"), remap = false, require = 0)
    private void modcompat$alignBeforeChargedSpellRelease(CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            SwivelAimBridge.alignPlayerToOrbitAim(player);
        }
    }
}
