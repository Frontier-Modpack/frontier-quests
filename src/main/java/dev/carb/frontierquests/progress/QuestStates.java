package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.event.QuestAcceptedEvent;
import dev.carb.frontierquests.api.event.QuestCompletedEvent;
import dev.carb.frontierquests.api.event.QuestOfferedEvent;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.quest.Repeat;
import dev.carb.frontierquests.runtime.Together;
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

/**
 * The quest state machine, as the rest of the mod and other mods see it: who sees which quest as LOCKED, OFFERED,
 * ACTIVE or COMPLETED, accepting, giving, abandoning, progress and completion. Server thread only. Every call that
 * changes something marks the {@link QuestProgress} dirty and posts the events on {@code NeoForge.EVENT_BUS}
 * ({@link QuestAcceptedEvent}, {@link QuestCompletedEvent}, {@link QuestOfferedEvent}).
 * <p>
 * Every player has quests of their own: the progress is stored under the player's id (the <em>owner</em>), even
 * when several play in the same world. Rewards are not given here: the listener of {@link QuestCompletedEvent}
 * gives them, then calls {@link #markClaimed}.
 * <p>
 * This class only delegates; the work is done by package-private classes with one job each:
 * {@link QuestAvailability} (status and requirements), {@link GiverOffers} (what a giver offers and in which order),
 * {@link QuestTransitions} (accept, give, abandon, reset, complete), {@link TaskProgress} (task progress),
 * {@link OwnerRecords} (claims, held rewards, receipts, unlocked items) and {@link OfferEvents}.
 * <p>
 * Internal to Frontier Quests: other mods use {@link dev.carb.frontierquests.api.QuestProgressApi}.
 */
@org.jetbrains.annotations.ApiStatus.Internal
public final class QuestStates {




    /** What {@link #repeatWait} returns for a quest that will never be offered again. */
    public static final long NEVER = -1;

    /** The game time used for repeats and idle days. Replaceable for tests. */
    public interface Clock {
        long gameTime(MinecraftServer server);

        /** The game day, as in the contracts: overworld day time / 24000. */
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

    /** Told whenever the quests of a player change in a way a screen may show. */
    @FunctionalInterface
    public interface ChangeObserver {
        void changed(MinecraftServer server, UUID owner);
    }

    private QuestStates() {}

    // --- wiring ---

    /** The runtime that follows which quests are active (see {@link StateListener}); null = none. */
    public static void setListener(StateListener newListener) {
        StateHooks.setListener(newListener);
    }

    /** Who is told about every change of an owner's quests (the journal sync); null = nobody. */
    public static void setObserver(ChangeObserver newObserver) {
        StateHooks.setObserver(newObserver);
    }

    /** Replaces the clock (game tests); {@link #WORLD_CLOCK} puts the real one back. */
    public static void setClock(Clock newClock) {
        StateHooks.setClock(newClock);
    }

    // --- status ---

    public static QuestStatus status(ServerPlayer player, Quest quest) {
        return QuestAvailability.status(player.server, QuestProgress.get(player.server), player.getUUID(), quest, player);
    }

    /** The same for a caller that asks about many quests and already holds the progress (the journal). */
    public static QuestStatus status(ServerPlayer player, QuestProgress progress, Quest quest) {
        return QuestAvailability.status(player.server, progress, player.getUUID(), quest, player);
    }

    /** For a player who may be offline. */
    public static QuestStatus status(MinecraftServer server, UUID playerId, Quest quest) {
        return QuestAvailability.status(server, QuestProgress.get(server), playerId, quest);
    }

    /** LOCKED for an id that is not in the book. */
    public static QuestStatus status(ServerPlayer player, String questId) {
        Quest quest = Quests.book().quest(questId);
        return quest == null ? QuestStatus.LOCKED : status(player, quest);
    }

    /**
     * Whether the requirements (all or any of the required quests completed by the player) hold. For a {@code together}
     * quest the town's progress counts: a requirement is met when any player has met it, so a newcomer, a building or
     * a story of the valley opens for everybody once one of them got there (everybody still has to take it).
     * Not so in a world where each player follows their own story ({@link Together#sharesProgress}).
     */
    public static boolean requirementsMet(ServerPlayer player, Quest quest) {
        return QuestAvailability.requirementsMet(player.server, QuestProgress.get(player.server), player.getUUID(), quest, player,
                Together.sharesProgress(player.server, quest));
    }

    /** Whether the quest was ever completed (a repeat in progress still counts). */
    public static boolean hasCompleted(ServerPlayer player, Quest quest) {
        return hasCompleted(player.server, player.getUUID(), quest);
    }

