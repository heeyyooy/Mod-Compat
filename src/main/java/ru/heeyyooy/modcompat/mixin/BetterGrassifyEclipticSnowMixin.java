package ru.heeyyooy.modcompat.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.BetterGrassifyEclipticSnowCompat;

/**
 * Lets BetterGrassify treat Ecliptic Seasons' seasonal block overlays as
 * neighboring snow, even though those overlays do not create real snow blocks.
 */
@Pseudo
@Mixin(targets = "dev.ultimatchamp.bettergrass.util.BetterSnowUtils", remap = false)
public abstract class BetterGrassifyEclipticSnowMixin {
    @Inject(
            method = "getLayerNeighbour",
            at = @At("RETURN"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private static void modcompat$recognizeEclipticSeasonalSnow(
            BlockAndTintGetter world,
            BlockPos selfPos,
            CallbackInfoReturnable<BlockState> cir
    ) {
        if (world == null || selfPos == null || cir.getReturnValue() != null) {
            return;
        }

        String mode = BetterGrassifyEclipticSnowCompat.getBetterSnowMode();
        if ("OFF".equals(mode)) {
            return;
        }

        BlockPos northPos = selfPos.north();
        BlockPos southPos = selfPos.south();
        BlockPos eastPos = selfPos.east();
        BlockPos westPos = selfPos.west();

        boolean north = BetterGrassifyEclipticSnowCompat.isEclipticSeasonalSnow(world, northPos);
        boolean south = BetterGrassifyEclipticSnowCompat.isEclipticSeasonalSnow(world, southPos);

        if ("OPTIFINE".equals(mode)) {
            if (north || south
                    || BetterGrassifyEclipticSnowCompat.isEclipticSeasonalSnow(world, eastPos)
                    || BetterGrassifyEclipticSnowCompat.isEclipticSeasonalSnow(world, westPos)) {
                cir.setReturnValue(Blocks.SNOW.defaultBlockState());
            }
            return;
        }

        if (north && south) {
            cir.setReturnValue(Blocks.SNOW.defaultBlockState());
            return;
        }

        boolean east = BetterGrassifyEclipticSnowCompat.isEclipticSeasonalSnow(world, eastPos);
        boolean west = BetterGrassifyEclipticSnowCompat.isEclipticSeasonalSnow(world, westPos);

        if (((north || south) && (east || west)) || (east && west)) {
            cir.setReturnValue(Blocks.SNOW.defaultBlockState());
        }
    }
}
