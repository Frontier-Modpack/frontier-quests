package dev.carb.frontierquests.condition;

import dev.carb.frontierquests.api.QuestRegistries;

/** The condition types of Frontier Quests. */
public final class BuiltinConditions {
    private BuiltinConditions() {}

    public static void register() {
        QuestRegistries.CONDITIONS.register(TagCondition.TYPE);
    }
}
