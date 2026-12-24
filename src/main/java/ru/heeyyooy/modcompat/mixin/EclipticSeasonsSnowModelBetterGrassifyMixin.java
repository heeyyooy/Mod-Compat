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
 * Adds BetterGrassify's actual snow texture directly to Ecliptic's seasonal
 * snowy-grass model, rather than waiting for BetterGrassify's separate ghost
 * snow renderer to recognize a real neighboring snow block.
 */
@Pseudo
@Mixin(targets = "com.teamtea.eclipticseasons.client.render.SnowRenderer", remap = false)
public abstract class EclipticSeasonsSnowModelBetterGrassifyMixin {
    @ModifyArg(
            method = "renderSnowyBlock(Lnet/minecraft/client/resources/model/BakedModel;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;Lnet/minecraft/util/RandomSource;JLnet/minecraft/client/renderer/RenderType;Lnet/neoforged/neoforge/client/model/data/ModelData;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;JILnet/neoforged/neoforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)V",
                    remap = true
            ),
            index = 1,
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
