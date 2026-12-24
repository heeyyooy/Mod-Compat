package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
 * Connects BetterGrassify's Better Snow renderer to Ecliptic Seasons'
 * virtual seasonal snow without changing world block states.
 */
public final class BetterGrassifyEclipticSnowCompat {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final ThreadLocal<Integer> LIGHT_CUTOFF_BYPASS_DEPTH =
            ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<SeasonalCandidate> LAST_SEASONAL_CANDIDATE =
            new ThreadLocal<>();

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

    private static volatile Method canHaveGhostLayer;
    private static volatile Method isWhitelistOn;
    private static volatile Method isBlockWhitelisted;
    private static volatile Method isTagWhitelisted;
    private static volatile Method isBlockExcluded;
    private static volatile Method isTagExcluded;
    private static volatile boolean betterGrassifyPredicatesLookupComplete;
    private static volatile boolean betterGrassifyPredicatesWarningLogged;

    private static volatile boolean bridgeQueryLogged;
    private static volatile boolean seasonalSnowMatchLogged;
    private static volatile boolean rendererOverrideLogged;
    private static volatile boolean rendererPassLogged;
    private static volatile boolean rendererRejectLogged;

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
     * Returns a virtual vanilla snow-layer state when at least one adjacent
     * block has Ecliptic seasonal snow. The candidate is remembered for the
     * immediately following BetterSnowRenderer surface-eligibility check.
     */
    public static BlockState findCombinedSnowNeighbour(BlockAndTintGetter level, BlockPos selfPos) {
        if (level == null || selfPos == null) {
            LAST_SEASONAL_CANDIDATE.remove();
            return null;
        }

        if ("OFF".equals(getBetterSnowMode())) {
            clearCandidate(level, selfPos);
            return null;
        }

        BlockPos[] positions = {
                selfPos.north(),
                selfPos.south(),
                selfPos.east(),
                selfPos.west()
        };

        for (BlockPos neighbor : positions) {
            if (isEclipticSeasonalSnow(level, neighbor)) {
                LAST_SEASONAL_CANDIDATE.set(new SeasonalCandidate(level, selfPos.asLong()));
                return Blocks.SNOW.defaultBlockState();
            }
        }

        clearCandidate(level, selfPos);
        return null;
    }

