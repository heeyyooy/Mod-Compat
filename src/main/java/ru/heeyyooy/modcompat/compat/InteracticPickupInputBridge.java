package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.neoforged.fml.ModList;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Coordinates a manual Interactic pickup as one input transaction:
 * the local raycast starts the pickup animation immediately, the server packet
 * confirms that exact item was collected, and only a normally finished
 * animation may pass the still-held use input on to food or drink.
 */
public final class InteracticPickupInputBridge {
    private static final long PENDING_PICKUP_TIMEOUT_TICKS = 100L;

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
    private static long blockedPressId;

    private InteracticPickupInputBridge() {
    }

    /** Starts a distinct physical RMB press without discarding earlier server acknowledgements. */
    public static void onUseButtonPressed() {
        activePressId = ++pressSequence;
        PunchyPickupBridge.clearPickupUseMomentSuppression();
    }

    /**
     * Releasing RMB ends the input gesture, but a manual pickup request remains
     * alive until its matching server acknowledgement arrives.
     */
    public static void onUseButtonReleased() {
        if (blockedPressId == activePressId) {
            blockedPressId = 0L;
        }
        activePressId = 0L;
        PunchyPickupBridge.clearPickupUseMomentSuppression();
    }

    /**
     * Prevents repeated startUseItem calls from turning the pickup hold into
     * an eating action while this same physical press is awaiting completion.
     */
    public static boolean shouldBlockHeldUse(Minecraft minecraft) {
        if (minecraft == null || minecraft.player == null) {
            activePressId = 0L;
            blockedPressId = 0L;
            return false;
        }

        if (!minecraft.options.keyUse.isDown()) {
            if (blockedPressId == activePressId) {
                blockedPressId = 0L;
            }
            activePressId = 0L;
            return false;
        }

        ensureActivePress();
        return activePressId != 0L && blockedPressId == activePressId;
    }

    /**
     * Captures the exact dropped item targeted by Interactic's raycast.
     * The same Punchy interaction clip is started for every held-item type;
     * this deliberately does not inspect the current hand at input time.
     */
    public static boolean markPickupPressIfTargeted(Minecraft minecraft) {
        if (minecraft == null
                || minecraft.player == null
                || !ModList.get().isLoaded("interactic")) {
            return false;
        }

        ensureActivePress();
        if (activePressId == 0L || blockedPressId == activePressId) {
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

            // Lock only this physical press. Releasing and pressing again is a new action.
            blockedPressId = pressId;

            // Interactic cancels the real use action, but Punchy can independently
            // see the same RMB input. Suppress that one use moment so it cannot start
            // eating before the pickup interaction clip.
            PunchyPickupBridge.suppressPickupUseMoment();

            long ticket = PunchyPickupBridge.playManualPickupAnimation(itemEntity.getId(), pressId);
            pending.ticket = ticket;
            if (ticket == 0L) {
                // No clip was accepted, so this press must never auto-transition to eating.
                pending.animationAborted = true;
                removePendingPickup(pending);
            } else {
                PENDING_BY_TICKET.put(ticket, pending);
            }
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return false;
        }
    }

    /**
     * The take-item packet is an acknowledgement only. It must match both the
     * item ID captured by the local raycast and the local player as collector.
     */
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
        if (pending == null) {
            return;
        }

