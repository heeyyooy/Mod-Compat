package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Accesses the inventory GUI origin inherited by EffectRenderingInventoryScreen. */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
    @Accessor("leftPos")
    int modcompat$getLeftPos();

    @Accessor("leftPos")
    void modcompat$setLeftPos(int leftPos);
}
