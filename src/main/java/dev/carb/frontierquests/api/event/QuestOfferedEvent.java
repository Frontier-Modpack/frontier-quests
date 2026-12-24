package dev.carb.frontierquests.api.event;

import dev.carb.frontierquests.api.quest.Quest;
import java.util.UUID;
import net.neoforged.bus.api.Event;

public class QuestOfferedEvent extends Event {
    private final UUID owner;
    private final Quest quest;

    public QuestOfferedEvent(UUID owner, Quest quest) {
        this.owner = owner;
        this.quest = quest;
    }

    public UUID getOwner() {
        return owner;
    }

    public Quest getQuest() {
        return quest;
    }
}
