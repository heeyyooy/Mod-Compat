package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Method;

/**
 * Temporarily enables Interactic Renewed's autoPickup option while Ji AFK
 * Cinematic is playing its fishing cutscene. The user's original setting is
 * restored as soon as the cinematic ends.
 *
 * Reflection keeps Interactic Renewed optional.
 */
public final class InteracticAutoPickupSceneCompat {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String MOD_ID = "interactic";

    private static volatile boolean lookupAttempted;
    private static Method getConfigMethod;
    private static Method autoPickupGetter;
    private static Method autoPickupSetter;

    private static boolean overrideActive;
    private static boolean originalAutoPickup;

    private InteracticAutoPickupSceneCompat() {
    }

    /**
     * Call once per client tick with true only during the fishing cinematic.
     */
    public static void tick(boolean fishingCinematicActive) {
        if (!ModList.get().isLoaded(MOD_ID)) {
            return;
        }

        resolveApi();
        if (getConfigMethod == null || autoPickupGetter == null || autoPickupSetter == null) {
            return;
        }

        try {
            Object config = getConfigMethod.invoke(null);
            if (config == null) {
                return;
            }

            boolean currentValue = Boolean.TRUE.equals(autoPickupGetter.invoke(config));
            if (fishingCinematicActive) {
                if (!overrideActive) {
                    originalAutoPickup = currentValue;
                    overrideActive = true;
                }

                if (!currentValue) {
                    autoPickupSetter.invoke(config, true);
                    LOGGER.info("[Mod Compat] Temporarily enabled Interactic autoPickup during Ji AFK Cinematic fishing.");
                }
                return;
            }

            if (overrideActive) {
                if (currentValue != originalAutoPickup) {
                    autoPickupSetter.invoke(config, originalAutoPickup);
                }
                overrideActive = false;
                LOGGER.info("[Mod Compat] Restored Interactic autoPickup to its pre-fishing setting: {}.", originalAutoPickup);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            LOGGER.warn("[Mod Compat] Could not temporarily control Interactic autoPickup for the fishing cinematic.", exception);
        }
    }

    private static void resolveApi() {
        if (lookupAttempted) {
            return;
        }

        synchronized (InteracticAutoPickupSceneCompat.class) {
            if (lookupAttempted) {
                return;
            }

            try {
                ClassLoader loader = InteracticAutoPickupSceneCompat.class.getClassLoader();
                Class<?> initClass = Class.forName("interactic.InteracticInit", false, loader);
                getConfigMethod = initClass.getMethod("getConfig");

                Class<?> configClass = Class.forName("interactic.util.InteracticConfig", false, loader);
                autoPickupGetter = configClass.getMethod("autoPickup");
                autoPickupSetter = configClass.getMethod("autoPickup", boolean.class);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
                LOGGER.warn("[Mod Compat] Interactic Renewed is present, but its autoPickup API could not be resolved.", exception);
            } finally {
                lookupAttempted = true;
            }
        }
    }
}
