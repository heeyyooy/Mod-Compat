package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.BetterGrassifySnappyAccess;

/** Marks the scope in which Snappy is rendering a saved block copy. */
@Pseudo
@Mixin(targets = "io.github.profetgit.snappyblocks.pop.PopRenderState", remap = false)
public abstract class SnappyPopRenderStateMixin {
    @Inject(method = "draw", at = @At("HEAD"), remap = false, require = 0)
    private void modcompat$beginBlockCopyRender(@Coerce Object pass, CallbackInfo ci) {
        BetterGrassifySnappyAccess.beginSnappyRender(this);
    }

    @Inject(method = "draw", at = @At("RETURN"), remap = false, require = 0)
    private void modcompat$endBlockCopyRender(@Coerce Object pass, CallbackInfo ci) {
        BetterGrassifySnappyAccess.endSnappyRender();
    }
}
