package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.PooledDelivery;
import dev.carb.frontierquests.api.event.QuestAcceptedEvent;
import dev.carb.frontierquests.api.event.QuestCompletedEvent;
import dev.carb.frontierquests.api.event.QuestOfferedEvent;
import dev.carb.frontierquests.api.event.QuestProgressClearedEvent;
import dev.carb.frontierquests.api.quest.AbandonResult;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.CompleteResult;
import dev.carb.frontierquests.api.quest.GiveResult;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.runtime.Together;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import dev.carb.frontierquests.api.quest.QuestStatus;

/**
 * The moves of the quest state machine: accept, give, abandon, admin reset and complete. Each one stores the new state,
 * tells the runtime and the journal ({@link StateHooks}) and posts the events, including {@link QuestOfferedEvent} for
 * the quests the move made OFFERED to this player or to the others.
 */
final class QuestTransitions {
    private QuestTransitions() {}

    /** {@code joining}: a companion's shared quest, open through anybody's progress in both modes ({@link Together#sharesProgress}). */
    static AcceptResult accept(ServerPlayer player, String questId, boolean joining) {
        Quest quest = Quests.book().quest(questId);
        if (quest == null)
            return AcceptResult.UNKNOWN_QUEST;
        MinecraftServer server = player.server;
        QuestProgress prog = QuestProgress.get(server);
        UUID owner = player.getUUID();
        switch (QuestAvailability.status(server, prog, owner, quest, player, joining || Together.sharesProgress(server, quest))) {
            case OFFERED -> {
            }
            case ACTIVE -> {
                return AcceptResult.ALREADY_ACTIVE;
            }
            case COMPLETED -> {
                return AcceptResult.ALREADY_COMPLETED;
            }
            default -> {
                return AcceptResult.NOT_OFFERED;
            }
        }
        if (TakenAtLimit.full(player, quest))             // a series taken at a block: two under way at a time
            return AcceptResult.SERIES_FULL;
        if (sideFull(server, prog, owner, quest))         // one side quest under way for each giver
            return AcceptResult.SIDE_FULL;
        // taking a new offer may show the next quest its giver was holding back
        String giver = GiverOffers.isNewOffer(prog, owner, quest) ? Givers.offeredBy(quest).orElse(null) : null;
        Map<String, OfferEvents.Offer> before = giver == null ? Map.of()
                : OfferEvents.offers(GiverOffers.offered(server, prog, owner, player, giver), owner);
        // a together quest taken by someone is in front for everybody else from now on; a quest done
        // one at a time leaves the others' offers
        Map<ServerPlayer, Boolean> othersSaw = quest.oneAtATime() || quest.together() && !GiverOffers.takenByAnother(prog, owner, quest)
                ? othersSaw(server, owner, quest) : Map.of();
        List<Event> chapters = activate(server, prog, owner, quest);
        NeoForge.EVENT_BUS.post(new QuestAcceptedEvent(player, quest, owner));
        if (giver != null) {
            Map<String, OfferEvents.Offer> after =
                    new LinkedHashMap<>(OfferEvents.offers(GiverOffers.offered(server, prog, owner, player, giver), owner));
            for (Event event : chapters)    // already announced with the chapter the move opened
                if (event instanceof QuestOfferedEvent offered && offered.getOwner().equals(owner))
                    after.remove(offered.getQuest().id());
            OfferEvents.postNewlyOffered(after, before);
        }
        tellOthers(server, quest, othersSaw);
        StoryProgress.post(chapters);       // taking one way of a choice can close a chapter's goal
        return AcceptResult.OK;
    }

    /**
     * A side quest the limits count ({@link SideLimit}), while the player already has as many under way as they allow:
     * in all, or of the quest's giver.
     */
    private static boolean sideFull(MinecraftServer server, QuestProgress prog, UUID owner, Quest quest) {
        if (!SideLimit.sideKind(quest) || StoryProgress.takenAsMission(prog, owner, quest))
            return false;
        StoryOffers.View story = StoryOffers.of(server, prog, owner);
        return story.sideFull() || story.giverFull(quest.giver().orElse(""));
    }

