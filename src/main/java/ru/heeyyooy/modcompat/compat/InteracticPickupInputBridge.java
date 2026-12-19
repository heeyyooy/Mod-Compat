package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.neoforged.fml.ModList;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Tracks Interactic's right-click pickup input separately from automatic
 * server-side item collection. Food use is resumed only after the exact
 * targeted item has been picked up and Punchy's pickup clip has finished.
 */
public final class InteracticPickupInputBridge {
    private static volatile boolean lookupComplete;
    private static Method getConfigMethod;
    private static Method rightClickPickupMethod;
    private static Method raycastItemMethod;
    private static Field pickupKeyField;
    private static Method pickupKeyIsUnboundMethod;

    private static boolean pickupPressConsumed;
    private static int pendingPickupEntityId = -1;
    private static long pendingPickupAnimationTicket;
    private static boolean pendingFoodPickup;
    private static boolean pickupConfirmed;
    private static boolean pickupAnimationFinished;

    private InteracticPickupInputBridge() {
    }

    /**
     * A new physical press starts a new input action. This also handles a very
     * fast release/re-press that could happen between two client tick events.
     */
    public static void onUseButtonPressed() {
        pickupPressConsumed = false;
        clearPendingPickup();
        PunchyPickupBridge.clearPendingFoodUseMoment();
    }

    /** Called from the mouse input callback, immediately when RMB is released. */
    public static void onUseButtonReleased() {
        pickupPressConsumed = false;
        clearPendingPickup();
        PunchyPickupBridge.clearPendingFoodUseMoment();
    }

    /**
     * @return true when this startUseItem call belongs to a pickup press that is
     * still being held and must not start a second vanilla use action.
     */
    public static boolean shouldBlockHeldUse(Minecraft minecraft) {
        if (minecraft == null || minecraft.player == null) {
            pickupPressConsumed = false;
            clearPendingPickup();
            PunchyPickupBridge.clearPendingFoodUseMoment();
            return false;
        }

        if (!pickupPressConsumed) {
            return false;
        }

        if (!minecraft.options.keyUse.isDown()) {
            pickupPressConsumed = false;
            clearPendingPickup();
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
            if (!(targetedItem instanceof ItemEntity itemEntity)) {
                return false;
            }

            pickupPressConsumed = true;
            pendingPickupEntityId = itemEntity.getId();
            pendingFoodPickup = isConsumable(minecraft.player.getMainHandItem());
            pickupConfirmed = false;

            pendingPickupAnimationTicket = PunchyPickupBridge.onManualPickupAttempt(minecraft);
            // Without a food-pickup clip there is nothing to wait for. The server
            // confirmation still gates the transition into eating.
            pickupAnimationFinished = !pendingFoodPickup || pendingPickupAnimationTicket == 0L;
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return false;
        }
    }

    /**
     * Called only for the server's take-item packet. It is an acknowledgement,
     * not an animation trigger: the item and collector must match this exact
     * manually targeted pickup press.
     */
    public static void onServerConfirmedPickup(int itemEntityId, int collectorEntityId) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null
                || !pickupPressConsumed
                || pendingPickupEntityId != itemEntityId
                || minecraft.player.getId() != collectorEntityId) {
            return;
        }

        pickupConfirmed = true;
        tryResumeHeldFoodUse(minecraft);
    }

    /** Called by Punchy's clip event listener when this pickup clip ends or is stopped. */
    public static void onPickupAnimationFinished(long ticket) {
        if (ticket == 0L || ticket != pendingPickupAnimationTicket) {
            return;
        }

        pickupAnimationFinished = true;
        tryResumeHeldFoodUse(Minecraft.getInstance());
    }

    /** Tick fallback for lost focus or an input-release event missed by GLFW. */
    public static void tick(Minecraft minecraft) {
        if (pickupPressConsumed
                && (minecraft == null || minecraft.player == null || !minecraft.options.keyUse.isDown())) {
            pickupPressConsumed = false;
            clearPendingPickup();
            PunchyPickupBridge.clearPendingFoodUseMoment();
        }
    }

    private static void tryResumeHeldFoodUse(Minecraft minecraft) {
        if (!pendingFoodPickup || !pickupConfirmed || !pickupAnimationFinished) {
            return;
        }

        if (minecraft == null
                || minecraft.player == null
                || minecraft.screen != null
                || !minecraft.options.keyUse.isDown()
                || !isConsumable(minecraft.player.getMainHandItem())) {
            pickupPressConsumed = false;
            clearPendingPickup();
            PunchyPickupBridge.clearPendingFoodUseMoment();
            return;
        }

        // Consume the pickup press, then replay vanilla use once. This lets the
        // same held RMB transition into eating without waiting for a new click.
        pickupPressConsumed = false;
        clearPendingPickup();
        PunchyPickupBridge.clearPendingFoodUseMoment();
        ((ru.heeyyooy.modcompat.mixin.MinecraftUseInvoker) (Object) minecraft).modcompat$invokeStartUseItem();
    }

    private static boolean isConsumable(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }

        UseAnim animation = stack.getUseAnimation();
        return animation == UseAnim.EAT || animation == UseAnim.DRINK;
    }

    private static void clearPendingPickup() {
        pendingPickupEntityId = -1;
        pendingPickupAnimationTicket = 0L;
        pendingFoodPickup = false;
        pickupConfirmed = false;
        pickupAnimationFinished = false;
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
