package ru.heeyyooy.modcompat.mixin;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.lang.reflect.Method;

/**
 * EMF 3.3.17 first probes the fully namespaced Sodium API, but falls back to
 * the legacy "tryOf"/"push" pair if sodium$tryOf is absent. Sodium 0.8.15
 * exposes tryOf together with sodium$push, so only the second lookup name
 * needs to be adapted.
 */
@Pseudo
@Mixin(targets = "traben.entity_model_features.models.parts.EMFSodiumVertexWriter$Bridge", remap = false)
public abstract class EMFSodiumVertexWriterPushMixin {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static boolean modcompat$logged;

    @ModifyArg(
            method = "<clinit>",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/lang/invoke/MethodHandles$Lookup;findVirtual(Ljava/lang/Class;Ljava/lang/String;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/MethodHandle;",
                    ordinal = 1,
                    remap = false
            ),
            index = 1,
            require = 0,
            remap = false
    )
    private static String modcompat$useNamespacedSodiumPush(String requestedName) {
        if (!"push".equals(requestedName)) {
            return requestedName;
        }

        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        try {
            Class<?> writer = Class.forName(
                    "net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter", false, loader);
            for (Method method : writer.getMethods()) {
                if (method.getName().equals("sodium$push")
                        && method.getReturnType() == void.class
                        && method.getParameterCount() == 4) {
                    if (!modcompat$logged) {
                        LOGGER.info("[Mod Compat] Bridged EMF's Sodium vertex writer lookup to sodium$push.");
                        modcompat$logged = true;
                    }
                    return "sodium$push";
                }
            }
        } catch (ClassNotFoundException | LinkageError ignored) {
            // Sodium is optional; leave EMF's original lookup untouched when it is absent.
        }

        return requestedName;
    }
}