    static GiveResult give(ServerPlayer player, String questId, boolean force) {
        Quest quest = Quests.book().quest(questId);
        if (quest == null)
            return GiveResult.UNKNOWN_QUEST;
        QuestProgress prog = QuestProgress.get(player.server);
        UUID owner = player.getUUID();
        OwnerData data = prog.owner(owner);
        if (!force) {
            if (quest.hasStart() && data != null && data.received.contains(questId))
                return GiveResult.ALREADY_RECEIVED;
            QuestState state = prog.state(owner, questId);
            if (state != null)
                return state.isActive() ? GiveResult.ALREADY_ACTIVE : GiveResult.ALREADY_COMPLETED;
        }
        if (quest.hasStart())
            prog.ownerOrCreate(owner).received.add(questId);
        if (force)          // a forced give is a new start (a loan again, an admin): what it hands over comes again
            prog.ownerOrCreate(owner).handed.remove(questId);
        List<Event> chapters = activate(player.server, prog, owner, quest);
        NeoForge.EVENT_BUS.post(new QuestAcceptedEvent(player, quest, owner));
        StoryProgress.post(chapters);
        return GiveResult.OK;
    }

    /**
     * ACTIVE with zeroed progress; a repeat keeps its completions and the time of the last one, and joins the pool of its
     * run. Marked as a mission when the story needs it now. Returns the chapters the move opened, to post at the end.
     */
    private static List<Event> activate(MinecraftServer server, QuestProgress prog, UUID owner, Quest quest) {
        boolean mission = StoryProgress.takenAsMission(prog, owner, quest);
        OwnerData data = prog.ownerOrCreate(owner);
        QuestState state = data.quests.get(quest.id());
        if (state == null) {
            state = new QuestState(QuestStatus.ACTIVE, quest.tasks().size());
            state.setPaidRewards(data.earnedAhead.getOrDefault(quest.id(), java.util.Map.of()));
            data.quests.put(quest.id(), state);
        } else {
            state.setStatus(QuestStatus.ACTIVE);
            state.clearProgress(quest.tasks().size());
        }
        // taken again in the same run (after an abandon): the task items it handed over do not come twice
        OwnerData.Handed handed = data.handed.get(quest.id());
        if (handed != null && handed.run() == state.run())
            state.restoreGifts(handed.tasks() & givesMask(quest));
        // a new run of a repeatable joins the pool of the run under way, or opens the next one if that was closed
        state.setPoolEdition(PooledDelivery.openEdition(server, quest));
        PooledDelivery.activate(server, quest);
        state.setClaimed(false);
        long today = StateHooks.clock().day(server);
        state.setMovedDay(today);
        state.setAcceptedDay(today);
        state.setMission(mission);
        prog.setDirty();
        List<Event> chapters = StoryProgress.afterChange(server, prog, owner, quest, false);
        StateHooks.activated(server, owner, quest);
        StateHooks.changed(server, owner);
        companionsChanged(server, owner, quest);
        return chapters;
    }

    /**
     * A {@code together} quest started or stopped being under way for its owner: the journals of the others are synced
     * again, since they may now join it from there, or no longer.
     */
    private static void companionsChanged(MinecraftServer server, UUID owner, Quest quest) {
        if (!quest.together())
            return;
        for (ServerPlayer other : server.getPlayerList().getPlayers())
            if (!other.getUUID().equals(owner))
                StateHooks.changed(server, other.getUUID());
    }

    static AbandonResult abandon(ServerPlayer player, String questId) {
        Quest quest = Quests.book().quest(questId);
        if (quest == null)
            return AbandonResult.UNKNOWN_QUEST;
        QuestProgress prog = QuestProgress.get(player.server);
        UUID owner = player.getUUID();
        QuestState state = prog.state(owner, questId);
        if (state == null || !state.isActive())
            return AbandonResult.NOT_ACTIVE;
        // with a story file the missions stay (QuestState.mission), every side quest can go, a main one too: nobody
        // is stuck with three side quests under way; without one, the main quests stay
        if (Quests.book().story().chapterCount() > 0 ? state.mission() : quest.main())
            return AbandonResult.MAIN_QUEST;
        if (quest.hasStart())
            return AbandonResult.FOUND_QUEST;
        if (quest.fixed())
            return AbandonResult.FIXED_QUEST;
        rememberHanded(prog.owner(owner), quest, state);
        // a quest done one at a time, given up, goes back to the others' offers
        Map<ServerPlayer, Boolean> othersSaw = quest.oneAtATime() ? othersSaw(player.server, owner, quest) : Map.of();
        if (state.completions() > 0) {
            // abandoning a repeat goes back to the completed state it came from
            state.setStatus(QuestStatus.COMPLETED);
            state.clearProgress(quest.tasks().size());
            state.setClaimed(true);
        } else {
            prog.owner(owner).quests.remove(questId);
        }
        prog.setDirty();
        StateHooks.deactivated(player.server, owner, quest);
        StateHooks.changed(player.server, owner);
        companionsChanged(player.server, owner, quest);
        NeoForge.EVENT_BUS.post(new QuestProgressClearedEvent(player.server, owner, questId));
        tellOthers(player.server, quest, othersSaw);
        return AbandonResult.OK;
    }