        pending.pickupConfirmed = true;
        tryCompletePickup(pending, minecraft);
    }

    /** Called only for Punchy's normal "finish" event for this exact clip ticket. */
    public static void onPickupAnimationFinished(long ticket) {
        PendingPickup pending = PENDING_BY_TICKET.remove(ticket);
        if (pending == null) {
            return;
        }

        pending.animationFinished = true;
        tryCompletePickup(pending, Minecraft.getInstance());
    }

    /**
     * A stopped/replaced clip is not a successful pickup animation completion.
     * Keep the held-use lock until RMB is released; never start food use here.
     */
    public static void onPickupAnimationStopped(long ticket) {
        PendingPickup pending = PENDING_BY_TICKET.remove(ticket);
        if (pending == null) {
            return;
        }

        pending.animationAborted = true;
        removePendingPickup(pending);
    }

    /** Client-tick cleanup for failed pickup requests and lost input focus. */
    public static void tick(Minecraft minecraft) {
        clientTick++;

        if (minecraft == null || minecraft.player == null) {
            activePressId = 0L;
            blockedPressId = 0L;
            PENDING_BY_ENTITY.clear();
            PENDING_BY_TICKET.clear();
            PunchyPickupBridge.resetPickupState();
            return;
        }

        if (!minecraft.options.keyUse.isDown()) {
            if (blockedPressId == activePressId) {
                blockedPressId = 0L;
            }
            activePressId = 0L;
            PunchyPickupBridge.clearPickupUseMomentSuppression();
        }

        Iterator<Map.Entry<Integer, ArrayDeque<PendingPickup>>> entries =
                PENDING_BY_ENTITY.entrySet().iterator();
        while (entries.hasNext()) {
            ArrayDeque<PendingPickup> queue = entries.next().getValue();
            Iterator<PendingPickup> pendingIterator = queue.iterator();
            while (pendingIterator.hasNext()) {
                PendingPickup pending = pendingIterator.next();
                if (clientTick - pending.createdTick > PENDING_PICKUP_TIMEOUT_TICKS) {
                    pendingIterator.remove();
                    PENDING_BY_TICKET.remove(pending.ticket);
                    // Do not turn a failed/late pickup attempt into item use while
                    // the original RMB press is still held. The lock ends on release.
                }
            }
            if (queue.isEmpty()) {
                entries.remove();
            }
        }

        // The hand can change on a hotbar-scroll event in the same short window
        // as the pickup acknowledgement. Keep the completed transaction until
        // that input has settled, and re-check the live hand each client tick.
        List<PendingPickup> ready = new ArrayList<>();
        for (ArrayDeque<PendingPickup> queue : PENDING_BY_ENTITY.values()) {
            for (PendingPickup pending : queue) {
                if (pending.pickupConfirmed && pending.animationFinished && !pending.animationAborted) {
                    ready.add(pending);
                }
            }
        }
        for (PendingPickup pending : ready) {
            tryCompletePickup(pending, minecraft);
        }
    }

    private static void tryCompletePickup(PendingPickup pending, Minecraft minecraft) {
        if (pending.animationAborted
                || !pending.pickupConfirmed
                || !pending.animationFinished) {
            return;
        }

        // Only the same uninterrupted physical press may flow into item use.
        // A release/re-press is a separate action and must not be consumed here.
        if (minecraft == null
                || minecraft.player == null
                || minecraft.gameMode == null
                || activePressId != pending.pressId
                || !minecraft.options.keyUse.isDown()) {
            removePendingPickup(pending);
            if (blockedPressId == pending.pressId) {
                blockedPressId = 0L;
            }
            return;
        }

        if (minecraft.screen != null || minecraft.player.isUsingItem()) {
            removePendingPickup(pending);
            if (blockedPressId == pending.pressId) {
                blockedPressId = 0L;
            }
            return;
        }

        ItemStack mainHand = minecraft.player.getMainHandItem();
        if (!isFoodOrDrink(mainHand)) {
            // Do not guess from the hand at the original click. Wait for the
            // current hotbar selection while the same RMB press is still held.
            return;
        }

        removePendingPickup(pending);
        if (blockedPressId == pending.pressId) {
            blockedPressId = 0L;
        }

        // Bypass Minecraft.startUseItem so Interactic cannot reinterpret the
        // resumed food use as another dropped-item pickup. GameMode still runs
        // the normal local item-use prediction and sends the use packet.
        PunchyPickupBridge.clearPickupUseMomentSuppression();
        minecraft.gameMode.useItem(minecraft.player, InteractionHand.MAIN_HAND);
    }

    private static boolean isFoodOrDrink(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }

        UseAnim animation = stack.getUseAnimation();
        return animation == UseAnim.EAT || animation == UseAnim.DRINK;
    }

    private static void removePendingPickup(PendingPickup pending) {
        ArrayDeque<PendingPickup> queue = PENDING_BY_ENTITY.get(pending.itemEntityId);
        if (queue != null) {
            queue.remove(pending);
            if (queue.isEmpty()) {
                PENDING_BY_ENTITY.remove(pending.itemEntityId);
            }
        }
        if (pending.ticket != 0L) {
            PENDING_BY_TICKET.remove(pending.ticket);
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
        private boolean pickupConfirmed;
        private boolean animationFinished;
        private boolean animationAborted;

        private PendingPickup(int itemEntityId, long pressId, long createdTick) {
            this.itemEntityId = itemEntityId;
            this.pressId = pressId;
            this.createdTick = createdTick;
        }
    }
}
