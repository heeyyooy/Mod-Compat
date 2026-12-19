package ru.heeyyooy.modcompat.mixin;

import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.playeranimator.BurstcrackAnimationAccess;

/**
 * Normalize More RPG Library Burstcrack clips exactly when Spell Engine asks
 * PlayerAnimator's registry for them. This is independent of mod resource-pack
 * precedence and runs before Spell Engine derives the fade length from beginTick.
 */
@Pseudo
@Mixin(targets = "dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry", remap = false)
public abstract class BurstcrackAnimationRegistryMixin {
    @Inject(
            method = "getAnimation(Lnet/minecraft/resources/ResourceLocation;)Ldev/kosmx/playerAnim/api/IPlayable;",
            at = @At("RETURN"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private static void modcompat$normalizeBurstcrackAnimation(
            ResourceLocation identifier,
            CallbackInfoReturnable<Object> cir
    ) {
        if (identifier == null || !"mrpg_lib".equals(identifier.getNamespace())) {
            return;
        }

        String animationPath = identifier.getPath();
        if (!"burstcrack_cast".equals(animationPath)
                && !"burstcrack_release".equals(animationPath)) {
            return;
        }

        Object original = cir.getReturnValue();
        Object normalized = BurstcrackAnimationAccess.normalize(original);
        if (normalized != original) {
            cir.setReturnValue(normalized);
        }
    }
}
