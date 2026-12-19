package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import ru.heeyyooy.modcompat.mixin.SwivelServerboundMovementPacketAccessor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;

/** Calls Swivel's public aim helpers without requiring Swivel at compile time. */
public final class SwivelAimBridge {
    private static final ThreadLocal<Boolean> AIM_STARTED = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> PICKUP_ACTION = new ThreadLocal<>();
    private static final ThreadLocal<SpellTargetScope> SPELL_TARGET_SCOPE = new ThreadLocal<>();

    private static volatile boolean lookupComplete;
    private static Method activeMethod;
    private static Method beginAimMethod;
    private static Method endAimMethod;

    // Keep the last Orbit Camera direction briefly so delayed server particle packets still
    // use the aim that was active when the spell/attack was released.
    private static volatile Entity cachedParticleSource;
    private static volatile float cachedParticleYaw;
    private static volatile float cachedParticlePitch;
    private static volatile int cachedParticleAimExpiryTick = -1;

    // During a mounted melee swing, keep the horse's heading independent from the
    // temporary player rotation Swivel uses to send the attack toward the crosshair.
    private static final int MOUNTED_ATTACK_HOLD_TICKS = 7;
    private static volatile MountedAttackAim mountedAttackAim;

    private record MountedAttackAim(
            Entity vehicle,
            float vehicleYaw,
            float riderYaw,
            float riderPitch,
            int expiryTick
    ) {
    }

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

    public static void beginPickupAction() {
        PICKUP_ACTION.set(Boolean.TRUE);
    }

    public static void endPickupAction() {
        PICKUP_ACTION.remove();
    }

    /** True only while Interactic's local raycast is executing in a Swivel aim scope. */
    public static boolean isPickupOrbitRayActive(Entity cameraEntity) {
        Minecraft minecraft = Minecraft.getInstance();
        return Boolean.TRUE.equals(AIM_STARTED.get())
                && cameraEntity != null
                && cameraEntity == minecraft.player;
    }

    /** Actual rendered camera origin used by the crosshair in Swivel Orbit Camera. */
    public static Vec3 pickupRayStart(Entity cameraEntity, float partialTicks) {
        if (!isPickupOrbitRayActive(cameraEntity)) {
            return cameraEntity.getEyePosition(partialTicks);
        }

        Minecraft minecraft = Minecraft.getInstance();
        var camera = minecraft.gameRenderer.getMainCamera();
        if (camera.isInitialized() && camera.getEntity() == cameraEntity) {
            return camera.getPosition();
        }
        return cameraEntity.getEyePosition(partialTicks);
    }

    /** Actual rendered camera direction used by the crosshair in Swivel Orbit Camera. */
    public static Vec3 pickupRayDirection(Entity cameraEntity, float partialTicks) {
        if (!isPickupOrbitRayActive(cameraEntity)) {
            return cameraEntity.getViewVector(partialTicks);
        }

        Minecraft minecraft = Minecraft.getInstance();
        var camera = minecraft.gameRenderer.getMainCamera();
        if (camera.isInitialized() && camera.getEntity() == cameraEntity) {
            var look = camera.getLookVector();
            return new Vec3(look.x(), look.y(), look.z());
        }
        return cameraEntity.getViewVector(partialTicks);
    }

    /** Starts a new Interactic raycast using Swivel's Orbit Camera aim. */
    public static void begin(Entity cameraEntity) {
        AIM_STARTED.remove();

        Minecraft minecraft = Minecraft.getInstance();
        if (cameraEntity == null || cameraEntity != minecraft.player
                || !ModList.get().isLoaded("swivel")) {
            return;
        }

        if (startSwivelAim()) {
            AIM_STARTED.set(Boolean.TRUE);
        }
    }

