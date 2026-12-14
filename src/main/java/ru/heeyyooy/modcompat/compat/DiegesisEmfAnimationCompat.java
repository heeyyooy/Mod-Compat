package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Optional bridge between Diegesis' player-body animations and EMF's custom player-model animations.
 *
 * EMF keeps the player's CEM model and texture in place. Its per-entity animation is paused only while
 * Diegesis has an active body animation for that player, then resumed when the player leaves the station.
 */
public final class DiegesisEmfAnimationCompat {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final Map<UUID, Entity> PAUSED_BY_COMPAT = new HashMap<>();

    private static volatile boolean emfLookupComplete;
    private static Method emfEntityOf;
    private static Method pauseEmfAnimations;
    private static Method resumeEmfAnimations;
    private static Field emfPausedEntities;

    private static volatile boolean diegesisLookupComplete;
    private static Field bodyAnimations;
    private static Method bodyPlayer;
    private static Method bodyShows;

    private static boolean emfLookupWarningLogged;
    private static boolean diegesisLookupWarningLogged;
    private static boolean runtimeWarningLogged;

    private DiegesisEmfAnimationCompat() {
    }

    /**
     * Deck the Fir uses Diegesis' puppet body. With the EMF pause API available, the puppet can own the
     * player's pose while EMF continues to supply the custom model and texture.
     */
    public static boolean canLetPuppetHandleEmf() {
        return ModList.get().isLoaded("diegesis")
                && ModList.get().isLoaded("deck_the_fir")
                && resolveEmfApi();
    }

    /**
     * Called after Diegesis updates its body animations each frame. Every visible body is collected,
     * EMF animation is paused for those players, and animations are resumed for players no longer at a station.
     */
    public static void syncBodyAnimations(Object animator) {
        if (animator == null
                || !ModList.get().isLoaded("diegesis")
                || !resolveEmfApi()
                || !resolveDiegesisApi()) {
            resumeAll();
            return;
        }

        try {
            Object value = bodyAnimations.get(animator);
            if (!(value instanceof Map<?, ?> animations)) {
                warnDiegesisLookup("Diegesis' active body-animation map was not available; EMF animations will not be held.");
                resumeAll();
                return;
            }

            Set<UUID> activePlayers = new HashSet<>();
            for (Object animation : animations.values()) {
                if (animation == null || !Boolean.TRUE.equals(bodyShows.invoke(animation))) {
                    continue;
                }

                Object valuePlayer = bodyPlayer.invoke(animation);
                if (valuePlayer instanceof Entity player && pause(player)) {
                    activePlayers.add(player.getUUID());
                }
            }

            resumePlayersNoLongerAtStations(activePlayers);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnRuntime("Could not synchronize EMF player animations with Diegesis; releasing any pauses owned by Mod Compat.", exception);
            resumeAll();
        }
    }

