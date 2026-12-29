package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.TownChangeState;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.api.view.TradesView.Kind;
import dev.carb.frontierquests.api.view.TradesView.Step;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.runtime.Together;
import dev.carb.frontierquests.story.StoryIndex;
import dev.carb.frontierquests.trade.Trade;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * How a player goes on in a trade when nothing of it is under way. Over the quests of the trade not taken yet, in this order:
 * <ol>
 * <li>somebody offers one now, in front ({@link GiverOffers}): talk to them;</li>
 * <li>one is on offer but held back: finish the quest that holds it, or talk to the giver who shows another first;</li>
 * <li>one needs other quests, of any trade: whoever offers the next of those, or the one under way;</li>
 * <li>the story holds what is left: the lowest chapter that lets a quest out, its requirements counted;</li>
 * <li>something else holds it (a day, a place, somebody not in town yet): nothing for now;</li>
 * <li>nothing is left.</li>
 * </ol>
 * A quest not taken is never named. Repeating jobs, books of orders, finds ({@code start}), collections, inner steps and
 * ways closed by a choice are not steps; a repeating job of the story is one until it was done once. Reads only; made
 * for one look at the journal and thrown away, over the statuses the journal already asked.
 */
public final class TradeSteps {
    private final ServerPlayer player;
    private final UUID uuid;
    private final QuestProgress prog;
    private final Map<Quest, QuestStatus> statuses;
    private final QuestBook book = Quests.book();
    private final StoryIndex index = book.story();
    private final StoryOffers.View story;
    private final int reached, town;
    private final Map<String, OfferLimit.Split<Quest>> offers = new HashMap<>();
    private final Map<Quest, Step> known = new HashMap<>();

    /** {@code statuses}: the status of every quest of the book for the player ({@link QuestStates#status}). */
    public TradeSteps(ServerPlayer player, Map<Quest, QuestStatus> statuses) {
        this.player = player;
        this.uuid = player.getUUID();
        this.prog = QuestProgress.get(player.server);
        this.statuses = statuses;
        this.story = StoryOffers.of(player.server, prog, uuid);
        this.reached = StoryProgress.reached(prog, uuid);
        this.town = StoryProgress.reachedByAnyone(prog);
    }

    /** The next step over the quests of one trade. */
    public Step of(List<Quest> quests) {
        List<Quest> offered = new ArrayList<>(), locked = new ArrayList<>();
        for (Quest quest : quests) {
            if (status(quest) == QuestStatus.ACTIVE && underWay(quest))
                return Step.NONE;
            if (!isStep(quest) || prog.state(uuid, quest.id()) != null)
                continue;
            (status(quest) == QuestStatus.OFFERED ? offered : locked).add(quest);
        }
        Set<String> givers = new LinkedHashSet<>();
        for (Quest quest : offered)
            if (inFront(quest))
                Givers.offeredBy(quest).ifPresent(givers::add);
        if (!givers.isEmpty())
            return Step.talk(List.copyOf(givers));
        Step held = best(offered.stream().map(this::way).toList());
        return isAction(held) ? held : best(List.of(held, best(locked.stream().map(this::way).toList())));
    }

    private QuestStatus status(Quest quest) {
        return statuses.getOrDefault(quest, QuestStatus.LOCKED);
    }

    /** A quest whose being under way means the trade is going on: not a repeating job (unless for the story) nor an order. */
    private boolean underWay(Quest quest) {
        QuestState state = prog.state(uuid, quest.id());
        return !quest.hidden() && !quest.collection() && !quest.acceptedAtBlock()
                && (!quest.isRepeatable() || state != null && state.mission());
    }

    /** A quest that moves the trade on, once: somebody offers it and it does not repeat, or the story wants it done. */
    private boolean isStep(Quest quest) {
        return QuestAvailability.givenByNpc(quest) && !quest.acceptedAtBlock()
                && (!quest.isRepeatable() || index.chapterOf(quest.id()) != Story.NO_CHAPTER);
    }

