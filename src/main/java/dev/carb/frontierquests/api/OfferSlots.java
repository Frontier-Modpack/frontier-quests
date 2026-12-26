package dev.carb.frontierquests.api;

import dev.carb.frontierquests.api.quest.Quest;

/**
 * Which place a new offer takes with its giver: a giver shows at most
 * one new offer per place, the freshest, and the others wait behind it ({@link dev.carb.frontierquests.progress.OfferLimit}).
 * The places are the colours of the mark over the giver, which the mod that draws the marks decides: it
 * registers its rule at startup (for example one colour for the main road, one for trades, one for the rest).
 * Without a rule the
 * engine keeps two places, the main road and everything else. A place is any number: only equal or different counts.
 */
public final class OfferSlots {
    /** The place of a quest. Called for new offers only (never for a repeatable or an event quest). */
    @FunctionalInterface
    public interface Rule {
        int slot(Quest quest);
    }

    /** The main road (0) and every other quest (1). */
    public static final Rule DEFAULT = quest -> quest.main() ? 0 : 1;

    private static volatile Rule rule = DEFAULT;

    private OfferSlots() {}

    /** Sets the rule of the places (once, at startup); null puts back {@link #DEFAULT}. */
    public static void set(Rule newRule) {
        rule = newRule == null ? DEFAULT : newRule;
    }

    public static int of(Quest quest) {
        return rule.slot(quest);
    }
}
