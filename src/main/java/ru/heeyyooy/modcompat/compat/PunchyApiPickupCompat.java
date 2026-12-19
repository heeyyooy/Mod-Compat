package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import punchy.api.PunchyApi;

import java.util.HashMap;
import java.util.Map;

/**
 * Punchy API v3 integration. Kept in its own class so Punchy remains optional
 * at runtime even though this class compiles against the public API.
 */
final class PunchyApiPickupCompat {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<Long, PickupTicket> PICKUP_TICKETS = new HashMap<>();
    private static boolean suppressPickupUseMoment;

    private PunchyApiPickupCompat() {
    }

    static void register() {
        // Equip and pickup both use Punchy's action layer. If an equip clip is
        // already playing when the player clicks a dropped item, accelerate only
        // that equip clip so the pickup animation can start on the next arbitration.
        PunchyApi.clipSpeed("modcompat/interactic_pickup", (clip, layer, reason) ->
                "action".equals(layer)
                        && "equip".equals(reason)
                        && InteracticPickupInputBridge.isWaitingForPickupAnimation()
                        ? 10.0F : 1.0F);

        PunchyApi.onMoment("modcompat/interactic_pickup", "", moment -> {
            if (suppressPickupUseMoment
                    && "use".equals(moment.name())
                    && "punchy".equals(moment.source())) {
                // The physical RMB press was intercepted for a targeted pickup.
                // Do not let Punchy's parallel input listener begin eating.
                suppressPickupUseMoment = false;
                moment.cancel();
            }
        });

        PunchyApi.onClip("modcompat/interactic_pickup", event -> {
            PickupTicket pending = PICKUP_TICKETS.get(event.ticket());
            if (pending == null) {
                return;
            }

            if ("start".equals(event.phase())) {
                InteracticPickupInputBridge.onPickupAnimationStarted(event.ticket());
            } else if ("finish".equals(event.phase())) {
                PICKUP_TICKETS.remove(event.ticket());
                InteracticPickupInputBridge.onPickupAnimationFinished(event.ticket());
            } else if ("stop".equals(event.phase())) {
                PICKUP_TICKETS.remove(event.ticket());
                InteracticPickupInputBridge.onPickupAnimationStopped(event.ticket());
            }
        });
    }

    static long playPickupInteraction(int itemEntityId, long pressId) {
        // Keep the intended slow interaction timing, but do not protect the clip:
        // a new food/use action must be allowed to start immediately.
        long ticket = PunchyApi.playClip(
                "modcompat",
                PunchyApi.ClipRequest.named("interact")
                        .hand(true)
                        .speed(1.0F / 5.4F)
                        .blendIn(0.06F)
                        .blendOut(0.08F)
                        .priority(PunchyApi.CLIP_TWO_HANDED)
                        .kick(false)
                        .protect(false));

        if (ticket == 0L) {
            LOGGER.warn("[Mod Compat] Punchy did not accept the manual pickup interaction clip.");
        } else {
            PICKUP_TICKETS.put(ticket, new PickupTicket(itemEntityId, pressId));
        }
        return ticket;
    }

    static void stopPickupInteraction(long ticket) {
        if (PICKUP_TICKETS.containsKey(ticket)) {
            PunchyApi.stopClip("modcompat", ticket);
        }
    }

    static void suppressPickupUseMoment() {
        suppressPickupUseMoment = true;
    }

    static void clearPickupUseMomentSuppression() {
        suppressPickupUseMoment = false;
    }

    static void resetPickupState() {
        suppressPickupUseMoment = false;
        PICKUP_TICKETS.clear();
    }

    private record PickupTicket(int itemEntityId, long pressId) {
    }
}
