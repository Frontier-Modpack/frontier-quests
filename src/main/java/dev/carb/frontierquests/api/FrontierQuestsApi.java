package dev.carb.frontierquests.api;

import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.reward.Rewards;
import dev.carb.frontierquests.runtime.Delivery;
import dev.carb.frontierquests.runtime.QuestRuntime;
import dev.carb.frontierquests.runtime.Together;
import dev.carb.frontierquests.runtime.WorldMode;
import dev.carb.frontierquests.api.quest.ColonyMember;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import dev.carb.frontierquests.api.quest.AbandonResult;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.CompleteResult;
import dev.carb.frontierquests.api.quest.DeliverResult;
import dev.carb.frontierquests.api.quest.QuestPreview;

/**
 * What other mods call. Everything runs on the server thread. Quest ids
 * are the ids in the quest files ({@code farmer/seed_hunting}), giver ids the ones of the NPCs
 * ({@code village_farmer}), trigger and counter ids namespaced ({@code mymod:freight/iron}).
 * Events the mod posts on {@code NeoForge.EVENT_BUS}: {@code QuestOfferedEvent}, {@code QuestAcceptedEvent},
 * {@code QuestCompletedEvent}, {@code QuestProgressClearedEvent} (package {@code api.event}). Task, reward and
 * condition types are added
 * through {@link QuestRegistries}.
 */
public final class FrontierQuestsApi {
    private static final FrontierQuestsApi INSTANCE = new FrontierQuestsApi();

    private FrontierQuestsApi() {}

    public static FrontierQuestsApi get() {
        return INSTANCE;
    }

    // --- events from the code ---

    /**
     * A named event: completes the player's {@code trigger} tasks with this id,
     * and gives the quests whose {@code start} names it (once, with their chance).
     */
    public void trigger(ServerPlayer player, ResourceLocation id) {
        QuestRuntime.trigger(player, id);
    }

    /**
     * Pieces of a restoration group were mended or the group changed: the {@code restore} tasks of the group follow
     * (see {@link dev.carb.frontierquests.api.task.RestoreTask#source}). {@code resized}: its total changed.
     */
    public void restoreChanged(MinecraftServer server, String group, boolean resized) {
        QuestRuntime.restoreChanged(server, group, resized);
    }

    /** The groups the player has an unfinished {@code restore} task for now. */
    public java.util.Set<String> restoreGroups(ServerPlayer player) {
        return QuestRuntime.restoreGroups(player);
    }

    /**
     * Cells of a building site were done or undone, or the site changed state: the {@code site} tasks of the site
     * follow (see {@link dev.carb.frontierquests.api.task.SiteTask#source}). {@code resized}: its totals may have changed.
     */
    public void siteChanged(MinecraftServer server, ResourceLocation site, boolean resized) {
        QuestRuntime.siteChanged(server, site, resized);
    }

    /** The sites the player has an active quest with a {@code site} task for now (the ghosts shown in full). */
    public java.util.Set<ResourceLocation> siteGroups(ServerPlayer player) {
        return QuestRuntime.siteGroups(player);
    }

    public void trigger(ServerPlayer player, String id) {
        trigger(player, ResourceLocation.parse(id));
    }

    /** The ids of the quests this giver can be asked about now: the Ask buttons of the talk window. */
    public java.util.List<String> askable(ServerPlayer player, String giverId) {
        return QuestRuntime.askable(player, giverId);
    }

    /** The player pressed Ask about this quest of the giver: its talk task moves (opening the talk no longer does). */
    public void asked(ServerPlayer player, String giverId, String questId) {
        QuestRuntime.asked(player, giverId, questId);
    }

    /** One task of an active quest of the player that can move now. */
    public record OpenTask(Quest quest, int task, TaskDef def) {}

    /**
     * The open, unfinished tasks of one type the player has (in a {@code sequence} or a {@code finale} only those whose turn
     * has come): for a mod's own task type, whose runtime lives in that mod. Read from the index of active tasks.
     */
    public List<OpenTask> openTasks(ServerPlayer player, TaskType<?> type) {
        return QuestRuntime.openTasks(player, type).stream().map(e -> new OpenTask(e.quest(), e.task(), e.def())).toList();
    }

    /**
     * Marks an open task of a mod's own type as done at a townsfolk; the quest closes there if that was the last one, also
     * when another giver gave it. False if the task is not open.
     */
    public boolean finishTask(ServerPlayer player, TaskType<?> type, String questId, int task) {
        return QuestRuntime.finishTask(player, type, questId, task);
    }

