package dev.carb.frontierquests.api.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.api.TaskDef;

/**
 * An event that gives the quest, already accepted, instead of an NPC offering it: a task definition used as
 * a trigger, with the probability that the event gives it ({@code chance}, 0 to 1, default 1). The range is
 * checked by the validator, not the codec.
 */
public record StartTrigger(TaskDef def, double chance) {
    public static final Codec<StartTrigger> CODEC = RecordCodecBuilder.create(i -> i.group(
            TaskDef.MAP_CODEC.forGetter(StartTrigger::def),
            Codec.DOUBLE.optionalFieldOf("chance", 1.0).forGetter(StartTrigger::chance)
    ).apply(i, StartTrigger::new));
}
