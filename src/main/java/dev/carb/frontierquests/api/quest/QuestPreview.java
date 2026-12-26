package dev.carb.frontierquests.api.quest;

import dev.carb.frontierquests.progress.QuestStates;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code consume}: the giver takes the items of at least one task (see {@link TaskPreview#consume}).
 * {@code closesHere}: this NPC closes the quest once its tasks are done (its giver or that giver's stand-in, or
 * anybody for a quest without a giver); false when it only takes the items of a task that names it.
 */
public record QuestPreview(Quest quest, boolean consume, List<TaskPreview> tasks, boolean closesHere) {
    /** The tasks the player may read now (not the deliveries kept for their turn): what the Deliver button shows. */
    public List<TaskPreview> shownTasks() {
        return tasks.stream().filter(TaskPreview::reached).toList();
    }

    /** Whether handing in here now completes the quest: its tasks are done and this NPC closes it. */
    public boolean ready(ServerPlayer player) {
        return closesHere && QuestStates.areTasksDone(player.server, player.getUUID(), quest);
    }
}
