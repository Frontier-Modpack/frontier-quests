package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.task.RestoreTask;
import dev.carb.frontierquests.api.task.SiteTask;
import dev.carb.frontierquests.api.task.TriggerTask;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import dev.carb.frontierquests.api.quest.ColonyMember;

public final class Together {
    private static QuestBook indexed;
    private static Map<ResourceLocation, List<Quest>> byTrigger = Map.of();

    private Together() {}

    public static List<ColonyMember> missing(MinecraftServer server, Quest quest) {
        if (!quest.together())
            return List.of();
        return Colony.activeMembers(server).stream().filter(m -> !aboard(server, m.id(), quest)).toList();
    }

    public static List<ColonyMember> missing(MinecraftServer server, ResourceLocation trigger) {
        List<Quest> quests = index().getOrDefault(trigger, List.of());
        if (quests.isEmpty())
            return List.of();
        Set<ColonyMember> out = new LinkedHashSet<>();
        for (Quest quest : quests)
            out.addAll(missing(server, quest));
        return List.copyOf(out);
    }

    public static boolean aboard(MinecraftServer server, UUID player, ResourceLocation trigger) {
        for (Quest quest : index().getOrDefault(trigger, List.of()))
            if (!aboard(server, player, quest))
                return false;
        return true;
    }

    private static boolean aboard(MinecraftServer server, UUID member, Quest quest) {
        QuestStatus status = QuestStates.status(server, member, quest);
        return status == QuestStatus.ACTIVE || status == QuestStatus.COMPLETED;
    }

    private static Map<ResourceLocation, List<Quest>> index() {
        QuestBook book = Quests.book();
        if (book != indexed) {
            Map<ResourceLocation, List<Quest>> map = new HashMap<>();
            for (Quest quest : book.quests())
                if (quest.together())
                    for (var task : quest.tasks())
                        if (task.def() instanceof TriggerTask trigger)
                            map.computeIfAbsent(trigger.id(), k -> new ArrayList<>()).add(quest);
                        else if (task.def() instanceof RestoreTask restore)
                            map.computeIfAbsent(restore.finishedTrigger(), k -> new ArrayList<>()).add(quest);
                        else if (task.def() instanceof SiteTask site)
                            map.computeIfAbsent(site.finishedTrigger(), k -> new ArrayList<>()).add(quest);
            byTrigger = map;
            indexed = book;
        }
        return byTrigger;
    }
}
