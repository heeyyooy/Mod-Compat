package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.fml.ModList;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Connects Interactic's manual right-click pickup to Punchy's interaction clip.
 * Only the physical press that picked up an item is consumed. A later press is
 * passed straight through to Minecraft, even if the pickup clip is still playing.
 */
public final class InteracticPickupInputBridge {
    private static final long PENDING_PICKUP_TIMEOUT_TICKS = 100L;
    private static final int MAX_PICKUP_ANIMATION_RETRIES = 20;

    private static volatile boolean lookupComplete;
    private static Method getConfigMethod;
    private static Method rightClickPickupMethod;
    private static Method raycastItemMethod;
    private static Field pickupKeyField;
    private static Method pickupKeyIsUnboundMethod;

    private static final Map<Integer, ArrayDeque<PendingPickup>> PENDING_BY_ENTITY = new HashMap<>();
    private static final Map<Long, PendingPickup> PENDING_BY_TICKET = new HashMap<>();

    private static long clientTick;
    private static long pressSequence;
    private static long activePressId;
    private static long handledPickupPressId;

    private InteracticPickupInputBridge() {
    }

    /** Starts a new physical RMB press and ends any leftover pickup animation from the previous press. */
    public static void onUseButtonPressed() {
        long newPressId = ++pressSequence;
        cancelPendingPickupsFromPreviousPress(newPressId);
        activePressId = newPressId;
        PunchyPickupBridge.clearPickupUseMomentSuppression();
    }

    /** A release ends only the pickup-press de-duplication state; it never blocks item use. */
    public static void onUseButtonReleased() {
        if (handledPickupPressId == activePressId) {
            handledPickupPressId = 0L;
        }
        activePressId = 0L;
    }

    /**
     * True only while a pickup clip has not started yet and is waiting for Punchy's action layer.
     * Punchy uses this to finish an in-progress equip animation quickly instead of delaying pickup.
     */
    public static boolean isWaitingForPickupAnimation() {
        for (ArrayDeque<PendingPickup> queue : PENDING_BY_ENTITY.values()) {
            for (PendingPickup pending : queue) {
                if (!pending.cancelled && !pending.animationStarted) {
                    return true;
                }
            }
        }
        for (PendingPickup pending : PENDING_BY_TICKET.values()) {
            if (!pending.cancelled && !pending.animationStarted) {
                return true;
            }
        }
        return false;
    }

    /**
     * Captures the exact dropped item targeted by Interactic's raycast.
     * The pickup clip is retried if Punchy rejects it while its equip animation
     * still owns the hand. A new physical press cancels that retry.
     */
    public static boolean markPickupPressIfTargeted(Minecraft minecraft) {
        if (minecraft == null
                || minecraft.player == null
                || !ModList.get().isLoaded("interactic")) {
            return false;
        }

        ensureActivePress();
        if (activePressId == 0L || handledPickupPressId == activePressId) {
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

            long pressId = activePressId;
            PendingPickup pending = new PendingPickup(itemEntity.getId(), pressId, clientTick);
            PENDING_BY_ENTITY
                    .computeIfAbsent(itemEntity.getId(), ignored -> new ArrayDeque<>())
                    .addLast(pending);

            // Do not start another pickup clip from repeated startUseItem calls for this same press.
            // This is not a use lock: once Interactic has removed the target, food use can proceed. 
            handledPickupPressId = pressId;

            // Interactic cancels Minecraft's use action, but Punchy can independently
            // see the same input. Cancel only that pickup press's parallel use moment.
            PunchyPickupBridge.suppressPickupUseMoment();
            startPickupAnimation(pending);
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return false;
        }
    }

