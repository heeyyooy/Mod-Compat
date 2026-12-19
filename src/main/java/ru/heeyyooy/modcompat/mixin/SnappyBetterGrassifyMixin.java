package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.level.BlockAndTintGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ru.heeyyooy.modcompat.compat.BetterGrassifySnappyAccess;

/**
 * Keeps BetterGrassify's grass-side texture calculation based on the real
 * neighbouring blocks while Snappy Blocks renders a moving copy of the block.
 * Snappy's own temporary view is still used for face exposure and culling.
 */
@Pseudo
@Mixin(targets = "dev.ultimatchamp.bettergrass.model.BetterGrassifyBlockStateModel", remap = false)
public abstract class SnappyBetterGrassifyMixin {
    @ModifyVariable(
            method = "betterGrassify",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            remap = false,
            require = 0
    )
    private BlockAndTintGetter modcompat$useRealNeighboursForGrassTexture(
            BlockAndTintGetter world
    ) {
        return BetterGrassifySnappyAccess.preserveRealNeighborStates(world);
    }
}
