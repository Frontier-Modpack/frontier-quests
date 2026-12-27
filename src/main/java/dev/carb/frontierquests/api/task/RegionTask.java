package dev.carb.frontierquests.api.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;

/**
 * Enter a named region (town, field, claim): the regions come from the provider another mod sets. Done once entered
 * (leaving does not undo it).
 * <p>JSON fields: "id" (region id).
 */
public record RegionTask(String id) implements TaskDef {
    public static final TaskType<RegionTask> TYPE = new TaskType<>(FrontierQuests.id("region"), RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(RegionTask::id)
    ).apply(i, RegionTask::new)));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public boolean aboutPlace() {
        return true;
    }
}
