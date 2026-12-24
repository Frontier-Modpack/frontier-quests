package dev.carb.frontierquests.api;

import dev.carb.frontierquests.api.quest.Quest;

public final class OfferSlots {
    @FunctionalInterface
    public interface Rule {
        int slot(Quest quest);
    }

    public static final Rule DEFAULT = quest -> quest.main() ? 0 : 1;

    private static volatile Rule rule = DEFAULT;

    private OfferSlots() {}

    public static void set(Rule newRule) {
        rule = newRule == null ? DEFAULT : newRule;
    }

    public static int of(Quest quest) {
        return rule.slot(quest);
    }
}
