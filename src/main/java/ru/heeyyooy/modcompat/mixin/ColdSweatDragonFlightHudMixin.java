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

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.Supplier;

/** Applies the requested Cold Sweat HUD adjustments whenever mounted on a Book of Dragons dragon. */
@Pseudo
@Mixin(targets = "com.momosoftworks.coldsweat.client.gui.Overlays", remap = false)
public abstract class ColdSweatDragonFlightHudMixin {
    @Unique
    private static final String GUI_LAYER_METHOD =
            "(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V";

    @Unique
    private static volatile boolean modcompat$coldSweatPositionSettingsResolved;

    @Unique
    private static Field modcompat$advancedWorldTemperature;

    @Unique
    private static Object modcompat$worldGaugeEnabledHolder;

    @Unique
    private static Object modcompat$moveBodyIconHolder;

    @Unique
    private static Method modcompat$dynamicHolderGet;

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

    /** Moves the body-temperature icon only while Cold Sweat's advanced thermometer is enabled. */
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

    /**
     * With the advanced world gauge enabled, keep the requested four-pixel lift.
     * If its display is disabled, restore Cold Sweat's seven-pixel lower position used when
     * no thermometer is present. If advanced mode or its own positioning option is off,
     * Cold Sweat already supplies the lower position, so leave the Y coordinate untouched.
     */
    @Unique
    private static int modcompat$bodyIconVerticalAdjustment() {
        if (!DragonFlightState.isRidingBookOfDragonsDragon()
                || !modcompat$resolveColdSweatPositionSettings()) {
            return 0;
        }

        try {
            if (!modcompat$advancedWorldTemperature.getBoolean(null)
                    || !Boolean.TRUE.equals(modcompat$dynamicHolderGet.invoke(modcompat$moveBodyIconHolder))) {
                return 0;
            }

            boolean worldGaugeEnabled = Boolean.TRUE.equals(
                    modcompat$dynamicHolderGet.invoke(modcompat$worldGaugeEnabledHolder));
            return worldGaugeEnabled ? -4 : 7;
        } catch (ReflectiveOperationException | RuntimeException exception) {
            return 0;
        }
    }

    @Unique
    private static synchronized boolean modcompat$resolveColdSweatPositionSettings() {
        if (modcompat$coldSweatPositionSettingsResolved) {
            return modcompat$advancedWorldTemperature != null
                    && modcompat$worldGaugeEnabledHolder != null
                    && modcompat$moveBodyIconHolder != null
                    && modcompat$dynamicHolderGet != null;
        }

        modcompat$coldSweatPositionSettingsResolved = true;
        try {
            ClassLoader loader = ColdSweatDragonFlightHudMixin.class.getClassLoader();
            Class<?> overlays = Class.forName(
                    "com.momosoftworks.coldsweat.client.gui.Overlays", false, loader);
            Class<?> settings = Class.forName(
                    "com.momosoftworks.coldsweat.config.ConfigSettings", false, loader);

            modcompat$advancedWorldTemperature = overlays.getDeclaredField("ADVANCED_WORLD_TEMP");
            modcompat$advancedWorldTemperature.setAccessible(true);

            modcompat$worldGaugeEnabledHolder = settings.getField("WORLD_GAUGE_ENABLED").get(null);
            modcompat$moveBodyIconHolder = settings.getField("MOVE_BODY_ICON_WHEN_ADVANCED").get(null);
            modcompat$dynamicHolderGet = modcompat$worldGaugeEnabledHolder.getClass().getMethod("get");
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            modcompat$advancedWorldTemperature = null;
            modcompat$worldGaugeEnabledHolder = null;
            modcompat$moveBodyIconHolder = null;
            modcompat$dynamicHolderGet = null;
            return false;
        }
    }

    /** Suppresses Cold Sweat's numeric body-temperature readout without changing its config. */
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
}
