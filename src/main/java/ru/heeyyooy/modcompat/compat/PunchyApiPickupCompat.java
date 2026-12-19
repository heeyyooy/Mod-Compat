package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import punchy.api.PunchyApi;

/**
 * Punchy API v3 integration. Kept in its own class so Punchy remains optional
 * at runtime even though this class compiles against the public API.
 */
final class PunchyApiPickupCompat {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static volatile boolean cancelFoodPickupUseMoment;
    private static volatile long foodPickupClipTicket;

    private PunchyApiPickupCompat() {
    }

    static void register() {
        PunchyApi.onMoment("modcompat/interactic_pickup", "", moment -> {
            if (cancelFoodPickupUseMoment && "use".equals(moment.name())) {
                // Interactic cancels the real use action at this input point.
                // Cancel only the matching Punchy use moment so the pickup
                // press is not treated as an eating input.
                cancelFoodPickupUseMoment = false;
                moment.cancel();
            }
        });

        PunchyApi.onClip("modcompat/interactic_pickup", event -> {
            long expectedTicket = foodPickupClipTicket;
            if (expectedTicket != 0L
                    && event.ticket() == expectedTicket
                    && ("finish".equals(event.phase()) || "stop".equals(event.phase()))) {
                foodPickupClipTicket = 0L;
                InteracticPickupInputBridge.onPickupAnimationFinished(expectedTicket);
            }
        });
    }

    static long play(boolean consumableInMainHand) {
        if (!consumableInMainHand) {
            // Preserve Punchy's normal item-specific interaction/use animation.
            PunchyApi.use(true);
            return 0L;
        }

        // Food pickup is an interaction, not an eating input. Give its clip the
        // highest one-hand priority and protect it until it finishes. The held
        // food-use action is replayed only after server confirmation and this
        // clip's finish event, so the two animations cannot cut each other off.
        cancelFoodPickupUseMoment = true;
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

        foodPickupClipTicket = ticket;
        if (ticket == 0L) {
            LOGGER.warn("[Mod Compat] Punchy did not start the food-pickup interaction clip. "
                    + "Check that Punchy is active and its built-in 'interact' clip is available.");
        } else {
            LOGGER.debug("[Mod Compat] Started protected Punchy food-pickup interaction clip (ticket {}).", ticket);
        }
        return ticket;
    }

    static void clearPendingFoodUseMoment() {
        cancelFoodPickupUseMoment = false;
        foodPickupClipTicket = 0L;
    }
}