    // --- the way to one quest ---

    /** How to get to a quest not done: {@link Step#DONE} when it is closed for good, so nothing leads to it. */
    private Step way(Quest quest) {
        Step had = known.putIfAbsent(quest, Step.NOTHING);      // a ring of requirements leads nowhere
        if (had != null)
            return had;
        Step step = quest.collection() ? collection(quest) : switch (status(quest)) {
            case ACTIVE -> finish(quest);
            case OFFERED -> quest.acceptedAtBlock() ? atBlock(quest) : onOffer(quest);
            default -> locked(quest);
        };
        known.put(quest, step);
        return step;
    }

    /** A quest under way to be finished: an inner step has no page in the journal, so no name to give. */
    private static Step finish(Quest quest) {
        return quest.hidden() ? Step.NOTHING : Step.finish(quest.id());
    }

    /** A collection, or a piece of one: the page that waits for it once the player has opened it, else nothing to say. */
    private Step collection(Quest quest) {
        QuestBook.Album page = book.isAlbumPage(quest) ? book.albumPage(quest) : book.albumWithPiece(quest);
        return page != null && status(page.collector()) == QuestStatus.ACTIVE ? Step.finish(page.collector().id()) : Step.NOTHING;
    }

    /**
     * Taken at a block: for a mission of the story its giver, as the story part says; for an order of a trade, whoever
     * keeps the trade and so its book of orders, but for a load of freight
     * whoever gives it ({@link Trade#names}).
     */
    private Step atBlock(Quest quest) {
        Trade trade = book.trades().tradeOf(quest.id());
        boolean asked = story.missions().contains(quest.id()) || trade != null && trade.names(quest.id());
        String giver = asked ? Givers.offeredBy(quest).orElse(null)
                : trade == null ? null : trade.giver();
        return giver == null ? Step.NOTHING : Step.talk(List.of(giver));
    }

    private OfferLimit.Split<Quest> offers(String giver) {
        return offers.computeIfAbsent(giver, g -> GiverOffers.split(player.server, prog, uuid, g, this::status));
    }

    /** Whether the one who offers it has it in front. */
    private boolean inFront(Quest quest) {
        String giver = Givers.offeredBy(quest).orElse(null);
        return giver != null && (!GiverOffers.isNewOffer(prog, uuid, quest) || offers(giver).shown().contains(quest));
    }

    /** On offer, in front or held back: by a quest of its mission, by one of its line or of its giver, by another offer. */
    private Step onOffer(Quest quest) {
        String giver = Givers.offeredBy(quest).orElse(null);
        if (giver == null)
            return Step.NOTHING;
        if (inFront(quest))
            return Step.talk(List.of(giver));
        if (story.held().contains(quest.id())) {
            Step before = missionStep(quest);
            if (before != null)
                return before;
        }
        boolean full = story.giverFull(quest.giver().orElse(giver)), allFull = story.sideFull();
        for (Quest other : book.quests()) {
            if (status(other) != QuestStatus.ACTIVE)
                continue;
            boolean same = other.giver().equals(quest.giver());
            boolean line = same && !other.isRepeatable() && other.line() != null && other.line().equals(quest.line());
            QuestState state = prog.state(uuid, other.id());
            boolean counts = state != null && SideLimit.counts(other, state.mission(), !story.inStory());
            if ((line || counts && (allFull || full && same)) && finish(other).kind() == Kind.FINISH)
                return finish(other);
        }
        return offers(giver).shown().isEmpty() ? Step.NOTHING : Step.talk(List.of(giver));   // another offer comes first
    }

