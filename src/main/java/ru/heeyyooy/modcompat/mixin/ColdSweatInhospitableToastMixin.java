package ru.heeyyooy.modcompat.mixin;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.ColdSweatInhospitableAdvancementCompat;

/**
 * Hides only Cold Sweat's Inhospitable advancement toast.
 * The advancement itself remains completed and visible in the advancement screen.
 */
@Mixin(AdvancementToast.class)
public abstract class ColdSweatInhospitableToastMixin {
    @Shadow
    @Final
    private AdvancementHolder advancement;

    @Inject(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/components/toasts/ToastComponent;J)Lnet/minecraft/client/gui/components/toasts/Toast$Visibility;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void modcompat$hideInhospitableToast(
            GuiGraphics graphics,
            ToastComponent toastComponent,
            long timeSinceLastVisible,
            CallbackInfoReturnable<Toast.Visibility> cir
    ) {
        if (ColdSweatInhospitableAdvancementCompat.isInhospitable(this.advancement)) {
            cir.setReturnValue(Toast.Visibility.HIDE);
        }
    }
}
