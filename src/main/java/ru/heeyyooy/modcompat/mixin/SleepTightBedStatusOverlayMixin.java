package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SleepTightBedStatusOverlay;

/** Replaces Sleep Tight's bed icon and transfers its tooltip hitbox to the compact status panel. */
@Pseudo
@Mixin(targets = "net.mehvahdjukaar.sleep_tight.client.SleepGuiOverlay", remap = false)
public abstract class SleepTightBedStatusOverlayMixin {
    private static final String BED_SCREEN_OVERLAY_METHOD =
            "renderBedScreenOverlay(Lnet/minecraft/client/gui/screens/InBedChatScreen;Lnet/minecraft/client/gui/GuiGraphics;II)V";

    /** Captures the current pointer so the compact panel can brighten on hover. */
    @Inject(method = BED_SCREEN_OVERLAY_METHOD, at = @At("HEAD"), remap = false)
    private static void modcompat$updateBedProgressPointer(
            InBedChatScreen screen,
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            CallbackInfo ci) {
        SleepTightBedStatusOverlay.updateMousePosition(mouseX, mouseY);
    }

    /** The first blit in this method is the bed information icon; the second is Dreamer Essence. */
    @Redirect(
            method = BED_SCREEN_OVERLAY_METHOD,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIFFIIII)V",
                    ordinal = 0
            ),
            remap = false
    )
    private static void modcompat$replaceBedIconWithCompactStatus(
            GuiGraphics graphics,
            ResourceLocation texture,
            int x,
            int y,
            float u,
            float v,
            int width,
            int height,
            int textureWidth,
            int textureHeight) {
        if (!SleepTightBedStatusOverlay.renderReplacement(graphics)) {
            graphics.blit(texture, x, y, u, v, width, height, textureWidth, textureHeight);
        }
    }

    /** Sleep Tight's existing tooltip now opens when the replacement status panel is hovered. */
    @Redirect(
            method = BED_SCREEN_OVERLAY_METHOD,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/mehvahdjukaar/moonlight/api/util/math/MthUtils;isWithinRectangle(IIIIII)Z",
                    ordinal = 0
            ),
            remap = false
    )
    private static boolean modcompat$moveBedTooltipHitboxToStatusPanel(
            int x,
            int y,
            int width,
            int height,
            int mouseX,
            int mouseY) {
        if (SleepTightBedStatusOverlay.hasReplacementBounds()) {
            return SleepTightBedStatusOverlay.isMouseOverReplacement(mouseX, mouseY);
        }

        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}
