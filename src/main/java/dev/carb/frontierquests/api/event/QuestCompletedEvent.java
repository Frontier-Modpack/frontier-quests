package dev.carb.frontierquests.api.event;

import dev.carb.frontierquests.api.quest.Quest;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

public class QuestCompletedEvent extends Event {
    private final ServerPlayer completer;
    private final Quest quest;
    private final UUID owner;

    public QuestCompletedEvent(ServerPlayer completer, Quest quest, UUID owner) {
        this.completer = completer;
        this.quest = quest;
        this.owner = owner;
    }

    public ServerPlayer getCompleter() {
        return completer;
    }

    public Quest getQuest() {
        return quest;
    }

    public UUID getOwner() {
        return owner;
    }
}
