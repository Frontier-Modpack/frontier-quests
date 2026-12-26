package dev.carb.frontierquests.api.event;

import dev.carb.frontierquests.api.quest.Quest;
import java.util.UUID;
import net.neoforged.bus.api.Event;

/** Posted on {@code NeoForge.EVENT_BUS} when a quest has just become OFFERED to an owner (its giver has a new quest). */
public class QuestOfferedEvent extends Event {
    private final UUID owner;
    private final Quest quest;

    public QuestOfferedEvent(UUID owner, Quest quest) {
        this.owner = owner;
        this.quest = quest;
    }

    /** The id of the player the quest is offered to. */
    public UUID getOwner() {
        return owner;
    }

    public Quest getQuest() {
        return quest;
    }
}
