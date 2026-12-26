package dev.carb.frontierquests.api.task;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Have an advancement, also one earned before the quest was taken.
 * <p>JSON fields: "advancement" (id).
 */
public record AdvancementTask(ResourceLocation advancement) implements TaskDef {
    public static final TaskType<AdvancementTask> TYPE = new TaskType<>(FrontierQuests.id("advancement"), RecordCodecBuilder.mapCodec(i -> i.group(
            ResourceLocation.CODEC.fieldOf("advancement").forGetter(AdvancementTask::advancement)
    ).apply(i, AdvancementTask::new)));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    /** Whether the player has it now; false if there is no such advancement. */
    public boolean earnedBy(ServerPlayer player) {
        var holder = player.server.getAdvancements().get(advancement);
        return holder != null && player.getAdvancements().getOrStartProgress(holder).isDone();
    }
}
