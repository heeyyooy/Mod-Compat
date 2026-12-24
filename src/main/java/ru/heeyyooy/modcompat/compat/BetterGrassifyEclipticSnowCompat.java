package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Coordinates the side geometry of Ecliptic Seasons' snowy grass model with
 * BetterGrassify's Better Snow overlay. No synthetic neighbor states are used.
 */
public final class BetterGrassifyEclipticSnowCompat {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final ThreadLocal<Integer> LIGHT_CUTOFF_BYPASS_DEPTH =
            ThreadLocal.withInitial(() -> 0);

    private static volatile Method eclipticCanSnowy;
    private static volatile boolean eclipticLookupComplete;
    private static volatile boolean eclipticLookupWarningLogged;
    private static volatile boolean eclipticInvocationWarningLogged;

    private static volatile Method betterGrassifyCanHaveGhostSnowLayer;
    private static volatile Method betterGrassifyCanHaveGhostLayer;
    private static volatile Method betterGrassifyGetLayerNeighbour;
    private static volatile boolean betterGrassifyLookupComplete;
    private static volatile boolean betterGrassifyLookupWarningLogged;
    private static volatile boolean betterGrassifyInvocationWarningLogged;

    private static volatile boolean integrationLogged;

    private BetterGrassifyEclipticSnowCompat() {
    }

    /**
     * True only when this is a grass block, Ecliptic is actually rendering its
     * seasonal snow model here, and BetterGrassify's own snow-layer checks say
     * that a ghost snow overlay will be rendered on this block.
     */
    public static boolean shouldInsetEclipticGrassSideSnow(
            BlockAndTintGetter level,
            BlockPos pos,
            BlockState state
    ) {
        if (level == null || pos == null || state == null
                || !state.is(Blocks.GRASS_BLOCK)
                || !ModList.get().isLoaded("bettergrass")
                || !ModList.get().isLoaded("eclipticseasons")) {
            return false;
        }

        if (!betterGrassifyWillRenderSnowOverlay(level, pos)
                || !isEclipticSeasonalSnow(level, pos)) {
            return false;
        }

        if (!integrationLogged) {
            integrationLogged = true;
            LOGGER.info("[Mod Compat] BetterGrassify / Ecliptic Seasons grass side-overlay compatibility is active.");
        }
        return true;
    }

    /**
     * Checks BetterGrassify's native ghost-snow predicate. This preserves its
     * own mode, snow-neighbor, shape, support, whitelist and exclusion rules.
     */
    private static boolean betterGrassifyWillRenderSnowOverlay(
            BlockAndTintGetter level,
            BlockPos pos
    ) {
        if (!resolveBetterGrassifyMethods()) {
            return false;
        }

        try {
            if (betterGrassifyCanHaveGhostSnowLayer != null) {
                return Boolean.TRUE.equals(
                        betterGrassifyCanHaveGhostSnowLayer.invoke(null, level, pos)
                );
            }

            if (betterGrassifyCanHaveGhostLayer == null
                    || betterGrassifyGetLayerNeighbour == null
                    || !Boolean.TRUE.equals(betterGrassifyCanHaveGhostLayer.invoke(null, level, pos))) {
                return false;
            }

            Object neighbour = betterGrassifyGetLayerNeighbour.invoke(null, level, pos);
            return neighbour instanceof BlockState neighbourState && isSnowState(neighbourState);
        } catch (InvocationTargetException | IllegalAccessException | LinkageError | RuntimeException exception) {
            if (!betterGrassifyInvocationWarningLogged) {
                betterGrassifyInvocationWarningLogged = true;
                LOGGER.warn("[Mod Compat] BetterGrassify's native Better Snow predicate could not be evaluated; Ecliptic side adjustment is skipped.", exception);
            }
            return false;
        }
    }

