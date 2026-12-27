package dev.carb.frontierquests.api.task;

import com.mojang.serialization.MapCodec;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;

/**
 * Ticked by hand in the journal (a read-only or lore quest).
 * <p>JSON fields: no fields.
 */
public record CheckmarkTask() implements TaskDef {
    public static final TaskType<CheckmarkTask> TYPE = new TaskType<>(FrontierQuests.id("checkmark"), MapCodec.unit(CheckmarkTask::new));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public boolean announced() {
        return false;
    }
}