    /**
     * Something a mod's own task type waits for has happened: adds {@code amount} to every open task of the type whose
     * definition passes the filter, then completes the quests that are done (as the kill and place tasks do). False if no
     * task moved: cheap when the player has none, the index of active tasks is asked first.
     */
    public boolean advance(ServerPlayer player, TaskType<?> type, java.util.function.Predicate<TaskDef> filter, long amount) {
        return QuestRuntime.hit(player, type, filter, amount);
    }

    /**
     * A townsfolk answered the player about a task of an active quest: the journal keeps the line under the task until the
     * quest is completed. {@code line} is a translatable component, read in the client's language.
     */
    public void answered(ServerPlayer player, String questId, int task, net.minecraft.network.chat.Component who,
                         net.minecraft.network.chat.Component line) {
        dev.carb.frontierquests.api.quest.Quest quest = QuestLookup.quest(questId);
        if (quest != null)
            dev.carb.frontierquests.progress.QuestStates.setAnswer(player.server, player.getUUID(), quest, task, who, line);
    }

    /**
     * What a building site still asks to be brought for the stage waiting for its material, item id to
     * how many, in the order to show; empty once it has it all, while it is built, cleared or closed. The journal shows
     * it under every open {@code site} task of the site (with a {@code stage}, only while that stage is the one supplied),
     * for each player with the quest: the same list for everybody, since the material is the site's. Call it when the
     * list changes (opening a stage, material brought, the stage built); an unchanged list sends nothing. Server thread.
     *
     * @param stageId    the stage's id in the site's file (null if it has none)
     * @param stageIndex the stage's number, from 0
     */
    public void siteNeeds(MinecraftServer server, ResourceLocation site, @org.jetbrains.annotations.Nullable String stageId,
                          int stageIndex, java.util.Map<ResourceLocation, Integer> items) {
        dev.carb.frontierquests.runtime.SiteNeeds.set(server, site, stageId, stageIndex, items);
    }

    /** The player talked to this quest giver (call when its dialogue opens). */
    public void talked(ServerPlayer player, String giverId) {
        QuestRuntime.talked(player, giverId);
    }

    /**
     * The player talks to this giver: if a {@code talk} task of theirs handed an item that a later {@code deliver} task
     * still waits for, and the player has none of it left, the giver hands over another. The quest
     * whose item was given again, so the caller can say a line about it; empty if nothing was missing.
     */
    public Optional<Quest> giveLostGift(ServerPlayer player, String giverId) {
        return QuestRuntime.giveLostGift(player, giverId);
    }

    /**
     * The open {@code deliver} tasks of the player's quests for which they carry fewer items than still asked: a place
     * that gave such an item once may give it again. Reads the active quests: for a click, not for a tick.
     */
    public List<dev.carb.frontierquests.api.task.DeliverTask> awaited(ServerPlayer player) {
        return QuestRuntime.awaited(player);
    }

    /**
     * Sets a global server counter (the freight totals). Every active {@code counter} task that reads it moves,
     * for every player; only quests without a giver complete automatically (offline rewards wait for their
     * next login).
     */
    public void setCounter(ResourceLocation id, long value) {
        QuestRuntime.setCounter(server(), id, value);
    }

    public void setCounter(String id, long value) {
        setCounter(ResourceLocation.parse(id), value);
    }

    public long counter(ResourceLocation id) {
        return QuestProgress.get(server()).counter(id);
    }

    public long counter(String id) {
        return counter(ResourceLocation.parse(id));
    }

    /**
     * Adds to the counter of a player (negative takes away, never below 0): the mail receipts, the freight orders.
     * Every active player-scope {@code counter} task of theirs that reads it moves; they get the rewards of the
     * quests it completes.
     */
    public void addPlayerCounter(ServerPlayer player, ResourceLocation id, long delta) {
        long value = Math.max(0, QuestProgress.get(player.server).playerCounter(player.getUUID(), id) + delta);
        QuestRuntime.setPlayerCounter(player.server, player.getUUID(), id, value, player);
    }

    /** Sets the counter of a player who may be offline. Quests that are done complete like for {@link #setCounter}. */
    public void setPlayerCounter(MinecraftServer server, UUID player, ResourceLocation id, long value) {
        QuestRuntime.setPlayerCounter(server, player, id, Math.max(0, value), null);
    }

    /** The counter of a player; 0 if never set. */
    public long playerCounter(ServerPlayer player, ResourceLocation id) {
        return playerCounter(player.getUUID(), id);
    }

    /** The counter of a player who may be offline. */
    public long playerCounter(UUID player, ResourceLocation id) {
        return QuestProgress.get(server()).playerCounter(player, id);
    }

