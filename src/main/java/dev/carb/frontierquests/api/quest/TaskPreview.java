package dev.carb.frontierquests.api.quest;

/**
 * One task of a quest as the Deliver tooltip shows it: how much the player has, has delivered, and must deliver.
 * {@code reached}: the player may read this task now, as in the journal; see
 * {@link dev.carb.frontierquests.api.view.QuestInfo#shownTasks}.
 */
public record TaskPreview(int task, long have, long progress, long target, boolean consume, boolean reached) {
    /** A task the player can already read. */
    public TaskPreview(int task, long have, long progress, long target, boolean consume) {
        this(task, have, progress, target, consume, true);
    }

    public long missing() {
        return Math.max(0, target - progress);
    }
}
