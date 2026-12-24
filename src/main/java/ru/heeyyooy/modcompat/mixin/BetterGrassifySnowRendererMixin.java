package ru.heeyyooy.modcompat.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.heeyyooy.modcompat.compat.BetterGrassifyEclipticSnowCompat;

/**
 * Applies the Ecliptic-aware surface eligibility fallback only in the actual
 * BetterGrassify chunk-geometry renderer, not in unrelated baked-model calls.
 */
@Pseudo
@Mixin(targets = "dev.ultimatchamp.bettergrass.client.BetterSnowRenderer", remap = false)
public abstract class BetterGrassifySnowRendererMixin {
    @Redirect(
            method = "render(Lnet/neoforged/neoforge/client/event/AddSectionGeometryEvent$SectionRenderingContext;Lnet/minecraft/core/BlockPos;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ultimatchamp/bettergrass/util/BetterSnowUtils;canHaveGhostLayer(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;)Z"
            ),
            remap = false,
            require = 1
    )
    private static boolean modcompat$allowSeasonalSnowSurface(
            BlockAndTintGetter level,
            BlockPos pos
    ) {
        return BetterGrassifyEclipticSnowCompat.allowRendererGhostLayer(level, pos);
    }
}