    /** The same for a player who may be offline. */
    public static boolean hasCompleted(MinecraftServer server, UUID player, Quest quest) {
        QuestState state = QuestProgress.get(server).state(player, quest.id());
        return state != null && state.completions() > 0;
    }

    /** The stored state of a quest for this player, or null if never accepted. */
    @Nullable
    public static QuestState state(ServerPlayer player, Quest quest) {
        return QuestProgress.get(player.server).state(player.getUUID(), quest.id());
    }

    /** A completed repeatable quest whose repeat is due now (for the {@code start} of a found quest). */
    public static boolean repeatDue(ServerPlayer player, Quest quest) {
        QuestState state = state(player, quest);
        return state != null && !state.isActive() && state.completions() > 0 && quest.repeat().isPresent()
                && QuestAvailability.repeatAllows(player.server, quest, state);
    }

    /**
     * For a completed repeatable: the ticks until it is offered again, 0 if it is available (or is not
     * completed), {@link #NEVER} if it never will be (not repeatable, or {@code max} reached). For a
     * {@code one_at_a_time} quest also the others' runs count.
     */
    public static long repeatWait(ServerPlayer player, Quest quest) {
        QuestState state = state(player, quest);
        if (state == null || state.isActive())
            return 0;
        long wait = QuestAvailability.repeatWait(player.server, quest, state);
        // one_at_a_time: the repeat runs from the last run of anybody
        if (!quest.oneAtATime() || wait == NEVER)
            return wait;
        long others = OneAtATime.othersWait(player.server, QuestProgress.get(player.server), player.getUUID(), quest);
        return others == NEVER ? NEVER : Math.max(wait, others);
    }

    // --- offers ---

    /**
     * The quests this giver offers this player right now, in front (for the Quests button and the ! sign). A quest taken
     * at a block ({@code accept_at}) is not among them: the block offers it ({@link #offeredAt}). Of the new offers, one
     * per colour of the mark is in front (the stale before the fresher, then the freshest), and the quests of a choice;
     * the others wait ({@link #waiting}, {@link OfferLimit}). With {@link dev.carb.frontierquests.api.OfferLines} on, only
     * the first new offer of each line is in either list.
     */
    public static List<Quest> offered(ServerPlayer player, String giver) {
        return GiverOffers.offered(player.server, QuestProgress.get(player.server), player.getUUID(), player, giver);
    }

    /**
     * The new offers of this giver that wait behind the ones in front, in the order they would come forward (the stale
     * ones first, then the freshest): the talk reaches them with «Anything else?» and the journal
     * lists their titles, greyed, under the giver.
     */
    public static List<Quest> waiting(ServerPlayer player, String giver) {
        return GiverOffers.split(player.server, QuestProgress.get(player.server), player.getUUID(), player, giver).waiting();
    }

    /**
     * The same for a caller that already knows the status of every quest of the book for this player (the journal):
     * {@code statusOf} answers for the quests of this giver and of the givers it stands in for.
     */
    public static List<Quest> waiting(ServerPlayer player, QuestProgress prog, String giver,
                                      Function<Quest, QuestStatus> statusOf) {
        return GiverOffers.split(player.server, prog, player.getUUID(), giver, statusOf).waiting();
    }

    /**
     * Since which game day the quest has been offered to the player: the day it was unlocked, as it orders the offers in
     * front, 0 for one offered from the start (no requirement that keeps a day); -1 if it is not OFFERED now. For the
     * townsfolk who come looking for a player who has left an offer lying.
     */
    public static long offeredSince(ServerPlayer player, Quest quest) {
        return GiverOffers.offeredSince(player, quest);
    }

    /** Whether the quest is OFFERED and its giver shows it to the player now, in front (not waiting, not held). */
    public static boolean offeredNow(ServerPlayer player, Quest quest) {
        return GiverOffers.offeredNow(player, quest);
    }

    /**
     * Whether the quest is OFFERED and its giver has it in front or waiting behind: the talk can give it now, the waiting
     * ones through «Anything else?» (a held one, whose line is under way with the giver or, with
     * {@link dev.carb.frontierquests.api.OfferLines} on, not the first new offer of its line, cannot).
     */
    public static boolean reachableNow(ServerPlayer player, Quest quest) {
        return GiverOffers.reachableNow(player, quest);
    }

