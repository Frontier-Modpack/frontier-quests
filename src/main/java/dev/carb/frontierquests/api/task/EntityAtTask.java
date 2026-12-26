package dev.carb.frontierquests.api.task;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.ValidationContext;
import dev.carb.frontierquests.api.match.Area;
import dev.carb.frontierquests.api.match.RegistryMatcher;
import java.util.List;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

import dev.carb.frontierquests.api.ConditionDef;

/**
 * An entity of a type is inside an area and satisfies every condition (for instance a train with a player aboard).
 * <p>JSON fields: "entity", the area fields of {@link Area}, "dimension" (default overworld), "conditions" (condition list).
 */
public record EntityAtTask(RegistryMatcher<EntityType<?>> entity, Area area, ResourceKey<Level> dimension,
                           List<ConditionDef> conditions) implements TaskDef {
    public static final TaskType<EntityAtTask> TYPE = new TaskType<>(FrontierQuests.id("entity_at"), RecordCodecBuilder.mapCodec(i -> i.group(
            RegistryMatcher.ENTITY.fieldOf("entity").forGetter(EntityAtTask::entity),
            Area.MAP_CODEC.forGetter(EntityAtTask::area),
            Level.RESOURCE_KEY_CODEC.optionalFieldOf("dimension", Level.OVERWORLD).forGetter(EntityAtTask::dimension),
            ConditionDef.CODEC.listOf().optionalFieldOf("conditions", List.of()).forGetter(EntityAtTask::conditions)
    ).apply(i, EntityAtTask::new)));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public void validate(ValidationContext ctx) {
        ctx.ref(entity);
        conditions.forEach(c -> c.validate(ctx));
    }
}
