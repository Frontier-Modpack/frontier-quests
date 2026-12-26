package dev.carb.frontierquests.api.quest;

import java.util.List;

/** What one quest received, and whether that finished it. */
public record QuestDelivery(Quest quest, List<TaskDelivery> tasks, boolean completed) {
    public boolean changed() {
        return completed || tasks.stream().anyMatch(t -> t.taken() > 0);
    }
}