    /**
     * Whether the quest is a mission of the story for the player now: under way or done as
     * a mission ({@link QuestState#mission}, kept after the chapter changes), or offered as one now (the yellow ones,
     * {@link StoryOffers}). Past the last chapter written, and in a pack without a story, the {@code main} field.
     */
    public static boolean isMission(ServerPlayer player, Quest quest) {
        return StoryOffers.mission(player.server, QuestProgress.get(player.server), player.getUUID(), quest);
    }

    /** The quests offered as missions to the player now, the yellow ones ({@link StoryOffers}); empty past the story. */
    public static java.util.Set<String> missionOffers(ServerPlayer player) {
        return StoryOffers.of(player.server, QuestProgress.get(player.server), player.getUUID()).missions();
    }

    /** The side quests the player has under way that count against the limit ({@link SideLimit}); 0 without a story. */
    public static int sideQuests(ServerPlayer player) {
        return StoryOffers.of(player.server, QuestProgress.get(player.server), player.getUUID()).sideActive();
    }

    /** The side quests of this giver the player has under way that count against the limits ({@link SideLimit}). */
    public static int sideQuests(ServerPlayer player, String giver) {
        return StoryOffers.of(player.server, QuestProgress.get(player.server), player.getUUID()).sideByGiver()
                .getOrDefault(giver, 0);
    }

    /** The side quests the player has under way that count, by giver ({@link SideLimit}); empty without a story. */
    public static java.util.Map<String, Integer> sideQuestsByGiver(ServerPlayer player) {
        return StoryOffers.of(player.server, QuestProgress.get(player.server), player.getUUID()).sideByGiver();
    }

    /**
     * Whether the player has as many side quests of this giver under way as {@link SideLimit#perGiver} allows: that
     * giver shows no side offer.
     */
    public static boolean giverFull(ServerPlayer player, String giver) {
        return StoryOffers.of(player.server, QuestProgress.get(player.server), player.getUUID()).giverFull(giver);
    }

    /** Whether the player has as many side quests under way as {@link SideLimit} allows: no side offer is shown. */
    public static boolean sideFull(ServerPlayer player) {
        return StoryOffers.of(player.server, QuestProgress.get(player.server), player.getUUID()).sideFull();
    }

    /** The quests this block ({@code accept_at}) offers this player right now, in book order. */
    public static List<Quest> offeredAt(ServerPlayer player, ResourceLocation block) {
        return GiverOffers.offeredAt(player, block);
    }

    /** The quests of this giver the player has active (for Deliver and the ? sign). */
    public static List<Quest> active(ServerPlayer player, String giver) {
        return GiverOffers.active(player, giver);
    }

    /** The offers follow other rules from now on: they are worked out again and every journal online is looked at. */
    public static void refreshOffers(MinecraftServer server) {
        StoryProgress.forget();
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            StateHooks.changed(server, player.getUUID());
    }

    // --- accept, give, abandon ---

    /** Accepts an OFFERED quest: it becomes ACTIVE with zeroed progress. */
    public static AcceptResult accept(ServerPlayer player, String questId) {
        return QuestTransitions.accept(player, questId, false);
    }

    /** Accepts a shared quest a companion has under way, also for a player whose own progress does not open it yet. */
    public static AcceptResult join(ServerPlayer player, String questId) {
        return QuestTransitions.accept(player, questId, true);
    }

    /** Whether a shared quest a companion has under way is open for the player to join now ({@link #join}). */
    public static boolean joinableNow(ServerPlayer player, Quest quest) {
        return GiverOffers.joinableNow(player, quest);
    }

    /**
     * Gives a quest already accepted (a {@code start} trigger, or an admin). A found quest is received once
     * only per player: a second give is refused unless {@code force}, which also restarts a completed or
     * active quest.
     */
    public static GiveResult give(ServerPlayer player, String questId, boolean force) {
        return QuestTransitions.give(player, questId, force);
    }

    public static GiveResult give(ServerPlayer player, String questId) {
        return give(player, questId, false);
    }

    /** Keeps the moment of a guide quest's start, for when the quest can start ({@link OwnerData#dueGuides}). */
    public static void rememberDue(MinecraftServer server, UUID owner, String questId) {
        OwnerRecords.rememberDue(server, owner, questId);
    }

    public static void forgetDue(MinecraftServer server, UUID owner, String questId) {
        OwnerRecords.forgetDue(server, owner, questId);
    }

    /**
     * Whether the {@code on_accept} items of a quest just taken are due in this run (and marks them given): once per run
     * for each player, so dropping the quest and taking it again does not hand them over twice. An admin reset or a
     * forced give starts afresh.
     */
    public static boolean takeAcceptItems(MinecraftServer server, UUID owner, Quest quest) {
        return OwnerRecords.takeAcceptItems(server, owner, quest);
    }

