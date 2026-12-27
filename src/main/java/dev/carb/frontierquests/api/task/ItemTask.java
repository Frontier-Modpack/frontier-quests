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

/**
 * Have the items in the inventory (a state task: checked on accept and when the inventory changes). In a
 * delivery quest ({@code deliver} field) it is handed to the giver instead, and {@code consume} overrides the
 * quest's {@code deliver.consume} for this task.
 * {@code used_up}: the tasks listed after this one use the items up (nails for the boards to nail), so once one of
 * them has moved this one stays done, whatever is left in the pockets. In a {@code sequence} that is always so.
 * <p>JSON fields: "item", "count" (default 1), "consume", "used_up" (default false).
 */
public record ItemTask(ItemMatcher item, int count, Optional<Boolean> consume, boolean usedUp) implements TaskDef {
    public static final TaskType<ItemTask> TYPE = new TaskType<>(FrontierQuests.id("item"), RecordCodecBuilder.mapCodec(i -> i.group(
            ItemMatcher.CODEC.fieldOf("item").forGetter(ItemTask::item),
            Codecs.COUNT.optionalFieldOf("count", 1).forGetter(ItemTask::count),
            Codec.BOOL.optionalFieldOf("consume").forGetter(ItemTask::consume),
            Codec.BOOL.optionalFieldOf("used_up", false).forGetter(ItemTask::usedUp)
    ).apply(i, ItemTask::new)));

    public ItemTask(ItemMatcher item, int count) {
        this(item, count, Optional.empty(), false);
    }

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public boolean announced() {
        return false;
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
