package ru.heeyyooy.modcompat.mixin;

import mezz.jei.gui.ingredients.IngredientFilter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes JEI's IngredientFilterApi backing field without referencing
 * Thaumaturge's own Mixin accessor (which must not be loaded as a normal class).
 */
@Pseudo
@Mixin(targets = "mezz.jei.gui.ingredients.IngredientFilterApi", remap = false)
public interface ThaumaturgeJeiIngredientFilterApiAccessor {
    @Accessor(value = "ingredientFilter", remap = false)
    IngredientFilter modCompat$getIngredientFilter();
}
