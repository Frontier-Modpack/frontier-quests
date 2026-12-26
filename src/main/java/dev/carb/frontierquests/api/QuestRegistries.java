package dev.carb.frontierquests.api;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.match.ItemPredicateType;

/**
 * The registries of task, reward, condition and item predicate types. Another mod adds its own in its constructor or in
 * {@code FMLCommonSetupEvent} (before mod loading completes):
 * <pre>{@code QuestRegistries.TASKS.register(new TaskType<>(id("region"), MyTask.CODEC));}</pre>
 * In JSON a type of this mod is written short ({@code "type": "item"}), any other with its namespace
 * ({@code "type": "frontier_create:train"}).
 */
public final class QuestRegistries {
    public static final TypeRegistry<TaskType<?>> TASKS =
            new TypeRegistry<>("task", FrontierQuests.MODID, TaskType::id);
    public static final TypeRegistry<RewardType<?>> REWARDS =
            new TypeRegistry<>("reward", FrontierQuests.MODID, RewardType::id);
    public static final TypeRegistry<ConditionType<?>> CONDITIONS =
            new TypeRegistry<>("condition", FrontierQuests.MODID, ConditionType::id);
    /** Extra conditions on items ({@code "predicates"} of an item matcher or a deliver task); register them on both sides. */
    public static final TypeRegistry<ItemPredicateType<?>> ITEM_PREDICATES =
            new TypeRegistry<>("item predicate", FrontierQuests.MODID, ItemPredicateType::id);

    private QuestRegistries() {}

    public static void freeze() {
        TASKS.freeze();
        REWARDS.freeze();
        CONDITIONS.freeze();
        ITEM_PREDICATES.freeze();
    }
}
