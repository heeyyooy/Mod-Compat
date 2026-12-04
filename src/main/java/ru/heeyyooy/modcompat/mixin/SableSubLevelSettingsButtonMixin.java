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
 * Prevents Sable 2.0.6 from adding its Sub-Level Settings button to the Options screen.
 * Sable identifies this button with the translation key "options.sable_menu".
 */
@Mixin(LinearLayout.class)
public abstract class SableSubLevelSettingsButtonMixin {

    @Inject(
            method = "addChild(Lnet/minecraft/client/gui/layouts/LayoutElement;)Lnet/minecraft/client/gui/layouts/LayoutElement;",
            at = @At("HEAD"),
            cancellable = true
    )
    private <T extends LayoutElement> void modcompat$hideSableSubLevelSettingsButton(
            T child, CallbackInfoReturnable<T> cir) {
        if (!ModList.get().isLoaded("sable") || !(child instanceof Button button)) {
            return;
        }

        if (button.getMessage().getContents() instanceof TranslatableContents contents
                && "options.sable_menu".equals(contents.getKey())) {
            // Return the button to the caller without registering it in the layout.
            cir.setReturnValue(child);
        }
    }
}
