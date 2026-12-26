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

/**
 * The quest state of players: status, task progress, scans over every stored player, and the few writes another mod
 * may make. All methods run on the <b>server thread</b>. Those taking a {@link MinecraftServer} and a player UUID are
 * <b>offline-safe</b>: they read or write the saved progress of a player who may not be online; those taking a
 * {@link ServerPlayer} need the player online.
 */
public final class QuestProgressApi {
    private QuestProgressApi() {}

    /** Visits one stored ACTIVE quest of one player. */
    @FunctionalInterface
    public interface ActiveVisitor {
        void visit(UUID owner, String questId);
    }

    /** Visits one completion history: the player, the quest and the game time of the last completion (-1 unknown). */
    @FunctionalInterface
    public interface CompletedVisitor {
        void visit(UUID owner, String questId, long completedAt);
    }

    // --- status ---

    /** The status of a quest for an online player; LOCKED for an id that is not in the book. */
    public static QuestStatus status(ServerPlayer player, String questId) {
        return QuestStates.status(player, questId);
    }

    /** The status of a quest for an online player. */
    public static QuestStatus status(ServerPlayer player, Quest quest) {
        return QuestStates.status(player, quest);
    }

    /** The status of a quest for a player who may be offline. Offline-safe. */
    public static QuestStatus status(MinecraftServer server, UUID player, Quest quest) {
        return QuestStates.status(server, player, quest);
    }

    /** Whether the requirements of the quest hold for the player (for a {@code together} quest, anybody's count). */
    public static boolean requirementsMet(ServerPlayer player, Quest quest) {
        return QuestStates.requirementsMet(player, quest);
    }

    /** Whether the player ever completed the quest (a repeat under way still counts). */
    public static boolean hasCompleted(ServerPlayer player, Quest quest) {
        return QuestStates.hasCompleted(player, quest);
    }

    /** The same for a player who may be offline. Offline-safe. */
    public static boolean hasCompleted(MinecraftServer server, UUID player, Quest quest) {
        return QuestStates.hasCompleted(server, player, quest);
    }

    /**
     * Whether the stored state of the quest is ACTIVE for the player, read as saved (no requirement or offer is
     * worked out). False when the player never took it. Offline-safe.
     */
    public static boolean isActive(MinecraftServer server, UUID player, String questId) {
        QuestState state = QuestProgress.get(server).state(player, questId);
        return state != null && state.isActive();
    }

    /**
     * Game day (the world's day count, day time / 24000) the player took the run of the quest under way or last
     * closed; empty if they never took it, or took it before the day was kept. Offline-safe.
     */
    public static java.util.OptionalLong acceptedDay(MinecraftServer server, UUID player, String questId) {
        QuestState state = QuestProgress.get(server).state(player, questId);
        return state == null || state.acceptedDay() < 0 ? java.util.OptionalLong.empty()
                : java.util.OptionalLong.of(state.acceptedDay());
    }

    /** Game day the player last completed the quest; empty if never (or not known). Offline-safe. */
    public static java.util.OptionalLong completedDay(MinecraftServer server, UUID player, String questId) {
        QuestState state = QuestProgress.get(server).state(player, questId);
        return state == null || state.completions() < 1 || state.completedDay() < 0 ? java.util.OptionalLong.empty()
                : java.util.OptionalLong.of(state.completedDay());
    }

    /** The quests whose stored state is ACTIVE for the player, in no particular order. Offline-safe. */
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

    // --- tasks ---

    /** Whether one task of the quest is done for the player. Offline-safe. */
    public static boolean isTaskDone(MinecraftServer server, UUID player, Quest quest, int task) {
        return QuestStates.isTaskDone(server, player, quest, task);
    }

    /** Whether the tasks are done as the quest's {@code task_mode} asks (a quest with no task is done). Offline-safe. */
    public static boolean areTasksDone(MinecraftServer server, UUID player, Quest quest) {
        return QuestStates.areTasksDone(server, player, quest);
    }

    /** Whether this task can advance now, as the {@code task_mode} says. Offline-safe. */
    public static boolean taskOpen(MinecraftServer server, UUID player, Quest quest, int task) {
        return QuestStates.taskOpen(server, player, quest, task);
    }

    /** The first task not done yet, -1 if all are. Offline-safe. */
    public static int currentTask(MinecraftServer server, UUID player, Quest quest) {
        return QuestStates.currentTask(server, player, quest);
    }

