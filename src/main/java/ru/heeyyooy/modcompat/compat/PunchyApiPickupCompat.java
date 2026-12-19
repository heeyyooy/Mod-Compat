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

    static void play(boolean foodInMainHand) {
        // Preserve the usual Punchy use event so packs and API listeners still hear it.
        PunchyApi.use(true);

        if (!foodInMainHand) {
            return;
        }

        // Punchy's "use" choice for food is its consume animation. An Interactic
        // pickup is an interaction, so play the same built-in "interact" clip that
        // Punchy uses as the default for its interaction entry instead.
        long ticket = PunchyApi.playClip(
                "modcompat",
                PunchyApi.ClipRequest.named("interact")
                        .hand(true)
                        .priority(PunchyApi.CLIP_TWO_HANDED)
                        .protect(true));

        if (ticket == 0L) {
            LOGGER.warn("[Mod Compat] Punchy did not start the food-pickup interaction clip. "
                    + "Check that Punchy is active and its built-in 'interact' clip is available.");
        } else {
            LOGGER.debug("[Mod Compat] Started Punchy food-pickup interaction clip (ticket {}).", ticket);
        }
    }
}