    /**
     * Spell Engine invokes findTargets both when a cast starts and on every tick while it is
     * charging/channeling. Temporarily swap the local player's view to Swivel's orbit-camera
     * aim for that calculation, then synchronize the same yaw/pitch to the local model and server.
     * Movement remains independent because only the facing values are changed, not its velocity.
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

        endSwivelAim();
        rememberParticleAim(caster, scope.yaw, scope.pitch);
        applyRotation(caster, scope.yaw, scope.pitch);
        sendRotationPacket(minecraft, caster, scope.yaw, scope.pitch);
    }

    /**
     * Captures the horse and rider heading before Swivel temporarily rotates the rider
     * toward an off-axis melee target. The snapshot is retained for the vanilla swing window.
     */
    public static void beginMountedAttackAim(Entity rider) {
        Minecraft minecraft = Minecraft.getInstance();
        if (rider == null || rider != minecraft.player || minecraft.screen != null
                || !ModList.get().isLoaded("swivel")) {
            return;
        }

        Entity vehicle = rider.getVehicle();
        if (!(vehicle instanceof AbstractHorse)) {
            return;
        }

        MountedAttackAim current = getMountedAttackAim(rider);
        if (current == null || current.vehicle() != vehicle) {
            current = new MountedAttackAim(
                    vehicle,
                    vehicle.getYRot(),
                    rider.getYRot(),
                    rider.getXRot(),
                    rider.tickCount + MOUNTED_ATTACK_HOLD_TICKS
            );
        } else {
            current = new MountedAttackAim(
                    current.vehicle(),
                    current.vehicleYaw(),
                    current.riderYaw(),
                    current.riderPitch(),
                    rider.tickCount + MOUNTED_ATTACK_HOLD_TICKS
            );
        }
        mountedAttackAim = current;
    }

    private static MountedAttackAim getMountedAttackAim(Entity rider) {
        Minecraft minecraft = Minecraft.getInstance();
        MountedAttackAim current = mountedAttackAim;
        if (rider == null || rider != minecraft.player || current == null) {
            return null;
        }

        if (rider.tickCount > current.expiryTick() || rider.getVehicle() != current.vehicle()) {
            mountedAttackAim = null;
            return null;
        }
        return current;
    }

    /** Returns the horse heading to use while the local rider is in a mounted attack window. */
    public static float mountedAttackVehicleYaw(Entity vehicle, Entity rider) {
        MountedAttackAim current = getMountedAttackAim(rider);
        return current != null && current.vehicle() == vehicle
                ? current.vehicleYaw()
                : Float.NaN;
    }

    /** Aligns the player's server-visible facing with the current Orbit Camera direction. */
    public static void alignPlayerToOrbitAim(Entity cameraEntity) {
        Minecraft minecraft = Minecraft.getInstance();
        if (cameraEntity == null || cameraEntity != minecraft.player
                || !ModList.get().isLoaded("swivel")) {
            return;
        }

        AimRotation aim = readOrbitAim(cameraEntity);
        if (aim == null) {
            return;
        }

        applyRotation(cameraEntity, aim.yaw(), aim.pitch());
        sendRotationPacket(minecraft, cameraEntity, aim.yaw(), aim.pitch());
    }

    /** Keeps the local player model facing Swivel's crosshair while an aimed action is held. */
    public static void tickAimLock(Entity player) {
        Minecraft minecraft = Minecraft.getInstance();
        if (player == null || player != minecraft.player
                || minecraft.screen != null
                || !ModList.get().isLoaded("swivel")
                || !isAimLockActive(minecraft)) {
            return;
        }

        if (minecraft.options.keyAttack.isDown()
                && minecraft.hitResult instanceof EntityHitResult) {
            beginMountedAttackAim(player);
        }

        AimRotation aim = readOrbitAim(player);
        if (aim == null) {
            return;
        }

        applyRotation(player, aim.yaw(), aim.pitch());
        sendRotationPacket(minecraft, player, aim.yaw(), aim.pitch());
    }

