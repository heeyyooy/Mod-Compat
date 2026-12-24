package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collection;

/**
 * Bridges BetterGrassify's virtual snow check to Ecliptic Seasons' seasonal
 * snow overlay without linking either optional mod at compile time.
 *
 * The normal Ecliptic Seasons canSnowy check is used so biome, season,
 * block eligibility and surface rules remain intact. Only its final
 * near-light visibility cutoff is bypassed, and only while this helper is
 * querying Ecliptic snow for BetterGrassify.
 */
public final class BetterGrassifyEclipticSnowCompat {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final ThreadLocal<Integer> LIGHT_CUTOFF_BYPASS_DEPTH =
            ThreadLocal.withInitial(() -> 0);

    private static volatile boolean eclipticLookupComplete;
    private static volatile Method eclipticCanSnowy;
    private static volatile boolean eclipticLookupWarningLogged;
    private static volatile boolean eclipticInvocationWarningLogged;

    private static volatile boolean betterGrassifyLookupComplete;
    private static volatile Method betterGrassifyConfigLoad;
    private static volatile Field betterSnowField;
    private static volatile Field betterSnowModeField;
    private static volatile Field snowLayersField;
    private static volatile boolean betterGrassifyLookupWarningLogged;
    private static volatile boolean betterGrassifyConfigWarningLogged;

    private BetterGrassifyEclipticSnowCompat() {
    }

    /**
     * Returns whether Ecliptic Seasons would cover this position with its
     * seasonal overlay if its near-glowing-block visibility rule were ignored.
     */
    public static boolean isEclipticSeasonalSnow(BlockAndTintGetter level, BlockPos pos) {
        if (level == null || pos == null || !ModList.get().isLoaded("eclipticseasons")) {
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
            logEclipticInvocationFailure(exception);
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
     * Queried by the Ecliptic Seasons mixin. The bypass is active only during
     * the reflective canSnowy call made above; ordinary Ecliptic rendering is
     * left unchanged.
     */
    public static boolean shouldBypassEclipticLightCutoff() {
        return LIGHT_CUTOFF_BYPASS_DEPTH.get() > 0;
    }

    /**
     * Returns the active BetterGrassify Better Snow mode, or OFF when Better
     * Snow is disabled or its configured snow layer is not enabled.
     */
    public static String getBetterSnowMode() {
        if (!resolveBetterGrassifyConfig()) {
            return "OFF";
        }

        try {
            Object config = betterGrassifyConfigLoad.invoke(null);
            Object betterSnow = betterSnowField.get(config);
            Object mode = betterSnowModeField.get(betterSnow);
            Object configuredLayers = snowLayersField.get(betterSnow);

            if (!(configuredLayers instanceof Collection<?> layers) || !layers.contains("snow") || mode == null) {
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

    private static Method resolveEclipticCanSnowy() {
        if (eclipticLookupComplete) {
            return eclipticCanSnowy;
        }

        synchronized (BetterGrassifyEclipticSnowCompat.class) {
            if (eclipticLookupComplete) {
                return eclipticCanSnowy;
            }

            try {
                if (ModList.get().isLoaded("eclipticseasons")) {
                    Class<?> manager = Class.forName(
                            "com.teamtea.eclipticseasons.client.core.ExtraModelManager",
                            false,
                            BetterGrassifyEclipticSnowCompat.class.getClassLoader()
                    );
                    eclipticCanSnowy = manager.getMethod(
                            "canSnowy",
                            BlockAndTintGetter.class,
                            BlockPos.class,
                            BlockState.class,
                            long.class,
                            BlockPos.MutableBlockPos.class
                    );
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
                if (!eclipticLookupWarningLogged) {
                    eclipticLookupWarningLogged = true;
                    LOGGER.warn("[Mod Compat] Ecliptic Seasons' seasonal snow API could not be resolved; BetterGrassify snow bridging is disabled.", exception);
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
                Class<?> configClass = Class.forName(
                        "dev.ultimatchamp.bettergrass.config.BetterGrassifyConfig",
                        false,
                        BetterGrassifyEclipticSnowCompat.class.getClassLoader()
                );
                betterGrassifyConfigLoad = configClass.getMethod("load");
                betterSnowField = configClass.getField("betterSnow");

                Class<?> betterSnowClass = betterSnowField.getType();
                betterSnowModeField = betterSnowClass.getField("betterSnowMode");
                snowLayersField = betterSnowClass.getField("snowLayers");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
                if (!betterGrassifyLookupWarningLogged) {
                    betterGrassifyLookupWarningLogged = true;
                    LOGGER.warn("[Mod Compat] BetterGrassify's Better Snow settings could not be resolved; Ecliptic Seasons snow bridging is disabled.", exception);
                }
                betterGrassifyConfigLoad = null;
            } finally {
                betterGrassifyLookupComplete = true;
            }

            return betterGrassifyConfigLoad != null;
        }
    }

    private static void logEclipticInvocationFailure(Throwable exception) {
        if (!eclipticInvocationWarningLogged) {
            eclipticInvocationWarningLogged = true;
            LOGGER.warn("[Mod Compat] Ecliptic Seasons could not evaluate seasonal snow for BetterGrassify; the affected snow overlay is skipped.", exception);
        }
    }
}
