package dev.carb.frontierquests.api.quest;

import java.util.List;

public record QuestDelivery(Quest quest, List<TaskDelivery> tasks, boolean completed) {
    public boolean changed() {
        return completed || tasks.stream().anyMatch(t -> t.taken() > 0);
    }
}
