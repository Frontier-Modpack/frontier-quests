package dev.carb.frontierquests.api;

import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestCatalog;
import dev.carb.frontierquests.api.quest.QuestLine;
import dev.carb.frontierquests.quest.Quests;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Reading the loaded quest definitions. Every method reads the current book, which a data pack reload replaces whole;
 * all of them are safe from any thread and work whether players are online or not.
 */
public final class QuestLookup {
    private QuestLookup() {}

    /**
     * The quest book loaded now. A reload returns a new instance, so it can key a cache worked out once per book
     * (compare with {@code ==}).
     */
    public static QuestCatalog book() {
        return Quests.book();
    }

    /** The quest with this id, or null if the loaded book has none. */
    @Nullable
    public static Quest quest(String id) {
        return Quests.book().quest(id);
    }

    /** Every quest of the loaded book, in book order. */
    public static Collection<Quest> quests() {
        return Quests.book().quests();
    }

    /** Every quest line of the loaded book. */
    public static Collection<QuestLine> lines() {
        return Quests.book().lines();
    }

    /** The quest line with this id, or null. */
    @Nullable
    public static QuestLine line(ResourceLocation id) {
        return Quests.book().line(id);
    }

    /** The quests that require this one ({@code requires} or {@code requires_any}). */
    public static List<Quest> dependents(String questId) {
        return Quests.book().dependents(questId);
    }

    /** The index of the first task of the quest whose definition matches, or -1. */
    public static int taskIndex(Quest quest, Predicate<TaskDef> filter) {
        for (int i = 0; i < quest.tasks().size(); i++)
            if (filter.test(quest.tasks().get(i).def()))
                return i;
        return -1;
    }
}