    // --- quests of a player ---

    /**
     * Whether the player had already completed the quest when his saved data was moved to the story in chapters
     * (schema 3); false for players who began after it. Offline players too. For a line a character says once
     * in passing to those who handed the quest in before a hand-in line existed.
     */
    public boolean doneBeforeStory(UUID player, String questId) {
        var data = QuestProgress.get(server()).owner(player);
        return data != null && data.wasDoneBeforeStory(questId);
    }

    /** Whether the player completed the quest at least once. False for an unknown quest. */
    public boolean isCompleted(ServerPlayer player, String questId) {
        Quest quest = Quests.book().quest(questId);
        return quest != null && QuestStates.hasCompleted(player, quest);
    }

    /** The same for a player who may be offline (machines at work). */
    public boolean isCompleted(MinecraftServer server, UUID player, String questId) {
        Quest quest = Quests.book().quest(questId);
        return quest != null && QuestStates.hasCompleted(server, player, quest);
    }

    /** Whether any stored player of this world (online or not) completed the quest at least once. Scans the stored states: call rarely. */
    public boolean completedByAnyone(MinecraftServer server, String questId) {
        return QuestProgress.get(server).completedQuestIds().contains(questId);
    }

    /** The stored players of this world (online or not) who completed the quest at least once. Scans the stored states: call rarely. */
    public java.util.Set<UUID> completedBy(MinecraftServer server, String questId) {
        java.util.Set<UUID> players = new java.util.HashSet<>();
        QuestProgress.get(server).forEachCompleted((player, quest, at) -> {
            if (quest.equals(questId))
                players.add(player);
        });
        return players;
    }

    /**
     * Completes the quest for the player as if they had done its tasks: the rewards and the quests it starts follow
     * (the completion event runs them). Refused if already completed.
     */
    public boolean complete(ServerPlayer player, String questId) {
        return QuestStates.complete(player, questId) == CompleteResult.OK;
    }

    /**
     * After an update that gave a quest a new requirement: takes it back from a player who has it under way without what it
     * now requires, if nothing of it is done yet. It is offered again in its turn. False if nothing changed.
     */
    public boolean takeBack(MinecraftServer server, UUID player, String questId) {
        return QuestStates.takeBack(server, player, questId);
    }

    /**
     * Game days an active quest of the player has stood still: since it was accepted or since a task last moved. -1 if
     * the quest is unknown or not active. Saves from before this was kept start counting on the first read.
     */
    public long idleDays(ServerPlayer player, String questId) {
        Quest quest = Quests.book().quest(questId);
        return quest == null ? -1 : QuestStates.idleDays(player.server, player.getUUID(), quest);
    }

    /**
     * The player's active missions of the story ({@link #isMission}: taken as a mission, or {@code main} past the last
     * chapter written and in a pack without a story; not repeatable, not an event) with the game days each has stood
     * still (see {@link #idleDays}), in no particular order. Reads the player's stored states only.
     */
    public java.util.Map<Quest, Long> idleMainQuests(ServerPlayer player) {
        var data = QuestProgress.get(player.server).owner(player.getUUID());
        if (data == null)
            return java.util.Map.of();
        java.util.Map<Quest, Long> idle = new java.util.HashMap<>();
        for (var entry : java.util.List.copyOf(data.quests().entrySet())) {
            Quest quest = entry.getValue().isActive() ? Quests.book().quest(entry.getKey()) : null;
            if (quest != null && !quest.isRepeatable() && !quest.event() && QuestStates.isMission(player, quest))
                idle.put(quest, QuestStates.idleDays(player.server, player.getUUID(), quest));
        }
        return idle;
    }

    // --- the story in chapters ---

    /**
     * The chapter of the story the player has reached, from 0 (the prologue); the number of chapters when he is past the
     * last chapter written; 0 when the pack has no story. Read from the saved progress, offline players too. See
     * {@link dev.carb.frontierquests.api.event.ChapterOpenedEvent} for the moment a chapter opens.
     */
    public int chapter(MinecraftServer server, UUID player) {
        return dev.carb.frontierquests.progress.StoryProgress.reached(QuestProgress.get(server), player);
    }

    /**
     * The highest chapter any player of this world has reached. The quests of the town follow it, except the
     * {@code together} ones when the players each follow their own story ({@link PlayMode#SEPARATE}).
     */
    public int chapterOfTheTown(MinecraftServer server) {
        return dev.carb.frontierquests.progress.StoryProgress.reachedByAnyone(QuestProgress.get(server));
    }