    /** Whether a found quest ({@code start}) was already received by this player. */
    public static boolean hasReceived(ServerPlayer player, Quest quest) {
        return OwnerRecords.hasReceived(player.server, player.getUUID(), quest.id());
    }

    /** Drops an ACTIVE optional quest ({@code main: false}, not a found one) back to OFFERED, losing its progress. */
    public static AbandonResult abandon(ServerPlayer player, String questId) {
        return QuestTransitions.abandon(player, questId);
    }

    /**
     * Admin: forgets a quest of this owner (its state and the found-quest receipt), so it is LOCKED or OFFERED
     * again. An ACTIVE one is deactivated first. False if the owner had nothing stored for it.
     */
    public static boolean reset(MinecraftServer server, UUID owner, String questId) {
        return QuestTransitions.reset(server, owner, questId);
    }

    /**
     * Takes back a quest under way that came to require another after the player took it, if nothing of it is done yet: it is
     * offered again once what it requires is done. False, and nothing changes, in every other case. The player may be offline.
     */
    public static boolean takeBack(MinecraftServer server, UUID owner, String questId) {
        return QuestTransitions.takeBack(server, owner, questId);
    }

    // --- progress ---

    /** The progress of a task; 0 if the quest has no state for this owner. */
    public static long progress(MinecraftServer server, UUID owner, Quest quest, int task) {
        return TaskProgress.progress(server, owner, quest, task);
    }

    /**
     * Sets the progress of a task of an ACTIVE quest, clamped to 0..target. In a {@code sequence} quest only
     * the current task can go up (any task can go down). Returns whether the stored value changed.
     */
    public static boolean setProgress(MinecraftServer server, UUID owner, Quest quest, int task, long value) {
        return TaskProgress.setProgress(server, owner, quest, task, value);
    }

    /** Mirrors world totals into personal states so requirements and offline completion read the same snapshot. */
    public static void syncPool(MinecraftServer server, Quest quest, PoolState pool) {
        TaskProgress.syncPool(server, quest, pool);
    }

    /** Adds to (or, negative, takes from) the progress of a task, with the rules of {@link #setProgress}. */
    public static boolean addProgress(MinecraftServer server, UUID owner, Quest quest, int task, long delta) {
        return setProgress(server, owner, quest, task, progress(server, owner, quest, task) + delta);
    }

    /**
     * Keeps what a townsfolk answered about a task of an ACTIVE quest, for the journal to show until the quest is
     * completed. A newer answer for the same task replaces the older. True if it changed.
     */
    public static boolean setAnswer(MinecraftServer server, UUID owner, Quest quest, int task,
                                    net.minecraft.network.chat.Component who, net.minecraft.network.chat.Component line) {
        return TaskProgress.setAnswer(server, owner, quest, task, new QuestState.Answer(who, line));
    }

    /** Clears the progress of every task of an ACTIVE quest. */
    public static boolean resetProgress(MinecraftServer server, UUID owner, Quest quest) {
        return TaskProgress.resetProgress(server, owner, quest);
    }

    /**
     * Game days an ACTIVE quest of this owner has stood still: since it was accepted (or restarted) or since the
     * progress of a task last changed. -1 if the quest is not active for the owner. A state saved before the day was
     * kept starts counting now (the first read stores today), so an old save never complains at once; a clock set
     * back counts as 0.
     */
    public static long idleDays(MinecraftServer server, UUID owner, Quest quest) {
        return TaskProgress.idleDays(server, owner, quest);
    }

    public static boolean isTaskDone(MinecraftServer server, UUID owner, Quest quest, int task) {
        return TaskProgress.isTaskDone(server, owner, quest, task);
    }

    /** The first task not done yet, -1 if all are. In a {@code sequence} quest it is the only task that can advance. */
    public static int currentTask(MinecraftServer server, UUID owner, Quest quest) {
        return TaskProgress.currentTask(server, owner, quest);
    }

    /** Whether this task can advance now, as the {@code task_mode} says. */
    public static boolean taskOpen(MinecraftServer server, UUID owner, Quest quest, int task) {
        return TaskProgress.taskOpen(server, owner, quest, task);
    }

    /** Whether the tasks are done as the {@code task_mode} asks: all, or any one (a quest with no task is done). */
    public static boolean areTasksDone(MinecraftServer server, UUID owner, Quest quest) {
        return TaskProgress.areTasksDone(server, owner, quest);
    }

    // --- completion and rewards ---

