package ru.heeyyooy.modcompat.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ru.heeyyooy.modcompat.compat.BetterGrassifyEclipticSnowCompat;
import ru.heeyyooy.modcompat.compat.EclipticGrassSnowSideModel;

/**
 * Adds BetterGrassify's snow-side overlay before Ecliptic chooses its renderer.
 * This covers both its Indigo renderer path and the vanilla ModelBlockRenderer path.
 */
@Pseudo
@Mixin(targets = "com.teamtea.eclipticseasons.client.render.SnowRenderer", remap = false)
public abstract class EclipticSeasonsSnowModelBetterGrassifyMixin {
    @ModifyVariable(
            method = "renderSnowyBlock(Lnet/minecraft/client/resources/model/BakedModel;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;Lnet/minecraft/util/RandomSource;JLnet/minecraft/client/renderer/RenderType;Lnet/neoforged/neoforge/client/model/data/ModelData;)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            remap = false,
            require = 1
    )
    private static BakedModel modcompat$addBetterGrassifySnowSides(
            BakedModel originalModel,
            @Local(argsOnly = true) BlockState state
    ) {
        if (!state.is(Blocks.GRASS_BLOCK)
                || !BetterGrassifyEclipticSnowCompat.shouldApplyBetterGrassifySnowSides(state)) {
            return originalModel;
        }

        TextureAtlasSprite snowSprite = BetterGrassifyEclipticSnowCompat.getBetterGrassifySnowSprite();
        if (snowSprite == null) {
            return originalModel;
        }

        return new EclipticGrassSnowSideModel(originalModel, snowSprite);
    }
}
