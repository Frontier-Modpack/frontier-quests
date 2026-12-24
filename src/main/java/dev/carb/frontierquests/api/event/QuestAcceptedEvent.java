package dev.carb.frontierquests.api.event;

import dev.carb.frontierquests.api.quest.Quest;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

public class QuestAcceptedEvent extends Event {
    private final ServerPlayer player;
    private final Quest quest;
    private final UUID owner;

    public QuestAcceptedEvent(ServerPlayer player, Quest quest, UUID owner) {
        this.player = player;
        this.quest = quest;
        this.owner = owner;
    }

    public ServerPlayer getPlayer() {
        return player;
    }

    public Quest getQuest() {
        return quest;
    }

    public UUID getOwner() {
        return owner;
    }
}
