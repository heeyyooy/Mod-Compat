package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Bridges Dynamic Surroundings' seasonal-information interface to the public
 * Ecliptic Seasons API without making either mod a hard compile-time dependency.
 */
public final class DynamicSurroundingsEclipticSeasonsAdapter {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String DS_SEASONAL_INFORMATION =
            "org.orecruncher.dsurround.lib.seasons.ISeasonalInformation";
    private static final String DS_CONTAINER_MANAGER =
            "org.orecruncher.dsurround.lib.di.ContainerManager";
    private static final String ECLIPTIC_API =
            "com.teamtea.eclipticseasons.api.EclipticSeasonsApi";
    private static final String ECLIPTIC_UTIL =
            "com.teamtea.eclipticseasons.api.util.EclipticUtil";
    private static final AtomicBoolean API_FAILURE_LOGGED = new AtomicBoolean();

    private DynamicSurroundingsEclipticSeasonsAdapter() {
    }

    /**
     * Uses Ecliptic Seasons when present, otherwise delegates to Dynamic
     * Surroundings' normal dependency-injection container.
     */
    public static Object resolveProvider(Class<?> originalProviderType) {
        if (!ModList.get().isLoaded("eclipticseasons")) {
            return resolveOriginalProvider(originalProviderType);
        }

        try {
            ClassLoader dsClassLoader = originalProviderType.getClassLoader();
            Class<?> seasonalInformation = Class.forName(
                    DS_SEASONAL_INFORMATION, false, dsClassLoader);
            Handler handler = new Handler(DynamicSurroundingsEclipticSeasonsAdapter.class.getClassLoader());
            Object provider = Proxy.newProxyInstance(
                    seasonalInformation.getClassLoader(),
                    new Class<?>[]{seasonalInformation},
                    handler);

            LOGGER.info("[Mod Compat] Dynamic Surroundings seasonal provider: Ecliptic Seasons API");
            return provider;
        } catch (ReflectiveOperationException | LinkageError | SecurityException exception) {
            LOGGER.error("[Mod Compat] Could not initialize the Ecliptic Seasons provider for Dynamic Surroundings; "
                    + "falling back to its original provider", exception);
            return resolveOriginalProvider(originalProviderType);
        }
    }

    private static Object resolveOriginalProvider(Class<?> providerType) {
        try {
            Class<?> containerManager = Class.forName(
                    DS_CONTAINER_MANAGER, true, providerType.getClassLoader());
            Method resolve = containerManager.getMethod("resolve", Class.class);
            return resolve.invoke(null, providerType);
        } catch (InvocationTargetException exception) {
            throw new IllegalStateException("Dynamic Surroundings could not resolve its seasonal provider",
                    exception.getCause());
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not call Dynamic Surroundings' provider resolver", exception);
        }
    }

    private static void logApiFailure(String operation, Throwable exception) {
        if (API_FAILURE_LOGGED.compareAndSet(false, true)) {
            LOGGER.error("[Mod Compat] Ecliptic Seasons API call failed while Dynamic Surroundings requested {}. "
                    + "Vanilla biome data will be used as a fallback for affected values.", operation, exception);
        }
    }

    private static final class Handler implements InvocationHandler {
        private final Class<?> apiClass;
        private final Method getApiInstance;
        private volatile Object api;
        private final Method getSeason;
        private final Method getSubSeason;
        private final Method isSeasonEnabled;
        private final Method getPrecipitationAt;
        private final Method isRainOrSnowAt;
        private final Method isRainAt;
        private final Method isSnowAt;
        private final Method getTemperatureFloat;

