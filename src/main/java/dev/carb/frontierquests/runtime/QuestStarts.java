package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.Quest;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;

final class QuestStarts {
    private static final Map<UUID, Map<TaskType<?>, Set<ActiveTasks.EventStart>>> matchingStarts = new HashMap<>();
    private static boolean quietStarts;

    private QuestStarts() {}

    static boolean quiet() {
        return quietStarts;
    }

    static void forget(UUID player) {
        matchingStarts.remove(player);
    }

    static void clear() {
        matchingStarts.clear();
    }

    static void fromEvent(ServerPlayer player, TaskType<?> type, Predicate<TaskDef> filter) {
        for (ActiveTasks.EventStart start : RuntimeIndex.get(player.server).starts(type))
            if (filter.test(start.def()))
                startIfEligible(player, new ActiveTasks.Start(start.quest(), start.chance()));
    }

    static void stateStarts(ServerPlayer player, TaskType<?> type, Predicate<TaskDef> filter) {
        List<ActiveTasks.EventStart> starts = RuntimeIndex.get(player.server).starts(type);
        if (starts.isEmpty())
            return;
        Set<ActiveTasks.EventStart> matching = matchingStarts.computeIfAbsent(player.getUUID(), id -> new HashMap<>())
                .computeIfAbsent(type, t -> Collections.newSetFromMap(new IdentityHashMap<>()));
        for (ActiveTasks.EventStart start : starts) {
            if (QuestStates.hasReceived(player, start.quest()) || QuestStates.state(player, start.quest()) != null) {
                matching.add(start);
            } else if (QuestStates.requirementsMet(player, start.quest()) && filter.test(start.def())) {
                if (matching.add(start))
                    startIfEligible(player, new ActiveTasks.Start(start.quest(), start.chance()));
            } else {
                matching.remove(start);
            }
        }
    }

    static void requirementStarts(ServerPlayer player, List<ActiveTasks.Start> starts, boolean quiet) {
        if (starts.isEmpty())
            return;
        boolean was = quietStarts;
        quietStarts = was || quiet;
        try {
            for (ActiveTasks.Start start : starts)
                if (!QuestStates.hasReceived(player, start.quest()) && QuestStates.state(player, start.quest()) == null)
                    startIfEligible(player, start);
        } finally {
            quietStarts = was;
        }
    }

    static void startIfEligible(ServerPlayer player, ActiveTasks.Start start) {
        Quest quest = start.quest();
        boolean again = QuestStates.hasReceived(player, quest) && QuestStates.repeatDue(player, quest);
        if (QuestStates.hasReceived(player, quest) && !again || !QuestStates.requirementsMet(player, quest))
            return;
        if (player.getRandom().nextDouble() >= start.chance())
            return;
        QuestStates.give(player, quest.id(), again);
    }
}
