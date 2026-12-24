package ru.heeyyooy.modcompat.mixin;

import com.mojang.logging.LogUtils;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.BetterGrassifyEclipticSnowCompat;
import ru.heeyyooy.modcompat.compat.EclipticGrassSnowSideModel;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Replaces the horizontal face textures on Ecliptic's selected seasonal
 * snowy-grass model before the renderer receives or caches that model.
 */
@Pseudo
@Mixin(targets = "com.teamtea.eclipticseasons.client.core.ExtraModelManager", remap = false)
public abstract class EclipticSeasonsSnowModelBetterGrassifyMixin {
    private static final Logger MODCOMPAT_LOGGER = LogUtils.getLogger();
    private static final AtomicBoolean MODCOMPAT_REPLACEMENT_LOGGED = new AtomicBoolean();

    @Inject(
            method = "getSnowyModel(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;II)Lnet/minecraft/client/resources/model/BakedModel;",
            at = @At("RETURN"),
            cancellable = true,
            remap = false,
            require = 1
    )
    private static void modcompat$addBetterGrassifySnowSides(
            BlockState state,
            BlockState snowState,
            int flag,
            int offset,
            CallbackInfoReturnable<BakedModel> cir
    ) {
        if (state == null || !state.is(Blocks.GRASS_BLOCK)) {
            return;
        }

        BakedModel seasonalModel = cir.getReturnValue();
        if (seasonalModel == null
                || !BetterGrassifyEclipticSnowCompat.shouldApplyBetterGrassifySnowSides(state)) {
            return;
        }

        TextureAtlasSprite snowSprite = BetterGrassifyEclipticSnowCompat.getBetterGrassifySnowSprite();
        if (snowSprite == null) {
            return;
        }

        cir.setReturnValue(new EclipticGrassSnowSideModel(seasonalModel, snowSprite));
        if (MODCOMPAT_REPLACEMENT_LOGGED.compareAndSet(false, true)) {
            MODCOMPAT_LOGGER.info("[Mod Compat] Wrapped Ecliptic's cached seasonal grass snow model with BetterGrassify side snow.");
        }
    }
}
