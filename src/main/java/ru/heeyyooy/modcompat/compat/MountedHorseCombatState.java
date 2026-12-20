package ru.heeyyooy.modcompat.compat;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.phys.Vec2;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Shared client/server state for preserving a horse's heading while its rider performs
 * an aimed combat action. This class deliberately has no client-only dependencies.
 */
public final class MountedHorseCombatState {
    private static final int INPUT_RELEASE_GRACE_TICKS = 6;
    private static final int DISCRETE_ACTION_GRACE_TICKS = 8;
    private static final Map<StateKey, State> STATES = new HashMap<>();

    private record StateKey(UUID playerId, boolean clientSide) {
    }

    private record State(UUID horseId, float horseYaw, float horsePitch, int expiryTick) {
    }

    private MountedHorseCombatState() {
    }

    /** Starts or extends an action without replacing the original horse heading. */
    public static void begin(Player rider, int graceTicks) {
        if (rider == null || graceTicks <= 0
                || !(rider.getVehicle() instanceof AbstractHorse horse)) {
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
                        expiry
                ));
                return;
            }

            STATES.put(key, new State(
                    current.horseId(),
                    current.horseYaw(),
                    current.horsePitch(),
                    Math.max(current.expiryTick(), expiry)
            ));
        }
    }

    /**
     * Returns the saved (pitch, yaw) rotation for AbstractHorse.tickControlled,
     * or null when no mounted combat action is active.
     */
    public static Vec2 controlledRotation(AbstractHorse horse, Player rider) {
        if (horse == null || rider == null || rider.getVehicle() != horse) {
            return null;
        }

        if (hasAimedActionInput(rider)) {
            begin(rider, INPUT_RELEASE_GRACE_TICKS);
        }

        StateKey key = key(rider);
        State state;
        synchronized (STATES) {
            state = STATES.get(key);
            if (state == null || !state.horseId().equals(horse.getUUID())) {
                if (state != null) {
                    STATES.remove(key);
                }
                return null;
            }

            if (rider.tickCount > state.expiryTick()) {
                STATES.remove(key);
                restoreRiderFacing(rider, horse);
                return new Vec2(horse.getXRot(), horse.getYRot());
            }
        }

        return new Vec2(state.horsePitch(), state.horseYaw());
    }

    /** True while the passenger pose should remain independent of the horse's body yaw. */
    public static boolean isActive(Entity vehicle, Entity passenger) {
        if (!(vehicle instanceof AbstractHorse horse)
                || !(passenger instanceof Player rider)
                || rider.getVehicle() != horse) {
            return false;
        }

        StateKey key = key(rider);
        synchronized (STATES) {
            State state = STATES.get(key);
            if (state == null || !state.horseId().equals(horse.getUUID())) {
                if (state != null) {
                    STATES.remove(key);
                }
                return false;
            }

            if (rider.tickCount > state.expiryTick()) {
                STATES.remove(key);
                restoreRiderFacing(rider, horse);
                return false;
            }
            return true;
        }
    }

    private static boolean hasAimedActionInput(Player rider) {
        if (rider.isUsingItem()) {
            UseAnim animation = rider.getUseItem().getUseAnimation();
            if (animation == UseAnim.BOW
                    || animation == UseAnim.CROSSBOW
                    || animation == UseAnim.SPEAR) {
                return true;
            }
        }

        // RPG Series exposes its active skill attack on the player. Keep this optional
        // through reflection so the compatibility mod does not require that dependency.
        try {
            Method getter = rider.getClass().getMethod("getCurrentSkillAttack");
            return getter.invoke(rider) != null;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return false;
        }
    }

    private static StateKey key(Player rider) {
        return new StateKey(rider.getUUID(), rider.level().isClientSide);
    }

    private static void restoreRiderFacing(Player rider, AbstractHorse horse) {
        float yaw = horse.getYRot();
        float pitch = horse.getXRot();
        rider.setYRot(yaw);
        rider.setXRot(pitch);
        rider.yRotO = yaw;
        rider.xRotO = pitch;
        if (rider instanceof LivingEntity living) {
            living.setYHeadRot(yaw);
            living.setYBodyRot(yaw);
        }
    }
}
