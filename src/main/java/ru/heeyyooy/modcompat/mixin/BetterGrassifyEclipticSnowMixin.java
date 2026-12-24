package ru.heeyyooy.modcompat.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.BetterGrassifyEclipticSnowCompat;

/**
 * Makes Ecliptic seasonal snow visible to BetterGrassify's neighbor lookup.
 */
@Pseudo
@Mixin(targets = "dev.ultimatchamp.bettergrass.util.BetterSnowUtils", remap = false)
public abstract class BetterGrassifyEclipticSnowMixin {
    @Inject(
            method = "getLayerNeighbour",
            at = @At("RETURN"),
            cancellable = true,
            remap = false,
            require = 1
    )
    private static void modcompat$mergeEclipticSeasonalSnow(
            BlockAndTintGetter world,
            BlockPos selfPos,
            CallbackInfoReturnable<BlockState> cir
    ) {
        if (world == null || selfPos == null) {
            return;
        }

        BlockState seasonalSnowLayer =
                BetterGrassifyEclipticSnowCompat.findCombinedSnowNeighbour(world, selfPos);
        if (seasonalSnowLayer != null) {
            cir.setReturnValue(seasonalSnowLayer);
        }
    }
}
