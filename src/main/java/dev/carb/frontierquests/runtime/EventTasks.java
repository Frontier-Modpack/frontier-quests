package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.task.TalkTask;
import dev.carb.frontierquests.api.task.TriggerTask;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Event tasks: one thing happened (a talk, a named trigger, a kill...), so every active task of that type of the
 * player that the event matches goes up, in the order the {@code task_mode} allows. An event with no active task of
 * its type costs one map lookup.
 */
final class EventTasks {
    private EventTasks() {}

    /** See {@link QuestRuntime#hit}. */
    static boolean hit(ServerPlayer player, TaskType<?> type, Predicate<TaskDef> filter, long amount) {
        return hitEntries(player, type, entry -> filter.test(entry.def()), amount);
    }

    /** As {@link #hit}, but the filter sees the whole entry (the quest too), to move the tasks of one quest only. */
    static boolean hitEntries(ServerPlayer player, TaskType<?> type, Predicate<ActiveTasks.Entry> filter, long amount) {
        ActiveTasks idx = RuntimeIndex.get(player.server);
        if (!idx.has(type))
            return false;
        UUID owner = player.getUUID();
        boolean moved = false;
        List<ActiveTasks.Entry> entries = idx.entries(type, owner);
        Map<String, Integer> current = new HashMap<>();
        for (ActiveTasks.Entry entry : entries)
            if (entry.quest().taskMode() == Quest.TaskMode.SEQUENCE)
                current.computeIfAbsent(entry.quest().id(), id -> QuestStates.currentTask(player.server, owner, entry.quest()));
        for (ActiveTasks.Entry entry : entries) {
            if (entry.quest().taskMode() == Quest.TaskMode.SEQUENCE && current.get(entry.quest().id()) != entry.task())
                continue; // one action cannot count again for a later task made current by the same action
            if (entry.quest().taskMode() == Quest.TaskMode.FINALE
                    && !QuestStates.taskOpen(player.server, owner, entry.quest(), entry.task()))
                continue;
            if (!filter.test(entry))
                continue;
            if (QuestStates.addProgress(player.server, owner, entry.quest(), entry.task(), amount)) {
                moved = true;
                Settling.settle(player, owner, entry.quest(), false);
            }
        }
        return moved;
    }

    /** The player talked to a quest giver: talk tasks, then the quests of that giver a talk task closes. */
    static void talked(ServerPlayer player, String giver) {
        hit(player, TalkTask.TYPE, def -> def instanceof TalkTask t && t.answeredBy(player.server, giver), 1);
        for (Quest quest : QuestStates.active(player, giver))
            if (!Delivery.isDelivery(quest) && QuestStates.areTasksDone(player.server, player.getUUID(), quest)
                    && quest.tasks().stream().anyMatch(task -> task.def() instanceof TalkTask talk
                            && talk.answeredBy(player.server, giver)))
                Settling.settle(player, player.getUUID(), quest, true);
    }

    /**
     * The quests this giver can be asked about now: an open, unfinished talk task that answers for
     * the giver, or all tasks done with a talk task left to hand the quest in. The Ask buttons of the talk window.
     */
    static List<String> askable(ServerPlayer player, String giver) {
        List<String> out = new java.util.ArrayList<>();
        ActiveTasks idx = RuntimeIndex.get(player.server);
        if (idx.has(TalkTask.TYPE))
            for (ActiveTasks.Entry entry : idx.entries(TalkTask.TYPE, player.getUUID()))
                if (!out.contains(entry.quest().id()) && waitsForTalk(player, giver, entry))
                    out.add(entry.quest().id());
        for (Quest quest : QuestStates.active(player, giver))
            if (!out.contains(quest.id()) && waitsForTalk(player, giver, quest))
                out.add(quest.id());
        return out;
    }

    /** Whether the entry is a talk task of this giver, open and not done yet. */
    private static boolean waitsForTalk(ServerPlayer player, String giver, ActiveTasks.Entry entry) {
        return entry.def() instanceof TalkTask t && t.answeredBy(player.server, giver)
                && QuestStates.taskOpen(player.server, entry.owner(), entry.quest(), entry.task())
                && !QuestStates.isTaskDone(player.server, entry.owner(), entry.quest(), entry.task());
    }

    private static boolean waitsForTalk(ServerPlayer player, String giver, Quest quest) {
        return !Delivery.isDelivery(quest) && QuestStates.areTasksDone(player.server, player.getUUID(), quest)
                && quest.tasks().stream().anyMatch(task -> task.def() instanceof TalkTask talk
                        && talk.answeredBy(player.server, giver));
    }

    /**
     * The player asked the giver about one quest: the first of its open talk tasks moves, one for each question,
     * and the quest closes if a talk was all it waited for.
     */
    static void asked(ServerPlayer player, String giver, String questId) {
        ActiveTasks idx = RuntimeIndex.get(player.server);
        if (idx.has(TalkTask.TYPE))
            idx.entries(TalkTask.TYPE, player.getUUID()).stream()
                    .filter(entry -> entry.quest().id().equals(questId) && waitsForTalk(player, giver, entry))
                    .mapToInt(ActiveTasks.Entry::task).min()
                    .ifPresent(task -> hitEntries(player, TalkTask.TYPE,
                            entry -> entry.quest().id().equals(questId) && entry.task() == task, 1));
        for (Quest quest : QuestStates.active(player, giver))
            if (quest.id().equals(questId) && waitsForTalk(player, giver, quest))
                Settling.settle(player, player.getUUID(), quest, true);
    }

    /** The open, unfinished tasks of this type the player has, in book order (see {@code FrontierQuestsApi#openTasks}). */
    static List<ActiveTasks.Entry> open(ServerPlayer player, TaskType<?> type) {
        ActiveTasks idx = RuntimeIndex.get(player.server);
        if (!idx.has(type))
            return List.of();
        return idx.entries(type, player.getUUID()).stream()
                .filter(entry -> QuestStates.taskOpen(player.server, entry.owner(), entry.quest(), entry.task())
                        && !QuestStates.isTaskDone(player.server, entry.owner(), entry.quest(), entry.task()))
                .toList();
    }

    /**
     * A townsfolk was satisfied about one open task of the player: the task is done, and the quest closes there and then
     * if it was the last one, whoever gave it. False if the task is not open.
     */
    static boolean finish(ServerPlayer player, TaskType<?> type, String questId, int task) {
        for (ActiveTasks.Entry entry : open(player, type))
            if (entry.quest().id().equals(questId) && entry.task() == task
                    && QuestStates.setProgress(player.server, entry.owner(), entry.quest(), task, entry.def().target())) {
                Settling.settle(player, entry.owner(), entry.quest(), true);
                return true;
            }
        return false;
    }

    /** A named event from the code: {@code trigger} tasks with this id, then the quests whose {@code start} names it. */
    static void trigger(ServerPlayer player, ResourceLocation id) {
        hit(player, TriggerTask.TYPE, def -> def instanceof TriggerTask t && t.id().equals(id), 1);
        for (ActiveTasks.Start start : RuntimeIndex.get(player.server).triggerStarts(id))
            QuestStarts.startIfEligible(player, start);
    }
}
