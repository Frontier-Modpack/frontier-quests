package dev.carb.frontierquests.api.event;

import dev.carb.frontierquests.api.quest.Quest;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/**
 * Posted on {@code NeoForge.EVENT_BUS} when an owner completes a quest. {@code completer} is the one player
 * the rewards go to (the one who did the last task or made the delivery). Merges of old shared progress never post it: the
 * quests they copy arrive already claimed.
 */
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

    /** The id of the player the quest was completed for. */
    public UUID getOwner() {
        return owner;
    }
}
