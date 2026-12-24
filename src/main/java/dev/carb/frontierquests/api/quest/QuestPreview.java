package dev.carb.frontierquests.api.quest;

import dev.carb.frontierquests.progress.QuestStates;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

public record QuestPreview(Quest quest, boolean consume, List<TaskPreview> tasks, boolean closesHere) {
    public List<TaskPreview> shownTasks() {
        return tasks.stream().filter(TaskPreview::reached).toList();
    }

    public boolean ready(ServerPlayer player) {
        return closesHere && QuestStates.areTasksDone(player.server, player.getUUID(), quest);
    }
}
