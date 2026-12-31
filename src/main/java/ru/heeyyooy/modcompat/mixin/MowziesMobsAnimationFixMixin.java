package ru.heeyyooy.modcompat.mixin;

import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fixes known invalid Molang coordinates in Mowzie's Mobs animation JSON
 * before GeckoLib's animation deserializer compiles the expressions.
 */
@Pseudo
@Mixin(targets = "software.bernie.geckolib.loading.FileLoader", remap = false)
public abstract class MowziesMobsAnimationFixMixin {
    @Inject(
            method = "loadFile(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/server/packs/resources/ResourceManager;)Lcom/google/gson/JsonObject;",
            at = @At("RETURN"),
            remap = false
    )
    private static void modcompat$repairMowzieAnimationExpressions(
            ResourceLocation location,
            ResourceManager manager,
            CallbackInfoReturnable<JsonObject> cir
    ) {
        if (!"mowziesmobs".equals(location.getNamespace()))
            return;

        String path = location.getPath();
        String animationName;
        if ("animations/elokosa.animation.json".equals(path)) {
            animationName = "attack_single";
        }
        else if ("animations/umvuthi.animation.json".equals(path)) {
            animationName = "supernova";
        }
        else {
            return;
        }

        JsonObject root = cir.getReturnValue();
        if (root == null || !root.has("animations") || !root.get("animations").isJsonObject())
            return;

        JsonObject animations = root.getAsJsonObject("animations");
        JsonElement animation = animations.get(animationName);
        if (animation != null)
            modcompat$repairVectorExpressions(animation);
    }

    private static void modcompat$repairVectorExpressions(JsonElement element) {
        if (element == null)
            return;

        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                if ("vector".equals(entry.getKey()) && entry.getValue().isJsonArray()) {
                    modcompat$repairVector(entry.getValue().getAsJsonArray());
                }
                else {
                    modcompat$repairVectorExpressions(entry.getValue());
                }
            }
        }
        else if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray())
                modcompat$repairVectorExpressions(child);
        }
    }

    private static void modcompat$repairVector(JsonArray vector) {
        for (int i = 0; i < vector.size(); i++) {
            JsonElement value = vector.get(i);
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
                continue;

            String original = value.getAsString();
            String repaired = modcompat$normalizeMolang(original);
            if (!original.equals(repaired))
                vector.set(i, new JsonPrimitive(repaired));
        }
    }

    private static String modcompat$normalizeMolang(String expression) {
        String value = expression.trim();
        String lower = value.toLowerCase(java.util.Locale.ROOT);

        // -(NaN - x) is x when the bogus NaN offset is removed.
        if (lower.startsWith("-(nan-") && value.endsWith(")"))
            return value.substring(6, value.length() - 1).trim();

        // NaN - x is -x when the invalid offset is removed.
        if (lower.startsWith("nan-"))
            return "-(" + value.substring(4).trim() + ")";

        // Remove a spurious trailing subtraction by NaN.
        if (lower.endsWith("-nan"))
            return value.substring(0, value.length() - 4).trim();

        return expression;
    }
}
