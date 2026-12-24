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

public final class QuestLookup {
    private QuestLookup() {}

    public static QuestCatalog book() {
        return Quests.book();
    }

    @Nullable
    public static Quest quest(String id) {
        return Quests.book().quest(id);
    }

    public static Collection<Quest> quests() {
        return Quests.book().quests();
    }

    public static Collection<QuestLine> lines() {
        return Quests.book().lines();
    }

    @Nullable
    public static QuestLine line(ResourceLocation id) {
        return Quests.book().line(id);
    }

    public static List<Quest> dependents(String questId) {
        return Quests.book().dependents(questId);
    }

    public static int taskIndex(Quest quest, Predicate<TaskDef> filter) {
        for (int i = 0; i < quest.tasks().size(); i++)
            if (filter.test(quest.tasks().get(i).def()))
                return i;
        return -1;
    }
}
