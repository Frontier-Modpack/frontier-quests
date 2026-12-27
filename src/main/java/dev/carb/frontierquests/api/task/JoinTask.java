package dev.carb.frontierquests.api.task;

import com.mojang.serialization.MapCodec;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;

/**
 * The first time the player joins the server. Mostly a {@code start} trigger.
 * <p>JSON fields: no fields.
 */
public record JoinTask() implements TaskDef {
    public static final TaskType<JoinTask> TYPE = new TaskType<>(FrontierQuests.id("join"), MapCodec.unit(JoinTask::new));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public boolean announced() {
        return false;
    }
}
