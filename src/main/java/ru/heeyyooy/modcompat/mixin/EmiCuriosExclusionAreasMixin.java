package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.EmiCuriosHudLayout;

import java.util.List;

/**
 * Supplies EMI with the occupied Curios panel and effect-icon rectangles so its sidebars
 * (including Favorites) automatically find free space instead of overlapping them.
 */
@Pseudo
@Mixin(targets = "dev.emi.emi.registry.EmiExclusionAreas", remap = false)
public abstract class EmiCuriosExclusionAreasMixin {
    @Inject(
            method = "getExclusion(Ldev/emi/emi/screen/EmiScreenBase;)Ljava/util/List;",
            at = @At("RETURN"),
            remap = false,
            require = 1
    )
    private static void modcompat$addCuriosAndEffectExclusions(
            @Coerce Object screenBase,
            CallbackInfoReturnable<List> cir
    ) {
        List<?> exclusions = cir.getReturnValue();
        Object screen = EmiCuriosHudLayout.getScreenFromEmiBase(screenBase);
        if (exclusions == null || screen == null) {
            return;
        }

        int left = EmiCuriosHudLayout.getScreenInt(screen, "leftPos");
        int top = EmiCuriosHudLayout.getScreenInt(screen, "topPos");
        int imageHeight = EmiCuriosHudLayout.getScreenInt(screen, "imageHeight");
        int screenHeight = EmiCuriosHudLayout.getScreenInt(screen, "height");
        if (left < 0 || top < 0 || imageHeight <= 0 || screenHeight <= 0) {
            return;
        }

        int curiosWidth = EmiCuriosHudLayout.getCuriosPanelWidth(screen);
        if (curiosWidth > 0) {
            // Curios slots occupy a panel immediately to the left of the main inventory.
            EmiCuriosHudLayout.addEmiBounds(
                    exclusions,
                    left - curiosWidth - 2,
                    top - 1,
                    curiosWidth + 2,
                    imageHeight + 2
            );
        }

        if (!EmiCuriosHudLayout.isLeftCompressedEffectsEnabled()) {
            return;
        }

        if (EmiCuriosHudLayout.getActiveEffectCount() > 0) {
            /*
             * EMI only constrains a sidebar when the overlapping rectangle covers a
             * significant fraction of its height. A one-icon rectangle is too short and
             * gets ignored, while a full-height narrow strip makes the exclusion effective
             * as soon as the player has one effect.
             */
            int effectX = left - curiosWidth - 34;
            EmiCuriosHudLayout.addEmiBounds(
                    exclusions,
                    effectX,
                    0,
                    32,
                    screenHeight
            );
        }
    }
}
