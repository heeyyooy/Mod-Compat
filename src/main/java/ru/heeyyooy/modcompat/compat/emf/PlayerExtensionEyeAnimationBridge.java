package ru.heeyyooy.modcompat.compat.emf;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import ru.heeyyooy.modcompat.compat.DragonFlightState;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;

/**
 * Keeps only Player Extension X eye-expression handlers running when the local player
 * rides a Book of Dragons dragon, even if an EMF animation hook would pause the player.
 *
 * Player Extension X stores its eye logic in distinct CEM animation groups inside
 * player_face.jpm. Those groups are identifiable by their JEface variables and the
 * eye/pupil/blink/eyelid parts they animate. All other EMF animation groups keep their
 * regular hook decisions and are not changed by this bridge.
 *
 * EMF is optional, so all EMF API access is reflective.
 */
public final class PlayerExtensionEyeAnimationBridge {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final String HOOK_CLASS =
            "traben.entity_model_features.EMFAnimationApi$EMFAnimationHook";
    private static final String CONTEXT_CLASS =
            "traben.entity_model_features.EMFAnimationApi$EMFAnimationHook$AnimationContext";

    private static volatile Method animationStartMethod;
    private static volatile Field animationKeyField;
    private static volatile boolean reflectionWarningLogged;

    private static volatile Method currentEmfStateMethod;
    private static volatile Field modelNameField;
    private static volatile Method modelFileNameMethod;
    private static volatile Method renderStateUuidMethod;
    private static volatile boolean mountedFaceLookupWarningLogged;

    private PlayerExtensionEyeAnimationBridge() {
    }

    /**
     * FAUNA registers a global EMF pause condition while it applies a rider pose.
     * EMF checks that condition before it executes an EMFModelPartRoot animation
     * runnable, so the per-animation hook below is otherwise never reached.
     *
     * Only Player Extension X's separate player_face root is allowed to bypass that
     * pause. The player's body, arms and legs retain FAUNA's normal pause behavior.
     */
    public static boolean shouldAnimateMountedPlayerFace(Object modelRoot) {
        Minecraft minecraft = Minecraft.getInstance();
        if (modelRoot == null
                || minecraft.player == null
                || !DragonFlightState.isRidingBookOfDragonsDragon()) {
            return false;
        }

        try {
            Field nameField = getModelNameField(modelRoot.getClass());
            Object modelName = nameField.get(modelRoot);
            if (modelName == null) {
                return false;
            }

            String fileName = (String) getModelFileNameMethod(modelName.getClass()).invoke(modelName);
            if (!isPlayerFaceModelName(fileName)) {
                return false;
            }

            Object state = getCurrentEmfStateMethod(modelRoot.getClass().getClassLoader()).invoke(null);
            if (state == null) {
                return false;
            }

            Object uuid = getRenderStateUuidMethod(state.getClass()).invoke(state);
            return uuid instanceof UUID entityId && entityId.equals(minecraft.player.getUUID());
        } catch (InvocationTargetException exception) {
            Throwable cause = exception.getCause();
            warnMountedFaceLookup("Could not identify the mounted local player's Player Extension X face model; keeping EMF's normal pause behavior.", cause == null ? exception : cause);
            return false;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnMountedFaceLookup("Could not identify the mounted local player's Player Extension X face model; keeping EMF's normal pause behavior.", exception);
            return false;
        }
    }

    private static boolean isPlayerFaceModelName(String fileName) {
        if (fileName == null) {
            return false;
        }

        String normalized = fileName.replace('\\\\', '/');
        int separator = normalized.lastIndexOf('/');
        String leaf = separator >= 0 ? normalized.substring(separator + 1) : normalized;
        return "player_face".equals(leaf) || "player_face.jpm".equals(leaf);
    }

    private static Field getModelNameField(Class<?> rootClass) throws ReflectiveOperationException {
        Field cached = modelNameField;
        if (cached != null && cached.getDeclaringClass().isAssignableFrom(rootClass)) {
            return cached;
        }

        synchronized (PlayerExtensionEyeAnimationBridge.class) {
            cached = modelNameField;
            if (cached == null || !cached.getDeclaringClass().isAssignableFrom(rootClass)) {
                cached = rootClass.getField("modelName");
                modelNameField = cached;
            }
            return cached;
        }
    }

    private static Method getModelFileNameMethod(Class<?> modelNameClass) throws ReflectiveOperationException {
        Method cached = modelFileNameMethod;
        if (cached != null && cached.getDeclaringClass().isAssignableFrom(modelNameClass)) {
            return cached;
        }

        synchronized (PlayerExtensionEyeAnimationBridge.class) {
            cached = modelFileNameMethod;
            if (cached == null || !cached.getDeclaringClass().isAssignableFrom(modelNameClass)) {
                cached = modelNameClass.getMethod("getfileName");
                modelFileNameMethod = cached;
            }
            return cached;
        }
    }

    private static Method getCurrentEmfStateMethod(ClassLoader loader) throws ReflectiveOperationException {
        Method cached = currentEmfStateMethod;
        if (cached != null) {
            return cached;
        }

        synchronized (PlayerExtensionEyeAnimationBridge.class) {
            if (currentEmfStateMethod == null) {
                Class<?> stateClass = Class.forName(
                        "traben.entity_model_features.models.animation.state.EMFState",
                        false,
                        loader
                );
                currentEmfStateMethod = stateClass.getMethod("state");
            }
            return currentEmfStateMethod;
        }
    }

