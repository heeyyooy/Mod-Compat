package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;

/** Calls Swivel's public aim helpers without requiring Swivel at compile time. */
public final class SwivelAimBridge {
    private static final ThreadLocal<Boolean> AIM_STARTED = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> PICKUP_ACTION = new ThreadLocal<>();
    private static final ThreadLocal<SpellTargetScope> SPELL_TARGET_SCOPE = new ThreadLocal<>();
    private static final ThreadLocal<MeleeMomentumScope> MELEE_MOMENTUM_SCOPE = new ThreadLocal<>();

    private static volatile boolean lookupComplete;
    private static Method activeMethod;
    private static Method beginAimMethod;
    private static Method endAimMethod;

    private SwivelAimBridge() {
    }

    private static final class SpellTargetScope {
        private final Entity entity;
        private final float yaw;
        private final float pitch;
        private int depth = 1;

        private SpellTargetScope(Entity entity, float yaw, float pitch) {
            this.entity = entity;
            this.yaw = yaw;
            this.pitch = pitch;
        }
    }

    private record AimRotation(float yaw, float pitch) {
    }

    private record MeleeMomentumScope(Entity entity, float yaw, float pitch, float momentum) {
    }

    public static void beginPickupAction() {
        PICKUP_ACTION.set(Boolean.TRUE);
    }

    public static void endPickupAction() {
        PICKUP_ACTION.remove();
    }

    public static void begin(Entity cameraEntity) {
        AIM_STARTED.remove();

        Minecraft minecraft = Minecraft.getInstance();
        if (cameraEntity == null || cameraEntity != minecraft.player) {
            return;
        }
        if (!ModList.get().isLoaded("swivel")) {
            return;
        }

        if (startSwivelAim()) {
            AIM_STARTED.set(Boolean.TRUE);
        }
    }

    /**
     * Spell Engine invokes findTargets both when a cast starts and on every tick while it is
     * charging/channeling. Temporarily swap the local player's view to Swivel's orbit-camera
     * aim for that calculation, then send that aim to the server without rotating the local
     * player. This keeps camera aim independent from the direction used for ordinary movement.
     * Nested findTargets overloads share one scope so Swivel's saved rotation is restored once.
     */
    public static void beginSpellTargeting(Entity caster) {
        Minecraft minecraft = Minecraft.getInstance();
        if (caster == null || caster != minecraft.player
                || !ModList.get().isLoaded("swivel")
                || !ModList.get().isLoaded("spell_engine")) {
            return;
        }

        SpellTargetScope current = SPELL_TARGET_SCOPE.get();
        if (current != null && current.entity == caster) {
            current.depth++;
            return;
        }

        if (!startSwivelAim()) {
            return;
        }

        float yaw = caster.getYRot();
        float pitch = caster.getXRot();
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) {
            endSwivelAim();
            return;
        }