    private static boolean isSnowState(BlockState state) {
        return state.is(Blocks.SNOW)
                || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.POWDER_SNOW);
    }

    /**
     * Checks Ecliptic's own seasonal-snow predicate. Its near-light cutoff is
     * bypassed only for this check, not for normal Ecliptic rendering.
     */
    public static boolean isEclipticSeasonalSnow(BlockAndTintGetter level, BlockPos pos) {
        if (level == null || pos == null
                || !ModList.get().isLoaded("eclipticseasons")) {
            return false;
        }

        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return false;
        }

        Method method = resolveEclipticCanSnowy();
        if (method == null) {
            return false;
        }

        int previousDepth = LIGHT_CUTOFF_BYPASS_DEPTH.get();
        LIGHT_CUTOFF_BYPASS_DEPTH.set(previousDepth + 1);
        try {
            Object result = method.invoke(
                    null,
                    level,
                    pos,
                    state,
                    state.getSeed(pos),
                    new BlockPos.MutableBlockPos(pos.getX(), pos.getY(), pos.getZ())
            );
            return Boolean.TRUE.equals(result);
        } catch (InvocationTargetException | IllegalAccessException | LinkageError | RuntimeException exception) {
            if (!eclipticInvocationWarningLogged) {
                eclipticInvocationWarningLogged = true;
                LOGGER.warn("[Mod Compat] Ecliptic Seasons could not evaluate seasonal snow for the BetterGrassify side-overlay check.", exception);
            }
            return false;
        } finally {
            if (previousDepth == 0) {
                LIGHT_CUTOFF_BYPASS_DEPTH.remove();
            } else {
                LIGHT_CUTOFF_BYPASS_DEPTH.set(previousDepth);
            }
        }
    }

    /**
     * Queried by EclipticSeasonsSnowBrightnessMixin. True only inside the
     * reflective ExtraModelManager.canSnowy call made above.
     */
    public static boolean shouldBypassEclipticLightCutoff() {
        return LIGHT_CUTOFF_BYPASS_DEPTH.get() > 0;
    }

    private static Method resolveEclipticCanSnowy() {
        if (eclipticLookupComplete) {
            return eclipticCanSnowy;
        }

        synchronized (BetterGrassifyEclipticSnowCompat.class) {
            if (eclipticLookupComplete) {
                return eclipticCanSnowy;
            }

            try {
                Class<?> manager = loadOptionalClass(
                        "com.teamtea.eclipticseasons.client.core.ExtraModelManager"
                );
                eclipticCanSnowy = manager.getMethod(
                        "canSnowy",
                        BlockAndTintGetter.class,
                        BlockPos.class,
                        BlockState.class,
                        long.class,
                        BlockPos.MutableBlockPos.class
                );
            } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
                if (!eclipticLookupWarningLogged) {
                    eclipticLookupWarningLogged = true;
                    LOGGER.warn("[Mod Compat] Ecliptic Seasons 0.15.6.2 ExtraModelManager.canSnowy could not be resolved; side adjustment is disabled.", exception);
                }
            } finally {
                eclipticLookupComplete = true;
            }

            return eclipticCanSnowy;
        }
    }

    private static boolean resolveBetterGrassifyMethods() {
        if (betterGrassifyLookupComplete) {
            return betterGrassifyCanHaveGhostSnowLayer != null
                    || (betterGrassifyCanHaveGhostLayer != null
                    && betterGrassifyGetLayerNeighbour != null);
        }

        synchronized (BetterGrassifyEclipticSnowCompat.class) {
            if (betterGrassifyLookupComplete) {
                return betterGrassifyCanHaveGhostSnowLayer != null
                        || (betterGrassifyCanHaveGhostLayer != null
                        && betterGrassifyGetLayerNeighbour != null);
            }

            try {
                Class<?> utils = loadOptionalClass(
                        "dev.ultimatchamp.bettergrass.util.BetterSnowUtils"
                );
                try {
                    betterGrassifyCanHaveGhostSnowLayer = utils.getMethod(
                            "canHaveGhostSnowLayer",
                            BlockAndTintGetter.class,
                            BlockPos.class
                    );
                } catch (NoSuchMethodException ignored) {
                    // Older BetterGrassify builds expose the two checks separately.
                    betterGrassifyCanHaveGhostLayer = utils.getMethod(
                            "canHaveGhostLayer",
                            BlockAndTintGetter.class,
                            BlockPos.class
                    );
                    betterGrassifyGetLayerNeighbour = utils.getMethod(
                            "getLayerNeighbour",
                            BlockAndTintGetter.class,
                            BlockPos.class
                    );
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
                if (!betterGrassifyLookupWarningLogged) {
                    betterGrassifyLookupWarningLogged = true;
                    LOGGER.warn("[Mod Compat] BetterGrassify Reforged 1.8.8 Better Snow checks could not be resolved; Ecliptic side adjustment is disabled.", exception);
                }
            } finally {
                betterGrassifyLookupComplete = true;
            }

            return betterGrassifyCanHaveGhostSnowLayer != null
                    || (betterGrassifyCanHaveGhostLayer != null
                    && betterGrassifyGetLayerNeighbour != null);
        }
    }

    private static Class<?> loadOptionalClass(String name) throws ClassNotFoundException {
        ClassLoader contextLoader = Thread.currentThread().getContextClassLoader();
        ClassLoader ownLoader = BetterGrassifyEclipticSnowCompat.class.getClassLoader();

        if (contextLoader != null) {
            try {
                return Class.forName(name, false, contextLoader);
            } catch (ClassNotFoundException ignored) {
                // Try the Mod Compat class loader below.
            }
        }

        if (ownLoader != null && ownLoader != contextLoader) {
            return Class.forName(name, false, ownLoader);
        }

        return Class.forName(name);
    }
}
