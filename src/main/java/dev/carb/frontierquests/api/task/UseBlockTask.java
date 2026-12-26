package dev.carb.frontierquests.api.task;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.ValidationContext;
import dev.carb.frontierquests.api.match.ItemMatcher;
import dev.carb.frontierquests.api.match.RegistryMatcher;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;

/**
 * Right-click a block (optionally one at {@code pos}, optionally holding {@code item}).
 * <p>JSON fields: "block", "pos" (optional), "item" (optional item matcher).
 */
public record UseBlockTask(RegistryMatcher<Block> block, Optional<BlockPos> pos, Optional<ItemMatcher> item) implements TaskDef {
    public static final TaskType<UseBlockTask> TYPE = new TaskType<>(FrontierQuests.id("use_block"), RecordCodecBuilder.mapCodec(i -> i.group(
            RegistryMatcher.BLOCK.fieldOf("block").forGetter(UseBlockTask::block),
            BlockPos.CODEC.optionalFieldOf("pos").forGetter(UseBlockTask::pos),
            ItemMatcher.CODEC.optionalFieldOf("item").forGetter(UseBlockTask::item)
    ).apply(i, UseBlockTask::new)));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public void validate(ValidationContext ctx) {
        ctx.ref(block);
        item.ifPresent(m -> ctx.ref(m.item()));
    }
}
