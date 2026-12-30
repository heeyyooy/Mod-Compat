package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.Locale;

/**
 * Integrated API 1.9.1 accepts map-icon identifiers such as "BANNER_YELLOW"
 * from its trade data, but passes them directly to ResourceLocation.tryParse.
 * Normalize legacy enum-like values before registry lookup.
 */
@Pseudo
@Mixin(targets = "com.craisinlord.integrated_api.misc.maptrades.StructureMapTradesEvents", remap = false)
public abstract class IntegratedApiMapIconNormalizationMixin {

    @ModifyArg(
            method = "addVillagerTrades",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/resources/ResourceLocation;tryParse(Ljava/lang/String;)Lnet/minecraft/resources/ResourceLocation;",
                    remap = true
            ),
            index = 0,
            remap = false,
            require = 1
    )
    private static String modcompat$normalizeVillagerMapIcon(String mapIcon) {
        return modcompat$normalizeMapIcon(mapIcon);
    }

    @ModifyArg(
            method = "addWanderingTrades",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/resources/ResourceLocation;tryParse(Ljava/lang/String;)Lnet/minecraft/resources/ResourceLocation;",
                    remap = true
            ),
            index = 0,
            remap = false,
            require = 1
    )
    private static String modcompat$normalizeWanderingTraderMapIcon(String mapIcon) {
        return modcompat$normalizeMapIcon(mapIcon);
    }

    private static String modcompat$normalizeMapIcon(String mapIcon) {
        return mapIcon == null ? null : mapIcon.toLowerCase(Locale.ROOT);
    }
}