        private Handler(ClassLoader eclipticClassLoader) throws ReflectiveOperationException {
            this.apiClass = Class.forName(ECLIPTIC_API, false, eclipticClassLoader);
            this.getApiInstance = apiClass.getMethod("getInstance");
            this.getSeason = apiClass.getMethod("getSeason", Level.class);
            this.getSubSeason = apiClass.getMethod("getSubSeason", Level.class);
            this.isSeasonEnabled = apiClass.getMethod("isSeasonEnabled", Level.class);
            this.getPrecipitationAt = apiClass.getMethod("getPrecipitationAt", Level.class, BlockPos.class);
            this.isRainOrSnowAt = apiClass.getMethod("isRainOrSnowAt", Level.class, BlockPos.class);
            this.isRainAt = apiClass.getMethod("isRainAt", Level.class, BlockPos.class);
            this.isSnowAt = apiClass.getMethod("isSnowAt", Level.class, BlockPos.class);

            Class<?> utilClass = Class.forName(ECLIPTIC_UTIL, false, eclipticClassLoader);
            this.getTemperatureFloat = utilClass.getMethod(
                    "getTemperatureFloat", Level.class, Biome.class, BlockPos.class);
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] arguments) throws Throwable {
            String name = method.getName();
            Object[] args = arguments == null ? new Object[0] : arguments;

            return switch (name) {
                case "toString" -> "Dynamic Surroundings seasonal provider [Ecliptic Seasons]";
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "getProviderName" -> "Ecliptic Seasons";
                case "level" -> currentLevel();
                case "hasSeasons" -> hasSeasons();
                case "getCurrentSeason" -> currentSeason(false);
                case "getCurrentSeasonTranslated" -> currentSeason(true);
                case "isSpring" -> currentSeasonIs("SPRING");
                case "isSummer" -> currentSeasonIs("SUMMER");
                case "isAutumn" -> currentSeasonIs("AUTUMN");
                case "isWinter" -> currentSeasonIs("WINTER");
                case "isEarly" -> currentSubSeasonStartsWith("EARLY_");
                case "isMiddle" -> currentSubSeasonStartsWith("MID_");
                case "isLate" -> currentSubSeasonStartsWith("LATE_");
                case "getTemperature" -> seasonalTemperature((BlockPos) args[0]);
                case "getPrecipitationAt" -> precipitationAt((BlockPos) args[0]);
                case "hasPrecipitationAt" -> hasPrecipitationAt((BlockPos) args[0]);
                case "getPrecipitationHeight" -> precipitationHeight((BlockPos) args[0]);
                case "getActivePrecipitation" -> activePrecipitation((BlockPos) args[0]);
                default -> {
                    if (method.isDefault()) {
                        yield InvocationHandler.invokeDefault(proxy, method, args);
                    }
                    throw new UnsupportedOperationException(
                            "Unsupported Dynamic Surroundings seasonal API method: " + method);
                }
            };
        }

        private ClientLevel currentLevel() {
            return Minecraft.getInstance().level;
        }

        private boolean hasSeasons() {
            ClientLevel level = currentLevel();
            if (level == null) {
                return false;
            }
            try {
                return Boolean.TRUE.equals(invokeApi(isSeasonEnabled, level));
            } catch (Throwable exception) {
                logApiFailure("season availability", exception);
                return false;
            }
        }

        private Optional<Component> currentSeason(boolean translated) {
            ClientLevel level = currentLevel();
            if (level == null) {
                return Optional.empty();
            }

            try {
                Object subSeason = invokeApi(getSubSeason, level);
                if (subSeason == null || "NONE".equals(enumName(subSeason))) {
                    return Optional.empty();
                }

                if (!translated) {
                    return Optional.of(Component.literal(enumName(subSeason)));
                }

                try {
                    Method getTranslation = subSeason.getClass().getMethod("getTranslation");
                    Object translatedComponent = getTranslation.invoke(subSeason);
                    if (translatedComponent instanceof Component component) {
                        return Optional.of(component);
                    }
                } catch (ReflectiveOperationException exception) {
                    logApiFailure("the translated season name", exception);
                }

                return Optional.of(Component.literal(enumName(subSeason)));
            } catch (Throwable exception) {
                logApiFailure("the current season name", exception);
                return Optional.empty();
            }
        }

        private boolean currentSeasonIs(String expectedSeason) {
            ClientLevel level = currentLevel();
            if (level == null) {
                return false;
            }
            try {
                Object season = invokeApi(getSeason, level);
                return season != null && expectedSeason.equals(enumName(season));
            } catch (Throwable exception) {
                logApiFailure("the current season", exception);
                return false;
            }
        }

        private boolean currentSubSeasonStartsWith(String prefix) {
            ClientLevel level = currentLevel();
            if (level == null) {
                return false;
            }
            try {
                Object subSeason = invokeApi(getSubSeason, level);
                return subSeason != null && enumName(subSeason).startsWith(prefix);
            } catch (Throwable exception) {
                logApiFailure("the current season phase", exception);
                return false;
            }
        }

