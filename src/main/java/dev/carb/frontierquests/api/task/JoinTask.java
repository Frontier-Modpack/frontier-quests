package dev.carb.frontierquests.api.task;

import com.mojang.serialization.MapCodec;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;

public record JoinTask() implements TaskDef {
    public static final TaskType<JoinTask> TYPE = new TaskType<>(FrontierQuests.id("join"), MapCodec.unit(JoinTask::new));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }
}
