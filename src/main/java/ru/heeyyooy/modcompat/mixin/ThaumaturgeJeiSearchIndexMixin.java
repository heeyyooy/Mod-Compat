package ru.heeyyooy.modcompat.mixin;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Thaumaturge 1.2.1 directly references its own Mixin accessor from
 * JeiSearchIndex.filterOf. Mixin accessor classes cannot be loaded as regular
 * classes, so resolve the ingredient filter through a separate accessor merged
 * into JEI's IngredientFilterApi and bypass the invalid original method body.
 */
@Pseudo
@Mixin(
        targets = "com.leclowndu93150.thaumaturge.compat.jei.JeiSearchIndex",
        remap = false
)
public abstract class ThaumaturgeJeiSearchIndexMixin {
    @Unique
    private static final Logger modcompat$LOGGER = LogUtils.getLogger();

    @Unique
    private static boolean modcompat$reported;

    @Inject(
            method = "filterOf",
            at = @At("HEAD"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private static void modcompat$resolveIngredientFilter(
            @Coerce Object runtime,
            CallbackInfoReturnable<Object> cir
    ) {
        try {
            ClassLoader loader = runtime.getClass().getClassLoader();
            Class<?> runtimeApi = Class.forName(
                    "mezz.jei.api.runtime.IJeiRuntime",
                    false,
                    loader
            );
            Object ingredientFilterApi = runtimeApi
                    .getMethod("getIngredientFilter")
                    .invoke(runtime);

            if (ingredientFilterApi == null) {
                cir.setReturnValue(null);
                return;
            }

            Method accessor = ingredientFilterApi.getClass()
                    .getMethod("modCompat$getIngredientFilter");
            cir.setReturnValue(accessor.invoke(ingredientFilterApi));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            if (!modcompat$reported) {
                modcompat$reported = true;
                modcompat$LOGGER.warn(
                        "[Mod Compat] Could not resolve Thaumaturge's JEI ingredient filter; "
                                + "Thaumaturge aspect-search refresh is skipped for this session.",
                        exception
                );
            }
            cir.setReturnValue(null);
        }
    }
}
