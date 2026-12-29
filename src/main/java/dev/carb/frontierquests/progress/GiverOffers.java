package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.OfferLines;
import dev.carb.frontierquests.api.OfferSlots;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.task.CounterTask;
import dev.carb.frontierquests.api.task.SiteTask;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.runtime.Together;
import dev.carb.frontierquests.api.quest.Requirement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import dev.carb.frontierquests.api.quest.QuestStatus;

/**
 * What a quest giver (or a block, {@code accept_at}) offers one player and in which order: the offers in front, those
 * waiting behind them, lines held while one of their quests is under way, and the choices made of quests that exclude
 * each other. The ordering rules themselves are {@link OfferLimit}'s. Reads only.
 */
final class GiverOffers {
    private GiverOffers() {}

    /** The offers in front for this giver. */
    static List<Quest> offered(MinecraftServer server, QuestProgress prog, UUID player, @Nullable ServerPlayer entity,
                               String giver) {
        return split(server, prog, player, entity, giver).shown();
    }

    static OfferLimit.Split<Quest> split(MinecraftServer server, QuestProgress prog, UUID player,
                                         @Nullable ServerPlayer entity, String giver) {
        return split(server, prog, player, giver, quest -> QuestAvailability.status(server, prog, player, quest, entity));
    }

    /**
     * The offers of a giver, split into those in front and those waiting.
     * Each quest's status is asked once. A quest of this giver under way holds back the new offers of its line until it
     * is done, except the quests offered as its parts ({@code requires "<it>@active"}, the letters of Special Delivery):
     * those come only while it is under way. A collection under way holds nothing:
     * the line {@code collections} gathers albums that have nothing to do with each other.
     * Quests that exclude each other, new offers of this giver and not held, are in front together as a choice; an offer
     * that has waited more than a week goes before the fresher ones.
     * With {@link OfferLines} on, the new offers of a line after its first are held too ({@link #laterInLine}).
     * <p>
     * With a story ({@link StoryOffers}): the missions of the chapter reached are always in
     * front and never held (the yellow ones); the other quests its goals need are held until their turn; past the last
     * chapter written the {@code main} quests keep the rules above. The side offers ({@link #side}) follow
     * {@link OfferLines#onePerGiver} (one in front, or one choice, the others held) and {@link SideLimit} (all held at the
     * limit in all; a giver's held while the player has as many of that giver's under way as the limit for each giver
     * allows). A {@code together} quest
     * another player took stays in front whatever the limits while it waits for everybody ({@link #awaited}).
     * <p>
     * The works of a mine whose claim is registered ({@link #worksWaiting}) go before the giver's other offers and nothing
     * but the turn of the story holds them back.
     */
    static OfferLimit.Split<Quest> split(MinecraftServer server, QuestProgress prog, UUID player, String giver,
                                         Function<Quest, QuestStatus> statusOf) {
        List<Quest> out = new ArrayList<>(), active = new ArrayList<>();
        collect(Quests.book().byGiver(giver), statusOf, false, out, active);
        // a stand-in also offers what the absent giver handed over to it, and is busy with what it had handed out
        for (String other : Givers.absentFor(giver))
            collect(Quests.book().byGiver(other), statusOf, true, out, active);
        if (out.isEmpty())
            return new OfferLimit.Split<>(List.of(), List.of());
        Set<String> partsOf = new HashSet<>();
        for (Quest quest : out)
            for (String requirement : quest.allRequirements()) {
                Requirement parsed = Requirement.parse(requirement);
                if (parsed.taken())
                    partsOf.add(parsed.questId());
            }
        Set<ResourceLocation> busyLines = new HashSet<>();
        for (Quest quest : active)
            if (!quest.isRepeatable() && !quest.collection() && !quest.event() && !quest.acceptedAtBlock()
                    && !partsOf.contains(quest.id()))
                busyLines.add(quest.line());
        Set<String> activeIds = new HashSet<>();
        for (Quest quest : active)
            activeIds.add(quest.id());
        StoryOffers.View story = StoryOffers.of(server, prog, player);
        Predicate<Quest> mission = quest -> story.missions().contains(quest.id());
        Predicate<Quest> storyHeld = quest -> story.held().contains(quest.id());
        Predicate<Quest> side = quest -> side(server, story, prog, player, quest, activeIds);
        boolean onePerGiver = story.story() && OfferLines.onePerGiver();
        boolean sideFull = story.sideFull();
        Set<String> choices = choices(prog, player, out, busyLines);
        boolean sideChoice = onePerGiver && out.stream().anyMatch(q -> choices.contains(q.id()) && side.test(q));
        Set<String> laterInLine = OfferLines.onePerLine()
                ? laterInLine(server, prog, player, out, busyLines, choices, active, mission.or(storyHeld)) : Set.of();
        QuestBook book = Quests.book();
        OfferLimit.Split<Quest> split = OfferLimit.split(out, new OfferLimit.Rules<>() {
            @Override
            public boolean isNew(Quest quest) {
                return isNewOffer(prog, player, quest);
            }

            @Override
            public boolean alwaysShown(Quest quest) {
                return mission.test(quest) || awaited(server, prog, player, quest);
            }

            @Override
            public boolean held(Quest quest) {
                if (storyHeld.test(quest))
                    return true;
                if (worksWaiting(prog, quest))
                    return false;
                if (busyLines.contains(quest.line()) || laterInLine.contains(quest.id()))
                    return true;
                return side.test(quest) && (sideFull || sideChoice && !choices.contains(quest.id())
                        || SideLimit.sideKind(quest) && story.giverFull(quest.giver().orElse(giver)));
            }

            @Override
            public boolean choice(Quest quest) {
                return choices.contains(quest.id());
            }

            @Override
            public boolean urgent(Quest quest) {
                return worksWaiting(prog, quest);
            }

            @Override
            public int slot(Quest quest) {
                return onePerGiver && side.test(quest) ? SIDE_SLOT : OfferSlots.of(quest);
            }

            @Override
            public long unlockDay(Quest quest) {
                return QuestAvailability.unlockDay(server, prog, player, quest);
            }

            @Override
            public boolean homeLine(Quest quest) {
                return book.isHomeLine(quest.line(), giver);
            }
        }, StateHooks.clock().day(server));
        if (!onePerGiver || split.waiting().isEmpty())
            return split;
        // one side offer per giver: the side offers behind the one in front are held, not waiting
        return new OfferLimit.Split<>(split.shown(), split.waiting().stream().filter(side.negate()).toList());
    }

