package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.TownChangeState;
import dev.carb.frontierquests.api.event.QuestAvailabilityEvent;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.quest.Repeat;
import dev.carb.frontierquests.api.quest.Requirement;
import dev.carb.frontierquests.runtime.Together;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import dev.carb.frontierquests.api.quest.QuestStatus;

/**
 * Reads the status of a quest for one player: LOCKED, OFFERED, ACTIVE or COMPLETED, from the stored state, the
 * requirements ({@code requires}, {@code requires_any}, {@code excludes}, {@code requires_change}, the chapter gate of
 * the story ({@link StoryProgress#open}), the rules of other mods) and the repeat rules. Also the day a quest was
 * unlocked, which orders the offers. Reads only.
 */
final class QuestAvailability {
    /** A requirement that does not hold (see {@link #requirementDay}). */
    private static final long NOT_MET = Long.MIN_VALUE;

    private QuestAvailability() {}

    static QuestStatus status(MinecraftServer server, QuestProgress prog, UUID player, Quest quest) {
        return status(server, prog, player, quest, null);
    }

    /** {@code entity}: the player when online, handed to the {@link QuestAvailabilityEvent} of other mods. */
    static QuestStatus status(MinecraftServer server, QuestProgress prog, UUID player, Quest quest,
                              @Nullable ServerPlayer entity) {
        return status(server, prog, player, quest, entity, Together.sharesProgress(server, quest));
    }

    /**
     * {@code shared}: whether anybody's progress counts for the requirements and the chapter ({@link
     * Together#sharesProgress}). A companion's quest is joined with it true in both modes ({@link GiverOffers#joinableNow}).
     */
    static QuestStatus status(MinecraftServer server, QuestProgress prog, UUID player, Quest quest,
                              @Nullable ServerPlayer entity, boolean shared) {
        QuestState state = prog.state(player, quest.id());
        if (state != null) {
            if (state.isActive())
                return QuestStatus.ACTIVE;
            if (OneAtATime.closedByOthers(server, prog, player, quest))
                return QuestStatus.COMPLETED;
            // a repeatable whose repeat allows it is offered again, like a new quest
            return givenByNpc(quest) && repeatAllows(server, quest, state)
                    && requirementsMet(server, prog, player, quest, entity, shared) ? QuestStatus.OFFERED : QuestStatus.COMPLETED;
        }
        // one_at_a_time: somebody else has it, or did it and its repeat is not over
        if (OneAtATime.closedByOthers(server, prog, player, quest))
            return QuestStatus.LOCKED;
        return givenByNpc(quest) && requirementsMet(server, prog, player, quest, entity, shared) ? QuestStatus.OFFERED : QuestStatus.LOCKED;
    }

    /** Whether one player's state of a required quest meets the requirement (completed, taken, or a task done). */
    private static boolean met(@Nullable QuestState state, Quest required, Requirement requirement) {
        return state != null && (state.completions() > 0 || requirement.taken() && state.isActive()
                || requirement.task() >= 0 && requirement.task() < required.tasks().size()
                && TaskProgress.taskDone(state, required, requirement.task()));
    }

    /**
     * Only quests with a giver and no {@code start} are ever offered; the others come from events. A collection never
     *: its page opens in the Album with the first piece found.
     */
    static boolean givenByNpc(Quest quest) {
        return quest.giver().isPresent() && !quest.hasStart() && !quest.fixed() && !quest.hidden() && !quest.collection();
    }

    /** See {@link QuestStates#requirementsMet(ServerPlayer, Quest)}; {@code shared} as in {@link #status}. */
    static boolean requirementsMet(MinecraftServer server, QuestProgress prog, UUID player, Quest quest,
                                   @Nullable ServerPlayer entity, boolean shared) {
        // The book's own rules first: they are cheap and close most quests. Then the chapters of the story (a cached
        // chapter per player and map lookups). The rules of other mods (an event with its listeners) are asked only for
        // a quest that is otherwise open; this runs for every quest of the book at each journal sync.
        return !excluded(prog, player, quest) && requiredQuestsMet(prog, player, quest, shared) && changesPlaced(server, quest)
                && StoryProgress.open(prog, player, quest, shared)
                && !NeoForge.EVENT_BUS.post(new QuestAvailabilityEvent(server, player, quest, entity)).isCanceled();
    }

    /** {@code requires_change}: every town change named is placed in this world (the same for every player). */
    private static boolean changesPlaced(MinecraftServer server, Quest quest) {
        for (var id : quest.requiresChange())
            if (!TownChangeState.applied(server, id))
                return false;
        return true;
    }

    /** {@code requires} as its mode says (all of them, or any one), and at least one of {@code requires_any}. */
    private static boolean requiredQuestsMet(QuestProgress prog, UUID player, Quest quest, boolean shared) {
        QuestBook book = Quests.book();
        if (!quest.requires().isEmpty()
                && !requirementsHold(prog, player, quest, book.required(quest), quest.requiresMode() == Quest.RequiresMode.ANY, shared))
            return false;
        return quest.requiresAny().isEmpty() || requirementsHold(prog, player, quest, book.requiredAny(quest), true, shared);
    }

