package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.heeyyooy.modcompat.compat.DynamicSurroundingsEclipticSeasonsAdapter;

/**
 * Installs the Ecliptic Seasons provider before Dynamic Surroundings stores
 * its selected seasonal-information implementation.
 *
 * Both redirect sites are present in SeasonManager's static initializer:
 * one for the Serene Seasons branch and one for the Vanilla fallback branch.
 */
@Pseudo
@Mixin(targets = "org.orecruncher.dsurround.lib.seasons.SeasonManager", remap = false)
public abstract class DynamicSurroundingsSeasonManagerMixin {

    @Redirect(
            method = "<clinit>",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/orecruncher/dsurround/lib/di/ContainerManager;resolve(Ljava/lang/Class;)Ljava/lang/Object;",
                    ordinal = 0,
                    remap = false
            ),
            remap = false
    )
    private static Object modcompat$useEclipticProviderInsteadOfSerene(Class<?> originalProviderType) {
        return DynamicSurroundingsEclipticSeasonsAdapter.resolveProvider(originalProviderType);
    }

    @Redirect(
            method = "<clinit>",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/orecruncher/dsurround/lib/di/ContainerManager;resolve(Ljava/lang/Class;)Ljava/lang/Object;",
                    ordinal = 1,
                    remap = false
            ),
            remap = false
    )
    private static Object modcompat$useEclipticProviderInsteadOfVanilla(Class<?> originalProviderType) {
        return DynamicSurroundingsEclipticSeasonsAdapter.resolveProvider(originalProviderType);
    }
}
