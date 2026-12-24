package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.OfferLines;
import dev.carb.frontierquests.api.OfferSlots;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.task.CounterTask;
import dev.carb.frontierquests.api.task.SiteTask;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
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

final class GiverOffers {
    private GiverOffers() {}

    static List<Quest> offered(MinecraftServer server, QuestProgress prog, UUID player, @Nullable ServerPlayer entity,
                               String giver) {
        return split(server, prog, player, entity, giver).shown();
    }

    static OfferLimit.Split<Quest> split(MinecraftServer server, QuestProgress prog, UUID player,
                                         @Nullable ServerPlayer entity, String giver) {
        return split(server, prog, player, giver, quest -> QuestAvailability.status(server, prog, player, quest, entity));
    }

    static OfferLimit.Split<Quest> split(MinecraftServer server, QuestProgress prog, UUID player, String giver,
                                         Function<Quest, QuestStatus> statusOf) {
        List<Quest> out = new ArrayList<>(), active = new ArrayList<>();
        collect(Quests.book().byGiver(giver), statusOf, false, out, active);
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
        Predicate<Quest> side = quest -> side(story, prog, player, quest, activeIds);
        boolean onePerGiver = story.story() && OfferLines.onePerGiver();
        boolean sideFull = story.sideFull();
        Set<String> choices = choices(prog, player, out, busyLines);
        boolean sideChoice = onePerGiver && out.stream().anyMatch(q -> choices.contains(q.id()) && side.test(q));
        Set<String> laterInLine = OfferLines.onePerLine()
                ? laterInLine(prog, player, out, busyLines, choices, active, mission.or(storyHeld)) : Set.of();
        QuestBook book = Quests.book();
        OfferLimit.Split<Quest> split = OfferLimit.split(out, new OfferLimit.Rules<>() {
            @Override
            public boolean isNew(Quest quest) {
                return isNewOffer(prog, player, quest);
            }

            @Override
            public boolean alwaysShown(Quest quest) {
                return mission.test(quest) || quest.together() && takenByAnother(prog, player, quest);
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
                return QuestAvailability.unlockDay(prog, player, quest);
            }

            @Override
            public boolean homeLine(Quest quest) {
                return book.isHomeLine(quest.line(), giver);
            }
        }, StateHooks.clock().day(server));
        if (!onePerGiver || split.waiting().isEmpty())
            return split;
        return new OfferLimit.Split<>(split.shown(), split.waiting().stream().filter(side.negate()).toList());
    }

    private static final int SIDE_SLOT = Integer.MIN_VALUE;

    private static boolean side(StoryOffers.View story, QuestProgress prog, UUID player, Quest quest, Set<String> activeIds) {
        return story.story() && isNewOffer(prog, player, quest) && !story.missions().contains(quest.id())
                && !(!story.inStory() && quest.main()) && !quest.collection() && !partOfActive(quest, activeIds)
                && !(quest.together() && takenByAnother(prog, player, quest));
    }

    static boolean worksWaiting(QuestProgress prog, Quest quest) {
        return quest.taskMode() == Quest.TaskMode.SEQUENCE && quest.tasks().size() > 1
                && quest.tasks().get(0).def() instanceof CounterTask claim && claim.scope() == CounterTask.Scope.GLOBAL
                && quest.tasks().get(1).def() instanceof SiteTask && prog.counter(claim.id()) >= claim.count();
    }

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

    private static Set<String> laterInLine(QuestProgress prog, UUID player, List<Quest> offered, Set<ResourceLocation> busyLines,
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
            int rank = worksWaiting(prog, quest) ? -1 : (quest.together() && takenByAnother(prog, player, quest) ? 0 : 2) + (quest.main() ? 0 : 1);
            Integer best = firstRank.get(quest.line());
            if (best == null || rank < best) {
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

    private static boolean sameChoice(Quest a, Quest b, Set<String> choices) {
        return choices.contains(a.id()) && choices.contains(b.id())
                && (a.excludes().contains(b.id()) || b.excludes().contains(a.id()));
    }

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

    static boolean takenByAnother(QuestProgress prog, UUID player, Quest quest) {
        for (UUID other : prog.ownerIds())
            if (!other.equals(player) && prog.state(other, quest.id()) != null)
                return true;
        return false;
    }

    static boolean isNewOffer(QuestProgress prog, UUID player, Quest quest) {
        return !quest.isRepeatable() && !quest.event() && !quest.acceptedAtBlock()
                && prog.state(player, quest.id()) == null;
    }

    static long offeredSince(ServerPlayer player, Quest quest) {
        QuestProgress prog = QuestProgress.get(player.server);
        if (QuestAvailability.status(player.server, prog, player.getUUID(), quest, player) != QuestStatus.OFFERED)
            return -1;
        return Math.max(0, QuestAvailability.unlockDay(prog, player.getUUID(), quest));
    }

    static boolean offeredNow(ServerPlayer player, Quest quest) {
        QuestProgress prog = QuestProgress.get(player.server);
        return QuestAvailability.status(player.server, prog, player.getUUID(), quest, player) == QuestStatus.OFFERED
                && shownByGiver(player.server, prog, player.getUUID(), player, quest);
    }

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

    static boolean shownByGiver(MinecraftServer server, QuestProgress prog, UUID player, @Nullable ServerPlayer entity,
                                Quest quest) {
        if (!isNewOffer(prog, player, quest))
            return true;
        String giver = Givers.offeredBy(quest).orElse(null);
        return giver == null || offered(server, prog, player, entity, giver).contains(quest);
    }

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

    static List<Quest> active(ServerPlayer player, String giver) {
        List<Quest> own = activeOf(player, giver);
        List<String> absent = Givers.absentFor(giver);
        if (absent.isEmpty())
            return own;
        List<Quest> out = new ArrayList<>(own);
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
