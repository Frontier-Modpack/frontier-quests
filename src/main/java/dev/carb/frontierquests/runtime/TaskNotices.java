package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.event.QuestTaskCompletedEvent;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.net.QuestNet;
import dev.carb.frontierquests.progress.QuestStates;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * The toast of a task just done, for the tasks that ask the player to do something ({@code TaskDef#announced}).
 * Completed tasks wait for the end of the tick: by then it is known whether the whole quest closed with them, and its own
 * toast is enough. A task already done when the quest is taken says nothing, and each one speaks once per run, also
 * when its count goes down and up again. Events only: a tick with nothing done costs one check.
 */
final class TaskNotices {
    /** A task of a player's quest. */
    record Done(UUID player, String quest, int task) {}

    private record Taken(UUID player, String quest) {}

    private static final List<Done> waiting = new ArrayList<>();
    /** Quests taken in this tick. */
    private static final Set<Taken> taken = new HashSet<>();
    /** Already announced in this run of the quest (not saved: a restart only forgets who was told). */
    private static final Set<Done> told = new HashSet<>();

    private TaskNotices() {}

    static void clear() {
        waiting.clear();
        taken.clear();
        told.clear();
    }

    static void accepted(UUID player, Quest quest) {
        told.removeIf(done -> done.player().equals(player) && done.quest().equals(quest.id()));
        taken.add(new Taken(player, quest.id()));
    }

    static void completed(QuestTaskCompletedEvent event) {
        Quest quest = event.getQuest();
        if (event.getPlayer() == null || quest.hidden() || quest.collection()
                || !quest.tasks().get(event.getTask()).def().announced())
            return;
        waiting.add(new Done(event.getOwner(), quest.id(), event.getTask()));
    }

    /** At the end of a tick: sends the toasts due and returns what was announced. */
    static List<Done> flush(MinecraftServer server) {
        if (waiting.isEmpty()) {
            taken.clear();
            return List.of();
        }
        List<Done> announced = new ArrayList<>();
        for (Done done : waiting) {
            ServerPlayer player = server.getPlayerList().getPlayer(done.player());
            Quest quest = dev.carb.frontierquests.quest.Quests.book().quest(done.quest());
            if (player == null || quest == null || done.task() >= quest.tasks().size()
                    || taken.contains(new Taken(done.player(), done.quest()))
                    || QuestStates.status(server, done.player(), quest) != QuestStatus.ACTIVE
                    || !QuestStates.isTaskDone(server, done.player(), quest, done.task())
                    || !told.add(done))
                continue;
            QuestNet.taskToast(player, quest, done.task());
            announced.add(done);
        }
        waiting.clear();
        taken.clear();
        return announced;
    }
}
