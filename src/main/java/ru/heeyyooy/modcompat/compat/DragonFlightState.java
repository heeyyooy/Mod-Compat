package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Method;

/**
 * Queries FAUNA Engine's flight state without linking Mod Compat to FAUNA classes.
 * The helper only activates when both Book of Dragons and FAUNA Engine are installed.
 */
public final class DragonFlightState {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final String FAUNA_BASE_CLASS =
            "net.magister.liberanimalium.chassis.FaunaBase";

    private static volatile boolean lookupComplete;
    private static Class<?> faunaBaseClass;
    private static Method isFlyingMethod;

    private DragonFlightState() {
    }

    /**
     * @return true only while the local player is riding a FAUNA base entity whose flight state is active
     */
    public static boolean isRidingFlyingDragon() {
        ModList mods = ModList.get();
        if (!mods.isLoaded("bookofdragons") || !mods.isLoaded("faunaengine")) {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return false;
        }

        Entity vehicle = minecraft.player.getVehicle();
        if (vehicle == null) {
            return false;
        }

        resolveApi();

        Class<?> baseClass = faunaBaseClass;
        Method flyingMethod = isFlyingMethod;
        if (baseClass == null || flyingMethod == null || !baseClass.isInstance(vehicle)) {
            return false;
        }

        try {
            return Boolean.TRUE.equals(flyingMethod.invoke(vehicle));
        } catch (ReflectiveOperationException | LinkageError exception) {
            isFlyingMethod = null;
            LOGGER.warn("[Mod Compat] Could not query FAUNA Engine's FaunaBase.isFlying() state; dragon-flight compatibility is disabled.", exception);
            return false;
        }
    }

    private static void resolveApi() {
        if (lookupComplete) {
            return;
        }

        synchronized (DragonFlightState.class) {
            if (lookupComplete) {
                return;
            }

            try {
                Class<?> baseClass = Class.forName(
                        FAUNA_BASE_CLASS,
                        false,
                        DragonFlightState.class.getClassLoader());
                Method flyingMethod = baseClass.getMethod("isFlying");

                faunaBaseClass = baseClass;
                isFlyingMethod = flyingMethod;
            } catch (ReflectiveOperationException | LinkageError exception) {
                LOGGER.warn("[Mod Compat] FAUNA Engine is present, but FaunaBase.isFlying() could not be resolved; dragon-flight compatibility is disabled.", exception);
            } finally {
                lookupComplete = true;
            }
        }
    }
}
