package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;
import org.joml.Vector3f;
import org.slf4j.Logger;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Repairs the Better Combat / EMF pose handoff for a mounted player in third-person Orbit Camera.
 *
 * EMF Compat: Better Combat snapshots PlayerModel arms at setupAnim priority 2500. Player Animator
 * applies the actual attack arm animation later at priority 2000. While mounted, the earlier
 * snapshot is the vanilla reins pose, so EMF re-applies that pose over the resource-pack model.
 * This bridge runs after Player Animator and replaces only the saved Better Combat arm snapshot
 * with the evaluated Player Animator pose for the current attack frame.
 *
 * Optional integrations are accessed reflectively: Mod Compat remains loadable without EMF,
 * EMF Compat, Better Combat, or Player Animator.
 */
public final class MountedBetterCombatEmfPoseBridge {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String POSE_SOURCE = "better_combat";

    private static volatile boolean lookupComplete;
    private static volatile boolean failureLogged;

    private static Method getAttackHand;
    private static Constructor<?> poseSnapshotConstructor;
    private static Method attackPose;
    private static Method savePoses;
    private static Method markAttacking;
    private static Method markAttackActive;
    private static Method bodyFollowEnabled;

    private MountedBetterCombatEmfPoseBridge() {
    }

    /**
     * Called after PlayerAnimator's PlayerModel.setupAnim injection. Save its finished arm
     * transforms into EMF Compat's Better Combat pose channel, replacing the earlier mounted-reins
     * snapshot captured by EMF Compat.
     */
    public static void captureMountedAttackPose(LivingEntity entity, PlayerModel<?> model) {
        if (!(entity instanceof AbstractClientPlayer player)
                || model == null
                || !ModList.get().isLoaded("emf_compat_better_combat")
                || !ModList.get().isLoaded("emf_compat_core")
                || !ModList.get().isLoaded("entity_model_features")
                || !ModList.get().isLoaded("bettercombat")
                || !ModList.get().isLoaded("playeranimator")
                || !SwivelAimBridge.isMountedThirdPersonOrbitCameraActive(player)) {
            return;
        }

        if (!resolveApi()) {
            return;
        }

        try {
            // BetterCombatCompat returns null outside the active attack/attack-animation window.
            if (getAttackHand.invoke(null, player) == null) {
                return;
            }

            UUID playerId = player.getUUID();
            Object leftArmPose = poseSnapshotConstructor.newInstance(model.leftArm);
            Object rightArmPose = poseSnapshotConstructor.newInstance(model.rightArm);

            // Match EMF Compat's own smooth-start policy so this replacement blends identically.
            leftArmPose = attackPose.invoke(null, leftArmPose);
            rightArmPose = attackPose.invoke(null, rightArmPose);

            Object bodyBase = null;
            if (Boolean.TRUE.equals(bodyFollowEnabled.invoke(null))) {
                bodyBase = new Vector3f(model.body.x, model.body.y, model.body.z);
            }

            // Keep the addon's normal attack state and refresh its release linger window.
            markAttacking.invoke(null, playerId, true);
            markAttackActive.invoke(null, playerId);

            // The six-argument overload stores both arms, optional extra parts and body-follow data.
            savePoses.invoke(
                    null,
                    playerId,
                    POSE_SOURCE,
                    leftArmPose,
                    rightArmPose,
                    null,
                    bodyBase
            );
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnFailure(exception);
        }
    }

    private static boolean resolveApi() {
        if (lookupComplete) {
            return getAttackHand != null
                    && poseSnapshotConstructor != null
                    && attackPose != null
                    && savePoses != null
                    && markAttacking != null
                    && markAttackActive != null
                    && bodyFollowEnabled != null;
        }

        synchronized (MountedBetterCombatEmfPoseBridge.class) {
            if (lookupComplete) {
                return getAttackHand != null
                        && poseSnapshotConstructor != null
                        && attackPose != null
                        && savePoses != null
                        && markAttacking != null
                        && markAttackActive != null
                        && bodyFollowEnabled != null;
            }

            try {
                ClassLoader loader = MountedBetterCombatEmfPoseBridge.class.getClassLoader();
                Class<?> playerClass = AbstractClientPlayer.class;
                Class<?> modelPartClass = modelPartClass(loader);
                Class<?> poseSnapshotClass = Class.forName(
                        "strm.emfcompat.core.PoseSnapshot", false, loader);
                Class<?> poseManagerClass = Class.forName(
                        "strm.emfcompat.core.PoseManager", false, loader);
                Class<?> attackStatesClass = Class.forName(
                        "strm.emfcompat.bettercombat.compat.AttackStates", false, loader);
                Class<?> pauseOverrideClass = Class.forName(
                        "strm.emfcompat.bettercombat.compat.AttackPauseOverride", false, loader);
                Class<?> betterCombatCompatClass = Class.forName(
                        "strm.emfcompat.bettercombat.compat.BetterCombatCompat", false, loader);
                Class<?> betterCombatModClass = Class.forName(
                        "strm.emfcompat.bettercombat.EMFCompatBetterCombatMod", false, loader);

                getAttackHand = betterCombatCompatClass.getMethod("getAttackHand", playerClass);
                poseSnapshotConstructor = poseSnapshotClass.getConstructor(modelPartClass);
                attackPose = attackStatesClass.getMethod("attack", poseSnapshotClass);
                markAttacking = attackStatesClass.getMethod("attacking", UUID.class, boolean.class);
                markAttackActive = pauseOverrideClass.getMethod("markAttackActive", UUID.class);
                bodyFollowEnabled = betterCombatModClass.getMethod("isBodyFollow");
                savePoses = poseManagerClass.getMethod(
                        "savePoses",
                        UUID.class,
                        String.class,
                        poseSnapshotClass,
                        poseSnapshotClass,
                        java.util.Map.class,
                        Vector3f.class
                );
            } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
                warnFailure(exception);
            } finally {
                lookupComplete = true;
            }
        }

        return getAttackHand != null
                && poseSnapshotConstructor != null
                && attackPose != null
                && savePoses != null
                && markAttacking != null
                && markAttackActive != null
                && bodyFollowEnabled != null;
    }

    private static Class<?> modelPartClass(ClassLoader loader) throws ClassNotFoundException {
        return Class.forName("net.minecraft.client.model.geom.ModelPart", false, loader);
    }

    private static void warnFailure(Throwable exception) {
        if (failureLogged) {
            return;
        }
        synchronized (MountedBetterCombatEmfPoseBridge.class) {
            if (failureLogged) {
                return;
            }
            failureLogged = true;
            LOGGER.warn(
                    "[Mod Compat] Could not refresh EMF's mounted Better Combat arm pose from Player Animator; keeping the installed EMF/Better Combat behavior.",
                    exception
            );
        }
    }
}
