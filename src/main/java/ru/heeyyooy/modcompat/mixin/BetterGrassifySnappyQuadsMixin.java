package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.BetterGrassifySnappyAccess;

import java.util.List;

/**
 * Applies BetterGrassify's side sprite to the vanilla quad path used by
 * Snappy's animated block copy.
 */
@Pseudo
@Mixin(targets = "net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel", remap = false)
public abstract class BetterGrassifySnappyQuadsMixin {
    @Inject(method = "getQuads", at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private void modcompat$grassifySnappyBlockQuads(
            BlockState state,
            Direction face,
            RandomSource random,
            CallbackInfoReturnable<List<BakedQuad>> cir
    ) {
        List<BakedQuad> quads = cir.getReturnValue();
        List<BakedQuad> modified = BetterGrassifySnappyAccess.grassifySnappyQuads(
                this,
                state,
                face,
                quads
        );
        if (modified != quads) {
            cir.setReturnValue(modified);
        }
    }
}
