package dev.carb.frontierquests.net;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;

public final class Net {
    private Net() {}

    public static boolean canReceive(ServerPlayer player) {
        return !(player instanceof FakePlayer) && player.connection != null;
    }

    public static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (canReceive(player) && player.connection.hasChannel(payload.type()))
            PacketDistributor.sendToPlayer(player, payload);
    }
}