    /** Rewrites movement packets while a spell or entity-attack aim lock is active. */
    public static void alignMovementPacket(ServerboundMovePlayerPacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (packet == null || minecraft.screen != null || !packet.hasRotation()) {
            return;
        }

        Entity player = minecraft.player;
        MountedAttackAim mounted = getMountedAttackAim(player);
        if (mounted != null) {
            // The server uses the rider's rotation to steer the horse. Keep the rider's
            // server-side movement angle unchanged for this swing; vanilla entity attacks
            // still target the crosshair entity through the normal interact packet.
            SwivelServerboundMovementPacketAccessor accessor =
                    (SwivelServerboundMovementPacketAccessor) (Object) packet;
            accessor.modcompat$setYRot(mounted.riderYaw());
            accessor.modcompat$setXRot(mounted.riderPitch());
            return;
        }

        if (!isAimLockActive(minecraft)) {
            return;
        }

        AimRotation aim = readOrbitAim(player);
        if (aim == null) {
            return;
        }

        SwivelServerboundMovementPacketAccessor accessor =
                (SwivelServerboundMovementPacketAccessor) (Object) packet;
        accessor.modcompat$setYRot(aim.yaw());
        accessor.modcompat$setXRot(aim.pitch());
    }

    private static boolean isAimLockActive(Minecraft minecraft) {
        Entity player = minecraft.player;
        if (player == null || minecraft.screen != null
                || !ModList.get().isLoaded("swivel")) {
            return false;
        }

        boolean attackHeld = minecraft.options.keyAttack.isDown()
                && minecraft.hitResult instanceof EntityHitResult;
        boolean spellEngineLoaded = ModList.get().isLoaded("spell_engine");
        boolean spellHeld = spellEngineLoaded && isSpellHotbarKeyHeld(minecraft);
        boolean meleeAttackActive = spellEngineLoaded && hasActiveSkillAttack(player);
        return attackHeld || spellHeld || meleeAttackActive;
    }

    private static boolean hasActiveSkillAttack(Entity player) {
        try {
            return invokeNoArg(player, "getCurrentSkillAttack") != null;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    private static boolean isSpellHotbarKeyHeld(Minecraft minecraft) {
        try {
            Class<?> hotbarClass = Class.forName(
                    "net.spell_engine.client.input.SpellHotbar",
                    false,
                    SwivelAimBridge.class.getClassLoader());
            Object hotbar = hotbarClass.getField("INSTANCE").get(null);
            Object slotsValue = hotbarClass.getField("slots").get(hotbar);
            if (!(slotsValue instanceof Iterable<?> slots)) {
                return false;
            }

            for (Object slot : slots) {
                if (slot == null) {
                    continue;
                }

                Object spell = invokeNoArg(slot, "spell");
                if (spell == null || isSpellCoolingDown(minecraft.player, spell)) {
                    continue;
                }

                Object keyBinding = invokeWithCompatibleArgument(
                        slot, "getKeyBinding", minecraft.options);
                if (keyBinding != null && isKeyDown(keyBinding)) {
                    return true;
                }
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Spell Engine is optional. Its absence must not affect vanilla sword attacks.
        }
        return false;
    }

    private static boolean isSpellCoolingDown(Entity player, Object spellEntry) {
        try {
            Object cooldownManager = invokeNoArg(player, "getCooldownManager");
            if (cooldownManager == null) {
                return false;
            }

            for (Method method : cooldownManager.getClass().getMethods()) {
                if (!method.getName().equals("isCoolingDown")
                        || method.getParameterCount() != 1
                        || !method.getParameterTypes()[0].isInstance(spellEntry)) {
                    continue;
                }
                return Boolean.TRUE.equals(method.invoke(cooldownManager, spellEntry));
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Treat an unavailable cooldown API as not cooling down.
        }
        return false;
    }

    private static boolean isKeyDown(Object keyBinding) {
        for (String methodName : new String[]{"isDown", "isPressed"}) {
            try {
                Object value = keyBinding.getClass().getMethod(methodName).invoke(keyBinding);
                if (value instanceof Boolean pressed) {
                    return pressed;
                }
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Try the alternate mapping name.
            }
        }
        return false;
    }

    private static Object invokeNoArg(Object receiver, String methodName)
            throws ReflectiveOperationException {
        return receiver.getClass().getMethod(methodName).invoke(receiver);
    }

    private static Object invokeWithCompatibleArgument(
            Object receiver, String methodName, Object argument)
            throws ReflectiveOperationException {
        for (Method method : receiver.getClass().getMethods()) {
            if (method.getName().equals(methodName)
                    && method.getParameterCount() == 1
                    && method.getParameterTypes()[0].isInstance(argument)) {
                return method.invoke(receiver, argument);
            }
        }
        return null;
    }

    /**
     * Spell Engine's melee momentum is calculated from the player's body yaw. With Swivel's
     * Orbit Camera, replace only the forward-momentum vector applied by a melee skill.
     */
    public static double spellEngineMeleeMomentumX(Entity entity, double original) {
        return spellEngineMeleeMomentumComponent(entity, original, true);
    }

    public static double spellEngineMeleeMomentumZ(Entity entity, double original) {
        return spellEngineMeleeMomentumComponent(entity, original, false);
    }

    private static double spellEngineMeleeMomentumComponent(
            Entity entity, double original, boolean xAxis) {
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

        if (xAxis) {
            applyRotation(entity, aim.yaw(), aim.pitch());
            sendRotationPacket(minecraft, entity, aim.yaw(), aim.pitch());
        }

        double component = xAxis
                ? -Math.sin(Math.toRadians(aim.yaw()))
                : Math.cos(Math.toRadians(aim.yaw()));
        return component * momentum;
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
            // Close Swivel's temporary aim scope first, then set the exact player-eye angle
            // that the server-side Interactic raycast will use for PickupPayload validation.
            Vec3 delta = targetedItem.getBoundingBox().getCenter()
                    .subtract(cameraEntity.getEyePosition(1.0F));
            double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
            float yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0);
            float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, horizontal));

            endSwivelAim();
            applyRotation(cameraEntity, yaw, pitch);
            sendRotationPacket(minecraft, cameraEntity, yaw, pitch);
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
            rememberParticleAim(entity, yaw, pitch);
            return new AimRotation(yaw, pitch);
        } finally {
            endSwivelAim();
        }
    }

