package dev.carb.frontierquests.api.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.ValidationContext;
import dev.carb.frontierquests.api.match.RegistryMatcher;
import dev.carb.frontierquests.api.quest.Codecs;
import dev.carb.frontierquests.api.match.Area;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * Place blocks. With {@code "pos": [x,y,z]} (and {@code "radius"}, default 3, like {@code location}) only blocks
 * placed inside that cube of {@code dimension} (default overworld) count.
 * <p>JSON fields: "block", "count" (default 1), "pos", "radius", "dimension".
 */
public record PlaceBlockTask(RegistryMatcher<Block> block, int count, Optional<BlockPos> pos, int radius,
                             ResourceKey<Level> dimension) implements TaskDef {
    public static final TaskType<PlaceBlockTask> TYPE = new TaskType<>(FrontierQuests.id("place_block"), RecordCodecBuilder.mapCodec(i -> i.group(
            RegistryMatcher.BLOCK.fieldOf("block").forGetter(PlaceBlockTask::block),
            Codecs.COUNT.optionalFieldOf("count", 1).forGetter(PlaceBlockTask::count),
            BlockPos.CODEC.optionalFieldOf("pos").forGetter(PlaceBlockTask::pos),
            Codec.intRange(0, 512).optionalFieldOf("radius", 3).forGetter(PlaceBlockTask::radius),
            Level.RESOURCE_KEY_CODEC.optionalFieldOf("dimension", Level.OVERWORLD).forGetter(PlaceBlockTask::dimension)
    ).apply(i, PlaceBlockTask::new)));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public long target() {
        return count;
    }

    /** Whether a block placed at this position of this dimension is inside the task's area (always, without a {@code pos}). */
    public boolean contains(ResourceKey<Level> placedIn, BlockPos placedAt) {
        return pos.isEmpty() || dimension.equals(placedIn) && Area.around(pos.get(), radius).contains(placedAt);
    }

    @Override
    public void validate(ValidationContext ctx) {
        ctx.ref(block);
        if (pos.isEmpty() && (radius != 3 || !dimension.equals(Level.OVERWORLD)))
            ctx.error("place_block: \"radius\" and \"dimension\" need a \"pos\" to be the centre of the area");
    }
}