    /** The step of the same mission that comes before this one: under way, or on offer now. */
    private Step missionStep(Quest quest) {
        Mission mission = index.missionOf(quest.id());
        if (mission == null)
            return null;
        for (String id : index.questsOf(mission))
            if (status(book.quest(id)) == QuestStatus.ACTIVE)
                return finish(book.quest(id));
        for (String id : index.questsOf(mission))
            if (story.missions().contains(id) && Givers.offeredBy(book.quest(id)).isPresent())
                return Step.talk(List.of(Givers.offeredBy(book.quest(id)).get()));
        return null;
    }

    /** Not on offer: what holds it, the story and its requirements together. */
    private Step locked(Quest quest) {
        if (QuestAvailability.excluded(prog, uuid, quest))
            return Step.DONE;
        if (quest.oneAtATime() && OneAtATime.closedByOthers(player.server, prog, uuid, quest))
            return OneAtATime.othersWait(player.server, prog, uuid, quest) == QuestStates.NEVER ? Step.DONE : Step.NOTHING;
        List<Step> needed = new ArrayList<>();
        boolean shared = Together.sharesProgress(player.server, quest);
        if (index.chapterCount() > 0) {
            int from = StoryProgress.opensFrom(index, quest);
            if (from == Story.NO_CHAPTER)
                return Step.NOTHING;
            if (from > (shared ? town : reached))
                needed.add(Step.waitFor(from));
        }
        boolean any = quest.requiresMode() == Quest.RequiresMode.ANY;
        requirements(quest, book.required(quest), any, shared, needed);
        requirements(quest, book.requiredAny(quest), true, shared, needed);
        for (ResourceLocation change : quest.requiresChange())
            if (!TownChangeState.applied(player.server, change)) {
                Quest earns = TownChangeState.earnedBy(change).map(book::quest).orElse(null);
                needed.add(earns == null || earns == quest || StoryProgress.completed(prog, uuid, earns.id())
                        ? Step.NOTHING : way(earns));
            }
        return all(needed);
    }

    /** Adds to {@code out} the ways to the requirements that do not hold: each of them, or with {@code any} the best one. */
    private void requirements(Quest quest, List<QuestBook.Required> list, boolean any, boolean shared, List<Step> out) {
        List<Step> open = new ArrayList<>();
        for (QuestBook.Required needed : list) {
            if (!QuestAvailability.requirementHolds(prog, uuid, quest, needed, shared))
                open.add(needed.quest() == null || status(needed.quest()) == QuestStatus.COMPLETED ? Step.NOTHING : way(needed.quest()));
            else if (any)
                return;
        }
        if (!any)
            out.addAll(open);
        else if (!open.isEmpty())
            out.add(best(open));
    }

    // --- putting ways together ---

    private static boolean isAction(Step step) {
        return step.kind() == Kind.TALK || step.kind() == Kind.FINISH;
    }

    /** All of them are needed: one closed closes it, the latest chapter holds it, else the first thing that can be done now. */
    private static Step all(List<Step> steps) {
        int chapter = -1;
        Step action = null;
        for (Step step : steps) {
            if (step.kind() == Kind.DONE)
                return Step.DONE;
            if (step.kind() == Kind.WAIT)
                chapter = Math.max(chapter, step.chapter());
            else if (action == null && isAction(step))
                action = step;
        }
        return chapter >= 0 ? Step.waitFor(chapter) : action != null ? action : Step.NOTHING;
    }

    /** One of them is enough: talk, else finish, else the first chapter, else nothing for now; all closed, {@code DONE}. */
    private static Step best(List<Step> steps) {
        Step best = Step.DONE;
        for (Step step : steps)
            if (rank(step) < rank(best) || step.kind() == Kind.WAIT && best.kind() == Kind.WAIT && step.chapter() < best.chapter())
                best = step;
        return best;
    }

    private static int rank(Step step) {
        return switch (step.kind()) {
            case TALK -> 0;
            case FINISH -> 1;
            case WAIT -> 2;
            case NOTHING, NONE -> 3;
            case DONE -> 4;
        };
    }
}