    private static void rememberParticleAim(Entity entity, float yaw, float pitch) {
        Minecraft minecraft = Minecraft.getInstance();
        if (entity == null || entity != minecraft.player) {
            return;
        }
        cachedParticleSource = entity;
        cachedParticleYaw = yaw;
        cachedParticlePitch = pitch;
        cachedParticleAimExpiryTick = entity.tickCount + 40;
    }

    private static AimRotation cachedParticleAim(Entity sourceEntity) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity player = minecraft.player;
        if (player == null || sourceEntity != player || sourceEntity != cachedParticleSource
                || player.tickCount > cachedParticleAimExpiryTick) {
            return null;
        }
        return new AimRotation(cachedParticleYaw, cachedParticlePitch);
    }

    /** Samples Orbit Camera for local-player particles emitted by Spell Engine. */
    public static float[] localPlayerParticleRotation(
            Entity sourceEntity, float originalYaw, float originalPitch) {
        Minecraft minecraft = Minecraft.getInstance();
        if (sourceEntity == null || sourceEntity != minecraft.player
                || !ModList.get().isLoaded("swivel")) {
            return new float[]{originalYaw, originalPitch};
        }

        AimRotation aim = readOrbitAim(sourceEntity);
        if (aim == null) {
            return new float[]{originalYaw, originalPitch};
        }
        return new float[]{aim.yaw(), aim.pitch()};
    }

    public static float particleYaw(Entity sourceEntity, float originalYaw) {
        AimRotation aim = cachedParticleAim(sourceEntity);
        return aim != null ? aim.yaw() : originalYaw;
    }

    public static float particlePitch(Entity sourceEntity, float originalPitch) {
        AimRotation aim = cachedParticleAim(sourceEntity);
        return aim != null ? aim.pitch() : originalPitch;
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
