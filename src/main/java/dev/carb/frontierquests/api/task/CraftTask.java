package dev.carb.frontierquests.api.task;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.ValidationContext;
import dev.carb.frontierquests.api.match.ItemMatcher;
import dev.carb.frontierquests.api.quest.Codecs;

/**
 * Craft items by hand (machines do not count).
 * <p>JSON fields: "item" (item matcher), "count" (default 1).
 */
public record CraftTask(ItemMatcher item, int count) implements TaskDef {
    public static final TaskType<CraftTask> TYPE = new TaskType<>(FrontierQuests.id("craft"), RecordCodecBuilder.mapCodec(i -> i.group(
            ItemMatcher.CODEC.fieldOf("item").forGetter(CraftTask::item),
            Codecs.COUNT.optionalFieldOf("count", 1).forGetter(CraftTask::count)
    ).apply(i, CraftTask::new)));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public long target() {
        return count;
    }

    @Override
    public void validate(ValidationContext ctx) {
        ctx.ref(item.item());
    }
}
