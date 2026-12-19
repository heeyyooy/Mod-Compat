package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.neoforged.fml.ModList;

/**
 * Starts Punchy's first-person interaction animation only for a local
 * Interactic right-click pickup attempt aimed at a dropped item.
 */
public final class PunchyPickupBridge {
    private PunchyPickupBridge() {
    }

    public static void register() {
        if (ModList.get().isLoaded("interactic") && ModList.get().isLoaded("punchy")) {
            PunchyApiPickupCompat.register();
        }
    }

    public static long onManualPickupAttempt(Minecraft minecraft) {
        if (!ModList.get().isLoaded("interactic") || !ModList.get().isLoaded("punchy")
                || minecraft == null || minecraft.player == null) {
            return 0L;
        }

        ItemStack mainHand = minecraft.player.getMainHandItem();
        UseAnim useAnimation = mainHand.getUseAnimation();
        boolean consumable = useAnimation == UseAnim.EAT || useAnimation == UseAnim.DRINK;

        // Called from the local targeted input, not from an automatic pickup packet.
        return PunchyApiPickupCompat.play(consumable);
    }

    public static void clearPendingFoodUseMoment() {
        if (ModList.get().isLoaded("punchy")) {
            PunchyApiPickupCompat.clearPendingFoodUseMoment();
        }
    }
}