    /** How many chapters the loaded story has; 0 for a pack without a story. */
    public int chapterCount() {
        return Quests.book().story().chapterCount();
    }

    /**
     * The place of the chapter with this id in the loaded story (0 = the prologue), or -1 when no chapter has it. The
     * Core's dialogue names chapters by id ({@code chapter_at_least}, {@code chapter_below}), so a reordered story keeps
     * its lines in step.
     */
    public int chapterIndex(String chapterId) {
        return Quests.book().story().indexOf(chapterId);
    }

    /** The chapter that holds a quest (0 = the prologue), or -1 for a side quest or a pack without a story. */
    public int chapterOf(String questId) {
        return Quests.book().chapterOf(questId);
    }

    /**
     * Whether the quest is a mission of the story for the player now: the yellow mark and the star. Under way or done as a mission (it stays one after the chapter changes), or offered as one now:
     * for each mission of the chapter reached the next quest on offer, the branches of a {@code requires_any} on the way
     * while none is done, the town's quests of a chapter a companion reached. Past the last chapter written, and in a
     * pack without a story, the {@code main} field.
     */
    public boolean isMission(ServerPlayer player, Quest quest) {
        return QuestStates.isMission(player, quest);
    }

    /** The side quests the player has under way that count against the limit ({@link #setSideLimit}); 0 without a story. */
    public int sideQuests(ServerPlayer player) {
        return QuestStates.sideQuests(player);
    }

    /** Whether the player is at the limit of side quests under way: no side offer is in front, none can be taken. */
    public boolean sideFull(ServerPlayer player) {
        return QuestStates.sideFull(player);
    }

    /**
     * Whether the player is at the limit of side quests under way of this giver ({@link #setSidePerGiver}): that giver
     * has no side offer in front, and none of its can be taken.
     */
    public boolean giverFull(ServerPlayer player, String giverId) {
        return QuestStates.giverFull(player, giverId);
    }

    /** LOCKED for an unknown quest. */
    public QuestStatus status(ServerPlayer player, String questId) {
        return QuestStates.status(player, questId);
    }

    /** The quests this giver offers the player now, in front (for the Quests button and the ! sign). */
    public List<Quest> offered(ServerPlayer player, String giverId) {
        return QuestStates.offered(player, giverId);
    }

    /**
     * The new offers of this giver that wait behind those in front, the freshest first (for «Anything else?» in the
     * talk): one new offer in front per colour of the mark ({@link #setOfferSlots}).
     */
    public List<Quest> waiting(ServerPlayer player, String giverId) {
        return QuestStates.waiting(player, giverId);
    }

    /**
     * Since which game day ({@code dayTime / 24000}) the quest has been offered to the player: the day its requirements
     * came to hold, the same day that puts the freshest offer in front; 0 for one offered from the start, -1 if it is not
     * offered now.
     */
    public long offeredSince(ServerPlayer player, Quest quest) {
        return QuestStates.offeredSince(player, quest);
    }

    /**
     * Whether the quest is OFFERED to the player and its giver shows it now, in front: of the new offers an NPC shows one
     * per colour of the mark, the freshest; the others wait.
     */
    public boolean offeredNow(ServerPlayer player, Quest quest) {
        return QuestStates.offeredNow(player, quest);
    }

    /** Whether the quest is OFFERED and its giver has it in front or waiting: the talk may give it now (the Accept button). */
    public boolean reachableNow(ServerPlayer player, Quest quest) {
        return QuestStates.reachableNow(player, quest);
    }

    /**
     * The rule of the places of the new offers: one in front per place, which is the colour of the giver's mark (see
     * {@link OfferSlots}). Set once at startup by the mod that draws the marks; null puts back the engine's own.
     */
    public void setOfferSlots(OfferSlots.Rule rule) {
        OfferSlots.set(rule);
    }

    /**
     * Whether a giver offers one new quest per line at a time, the first of the line (see {@link OfferLines}). Off
     * unless the pack turns it on at startup.
     */
    public void setOneOfferPerLine(boolean on) {
        OfferLines.setOnePerLine(on);
    }

    /**
     * One side offer per giver, while the pack has a story: set once at startup. See
     * {@link OfferLines#setOnePerGiver}.
     */
    public void setOneOfferPerGiver(boolean on) {
        OfferLines.setOnePerGiver(on);
    }

    /**
     * At most {@code max} side quests under way for each player, while the pack has a story; 0 removes the limit. Set
     * once at startup. See {@link dev.carb.frontierquests.progress.SideLimit}.
     */
    public void setSideLimit(int max) {
        dev.carb.frontierquests.progress.SideLimit.set(max);
    }

