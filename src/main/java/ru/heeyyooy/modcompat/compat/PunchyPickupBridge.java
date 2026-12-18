package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;

/**
 * Bridges successful Interactic pickups to Punchy's public API without a
 * compile-time dependency on Punchy.
 */
public final class PunchyPickupBridge {
    private static volatile boolean lookupComplete;
    private static Method attackMethod;

    private PunchyPickupBridge() {
    }

    public static void onServerConfirmedPickup(int collectorEntityId) {
        if (!ModList.get().isLoaded("interactic") || !ModList.get().isLoaded("punchy")) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.player.getId() != collectorEntityId) {
            return;
        }

        Method attack = resolveAttackMethod();
        if (attack == null) {
            return;
        }

        try {
            // Punchy treats this as the same main-hand attack input it normally
            // receives from the attack key; Interactic's custom pickup packet
            // does not generate that input itself.
            attack.invoke(null, true, false);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            // Both mods are optional; never let a compatibility hook break packet handling.
        }
    }

    private static Method resolveAttackMethod() {
        if (lookupComplete) {
            return attackMethod;
        }

        synchronized (PunchyPickupBridge.class) {
            if (lookupComplete) {
                return attackMethod;
            }

            try {
                Class<?> api = Class.forName(
                        "punchy.api.PunchyApi",
                        false,
                        PunchyPickupBridge.class.getClassLoader());
                attackMethod = api.getMethod("attack", boolean.class, boolean.class);
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Older Punchy builds may not expose the v3 input API.
            } finally {
                lookupComplete = true;
            }
        }

        return attackMethod;
    }
}