    /** Whether each other player online is offered the quest now, before a move that may change it. */
    private static Map<ServerPlayer, Boolean> othersSaw(MinecraftServer server, UUID owner, Quest quest) {
        Map<ServerPlayer, Boolean> out = new HashMap<>();
        for (ServerPlayer other : server.getPlayerList().getPlayers())
            if (!other.getUUID().equals(owner))
                out.put(other, GiverOffers.offeredNow(other, quest));
        return out;
    }

    /** After the move: the others' journals are synced again, and those newly offered the quest are told. */
    private static void tellOthers(MinecraftServer server, Quest quest, Map<ServerPlayer, Boolean> othersSaw) {
        othersSaw.forEach((other, saw) -> {
            StateHooks.changed(server, other.getUUID());       // the journal's greyed title of a waiting offer may go
            if (!saw && GiverOffers.offeredNow(other, quest))
                NeoForge.EVENT_BUS.post(new QuestOfferedEvent(other.getUUID(), quest));
        });
    }

    /** Keeps, past an abandon, the task items the run under way already handed over ({@link OwnerData.Handed}). */
    private static void rememberHanded(OwnerData data, Quest quest, QuestState state) {
        long gifts = state.giftFlags() & givesMask(quest);
        if (gifts == 0)
            return;
        OwnerData.Handed before = data.handed.get(quest.id());
        long kept = before != null && before.run() == state.run() ? before.tasks() : 0;
        data.handed.put(quest.id(), new OwnerData.Handed(state.run(), kept | gifts));
    }

    /** Bit n: task n hands over an item when it is done (its {@code gives}); its {@code fires} trigger is not counted. */
    private static long givesMask(Quest quest) {
        long mask = 0;
        for (int i = 0; i < quest.tasks().size() && i < Long.SIZE; i++)
            if (quest.tasks().get(i).gives().isPresent())
                mask |= 1L << i;
        return mask;
    }

    static boolean reset(MinecraftServer server, UUID owner, String questId) {
        QuestProgress prog = QuestProgress.get(server);
        OwnerData data = prog.owner(owner);
        if (data == null)
            return false;
        QuestState state = data.quests.get(questId);
        boolean received = data.received.contains(questId);
        boolean due = data.dueGuides.remove(questId);      // a moment kept for later is forgotten too
        if (state == null && !received) {
            if (due)
                prog.setDirty();
            return due;
        }
        Quest active = state != null && state.isActive() ? Quests.book().quest(questId) : null;
        if (active != null)
            StateHooks.deactivated(server, owner, active);
        data.quests.remove(questId);
        data.received.remove(questId);
        data.handed.remove(questId);     // an admin reset forgets what the quest handed over: it comes again
        prog.setDirty();
        StateHooks.changed(server, owner);
        if (active != null)
            companionsChanged(server, owner, active);
        NeoForge.EVENT_BUS.post(new QuestProgressClearedEvent(server, owner, questId));
        return true;
    }

    /** See {@link QuestStates#takeBack}. */
    static boolean takeBack(MinecraftServer server, UUID owner, String questId) {
        QuestProgress prog = QuestProgress.get(server);
        QuestState state = prog.state(owner, questId);
        Quest quest = Quests.book().quest(questId);
        if (quest == null || state == null || !state.isActive() || state.completions() > 0)
            return false;
        for (int task = 0; task < state.taskCount(); task++)
            if (state.progress(task) > 0)
                return false;
        for (String required : quest.dependencies()) {
            QuestState before = prog.state(owner, required);
            if (Quests.book().quest(required) != null && (before == null || !before.isCompleted()))
                return reset(server, owner, questId);
        }
        return false;
    }

