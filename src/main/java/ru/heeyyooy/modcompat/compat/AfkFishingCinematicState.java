package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Method;

/**
 * Queries Ji AFK Cinematic's public fishing-scene state without making it a hard dependency.
 *
 * The exact 1.21.1 API is CinematicManager.isFishingCinematic(). Reflection keeps Mod Compat
 * loadable when Ji AFK Cinematic is not installed.
 */
public final class AfkFishingCinematicState {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final String MOD_ID = "ji_afk_cinematic";
    private static final String CINEMATIC_MANAGER =
            "com.ji.afkcinematic.variants.v1_21_1.cinematic.CinematicManager";

    private static volatile boolean lookupComplete;
    private static Method isFishingCinematicMethod;

    private AfkFishingCinematicState() {
    }

    /**
     * @return true only while Ji AFK Cinematic is actively running its fishing cinematic
     */
    public static boolean isActive() {
        if (!ModList.get().isLoaded(MOD_ID)) {
            return false;
        }

        resolveApi();
        Method method = isFishingCinematicMethod;
        if (method == null) {
            return false;
        }

        try {
            return Boolean.TRUE.equals(method.invoke(null));
        } catch (ReflectiveOperationException | LinkageError exception) {
            isFishingCinematicMethod = null;
            LOGGER.warn("[Mod Compat] Could not query Ji AFK Cinematic's fishing-cinematic state; Swivel compatibility is disabled.", exception);
            return false;
        }
    }

    private static void resolveApi() {
        if (lookupComplete) {
            return;
        }

        synchronized (AfkFishingCinematicState.class) {
            if (lookupComplete) {
                return;
            }

            try {
                Class<?> manager = Class.forName(
                        CINEMATIC_MANAGER,
                        false,
                        AfkFishingCinematicState.class.getClassLoader());
                isFishingCinematicMethod = manager.getMethod("isFishingCinematic");
            } catch (ReflectiveOperationException | LinkageError exception) {
                LOGGER.warn("[Mod Compat] Ji AFK Cinematic is present, but its fishing-cinematic API could not be found; Swivel compatibility is disabled.", exception);
            } finally {
                lookupComplete = true;
            }
        }
    }
}
