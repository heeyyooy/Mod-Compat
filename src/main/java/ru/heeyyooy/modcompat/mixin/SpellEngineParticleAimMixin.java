package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Spell Engine serializes particle yaw/pitch on the server before the particle direction is
 * calculated on the client. Correct those angles at the client conversion point so the local
 * player's own spell and melee particles use the captured Orbit Camera aim, not movement yaw.
 */
@Pseudo
@Mixin(targets = "net.spell_engine.fx.ParticleHelper", remap = false)
public abstract class SpellEngineParticleAimMixin {
    @ModifyArgs(
            method = "convertToInstructions",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/spell_engine/fx/ParticleHelper;emit(JLnet/minecraft/world/phys/Vec3;FFLnet/spell_engine/api/spell/fx/ParticleGroup;FZLnet/minecraft/world/entity/Entity;Ljava/util/List;)V",
                    remap = false
            ),
            remap = false,
            require = 0
    )
    private static void modcompat$useOrbitCameraAnglesForParticleBatch(Args args) {
        Entity sourceEntity = (Entity) args.get(8);
        if (sourceEntity == null) {
            return;
        }

        float yaw = ((Number) args.get(3)).floatValue();
        float pitch = ((Number) args.get(4)).floatValue();
        args.set(3, SwivelAimBridge.particleYaw(sourceEntity, yaw));
        args.set(4, SwivelAimBridge.particlePitch(sourceEntity, pitch));
    }

    /**
     * Correct the actual player-anchored particle entry point used by
     * AbstractClientPlayerEntityMixin.updateSpellCastAnimationsOnTick:
     * ParticleHelper.play(world, player, player.getYaw(), player.getPitch(), batch).
     *
     * The previous hook targeted the lower-level overload and could miss this cast path.
     */
    @ModifyArgs(
            method = "play(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;FFLnet/spell_engine/api/spell/fx/ParticleGroup;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/spell_engine/fx/ParticleHelper;play(Lnet/minecraft/world/level/Level;JLnet/minecraft/world/phys/Vec3;FFFLnet/spell_engine/api/spell/fx/ParticleGroup;Lnet/minecraft/world/entity/Entity;)V",
                    remap = false
            ),
            remap = false,
            require = 1
    )
    private static void modcompat$fixPlayerAnchoredParticleAim(Args args) {
        Entity sourceEntity = (Entity) args.get(7);
        if (sourceEntity == null) {
            return;
        }

        float yaw = ((Number) args.get(4)).floatValue();
        float pitch = ((Number) args.get(5)).floatValue();
        float[] rotation = SwivelAimBridge.localPlayerParticleRotation(
                sourceEntity, yaw, pitch);
        args.set(4, rotation[0]);
        args.set(5, rotation[1]);
    }

    /**
     * Spell Engine's client cast animation path calls ParticleHelper.play with player.getYaw()
     * on every tick. Swivel intentionally changes that yaw to the movement direction, so fix
     * those local cast-particle angles before ParticleHelper computes their velocity.
     */
    @ModifyArgs(
            method = "play(Lnet/minecraft/world/level/Level;JLnet/minecraft/world/phys/Vec3;FFFLnet/spell_engine/api/spell/fx/ParticleGroup;Lnet/minecraft/world/entity/Entity;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/spell_engine/fx/ParticleHelper;emit(JLnet/minecraft/world/phys/Vec3;FFLnet/spell_engine/api/spell/fx/ParticleGroup;FZLnet/minecraft/world/entity/Entity;Ljava/util/List;)V",
                    remap = false
            ),
            remap = false,
            require = 0
    )
    private static void modcompat$useOrbitAimForLocalCastParticles(Args args) {
        Entity sourceEntity = (Entity) args.get(8);
        if (sourceEntity == null) {
            return;
        }

        float yaw = ((Number) args.get(3)).floatValue();
        float pitch = ((Number) args.get(4)).floatValue();
        float[] rotation = SwivelAimBridge.localPlayerParticleRotation(
                sourceEntity, yaw, pitch);
        args.set(3, rotation[0]);
        args.set(4, rotation[1]);
    }
}
