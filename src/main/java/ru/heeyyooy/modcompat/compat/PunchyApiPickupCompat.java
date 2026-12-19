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

            if ("finish".equals(event.phase())) {
                PICKUP_TICKETS.remove(event.ticket());
                InteracticPickupInputBridge.onPickupAnimationFinished(event.ticket());
            } else if ("stop".equals(event.phase())) {
                PICKUP_TICKETS.remove(event.ticket());
                InteracticPickupInputBridge.onPickupAnimationStopped(event.ticket());
            }
        });
    }

    static long playPickupInteraction(int itemEntityId, long pressId) {
        // Start the same interaction clip for every held-item type. The clip is
        // deliberately independent of the stack present when RMB was pressed.
        long ticket = PunchyApi.playClip(
                "modcompat",
                PunchyApi.ClipRequest.named("interact")
                        .hand(true)
                        .speed(1.0F / 5.4F)
                        .blendIn(0.06F)
                        .blendOut(0.08F)
                        .priority(PunchyApi.CLIP_TWO_HANDED)
                        .kick(false)
                        .protect(true));

        if (ticket == 0L) {
            LOGGER.warn("[Mod Compat] Punchy did not accept the manual pickup interaction clip. "
                    + "The held use input will remain blocked until RMB is released.");
        } else {
            PICKUP_TICKETS.put(ticket, new PickupTicket(itemEntityId, pressId));
        }
        return ticket;
    }

    static void suppressPickupUseMoment() {
        suppressPickupUseMoment = true;
    }

    static void clearPickupUseMomentSuppression() {
        suppressPickupUseMoment = false;
    }

    static void playHeldItemUse() {
        // GameMode.useItem performs the real food/drink action directly;
        // this notifies Punchy about that synthetic input so its eat clip starts.
        PunchyApi.use(true);
    }

    static void resetPickupState() {
        suppressPickupUseMoment = false;
        PICKUP_TICKETS.clear();
    }

    private record PickupTicket(int itemEntityId, long pressId) {
    }
}
