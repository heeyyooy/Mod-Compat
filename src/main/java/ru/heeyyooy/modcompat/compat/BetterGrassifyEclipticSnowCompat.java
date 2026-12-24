package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;

/**
 * Reads BetterGrassify Reforged 1.8.8 settings, per-face model-data sprites,
 * and its own snow sprite. BetterGrassify remains an optional dependency.
 */
public final class BetterGrassifyEclipticSnowCompat {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static volatile Method configLoadMethod;
    private static volatile boolean configLookupComplete;
    private static volatile boolean configWarningLogged;

    private static volatile Method spriteCalculatorMethod;
    private static volatile boolean spriteLookupComplete;
    private static volatile boolean spriteWarningLogged;

    private static volatile Field modelDataPropertyField;
    private static volatile Method modelDataSpritesMethod;
    private static volatile boolean modelDataLookupComplete;
    private static volatile boolean modelDataWarningLogged;

    private static volatile boolean overlayActivationLogged;

    private BetterGrassifyEclipticSnowCompat() {
    }

    /**
     * Apply the bridge only when both mods are active and BetterGrassify's
     * grass and Better Snow features are enabled for grass blocks.
     */
    public static boolean shouldApplyBetterGrassifySnowSides(BlockState state) {
        if (state == null || !state.is(Blocks.GRASS_BLOCK)
                || !ModList.get().isLoaded("bettergrass")
                || !ModList.get().isLoaded("eclipticseasons")
                || !resolveConfigLoadMethod()) {
            return false;
        }

        try {
            Object config = configLoadMethod.invoke(null);
            if (config == null) {
                return false;
            }

            Object general = config.getClass().getField("general").get(config);
            Object betterSnow = config.getClass().getField("betterSnow").get(config);
            Object blocks = general.getClass().getField("blocks").get(general);

            Object betterGrassMode = general.getClass().getField("betterGrassMode").get(general);
            Object betterSnowMode = betterSnow.getClass().getField("betterSnowMode").get(betterSnow);
            Object grassBlocks = blocks.getClass().getField("grassBlocks").get(blocks);
            Object snowyGrass = blocks.getClass().getField("snowy").get(blocks);
            Object configuredLayers = betterSnow.getClass().getField("snowLayers").get(betterSnow);

            boolean enabled = betterGrassMode != null
                    && !"OFF".equals(betterGrassMode.toString())
                    && betterSnowMode != null
                    && !"OFF".equals(betterSnowMode.toString())
                    && Boolean.TRUE.equals(grassBlocks)
                    && Boolean.TRUE.equals(snowyGrass)
                    && configuredLayers instanceof Collection<?> layers
                    && layers.contains("snow");

            if (enabled && !overlayActivationLogged) {
                overlayActivationLogged = true;
                LOGGER.info("[Mod Compat] Ecliptic seasonal grass snow is using BetterGrassify's side sprites.");
            }
            return enabled;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            if (!configWarningLogged) {
                configWarningLogged = true;
                LOGGER.warn("[Mod Compat] Could not read BetterGrassify Reforged 1.8.8 settings; its Ecliptic side overlay is disabled.", exception);
            }
            return false;
        }
    }

    /**
     * Prefer the exact directional sprite BetterGrassify already calculated
     * for this block in ModelData. Fall back to BetterGrassify's snow sprite
     * for Ecliptic-only seasonal snow that has no BetterGrassify model data.
     */
    public static TextureAtlasSprite getBetterGrassifySnowSprite(ModelData modelData, Direction face) {
        TextureAtlasSprite snowSprite = getBetterGrassifySnowSprite();
        if (snowSprite == null || modelData == null || face == null || !resolveModelDataAccess()) {
            return snowSprite;
        }

        try {
            @SuppressWarnings({"rawtypes", "unchecked"})
            ModelProperty<Object> property = (ModelProperty) modelDataPropertyField.get(null);
            Object betterGrassifyData = modelData.get(property);
            if (betterGrassifyData != null) {
                Object value = modelDataSpritesMethod.invoke(betterGrassifyData);
                if (value instanceof TextureAtlasSprite[] sprites) {
                    int index = face.get2DDataValue();
                    if (index >= 0 && index < sprites.length && sprites[index] == snowSprite) {
                        return sprites[index];
                    }
                }
            }
        } catch (IllegalAccessException | InvocationTargetException | LinkageError | RuntimeException exception) {
            if (!modelDataWarningLogged) {
                modelDataWarningLogged = true;
                LOGGER.warn("[Mod Compat] Could not read BetterGrassify's per-face snow sprites; using its snow sprite fallback.", exception);
            }
        }

        return snowSprite;
    }

