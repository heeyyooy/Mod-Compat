package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Better Combat adds performAttack() to Minecraft and executes both target selection and
 * LocalPlayer.attack there. Expose Swivel's camera aim for that whole operation, then restore
 * the horse-facing rider rotation so normal mounted steering remains unchanged.
 */
@Pseudo
@Mixin(value = Minecraft.class, priority = 900)
public abstract class BetterCombatMountedAttackExecutionMixin {
    @Inject(
            method = "performAttack()V",
            at = @At("HEAD"),
            remap = false,
            require = 0
    )
    private void modcompat$beginMountedBetterCombatAttack(CallbackInfo ci) {
        Minecraft minecraft = (Minecraft) (Object) this;
        SwivelAimBridge.beginBetterCombatMountedAttack(minecraft.player);
    }

    @Inject(
            method = "performAttack()V",
            at = @At("RETURN"),
            remap = false,
            require = 0
    )
    private void modcompat$restoreMountedBetterCombatAttack(CallbackInfo ci) {
        Minecraft minecraft = (Minecraft) (Object) this;
        SwivelAimBridge.endBetterCombatMountedAttack(minecraft.player);
    }
}