    /** Releases all EMF pauses owned by this compatibility layer, for example when Diegesis clears its client state. */
    public static void resumeAll() {
        if (PAUSED_BY_COMPAT.isEmpty()) {
            return;
        }

        Iterator<Map.Entry<UUID, Entity>> iterator = PAUSED_BY_COMPAT.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Entity> entry = iterator.next();
            resume(entry.getValue());
            iterator.remove();
        }
    }

    private static boolean pause(Entity player) {
        UUID id = player.getUUID();
        if (PAUSED_BY_COMPAT.containsKey(id)) {
            return true;
        }

        // Do not claim or later undo a pause another mod already owns.
        if (isAlreadyPausedByAnotherCaller(id)) {
            return false;
        }

        try {
            Object emfEntity = emfEntityOf.invoke(null, player);
            if (!Boolean.TRUE.equals(pauseEmfAnimations.invoke(null, emfEntity))) {
                return false;
            }
            PAUSED_BY_COMPAT.put(id, player);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnRuntime("Could not pause EMF's custom animation for a player at a Diegesis station.", exception);
            return false;
        }
    }

    private static void resumePlayersNoLongerAtStations(Set<UUID> activePlayers) {
        Iterator<Map.Entry<UUID, Entity>> iterator = PAUSED_BY_COMPAT.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Entity> entry = iterator.next();
            if (!activePlayers.contains(entry.getKey())) {
                resume(entry.getValue());
                iterator.remove();
            }
        }
    }

    private static void resume(Entity player) {
        if (player == null || !resolveEmfApi()) {
            return;
        }

        try {
            Object emfEntity = emfEntityOf.invoke(null, player);
            resumeEmfAnimations.invoke(null, emfEntity);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnRuntime("Could not resume EMF's custom player animation after a Diegesis station interaction.", exception);
        }
    }

    private static boolean isAlreadyPausedByAnotherCaller(UUID id) {
        if (emfPausedEntities == null) {
            return false;
        }

        try {
            Object value = emfPausedEntities.get(null);
            return value instanceof Set<?> paused && paused.contains(id);
        } catch (IllegalAccessException | RuntimeException exception) {
            return false;
        }
    }

    private static boolean resolveEmfApi() {
        if (!ModList.get().isLoaded("entity_model_features")) {
            return false;
        }
        if (emfLookupComplete) {
            return emfEntityOf != null && pauseEmfAnimations != null && resumeEmfAnimations != null;
        }

        synchronized (DiegesisEmfAnimationCompat.class) {
            if (emfLookupComplete) {
                return emfEntityOf != null && pauseEmfAnimations != null && resumeEmfAnimations != null;
            }

            try {
                ClassLoader loader = DiegesisEmfAnimationCompat.class.getClassLoader();
                Class<?> api = Class.forName("traben.entity_model_features.EMFAnimationApi", false, loader);
                Class<?> emfEntity = Class.forName("traben.entity_model_features.utils.EMFEntity", false, loader);

                emfEntityOf = api.getMethod("emfEntityOf", Entity.class);
                pauseEmfAnimations = api.getMethod("pauseAllCustomAnimationsForEntity", emfEntity);
                resumeEmfAnimations = api.getMethod("resumeAllCustomAnimationsForEntity", emfEntity);

                try {
                    Class<?> handler = Class.forName(
                            "traben.entity_model_features.utils.EMFAnimationPauseHandler", false, loader);
                    emfPausedEntities = handler.getField("entitiesPaused");
                } catch (ReflectiveOperationException | LinkageError ignored) {
                    // Older or future EMF builds may not expose the bookkeeping set; the public pause API still works.
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
                warnEmfLookup("The installed EMF build does not expose the player-animation pause API; Diegesis/EMF animation compatibility is disabled.", exception);
            } finally {
                emfLookupComplete = true;
            }
        }

        return emfEntityOf != null && pauseEmfAnimations != null && resumeEmfAnimations != null;
    }

    private static boolean resolveDiegesisApi() {
        if (diegesisLookupComplete) {
            return bodyAnimations != null && bodyPlayer != null && bodyShows != null;
        }

        synchronized (DiegesisEmfAnimationCompat.class) {
            if (diegesisLookupComplete) {
                return bodyAnimations != null && bodyPlayer != null && bodyShows != null;
            }

            try {
                ClassLoader loader = DiegesisEmfAnimationCompat.class.getClassLoader();
                Class<?> animator = Class.forName(
                        "com.pockyl.diegesis.impl.client.body.BodyAnimator", false, loader);
                Class<?> body = Class.forName(
                        "com.pockyl.diegesis.impl.client.body.BodyAnimation", false, loader);

                bodyAnimations = animator.getDeclaredField("animations");
                bodyAnimations.setAccessible(true);
                bodyPlayer = body.getMethod("player");
                bodyShows = body.getMethod("shows");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
                warnDiegesisLookup("Could not inspect Diegesis' active player-body animations; EMF animation compatibility is disabled.", exception);
            } finally {
                diegesisLookupComplete = true;
            }
        }

        return bodyAnimations != null && bodyPlayer != null && bodyShows != null;
    }

    private static void warnEmfLookup(String message, Throwable exception) {
        if (!emfLookupWarningLogged) {
            emfLookupWarningLogged = true;
            LOGGER.warn("[Mod Compat] {}", message, exception);
        }
    }

    private static void warnDiegesisLookup(String message) {
        if (!diegesisLookupWarningLogged) {
            diegesisLookupWarningLogged = true;
            LOGGER.warn("[Mod Compat] {}", message);
        }
    }

    private static void warnDiegesisLookup(String message, Throwable exception) {
        if (!diegesisLookupWarningLogged) {
            diegesisLookupWarningLogged = true;
            LOGGER.warn("[Mod Compat] {}", message, exception);
        }
    }

    private static void warnRuntime(String message, Throwable exception) {
        if (!runtimeWarningLogged) {
            runtimeWarningLogged = true;
            LOGGER.warn("[Mod Compat] {}", message, exception);
        }
    }
}
