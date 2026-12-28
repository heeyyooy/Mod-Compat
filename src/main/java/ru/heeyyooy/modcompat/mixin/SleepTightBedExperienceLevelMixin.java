package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Sleep Tight replaces vanilla's experience bar with the bed-familiarity bar while resting.
 * It also draws the bed level in the vanilla experience-level position. Cold Sweat offsets
 * the normal experience-level text by +4 GUI pixels; apply the same vertical offset to all
 * five outlined text draws so the digit remains centered over Sleep Tight's bar.
 */
@Pseudo
@Mixin(targets = "net.mehvahdjukaar.sleep_tight.client.SleepGuiOverlay", remap = false)
public abstract class SleepTightBedExperienceLevelMixin {
    private static final String RENDER_BAR_METHOD =
            "renderBar(Lnet/minecraft/client/gui/GuiGraphics;"
                    + "Lnet/mehvahdjukaar/sleep_tight/core/BedData;"
                    + "Lnet/mehvahdjukaar/sleep_tight/core/PlayerSleepData;"
                    + "Lnet/minecraft/client/Minecraft;"
                    + "Lnet/minecraft/world/entity/player/Player;F)V";

    private static final String DRAW_STRING =
            "Lnet/minecraft/client/gui/GuiGraphics;drawString("
                    + "Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)I";

    @ModifyArg(method = RENDER_BAR_METHOD,
            at = @At(value = "INVOKE", target = DRAW_STRING, ordinal = 0),
            index = 3, remap = false)
    private static int modcompat$lowerBedLevelTextOutlineRight(int y) {
        return y + 4;
    }

    @ModifyArg(method = RENDER_BAR_METHOD,
            at = @At(value = "INVOKE", target = DRAW_STRING, ordinal = 1),
            index = 3, remap = false)
    private static int modcompat$lowerBedLevelTextOutlineLeft(int y) {
        return y + 4;
    }

    @ModifyArg(method = RENDER_BAR_METHOD,
            at = @At(value = "INVOKE", target = DRAW_STRING, ordinal = 2),
            index = 3, remap = false)
    private static int modcompat$lowerBedLevelTextOutlineBottom(int y) {
        return y + 4;
    }

    @ModifyArg(method = RENDER_BAR_METHOD,
            at = @At(value = "INVOKE", target = DRAW_STRING, ordinal = 3),
            index = 3, remap = false)
    private static int modcompat$lowerBedLevelTextOutlineTop(int y) {
        return y + 4;
    }

    @ModifyArg(method = RENDER_BAR_METHOD,
            at = @At(value = "INVOKE", target = DRAW_STRING, ordinal = 4),
            index = 3, remap = false)
    private static int modcompat$lowerBedLevelText(int y) {
        return y + 4;
    }
}