    /**
     * Completes a quest for {@code completer}: COMPLETED, one more completion, time recorded,
     * then {@link QuestCompletedEvent} for the completer and {@link QuestOfferedEvent} for each quest that
     * just became OFFERED. Works from ACTIVE and (for an admin) from nothing; refused if already COMPLETED.
     */
    public static CompleteResult complete(ServerPlayer completer, String questId) {
        Quest quest = Quests.book().quest(questId);
        if (quest == null)
            return CompleteResult.UNKNOWN_QUEST;
        return QuestTransitions.complete(completer.server, completer.getUUID(), completer, quest);
    }

    /**
     * Completes a quest for a player who is not there to take the rewards (a global counter reached its target
     * while they were offline): no {@link QuestCompletedEvent}, the state stays unclaimed ({@link #unclaimed})
     * until they log in.
     */
    public static CompleteResult completeOffline(MinecraftServer server, UUID player, String questId) {
        Quest quest = Quests.book().quest(questId);
        if (quest == null)
            return CompleteResult.UNKNOWN_QUEST;
        return QuestTransitions.complete(server, player, null, quest);
    }

    /** Records that the rewards of the last completion were given. */
    public static void markClaimed(MinecraftServer server, UUID owner, String questId) {
        OwnerRecords.markClaimed(server, owner, questId);
    }

    /** Rewards of the last completion of a quest still waiting for room (bit n = reward n); 0 = none. */
    public static long heldRewards(MinecraftServer server, UUID owner, String questId) {
        return OwnerRecords.heldRewards(server, owner, questId);
    }

    /**
     * What the owner was already paid for a quest that took in the ones of its chain (item id to count, {@code trigger:<id>}),
     * to be taken off its rewards; empty for nearly every quest.
     */
    public static java.util.Map<String, Integer> paidRewards(MinecraftServer server, UUID owner, String questId) {
        QuestState state = QuestProgress.get(server).state(owner, questId);
        return state == null ? java.util.Map.of() : state.paidRewards();
    }

    /**
     * Whether the owner had, from another quest, what this one gives now: its grade counts as
     * earned and its clothing is not given again, while the quest itself is still to do.
     */
    public static boolean earnedAhead(MinecraftServer server, UUID owner, String questId) {
        OwnerData data = QuestProgress.get(server).owner(owner);
        return data != null && data.earnedAhead.containsKey(questId);
    }

    /** Records which rewards of a quest are still held back; 0 clears them. */
    public static void setHeldRewards(MinecraftServer server, UUID owner, String questId, long held) {
        OwnerRecords.setHeldRewards(server, owner, questId, held);
    }

    /** The quests of a player with rewards held back until there is room for them (known quests only). */
    public static List<String> withHeldRewards(MinecraftServer server, UUID owner) {
        return OwnerRecords.withHeldRewards(server, owner);
    }

    /** The quests of a player that are completed but whose rewards were not given yet (known quests only). */
    public static List<String> unclaimed(MinecraftServer server, UUID owner) {
        return OwnerRecords.unclaimed(server, owner);
    }

    // --- unlocked items ---

    /** Unlocks items for the player (written by the {@code unlock} reward); true if any is new. */
    public static boolean unlock(ServerPlayer player, Collection<ResourceLocation> items) {
        return unlock(player.server, player.getUUID(), items);
    }

    public static boolean unlock(MinecraftServer server, UUID player, Collection<ResourceLocation> items) {
        return OwnerRecords.unlock(server, player, items);
    }

    public static boolean isUnlocked(ServerPlayer player, ResourceLocation item) {
        return OwnerRecords.isUnlocked(player.server, player.getUUID(), item);
    }

    // --- dishes made by hand ---

    /** Counts {@code count} items the player has just made with their own hands (see {@link OwnerData#made}). */
    public static void addMade(ServerPlayer player, ResourceLocation item, long count) {
        addMade(player.server, player.getUUID(), item, count);
    }

    public static void addMade(MinecraftServer server, UUID player, ResourceLocation item, long count) {
        OwnerRecords.addMade(server, player, item, count);
    }

    /** How many of the item the player made by hand and has not handed over yet. */
    public static long made(ServerPlayer player, ResourceLocation item) {
        return OwnerRecords.made(player.server, player.getUUID(), item);
    }

    public static java.util.Map<ResourceLocation, Long> madeItems(ServerPlayer player) {
        return OwnerRecords.madeItems(player.server, player.getUUID());
    }

    /** Uses up made-by-hand items that a giver kept. */
    public static void useMade(ServerPlayer player, ResourceLocation item, long count) {
        OwnerRecords.useMade(player.server, player.getUUID(), item, count);
    }
}
