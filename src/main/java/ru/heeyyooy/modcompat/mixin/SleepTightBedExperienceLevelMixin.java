package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Sleep Tight replaces vanilla's experience bar with the bed-familiarity bar while resting.
 * Moves only the level text and its outline; the blue progress bar remains unchanged.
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
    private static int modcompat$raiseBedLevelTextOutlineRight(int y) {
        return y + 4;
    }

    @ModifyArg(method = RENDER_BAR_METHOD,
            at = @At(value = "INVOKE", target = DRAW_STRING, ordinal = 1),
            index = 3, remap = false)
    private static int modcompat$raiseBedLevelTextOutlineLeft(int y) {
        return y + 4;
    }

    @ModifyArg(method = RENDER_BAR_METHOD,
            at = @At(value = "INVOKE", target = DRAW_STRING, ordinal = 2),
            index = 3, remap = false)
    private static int modcompat$raiseBedLevelTextOutlineBottom(int y) {
        return y + 4;
    }

    @ModifyArg(method = RENDER_BAR_METHOD,
            at = @At(value = "INVOKE", target = DRAW_STRING, ordinal = 3),
            index = 3, remap = false)
    private static int modcompat$raiseBedLevelTextOutlineTop(int y) {
        return y + 4;
    }

    @ModifyArg(method = RENDER_BAR_METHOD,
            at = @At(value = "INVOKE", target = DRAW_STRING, ordinal = 4),
            index = 3, remap = false)
    private static int modcompat$raiseBedLevelText(int y) {
        return y + 4;
    }
}