        private float seasonalTemperature(BlockPos pos) {
            ClientLevel level = currentLevel();
            if (level == null || pos == null) {
                return 0.8F;
            }

            try {
                Biome biome = level.getBiome(pos).value();
                Object value = getTemperatureFloat.invoke(null, level, biome, pos);
                return ((Number) value).floatValue();
            } catch (InvocationTargetException exception) {
                logApiFailure("seasonal biome temperature", exception.getCause());
                return level.getBiome(pos).value().getTemperature(pos);
            } catch (ReflectiveOperationException | ClassCastException exception) {
                logApiFailure("seasonal biome temperature", exception);
                return level.getBiome(pos).value().getTemperature(pos);
            }
        }

        private Biome.Precipitation precipitationAt(BlockPos pos) {
            ClientLevel level = currentLevel();
            if (level == null || pos == null) {
                return Biome.Precipitation.NONE;
            }

            try {
                Object precipitation = invokeApi(getPrecipitationAt, level, pos);
                return precipitation instanceof Biome.Precipitation value
                        ? value
                        : Biome.Precipitation.NONE;
            } catch (Throwable exception) {
                logApiFailure("seasonal precipitation type", exception);
                return vanillaPrecipitation(level, pos);
            }
        }

        private boolean hasPrecipitationAt(BlockPos pos) {
            ClientLevel level = currentLevel();
            if (level == null || pos == null) {
                return false;
            }

            // Dynamic Surroundings uses this to ask whether the biome can
            // precipitate, not whether weather is falling at this exact moment.
            return precipitationAt(pos) != Biome.Precipitation.NONE;
        }

        private int precipitationHeight(BlockPos pos) {
            ClientLevel level = currentLevel();
            return level == null || pos == null
                    ? 0
                    : level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
        }

        private Biome.Precipitation activePrecipitation(BlockPos pos) {
            ClientLevel level = currentLevel();
            if (level == null || pos == null) {
                return Biome.Precipitation.NONE;
            }

            try {
                // These API checks report active local weather and its actual
                // precipitation kind, including regional weather effects.
                if (!Boolean.TRUE.equals(invokeApi(isRainOrSnowAt, level, pos))
                        || precipitationHeight(pos) > pos.getY()) {
                    return Biome.Precipitation.NONE;
                }
                if (Boolean.TRUE.equals(invokeApi(isSnowAt, level, pos))) {
                    return Biome.Precipitation.SNOW;
                }
                if (Boolean.TRUE.equals(invokeApi(isRainAt, level, pos))) {
                    return Biome.Precipitation.RAIN;
                }
                return precipitationAt(pos);
            } catch (Throwable exception) {
                logApiFailure("active seasonal precipitation", exception);
                return vanillaActivePrecipitation(level, pos);
            }
        }

        private Object invokeApi(Method method, Object... arguments) throws Throwable {
            try {
                return method.invoke(apiInstance(), arguments);
            } catch (InvocationTargetException exception) {
                throw exception.getCause();
            }
        }

        private Object apiInstance() throws Throwable {
            Object current = api;
            if (current != null) {
                return current;
            }

            try {
                Object initialized = getApiInstance.invoke(null);
                if (initialized == null) {
                    throw new IllegalStateException("Ecliptic Seasons API is not initialized yet");
                }
                api = initialized;
                return initialized;
            } catch (InvocationTargetException exception) {
                throw exception.getCause();
            }
        }

        private static Biome.Precipitation vanillaPrecipitation(ClientLevel level, BlockPos pos) {
            return level.getBiome(pos).value().getPrecipitationAt(pos);
        }

        private Biome.Precipitation vanillaActivePrecipitation(ClientLevel level, BlockPos pos) {
            if (!level.isRaining()) {
                return Biome.Precipitation.NONE;
            }

            Biome.Precipitation precipitation = vanillaPrecipitation(level, pos);
            if (precipitation == Biome.Precipitation.NONE || precipitationHeight(pos) > pos.getY()) {
                return Biome.Precipitation.NONE;
            }
            return level.getBiome(pos).value().getTemperature(pos) < 0.15F
                    ? Biome.Precipitation.SNOW
                    : Biome.Precipitation.RAIN;
        }

        private static String enumName(Object value) {
            return value instanceof Enum<?> enumValue ? enumValue.name() : value.toString();
        }
    }
}
