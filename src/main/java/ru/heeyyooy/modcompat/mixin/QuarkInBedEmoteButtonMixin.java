package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.InBedChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents Quark from adding its emote toggle and emote grid to the in-bed chat screen.
 * The normal chat screen and all Quark emote functionality remain unchanged.
 */
@Pseudo
@Mixin(targets = "org.violetmoon.quark.content.tweaks.module.EmotesModule$Client", remap = false)
public abstract class QuarkInBedEmoteButtonMixin {
    @Inject(
            method = "initGui(Lorg/violetmoon/zeta/client/event/play/ZScreen$Init$Post;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void modcompat$hideEmoteControlsWhileLyingInBed(CallbackInfo ci) {
        if (Minecraft.getInstance().screen instanceof InBedChatScreen) {
            ci.cancel();
        }
    }
}