    /**
     * At most {@code max} side quests under way of each giver for each player, while the pack has a story; 0 removes
     * the limit. Set once at startup. See {@link dev.carb.frontierquests.progress.SideLimit}.
     */
    public void setSidePerGiver(int max) {
        dev.carb.frontierquests.progress.SideLimit.setPerGiver(max);
    }

    /** The quests of this giver the player has active (for the Deliver button and the ? sign). */
    public List<Quest> active(ServerPlayer player, String giverId) {
        return QuestStates.active(player, giverId);
    }

    /**
     * Whether the quest is a page of the Album (the collector of a collection): never
     * offered, never delivered, closed by {@link #showAlbum}.
     */
    public boolean isAlbumPage(Quest quest) {
        return dev.carb.frontierquests.quest.Quests.book().isAlbumPage(quest);
    }

    /** The full pages of the Album this giver keeps and the player can show now (the «Show the album» button). */
    public List<Quest> albumToShow(ServerPlayer player, String giverId) {
        return dev.carb.frontierquests.runtime.Albums.toShow(player, giverId);
    }

    /** Shows the album to this giver: each full page of his closes with its prize. Returns the pages closed. */
    public List<Quest> showAlbum(ServerPlayer player, String giverId) {
        return dev.carb.frontierquests.runtime.Albums.show(player, giverId);
    }

    /**
     * The "Waiting for ..." line of an {@code everyone} location, set by other code: this player has reached the place
     * of {@code questId} and waits for {@code names}. Sent only when it changes; null or empty names clear it. The
     * quest may still be only offered: the HUD then shows its title with the line.
     */
    public void gatherWait(ServerPlayer player, @org.jetbrains.annotations.Nullable String questId, List<String> names) {
        dev.carb.frontierquests.runtime.QuestRuntime.setGatherWait(player.getUUID(), questId, names);
    }

    public AcceptResult accept(ServerPlayer player, String questId) {
        return QuestStates.accept(player, questId);
    }

    /** The quests this block offers the player now ({@code accept_at} in the quest JSON), in book order. */
    public List<Quest> offeredAt(ServerPlayer player, ResourceLocation block) {
        return QuestStates.offeredAt(player, block);
    }

    /**
     * The player used a block that offers quests ({@code accept_at}): accepts every quest it offers them now and
     * returns those accepted (empty: nothing to take, the block's mod answers with a sound of its own).
     */
    public List<Quest> acceptAt(ServerPlayer player, ResourceLocation block) {
        List<Quest> accepted = new java.util.ArrayList<>();
        for (Quest quest : QuestStates.offeredAt(player, block))
            if (QuestStates.accept(player, quest.id()) == AcceptResult.OK)
                accepted.add(quest);
        return accepted;
    }

    /**
     * The player chose one quest at a block that offers several (a book of a series): accepts it only if this block
     * offers it to them now; {@code SERIES_FULL} if the block's limit ({@link #limitTakenAt}) is reached.
     */
    public AcceptResult acceptAt(ServerPlayer player, ResourceLocation block, String questId) {
        Quest quest = Quests.book().quest(questId);
        if (quest == null)
            return AcceptResult.UNKNOWN_QUEST;
        if (!quest.acceptAt().map(block::equals).orElse(false))
            return AcceptResult.NOT_OFFERED;
        return QuestStates.accept(player, questId);
    }

    /**
     * At most {@code max} quests taken at this block under way at once for each player. Set once at start by the
     * block's mod; the block keeps listing all it
     * offers, quests already under way stay valid, and only {@link #accept}/{@link #acceptAt} are held back.
     */
    public void limitTakenAt(ResourceLocation block, int max) {
        dev.carb.frontierquests.progress.TakenAtLimit.set(block, max);
    }

    /** The quests taken at this block the player has under way now, in book order. */
    public List<Quest> activeAt(ServerPlayer player, ResourceLocation block) {
        return dev.carb.frontierquests.progress.TakenAtLimit.active(player, block);
    }

    /**
     * Hands a {@code fixed} quest to the player, from the start again even if they did it before (a lent rifle, every loan).
     * Not for a quest that is already active: the caller checks {@link #status} first. No chat line, no toast.
     */
    public boolean give(ServerPlayer player, String questId) {
        var quest = dev.carb.frontierquests.quest.Quests.book().quest(questId);
        return quest != null && quest.fixed()
                && QuestStates.give(player, questId, true) == dev.carb.frontierquests.api.quest.GiveResult.OK;
    }

