package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Records the actual HitResult Minecraft consumes when the mounted player clicks to attack.
 * This distinguishes an Orbit crosshair visual from the target selected by vanilla picking.
 */
@Mixin(Minecraft.class)
public abstract class SwivelOrbitAttackDiagnosticsMixin {
    @Inject(method = "startAttack()Z", at = @At("HEAD"), require = 0)
    private void modcompat$logAttackInput(CallbackInfoReturnable<Boolean> cir) {
        Minecraft minecraft = (Minecraft) (Object) this;
        SwivelAimBridge.logAttackInput(
                "START_ATTACK_HEAD",
                minecraft.hitResult,
                minecraft.crosshairPickEntity
        );
    }

    @Inject(method = "startAttack()Z", at = @At("RETURN"), require = 0)
    private void modcompat$logAttackInputResult(CallbackInfoReturnable<Boolean> cir) {
        SwivelAimBridge.restoreMountedSteeringAfterAttackInput();
        SwivelAimBridge.logAttackInputResult(cir.getReturnValue());
    }
}
