package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;

/**
 * Detects when the local player is mounted on a FAUNA Engine entity and, separately,
 * when that mount is a Book of Dragons dragon.
 *
 * FAUNA remains an optional dependency. Detection compares class names in the vehicle's
 * superclass chain, so Mod Compat never links directly to FAUNA classes.
 */
public final class DragonFlightState {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final String FAUNA_BASE_CLASS =
            "net.magister.liberanimalium.chassis.FaunaBase";
    private static final String FAUNA_CREATURE_CLASS =
            "net.magister.liberanimalium.chassis.FaunaCreature";
    private static final String BOOK_OF_DRAGONS_DRAGON_PACKAGE =
            "net.magister.bookofdragons.entity.custom.dragon.";

    private static volatile Entity trackedVehicle;

    private DragonFlightState() {
    }

    /**
     * @return true while the local player is riding a FAUNA entity, whether grounded or flying
     */
    public static boolean isRidingDragon() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            updateTrackedVehicle(null);
            return false;
        }

        Entity vehicle = minecraft.player.getVehicle();
        if (!isFaunaEntity(vehicle)) {
            updateTrackedVehicle(null);
            return false;
        }

        updateTrackedVehicle(vehicle);
        return true;
    }

    /**
     * @return true while the local player is mounted on a Book of Dragons dragon, including
     *         while the dragon is grounded, walking, climbing, swimming, or flying
     */
    public static boolean isRidingBookOfDragonsDragon() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return false;
        }

        Entity vehicle = minecraft.player.getVehicle();
        return isFaunaEntity(vehicle) && isBookOfDragonsDragon(vehicle);
    }

    private static boolean isFaunaEntity(Entity entity) {
        if (entity == null) {
            return false;
        }

        for (Class<?> type = entity.getClass(); type != null; type = type.getSuperclass()) {
            String className = type.getName();
            if (FAUNA_BASE_CLASS.equals(className) || FAUNA_CREATURE_CLASS.equals(className)) {
                return true;
            }
        }

        return false;
    }

    private static boolean isBookOfDragonsDragon(Entity entity) {
        if (entity == null) {
            return false;
        }

        for (Class<?> type = entity.getClass(); type != null; type = type.getSuperclass()) {
            if (type.getName().startsWith(BOOK_OF_DRAGONS_DRAGON_PACKAGE)) {
                return true;
            }
        }

        return false;
    }

    private static void updateTrackedVehicle(Entity currentVehicle) {
        Entity previousVehicle = trackedVehicle;
        if (previousVehicle == currentVehicle) {
            return;
        }

        trackedVehicle = currentVehicle;
        if (currentVehicle != null) {
            LOGGER.info("[Mod Compat] FAUNA mount detected: {}. Swivel Orbit Camera and all Spatial GUI screen hooks are suppressed until dismount.",
                    currentVehicle.getClass().getName());
        } else if (previousVehicle != null) {
            LOGGER.info("[Mod Compat] FAUNA mount dismounted. Normal Swivel and Spatial GUI behavior restored.");
        }
    }
}