    /**
     * Replaces the renderer's canHaveGhostLayer gate. BetterGrassify's native
     * gate is always tried first. If it rejects only because of its generic
     * shape restriction, a surface with adjacent Ecliptic snow may pass,
     * provided support and all user-defined whitelist/exclusion rules pass.
     */
    public static boolean allowRendererGhostLayer(BlockAndTintGetter level, BlockPos pos) {
        boolean seasonalCandidate = consumeCandidate(level, pos);

        if (level == null || pos == null || !resolveBetterGrassifyRendererPredicates()) {
            return false;
        }
        Method nativeCheck = canHaveGhostLayer;
        if (nativeCheck == null) {
            return false;
        }

        boolean nativeAllowed;
        try {
            nativeAllowed = Boolean.TRUE.equals(nativeCheck.invoke(null, level, pos));
        } catch (InvocationTargetException | IllegalAccessException | LinkageError | RuntimeException exception) {
            logPredicateFailure(exception);
            return false;
        }

        if (nativeAllowed) {
            if (seasonalCandidate && !rendererPassLogged) {
                rendererPassLogged = true;
                BlockState target = level.getBlockState(pos);
                LOGGER.info(
                        "[Mod Compat] BetterSnowRenderer passed native surface eligibility for Ecliptic-backed ghost snow on {} at {}.",
                        net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(target.getBlock()),
                        pos.toShortString()
                );
            }
            consumeCandidate(level, pos);
            return true;
        }

        // canHaveGhostLayer() is also used by BetterGrassify's baked-model
        // path, where the queried position can be air. This redirect runs only
        // from BetterSnowRenderer, but we still validate the actual render target.
        BlockState target = level.getBlockState(pos);
        if (target.isAir() || target.is(Blocks.WATER) || target.hasBlockEntity()) {
            logRendererReject("invalid target state", target, pos);
            consumeCandidate(level, pos);
            return false;
        }

        if (!seasonalCandidate) {
            seasonalCandidate = consumeCandidate(level, pos);
        }
        if (!seasonalCandidate) {
            seasonalCandidate = hasSeasonalSnowNeighbor(level, pos);
        }
        if (!seasonalCandidate) {
            logRendererReject("no adjacent Ecliptic seasonal snow", target, pos);
            return false;
        }

        BlockPos belowPos = pos.below();
        BlockState below = level.getBlockState(belowPos);
        if (!below.isFaceSturdy(level, belowPos, Direction.UP)) {
            logRendererReject("support block has no sturdy upper face", target, pos);
            return false;
        }

        if (!resolveBetterGrassifyPredicates()) {
            logRendererReject("BetterGrassify whitelist/exclusion predicates unavailable", target, pos);
            return false;
        }

        try {
            boolean whitelistEnabled = invokeNoArgPredicate(isWhitelistOn);
            if (whitelistEnabled) {
                boolean whitelisted = invokePredicate(isBlockWhitelisted, target)
                        || invokePredicate(isTagWhitelisted, target);
                if (!whitelisted) {
                    logRendererReject("user whitelist does not include target", target, pos);
                    return false;
                }
            } else {
                boolean excluded = invokePredicate(isBlockExcluded, target)
                        || invokePredicate(isTagExcluded, target);
                if (excluded) {
                    logRendererReject("target is excluded by BetterGrassify", target, pos);
                    return false;
                }
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            logPredicateFailure(exception);
            return false;
        }

        if (!rendererOverrideLogged) {
            rendererOverrideLogged = true;
            LOGGER.info(
                    "[Mod Compat] BetterSnowRenderer allowed Ecliptic-backed ghost snow on {} at {} after the native shape gate rejected it.",
                    net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(target.getBlock()),
                    pos.toShortString()
            );
        }
        return true;
    }

    private static boolean hasSeasonalSnowNeighbor(BlockAndTintGetter level, BlockPos pos) {
        return isEclipticSeasonalSnow(level, pos.north())
                || isEclipticSeasonalSnow(level, pos.south())
                || isEclipticSeasonalSnow(level, pos.east())
                || isEclipticSeasonalSnow(level, pos.west());
    }

    private static void clearCandidate(BlockAndTintGetter level, BlockPos pos) {
        SeasonalCandidate candidate = LAST_SEASONAL_CANDIDATE.get();
        if (candidate != null && candidate.level == level && candidate.position == pos.asLong()) {
            LAST_SEASONAL_CANDIDATE.remove();
        }
    }

    private static boolean consumeCandidate(BlockAndTintGetter level, BlockPos pos) {
        SeasonalCandidate candidate = LAST_SEASONAL_CANDIDATE.get();
        LAST_SEASONAL_CANDIDATE.remove();
        return candidate != null && candidate.level == level && candidate.position == pos.asLong();
    }

    private static void logRendererReject(String reason, BlockState target, BlockPos pos) {
        if (!rendererRejectLogged) {
            rendererRejectLogged = true;
            LOGGER.warn(
                    "[Mod Compat] BetterSnowRenderer did not add Ecliptic-backed ghost snow at {} ({}): {}.",
                    pos.toShortString(),
                    net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(target.getBlock()),
                    reason
            );
        }
    }

    private static void logPredicateFailure(Throwable exception) {
        if (!betterGrassifyPredicatesWarningLogged) {
            betterGrassifyPredicatesWarningLogged = true;
            LOGGER.warn("[Mod Compat] Could not evaluate BetterGrassify's original ghost-layer eligibility rules.", exception);
        }
    }

    private static boolean invokeNoArgPredicate(Method method) throws ReflectiveOperationException {
        return Boolean.TRUE.equals(method.invoke(null));
    }

    private static boolean invokePredicate(Method method, Object state) throws ReflectiveOperationException {
        return Boolean.TRUE.equals(method.invoke(null, state));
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

    private static boolean resolveBetterGrassifyRendererPredicates() {
        if (betterGrassifyPredicatesLookupComplete) {
            return canHaveGhostLayer != null;
        }

        synchronized (BetterGrassifyEclipticSnowCompat.class) {
            if (betterGrassifyPredicatesLookupComplete) {
                return canHaveGhostLayer != null;
            }

            try {
                Class<?> utils = loadOptionalClass(
                        "dev.ultimatchamp.bettergrass.util.BetterSnowUtils"
                );
                Class<?> predicates = loadOptionalClass(
                        "dev.ultimatchamp.bettergrass.util.BetterSnowPredicateUtils"
                );

                canHaveGhostLayer = utils.getMethod(
                        "canHaveGhostLayer",
                        BlockAndTintGetter.class,
                        BlockPos.class
                );
                isWhitelistOn = predicates.getMethod("isWhitelistOn");
                isBlockWhitelisted = predicates.getMethod("isBlockWhitelisted", BlockState.class);
                isTagWhitelisted = predicates.getMethod("isTagWhitelisted", BlockState.class);
                isBlockExcluded = predicates.getMethod("isBlockExcluded", BlockState.class);
                isTagExcluded = predicates.getMethod("isTagExcluded", BlockState.class);
            } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
                if (!betterGrassifyPredicatesWarningLogged) {
                    betterGrassifyPredicatesWarningLogged = true;
                    LOGGER.warn("[Mod Compat] BetterGrassify 1.8.8 renderer eligibility API could not be resolved.", exception);
                }
                canHaveGhostLayer = null;
            } finally {
                betterGrassifyPredicatesLookupComplete = true;
            }

            return canHaveGhostLayer != null;
        }
    }

    private static boolean resolveBetterGrassifyPredicates() {
        return resolveBetterGrassifyRendererPredicates()
                && isWhitelistOn != null
                && isBlockWhitelisted != null
                && isTagWhitelisted != null
                && isBlockExcluded != null
                && isTagExcluded != null;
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

    private record SeasonalCandidate(BlockAndTintGetter level, long position) {
    }
}
