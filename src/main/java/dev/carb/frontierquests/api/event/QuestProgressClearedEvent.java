package dev.carb.frontierquests.api.event;

import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.Event;

/** Posted after a successful abandon or administrative reset changes a player's quest status. */
public final class QuestProgressClearedEvent extends Event {
    private final MinecraftServer server;
    private final UUID owner;
    private final String questId;

    public QuestProgressClearedEvent(MinecraftServer server, UUID owner, String questId) {
        this.server = server;
        this.owner = owner;
        this.questId = questId;
    }
    public MinecraftServer server() { return server; }
    public UUID owner() { return owner; }
    public String questId() { return questId; }
}
