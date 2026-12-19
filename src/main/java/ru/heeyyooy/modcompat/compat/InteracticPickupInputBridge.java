package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.fml.ModList;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Tracks Interactic's right-click pickup input separately from automatic
 * server-side item collection.
 */
public final class InteracticPickupInputBridge {
    private static volatile boolean lookupComplete;
    private static Method getConfigMethod;
    private static Method rightClickPickupMethod;
    private static Method raycastItemMethod;
    private static Field pickupKeyField;
    private static Method pickupKeyIsUnboundMethod;

    private static boolean pickupPressConsumed;

    private InteracticPickupInputBridge() {
    }

    /**
     * A new physical press starts a new input action. This also handles a very
     * fast release/re-press that could happen between two client tick events.
     */
    public static void onUseButtonPressed() {
        pickupPressConsumed = false;
        PunchyPickupBridge.clearPendingFoodUseMoment();
    }

    /** Called from the mouse input callback, immediately when RMB is released. */
    public static void onUseButtonReleased() {
        pickupPressConsumed = false;
        PunchyPickupBridge.clearPendingFoodUseMoment();
    }

    /**
     * @return true when this startUseItem call belongs to a pickup press that is
     * still being held and must not start a second vanilla use action.
     */
    public static boolean shouldBlockHeldUse(Minecraft minecraft) {
        if (minecraft == null || minecraft.player == null) {
            pickupPressConsumed = false;
            PunchyPickupBridge.clearPendingFoodUseMoment();
            return false;
        }

        if (!pickupPressConsumed) {
            return false;
        }

        if (!minecraft.options.keyUse.isDown()) {
            pickupPressConsumed = false;
            PunchyPickupBridge.clearPendingFoodUseMoment();
            return false;
        }

        return true;
    }

    /**
     * Checks Interactic's own raycast before vanilla item use starts. When the
     * crosshair actually targets a dropped item, the animation starts locally
     * on this input press; automatic pickup never enters this method.
     *
     * Interactic's own startUseItem hook remains responsible for sending its
     * normal server pickup request and cancelling the original action.
     */
    public static boolean markPickupPressIfTargeted(Minecraft minecraft) {
        if (minecraft == null
                || minecraft.player == null
                || !minecraft.options.keyUse.isDown()
                || !ModList.get().isLoaded("interactic")) {
            return false;
        }

        resolveInteracticApi();
        if (!rightClickPickupEnabled() || !pickupKeyIsUnbound()) {
            return false;
        }

        Entity camera = minecraft.getCameraEntity();
        if (camera == null) {
            camera = minecraft.player;
        }

        double reach = minecraft.player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);
        try {
            Object targetedItem = raycastItemMethod.invoke(null, camera, reach);
            if (targetedItem == null) {
                return false;
            }

            pickupPressConsumed = true;
            PunchyPickupBridge.onManualPickupAttempt(minecraft);
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return false;
        }
    }

    /** Tick fallback for lost focus or an input-release event missed by GLFW. */
    public static void tick(Minecraft minecraft) {
        if (pickupPressConsumed
                && (minecraft == null || minecraft.player == null || !minecraft.options.keyUse.isDown())) {
            pickupPressConsumed = false;
            PunchyPickupBridge.clearPendingFoodUseMoment();
        }
    }

    private static boolean rightClickPickupEnabled() {
        try {
            Object config = getConfigMethod.invoke(null);
            return Boolean.TRUE.equals(rightClickPickupMethod.invoke(config));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return false;
        }
    }

    private static boolean pickupKeyIsUnbound() {
        try {
            Object key = pickupKeyField.get(null);
            return Boolean.TRUE.equals(pickupKeyIsUnboundMethod.invoke(key));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return false;
        }
    }

    private static void resolveInteracticApi() {
        if (lookupComplete) {
            return;
        }

        synchronized (InteracticPickupInputBridge.class) {
            if (lookupComplete) {
                return;
            }

            try {
                ClassLoader loader = InteracticPickupInputBridge.class.getClassLoader();

                Class<?> initClass = Class.forName("interactic.InteracticInit", false, loader);
                getConfigMethod = initClass.getMethod("getConfig");
                rightClickPickupMethod = getConfigMethod.getReturnType().getMethod("rightClickPickup");

                Class<?> helpersClass = Class.forName("interactic.util.Helpers", false, loader);
                raycastItemMethod = helpersClass.getMethod("raycastItem", Entity.class, double.class);

                Class<?> clientInitClass = Class.forName("interactic.InteracticClientInit", false, loader);
                pickupKeyField = clientInitClass.getField("PICKUP_ITEM");
                pickupKeyIsUnboundMethod = pickupKeyField.getType().getMethod("isUnbound");
            } catch (ReflectiveOperationException | LinkageError ignored) {
                getConfigMethod = null;
                rightClickPickupMethod = null;
                raycastItemMethod = null;
                pickupKeyField = null;
                pickupKeyIsUnboundMethod = null;
            } finally {
                lookupComplete = true;
            }
        }
    }
}