    /** The place of the side offers when a giver shows one at a time ({@link OfferLines#onePerGiver}): never a colour's. */
    private static final int SIDE_SLOT = Integer.MIN_VALUE;

    /**
     * Whether a new offer is a side offer of the story ({@link OfferLines#onePerGiver}, {@link SideLimit}): the pack has
     * a story, the quest is not a mission (nor a {@code main} quest past the last chapter written), not a collection,
     * not a part of a quest under way and not a {@code together} quest another player took; repeatables and events are
     * not new offers at all.
     */
    private static boolean side(MinecraftServer server, StoryOffers.View story, QuestProgress prog, UUID player, Quest quest,
                                Set<String> activeIds) {
        return story.story() && isNewOffer(prog, player, quest) && !story.missions().contains(quest.id())
                && !(!story.inStory() && quest.main()) && !quest.collection() && !partOfActive(quest, activeIds)
                && !awaited(server, prog, player, quest);
    }

    /**
     * Whether the quest is the works of a building site whose ground is already taken: a sequence that opens with a counter
     * of the whole world, reached by now (the claim on a deposit, {@code frontier:claims/<deposit>}), and goes on with the
     * site itself. Whoever registered the claim has done the first step and waits for the project. Read from the quest's own
     * tasks: no field to remember when a mine is added.
     */
    static boolean worksWaiting(QuestProgress prog, Quest quest) {
        return quest.taskMode() == Quest.TaskMode.SEQUENCE && quest.tasks().size() > 1
                && quest.tasks().get(0).def() instanceof CounterTask claim && claim.scope() == CounterTask.Scope.GLOBAL
                && quest.tasks().get(1).def() instanceof SiteTask && prog.counter(claim.id()) >= claim.count();
    }

    /**
     * The new offers of a giver that make a choice: each excludes another of them, or is excluded by
     * one ({@code excludes} is written on both sides, but one side is enough), and neither is held by its line.
     */
    private static Set<String> choices(QuestProgress prog, UUID player, List<Quest> offered, Set<ResourceLocation> busyLines) {
        Set<String> open = new HashSet<>();
        for (Quest quest : offered)
            if (isNewOffer(prog, player, quest) && !busyLines.contains(quest.line()))
                open.add(quest.id());
        Set<String> out = new HashSet<>();
        for (Quest quest : offered)
            if (open.contains(quest.id()))
                for (String other : quest.excludes())
                    if (open.contains(other)) {
                        out.add(quest.id());
                        out.add(other);
                    }
        return out;
    }

