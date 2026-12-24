package ru.heeyyooy.modcompat.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.BetterGrassifyEclipticSnowCompat;

/**
 * Skips Ecliptic's near-glowing-block visibility cutoff only while
 * BetterGrassify is querying whether a neighboring block has seasonal snow.
 */
@Pseudo
@Mixin(targets = "com.teamtea.eclipticseasons.client.core.ExtraModelManager", remap = false)
public abstract class EclipticSeasonsSnowBrightnessMixin {
    @Inject(
            method = "notTooBright",
            at = @At("HEAD"),
            cancellable = true,
            remap = false,
            require = 1
    )
    private static void modcompat$keepSeasonalSnowAvailableToBetterGrassify(
            BlockAndTintGetter blockAndTintGetter,
            @Coerce Object mapSlice,
            BlockPos checkPos,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (BetterGrassifyEclipticSnowCompat.shouldBypassEclipticLightCutoff()) {
            cir.setReturnValue(true);
        }
    }
}
