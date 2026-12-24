package dev.carb.frontierquests.api.task;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import net.minecraft.resources.ResourceLocation;

public record TriggerTask(ResourceLocation id) implements TaskDef {
    public static final TaskType<TriggerTask> TYPE = new TaskType<>(FrontierQuests.id("trigger"), RecordCodecBuilder.mapCodec(i -> i.group(
            ResourceLocation.CODEC.fieldOf("id").forGetter(TriggerTask::id)
    ).apply(i, TriggerTask::new)));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }
}
