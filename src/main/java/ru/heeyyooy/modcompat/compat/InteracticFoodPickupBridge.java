package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.fml.ModList;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * Gives Interactic's right-click pickup priority over starting a food-use action.
 * The ordinary Interactic handler runs too late when Minecraft is already using food,
 * so this bridge sends the same registered pickup payload before vanilla item use begins.
 */
public final class InteracticFoodPickupBridge {
    private static volatile boolean lookupComplete;
    private static Method getConfigMethod;
    private static Method rightClickPickupMethod;
    private static Method raycastItemMethod;
    private static Constructor<?> pickupPayloadConstructor;

    private InteracticFoodPickupBridge() {
    }

    public static boolean tryHandleFoodPickup(Minecraft minecraft) {
        if (minecraft == null
                || minecraft.player == null
                || minecraft.getConnection() == null
                || !ModList.get().isLoaded("interactic")
                || !ModList.get().isLoaded("punchy")) {
            return false;
        }

        // Food in either hand can claim the right-click input before Interactic's
        // normal injection reaches the point where Minecraft has already started using it.
        if (!minecraft.player.getMainHandItem().has(DataComponents.FOOD)
                && !minecraft.player.getOffhandItem().has(DataComponents.FOOD)) {
            return false;
        }

        resolveInteracticApi();
        if (!isRightClickPickupEnabled()) {
            return false;
        }

        Entity cameraEntity = minecraft.cameraEntity != null
                ? minecraft.cameraEntity
                : minecraft.player;
        double reach = minecraft.player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);

        try {
            // Use Interactic's own raycast so its configured reach, block occlusion,
            // and the Swivel compatibility hook are preserved.
            Object targetedItem = raycastItemMethod.invoke(null, cameraEntity, reach);
            if (targetedItem == null) {
                return false;
            }

            Object payload = pickupPayloadConstructor.newInstance();
            if (!(payload instanceof CustomPacketPayload customPayload)) {
                return false;
            }

            // If a food-use action was already active, release it only after confirming
            // that a dropped item is targeted. Send the release before the pickup request.
            if (minecraft.player.isUsingItem()
                    && minecraft.player.getUseItem().has(DataComponents.FOOD)
                    && minecraft.gameMode != null) {
                minecraft.gameMode.releaseUsingItem(minecraft.player);
            }

            // This is the same empty interactic:pickup payload used by Interactic's
            // built-in right-click path. The server still decides whether pickup succeeds.
            minecraft.getConnection().send(new ServerboundCustomPayloadPacket(customPayload));
            try {
                minecraft.player.swing(InteractionHand.MAIN_HAND);
            } catch (RuntimeException ignored) {
                // The pickup request is already sent; do not let an animation edge case
                // fall through and send a second request from Interactic's later injection.
            }
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            // Keep Interactic and Punchy optional, and leave the vanilla use path intact
            // whenever the expected Interactic API is unavailable.
            return false;
        }
    }

    private static boolean isRightClickPickupEnabled() {
        try {
            Object config = getConfigMethod.invoke(null);
            return Boolean.TRUE.equals(rightClickPickupMethod.invoke(config));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return false;
        }
    }

    private static void resolveInteracticApi() {
        if (lookupComplete) {
            return;
        }

        synchronized (InteracticFoodPickupBridge.class) {
            if (lookupComplete) {
                return;
            }

            try {
                ClassLoader loader = InteracticFoodPickupBridge.class.getClassLoader();

                Class<?> initClass = Class.forName("interactic.InteracticInit", false, loader);
                getConfigMethod = initClass.getMethod("getConfig");

                Class<?> helpersClass = Class.forName("interactic.util.Helpers", false, loader);
                raycastItemMethod = helpersClass.getMethod("raycastItem", Entity.class, double.class);

                Class<?> configClass = getConfigMethod.getReturnType();
                rightClickPickupMethod = configClass.getMethod("rightClickPickup");

                Class<?> payloadClass = Class.forName("interactic.network.PickupPayload", false, loader);
                pickupPayloadConstructor = payloadClass.getConstructor();
            } catch (ReflectiveOperationException | LinkageError ignored) {
                getConfigMethod = null;
                rightClickPickupMethod = null;
                raycastItemMethod = null;
                pickupPayloadConstructor = null;
            } finally {
                lookupComplete = true;
            }
        }
    }
}
