package dev.carb.frontierquests.api;

/**
 * Whether a giver offers at most one new quest per line ({@link dev.carb.frontierquests.progress.GiverOffers}): off in
 * the engine, so a pack that wants every unlocked quest on offer keeps it; Frontier turns it on at startup. With it on, of the
 * new offers a giver has in one line only the first is offered (a quest of the main road before the side work, then
 * the book's order); the others of that line are held, in neither the offers in front nor those waiting, and the next
 * one comes forward on its own once the first is taken and done.
 */
public final class OfferLines {
    private static volatile boolean onePerLine;
    private static volatile boolean onePerGiver;

    private OfferLines() {}

    /** Sets the rule (once, at startup). */
    public static void setOnePerLine(boolean on) {
        onePerLine = on;
    }

    public static boolean onePerLine() {
        return onePerLine;
    }

    /**
     * One side offer per giver: off
     * in the engine, Frontier turns it on at startup. It holds only while the pack has a story ({@code frontier_story}):
     * of the side quests a giver has as new offers, one is in front (one that has waited more than a week first, then the
     * freshest, as {@link dev.carb.frontierquests.progress.OfferLimit} orders a place), or one choice with all its ways;
     * the others are held, neither in front nor waiting. Missions of the story, repeatables, events, collections and the
     * parts of a quest under way are not side offers. See {@link dev.carb.frontierquests.progress.SideLimit} for the
     * limit of side quests under way.
     */
    public static void setOnePerGiver(boolean on) {
        onePerGiver = on;
    }

    public static boolean onePerGiver() {
        return onePerGiver;
    }
}