    private static Method getRenderStateUuidMethod(Class<?> renderStateClass) throws ReflectiveOperationException {
        Method cached = renderStateUuidMethod;
        if (cached != null && cached.getDeclaringClass().isAssignableFrom(renderStateClass)) {
            return cached;
        }

        synchronized (PlayerExtensionEyeAnimationBridge.class) {
            cached = renderStateUuidMethod;
            if (cached == null || !cached.getDeclaringClass().isAssignableFrom(renderStateClass)) {
                cached = renderStateClass.getMethod("uuid");
                renderStateUuidMethod = cached;
            }
            return cached;
        }
    }

    private static void warnMountedFaceLookup(String message, Throwable exception) {
        if (mountedFaceLookupWarningLogged) {
            return;
        }
        mountedFaceLookupWarningLogged = true;
        LOGGER.warn("[Mod Compat] {}", message, exception);
    }

    /**
     * Delegates to the original EMF hook, but for the local mounted player's eye-only
     * animation groups it prevents a pause decision from suppressing pupil movement/blinks.
     */
    public static boolean onAnimationStart(
            Object hook,
            Object context,
            boolean alreadySkipped
    ) throws Throwable {
        boolean eyeGroup = isMountedLocalPlayerEyeGroup(context);

        try {
            Method method = getAnimationStartMethod(hook);
            boolean hookResult = (boolean) method.invoke(
                    hook,
                    context,
                    eyeGroup ? false : alreadySkipped
            );

            // Every hook call for this eye-only group returns true, so the aggregate
            // EMF "skip animation" flag remains false for the complete hook iteration.
            return eyeGroup || hookResult;
        } catch (InvocationTargetException exception) {
            Throwable cause = exception.getCause();
            throw cause == null ? exception : cause;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnReflection("Could not call the original EMF animation hook; allowing this animation pass to continue.", exception);
            return true;
        }
    }

    private static boolean isMountedLocalPlayerEyeGroup(Object context) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || !DragonFlightState.isRidingBookOfDragonsDragon()) {
            return false;
        }

        try {
            Object state = invokeNoArgs(context, "activeState");
            Object uuid = invokeNoArgs(state, "uuid");
            if (!(uuid instanceof UUID entityId) || !entityId.equals(minecraft.player.getUUID())) {
                return false;
            }

            Object handler = invokeNoArgs(context, "animationHandler");
            Object linesObject = invokeNoArgs(handler, "lines");
            if (!(linesObject instanceof List<?> lines) || lines.isEmpty()) {
                return false;
            }

            boolean hasEyeAnimation = false;
            Field keyField = getAnimationKeyField(lines.get(0).getClass());

            for (Object line : lines) {
                Object value = keyField.get(line);
                if (!(value instanceof String key) || !isEyeAnimationKey(key)) {
                    // Reject mixed groups, such as the face LOD/brow/head-rotation group.
                    return false;
                }
                hasEyeAnimation = true;
            }

            return hasEyeAnimation;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnReflection("Could not identify Player Extension X eye animation groups; leaving EMF hook behavior unchanged.", exception);
            return false;
        }
    }

    private static boolean isEyeAnimationKey(String key) {
        return key.startsWith("var.JEface_")
                || key.startsWith("r_eye_white")
                || key.startsWith("l_eye_white")
                || key.startsWith("r_pupil")
                || key.startsWith("l_pupil")
                || key.startsWith("r_blink")
                || key.startsWith("l_blink")
                || key.startsWith("r_eyelid")
                || key.startsWith("l_eyelid")
                || key.endsWith("_eyelid_only.visible");
    }

    private static Method getAnimationStartMethod(Object hook) throws ReflectiveOperationException {
        Method cached = animationStartMethod;
        if (cached != null) {
            return cached;
        }

        synchronized (PlayerExtensionEyeAnimationBridge.class) {
            if (animationStartMethod != null) {
                return animationStartMethod;
            }

            ClassLoader loader = hook.getClass().getClassLoader();
            Class<?> hookType = Class.forName(HOOK_CLASS, false, loader);
            Class<?> contextType = Class.forName(CONTEXT_CLASS, false, loader);
            animationStartMethod = hookType.getMethod(
                    "onAnimationStart",
                    contextType,
                    boolean.class
            );
            return animationStartMethod;
        }
    }

    private static Field getAnimationKeyField(Class<?> lineClass) throws ReflectiveOperationException {
        Field cached = animationKeyField;
        if (cached != null) {
            return cached;
        }

        synchronized (PlayerExtensionEyeAnimationBridge.class) {
            if (animationKeyField != null) {
                return animationKeyField;
            }

            animationKeyField = lineClass.getField("animKey");
            return animationKeyField;
        }
    }

    private static Object invokeNoArgs(Object target, String methodName) throws ReflectiveOperationException {
        if (target == null) {
            throw new IllegalStateException("Missing EMF animation context while reading " + methodName);
        }
        return target.getClass().getMethod(methodName).invoke(target);
    }

    private static void warnReflection(String message, Throwable exception) {
        if (reflectionWarningLogged) {
            return;
        }
        reflectionWarningLogged = true;
        LOGGER.warn("[Mod Compat] {}", message, exception);
    }
}
