package ru.heeyyooy.modcompat.compat;

import net.neoforged.fml.ModList;

/**
 * Connects confirmed manual Interactic pickup actions to Punchy's interaction
 * and use-input API without making Punchy a required dependency.
 */
public final class PunchyPickupBridge {
    private PunchyPickupBridge() {
    }

    public static void register() {
        if (ModList.get().isLoaded("interactic") && ModList.get().isLoaded("punchy")) {
            PunchyApiPickupCompat.register();
        }
    }

    public static long playManualPickupAnimation(int itemEntityId, long pressId) {
        if (!ModList.get().isLoaded("interactic") || !ModList.get().isLoaded("punchy")) {
            return 0L;
        }

        return PunchyApiPickupCompat.playPickupInteraction(itemEntityId, pressId);
    }

    public static void stopManualPickupAnimation(long ticket) {
        if (ModList.get().isLoaded("punchy")) {
            PunchyApiPickupCompat.stopPickupInteraction(ticket);
        }
    }

    public static void suppressPickupUseMoment() {
        if (ModList.get().isLoaded("punchy")) {
            PunchyApiPickupCompat.suppressPickupUseMoment();
        }
    }

    public static void clearPickupUseMomentSuppression() {
        if (ModList.get().isLoaded("punchy")) {
            PunchyApiPickupCompat.clearPickupUseMomentSuppression();
        }
    }

    public static void resetPickupState() {
        if (ModList.get().isLoaded("punchy")) {
            PunchyApiPickupCompat.resetPickupState();
        }
    }
}