    /** Confirms that the server collected the exact item targeted by the local pickup click. */
    public static void onServerConfirmedPickup(int itemEntityId, int collectorEntityId) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.player.getId() != collectorEntityId) {
            return;
        }

        ArrayDeque<PendingPickup> queue = PENDING_BY_ENTITY.get(itemEntityId);
        if (queue == null) {
            return;
        }

        PendingPickup pending = queue.pollFirst();
        if (queue.isEmpty()) {
            PENDING_BY_ENTITY.remove(itemEntityId);
        }
        if (pending == null || pending.cancelled) {
            return;
        }

        pending.pickupConfirmed = true;
        if (pending.retryPending) {
            retryPickupAnimation(pending);
        }
    }

    /** Punchy's start event distinguishes an accepted clip from one rejected by an active equip clip. */
    public static void onPickupAnimationStarted(long ticket) {
        PendingPickup pending = PENDING_BY_TICKET.get(ticket);
        if (pending == null) {
            return;
        }

        pending.animationStarted = true;
        removeFromEntityQueue(pending);
    }

    /** Removes a successfully completed pickup clip. No food-use action is triggered here. */
    public static void onPickupAnimationFinished(long ticket) {
        PendingPickup pending = PENDING_BY_TICKET.remove(ticket);
        if (pending == null) {
            return;
        }

        pending.ticket = 0L;
        removeFromEntityQueue(pending);
    }

    /**
     * A stop before the clip's start means Punchy rejected it (commonly because
     * the equip animation still owns the hand). Retry only after server pickup
     * confirmation. A clip that already started is never replayed.
     */
    public static void onPickupAnimationStopped(long ticket) {
        PendingPickup pending = PENDING_BY_TICKET.remove(ticket);
        if (pending == null) {
            return;
        }

        pending.ticket = 0L;
        if (pending.cancelled || pending.animationStarted) {
            removeFromEntityQueue(pending);
            return;
        }

        pending.retryPending = true;
        if (pending.pickupConfirmed) {
            retryPickupAnimation(pending);
        }
    }

    /** Client-tick cleanup for failed pickup requests and lost input focus. */
    public static void tick(Minecraft minecraft) {
        clientTick++;

        if (minecraft == null || minecraft.player == null) {
            activePressId = 0L;
            handledPickupPressId = 0L;
            PENDING_BY_ENTITY.clear();
            PENDING_BY_TICKET.clear();
            PunchyPickupBridge.resetPickupState();
            return;
        }

        if (!minecraft.options.keyUse.isDown()) {
            if (handledPickupPressId == activePressId) {
                handledPickupPressId = 0L;
            }
            activePressId = 0L;
        }

        Set<PendingPickup> expired = new HashSet<>();
        for (ArrayDeque<PendingPickup> queue : PENDING_BY_ENTITY.values()) {
            for (PendingPickup pending : queue) {
                if (clientTick - pending.createdTick > PENDING_PICKUP_TIMEOUT_TICKS) {
                    expired.add(pending);
                }
            }
        }
        for (PendingPickup pending : PENDING_BY_TICKET.values()) {
            if (clientTick - pending.createdTick > PENDING_PICKUP_TIMEOUT_TICKS) {
                expired.add(pending);
            }
        }

        for (PendingPickup pending : expired) {
            if (pending.ticket != 0L) {
                PunchyPickupBridge.stopManualPickupAnimation(pending.ticket);
            }
            removePendingPickup(pending);
        }
    }

    private static void startPickupAnimation(PendingPickup pending) {
        long ticket = PunchyPickupBridge.playManualPickupAnimation(
                pending.itemEntityId,
                pending.pressId);
        if (ticket == 0L) {
            removePendingPickup(pending);
            return;
        }

        pending.ticket = ticket;
        pending.retryPending = false;
        PENDING_BY_TICKET.put(ticket, pending);
    }

    private static void retryPickupAnimation(PendingPickup pending) {
        if (pending.cancelled
                || pending.animationStarted
                || !pending.pickupConfirmed
                || clientTick - pending.createdTick > PENDING_PICKUP_TIMEOUT_TICKS
                || pending.retryAttempts >= MAX_PICKUP_ANIMATION_RETRIES) {
            removePendingPickup(pending);
            return;
        }

        pending.retryAttempts++;
        startPickupAnimation(pending);
    }

    private static void cancelPendingPickupsFromPreviousPress(long newPressId) {
        Set<PendingPickup> previous = new HashSet<>(PENDING_BY_TICKET.values());
        for (ArrayDeque<PendingPickup> queue : PENDING_BY_ENTITY.values()) {
            previous.addAll(queue);
        }

        for (PendingPickup pending : previous) {
            if (pending.pressId == newPressId) {
                continue;
            }

            pending.cancelled = true;
            if (pending.ticket != 0L) {
                PunchyPickupBridge.stopManualPickupAnimation(pending.ticket);
            }
            removePendingPickup(pending);
        }
    }

    private static void removePendingPickup(PendingPickup pending) {
        removeFromEntityQueue(pending);
        if (pending.ticket != 0L) {
            PENDING_BY_TICKET.remove(pending.ticket);
            pending.ticket = 0L;
        }
    }

    private static void removeFromEntityQueue(PendingPickup pending) {
        ArrayDeque<PendingPickup> queue = PENDING_BY_ENTITY.get(pending.itemEntityId);
        if (queue == null) {
            return;
        }

        queue.remove(pending);
        if (queue.isEmpty()) {
            PENDING_BY_ENTITY.remove(pending.itemEntityId);
        }
    }

    private static void ensureActivePress() {
        // MouseHandler supplies exact press/release edges. This fallback also
        // supports players who bind Use to a keyboard key.
        if (activePressId == 0L) {
            activePressId = ++pressSequence;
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

    private static final class PendingPickup {
        private final int itemEntityId;
        private final long pressId;
        private final long createdTick;
        private long ticket;
        private int retryAttempts;
        private boolean pickupConfirmed;
        private boolean animationStarted;
        private boolean retryPending;
        private boolean cancelled;

        private PendingPickup(int itemEntityId, long pressId, long createdTick) {
            this.itemEntityId = itemEntityId;
            this.pressId = pressId;
            this.createdTick = createdTick;
        }
    }
}