    /**
     * One new offer per line: of the new offers of each line not held already, the first stays and the others
     * are held, so they are neither in front nor waiting and come forward one at a time, once the first is taken and
     * done. First are the works whose ground is taken ({@link #worksWaiting}), then a {@code together} quest another player
     * already took (the others are doing it), then the main road, then the book's order (the giver's own quests,
     * then those of the absent giver it stands in for). A choice
     * counts as one offer: when the first is a way of a choice, the other ways stay with it; ways of a choice that come
     * later are held like any other offer. Not counted: the collections (the line {@code collections} only gathers
     * albums that have nothing to do with each other), the parts of a quest under way ({@code requires "<it>@active"}),
     * which come with it, and the quests of the story ({@code story}: the missions and the steps that wait their turn).
     */
    private static Set<String> laterInLine(MinecraftServer server, QuestProgress prog, UUID player, List<Quest> offered,
                                           Set<ResourceLocation> busyLines,
                                           Set<String> choices, List<Quest> active, Predicate<Quest> story) {
        Set<String> activeIds = new HashSet<>();
        for (Quest quest : active)
            activeIds.add(quest.id());
        Map<ResourceLocation, Quest> first = new HashMap<>();
        Map<ResourceLocation, Integer> firstRank = new HashMap<>();
        List<Quest> counted = new ArrayList<>();
        for (Quest quest : offered) {
            if (!isNewOffer(prog, player, quest) || busyLines.contains(quest.line()) || quest.collection()
                    || partOfActive(quest, activeIds) || story.test(quest))
                continue;
            counted.add(quest);
            int rank = worksWaiting(prog, quest) ? -1 : (awaited(server, prog, player, quest) ? 0 : 2) + (quest.main() ? 0 : 1);
            Integer best = firstRank.get(quest.line());
            if (best == null || rank < best) {          // a tie keeps the earlier one: the book's order
                firstRank.put(quest.line(), rank);
                first.put(quest.line(), quest);
            }
        }
        Set<String> out = new HashSet<>();
        for (Quest quest : counted) {
            Quest kept = first.get(quest.line());
            if (!quest.id().equals(kept.id()) && !sameChoice(quest, kept, choices))
                out.add(quest.id());
        }
        return out;
    }

    /** Whether the quest is offered as a part of one under way: it requires a quest the player has active ({@code @active}). */
    static boolean partOfActive(Quest quest, Set<String> activeIds) {
        if (activeIds.isEmpty())
            return false;
        for (String requirement : quest.allRequirements()) {
            Requirement parsed = Requirement.parse(requirement);
            if (parsed.taken() && activeIds.contains(parsed.questId()))
                return true;
        }
        return false;
    }

    /** Whether two new offers are ways of the same choice: both in one, one excluding the other. */
    private static boolean sameChoice(Quest a, Quest b, Set<String> choices) {
        return choices.contains(a.id()) && choices.contains(b.id())
                && (a.excludes().contains(b.id()) || b.excludes().contains(a.id()));
    }

    /** Sorts the quests of a giver into those offered (only the handed-over ones, for an absent giver) and those active. */
    private static void collect(List<Quest> quests, Function<Quest, QuestStatus> statusOf, boolean absent,
                                List<Quest> offered, List<Quest> active) {
        for (Quest quest : quests) {
            QuestStatus status = statusOf.apply(quest);
            if (status == QuestStatus.ACTIVE)
                active.add(quest);
            else if (status == QuestStatus.OFFERED && !quest.acceptedAtBlock() && (!absent || Givers.handedOver(quest)))
                offered.add(quest);
        }
    }

    /** Whether another player has a state for this quest: took it, or finished it. */
    static boolean takenByAnother(QuestProgress prog, UUID player, Quest quest) {
        for (UUID other : prog.ownerIds())
            if (!other.equals(player) && prog.state(other, quest.id()) != null)
                return true;
        return false;
    }

    /** Whether the others wait for this player to take the quest: another player took it and it waits for everybody. */
    static boolean awaited(MinecraftServer server, QuestProgress prog, UUID player, Quest quest) {
        return Together.waits(server, quest) && takenByAnother(prog, player, quest);
    }

