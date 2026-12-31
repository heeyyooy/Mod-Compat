package ru.heeyyooy.modcompat.mixin;

import java.util.List;

import net.mehvahdjukaar.moonlight.api.resources.textures.Palette;
import net.mehvahdjukaar.moonlight.api.resources.textures.PaletteColor;
import net.mehvahdjukaar.moonlight.api.resources.textures.TextureImage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Repairs Carved Wood's use of the shared Every Compat palette masks.
 * The masks are authored at 16x16, while some source wood textures are 32x32;
 * a one-color outer mask also needs a second shade before increaseInner().
 */
@Pseudo
@Mixin(targets = "net.im_maker.carved_wood.compatibility.WoodGood.CarvedWoodModule", remap = false)
public abstract class CarvedWoodPaletteFixMixin {
    @Redirect(
            method = "createTexture",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/mehvahdjukaar/moonlight/api/resources/textures/Palette;fromAnimatedImage(Lnet/mehvahdjukaar/moonlight/api/resources/textures/TextureImage;Lnet/mehvahdjukaar/moonlight/api/resources/textures/TextureImage;F)Ljava/util/List;",
                    ordinal = 0,
                    remap = false
            ),
            remap = false
    )
    private List<Palette> modcompat$resizeOuterPaletteMask(TextureImage texture, TextureImage mask, float threshold) {
        return modcompat$paletteForMask(texture, mask, threshold);
    }

    @Redirect(
            method = "createTexture",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/mehvahdjukaar/moonlight/api/resources/textures/Palette;fromAnimatedImage(Lnet/mehvahdjukaar/moonlight/api/resources/textures/TextureImage;Lnet/mehvahdjukaar/moonlight/api/resources/textures/TextureImage;F)Ljava/util/List;",
                    ordinal = 1,
                    remap = false
            ),
            remap = false
    )
    private List<Palette> modcompat$resizeInnerPaletteMask(TextureImage texture, TextureImage mask, float threshold) {
        return modcompat$paletteForMask(texture, mask, threshold);
    }

    @Redirect(
            method = "createTexture",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/mehvahdjukaar/moonlight/api/resources/textures/Palette;increaseInner()Lnet/mehvahdjukaar/moonlight/api/resources/textures/PaletteColor;",
                    remap = false
            ),
            remap = false
    )
    private PaletteColor modcompat$increaseSingleColorPaletteSafely(Palette palette) {
        if (palette.size() == 1) {
            PaletteColor original = palette.get(0);
            PaletteColor alternate = original.getLightened();

            if (alternate.value() == original.value())
                alternate = original.getDarkened();

            if (alternate.value() == original.value())
                alternate = new PaletteColor(original.value() ^ 0x00010101);

            palette.updateTolerance(0);
            palette.add(alternate);
            palette.updateTolerance(Palette.BASE_TOLERANCE);
        }

        return palette.increaseInner();
    }

    private static List<Palette> modcompat$paletteForMask(TextureImage texture, TextureImage mask, float threshold) {
        if (texture.frameWidth() == mask.frameWidth() && texture.frameHeight() == mask.frameHeight())
            return Palette.fromAnimatedImage(texture, mask, threshold);

        float scaleX = (float) texture.frameWidth() / mask.frameWidth();
        float scaleY = (float) texture.frameHeight() / mask.frameHeight();

        try (TextureImage resizedMask = mask.createResized(scaleX, scaleY)) {
            return Palette.fromAnimatedImage(texture, resizedMask, threshold);
        }
    }
}
