package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collection;

/**
 * Bridges Ecliptic Seasons' virtual seasonal snow into BetterGrassify's
 * neighbor lookup. The native BetterSnowRenderer surface checks are preserved.
 */
public final class BetterGrassifyEclipticSnowCompat {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final ThreadLocal<Integer> LIGHT_CUTOFF_BYPASS_DEPTH =
            ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<BlockPos> LAST_VIRTUAL_SNOW_TARGET = new ThreadLocal<>();

    private static volatile Method eclipticCanSnowy;
    private static volatile boolean eclipticLookupComplete;
    private static volatile boolean eclipticLookupWarningLogged;
    private static volatile boolean eclipticInvocationWarningLogged;

    private static volatile Method betterGrassifyConfigLoad;
    private static volatile Field betterSnowField;
    private static volatile Field betterSnowModeField;
    private static volatile Field snowLayersField;
    private static volatile boolean betterGrassifyLookupComplete;
    private static volatile boolean betterGrassifyLookupWarningLogged;
    private static volatile boolean betterGrassifyConfigWarningLogged;

    private static volatile boolean bridgeQueryLogged;
    private static volatile boolean seasonalSnowMatchLogged;

    private BetterGrassifyEclipticSnowCompat() {
    }

    /**
     * Returns the active Better Snow mode. OFF is also returned when the
     * vanilla snow layer is not enabled in BetterGrassify's snowLayers list.
     */
    public static String getBetterSnowMode() {
        if (!ModList.get().isLoaded("bettergrass")
                || !ModList.get().isLoaded("eclipticseasons")
                || !resolveBetterGrassifyConfig()) {
            return "OFF";
        }

        try {
            Object config = betterGrassifyConfigLoad.invoke(null);
            Object betterSnow = betterSnowField.get(config);
            Object mode = betterSnowModeField.get(betterSnow);
            Object configuredLayers = snowLayersField.get(betterSnow);

            if (!(configuredLayers instanceof Collection<?> layers)
                    || !layers.contains("snow")
                    || mode == null) {
                return "OFF";
            }

            String name = mode.toString();
            return "LAMBDA".equals(name) || "OPTIFINE".equals(name) ? name : "OFF";
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            if (!betterGrassifyConfigWarningLogged) {
                betterGrassifyConfigWarningLogged = true;
                LOGGER.warn("[Mod Compat] Could not read BetterGrassify's Better Snow settings; Ecliptic Seasons snow bridging is disabled.", exception);
            }
            return "OFF";
        }
    }

    /**
     * Returns BetterGrassify's vanilla snow-layer state when at least one of
     * the four horizontal neighbors has Ecliptic seasonal snow. The returned
     * state is used only as a model source by BetterSnowRenderer; no world
     * block state is changed.
     *
     * Importantly, BetterSnowRenderer.canHaveGhostLayer() remains untouched,
     * so BetterGrassify's native geometry, surface, whitelist, and exclusion
     * checks still decide whether the model may be rendered at this position.
     */
    public static BlockState findCombinedSnowNeighbour(BlockAndTintGetter level, BlockPos selfPos) {
        if (level == null || selfPos == null || "OFF".equals(getBetterSnowMode())) {
            LAST_VIRTUAL_SNOW_TARGET.remove();
            return null;
        }

        if (isEclipticSeasonalSnow(level, selfPos.north())
                || isEclipticSeasonalSnow(level, selfPos.south())
                || isEclipticSeasonalSnow(level, selfPos.east())
                || isEclipticSeasonalSnow(level, selfPos.west())) {
            LAST_VIRTUAL_SNOW_TARGET.set(selfPos.immutable());
            return Blocks.SNOW.defaultBlockState();
        }

        LAST_VIRTUAL_SNOW_TARGET.remove();
        return null;
    }

    /**
     * Consumed by BetterSnowRenderer immediately before it emits a ghost layer.
     * This avoids repeating Ecliptic's seasonal-snow calculation just to decide
     * whether this particular turf overlay needs a tiny depth offset.
     */
    public static boolean consumeVirtualSnowTarget(BlockPos pos) {
        BlockPos target = LAST_VIRTUAL_SNOW_TARGET.get();
        LAST_VIRTUAL_SNOW_TARGET.remove();
        return target != null && target.equals(pos);
    }

    /**
     * Checks Ecliptic's normal seasonal-snow rules for one neighboring block.
     * Ecliptic's near-light visibility cutoff is bypassed only for this call.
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

        if (!bridgeQueryLogged) {
            bridgeQueryLogged = true;
            LOGGER.info("[Mod Compat] BetterGrassify 1.8.8 / Ecliptic Seasons 0.15.6.2 seasonal-snow bridge is active.");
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

            boolean snowy = Boolean.TRUE.equals(result);
            if (snowy && !seasonalSnowMatchLogged) {
                seasonalSnowMatchLogged = true;
                LOGGER.info("[Mod Compat] Ecliptic Seasons seasonal snow was recognized by BetterGrassify.");
            }
            return snowy;
        } catch (InvocationTargetException | IllegalAccessException | LinkageError | RuntimeException exception) {
            if (!eclipticInvocationWarningLogged) {
                eclipticInvocationWarningLogged = true;
                LOGGER.warn("[Mod Compat] Ecliptic Seasons could not evaluate seasonal snow for BetterGrassify; the affected Better Snow overlay is skipped.", exception);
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
     * Queried by the Ecliptic Seasons mixin. True only inside the reflective
     * ExtraModelManager.canSnowy call made above.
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
                    LOGGER.warn("[Mod Compat] Ecliptic Seasons 0.15.6.2 ExtraModelManager.canSnowy could not be resolved; BetterGrassify snow bridging is disabled.", exception);
                }
            } finally {
                eclipticLookupComplete = true;
            }

            return eclipticCanSnowy;
        }
    }

    private static boolean resolveBetterGrassifyConfig() {
        if (betterGrassifyLookupComplete) {
            return betterGrassifyConfigLoad != null;
        }

        synchronized (BetterGrassifyEclipticSnowCompat.class) {
            if (betterGrassifyLookupComplete) {
                return betterGrassifyConfigLoad != null;
            }

            try {
                Class<?> configClass = loadOptionalClass(
                        "dev.ultimatchamp.bettergrass.config.BetterGrassifyConfig"
                );
                betterGrassifyConfigLoad = configClass.getMethod("load");
                betterSnowField = configClass.getField("betterSnow");

                Class<?> betterSnowClass = betterSnowField.getType();
                betterSnowModeField = betterSnowClass.getField("betterSnowMode");
                snowLayersField = betterSnowClass.getField("snowLayers");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
                if (!betterGrassifyLookupWarningLogged) {
                    betterGrassifyLookupWarningLogged = true;
                    LOGGER.warn("[Mod Compat] BetterGrassify Reforged 1.8.8 Better Snow configuration could not be resolved.", exception);
                }
                betterGrassifyConfigLoad = null;
            } finally {
                betterGrassifyLookupComplete = true;
            }

            return betterGrassifyConfigLoad != null;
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
