package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;

/**
 * Bridges successful Interactic pickups to Punchy's normal item-use animation
 * without a compile-time dependency on Punchy.
 */
public final class PunchyPickupBridge {
    private static volatile boolean lookupComplete;
    private static Method useMethod;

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

        Method use = resolveUseMethod();
        if (use == null) {
            return;
        }

        try {
            // Interactic's custom pickup packet does not produce a normal use-key
            // input. Tell Punchy that the main-hand use key was pressed so it
            // plays the same interaction animation as a right-click on a button.
            use.invoke(null, true);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            // Both mods are optional; never let a compatibility hook break packet handling.
        }
    }

    private static Method resolveUseMethod() {
        if (lookupComplete) {
            return useMethod;
        }

        synchronized (PunchyPickupBridge.class) {
            if (lookupComplete) {
                return useMethod;
            }

            try {
                Class<?> api = Class.forName(
                        "punchy.api.PunchyApi",
                        false,
                        PunchyPickupBridge.class.getClassLoader());
                useMethod = api.getMethod("use", boolean.class);
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Older Punchy builds may not expose the v3 input API.
            } finally {
                lookupComplete = true;
            }
        }

        return useMethod;
    }
}
