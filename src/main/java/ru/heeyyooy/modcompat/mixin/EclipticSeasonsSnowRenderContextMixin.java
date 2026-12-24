package ru.heeyyooy.modcompat.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.BetterGrassifyEclipticSnowCompat;

/**
 * Exposes Ecliptic's current block position to BetterGrassify while its
 * seasonal model is being tessellated, so native neighbour checks can run.
 */
@Pseudo
@Mixin(targets = "com.teamtea.eclipticseasons.client.render.SnowRenderer", remap = false)
public abstract class EclipticSeasonsSnowRenderContextMixin {
    @Inject(
            method = "renderSnowyBlock(Lnet/minecraft/client/resources/model/BakedModel;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;Lnet/minecraft/util/RandomSource;JLnet/minecraft/client/renderer/RenderType;Lnet/neoforged/neoforge/client/model/data/ModelData;)V",
            at = @At("HEAD"),
            remap = false,
            require = 1
    )
    private static void modcompat$pushSnowRenderContext(
            BakedModel model,
            VertexConsumer vertexConsumer,
            BlockPos pos,
            BlockState state,
            PoseStack poseStack,
            RenderChunkRegion level,
            RandomSource random,
            long seed,
            RenderType renderType,
            ModelData modelData,
            CallbackInfo ci
    ) {
        BetterGrassifyEclipticSnowCompat.pushSnowRenderContext(level, pos, state);
    }

    @Inject(
            method = "renderSnowyBlock(Lnet/minecraft/client/resources/model/BakedModel;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;Lnet/minecraft/util/RandomSource;JLnet/minecraft/client/renderer/RenderType;Lnet/neoforged/neoforge/client/model/data/ModelData;)V",
            at = @At("RETURN"),
            remap = false,
            require = 1
    )
    private static void modcompat$popSnowRenderContext(
            BakedModel model,
            VertexConsumer vertexConsumer,
            BlockPos pos,
            BlockState state,
            PoseStack poseStack,
            RenderChunkRegion level,
            RandomSource random,
            long seed,
            RenderType renderType,
            ModelData modelData,
            CallbackInfo ci
    ) {
        BetterGrassifyEclipticSnowCompat.popSnowRenderContext();
    }
}
