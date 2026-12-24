package dev.carb.frontierquests.api.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.api.TaskDef;

public record StartTrigger(TaskDef def, double chance) {
    public static final Codec<StartTrigger> CODEC = RecordCodecBuilder.create(i -> i.group(
            TaskDef.MAP_CODEC.forGetter(StartTrigger::def),
            Codec.DOUBLE.optionalFieldOf("chance", 1.0).forGetter(StartTrigger::chance)
    ).apply(i, StartTrigger::new));
}
