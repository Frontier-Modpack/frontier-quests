package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.task.AdvancementTask;
import dev.carb.frontierquests.api.QuestItemSources;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.event.QuestAcceptedEvent;
import dev.carb.frontierquests.api.event.QuestCompletedEvent;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.progress.StateListener;
import dev.carb.frontierquests.api.quest.Quest;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.StatAwardEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * The quest runtime: follows the world and moves the progress of active quests. This class wires the game events and
 * is the entry point for the rest of the mod and for other mods; the work is done by package-private classes:
 * <ul>
 *   <li>{@link RuntimeIndex} holds the {@link ActiveTasks} index; an event with no active task of its type costs one
 *       map lookup ({@link EventTasks}).</li>
 *   <li>Every 10 ticks {@link PeriodicStep} checks {@code location} tasks (only for players standing in a chunk that
 *       has one) and recounts the items of players whose inventory may have changed.</li>
 *   <li>Event tasks (talk, location, trigger, join, kill, craft...) count from acceptance on. State tasks (item,
 *       counter, quests...) are computed at acceptance and whenever their input changes ({@link Settling}), and can
 *       go down. Counters, restorations and sites push their progress through {@link WorldProgress}.</li>
 *   <li>When the tasks are done, quests without a giver complete automatically. Quests with a giver wait for
 *       {@link Delivery#deliver}, or a talk task completed at that giver. {@link QuestReactions} follows acceptance
 *       and completion; {@link RewardGrants} pays.</li>
 *   <li>Quests given by events ({@code start}) are {@link QuestStarts}'; the login step is {@link Logins}'.</li>
 * </ul>
 * Server thread only. Everything held in memory belongs to the running server and is dropped when it stops.
 * <p>
 * Internal to Frontier Quests: other mods use {@link dev.carb.frontierquests.api.FrontierQuestsApi}.
 */
@org.jetbrains.annotations.ApiStatus.Internal
public final class QuestRuntime {
    private QuestRuntime() {}

    /** Hooks the runtime to the quest states and to the game events. Called once by the mod. */
    public static void register() {
        ActionTasks.register();
        BlockActionTasks.register();
        QuestStates.setListener(new StateListener() {
            @Override
            public void activated(MinecraftServer server, UUID owner, Quest quest) {
                RuntimeIndex.get(server).add(owner, quest);
            }

            @Override
            public void deactivated(MinecraftServer server, UUID owner, Quest quest) {
                RuntimeIndex.get(server).remove(owner, quest);
            }
        });
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ServerTickEvent.Post.class, e -> {
            int tick = e.getServer().getTickCount();
            if (tick % PeriodicStep.PERIOD == 0) {
                Logins.welcomeArrivals(e.getServer(), tick);
                tick(e.getServer(), e.getServer().getPlayerList().getPlayers(), tick);
            }
            TaskNotices.flush(e.getServer());
        });
        bus.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
                Colony.onLogin(player);
                Logins.loggedIn(player);
                settleTogether(player.server); // also finds members that went inactive while nobody was looking
            }
        });
        bus.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> {
            UUID id = e.getEntity().getUUID();
            if (e.getEntity() instanceof ServerPlayer player)
                StatTasks.credit(player);  // what was awarded in the last second
            Logins.forget(id);             // not joined yet: the wait starts over at the next login
            PeriodicStep.forget(id);
            GatherWaits.forget(id);
            QuestStarts.forget(id);
            // leaving does not unblock the others' together quests: the member still counts until inactive or removed
            if (e.getEntity() instanceof ServerPlayer player)
                Colony.onLogout(player);
        });
        bus.addListener(ServerStoppedEvent.class, e -> {
            reset();
            GatherWaits.clear();
            QuestItemSources.forgetHandOver();
            dev.carb.frontierquests.api.Givers.clearStandIns();   // the owning mod sets them again at the next start
        });
        bus.addListener(QuestAcceptedEvent.class, e -> {
            TaskNotices.accepted(e.getOwner(), e.getQuest());     // before the reactions: they may complete its tasks at once
            QuestReactions.accepted(e.getPlayer(), e.getQuest(), e.getOwner());
        });
        bus.addListener(QuestCompletedEvent.class, e -> QuestReactions.completed(e.getCompleter(), e.getQuest(), e.getOwner()));
        bus.addListener(dev.carb.frontierquests.api.event.QuestTaskCompletedEvent.class, e -> {
            TaskNotices.completed(e);
            if (e.getPlayer() != null) QuestReactions.taskCompleted(e.getPlayer(), e.getQuest());
        });
        // not AdvancementEarnEvent: that one is only for advancements with something to show on the screen
        bus.addListener(AdvancementEvent.AdvancementProgressEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer player && e.getAdvancementProgress().isDone())
                advancementEarned(player, e.getAdvancement().id());
        });
        bus.addListener(EventPriority.LOWEST, StatAwardEvent.class, StatTasks::onAward);   // the last word on the amount
        MeantForItems.register(bus);
        // inventory changes that announce themselves: the others are found by the periodic checks of tick()
        bus.addListener(ItemEntityPickupEvent.Post.class, e -> markDirty(e.getPlayer()));
        bus.addListener(ItemTossEvent.class, e -> markDirty(e.getPlayer()));
        bus.addListener(PlayerEvent.ItemCraftedEvent.class, e -> markDirty(e.getEntity()));
        bus.addListener(PlayerEvent.ItemSmeltedEvent.class, e -> markDirty(e.getEntity()));
        bus.addListener(PlayerContainerEvent.Open.class, e -> markDirty(e.getEntity()));
        bus.addListener(PlayerContainerEvent.Close.class, e -> markDirty(e.getEntity()));
    }

    /**
     * Forgets the index and what the steps remember about players (the server is stopping, or a test wants the index
     * rebuilt from the stored states). The waits already shown on the HUD are kept until the server stops.
     */
    public static void reset() {
        RuntimeIndex.clear();
        Logins.clear();
        PeriodicStep.clear();
        QuestStarts.clear();
        StatTasks.clear();
        TaskNotices.clear();
    }

    /** The {@code advancement} tasks of the player that wait for this one (the quests that start on it: the next step). */
    private static void advancementEarned(ServerPlayer player, ResourceLocation id) {
        ActiveTasks idx = RuntimeIndex.get(player.server);
        if (!idx.has(AdvancementTask.TYPE))
            return;
        Settling.settleEntries(player, idx.entries(AdvancementTask.TYPE, player.getUUID()).stream()
                .filter(entry -> entry.def() instanceof AdvancementTask task && task.advancement().equals(id)).toList(), new HashSet<>());
    }

    // --- the index ---

    /** The index of active tasks, built or rebuilt if the quest book or the server changed since it was. */
    public static ActiveTasks index(MinecraftServer server) {
        return RuntimeIndex.get(server);
    }

    /** Marks a player's inventory as possibly changed: their items are recounted at the next 10-tick step. */
    public static void markDirty(Player player) {
        PeriodicStep.markDirty(player);
    }

    // --- events from the code ---

    /**
     * An event for the event tasks of {@code type}: adds {@code amount} to every active task of that type of the
     * player whose definition passes the filter, then completes the quests that are done.
     * Returns whether any task moved. This is also how the other task types (kill, break_block, ...) plug in.
     */
    public static boolean hit(ServerPlayer player, TaskType<?> type, Predicate<TaskDef> filter, long amount) {
        return EventTasks.hit(player, type, filter, amount);
    }

    /** The quests this giver can be asked about now. */
    public static java.util.List<String> askable(ServerPlayer player, String giver) {
        return EventTasks.askable(player, giver);
    }

    /** The player asked this giver about one quest. */
    public static void asked(ServerPlayer player, String giver, String questId) {
        EventTasks.asked(player, giver, questId);
    }

    /** The open tasks of one type (see {@code FrontierQuestsApi#openTasks}). */
    public static java.util.List<ActiveTasks.Entry> openTasks(ServerPlayer player, TaskType<?> type) {
        return EventTasks.open(player, type);
    }

    /** One open task done at a townsfolk, closing its quest if it was the last. */
    public static boolean finishTask(ServerPlayer player, TaskType<?> type, String questId, int task) {
        return EventTasks.finish(player, type, questId, task);
    }

    /** The player talked to a quest giver. */
    public static void talked(ServerPlayer player, String giver) {
        EventTasks.talked(player, giver);
    }

    /** See {@link LostGifts}: the giver hands over again a quest item the player lost; the quest, or empty. */
    public static java.util.Optional<dev.carb.frontierquests.api.quest.Quest> giveLostGift(ServerPlayer player, String giver) {
        return LostGifts.giveAgain(player, giver);
    }

    /** See {@code FrontierQuestsApi#awaited}. */
    public static java.util.List<dev.carb.frontierquests.api.task.DeliverTask> awaited(ServerPlayer player) {
        return LostGifts.awaited(player);
    }

    /**
     * A named event from the code: completes {@code trigger} tasks with this id, then gives the quests whose
     * {@code start} names it (a quest the trigger itself gives does not count it).
     */
    public static void trigger(ServerPlayer player, ResourceLocation id) {
        EventTasks.trigger(player, id);
    }

    /** Starts attached to ordinary actions are granted after counting the event for already active tasks. */
    public static void startFromEvent(ServerPlayer player, TaskType<?> type, Predicate<TaskDef> filter) {
        QuestStarts.fromEvent(player, type, filter);
    }

    /**
     * Sets a global counter and moves every active {@code counter} task that reads it. A quest without a giver that is done
     * is completed by its player if online; else it is completed for them and the rewards wait for their next
     * login (not if it also asks to carry items: then it waits for them to log in with the items).
     */
    public static void setCounter(MinecraftServer server, ResourceLocation id, long value) {
        WorldProgress.setCounter(server, id, value);
    }

    /**
     * Sets the counter of one player and moves their active player-scope {@code counter} tasks that read it.
     * {@code actor}: the player themselves when the change comes from them (they complete the quests and get the
     * rewards even if not in the player list), else null.
     */
    public static void setPlayerCounter(MinecraftServer server, UUID player, ResourceLocation id, long value,
                                        @Nullable ServerPlayer actor) {
        WorldProgress.setPlayerCounter(server, player, id, value, actor);
    }

    /**
     * Pieces of a restoration group were mended, or the group changed (defined, reset, removed): moves every active
     * {@code restore} task of the group to the pieces mended now. {@code resized}: the group's total changed, so the
     * cached pages (their targets) are rebuilt and every journal is looked at again.
     */
    public static void restoreChanged(MinecraftServer server, String group, boolean resized) {
        WorldProgress.restoreChanged(server, group, resized);
    }

    /**
     * The groups of the active, unfinished {@code restore} tasks of a player (in a sequence only the current task):
     * where the world shows what is left to mend.
     */
    public static Set<String> restoreGroups(ServerPlayer player) {
        return WorldProgress.restoreGroups(player);
    }

    /**
     * Cells of a building site were done or undone, or the site changed state (opened, new stage, finished, reset):
     * moves every active {@code site} task of the site to the cells done now. {@code resized}: the site's project or stage
     * changed, so the cached pages (their targets) are rebuilt and every journal is looked at again.
     */
    public static void siteChanged(MinecraftServer server, ResourceLocation site, boolean resized) {
        WorldProgress.siteChanged(server, site, resized);
    }

    /** The sites the player has taken the job of (an active quest with a {@code site} task): their ghosts show in full. */
    public static Set<ResourceLocation> siteGroups(ServerPlayer player) {
        return WorldProgress.siteGroups(player);
    }

    // --- settling ---

    /**
     * Who is on board changed (a {@code together} quest taken, a member removed or gone inactive): settles the active
     * together quests of everybody, online and offline, and refreshes the journals (they show who is still missing).
     */
    public static void settleTogether(MinecraftServer server) {
        Settling.settleTogether(server);
    }

    // --- the periodic step ---

    /**
     * The 10-tick step: {@code location} tasks, and the recount of items for players whose inventory may have
     * changed. Public so that tests can run it for fake players.
     */
    public static void tick(MinecraftServer server, Collection<ServerPlayer> players, int tickCount) {
        PeriodicStep.tick(server, players, tickCount);
    }

    /**
     * Shows this player the "Waiting for ..." line of {@code quest} with these names (empty or null quest: none), as an
     * {@code everyone} location does; the HUD shows it even while the quest is only offered.
     */
    public static void setGatherWait(UUID player, @Nullable String quest, List<String> names) {
        GatherWaits.set(player, quest, names);
    }

    // --- login ---

    /** Ends the wait of a first-time player at once (game tests: the real login, without waiting the delay). */
    public static void welcomeNow(ServerPlayer player) {
        Logins.welcomeNow(player);
    }

    /**
     * The login step: first-join quests, rewards waiting for the player, state tasks. Public so that tests can run it
     * for fake players.
     */
    public static void onLogin(ServerPlayer player) {
        Logins.onLogin(player);
    }

    /** Rewards held back for lack of room (a full purse) that fit now; Frontier calls it when the player gains room. */
    public static void grantHeld(ServerPlayer player) {
        RewardGrants.grantHeld(player);
    }
}
