package ru.heeyyooy.modcompat.compat;

import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import ru.heeyyooy.modcompat.ModCompat;

/**
 * Releases the server-side horse-heading override as soon as the rider stops attacking.
 * The existing combat-state payload remains unchanged for wire compatibility.
 */
public record MountedCombatReleasePayload() implements CustomPacketPayload {
    public static final Type<MountedCombatReleasePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ModCompat.MOD_ID, "mounted_combat_release"));
    private static final MountedCombatReleasePayload INSTANCE = new MountedCombatReleasePayload();
    public static final StreamCodec<ByteBuf, MountedCombatReleasePayload> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .optional()
                .playToServer(TYPE, STREAM_CODEC, (payload, context) ->
                        MountedHorseCombatState.releaseHeadingLock(context.player()));
    }

    /** Sends a one-shot release only when the remote server registered this optional channel. */
    public static void sendIfSupported() {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        var connection = minecraft.getConnection();
        if (player == null || connection == null || !connection.hasChannel(TYPE)) {
            return;
        }
        PacketDistributor.sendToServer(INSTANCE);
    }
}
