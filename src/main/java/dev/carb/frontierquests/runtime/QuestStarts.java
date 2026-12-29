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

/**
 * The quests that events give ({@code start}): a found quest on an action, a state entered (a place, an item carried),
 * or its requirements met. Remembers, per online player, which state starts held at the last step, so a state start
 * rolls on entry and not again every step; cleared at logout, when the index is rebuilt and when the server stops.
 */
final class QuestStarts {
    /**
     * For each player, the state starts whose condition held at the last step. The starts are the index's own objects
     * (compared by identity): this map is cleared whenever the index is rebuilt.
     */
    private static final Map<UUID, Map<TaskType<?>, Set<ActiveTasks.EventStart>>> matchingStarts = new HashMap<>();
    /** While {@code requirements} starts open quietly (see {@link #requirementStarts}): their acceptance says nothing. */
    private static boolean quietStarts;

    private QuestStarts() {}

    /** Whether the quest being accepted now was opened quietly by a {@code requirements} start. */
    static boolean quiet() {
        return quietStarts;
    }

    /** Sets whether acceptances are quiet from now on; returns what held before. */
    static boolean quiet(boolean quiet) {
        boolean was = quietStarts;
        quietStarts = quiet;
        return was;
    }

    static void forget(UUID player) {
        matchingStarts.remove(player);
    }

    static void clear() {
        matchingStarts.clear();
    }

    /** Starts attached to ordinary actions are granted after counting the event for already active tasks. */
    static void fromEvent(ServerPlayer player, TaskType<?> type, Predicate<TaskDef> filter) {
        for (ActiveTasks.EventStart start : RuntimeIndex.get(player.server).starts(type))
            if (filter.test(start.def()))
                startIfEligible(player, new ActiveTasks.Start(start.quest(), start.chance()));
    }

    /** A state start rolls on entry/acquisition, not again every tick while the condition remains true. */
    static void stateStarts(ServerPlayer player, TaskType<?> type, Predicate<TaskDef> filter) {
        List<ActiveTasks.EventStart> starts = RuntimeIndex.get(player.server).starts(type);
        if (starts.isEmpty())
            return;
        Set<ActiveTasks.EventStart> matching = matchingStarts.computeIfAbsent(player.getUUID(), id -> new HashMap<>())
                .computeIfAbsent(type, t -> Collections.newSetFromMap(new IdentityHashMap<>()));
        for (ActiveTasks.EventStart start : starts) {
            if (QuestStates.hasReceived(player, start.quest()) || QuestStates.state(player, start.quest()) != null) {
                // A quest that was found is never given again: its condition (a scan of the inventory, an area) is
                // not looked at. It counts as holding, so that after a reset the quest waits for a fresh entry. The
                // same for one the player already has from a giver (a collection piece taken before it was found).
                matching.add(start);
            } else if (QuestStates.requirementsMet(player, start.quest()) && filter.test(start.def())) {
                // The requirements first: most collection pieces wait for their collection to be opened, and
                // meanwhile the inventory is not counted for them at every step.
                // An item or location encountered before its prerequisite is not yet an entry.
                // Keep it eligible to enter when the prerequisite completes, without dropping the item
                // or leaving the area first. Failed chance rolls still wait for a fresh entry.
                if (matching.add(start))
                    startIfEligible(player, new ActiveTasks.Start(start.quest(), start.chance()));
            } else {
                matching.remove(start);
            }
        }
    }

    /**
     * The {@code requirements} starts: gives each of these quests whose requirements now hold, once per player, and
     * never to one who already has it (taken from its giver in an older world, when it was still an offer). Called with
     * the starts that name a quest just taken or completed, and with all of them at login and at the rare sweep (for
     * requirements that move without a quest event: a town change, a rule of another mod). Quiet (no chat line, no
     * toast) when they open together with the quest just taken, or at login (a world from before the start): the album
     * shows them, and seven notices would bury the collection's own. Those of the guide are left to {@link GuideQueue}.
     */
    static void requirementStarts(ServerPlayer player, List<ActiveTasks.Start> starts, boolean quiet) {
        if (starts.isEmpty())
            return;
        boolean was = quietStarts;
        quietStarts = was || quiet;
        try {
            for (ActiveTasks.Start start : starts)
                if (!start.quest().guide() && !QuestStates.hasReceived(player, start.quest())
                        && QuestStates.state(player, start.quest()) == null)
                    startIfEligible(player, start);
        } finally {
            quietStarts = was;
        }
    }

    /**
     * Gives a quest from a {@code start} trigger: only once per owner, only if its requirements are met, and
     * with the trigger's chance (a failed roll does not use up the chance of the next event). A quest of the guide goes
     * to {@link GuideQueue} instead, which keeps the moment until the quest can start.
     */
    static void startIfEligible(ServerPlayer player, ActiveTasks.Start start) {
        Quest quest = start.quest();
        // A found quest is given once, unless it is repeatable and its repeat is due (the gang's loot, the taking
        // of a den that a new boss holds again): then its start gives it again, keeping the count of completions.
        boolean again = QuestStates.hasReceived(player, quest) && QuestStates.repeatDue(player, quest);
        if (QuestStates.hasReceived(player, quest) && !again)
            return;
        if (quest.guide()) {
            if ((again || QuestStates.state(player, quest) == null) && player.getRandom().nextDouble() < start.chance())
                GuideQueue.due(player, quest);
            return;
        }
        if (!QuestStates.requirementsMet(player, quest) || player.getRandom().nextDouble() >= start.chance())
            return;
        QuestStates.give(player, quest.id(), again);
    }
}
