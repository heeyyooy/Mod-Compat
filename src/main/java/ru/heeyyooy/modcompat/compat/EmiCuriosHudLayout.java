package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.Minecraft;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/** Shared reflective integration helpers for EMI and Curios, both optional client mods. */
public final class EmiCuriosHudLayout {
    private static final String CURIOS_SCREEN =
            "top.theillusivec4.curios.client.gui.CuriosScreen";
    private static final String EMI_BOUNDS =
            "dev.emi.emi.api.widget.Bounds";

    private EmiCuriosHudLayout() {
    }

    /** Whether EMI is configured to render compact status effects to the left of inventory screens. */
    public static boolean isLeftCompressedEffectsEnabled() {
        try {
            ClassLoader loader = EmiCuriosHudLayout.class.getClassLoader();
            Class<?> config = Class.forName("dev.emi.emi.config.EmiConfig", false, loader);
            Object location = config.getField("effectLocation").get(null);
            return location instanceof Enum<?> value
                    && "LEFT_COMPRESSED".equals(value.name());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            return false;
        }
    }

    public static boolean isCuriosScreen(Object screen) {
        return screen != null && CURIOS_SCREEN.equals(screen.getClass().getName());
    }

    /** Curios exposes the currently allocated slot-panel width on its screen. */
    public static int getCuriosPanelWidth(Object screen) {
        if (!isCuriosScreen(screen)) {
            return 0;
        }

        Object value = readField(screen, "panelWidth");
        return value instanceof Number number ? Math.max(0, number.intValue()) : 0;
    }

    public static int getScreenInt(Object screen, String fieldName) {
        Object value = readField(screen, fieldName);
        return value instanceof Number number ? number.intValue() : -1;
    }

    /** EMI passes an EmiScreenBase wrapper to its exclusion-area registry. */
    public static Object getScreenFromEmiBase(Object screenBase) {
        if (screenBase == null) {
            return null;
        }

        try {
            Method screenMethod = screenBase.getClass().getMethod("screen");
            return screenMethod.invoke(screenBase);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            return null;
        }
    }

    public static int getActiveEffectCount() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player == null ? 0 : minecraft.player.getActiveEffects().size();
    }

    /** Adds an EMI Bounds value without linking Mod Compat against EMI at compile time. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void addEmiBounds(List<?> bounds, int x, int y, int width, int height) {
        if (bounds == null || width <= 0 || height <= 0) {
            return;
        }

        try {
            ClassLoader loader = EmiCuriosHudLayout.class.getClassLoader();
            Class<?> boundsClass = Class.forName(EMI_BOUNDS, false, loader);
            Constructor<?> constructor = boundsClass.getConstructor(
                    int.class, int.class, int.class, int.class);
            Object rectangle = constructor.newInstance(x, y, width, height);
            ((List) bounds).add(rectangle);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            // EMI is optional; an unavailable API must not prevent the client from starting.
        }
    }

    private static Object readField(Object instance, String name) {
        if (instance == null) {
            return null;
        }

        for (Class<?> type = instance.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(instance);
            } catch (NoSuchFieldException ignored) {
                // Continue through the superclass hierarchy.
            } catch (ReflectiveOperationException | RuntimeException exception) {
                return null;
            }
        }
        return null;
    }
}