    /** Whether the player may take one more quest at this block now (always true without a limit). */
    public boolean roomAt(ServerPlayer player, ResourceLocation block) {
        return dev.carb.frontierquests.progress.TakenAtLimit.hasRoom(player, block);
    }

    public AbandonResult abandon(ServerPlayer player, String questId) {
        return QuestStates.abandon(player, questId);
    }

    /**
     * The Deliver button: closes ready reports and hands items to delivery quests of this giver (taking the items
     * if the quest consumes them), by installments, and completes those that are done (rewards go to the player).
     */
    public DeliverResult deliver(ServerPlayer player, String giverId) {
        return Delivery.deliver(player, giverId);
    }

    /** For the Deliver tooltip: deliveries and ready reports of the giver. Reports without items have no task previews. Takes nothing. */
    public List<QuestPreview> deliverPreview(ServerPlayer player, String giverId) {
        return Delivery.preview(player, giverId);
    }

    /**
     * The Deliver chooser: like {@link #deliver(ServerPlayer, String)} but for one quest only. The result is empty if
     * the quest is not an active delivery or ready report of that giver for the player.
     */
    public DeliverResult deliver(ServerPlayer player, String giverId, String questId) {
        return Delivery.deliver(player, giverId, questId);
    }

    /** The preview of one delivery quest of the giver; empty if it is not an active one of that giver. */
    public Optional<QuestPreview> deliverPreview(ServerPlayer player, String giverId, String questId) {
        return Delivery.preview(player, giverId, questId);
    }

    /**
     * How the players of this world go through the shared quests: {@link PlayMode#TOGETHER} until somebody chooses. Saved
     * with the world.
     */
    public PlayMode playMode(MinecraftServer server) {
        return WorldMode.get(server).mode();
    }

    /** Whether somebody chose the mode of this world ({@link #setPlayMode}), even the one it already had. */
    public boolean playModeChosen(MinecraftServer server) {
        return WorldMode.get(server).chosen();
    }

    /**
     * Chooses the mode of this world, at any moment of the game. Whoever may choose is up to the caller. The offers and the
     * journals of the players online follow at once. Going {@link PlayMode#SEPARATE}, the quests that were only waiting for
     * somebody close; going back {@link PlayMode#TOGETHER}, the quests under way wait for everybody again (also where a
     * player had chosen to go on without those missing) and the ones done stay done. The totals of the shared deliveries
     * already opened do not change. Posts {@link dev.carb.frontierquests.api.event.WaitingChangedEvent} when the mode changed.
     */
    public void setPlayMode(MinecraftServer server, PlayMode mode) {
        WorldMode.choose(server, mode);
    }

    /**
     * The active members a shared quest still waits for, by name: those who have not taken it. Empty when it waits for
     * nobody: it is not {@code together}, everybody took it, or the players each follow their own story and its chapter is
     * not one that waits (or somebody chose to go on). Also empty for an unknown quest.
     */
    public List<ColonyMember> waitingFor(MinecraftServer server, String questId) {
        Quest quest = Quests.book().quest(questId);
        return quest == null ? List.of() : Together.missing(server, quest);
    }

    /** The active members some shared quest with this trigger still waits for; empty when the world may change for it. */
    public List<ColonyMember> waitingFor(MinecraftServer server, ResourceLocation trigger) {
        return Together.missing(server, trigger);
    }

    /**
     * Whether the player may choose now to go on without those the quest waits for: only in {@link PlayMode#SEPARATE}, for a
     * quest of a chapter with {@code waits_for_all} that the player has under way and that waits for somebody.
     */
    public boolean canGoAhead(ServerPlayer player, String questId) {
        Quest quest = Quests.book().quest(questId);
        return quest != null && Together.canGoAhead(player, quest);
    }

    /**
     * Goes on without those missing, as the button of the journal does: from now on the whole chapter of the quest waits for
     * nobody, for every player, and what was only waiting closes. False, and nothing happens, unless {@link #canGoAhead}.
     * Posts {@link dev.carb.frontierquests.api.event.WaitingChangedEvent}.
     */
    public boolean goAhead(ServerPlayer player, String questId) {
        Quest quest = Quests.book().quest(questId);
        return quest != null && Together.goAhead(player, quest);
    }

    /**
     * Whether the world may change for this trigger now: true unless a shared quest
     * ({@code together}) waits for it and some active colony member (online, or seen recently) has not taken that quest yet.
     * When the players each follow their own story ({@link PlayMode#SEPARATE}) only the quests of a chapter with
     * {@code waits_for_all} wait. See {@link #waitingFor(MinecraftServer, ResourceLocation)} for who is missing.
     */
    public boolean everybodyOnBoard(MinecraftServer server, ResourceLocation trigger) {
        return dev.carb.frontierquests.runtime.Together.missing(server, trigger).isEmpty();
    }

