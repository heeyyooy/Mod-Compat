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

    private PunchyApiPickupCompat() {
    }

    static void register() {
        PunchyApi.onMoment("modcompat/interactic_pickup", "", moment -> {
            if (cancelFoodPickupUseMoment
                    && "use".equals(moment.name())
                    && "MAIN_HAND".equals(moment.hand().name())) {
                // Interactic cancels the real use action at this input point.
                // Cancel only Punchy's matching food-use moment so the pickup
                // gesture can play instead of being mistaken for eating.
                cancelFoodPickupUseMoment = false;
                moment.cancel();
            }
        });
    }

    static void play(boolean consumableInMainHand) {
        if (!consumableInMainHand) {
            // Preserve Punchy's normal item-specific interaction/use animation.
            PunchyApi.use(true);
            return;
        }

        // Food pickup is an interaction, not an eating input. The moment listener
        // above suppresses the matching Punchy use moment for this one click.
        // CLIP_ACTION (70) intentionally stays below Punchy's eating/use layers
        // (80/90), and protect(false) lets a new RMB press begin eating immediately.
        // "interact" is played at 5.4x authored speed by Punchy, so normalize it.
        cancelFoodPickupUseMoment = true;
        long ticket = PunchyApi.playClip(
                "modcompat",
                PunchyApi.ClipRequest.named("interact")
                        .hand(true)
                        .speed(1.0F / 5.4F)
                        .blendIn(0.06F)
                        .blendOut(0.08F)
                        .priority(PunchyApi.CLIP_ACTION)
                        .kick(false)
                        .protect(false));

        if (ticket == 0L) {
            LOGGER.warn("[Mod Compat] Punchy did not start the food-pickup interaction clip. "
                    + "Check that Punchy is active and its built-in 'interact' clip is available.");
        } else {
            LOGGER.debug("[Mod Compat] Started non-blocking Punchy food-pickup interaction clip (ticket {}).", ticket);
        }
    }

    static void clearPendingFoodUseMoment() {
        cancelFoodPickupUseMoment = false;
    }
}
