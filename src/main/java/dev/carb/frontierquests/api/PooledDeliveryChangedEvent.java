package dev.carb.frontierquests.api;

import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.Event;

/** A shared delivery changed; refresh open views of this quest. Posted on the server thread. */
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
