package dev.carb.frontierquests.api;

import dev.carb.frontierquests.api.quest.CompleteResult;
import dev.carb.frontierquests.api.quest.GiveResult;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.progress.OwnerData;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestState;
import dev.carb.frontierquests.progress.QuestStates;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class QuestProgressApi {
    private QuestProgressApi() {}

    @FunctionalInterface
    public interface ActiveVisitor {
        void visit(UUID owner, String questId);
    }

    @FunctionalInterface
    public interface CompletedVisitor {
        void visit(UUID owner, String questId, long completedAt);
    }

    public static QuestStatus status(ServerPlayer player, String questId) {
        return QuestStates.status(player, questId);
    }

    public static QuestStatus status(ServerPlayer player, Quest quest) {
        return QuestStates.status(player, quest);
    }

    public static QuestStatus status(MinecraftServer server, UUID player, Quest quest) {
        return QuestStates.status(server, player, quest);
    }

    public static boolean requirementsMet(ServerPlayer player, Quest quest) {
        return QuestStates.requirementsMet(player, quest);
    }

    public static boolean hasCompleted(ServerPlayer player, Quest quest) {
        return QuestStates.hasCompleted(player, quest);
    }

    public static boolean hasCompleted(MinecraftServer server, UUID player, Quest quest) {
        return QuestStates.hasCompleted(server, player, quest);
    }

    public static boolean isActive(MinecraftServer server, UUID player, String questId) {
        QuestState state = QuestProgress.get(server).state(player, questId);
        return state != null && state.isActive();
    }

    public static java.util.OptionalLong acceptedDay(MinecraftServer server, UUID player, String questId) {
        QuestState state = QuestProgress.get(server).state(player, questId);
        return state == null || state.acceptedDay() < 0 ? java.util.OptionalLong.empty()
                : java.util.OptionalLong.of(state.acceptedDay());
    }

    public static java.util.OptionalLong completedDay(MinecraftServer server, UUID player, String questId) {
        QuestState state = QuestProgress.get(server).state(player, questId);
        return state == null || state.completions() < 1 || state.completedDay() < 0 ? java.util.OptionalLong.empty()
                : java.util.OptionalLong.of(state.completedDay());
    }

    public static List<String> activeQuestIds(MinecraftServer server, UUID player) {
        OwnerData data = QuestProgress.get(server).owner(player);
        if (data == null)
            return List.of();
        List<String> out = new ArrayList<>();
        data.quests().forEach((id, state) -> {
            if (state.isActive())
                out.add(id);
        });
        return out;
    }

    public static boolean isTaskDone(MinecraftServer server, UUID player, Quest quest, int task) {
        return QuestStates.isTaskDone(server, player, quest, task);
    }

    public static boolean areTasksDone(MinecraftServer server, UUID player, Quest quest) {
        return QuestStates.areTasksDone(server, player, quest);
    }

    public static boolean taskOpen(MinecraftServer server, UUID player, Quest quest, int task) {
        return QuestStates.taskOpen(server, player, quest, task);
    }

    public static int currentTask(MinecraftServer server, UUID player, Quest quest) {
        return QuestStates.currentTask(server, player, quest);
    }

    public static long progress(MinecraftServer server, UUID player, Quest quest, int task) {
        return QuestStates.progress(server, player, quest, task);
    }

    public static long storedProgress(MinecraftServer server, UUID player, String questId, int task) {
        QuestState state = QuestProgress.get(server).state(player, questId);
        return state == null ? 0 : state.progress(task);
    }

    public static boolean setProgress(MinecraftServer server, UUID player, Quest quest, int task, long value) {
        return QuestStates.setProgress(server, player, quest, task, value);
    }

    public static List<Quest> offered(ServerPlayer player, String giverId) {
        return QuestStates.offered(player, giverId);
    }

    public static GiveResult give(ServerPlayer player, String questId) {
        return QuestStates.give(player, questId);
    }

    public static GiveResult give(ServerPlayer player, String questId, boolean force) {
        return QuestStates.give(player, questId, force);
    }

    public static boolean reset(MinecraftServer server, UUID player, String questId) {
        return QuestStates.reset(server, player, questId);
    }

    public static CompleteResult completeOffline(MinecraftServer server, UUID player, String questId) {
        return QuestStates.completeOffline(server, player, questId);
    }

    public static boolean settleWithoutRewards(MinecraftServer server, UUID player, String questId) {
        if (QuestStates.completeOffline(server, player, questId) != CompleteResult.OK)
            return false;
        QuestStates.markClaimed(server, player, questId);
        return true;
    }

    public static boolean unlock(ServerPlayer player, Collection<ResourceLocation> items) {
        return QuestStates.unlock(player, items);
    }

    public static void forEachActive(MinecraftServer server, ActiveVisitor visitor) {
        QuestProgress.get(server).forEachActive((owner, questId, state) -> visitor.visit(owner, questId));
    }

    public static void forEachCompleted(MinecraftServer server, CompletedVisitor visitor) {
        QuestProgress.get(server).forEachCompleted(visitor::visit);
    }

    public static Set<UUID> ownerIds(MinecraftServer server) {
        return QuestProgress.get(server).ownerIds();
    }

    public static boolean anyOwnerHas(MinecraftServer server, String questId) {
        return QuestProgress.get(server).anyOwnerHas(questId);
    }

    public static Set<String> completedQuestIds(MinecraftServer server) {
        return QuestProgress.get(server).completedQuestIds();
    }

    public static boolean anyPlayerCounter(MinecraftServer server, ResourceLocation counter) {
        return QuestProgress.get(server).anyPlayerCounter(counter);
    }

    public static long playerCounter(MinecraftServer server, UUID player, ResourceLocation counter) {
        return QuestProgress.get(server).playerCounter(player, counter);
    }
}
