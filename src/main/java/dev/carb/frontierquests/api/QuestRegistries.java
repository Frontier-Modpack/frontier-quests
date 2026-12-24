package dev.carb.frontierquests.api;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.match.ItemPredicateType;

public final class QuestRegistries {
    public static final TypeRegistry<TaskType<?>> TASKS =
            new TypeRegistry<>("task", FrontierQuests.MODID, TaskType::id);
    public static final TypeRegistry<RewardType<?>> REWARDS =
            new TypeRegistry<>("reward", FrontierQuests.MODID, RewardType::id);
    public static final TypeRegistry<ConditionType<?>> CONDITIONS =
            new TypeRegistry<>("condition", FrontierQuests.MODID, ConditionType::id);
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
