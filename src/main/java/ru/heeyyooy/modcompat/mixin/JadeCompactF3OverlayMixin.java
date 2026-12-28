package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;

/** Hides Jade while CompactF3Plus has opened its replacement debug HUD through F3. */
@Pseudo
@Mixin(targets = "snownee.jade.overlay.OverlayRenderer", remap = false)
public abstract class JadeCompactF3OverlayMixin {
    @Unique
    private static volatile boolean modcompat$compactF3FieldsResolved;

    @Unique
    private static Field modcompat$compactHudEnabled;

    @Unique
    private static Field modcompat$compactHudOpenedViaF3;

    @Inject(
            method = "renderOverlay478757(Lnet/minecraft/client/gui/GuiGraphics;F)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private static void modcompat$hideJadeDuringCompactF3(
            GuiGraphics graphics,
            float partialTick,
            CallbackInfo ci
    ) {
        if (modcompat$isCompactF3OpenedFromF3()) {
            modcompat$clearJadeOverlayState();
            ci.cancel();
        }
    }

    @Unique
    private static boolean modcompat$isCompactF3OpenedFromF3() {
        if (!modcompat$resolveCompactF3Fields()) {
            return false;
        }

        try {
            return modcompat$compactHudEnabled.getBoolean(null)
                    && modcompat$compactHudOpenedViaF3.getBoolean(null);
        } catch (IllegalAccessException | RuntimeException exception) {
            return false;
        }
    }

    @Unique
    private static synchronized boolean modcompat$resolveCompactF3Fields() {
        if (modcompat$compactF3FieldsResolved) {
            return modcompat$compactHudEnabled != null
                    && modcompat$compactHudOpenedViaF3 != null;
        }

        modcompat$compactF3FieldsResolved = true;
        try {
            ClassLoader loader = JadeCompactF3OverlayMixin.class.getClassLoader();
            Class<?> takeover = Class.forName(
                    "net.nikenmar.compactf3plus.F3Takeover", false, loader);

            modcompat$compactHudEnabled = takeover.getDeclaredField("compactHudEnabled");
            modcompat$compactHudOpenedViaF3 = takeover.getDeclaredField("compactHudOpenedViaF3");
            modcompat$compactHudEnabled.setAccessible(true);
            modcompat$compactHudOpenedViaF3.setAccessible(true);
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            modcompat$compactHudEnabled = null;
            modcompat$compactHudOpenedViaF3 = null;
            return false;
        }
    }

    /** Prevents a previously visible Jade tooltip from lingering after F3 is opened. */
    @Unique
    private static void modcompat$clearJadeOverlayState() {
        try {
            Class<?> overlay = Class.forName(
                    "snownee.jade.overlay.OverlayRenderer",
                    false,
                    JadeCompactF3OverlayMixin.class.getClassLoader()
            );
            setStaticField(overlay, "shown", false);
            setStaticField(overlay, "alpha", 0.0F);
            setStaticField(overlay, "lingerTooltip", null);
            setStaticField(overlay, "disappearTicks", 0.0F);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            // Jade may be unloaded while the optional integration is resolving.
        }
    }

    @Unique
    private static void setStaticField(Class<?> owner, String name, Object value)
            throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(null, value);
    }
}
