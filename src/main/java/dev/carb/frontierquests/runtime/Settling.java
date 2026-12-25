package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestState;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.net.JournalSync;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.task.AdvancementTask;
import dev.carb.frontierquests.api.task.BiomeTask;
import dev.carb.frontierquests.api.task.CounterTask;
import dev.carb.frontierquests.api.task.DimensionTask;
import dev.carb.frontierquests.api.task.StatTask;
import dev.carb.frontierquests.api.task.StructureTask;
import dev.carb.frontierquests.api.task.EntityAtTask;
import dev.carb.frontierquests.api.task.ItemTask;
import dev.carb.frontierquests.api.task.QuestsTask;
import dev.carb.frontierquests.api.task.RegionTask;
import dev.carb.frontierquests.api.task.RestoreTask;
import dev.carb.frontierquests.api.task.SiteTask;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import dev.carb.frontierquests.api.quest.CompleteResult;

final class Settling {
    private static final List<TaskType<?>> STATE_TYPES = List.of(ItemTask.TYPE, CounterTask.TYPE, QuestsTask.TYPE,
            RegionTask.TYPE, EntityAtTask.TYPE, RestoreTask.TYPE, SiteTask.TYPE, AdvancementTask.TYPE, StatTask.TYPE,
            BiomeTask.TYPE, StructureTask.TYPE, DimensionTask.TYPE);

    private Settling() {}

    static boolean settle(ServerPlayer player, UUID owner, Quest quest, boolean fromDelivery) {
        MinecraftServer server = player.server;
        QuestState state = QuestProgress.get(server).state(owner, quest.id());
        if (state == null || !state.isActive())
            return false;
        int passes = quest.taskMode() == Quest.TaskMode.SEQUENCE ? quest.tasks().size() : 1;
        for (int pass = 0; pass < passes; pass++) {
            boolean changed = false;
            for (int i = 0; i < quest.tasks().size(); i++) {
                Long value = StateTasks.value(player, owner, quest, i);
                if (value != null)
                    changed |= QuestStates.setProgress(server, owner, quest, i, value);
            }
            if (!changed)
                break;
        }
        if ((quest.giver().isPresent() || Delivery.isDelivery(quest)) && !fromDelivery)
            return false;
        if (!QuestStates.areTasksDone(server, owner, quest))
            return false;
        if (!Together.missing(server, quest).isEmpty())
            return false;
        return QuestStates.complete(player, quest.id()) == CompleteResult.OK;
    }

    static void settleAll(ServerPlayer player) {
        ActiveTasks idx = RuntimeIndex.get(player.server);
        Set<String> seen = new HashSet<>();
        for (TaskType<?> type : STATE_TYPES)
            if (idx.has(type))
                settleEntries(player, idx.entries(type, player.getUUID()), seen);
    }

    static void settleEntries(ServerPlayer player, List<ActiveTasks.Entry> entries, Set<String> seen) {
        for (ActiveTasks.Entry entry : entries)
            if (seen.add(entry.owner() + "|" + entry.quest().id()))
                settle(player, entry.owner(), entry.quest(), false);
    }

    static void settleOwner(MinecraftServer server, ActiveTasks.Entry entry, @Nullable ServerPlayer actor) {
        ServerPlayer online = actor != null && actor.getUUID().equals(entry.owner()) ? actor
                : server.getPlayerList().getPlayer(entry.owner());
        if (online != null)
            settle(online, entry.owner(), entry.quest(), false);
        else
            completeOfflineIfReady(server, entry.owner(), entry.quest());
    }

    static void completeOfflineIfReady(MinecraftServer server, UUID owner, Quest quest) {
        if (QuestStates.status(server, owner, quest) == QuestStatus.ACTIVE
                && quest.giver().isEmpty() && !Delivery.isDelivery(quest)
                && !StateTasks.hasCarriedItems(quest)
                && QuestStates.areTasksDone(server, owner, quest)
                && Together.missing(server, quest).isEmpty()) {
            QuestStates.completeOffline(server, owner, quest.id());
        }
    }

    static void settleTogether(MinecraftServer server) {
        List<Quest> together = Quests.book().quests().stream().filter(Quest::together).toList();
        if (together.isEmpty())
            return;
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            for (Quest quest : together)
                if (QuestStates.status(player, quest) == QuestStatus.ACTIVE)
                    settle(player, player.getUUID(), quest, false);
        for (UUID owner : List.copyOf(QuestProgress.get(server).ownerIds()))
            if (server.getPlayerList().getPlayer(owner) == null)
                for (Quest quest : together)
                    completeOfflineIfReady(server, owner, quest);
        JournalSync.markAll(server);
    }
}
