package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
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
        // Keep all direct Punchy API references in a separate class. That class is
        // loaded only after confirming Punchy is installed, so the dependency stays optional.
        PunchyApiPickupCompat.play(mainHand.has(DataComponents.FOOD));
    }
}
