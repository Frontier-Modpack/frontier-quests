package dev.carb.frontierquests.api.event;

import dev.carb.frontierquests.api.quest.Quest;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import org.jetbrains.annotations.Nullable;

/** A server-side query for extra availability rules. Cancelling keeps an unaccepted quest locked. */
public final class QuestAvailabilityEvent extends Event implements ICancellableEvent {
    private final MinecraftServer server;
    private final UUID player;
    private final Quest quest;
    private final @Nullable ServerPlayer entity;

    public QuestAvailabilityEvent(MinecraftServer server, UUID player, Quest quest) {
        this(server, player, quest, null);
    }

    public QuestAvailabilityEvent(MinecraftServer server, UUID player, Quest quest, @Nullable ServerPlayer entity) {
        this.server = server;
        this.player = player;
        this.quest = quest;
        this.entity = entity;
    }

    public MinecraftServer getServer() { return server; }
    public UUID getPlayer() { return player; }
    public Quest getQuest() { return quest; }
    public @Nullable ServerPlayer getPlayerEntity() {
        return entity != null ? entity : server.getPlayerList().getPlayer(player);
    }
}
