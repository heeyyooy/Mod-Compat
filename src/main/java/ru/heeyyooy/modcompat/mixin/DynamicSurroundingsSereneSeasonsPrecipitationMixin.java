package ru.heeyyooy.modcompat.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Dynamic Surroundings 0.4.9 calls an API method that is absent from the
 * Serene Seasons bridge bundled with the Ecliptic Seasons setup.
 *
 * Use Minecraft's biome precipitation calculation as a safe fallback so the
 * weather-fog handler keeps working instead of throwing NoSuchMethodError
 * every client tick.
 */
@Pseudo
@Mixin(targets = "org.orecruncher.dsurround.lib.seasons.compat.SereneSeasons", remap = false)
public abstract class DynamicSurroundingsSereneSeasonsPrecipitationMixin {

    @Redirect(
            method = "getPrecipitationAt",
            at = @At(
                    value = "INVOKE",
                    target = "Lsereneseasons/season/SeasonHooks;getPrecipitationAtSeasonal(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/Holder;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;",
                    remap = false
            )
    )
    private Biome.Precipitation modcompat$useVanillaBiomePrecipitation(
            Level level, Holder<Biome> biome, BlockPos pos) {
        return biome.value().getPrecipitationAt(pos);
    }
}