    /**
     * BetterGrassify 1.8.8 uses SpriteCalculator.calculateSprite on the snow
     * layer's UP face for its snow-side retexturing.
     */
    public static TextureAtlasSprite getBetterGrassifySnowSprite() {
        if (resolveSpriteCalculatorMethod()) {
            try {
                Object sprite = spriteCalculatorMethod.invoke(
                        null,
                        Blocks.SNOW.defaultBlockState(),
                        Direction.UP,
                        RandomSource.create()
                );
                if (sprite instanceof TextureAtlasSprite texture) {
                    return texture;
                }
            } catch (InvocationTargetException | IllegalAccessException | LinkageError | RuntimeException exception) {
                if (!spriteWarningLogged) {
                    spriteWarningLogged = true;
                    LOGGER.warn("[Mod Compat] BetterGrassify's SpriteCalculator failed; trying the vanilla snow model as a fallback.", exception);
                }
            }
        }

        return getVanillaSnowTopSprite();
    }

    private static TextureAtlasSprite getVanillaSnowTopSprite() {
        try {
            BlockState snow = Blocks.SNOW.defaultBlockState();
            List<BakedQuad> quads = Minecraft.getInstance()
                    .getBlockRenderer()
                    .getBlockModelShaper()
                    .getBlockModel(snow)
                    .getQuads(snow, Direction.UP, RandomSource.create(), ModelData.EMPTY, null);

            if (!quads.isEmpty()) {
                return quads.getFirst().getSprite();
            }
        } catch (LinkageError | RuntimeException exception) {
            if (!spriteWarningLogged) {
                spriteWarningLogged = true;
                LOGGER.warn("[Mod Compat] Could not retrieve the vanilla snow top sprite for Ecliptic's snowy grass model.", exception);
            }
        }
        return null;
    }

    private static boolean resolveConfigLoadMethod() {
        if (configLookupComplete) {
            return configLoadMethod != null;
        }

        synchronized (BetterGrassifyEclipticSnowCompat.class) {
            if (configLookupComplete) {
                return configLoadMethod != null;
            }

            try {
                Class<?> configClass = loadOptionalClass(
                        "dev.ultimatchamp.bettergrass.config.BetterGrassifyConfig"
                );
                configLoadMethod = configClass.getMethod("load");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
                if (!configWarningLogged) {
                    configWarningLogged = true;
                    LOGGER.warn("[Mod Compat] BetterGrassify Reforged 1.8.8 config API could not be resolved.", exception);
                }
            } finally {
                configLookupComplete = true;
            }
            return configLoadMethod != null;
        }
    }

    private static boolean resolveSpriteCalculatorMethod() {
        if (spriteLookupComplete) {
            return spriteCalculatorMethod != null;
        }

        synchronized (BetterGrassifyEclipticSnowCompat.class) {
            if (spriteLookupComplete) {
                return spriteCalculatorMethod != null;
            }

            try {
                Class<?> calculator = loadOptionalClass(
                        "dev.ultimatchamp.bettergrass.util.SpriteCalculator"
                );
                spriteCalculatorMethod = calculator.getMethod(
                        "calculateSprite",
                        BlockState.class,
                        Direction.class,
                        RandomSource.class
                );
            } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
                if (!spriteWarningLogged) {
                    spriteWarningLogged = true;
                    LOGGER.warn("[Mod Compat] BetterGrassify Reforged 1.8.8 SpriteCalculator could not be resolved; using the vanilla snow model.", exception);
                }
            } finally {
                spriteLookupComplete = true;
            }
            return spriteCalculatorMethod != null;
        }
    }

    private static boolean resolveModelDataAccess() {
        if (modelDataLookupComplete) {
            return modelDataPropertyField != null && modelDataSpritesMethod != null;
        }

        synchronized (BetterGrassifyEclipticSnowCompat.class) {
            if (modelDataLookupComplete) {
                return modelDataPropertyField != null && modelDataSpritesMethod != null;
            }

            try {
                Class<?> modelDataClass = loadOptionalClass(
                        "dev.ultimatchamp.bettergrass.model.BetterGrassifyModelData"
                );
                modelDataPropertyField = modelDataClass.getField("PROPERTY");
                modelDataSpritesMethod = modelDataClass.getMethod("sprites");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
                if (!modelDataWarningLogged) {
                    modelDataWarningLogged = true;
                    LOGGER.warn("[Mod Compat] BetterGrassify's per-face ModelData API could not be resolved; using its snow sprite fallback.", exception);
                }
            } finally {
                modelDataLookupComplete = true;
            }
            return modelDataPropertyField != null && modelDataSpritesMethod != null;
        }
    }

    private static Class<?> loadOptionalClass(String name) throws ClassNotFoundException {
        ClassLoader contextLoader = Thread.currentThread().getContextClassLoader();
        ClassLoader ownLoader = BetterGrassifyEclipticSnowCompat.class.getClassLoader();

        if (contextLoader != null) {
            try {
                return Class.forName(name, false, contextLoader);
            } catch (ClassNotFoundException ignored) {
                // Try Mod Compat's class loader below.
            }
        }

        if (ownLoader != null && ownLoader != contextLoader) {
            return Class.forName(name, false, ownLoader);
        }

        return Class.forName(name);
    }
}
