package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.TownChangeState;
import dev.carb.frontierquests.api.event.QuestAvailabilityEvent;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.quest.Repeat;
import dev.carb.frontierquests.api.quest.Requirement;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import dev.carb.frontierquests.api.quest.QuestStatus;

final class QuestAvailability {
    private static final long NOT_MET = Long.MIN_VALUE;

    private QuestAvailability() {}

    static QuestStatus status(MinecraftServer server, QuestProgress prog, UUID player, Quest quest) {
        return status(server, prog, player, quest, null);
    }

    static QuestStatus status(MinecraftServer server, QuestProgress prog, UUID player, Quest quest,
                              @Nullable ServerPlayer entity) {
        QuestState state = prog.state(player, quest.id());
        if (state != null) {
            if (state.isActive())
                return QuestStatus.ACTIVE;
            if (OneAtATime.closedByOthers(server, prog, player, quest))
                return QuestStatus.COMPLETED;
            return givenByNpc(quest) && repeatAllows(server, quest, state)
                    && requirementsMet(server, prog, player, quest, entity) ? QuestStatus.OFFERED : QuestStatus.COMPLETED;
        }
        if (OneAtATime.closedByOthers(server, prog, player, quest))
            return QuestStatus.LOCKED;
        return givenByNpc(quest) && requirementsMet(server, prog, player, quest, entity) ? QuestStatus.OFFERED : QuestStatus.LOCKED;
    }

    private static boolean met(@Nullable QuestState state, Quest required, Requirement requirement) {
        return state != null && (state.completions() > 0 || requirement.taken() && state.isActive()
                || requirement.task() >= 0 && requirement.task() < required.tasks().size()
                && TaskProgress.taskDone(state, required, requirement.task()));
    }

    static boolean givenByNpc(Quest quest) {
        return quest.giver().isPresent() && !quest.hasStart() && !quest.fixed() && !quest.hidden() && !quest.collection();
    }

    static boolean requirementsMet(MinecraftServer server, QuestProgress prog, UUID player, Quest quest,
                                   @Nullable ServerPlayer entity) {
        return !excluded(prog, player, quest) && requiredQuestsMet(prog, player, quest) && changesPlaced(server, quest)
                && StoryProgress.open(prog, player, quest)
                && !NeoForge.EVENT_BUS.post(new QuestAvailabilityEvent(server, player, quest, entity)).isCanceled();
    }

    private static boolean changesPlaced(MinecraftServer server, Quest quest) {
        for (var id : quest.requiresChange())
            if (!TownChangeState.applied(server, id))
                return false;
        return true;
    }

    private static boolean requiredQuestsMet(QuestProgress prog, UUID player, Quest quest) {
        QuestBook book = Quests.book();
        if (!quest.requires().isEmpty()
                && !requirementsHold(prog, player, quest, book.required(quest), quest.requiresMode() == Quest.RequiresMode.ANY))
            return false;
        return quest.requiresAny().isEmpty() || requirementsHold(prog, player, quest, book.requiredAny(quest), true);
    }

    private static boolean requirementsHold(QuestProgress prog, UUID player, Quest quest, List<QuestBook.Required> list,
                                            boolean any) {
        for (QuestBook.Required needed : list) {
            boolean done = requirementHolds(prog, player, quest, needed);
            if (done && any)
                return true;
            if (!done && !any)
                return false;
        }
        return !any;
    }

    static boolean requirementHolds(QuestProgress prog, UUID player, Quest quest, QuestBook.Required needed) {
        Requirement requirement = needed.requirement();
        Quest required = needed.quest();
        if (requirement == null || required == null)
            return false;
        if (met(prog.state(player, required.id()), required, requirement))
            return true;
        if (quest.townQuest())
            for (UUID other : prog.ownerIds())
                if (met(prog.state(other, required.id()), required, requirement))
                    return true;
        return false;
    }

    static boolean excluded(QuestProgress prog, UUID player, Quest quest) {
        for (String id : quest.excludes())
            if (quest.townQuest() ? prog.anyOwnerHas(id) : prog.state(player, id) != null)
                return true;
        return false;
    }

    static boolean repeatAllows(MinecraftServer server, Quest quest, QuestState state) {
        return repeatWait(server, quest, state) == 0;
    }

    static long repeatWait(MinecraftServer server, Quest quest, QuestState state) {
        Repeat repeat = quest.repeat().orElse(null);
        if (repeat == null || (repeat.max().isPresent() && state.completions() >= repeat.max().get()))
            return QuestStates.NEVER;
        QuestStates.Clock clock = StateHooks.clock();
        long wait = 0;
        if (repeat.daily() && clock.day(server) <= state.completedDay())
            wait = clock.ticksToNextDay(server);
        if (repeat.cooldownTicks().isPresent())
            wait = Math.max(wait, state.completedAt() + repeat.cooldownTicks().get() - clock.gameTime(server));
        return Math.max(wait, 0);
    }

    static long unlockDay(QuestProgress prog, UUID player, Quest quest) {
        QuestBook book = Quests.book();
        long day = -1;
        if (!quest.requires().isEmpty())
            day = Math.max(day, dayMet(prog, player, quest, book.required(quest), quest.requiresMode() == Quest.RequiresMode.ANY));
        if (!quest.requiresAny().isEmpty())
            day = Math.max(day, dayMet(prog, player, quest, book.requiredAny(quest), true));
        return day;
    }

    private static long dayMet(QuestProgress prog, UUID player, Quest quest, List<QuestBook.Required> list, boolean any) {
        long out = NOT_MET;
        for (QuestBook.Required needed : list) {
            long day = requirementDay(prog, player, quest, needed);
            if (day != NOT_MET && (out == NOT_MET || (any ? day < out : day > out)))
                out = day;
        }
        return out == NOT_MET ? -1 : out;
    }

    private static long requirementDay(QuestProgress prog, UUID player, Quest quest, QuestBook.Required needed) {
        Requirement requirement = needed.requirement();
        Quest required = needed.quest();
        if (requirement == null || required == null)
            return NOT_MET;
        long best = metOn(prog.state(player, required.id()), required, requirement);
        if (quest.townQuest())
            for (UUID other : prog.ownerIds()) {
                long day = metOn(prog.state(other, required.id()), required, requirement);
                if (day != NOT_MET && (best == NOT_MET || day < best))
                    best = day;
            }
        return best;
    }

    private static long metOn(@Nullable QuestState state, Quest required, Requirement requirement) {
        if (!met(state, required, requirement))
            return NOT_MET;
        return state.completions() > 0 ? state.completedDay() : -1;
    }
}
