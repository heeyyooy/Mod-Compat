package ru.heeyyooy.modcompat.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * Adapts EMF 3.3.17's reflective Sodium vertex-writer lookup to Sodium 0.8.15.
 * Sodium's tryOf(VertexConsumer) returns VertexBufferWriter, not VertexConsumer,
 * and its writer method is named sodium$push rather than push.
 */
@Pseudo
@Mixin(targets = "traben.entity_model_features.models.parts.EMFSodiumVertexWriter$Bridge", remap = false)
public abstract class EMFSodiumVertexWriterPushMixin {
    @ModifyArg(
            method = "<clinit>",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/lang/invoke/MethodType;methodType(Ljava/lang/Class;Ljava/lang/Class;)Ljava/lang/invoke/MethodType;",
                    ordinal = 0,
                    remap = false
            ),
            index = 0,
            require = 0,
            remap = false
    )
    private static Class<?> modcompat$correctTryOfReturnType(Class<?> requestedReturnType) {
        if (requestedReturnType != VertexConsumer.class) {
            return requestedReturnType;
        }

        try {
            Class<?> writer = Class.forName(
                    "net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter",
                    false,
                    requestedReturnType.getClassLoader()
            );

            for (Method method : writer.getMethods()) {
                String name = method.getName();
                if ((name.equals("sodium$tryOf") || name.equals("tryOf"))
                        && Modifier.isStatic(method.getModifiers())
                        && method.getParameterCount() == 1
                        && method.getParameterTypes()[0] == VertexConsumer.class
                        && method.getReturnType() == writer) {
                    return writer;
                }
            }
        } catch (ClassNotFoundException | LinkageError | SecurityException ignored) {
            // Sodium is optional; retain EMF's original lookup when its API is absent.
        }

        return requestedReturnType;
    }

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
        if (loader == null) {
            loader = EMFSodiumVertexWriterPushMixin.class.getClassLoader();
        }

        try {
            Class<?> writer = Class.forName(
                    "net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter",
                    false,
                    loader
            );
            for (Method method : writer.getMethods()) {
                if (method.getName().equals("sodium$push")
                        && method.getReturnType() == void.class
                        && method.getParameterCount() == 4) {
                    return "sodium$push";
                }
            }
        } catch (ClassNotFoundException | LinkageError | SecurityException ignored) {
            // Sodium is optional; leave EMF's fallback lookup unchanged when absent.
        }

        return requestedName;
    }
}
