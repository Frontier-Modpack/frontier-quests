package dev.carb.frontierquests.api.task;

import com.mojang.serialization.MapCodec;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;

/**
 * A {@code start} trigger only: the quest starts by itself, already accepted, as soon as its own requirements
 * ({@code requires}, {@code requires_any}, {@code requires_change}...) are met. Looked at when a quest it
 * requires is taken or completed, at login and at the rare sweep of {@code QuestRuntime}, never every tick.
 * <p>JSON fields: no fields.
 */
public record RequirementsTask() implements TaskDef {
    public static final TaskType<RequirementsTask> TYPE =
            new TaskType<>(FrontierQuests.id("requirements"), MapCodec.unit(RequirementsTask::new));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public boolean announced() {
        return false;
    }
}
