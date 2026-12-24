package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps Ecliptic's snowy grass texture as the background, but recesses its
 * horizontal faces slightly so BetterGrassify's coplanar side overlay renders
 * in front. Top and bottom faces are left unchanged.
 */
public final class EclipticGrassSnowSideModel extends BakedModelWrapper<BakedModel> {
    private static final int VERTEX_STRIDE = 8;
    private static final float SIDE_INSET = 1.0F / 128.0F;

    public EclipticGrassSnowSideModel(BakedModel originalModel) {
        super(originalModel);
    }

    @Override
    public List<BakedQuad> getQuads(
            BlockState state,
            Direction side,
            RandomSource random,
            ModelData modelData,
            RenderType renderType
    ) {
        List<BakedQuad> original = super.getQuads(state, side, random, modelData, renderType);
        if (original.isEmpty()) {
            return original;
        }

        List<BakedQuad> adjusted = new ArrayList<>(original.size());
        for (BakedQuad quad : original) {
            Direction face = quad.getDirection();
            if (face.getAxis() == Direction.Axis.Y) {
                adjusted.add(quad);
            } else {
                adjusted.add(recessSideFace(quad, face));
            }
        }
        return adjusted;
    }

    private static BakedQuad recessSideFace(BakedQuad quad, Direction face) {
        int[] vertices = quad.getVertices().clone();

        for (int vertex = 0; vertex < 4; vertex++) {
            int base = vertex * VERTEX_STRIDE;
            float x = Float.intBitsToFloat(vertices[base]);
            float z = Float.intBitsToFloat(vertices[base + 2]);

            switch (face) {
                case NORTH -> z += SIDE_INSET;
                case SOUTH -> z -= SIDE_INSET;
                case WEST -> x += SIDE_INSET;
                case EAST -> x -= SIDE_INSET;
                default -> {
                    return quad;
                }
            }

            vertices[base] = Float.floatToRawIntBits(x);
            vertices[base + 2] = Float.floatToRawIntBits(z);
        }

        return new BakedQuad(
                vertices,
                quad.getTintIndex(),
                face,
                quad.getSprite(),
                quad.isShade()
        );
    }
}