    /**
     * Whether this player has taken every shared quest that waits for everybody and for this trigger (true when none waits):
     * when the world change is held back and this is false, the player is one of those missing.
     */
    public boolean onBoard(ServerPlayer player, ResourceLocation trigger) {
        return dev.carb.frontierquests.runtime.Together.aboard(player.server, player.getUUID(), trigger);
    }

    /** The colony members (every real player who logged in), by name, with whether they are online and still active. */
    public java.util.List<dev.carb.frontierquests.api.quest.ColonyMember> colonyMembers(MinecraftServer server) {
        return dev.carb.frontierquests.runtime.Colony.members(server);
    }

    /**
     * Removes an offline member by name or UUID so they no longer hold back the shared quests, and
     * re-settles the waiting together quests of everybody. False if there is no such member or they are online.
     */
    public boolean removeColonyMember(MinecraftServer server, String nameOrId) {
        var member = dev.carb.frontierquests.runtime.Colony.find(server, nameOrId);
        if (member == null || !dev.carb.frontierquests.runtime.Colony.remove(server, member.id()))
            return false;
        dev.carb.frontierquests.runtime.QuestRuntime.settleTogether(server);
        return true;
    }

    // --- world actions and external progress sources ---

    /**
     * A completed merchant transaction, for {@code trade} tasks: {@code shop} is the shop's id, {@code selling} is from
     * the player's point of view, {@code count} the number of items traded. Server thread.
     */
    public void traded(ServerPlayer player, String shop, net.minecraft.world.item.ItemStack item, int count, boolean selling) {
        dev.carb.frontierquests.runtime.WorldActionTasks.traded(player, shop, item, count, selling);
    }

    /**
     * Supplies the saved-region lookup that {@code region} tasks read: whether the player stands in the region with
     * this id. Call once during mod setup; null clears it (no player is in any region).
     */
    public void setRegionProvider(@org.jetbrains.annotations.Nullable java.util.function.BiPredicate<ServerPlayer, String> regions) {
        dev.carb.frontierquests.runtime.WorldActionTasks.setRegionProvider(regions == null ? null : regions::test);
    }

    /**
     * Sets the namespace assumed for content ids written without one ({@code "site": "bank"}, {@code <zone:river>}):
     * {@code minecraft} by default. Call once from the mod constructor, before any quest file is read, on both sides.
     */
    public void setDefaultNamespace(String namespace) {
        DefaultNamespace.set(namespace);
    }

    /** Supplies the restoration groups that {@code restore} tasks count. Call once during mod setup. */
    public void setRestoreSource(dev.carb.frontierquests.api.task.RestoreTask.Source source) {
        dev.carb.frontierquests.api.task.RestoreTask.source(source);
    }

    /** Supplies the building sites that {@code site} tasks count. Call once during mod setup. */
    public void setSiteSource(dev.carb.frontierquests.api.task.SiteTask.Source source) {
        dev.carb.frontierquests.api.task.SiteTask.source(source);
    }

    /**
     * The player has just made these items with their own hands at a cooking station: taken by hand
     * from its output, or made with their own click. {@code made_by_self} deliveries accept only items counted here. The
     * caller sends only real players' work: never a fake player (Create's deployer), never an output pulled by a hopper,
     * a funnel or another machine. Only items some {@code made_by_self} delivery asks for are kept. Server thread.
     */
    public void madeByHand(ServerPlayer player, ItemStack stack) {
        if (!stack.isEmpty() && dev.carb.frontierquests.progress.MadeByHand.wanted(stack.getItemHolder()))
            QuestStates.addMade(player, BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getCount());
    }

    /** As {@link #madeByHand(ServerPlayer, ItemStack)}, for a cook who may be offline (a batch that finished while away). */
    public void madeByHand(MinecraftServer server, UUID player, ItemStack stack) {
        if (!stack.isEmpty() && dev.carb.frontierquests.progress.MadeByHand.wanted(stack.getItemHolder()))
            QuestStates.addMade(server, player, BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getCount());
    }

    /** How many of the item the player made by hand and has not handed over yet. */
    public long madeByHand(ServerPlayer player, Item item) {
        return QuestStates.made(player, BuiltInRegistries.ITEM.getKey(item));
    }

    /** Whether a {@code unlock} reward opened this item for the player. */
    public boolean isUnlocked(ServerPlayer player, ResourceLocation item) {
        return QuestStates.isUnlocked(player, item);
    }

