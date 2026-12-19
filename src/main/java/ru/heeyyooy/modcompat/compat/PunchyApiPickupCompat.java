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

    private PunchyApiPickupCompat() {
    }

    static void play(boolean consumableInMainHand) {
        if (!consumableInMainHand) {
            // Preserve the original Punchy interaction input for ordinary items.
            PunchyApi.use(true);
            return;
        }

        // Do not publish a synthetic use input for food or drinks: that is an actual
        // use/eating moment to Punchy and starts the consume animation and its effects.
        // Interactic pickup is a separate world interaction, so play Punchy's built-in
        // interaction clip directly. Slow the standard 5.4x interact rate back to the
        // authored rate, blend it in/out, and disable the procedural kick that caused
        // the abrupt snap at the start of the pickup gesture.
        long ticket = PunchyApi.playClip(
                "modcompat",
                PunchyApi.ClipRequest.named("interact")
                        .hand(true)
                        .speed(1.0F / 5.4F)
                        .blendIn(0.08F)
                        .blendOut(0.12F)
                        .priority(PunchyApi.CLIP_TWO_HANDED)
                        .kick(false)
                        .protect(true));

        if (ticket == 0L) {
            LOGGER.warn("[Mod Compat] Punchy did not start the food-pickup interaction clip. "
                    + "Check that Punchy is active and its built-in 'interact' clip is available.");
        } else {
            LOGGER.debug("[Mod Compat] Started smooth Punchy food-pickup interaction clip (ticket {}).", ticket);
        }
    }
}
