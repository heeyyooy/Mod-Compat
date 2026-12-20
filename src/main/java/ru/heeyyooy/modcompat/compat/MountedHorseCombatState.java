package ru.heeyyooy.modcompat.compat;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec2;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Client-side separation between the horse's steering rotation and the rider's temporary
 * combat pose. The rider's entity yaw remains the horse heading; aim yaw/pitch are model-only.
 */
public final class MountedHorseCombatState {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int DISCRETE_ACTION_GRACE_TICKS = 8;
    private static final Map<StateKey, State> STATES = new HashMap<>();
    private static int lastClientControlLogTick = Integer.MIN_VALUE;

    private record StateKey(UUID playerId, boolean clientSide) {
    }

    private record State(
            UUID horseId,
            float horseYaw,
            float horsePitch,
            float aimYaw,
            float aimPitch,
            int expiryTick
    ) {
    }

    private MountedHorseCombatState() {
    }

    /** Starts or extends an action, preserving the original mount heading. */
    public static void begin(Player rider, int graceTicks) {
        if (rider == null) {
            return;
        }

        State current = getState(rider);
        boolean sameActiveHorse = current != null
                && rider.getVehicle() instanceof AbstractHorse horse
                && current.horseId().equals(horse.getUUID())
                && rider.tickCount <= current.expiryTick();
        float aimYaw = sameActiveHorse ? current.aimYaw() : rider.getYRot();
        float aimPitch = sameActiveHorse ? current.aimPitch() : rider.getXRot();
        begin(rider, graceTicks, aimYaw, aimPitch);
    }

    /** Starts or refreshes the independent body/head pose using the current camera aim. */
    public static void begin(Player rider, int graceTicks, float aimYaw, float aimPitch) {
        if (rider == null || graceTicks <= 0
                || !(rider.getVehicle() instanceof AbstractHorse horse)
                || !Float.isFinite(aimYaw) || !Float.isFinite(aimPitch)) {
            return;
        }

        StateKey key = key(rider);
        int expiry = rider.tickCount + Math.max(graceTicks, DISCRETE_ACTION_GRACE_TICKS);
        synchronized (STATES) {
            State current = STATES.get(key);
            if (current == null
                    || !current.horseId().equals(horse.getUUID())
                    || rider.tickCount > current.expiryTick()) {
                STATES.put(key, new State(
                        horse.getUUID(),
                        horse.getYRot(),
                        horse.getXRot(),
                        aimYaw,
                        aimPitch,
                        expiry
                ));
                return;
            }

            // Do not replace the horse heading with the temporary rider aim.
            STATES.put(key, new State(
                    current.horseId(),
                    current.horseYaw(),
                    current.horsePitch(),
                    aimYaw,
                    aimPitch,
                    Math.max(current.expiryTick(), expiry)
            ));
        }
    }

    /**
     * Updates only the independent mount heading on the client. The rider's Orbit aim and
     * the action-state expiry remain unchanged.
     */
    public static void updateSteeringYaw(Player rider, float horseYaw, float horsePitch) {
        if (rider == null || !Float.isFinite(horseYaw) || !Float.isFinite(horsePitch)
                || !(rider.getVehicle() instanceof AbstractHorse horse)) {
            return;
        }

        StateKey key = key(rider);
        synchronized (STATES) {
            State current = STATES.get(key);
            if (current == null || !current.horseId().equals(horse.getUUID())
                    || rider.tickCount > current.expiryTick()) {
                return;
            }

            STATES.put(key, new State(
                    current.horseId(),
                    horseYaw,
                    horsePitch,
                    current.aimYaw(),
                    current.aimPitch(),
                    current.expiryTick()
            ));
        }
    }

