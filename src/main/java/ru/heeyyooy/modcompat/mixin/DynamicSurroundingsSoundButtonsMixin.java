package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevents Dynamic Surroundings 0.4.9 from adding its two custom sound screen buttons.
 * The mod places them inside a LinearLayout footer, not directly on the Screen.
 */
@Mixin(LinearLayout.class)
public abstract class DynamicSurroundingsSoundButtonsMixin {

    @Inject(
            method = "addChild(Lnet/minecraft/client/gui/layouts/LayoutElement;)Lnet/minecraft/client/gui/layouts/LayoutElement;",
            at = @At("HEAD"),
            cancellable = true
    )
    private <T extends LayoutElement> void modcompat$hideSoundSettingsButtons(
            T child, CallbackInfoReturnable<T> cir) {
        if (!ModList.get().isLoaded("dsurround") || !(child instanceof Button button)) {
            return;
        }

        if (button.getMessage().getContents() instanceof TranslatableContents contents) {
            String key = contents.getKey();
            if ("dsurround.text.config.soundconfiguration".equals(key)
                    || "dsurround.text.config.credits".equals(key)) {
                // Preserve the generic return contract but do not add the button to the layout.
                cir.setReturnValue(child);
            }
        }
    }
}
