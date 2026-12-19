package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Invokes Minecraft's private use-item entry point after a confirmed pickup. */
@Mixin(Minecraft.class)
public interface MinecraftUseInvoker {
    @Invoker("startUseItem")
    void modcompat$invokeStartUseItem();
}
