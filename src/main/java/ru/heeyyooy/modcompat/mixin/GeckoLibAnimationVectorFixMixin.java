package ru.heeyyooy.modcompat.mixin;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * GeckoLib expects the three values in a keyframe vector to be numeric/Molang
 * expressions. If an easing identifier was accidentally put in a vector slot,
 * normalize that invalid coordinate without changing the separate easing field.
 */
@Pseudo
@Mixin(targets = "software.bernie.geckolib.loading.json.typeadapter.BakedAnimationsAdapter", remap = false)
public abstract class GeckoLibAnimationVectorFixMixin {
    private static JsonElement modcompat$normalizeVectorComponent(JsonElement value) {
        if (value != null && value.isJsonPrimitive()) {
            JsonPrimitive primitive = value.getAsJsonPrimitive();
            if (primitive.isString() && "easeinoutsine".equalsIgnoreCase(primitive.getAsString()))
                return new JsonPrimitive(0);
        }

        return value;
    }

    @ModifyArg(
            method = "buildKeyframeStack",
            at = @At(
                    value = "INVOKE",
                    target = "Lsoftware/bernie/geckolib/loading/math/MathParser;parseJson(Lcom/google/gson/JsonElement;)Lsoftware/bernie/geckolib/loading/math/MathValue;",
                    ordinal = 0,
                    remap = false
            ),
            index = 0,
            remap = false
    )
    private JsonElement modcompat$normalizeXVectorComponent(JsonElement value) {
        return modcompat$normalizeVectorComponent(value);
    }

    @ModifyArg(
            method = "buildKeyframeStack",
            at = @At(
                    value = "INVOKE",
                    target = "Lsoftware/bernie/geckolib/loading/math/MathParser;parseJson(Lcom/google/gson/JsonElement;)Lsoftware/bernie/geckolib/loading/math/MathValue;",
                    ordinal = 1,
                    remap = false
            ),
            index = 0,
            remap = false
    )
    private JsonElement modcompat$normalizeYVectorComponent(JsonElement value) {
        return modcompat$normalizeVectorComponent(value);
    }

    @ModifyArg(
            method = "buildKeyframeStack",
            at = @At(
                    value = "INVOKE",
                    target = "Lsoftware/bernie/geckolib/loading/math/MathParser;parseJson(Lcom/google/gson/JsonElement;)Lsoftware/bernie/geckolib/loading/math/MathValue;",
                    ordinal = 2,
                    remap = false
            ),
            index = 0,
            remap = false
    )
    private JsonElement modcompat$normalizeZVectorComponent(JsonElement value) {
        return modcompat$normalizeVectorComponent(value);
    }
}
