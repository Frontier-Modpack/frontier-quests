package dev.carb.frontierquests.api;

import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.Event;

public final class PooledDeliveryChangedEvent extends Event {
    private final MinecraftServer server;
    private final String questId;
    public PooledDeliveryChangedEvent(MinecraftServer server, String questId) {
        this.server = server;
        this.questId = questId;
    }
    public MinecraftServer server() { return server; }
    public String questId() { return questId; }
}