        SPELL_TARGET_SCOPE.set(new SpellTargetScope(caster, yaw, pitch));
    }

    public static void endSpellTargeting(Entity caster) {
        SpellTargetScope scope = SPELL_TARGET_SCOPE.get();
        if (scope == null || scope.entity != caster) {
            return;
        }

        if (--scope.depth > 0) {
            return;
        }

        SPELL_TARGET_SCOPE.remove();

        Minecraft minecraft = Minecraft.getInstance();
        if (caster != minecraft.player) {
            endSwivelAim();
            return;
        }

        // Restore the local player's movement-facing rotation, but tell the server which
        // direction the Orbit Camera is aiming. This runs before Spell Engine sends its
        // cast/target packet, so server-side spell particles and projectiles use the same aim.
        endSwivelAim();
        sendRotationPacket(minecraft, caster, scope.yaw, scope.pitch);
    }

    /**
     * Called immediately before a charged cast's release packet. This refreshes the player's
     * server-visible facing from the current Orbit Camera direction, even if the last target
     * update happened just before the player released the spell key.
     */
    public static void alignPlayerToOrbitAim(Entity cameraEntity) {
        Minecraft minecraft = Minecraft.getInstance();
        if (cameraEntity == null || cameraEntity != minecraft.player
                || !ModList.get().isLoaded("swivel")
                || !ModList.get().isLoaded("spell_engine")
                || !startSwivelAim()) {
            return;
        }

        float yaw = cameraEntity.getYRot();
        float pitch = cameraEntity.getXRot();
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) {
            endSwivelAim();
            return;
        }

        endSwivelAim();
        sendRotationPacket(minecraft, cameraEntity, yaw, pitch);
    }

    /**
     * Spell Engine's melee momentum is calculated from the player's body yaw. With Swivel's
     * Orbit Camera (especially while running with a different movement direction), that yaw is
     * deliberately not the crosshair direction. Replace only the forward-momentum vector that
     * Spell Engine applies when a melee skill activates. The paired X/Z hooks share one snapshot.
     */
    public static double spellEngineMeleeMomentumX(Entity entity, double original) {
        MELEE_MOMENTUM_SCOPE.remove();

        Minecraft minecraft = Minecraft.getInstance();
        if (entity == null || entity != minecraft.player
                || !ModList.get().isLoaded("swivel")
                || !ModList.get().isLoaded("spell_engine")
                || !isSpellEngineMeleeActivation()) {
            return original;
        }

        float momentum = currentMeleeMomentum(entity);
        if (!Float.isFinite(momentum) || momentum <= 0.0F) {
            return original;
        }

        AimRotation aim = readOrbitAim(entity);
        if (aim == null) {
            return original;
        }

        // Send the same aim to the server before Spell Engine sends AttackFxBroadcast.
        // That packet carries the release particles/model effects for the melee skill.
        sendRotationPacket(minecraft, entity, aim.yaw(), aim.pitch());

        MELEE_MOMENTUM_SCOPE.set(new MeleeMomentumScope(
                entity, aim.yaw(), aim.pitch(), momentum));
        return -Math.sin(Math.toRadians(aim.yaw())) * momentum;
    }

    public static double spellEngineMeleeMomentumZ(Entity entity, double original) {
        MeleeMomentumScope scope = MELEE_MOMENTUM_SCOPE.get();
        MELEE_MOMENTUM_SCOPE.remove();
        if (scope == null || scope.entity() != entity) {
            return original;
        }
        return Math.cos(Math.toRadians(scope.yaw())) * scope.momentum();
    }

    public static void end(Entity cameraEntity, ItemEntity targetedItem) {
        boolean pickupAction = Boolean.TRUE.equals(PICKUP_ACTION.get());
        PICKUP_ACTION.remove();

        boolean shouldRestore = Boolean.TRUE.equals(AIM_STARTED.get());
        AIM_STARTED.remove();

        Minecraft minecraft = Minecraft.getInstance();
        if (!shouldRestore || cameraEntity != minecraft.player) {
            return;
        }

        if (pickupAction && targetedItem != null) {
            // Aim from the player's own eye to the exact item selected by Interactic.
            // This removes the camera/player parallax and keeps the same direction active
            // until Interactic has sent its server-side pickup request.
            Vec3 delta = targetedItem.getBoundingBox().getCenter()
                    .subtract(cameraEntity.getEyePosition(1.0F));
            double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
            float yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0);
            float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, horizontal));

            applyRotation(cameraEntity, yaw, pitch);
            sendRotationPacket(minecraft, cameraEntity, yaw, pitch);

            // Do not call Swivel's endAim here: restoring the old rotation before
            // Interactic sends PickupPayload can make the server raycast miss the item.
            return;
        }

        endSwivelAim();
    }

    private static AimRotation readOrbitAim(Entity entity) {
        if (!startSwivelAim()) {
            return null;
        }

        try {
            float yaw = entity.getYRot();
            float pitch = entity.getXRot();
            if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) {
                return null;
            }
            return new AimRotation(yaw, pitch);
        } finally {
            endSwivelAim();
        }
    }

    private static boolean isSpellEngineMeleeActivation() {
        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
            if ("onAttackActivated".equals(frame.getMethodName())
                    && frame.getClassName().endsWith(".LocalPlayer")) {
                return true;
            }
        }
        return false;
    }

    private static float currentMeleeMomentum(Entity entity) {
        try {
            Method getter = entity.getClass().getMethod("getCurrentSkillAttack");
            Object activeAttack = getter.invoke(entity);
            if (activeAttack == null) {
                return 0.0F;
            }

            Object attack = activeAttack.getClass().getField("attack").get(activeAttack);
            Object momentum = attack.getClass().getMethod("forward_momentum").invoke(attack);
            return momentum instanceof Number number ? number.floatValue() : 0.0F;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return 0.0F;
        }
    }

    private static boolean startSwivelAim() {
        resolveApi();
        Method active = activeMethod;
        Method beginAim = beginAimMethod;
        if (active == null || beginAim == null) {
            return false;
        }

        try {
            boolean orbitActive = Boolean.TRUE.equals(active.invoke(null));
            if (!orbitActive) {
                return false;
            }
            beginAim.invoke(null, 1.0F);
            return true;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    private static void endSwivelAim() {
        Method endAim = endAimMethod;
        if (endAim == null) {
            return;
        }

        try {
            endAim.invoke(null);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Swivel is optional; there is no fallback rotation to restore.
        }
    }

    private static void applyRotation(Entity entity, float yaw, float pitch) {
        entity.setYRot(yaw);
        entity.setXRot(pitch);
        entity.yRotO = yaw;
        entity.xRotO = pitch;
        if (entity instanceof LivingEntity livingEntity) {
            livingEntity.setYHeadRot(yaw);
            livingEntity.setYBodyRot(yaw);
        }
    }

    private static void sendRotationPacket(
            Minecraft minecraft, Entity entity, float yaw, float pitch) {
        try {
            var connection = minecraft.getConnection();
            if (connection != null) {
                connection.send(new ServerboundMovePlayerPacket.Rot(
                        yaw, pitch, entity.onGround()));
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Keep the compatibility layer optional and avoid interrupting the original action.
        }
    }

    private static void resolveApi() {
        if (lookupComplete) {
            return;
        }

        synchronized (SwivelAimBridge.class) {
            if (lookupComplete) {
                return;
            }

            try {
                Class<?> runtime = Class.forName(
                        "dev.swivel.client.SwivelRuntime",
                        false,
                        SwivelAimBridge.class.getClassLoader());
                activeMethod = runtime.getMethod("active");
                beginAimMethod = runtime.getMethod("beginAim", float.class);
                endAimMethod = runtime.getMethod("endAim");
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Swivel is optional and may not expose this API in every version.
            } finally {
                lookupComplete = true;
            }
        }
    }
}