    /**
     * Applies the latest client steering heading on the logical server while preserving the
     * independent rider aim and the original action-state timeout.
     */
    public static void synchronizeFromClient(
            Player rider, float horseYaw, float horsePitch, int graceTicks) {
        if (rider == null || graceTicks <= 0
                || !Float.isFinite(horseYaw) || !Float.isFinite(horsePitch)
                || !(rider.getVehicle() instanceof AbstractHorse horse)) {
            return;
        }

        StateKey key = key(rider);
        synchronized (STATES) {
            State current = STATES.get(key);
            boolean sameHorse = current != null
                    && current.horseId().equals(horse.getUUID())
                    && rider.tickCount <= current.expiryTick();
            float aimYaw = sameHorse ? current.aimYaw() : rider.getYRot();
            float aimPitch = sameHorse ? current.aimPitch() : rider.getXRot();
            int expiryTick = sameHorse
                    ? current.expiryTick()
                    : rider.tickCount + Math.max(graceTicks, DISCRETE_ACTION_GRACE_TICKS);
            STATES.put(key, new State(
                    horse.getUUID(),
                    horseYaw,
                    horsePitch,
                    aimYaw,
                    aimPitch,
                    expiryTick
            ));
        }
    }

    /**
     * Rotation returned to AbstractHorse.tickControlled. It is the saved horse rotation,
     * never the rider's current combat aim.
     */
    public static Vec2 controlledRotation(AbstractHorse horse, Player rider) {
        State state = getActiveState(horse, rider);
        if (state == null) {
            return null;
        }
        if (rider.level().isClientSide
                && (lastClientControlLogTick == Integer.MIN_VALUE
                || rider.tickCount < lastClientControlLogTick
                || rider.tickCount - lastClientControlLogTick >= 4)) {
            lastClientControlLogTick = rider.tickCount;
            LOGGER.info(
                    "[Mod Compat][Horse Steering] stage=GET_RIDDEN_ROTATION_OVERRIDE tick={} "
                            + "riderYaw={} liveHorseYaw={} returnedPitchYaw=({}, {}) "
                            + "savedHorseYaw={} savedHorsePitch={} expiryTick={} "
                            + "reason=controlledRotation_returns_captured_horse_heading",
                    rider.tickCount,
                    rider.getYRot(),
                    horse.getYRot(),
                    state.horsePitch(), state.horseYaw(),
                    state.horseYaw(), state.horsePitch(), state.expiryTick()
            );
        }
        return new Vec2(state.horsePitch(), state.horseYaw());
    }

    /** Returns temporary (pitch, yaw) for the rider model, or null outside combat. */
    public static Vec2 aimRotation(AbstractHorse horse, Player rider) {
        State state = getActiveState(horse, rider);
        if (state == null) {
            return null;
        }
        return new Vec2(state.aimPitch(), state.aimYaw());
    }

    /** True while AbstractHorse.positionRider should preserve the rider's independent pose. */
    public static boolean isActive(Entity vehicle, Entity passenger) {
        if (!(vehicle instanceof AbstractHorse horse)
                || !(passenger instanceof Player rider)) {
            return false;
        }
        return getActiveState(horse, rider) != null;
    }

    private static State getActiveState(AbstractHorse horse, Player rider) {
        if (horse == null || rider == null || rider.getVehicle() != horse) {
            return null;
        }

        StateKey key = key(rider);
        synchronized (STATES) {
            State state = STATES.get(key);
            if (state == null || !state.horseId().equals(horse.getUUID())) {
                if (state != null) {
                    STATES.remove(key);
                }
                return null;
            }

            if (rider.tickCount > state.expiryTick()) {
                STATES.remove(key);
                restoreRiderPose(rider, horse, state);
                return null;
            }
            return state;
        }
    }

    public static void clear(Player rider) {
        if (rider == null) {
            return;
        }
        synchronized (STATES) {
            STATES.remove(key(rider));
        }
    }

    private static State getState(Player rider) {
        synchronized (STATES) {
            return STATES.get(key(rider));
        }
    }

    private static StateKey key(Player rider) {
        return new StateKey(rider.getUUID(), rider.level().isClientSide);
    }

    private static void restoreRiderPose(Player rider, AbstractHorse horse, State state) {
        float yaw = horse.getYRot();
        rider.setYRot(yaw);
        rider.yRotO = yaw;
        if (rider instanceof LivingEntity living) {
            living.setYHeadRot(yaw);
            living.setYBodyRot(yaw);
        }
    }
}
