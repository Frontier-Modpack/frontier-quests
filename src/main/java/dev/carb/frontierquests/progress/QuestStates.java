package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.event.QuestAcceptedEvent;
import dev.carb.frontierquests.api.event.QuestCompletedEvent;
import dev.carb.frontierquests.api.event.QuestOfferedEvent;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.quest.Repeat;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.AbandonResult;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.CompleteResult;
import dev.carb.frontierquests.api.quest.GiveResult;

@org.jetbrains.annotations.ApiStatus.Internal
public final class QuestStates {
    public static final long NEVER = -1;

    public interface Clock {
        long gameTime(MinecraftServer server);

        long day(MinecraftServer server);

        long ticksToNextDay(MinecraftServer server);
    }

    public static final Clock WORLD_CLOCK = new Clock() {
        @Override
        public long gameTime(MinecraftServer server) {
            return server.overworld().getGameTime();
        }

        @Override
        public long day(MinecraftServer server) {
            return server.overworld().getDayTime() / Repeat.TICKS_PER_DAY;
        }

        @Override
        public long ticksToNextDay(MinecraftServer server) {
            return Repeat.TICKS_PER_DAY - server.overworld().getDayTime() % Repeat.TICKS_PER_DAY;
        }
    };

    @FunctionalInterface
    public interface ChangeObserver {
        void changed(MinecraftServer server, UUID owner);
    }

    private QuestStates() {}

    public static void setListener(StateListener newListener) {
        StateHooks.setListener(newListener);
    }

    public static void setObserver(ChangeObserver newObserver) {
        StateHooks.setObserver(newObserver);
    }

    public static void setClock(Clock newClock) {
        StateHooks.setClock(newClock);
    }

    public static QuestStatus status(ServerPlayer player, Quest quest) {
        return QuestAvailability.status(player.server, QuestProgress.get(player.server), player.getUUID(), quest, player);
    }

    public static QuestStatus status(ServerPlayer player, QuestProgress progress, Quest quest) {
        return QuestAvailability.status(player.server, progress, player.getUUID(), quest, player);
    }

    public static QuestStatus status(MinecraftServer server, UUID playerId, Quest quest) {
        return QuestAvailability.status(server, QuestProgress.get(server), playerId, quest);
    }

    public static QuestStatus status(ServerPlayer player, String questId) {
        Quest quest = Quests.book().quest(questId);
        return quest == null ? QuestStatus.LOCKED : status(player, quest);
    }

    public static boolean requirementsMet(ServerPlayer player, Quest quest) {
        return QuestAvailability.requirementsMet(player.server, QuestProgress.get(player.server), player.getUUID(), quest, player);
    }

    public static boolean hasCompleted(ServerPlayer player, Quest quest) {
        return hasCompleted(player.server, player.getUUID(), quest);
    }

    public static boolean hasCompleted(MinecraftServer server, UUID player, Quest quest) {
        QuestState state = QuestProgress.get(server).state(player, quest.id());
        return state != null && state.completions() > 0;
    }

    @Nullable
    public static QuestState state(ServerPlayer player, Quest quest) {
        return QuestProgress.get(player.server).state(player.getUUID(), quest.id());
    }

    public static boolean repeatDue(ServerPlayer player, Quest quest) {
        QuestState state = state(player, quest);
        return state != null && !state.isActive() && state.completions() > 0 && quest.repeat().isPresent()
                && QuestAvailability.repeatAllows(player.server, quest, state);
    }

    public static long repeatWait(ServerPlayer player, Quest quest) {
        QuestState state = state(player, quest);
        if (state == null || state.isActive())
            return 0;
        long wait = QuestAvailability.repeatWait(player.server, quest, state);
        if (!quest.oneAtATime() || wait == NEVER)
            return wait;
        long others = OneAtATime.othersWait(player.server, QuestProgress.get(player.server), player.getUUID(), quest);
        return others == NEVER ? NEVER : Math.max(wait, others);
    }

    public static List<Quest> offered(ServerPlayer player, String giver) {
        return GiverOffers.offered(player.server, QuestProgress.get(player.server), player.getUUID(), player, giver);
    }

