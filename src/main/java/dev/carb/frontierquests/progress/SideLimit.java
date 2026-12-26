package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.Requirement;
import dev.carb.frontierquests.quest.QuestBook;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * How many side quests a player may have under way at once, in all and for each giver. The mod that wants them sets
 * the limits once at start;
 * 0, the engine's default for both, is no limit. A giver is a quest's {@code giver} field: the trade is who gives the
 * work, since the lines of a file do not follow the trades.
 * Like {@link dev.carb.frontierquests.api.OfferLines#onePerGiver} it holds only while the pack has
 * a story ({@code frontier_story}): a pack without chapters keeps its offers as before.
 * <p>
 * <b>What counts</b> ({@link #counts}): a quest under way that a giver offered ({@code giver}, no {@code start}, not
 * hidden nor fixed) and that is not a mission of the story ({@link QuestState#mission}, or a {@code main} quest past the
 * last chapter written), not a repeatable, not tied to a scheduled event, not taken at a block (the two series books),
 * not a collection (they go to the Album), not a {@code together} quest (it waits for every player, so nobody
 * may be kept out of it) and not a part of another quest ({@code requires "<it>@active"}: it comes and goes with it).
 * <p>
 * <b>At the limit</b> (in all, or for that giver: then only that giver's side offers) the side offers are held and
 * {@link QuestStates#accept} answers {@code SIDE_FULL}; they come back as soon as one is closed.
 * The side quests taken before stay valid however many they are (a world saved before the limit keeps them): only the
 * next one waits. Nothing is saved: the count is read from the states, once per tick ({@link StoryOffers}).
 */
public final class SideLimit {
    private static volatile int max;
    private static volatile int perGiver;

    private SideLimit() {}

    /** At most {@code limit} side quests under way for each player; 0 or less removes the limit. */
    public static void set(int limit) {
        max = Math.max(0, limit);
    }

    /** The limit, 0 when there is none. */
    public static int max() {
        return max;
    }

    /** At most {@code limit} side quests under way of each giver for each player; 0 or less removes the limit. */
    public static void setPerGiver(int limit) {
        perGiver = Math.max(0, limit);
    }

    /** The limit for each giver, 0 when there is none. */
    public static int perGiver() {
        return perGiver;
    }

    /** Whether a quest is a side quest of the kind the limit counts, leaving aside whether it was taken as a mission. */
    static boolean sideKind(Quest quest) {
        return QuestAvailability.givenByNpc(quest) && !quest.isRepeatable() && !quest.event() && !quest.acceptedAtBlock()
                && !quest.collection() && !quest.together() && !partOfAnother(quest);
    }

    /** Whether the quest is a part of another one: it is offered only while that one is under way ({@code @active}). */
    static boolean partOfAnother(Quest quest) {
        for (String requirement : quest.allRequirements())
            try {
                if (Requirement.parse(requirement).taken())
                    return true;
            } catch (IllegalArgumentException e) {
                // malformed: reported by the validator
            }
        return false;
    }

    /**
     * Whether a quest under way counts against the limit: of the side kind, not taken as a mission, and not a
     * {@code main} quest when the player is past the last chapter written ({@code beyond}: there the main road is
     * still the {@code main} field).
     */
    static boolean counts(Quest quest, boolean mission, boolean beyond) {
        return !mission && !(beyond && quest.main()) && sideKind(quest);
    }

    /** The side quests the player has under way now. */
    public static int count(QuestBook book, QuestProgress prog, UUID player, boolean beyond) {
        int n = 0;
        for (int each : countByGiver(book, prog, player, beyond).values())
            n += each;
        return n;
    }

    /** The side quests the player has under way now, by giver (only the givers with at least one). */
    static Map<String, Integer> countByGiver(QuestBook book, QuestProgress prog, UUID player, boolean beyond) {
        OwnerData data = prog.owner(player);
        if (data == null)
            return Map.of();
        Map<String, Integer> byGiver = new HashMap<>();
        for (Map.Entry<String, QuestState> entry : data.quests.entrySet()) {
            if (!entry.getValue().isActive())
                continue;
            Quest quest = book.quest(entry.getKey());
            if (quest != null && counts(quest, entry.getValue().mission(), beyond))
                byGiver.merge(quest.giver().orElse(""), 1, Integer::sum);
        }
        return byGiver;
    }
}
