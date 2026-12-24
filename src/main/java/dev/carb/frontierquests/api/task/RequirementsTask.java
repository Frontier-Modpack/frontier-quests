package dev.carb.frontierquests.api.task;

import com.mojang.serialization.MapCodec;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;

public record RequirementsTask() implements TaskDef {
    public static final TaskType<RequirementsTask> TYPE =
            new TaskType<>(FrontierQuests.id("requirements"), MapCodec.unit(RequirementsTask::new));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }
}
