package dev.carb.frontierquests.api.quest;

import java.util.Collection;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public interface QuestCatalog {
    Collection<QuestLine> lines();

    @Nullable
    QuestLine line(ResourceLocation id);

    Collection<Quest> quests();

    @Nullable
    Quest quest(String id);

    int questCount();

    List<Quest> byGiver(String giver);

    List<Quest> dependents(String questId);
}
