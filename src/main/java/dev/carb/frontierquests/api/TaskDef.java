package dev.carb.frontierquests.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

public interface TaskDef {
    MapCodec<TaskDef> MAP_CODEC = QuestRegistries.TASKS.codec().dispatchMap("type", TaskDef::type, TaskType::codec);
    Codec<TaskDef> CODEC = MAP_CODEC.codec();

    TaskType<?> type();

    default long target() {
        return 1;
    }

    default void validate(ValidationContext ctx) {}
}
