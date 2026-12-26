package dev.carb.frontierquests.net;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** Sending to a player, skipping the ones that cannot receive (fake players of the tests and of machines). */
public final class Net {
    private Net() {}

    public static boolean canReceive(ServerPlayer player) {
        return !(player instanceof FakePlayer) && player.connection != null;
    }

    /** Sends the payload if the player's connection has its channel (a mock player of a test has none). */
    public static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (canReceive(player) && player.connection.hasChannel(payload.type()))
            PacketDistributor.sendToPlayer(player, payload);
    }
}
