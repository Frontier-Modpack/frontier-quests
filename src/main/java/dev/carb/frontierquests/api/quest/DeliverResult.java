package dev.carb.frontierquests.api.quest;

import java.util.List;

public record DeliverResult(List<QuestDelivery> quests) {
    public boolean changed() {
        return quests.stream().anyMatch(QuestDelivery::changed);
    }

    public List<Quest> completed() {
        return quests.stream().filter(QuestDelivery::completed).map(QuestDelivery::quest).toList();
    }
}
