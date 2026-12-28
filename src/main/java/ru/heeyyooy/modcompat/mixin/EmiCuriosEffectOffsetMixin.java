package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.EmiCuriosHudLayout;

/**
 * Moves EMI's left-compressed effect column outside Curios' slot panel while Curios is open.
 * leftPos is inherited from AbstractContainerScreen, so it is accessed through its accessor
 * mixin rather than shadowed on EffectRenderingInventoryScreen.
 */
@Pseudo
@Mixin(
        targets = "net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen",
        priority = 900
)
public abstract class EmiCuriosEffectOffsetMixin {
    @Unique
    private int modcompat$curiosEffectOffset;

    private static final String RENDER_EFFECTS_METHOD =
            "renderEffects(Lnet/minecraft/client/gui/GuiGraphics;II)V";

    @Inject(method = RENDER_EFFECTS_METHOD, at = @At("HEAD"), require = 1)
    private void modcompat$moveEffectsOutsideCuriosPanel(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            CallbackInfo ci
    ) {
        this.modcompat$curiosEffectOffset = 0;

        if (!EmiCuriosHudLayout.isLeftCompressedEffectsEnabled()) {
            return;
        }

        int panelWidth = EmiCuriosHudLayout.getCuriosPanelWidth(this);
        if (panelWidth > 0) {
            AbstractContainerScreenAccessor access =
                    (AbstractContainerScreenAccessor) (Object) this;
            access.modcompat$setLeftPos(access.modcompat$getLeftPos() - panelWidth);
            this.modcompat$curiosEffectOffset = panelWidth;
        }
    }

    @Inject(method = RENDER_EFFECTS_METHOD, at = @At("RETURN"), require = 1)
    private void modcompat$restoreEffectPosition(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            CallbackInfo ci
    ) {
        if (this.modcompat$curiosEffectOffset > 0) {
            AbstractContainerScreenAccessor access =
                    (AbstractContainerScreenAccessor) (Object) this;
            access.modcompat$setLeftPos(access.modcompat$getLeftPos() + this.modcompat$curiosEffectOffset);
            this.modcompat$curiosEffectOffset = 0;
        }
    }
}
