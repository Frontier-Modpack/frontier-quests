package dev.carb.frontierquests.api.quest;

import java.util.Collection;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * The loaded quest book, read only: every quest line and quest of the current data packs. A reload builds a new
 * catalog and swaps it in whole, so the instance returned by {@link dev.carb.frontierquests.api.QuestLookup#book()}
 * also works as a key for caches worked out once per book (compare with {@code ==}). Immutable and safe to read from
 * any thread; hold on to one only while you use it.
 */
public interface QuestCatalog {
    /** Every quest line, in load order. */
    Collection<QuestLine> lines();

    /** The line with this id, or null. */
    @Nullable
    QuestLine line(ResourceLocation id);

    /** Every quest, in book order (line by line). */
    Collection<Quest> quests();

    /** The quest with this id, or null if the book has none. */
    @Nullable
    Quest quest(String id);

    /** How many quests the book holds. */
    int questCount();

    /** The quests a giver offers (its own and those inherited from a line), in book order. */
    List<Quest> byGiver(String giver);

    /** The quests that list this one in their {@code requires} or {@code requires_any}. */
    List<Quest> dependents(String questId);
}
