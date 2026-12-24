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
 * Lets Ecliptic's seasonal snow participate in BetterGrassify's normal
 * neighbor pattern, even when BetterGrassify would otherwise choose another
 * configured ghost layer first.
 */
@Pseudo
@Mixin(targets = "dev.ultimatchamp.bettergrass.util.BetterSnowUtils", remap = false)
public abstract class BetterGrassifyEclipticSnowMixin {
    @Inject(
            method = "getLayerNeighbour",
            at = @At("HEAD"),
            cancellable = true,
            remap = false,
            require = 1
    )
    private static void modcompat$recognizeEclipticSeasonalSnow(
            BlockAndTintGetter world,
            BlockPos selfPos,
            CallbackInfoReturnable<BlockState> cir
    ) {
        if (world == null || selfPos == null) {
            return;
        }

        String mode = BetterGrassifyEclipticSnowCompat.getBetterSnowMode();
        if ("OFF".equals(mode)) {
            return;
        }

        boolean north = BetterGrassifyEclipticSnowCompat.isEclipticSeasonalSnow(world, selfPos.north());
        boolean south = BetterGrassifyEclipticSnowCompat.isEclipticSeasonalSnow(world, selfPos.south());

        if ("OPTIFINE".equals(mode)) {
            if (north || south
                    || BetterGrassifyEclipticSnowCompat.isEclipticSeasonalSnow(world, selfPos.east())
                    || BetterGrassifyEclipticSnowCompat.isEclipticSeasonalSnow(world, selfPos.west())) {
                cir.setReturnValue(Blocks.SNOW.defaultBlockState());
            }
            return;
        }

        boolean east = BetterGrassifyEclipticSnowCompat.isEclipticSeasonalSnow(world, selfPos.east());
        boolean west = BetterGrassifyEclipticSnowCompat.isEclipticSeasonalSnow(world, selfPos.west());

        boolean hasLambdaPattern =
                ((north || south) && (east || west))
                        || (north && south)
                        || (east && west);

        if (hasLambdaPattern) {
            cir.setReturnValue(Blocks.SNOW.defaultBlockState());
        }
    }
}
