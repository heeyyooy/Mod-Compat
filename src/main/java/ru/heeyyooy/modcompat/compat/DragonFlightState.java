package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

/**
 * Detects when the local player is mounted on a FAUNA Engine base entity.
 * This intentionally covers both grounded riding and flight: riding is the state that conflicts
 * with Swivel's orbit-camera input routing, not FAUNA's current flight animation state.
 *
 * FAUNA remains an optional dependency. Detection compares class names in the vehicle's
 * superclass chain, so Mod Compat never links directly to FAUNA classes.
 */
public final class DragonFlightState {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final String FAUNA_BASE_CLASS =
            "net.magister.liberanimalium.chassis.FaunaBase";

    private static volatile Entity trackedVehicle;

    private DragonFlightState() {
    }

    /**
     * @return true while the local player is riding a FAUNA base entity, whether grounded or flying
     */
    public static boolean isRidingDragon() {
        ModList mods = ModList.get();
        if (!mods.isLoaded("bookofdragons") || !mods.isLoaded("faunaengine")) {
            updateTrackedVehicle(null);
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            updateTrackedVehicle(null);
            return false;
        }

        Entity vehicle = minecraft.player.getVehicle();
        if (!isFaunaBase(vehicle)) {
            updateTrackedVehicle(null);
            return false;
        }

        updateTrackedVehicle(vehicle);
        return true;
    }

    private static boolean isFaunaBase(Entity entity) {
        if (entity == null) {
            return false;
        }

        for (Class<?> type = entity.getClass(); type != null; type = type.getSuperclass()) {
            if (FAUNA_BASE_CLASS.equals(type.getName())) {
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
            LOGGER.info("[Mod Compat] FAUNA mount detected: {}. Swivel Orbit Camera and Spatial GUI player inventory 3D are suppressed until dismount.",
                    currentVehicle.getClass().getName());
        } else if (previousVehicle != null) {
            LOGGER.info("[Mod Compat] FAUNA mount dismounted. Normal Swivel and Spatial GUI behavior restored.");
        }
    }
}