    /**
     * Whether an OFFERED quest counts in the limit of the offers: one the player never took, which is not a
     * repeatable (the daily jobs), not tied to a scheduled event ({@code event}: it must be taken before the day comes)
     * and not taken at a block. The openings and closings of the collections count like any other offer of their
     * giver; the pieces found ({@code start}) are never offered.
     */
    static boolean isNewOffer(QuestProgress prog, UUID player, Quest quest) {
        return !quest.isRepeatable() && !quest.event() && !quest.acceptedAtBlock()
                && prog.state(player, quest.id()) == null;
    }

    /** See {@link QuestStates#offeredSince}. */
    static long offeredSince(ServerPlayer player, Quest quest) {
        QuestProgress prog = QuestProgress.get(player.server);
        if (QuestAvailability.status(player.server, prog, player.getUUID(), quest, player) != QuestStatus.OFFERED)
            return -1;
        return Math.max(0, QuestAvailability.unlockDay(player.server, prog, player.getUUID(), quest));
    }

    /** Whether the quest is OFFERED and its giver shows it to the player now, in front (not waiting, not held). */
    static boolean offeredNow(ServerPlayer player, Quest quest) {
        QuestProgress prog = QuestProgress.get(player.server);
        return QuestAvailability.status(player.server, prog, player.getUUID(), quest, player) == QuestStatus.OFFERED
                && shownByGiver(player.server, prog, player.getUUID(), player, quest);
    }

    /**
     * Whether a shared quest a companion has under way can be joined: while everybody goes on together, an offer in front
     * like any other; when each player follows their own story, whatever the companions' progress opens.
     */
    static boolean joinableNow(ServerPlayer player, Quest quest) {
        if (!Together.separate(player.server))
            return offeredNow(player, quest);
        return QuestAvailability.status(player.server, QuestProgress.get(player.server), player.getUUID(), quest, player, true)
                == QuestStatus.OFFERED;
    }

    /** See {@link QuestStates#reachableNow}. */
    static boolean reachableNow(ServerPlayer player, Quest quest) {
        QuestProgress prog = QuestProgress.get(player.server);
        if (QuestAvailability.status(player.server, prog, player.getUUID(), quest, player) != QuestStatus.OFFERED)
            return false;
        if (!isNewOffer(prog, player.getUUID(), quest))
            return true;
        String giver = Givers.offeredBy(quest).orElse(null);
        if (giver == null)
            return true;
        OfferLimit.Split<Quest> split = split(player.server, prog, player.getUUID(), player, giver);
        return split.shown().contains(quest) || split.waiting().contains(quest);
    }

    /** For an OFFERED quest: whether the one who offers it shows it now (only a new offer can be held back). */
    static boolean shownByGiver(MinecraftServer server, QuestProgress prog, UUID player, @Nullable ServerPlayer entity,
                                Quest quest) {
        if (!isNewOffer(prog, player, quest))
            return true;
        String giver = Givers.offeredBy(quest).orElse(null);
        return giver == null || offered(server, prog, player, entity, giver).contains(quest);
    }

    /** The quests this block ({@code accept_at}) offers this player right now, in book order. */
    static List<Quest> offeredAt(ServerPlayer player, ResourceLocation block) {
        List<Quest> list = Quests.book().acceptedAt(block);
        if (list.isEmpty())
            return List.of();
        QuestProgress prog = QuestProgress.get(player.server);
        List<Quest> out = new ArrayList<>();
        for (Quest quest : list)
            if (QuestAvailability.status(player.server, prog, player.getUUID(), quest, player) == QuestStatus.OFFERED)
                out.add(quest);
        return out;
    }

    /** The quests of this giver the player has active, then those of the absent givers it stands in for. */
    static List<Quest> active(ServerPlayer player, String giver) {
        List<Quest> own = activeOf(player, giver);
        List<String> absent = Givers.absentFor(giver);
        if (absent.isEmpty())
            return own;
        List<Quest> out = new ArrayList<>(own);       // a stand-in also closes what the absent giver had handed out
        for (String other : absent)
            out.addAll(activeOf(player, other));
        return out;
    }

    private static List<Quest> activeOf(ServerPlayer player, String giver) {
        List<Quest> list = Quests.book().byGiver(giver);
        if (list.isEmpty())
            return List.of();
        QuestProgress prog = QuestProgress.get(player.server);
        List<Quest> out = new ArrayList<>();
        for (Quest quest : list)
            if (QuestAvailability.status(player.server, prog, player.getUUID(), quest, player) == QuestStatus.ACTIVE)
                out.add(quest);
        return out;
    }
}
