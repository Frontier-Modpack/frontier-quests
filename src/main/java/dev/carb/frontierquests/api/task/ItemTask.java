package dev.carb.frontierquests.api.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.ValidationContext;
import dev.carb.frontierquests.api.match.ItemMatcher;
import dev.carb.frontierquests.api.quest.Codecs;
import java.util.Optional;

public record ItemTask(ItemMatcher item, int count, Optional<Boolean> consume) implements TaskDef {
    public static final TaskType<ItemTask> TYPE = new TaskType<>(FrontierQuests.id("item"), RecordCodecBuilder.mapCodec(i -> i.group(
            ItemMatcher.CODEC.fieldOf("item").forGetter(ItemTask::item),
            Codecs.COUNT.optionalFieldOf("count", 1).forGetter(ItemTask::count),
            Codec.BOOL.optionalFieldOf("consume").forGetter(ItemTask::consume)
    ).apply(i, ItemTask::new)));

    public ItemTask(ItemMatcher item, int count) {
        this(item, count, Optional.empty());
    }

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
