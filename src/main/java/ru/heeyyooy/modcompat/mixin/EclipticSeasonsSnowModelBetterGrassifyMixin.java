package ru.heeyyooy.modcompat.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import ru.heeyyooy.modcompat.compat.BetterGrassifyEclipticSnowCompat;
import ru.heeyyooy.modcompat.compat.EclipticGrassSnowSideModel;

/**
 * Applies BetterGrassify's snow-side texture to Ecliptic's seasonal grass
 * model at both renderer hand-off points in Ecliptic 0.15.6.2.
 */
@Pseudo
@Mixin(targets = "com.teamtea.eclipticseasons.client.render.SnowRenderer", remap = false)
public abstract class EclipticSeasonsSnowModelBetterGrassifyMixin {
    private static final String RENDER_SNOWY_BLOCK =
            "renderSnowyBlock(Lnet/minecraft/client/resources/model/BakedModel;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;Lnet/minecraft/util/RandomSource;JLnet/minecraft/client/renderer/RenderType;Lnet/neoforged/neoforge/client/model/data/ModelData;)V";

    @ModifyArg(
            method = RENDER_SNOWY_BLOCK,
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/teamtea/eclipticseasons/compat/fabric_renderer_indigo/FabricRender;render(Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/client/resources/model/BakedModel;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/neoforged/neoforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)Z",
                    remap = false
            ),
            index = 3,
            remap = false,
            require = 1
    )
    private static BakedModel modcompat$addBetterGrassifySnowSidesToIndigo(
            BakedModel originalModel,
            @Local(argsOnly = true) BlockState state
    ) {
        return modcompat$wrapSeasonalGrassModel(originalModel, state);
    }

    @ModifyArg(
            method = RENDER_SNOWY_BLOCK,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;JILnet/neoforged/api/distmarker/Dist;Lnet/neoforged/neoforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)V",
                    remap = false
            ),
            index = 1,
            remap = false,
            require = 1
    )
    private static BakedModel modcompat$addBetterGrassifySnowSidesToVanilla(
            BakedModel originalModel,
            @Local(argsOnly = true) BlockState state
    ) {
        return modcompat$wrapSeasonalGrassModel(originalModel, state);
    }

    private static BakedModel modcompat$wrapSeasonalGrassModel(BakedModel originalModel, BlockState state) {
        if (state == null || !state.is(Blocks.GRASS_BLOCK)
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