    public static List<Quest> waiting(ServerPlayer player, String giver) {
        return GiverOffers.split(player.server, QuestProgress.get(player.server), player.getUUID(), player, giver).waiting();
    }

    public static List<Quest> waiting(ServerPlayer player, QuestProgress prog, String giver,
                                      Function<Quest, QuestStatus> statusOf) {
        return GiverOffers.split(player.server, prog, player.getUUID(), giver, statusOf).waiting();
    }

    public static long offeredSince(ServerPlayer player, Quest quest) {
        return GiverOffers.offeredSince(player, quest);
    }

    public static boolean offeredNow(ServerPlayer player, Quest quest) {
        return GiverOffers.offeredNow(player, quest);
    }

    public static boolean reachableNow(ServerPlayer player, Quest quest) {
        return GiverOffers.reachableNow(player, quest);
    }

    public static boolean isMission(ServerPlayer player, Quest quest) {
        return StoryOffers.mission(player.server, QuestProgress.get(player.server), player.getUUID(), quest);
    }

    public static java.util.Set<String> missionOffers(ServerPlayer player) {
        return StoryOffers.of(player.server, QuestProgress.get(player.server), player.getUUID()).missions();
    }

    public static int sideQuests(ServerPlayer player) {
        return StoryOffers.of(player.server, QuestProgress.get(player.server), player.getUUID()).sideActive();
    }

    public static int sideQuests(ServerPlayer player, String giver) {
        return StoryOffers.of(player.server, QuestProgress.get(player.server), player.getUUID()).sideByGiver()
                .getOrDefault(giver, 0);
    }

    public static java.util.Map<String, Integer> sideQuestsByGiver(ServerPlayer player) {
        return StoryOffers.of(player.server, QuestProgress.get(player.server), player.getUUID()).sideByGiver();
    }

    public static boolean giverFull(ServerPlayer player, String giver) {
        return StoryOffers.of(player.server, QuestProgress.get(player.server), player.getUUID()).giverFull(giver);
    }

    public static boolean sideFull(ServerPlayer player) {
        return StoryOffers.of(player.server, QuestProgress.get(player.server), player.getUUID()).sideFull();
    }

    public static List<Quest> offeredAt(ServerPlayer player, ResourceLocation block) {
        return GiverOffers.offeredAt(player, block);
    }

    public static List<Quest> active(ServerPlayer player, String giver) {
        return GiverOffers.active(player, giver);
    }

    public static AcceptResult accept(ServerPlayer player, String questId) {
        return QuestTransitions.accept(player, questId);
    }

    public static GiveResult give(ServerPlayer player, String questId, boolean force) {
        return QuestTransitions.give(player, questId, force);
    }

    public static GiveResult give(ServerPlayer player, String questId) {
        return give(player, questId, false);
    }

    public static boolean takeAcceptItems(MinecraftServer server, UUID owner, Quest quest) {
        return OwnerRecords.takeAcceptItems(server, owner, quest);
    }

    public static boolean hasReceived(ServerPlayer player, Quest quest) {
        return OwnerRecords.hasReceived(player.server, player.getUUID(), quest.id());
    }

    public static AbandonResult abandon(ServerPlayer player, String questId) {
        return QuestTransitions.abandon(player, questId);
    }

    public static boolean reset(MinecraftServer server, UUID owner, String questId) {
        return QuestTransitions.reset(server, owner, questId);
    }

    public static long progress(MinecraftServer server, UUID owner, Quest quest, int task) {
        return TaskProgress.progress(server, owner, quest, task);
    }

    public static boolean setProgress(MinecraftServer server, UUID owner, Quest quest, int task, long value) {
        return TaskProgress.setProgress(server, owner, quest, task, value);
    }

    public static void syncPool(MinecraftServer server, Quest quest, PoolState pool) {
        TaskProgress.syncPool(server, quest, pool);
    }

    public static boolean addProgress(MinecraftServer server, UUID owner, Quest quest, int task, long delta) {
        return setProgress(server, owner, quest, task, progress(server, owner, quest, task) + delta);
    }

