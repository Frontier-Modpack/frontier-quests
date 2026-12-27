package dev.carb.frontierquests.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

/**
 * What a quest asks for: the data of one task. Definitions are immutable records; the runtime that watches
 * the world for them lives elsewhere and keys on the definition's class or its {@link #type()}.
 */
public interface TaskDef {
    /** Flat JSON: the {@code type} field plus the type's own fields. */
    MapCodec<TaskDef> MAP_CODEC = QuestRegistries.TASKS.codec().dispatchMap("type", TaskDef::type, TaskType::codec);
    Codec<TaskDef> CODEC = MAP_CODEC.codec();

    TaskType<?> type();

    /** How much progress completes the task (a count, or 1 for a yes/no task). */
    default long target() {
        return 1;
    }

    /**
     * Whether the player is told with a toast when this task is done and the quest goes on. False for the tasks that are
     * about having or handing over items, and for the ones that another notice already tells.
     */
    default boolean announced() {
        return true;
    }

    /** Whether being somewhere is what the task asks: its toast says "Place found". */
    default boolean aboutPlace() {
        return false;
    }

    /** Reports problems in this definition to the validator ({@code /fq validate}). */
    default void validate(ValidationContext ctx) {}
}