    /** Whether all the requirements hold, or with {@code any} at least one of them. A malformed one never holds. */
    private static boolean requirementsHold(QuestProgress prog, UUID player, Quest quest, List<QuestBook.Required> list,
                                            boolean any, boolean shared) {
        for (QuestBook.Required needed : list) {
            boolean done = requirementHolds(prog, player, quest, needed, shared);
            if (done && any)
                return true;
            if (!done && !any)
                return false;
        }
        return !any;
    }

    /** One requirement: by the player, or by anybody when the progress is {@code shared} (the town's progress counts). */
    static boolean requirementHolds(QuestProgress prog, UUID player, Quest quest, QuestBook.Required needed, boolean shared) {
        Requirement requirement = needed.requirement();
        Quest required = needed.quest();
        if (requirement == null || required == null)   // malformed, or a quest the book does not have
            return false;
        if (met(prog.state(player, required.id()), required, requirement))
            return true;
        if (anybodyCounts(quest, required, shared))
            for (UUID other : prog.ownerIds())
                if (met(prog.state(other, required.id()), required, requirement))
                    return true;
        return false;
    }

    /**
     * Whether anybody may have met this requirement: the progress is shared, or a {@code together} quest requires one done
     * by one player at a time, which is closed for the others once somebody did it.
     */
    private static boolean anybodyCounts(Quest quest, Quest required, boolean shared) {
        return shared || quest.together() && required.oneAtATime();
    }

    /**
     * Whether one of the quests in {@code excludes} was taken (or completed): the choice went another way. For a
     * quest of the town ({@link Quest#townQuest}) the choice belongs to the world, so anybody's choice closes the other way
     * for everyone.
     */
    static boolean excluded(QuestProgress prog, UUID player, Quest quest) {
        for (String id : quest.excludes())
            if (quest.townQuest() ? prog.anyOwnerHas(id) : prog.state(player, id) != null)
                return true;
        return false;
    }

    // --- repeats ---

    static boolean repeatAllows(MinecraftServer server, Quest quest, QuestState state) {
        return repeatWait(server, quest, state) == 0;
    }

    /** See {@link QuestStates#repeatWait(ServerPlayer, Quest)}. */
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

    // --- the day a quest was unlocked ---

    /**
     * The game day a quest was unlocked for the player, from the days its required quests were finished (kept in their
     * state): the last of {@code requires} (the first one, when any of them will do) and the first of {@code requires_any}.
     * Where anybody's progress counts, a requirement counts from the first player who met it. -1 when nothing keeps a day: no
     * requirement, or only ones met by taking a quest or doing one of its tasks. Nothing new is saved.
     */
    static long unlockDay(MinecraftServer server, QuestProgress prog, UUID player, Quest quest) {
        boolean shared = Together.sharesProgress(server, quest);
        QuestBook book = Quests.book();
        long day = -1;
        if (!quest.requires().isEmpty())
            day = Math.max(day, dayMet(prog, player, quest, book.required(quest), quest.requiresMode() == Quest.RequiresMode.ANY, shared));
        if (!quest.requiresAny().isEmpty())
            day = Math.max(day, dayMet(prog, player, quest, book.requiredAny(quest), true, shared));
        return day;
    }

    /** The day a list of requirements came to hold: the last one met, or with {@code any} the first one. */
    private static long dayMet(QuestProgress prog, UUID player, Quest quest, List<QuestBook.Required> list, boolean any,
                               boolean shared) {
        long out = NOT_MET;
        for (QuestBook.Required needed : list) {
            long day = requirementDay(prog, player, quest, needed, shared);
            if (day != NOT_MET && (out == NOT_MET || (any ? day < out : day > out)))
                out = day;
        }
        return out == NOT_MET ? -1 : out;
    }

    /**
     * The day one requirement was met by the player (by the first player who met it, where anybody's progress counts), -1 if
     * it holds without a day, {@link #NOT_MET} if it does not hold.
     */
    private static long requirementDay(QuestProgress prog, UUID player, Quest quest, QuestBook.Required needed, boolean shared) {
        Requirement requirement = needed.requirement();
        Quest required = needed.quest();
        if (requirement == null || required == null)
            return NOT_MET;
        long best = metOn(prog.state(player, required.id()), required, requirement);
        if (anybodyCounts(quest, required, shared))
            for (UUID other : prog.ownerIds()) {
                long day = metOn(prog.state(other, required.id()), required, requirement);
                if (day != NOT_MET && (best == NOT_MET || day < best))
                    best = day;
            }
        return best;
    }

    /** The day one player's state met a requirement: the day of its last completion, -1 without one, or {@link #NOT_MET}. */
    private static long metOn(@Nullable QuestState state, Quest required, Requirement requirement) {
        if (!met(state, required, requirement))
            return NOT_MET;
        return state.completions() > 0 ? state.completedDay() : -1;
    }
}
