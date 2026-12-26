package dev.carb.frontierquests.api.quest;

import java.util.List;

/** The outcome of a Deliver click: the active delivery quests of the giver, in book order. */
public record DeliverResult(List<QuestDelivery> quests) {
    /** Whether anything was handed over or any quest completed. */
    public boolean changed() {
        return quests.stream().anyMatch(QuestDelivery::changed);
    }

    public List<Quest> completed() {
        return quests.stream().filter(QuestDelivery::completed).map(QuestDelivery::quest).toList();
    }
}