    /** The progress of a task; 0 if the quest has no state for the player. Offline-safe. */
    public static long progress(MinecraftServer server, UUID player, Quest quest, int task) {
        return QuestStates.progress(server, player, quest, task);
    }

    /**
     * The progress of a task exactly as saved in the player's state, without the rules of the quest definition;
     * 0 if the player has no state for the quest or the task. Offline-safe.
     */
    public static long storedProgress(MinecraftServer server, UUID player, String questId, int task) {
        QuestState state = QuestProgress.get(server).state(player, questId);
        return state == null ? 0 : state.progress(task);
    }

    /**
     * Sets the progress of a task of an ACTIVE quest, clamped to 0..target (in a {@code sequence} quest only the
     * current task can go up). Returns whether the stored value changed. Offline-safe.
     */
    public static boolean setProgress(MinecraftServer server, UUID player, Quest quest, int task, long value) {
        return QuestStates.setProgress(server, player, quest, task, value);
    }

    // --- offers and writes ---

    /** The quests this giver shows the player now as offers. */
    public static List<Quest> offered(ServerPlayer player, String giverId) {
        return QuestStates.offered(player, giverId);
    }

    /** Gives the player a quest already accepted (a found quest is received once only). */
    public static GiveResult give(ServerPlayer player, String questId) {
        return QuestStates.give(player, questId);
    }

    /**
     * Gives the player a quest already accepted; with {@code force} a found quest is given again and a completed or
     * active quest restarts.
     */
    public static GiveResult give(ServerPlayer player, String questId, boolean force) {
        return QuestStates.give(player, questId, force);
    }

    /**
     * Forgets the player's state of a quest (and the found-quest receipt), so it is LOCKED or OFFERED again; an ACTIVE
     * one is deactivated first. False if nothing was stored. Offline-safe.
     */
    public static boolean reset(MinecraftServer server, UUID player, String questId) {
        return QuestStates.reset(server, player, questId);
    }

    /**
     * Completes a quest for a player who is not there to take the rewards: no completion event, the rewards wait
     * until they log in. Offline-safe.
     */
    public static CompleteResult completeOffline(MinecraftServer server, UUID player, String questId) {
        return QuestStates.completeOffline(server, player, questId);
    }

    /**
     * Records the quest as done for the player with no rewards and no completion event, as if it had been settled long
     * before: for a world whose town had already moved past it when the quest was written. The chapters follow as after any completion. False if it was already completed.
     */
    public static boolean settleWithoutRewards(MinecraftServer server, UUID player, String questId) {
        if (QuestStates.completeOffline(server, player, questId) != CompleteResult.OK)
            return false;
        QuestStates.markClaimed(server, player, questId);
        return true;
    }

    /** Unlocks items for the player, as the {@code unlock} reward does; true if any is new. */
    public static boolean unlock(ServerPlayer player, Collection<ResourceLocation> items) {
        return QuestStates.unlock(player, items);
    }

    // --- scans over every stored player (offline-safe) ---

    /** Calls the visitor for every stored ACTIVE quest of every player, online or not. */
    public static void forEachActive(MinecraftServer server, ActiveVisitor visitor) {
        QuestProgress.get(server).forEachActive((owner, questId, state) -> visitor.visit(owner, questId));
    }

    /** Calls the visitor for every completion history (completed quests and repeats now active), online or not. */
    public static void forEachCompleted(MinecraftServer server, CompletedVisitor visitor) {
        QuestProgress.get(server).forEachCompleted(visitor::visit);
    }

    /** Every player with stored quest progress, online or not. */
    public static Set<UUID> ownerIds(MinecraftServer server) {
        return QuestProgress.get(server).ownerIds();
    }

    /** Whether any stored player, online or not, has taken or completed the quest. */
    public static boolean anyOwnerHas(MinecraftServer server, String questId) {
        return QuestProgress.get(server).anyOwnerHas(questId);
    }

    /** Every quest completed by any stored player, online or not. */
    public static Set<String> completedQuestIds(MinecraftServer server) {
        return QuestProgress.get(server).completedQuestIds();
    }

    /** Whether any stored player has a personal counter with this id above zero. */
    public static boolean anyPlayerCounter(MinecraftServer server, ResourceLocation counter) {
        return QuestProgress.get(server).anyPlayerCounter(counter);
    }

    /** A player's personal counter; 0 if never set. */
    public static long playerCounter(MinecraftServer server, UUID player, ResourceLocation counter) {
        return QuestProgress.get(server).playerCounter(player, counter);
    }
}
