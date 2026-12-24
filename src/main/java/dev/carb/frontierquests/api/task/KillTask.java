package dev.carb.frontierquests.api.task;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.ValidationContext;
import dev.carb.frontierquests.api.match.ItemMatcher;
import dev.carb.frontierquests.api.match.RegistryMatcher;
import dev.carb.frontierquests.api.quest.Codecs;
import java.util.Optional;
import net.minecraft.world.entity.EntityType;

public record KillTask(RegistryMatcher<EntityType<?>> entity, int count, Optional<ItemMatcher> weapon) implements TaskDef {
    public static final TaskType<KillTask> TYPE = new TaskType<>(FrontierQuests.id("kill"), RecordCodecBuilder.mapCodec(i -> i.group(
            RegistryMatcher.ENTITY.fieldOf("entity").forGetter(KillTask::entity),
            Codecs.COUNT.optionalFieldOf("count", 1).forGetter(KillTask::count),
            ItemMatcher.CODEC.optionalFieldOf("weapon").forGetter(KillTask::weapon)
    ).apply(i, KillTask::new)));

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
        ctx.ref(entity);
        weapon.ifPresent(m -> ctx.ref(m.item()));
    }
}
