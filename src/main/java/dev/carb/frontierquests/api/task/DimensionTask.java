package dev.carb.frontierquests.api.task;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Travel to a dimension.
 * <p>JSON fields: "dimension" (id).
 */
public record DimensionTask(ResourceKey<Level> dimension) implements PlaceTask {
    public static final TaskType<DimensionTask> TYPE = new TaskType<>(FrontierQuests.id("dimension"), RecordCodecBuilder.mapCodec(i -> i.group(
            Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(DimensionTask::dimension)
    ).apply(i, DimensionTask::new)));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public boolean aboutPlace() {
        return true;
    }

    @Override
    public boolean holds(ServerPlayer player) {
        return player.level().dimension().equals(dimension);
    }
}
