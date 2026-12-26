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

/**
 * A shared quest ({@code together}) goes ahead only with everybody on board: as long as an
 * active member of the {@link Colony} (online, or seen recently) has not taken it (ACTIVE or COMPLETED), nobody
 * completes it. If a mod changes the world for such a quest (the last blow of a restoration, a mine puzzle), its code asks
 * {@link #missing(MinecraftServer, ResourceLocation)} first. Members offline hold everybody back until they are inactive
 * for long enough or removed. Reads only; the trigger index belongs to the quest book and is rebuilt when it changes.
 */
public final class Together {
    private static QuestBook indexed;
    private static Map<ResourceLocation, List<Quest>> byTrigger = Map.of();

    private Together() {}

    /** The active members who have not taken this quest yet; empty for a quest that is not {@code together}. */
    public static List<ColonyMember> missing(MinecraftServer server, Quest quest) {
        if (!quest.together())
            return List.of();
        return Colony.activeMembers(server).stream().filter(m -> !aboard(server, m.id(), quest)).toList();
    }

    /** The active members who have not taken some {@code together} quest that waits for this trigger. */
    public static List<ColonyMember> missing(MinecraftServer server, ResourceLocation trigger) {
        List<Quest> quests = index().getOrDefault(trigger, List.of());
        if (quests.isEmpty())
            return List.of();
        Set<ColonyMember> out = new LinkedHashSet<>();
        for (Quest quest : quests)
            out.addAll(missing(server, quest));
        return List.copyOf(out);
    }

    /**
     * Whether this player has taken (ACTIVE or COMPLETED) every {@code together} quest that waits for this trigger;
     * true when none waits. What the player can do about a world change held back: nothing if true (the others are
     * missing), take the quest if false.
     */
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

    /** The {@code together} quests of the book by the triggers their tasks wait for. */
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
