package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.DragonFlightState;

import java.util.function.Supplier;

/** Applies the requested Cold Sweat HUD adjustments whenever mounted on a Book of Dragons dragon. */
@Pseudo
@Mixin(targets = "com.momosoftworks.coldsweat.client.gui.Overlays", remap = false)
public abstract class ColdSweatDragonFlightHudMixin {
    @Unique
    private static final String GUI_LAYER_METHOD =
            "(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V";

    /** Hides the simplified environmental thermometer. */
    @Inject(method = "lambda$static$5" + GUI_LAYER_METHOD,
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void modcompat$hideVagueWorldTemperature(
            GuiGraphics graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (DragonFlightState.isRidingBookOfDragonsDragon()) {
            ci.cancel();
        }
    }

    /** Hides the advanced environmental temperature gauge and its numeric value. */
    @Inject(method = "lambda$static$3" + GUI_LAYER_METHOD,
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void modcompat$hideAdvancedWorldTemperature(
            GuiGraphics graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (DragonFlightState.isRidingBookOfDragonsDragon()) {
            ci.cancel();
        }
    }

    /** Raises the body-temperature icon eleven pixels while mounted, independently of config. */
    @ModifyArg(
            method = "lambda$static$4" + GUI_LAYER_METHOD,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIFFIIII)V",
                    ordinal = 0
            ),
            index = 2,
            remap = false
    )
    private static int modcompat$adjustBodyTemperatureHeadIcon(int y) {
        return y + modcompat$bodyIconVerticalAdjustment();
    }

    /** Keeps the animated temperature overlay aligned with the body-temperature icon. */
    @ModifyArg(
            method = "lambda$static$4" + GUI_LAYER_METHOD,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIFFIIII)V",
                    ordinal = 1
            ),
            index = 2,
            remap = false
    )
    private static int modcompat$adjustBodyTemperatureOverlay(int y) {
        return y + modcompat$bodyIconVerticalAdjustment();
    }

    /** Keep the existing dragon-only numeric readout suppression. */
    @Redirect(
            method = "lambda$static$4" + GUI_LAYER_METHOD,
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/momosoftworks/coldsweat/util/serialization/DynamicHolder;get()Ljava/lang/Object;",
                    ordinal = 5
            ),
            remap = false
    )
    private static Object modcompat$hideBodyTemperatureNumbers(@Coerce Object holder) {
        if (DragonFlightState.isRidingBookOfDragonsDragon()) {
            return Boolean.FALSE;
        }
        return ((Supplier<?>) holder).get();
    }

    @Unique
    private static int modcompat$bodyIconVerticalAdjustment() {
        return DragonFlightState.isRidingBookOfDragonsDragon() ? -11 : 0;
    }
}
