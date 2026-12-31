package ru.heeyyooy.modcompat.mixin;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
    private static final Pattern TRAILING_NAN = Pattern.compile("\\s*-\\s*NaN\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern LEADING_NAN = Pattern.compile("^NaN\\s*-\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern NEGATED_LEADING_NAN = Pattern.compile("^\\s*-\\s*\\(\\s*NaN\\s*-\\s*(.+)\\)\\s*$", Pattern.CASE_INSENSITIVE);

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
        Matcher matcher = NEGATED_LEADING_NAN.matcher(expression);
        if (matcher.matches())
            return matcher.group(1).trim();

        matcher = LEADING_NAN.matcher(expression);
        if (matcher.matches())
            return "-(" + matcher.group(1).trim() + ")";

        matcher = TRAILING_NAN.matcher(expression);
        if (matcher.find())
            return expression.substring(0, matcher.start()).trim();

        return expression;
    }
}