    /** {@code completer}: null when the owner is not there to take the rewards (no {@link QuestCompletedEvent}). */
    static CompleteResult complete(MinecraftServer server, UUID owner, @Nullable ServerPlayer completer, Quest quest) {
        QuestProgress prog = QuestProgress.get(server);
        OwnerData data = prog.ownerOrCreate(owner);
        QuestState state = data.quests.get(quest.id());
        if (state != null && state.isCompleted())
            return CompleteResult.ALREADY_COMPLETED;
        // a quest done one at a time, finished, is closed for the others too (its repeat counts for everybody)
        Map<ServerPlayer, Boolean> othersSaw = quest.oneAtATime() ? othersSaw(server, owner, quest) : Map.of();
        List<Quest> dependents = Quests.book().dependents(quest.id());
        Map<String, OfferEvents.Offer> offeredBefore = OfferEvents.offers(server, prog, owner, dependents);
        // finishing a quest frees its giver to show the next one of its kind
        String giver = Givers.offeredBy(quest).orElse(null);
        Map<String, OfferEvents.Offer> giverBefore = giver == null ? Map.of()
                : OfferEvents.offers(GiverOffers.offered(server, prog, owner, completer, giver), owner);
        // a quest of the town that waits for this one may open for the other players too (the town's progress counts)
        List<Quest> togetherDependents = dependents.stream().filter(other -> Together.sharesProgress(server, other)).toList();
        Map<UUID, Map<String, OfferEvents.Offer>> othersBefore = new HashMap<>();
        if (!togetherDependents.isEmpty())
            for (ServerPlayer other : server.getPlayerList().getPlayers())
                if (!other.getUUID().equals(owner))
                    othersBefore.put(other.getUUID(), OfferEvents.offers(server, prog, other.getUUID(), togetherDependents));
        if (state == null) {
            state = new QuestState(QuestStatus.COMPLETED, quest.tasks().size());
            data.quests.put(quest.id(), state);
        }
        QuestStates.Clock clock = StateHooks.clock();
        state.setStatus(QuestStatus.COMPLETED);
        state.setCompletions(state.completions() + 1);
        state.setCompleted(clock.gameTime(server), clock.day(server));
        state.setClaimed(false);
        prog.setDirty();
        // the goals of the chapter may all be settled now: the next chapter opens, with its quests and givers
        int chapterBefore = StoryProgress.reached(prog, owner);
        List<Event> chapters = StoryProgress.afterChange(server, prog, owner, quest, true);
        int chapterAfter = StoryProgress.reached(prog, owner);
        List<Quest> candidates = dependents;
        if (chapterAfter > chapterBefore) {
            Set<Quest> more = new LinkedHashSet<>(dependents);
            more.addAll(StoryProgress.openedBetween(Quests.book(), Quests.book().story(), chapterBefore, chapterAfter));
            candidates = List.copyOf(more);
        }
        StateHooks.deactivated(server, owner, quest);
        StateHooks.changed(server, owner);
        companionsChanged(server, owner, quest);
        if (completer != null)
            NeoForge.EVENT_BUS.post(new QuestCompletedEvent(completer, quest, owner));
        StoryProgress.post(chapters);
        // quests of the chapter opened were closed by the gate before: they count as not offered then
        Map<String, OfferEvents.Offer> offeredAfter = OfferEvents.offers(server, prog, owner, candidates);
        OfferEvents.postNewlyOffered(server, prog, offeredAfter, offeredBefore);
        if (giver != null) {
            Map<String, OfferEvents.Offer> giverAfter =
                    new LinkedHashMap<>(OfferEvents.offers(GiverOffers.offered(server, prog, owner, completer, giver), owner));
            giverAfter.keySet().removeAll(offeredAfter.keySet());   // already announced with the quests it opened
            OfferEvents.postNewlyOffered(giverAfter, giverBefore);
        }
        othersBefore.forEach((other, before) -> {
            Map<String, OfferEvents.Offer> after = OfferEvents.offers(server, prog, other, togetherDependents);
            if (!after.keySet().equals(before.keySet()))
                StateHooks.changed(server, other);
            OfferEvents.postNewlyOffered(server, prog, after, before);
        });
        tellOthers(server, quest, othersSaw);
        return CompleteResult.OK;
    }
}
