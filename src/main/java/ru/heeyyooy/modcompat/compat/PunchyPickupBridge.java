package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.neoforged.fml.ModList;

/**
 * Starts Punchy's first-person interaction animation after Interactic confirms
 * that the local player picked up a dropped item.
 */
public final class PunchyPickupBridge {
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

        ItemStack mainHand = minecraft.player.getMainHandItem();
        UseAnim useAnimation = mainHand.getUseAnimation();
        boolean consumable = useAnimation == UseAnim.EAT || useAnimation == UseAnim.DRINK;

        // The API is isolated in its own class so Punchy remains an optional dependency.
        PunchyApiPickupCompat.play(consumable);
    }
}
