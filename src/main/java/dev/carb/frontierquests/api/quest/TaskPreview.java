package dev.carb.frontierquests.api.quest;

public record TaskPreview(int task, long have, long progress, long target, boolean consume, boolean reached) {
    public TaskPreview(int task, long have, long progress, long target, boolean consume) {
        this(task, have, progress, target, consume, true);
    }

    public long missing() {
        return Math.max(0, target - progress);
    }
}