    public static boolean setAnswer(MinecraftServer server, UUID owner, Quest quest, int task,
                                    net.minecraft.network.chat.Component who, net.minecraft.network.chat.Component line) {
        return TaskProgress.setAnswer(server, owner, quest, task, new QuestState.Answer(who, line));
    }

    public static boolean resetProgress(MinecraftServer server, UUID owner, Quest quest) {
        return TaskProgress.resetProgress(server, owner, quest);
    }

    public static long idleDays(MinecraftServer server, UUID owner, Quest quest) {
        return TaskProgress.idleDays(server, owner, quest);
    }

    public static boolean isTaskDone(MinecraftServer server, UUID owner, Quest quest, int task) {
        return TaskProgress.isTaskDone(server, owner, quest, task);
    }

    public static int currentTask(MinecraftServer server, UUID owner, Quest quest) {
        return TaskProgress.currentTask(server, owner, quest);
    }

    public static boolean taskOpen(MinecraftServer server, UUID owner, Quest quest, int task) {
        return TaskProgress.taskOpen(server, owner, quest, task);
    }

    public static boolean areTasksDone(MinecraftServer server, UUID owner, Quest quest) {
        return TaskProgress.areTasksDone(server, owner, quest);
    }

    public static CompleteResult complete(ServerPlayer completer, String questId) {
        Quest quest = Quests.book().quest(questId);
        if (quest == null)
            return CompleteResult.UNKNOWN_QUEST;
        return QuestTransitions.complete(completer.server, completer.getUUID(), completer, quest);
    }

    public static CompleteResult completeOffline(MinecraftServer server, UUID player, String questId) {
        Quest quest = Quests.book().quest(questId);
        if (quest == null)
            return CompleteResult.UNKNOWN_QUEST;
        return QuestTransitions.complete(server, player, null, quest);
    }

    public static void markClaimed(MinecraftServer server, UUID owner, String questId) {
        OwnerRecords.markClaimed(server, owner, questId);
    }

    public static long heldRewards(MinecraftServer server, UUID owner, String questId) {
        return OwnerRecords.heldRewards(server, owner, questId);
    }

    public static java.util.Map<String, Integer> paidRewards(MinecraftServer server, UUID owner, String questId) {
        QuestState state = QuestProgress.get(server).state(owner, questId);
        return state == null ? java.util.Map.of() : state.paidRewards();
    }

    public static boolean earnedAhead(MinecraftServer server, UUID owner, String questId) {
        OwnerData data = QuestProgress.get(server).owner(owner);
        return data != null && data.earnedAhead.containsKey(questId);
    }

    public static void setHeldRewards(MinecraftServer server, UUID owner, String questId, long held) {
        OwnerRecords.setHeldRewards(server, owner, questId, held);
    }

    public static List<String> withHeldRewards(MinecraftServer server, UUID owner) {
        return OwnerRecords.withHeldRewards(server, owner);
    }

    public static List<String> unclaimed(MinecraftServer server, UUID owner) {
        return OwnerRecords.unclaimed(server, owner);
    }

    public static boolean unlock(ServerPlayer player, Collection<ResourceLocation> items) {
        return unlock(player.server, player.getUUID(), items);
    }

    public static boolean unlock(MinecraftServer server, UUID player, Collection<ResourceLocation> items) {
        return OwnerRecords.unlock(server, player, items);
    }

    public static boolean isUnlocked(ServerPlayer player, ResourceLocation item) {
        return OwnerRecords.isUnlocked(player.server, player.getUUID(), item);
    }

    public static void addMade(ServerPlayer player, ResourceLocation item, long count) {
        addMade(player.server, player.getUUID(), item, count);
    }

    public static void addMade(MinecraftServer server, UUID player, ResourceLocation item, long count) {
        OwnerRecords.addMade(server, player, item, count);
    }

    public static long made(ServerPlayer player, ResourceLocation item) {
        return OwnerRecords.made(player.server, player.getUUID(), item);
    }

    public static java.util.Map<ResourceLocation, Long> madeItems(ServerPlayer player) {
        return OwnerRecords.madeItems(player.server, player.getUUID());
    }

    public static void useMade(ServerPlayer player, ResourceLocation item, long count) {
        OwnerRecords.useMade(player.server, player.getUUID(), item, count);
    }
}
