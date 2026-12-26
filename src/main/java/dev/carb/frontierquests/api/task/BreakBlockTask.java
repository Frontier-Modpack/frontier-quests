package dev.carb.frontierquests.api.task;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.ValidationContext;
import dev.carb.frontierquests.api.match.RegistryMatcher;
import dev.carb.frontierquests.api.quest.Codecs;
import net.minecraft.world.level.block.Block;

/**
 * Break blocks (deposit mining counts too).
 * <p>JSON fields: "block" (block id or #tag), "count" (default 1).
 */
public record BreakBlockTask(RegistryMatcher<Block> block, int count) implements TaskDef {
    public static final TaskType<BreakBlockTask> TYPE = new TaskType<>(FrontierQuests.id("break_block"), RecordCodecBuilder.mapCodec(i -> i.group(
            RegistryMatcher.BLOCK.fieldOf("block").forGetter(BreakBlockTask::block),
            Codecs.COUNT.optionalFieldOf("count", 1).forGetter(BreakBlockTask::count)
    ).apply(i, BreakBlockTask::new)));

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
        ctx.ref(block);
    }
}
