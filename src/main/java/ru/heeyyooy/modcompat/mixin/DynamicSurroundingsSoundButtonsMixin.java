package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hides only Dynamic Surroundings' two extra buttons from the vanilla sound settings screen.
 * The vanilla Done button and all Dynamic Surroundings sound features remain unchanged.
 */
@Mixin(Screen.class)
public abstract class DynamicSurroundingsSoundButtonsMixin {

    @Inject(method = "addRenderableWidget", at = @At("HEAD"), cancellable = true)
    private <T extends GuiEventListener & Renderable & NarratableEntry> void modcompat$hideSoundSettingsButtons(
            T widget, CallbackInfoReturnable<T> cir) {
        if (!ModList.get().isLoaded("dsurround")
                || !((Object) this instanceof SoundOptionsScreen)
                || !(widget instanceof Button button)) {
            return;
        }

        if (button.getMessage().getContents() instanceof TranslatableContents contents) {
            String key = contents.getKey();
            if ("dsurround.text.config.soundconfiguration".equals(key)
                    || "dsurround.text.config.credits".equals(key)) {
                // Keep the widget as the method's return value, but do not register it on the screen.
                cir.setReturnValue(widget);
            }
        }
    }
}