    public boolean isUnlocked(ServerPlayer player, Item item) {
        return isUnlocked(player, BuiltInRegistries.ITEM.getKey(item));
    }

    // --- registration ---

    /** Lets a mod tell an item reward itself; when it returns true the engine's own chat line is skipped. */
    public void onItemReward(java.util.function.BiPredicate<ServerPlayer, net.minecraft.world.item.ItemStack> teller) {
        dev.carb.frontierquests.reward.Rewards.onItemReward(teller);
    }

    /**
     * A deadline the caller keeps for {@code questId}: the last game day ({@code dayTime / 24000}) the player has to
     * finish it, or -1. The journal shows it under the status while the quest is active.
     */
    public void deadline(String questId, java.util.function.ToLongFunction<ServerPlayer> lastDay) {
        Deadlines.register(questId, lastDay);
    }

    /**
     * Reacts to {@code trigger} rewards with this id: called with the player who got the reward and the quest.
     * An id nobody handles is logged once when a quest gives it.
     */
    public void onRewardTrigger(ResourceLocation id, BiConsumer<ServerPlayer, Quest> handler) {
        Rewards.onTrigger(id, handler);
    }

    /** Registers a quest giver (an NPC). Once any is registered the validator warns about quests naming an unknown one. */
    public void registerGiver(GiverInfo giver) {
        Givers.register(giver);
    }

    /**
     * The givers that come to the world later (their NPC is registered only on arrival): the story may open them
     * already, and the validator knows them. Each call replaces the previous set.
     */
    public void expectGivers(java.util.Collection<String> ids) {
        Givers.expect(ids);
    }

    /**
     * A giver who comes and goes: while {@code away} holds, the second NPC of a talk task ({@code or_giver}) answers in its
     * place. Registered once at startup; asked only when a player talks to that second NPC, never from a tick.
     */
    public void giverAwayWhen(String giver, java.util.function.Predicate<net.minecraft.server.MinecraftServer> away) {
        Givers.awayWhen(giver, away);
    }

    /**
     * A giver gone for good: {@code present} takes over the quests players already have ACTIVE with {@code absent}
     * (Deliver, the ? sign, talk tasks and the talk window); null gives them back. Not saved: set it again at start.
     */
    public void standIn(String absent, @org.jetbrains.annotations.Nullable String present) {
        standIn(absent, present, quest -> false);
    }

    /**
     * The same, and {@code present} also offers the quests of {@code absent} that pass {@code handedOver} (the ! sign,
     * the talk window, Accept and the toast name the stand-in). The mod must still let those quests be available.
     */
    public void standIn(String absent, @org.jetbrains.annotations.Nullable String present,
                        java.util.function.Predicate<Quest> handedOver) {
        Givers.standIn(absent, present, handedOver);
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) dev.carb.frontierquests.net.JournalSync.markAll(server);
    }

    /**
     * A change of the world now stands (a town change placed): the quests that wait for one ({@code requires_change})
     * may open, so the journals of the players online are looked at again at the end of this tick.
     */
    public void worldChanged(MinecraftServer server) {
        dev.carb.frontierquests.net.JournalSync.markAll(server);
    }

    /** Who offers this quest now: its giver, or the stand-in it was handed over to. */
    public Optional<String> offeredBy(Quest quest) {
        return Givers.offeredBy(quest);
    }

    public Optional<GiverInfo> giver(String id) {
        return Givers.get(id);
    }

    public Collection<GiverInfo> givers() {
        return Givers.all();
    }

    /** Add task types here in the mod constructor or common setup, e.g. {@code tasks().register(new TaskType<>(id, codec))}. */
    public TypeRegistry<TaskType<?>> tasks() {
        return QuestRegistries.TASKS;
    }

    public TypeRegistry<RewardType<?>> rewards() {
        return QuestRegistries.REWARDS;
    }

    public TypeRegistry<ConditionType<?>> conditions() {
        return QuestRegistries.CONDITIONS;
    }

    /** Residual shared deliveries of the player's ACTIVE quests, in configured order. */
    public java.util.List<PooledDelivery.Need> pooledRemaining(ServerPlayer player, Collection<String> questIds) {
        return PooledDelivery.remaining(player, questIds);
    }

    /** Removes and credits only accepted units; excess is left in stack. Server thread only. */
    public int pooledDeliver(ServerPlayer player, String questId, int task, net.minecraft.world.item.ItemStack stack, int max) {
        return PooledDelivery.deliver(player, questId, task, stack, max);
    }

    private static MinecraftServer server() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null)
            throw new IllegalStateException("No server is running");
        return server;
    }
}
