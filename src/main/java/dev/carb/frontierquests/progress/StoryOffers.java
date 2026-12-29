package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.TownChangeState;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Requirement;
import dev.carb.frontierquests.api.quest.Task;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.task.QuestsTask;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.runtime.Together;
import dev.carb.frontierquests.story.StoryIndex;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * What the story makes of one player's offers now. Reads only; server thread only.
 * <ul>
 * <li><b>Missions</b> (the yellow offers): for each mission of the chapter reached, the next quest on offer among those
 * its goals still need (the goals first need what they require, so the quests are visited requirements first, goals
 * after, then the {@code includes}), one per mission and none while one of them is under way: so three at most in the
 * whole town. Besides them, every branch of a {@code requires_any} on the way to a goal while no branch of that group is
 * done or under way; the other
 * ways of a choice whose one way is a mission; a {@code together} quest of the story that another player already took
 * (it waits for everybody); and the quests of the town ({@code together}, {@code one_at_a_time}) of a chapter that a
 * companion reached and the player not yet (the gate opens them for everybody: they are the town's story). In a world
 * where each player follows their own story the last two hold only for the quests that still wait for everybody and for
 * the {@code one_at_a_time} ones.</li>
 * <li><b>Held</b>: the other quests the goals need, which wait for their turn (the step after comes when the one before
 * is done), except those a step under way requires or waits for with a {@code quests} task and its parts ({@code requires
 * "<it>@active"}), which are missions with it.</li>
 * <li>The side quests under way that count against {@link SideLimit}.</li>
 * </ul>
 * Past the last chapter written there are no missions here: the yellow is the {@code main} field again
 * ({@link #mission}). Without a story nothing changes ({@link View#NONE}).
 * <p>
 * Worked out at most once per tick for each player, and again after any change of quest state (the cache is emptied
 * with the chapters', {@link StoryProgress#forget}): the marks over the townsfolk ask for every giver every two seconds.
 */
final class StoryOffers {
    /**
     * The story's view of one player's offers. {@code story}: the pack has chapters; {@code inStory}: the player has not
     * gone past the last chapter written; {@code sideByGiver}: the side quests under way that count, by giver.
     */
    record View(boolean story, boolean inStory, Set<String> missions, Set<String> held, Map<String, Integer> sideByGiver) {
        static final View NONE = new View(false, false, Set.of(), Set.of(), Map.of());

        /** The side quests under way that count, of every giver. */
        int sideActive() {
            int n = 0;
            for (int each : sideByGiver.values())
                n += each;
            return n;
        }

        /** Whether this giver's limit of side quests under way is reached (never without a story or a limit). */
        boolean giverFull(String giver) {
            int max = SideLimit.perGiver();
            return story && max > 0 && sideByGiver.getOrDefault(giver, 0) >= max;
        }

        /** Whether the limit of side quests under way is reached (never without a story or a limit). */
        boolean sideFull() {
            int max = SideLimit.max();
            return story && max > 0 && sideActive() >= max;
        }
    }

    private record Stamped(int tick, View view) {}

    private static final Map<UUID, Stamped> CACHE = new HashMap<>();

    private StoryOffers() {}

    /** Empties the cache (with the chapters', at any change of quest state, story or world). */
    static void forget() {
        CACHE.clear();
    }

    static View of(MinecraftServer server, QuestProgress prog, UUID player) {
        int tick = server.getTickCount();
        Stamped stamped = CACHE.get(player);
        if (stamped != null && stamped.tick() == tick)
            return stamped.view();
        View view = compute(server, prog, player);
        CACHE.put(player, new Stamped(tick, view));
        return view;
    }

    /**
     * Whether the quest is a mission of the story for the player now: one under way taken as a mission (it stays one
     * after the chapter changes, {@link QuestState#mission}), one offered as a mission now, one done as a mission. Past
     * the last chapter written, and in a pack without a story, the {@code main} field.
     */
    static boolean mission(MinecraftServer server, QuestProgress prog, UUID player, Quest quest) {
        StoryIndex index = Quests.book().story();
        if (index.chapterCount() == 0)
            return quest.main();
        QuestState state = prog.state(player, quest.id());
        boolean taken = state != null && state.mission();
        if (StoryProgress.reached(prog, player) >= index.chapterCount())
            return taken || quest.main();
        if (taken || state != null && state.isActive())
            return taken;
        return of(server, prog, player).missions().contains(quest.id());
    }

    private static View compute(MinecraftServer server, QuestProgress prog, UUID player) {
        QuestBook book = Quests.book();
        StoryIndex index = book.story();
        int count = index.chapterCount();
        if (count == 0)
            return View.NONE;
        int reached = StoryProgress.reached(prog, player);
        Map<String, Integer> side = Map.copyOf(SideLimit.countByGiver(book, prog, player, reached >= count));
        if (reached >= count)
            return new View(true, false, Set.of(), Set.of(), side);
        ServerPlayer entity = server.getPlayerList().getPlayer(player);
        Statuses statuses = new Statuses(server, prog, player, entity);
        Set<String> missions = new LinkedHashSet<>(), held = new HashSet<>(), seen = new HashSet<>();
        for (Mission mission : index.story().chapters().get(reached).missions()) {
            Steps steps = new Steps();
            for (String goal : mission.goals())
                visit(book, prog, player, goal, seen, steps);
            for (String extra : mission.includes())
                visit(book, prog, player, extra, seen, steps);
            boolean busy = false;
            String next = null;
            List<String> waited = new ArrayList<>();
            Set<String> underWay = new HashSet<>();
            for (String id : steps.steps) {
                Quest quest = book.quest(id);
                QuestStatus status = statuses.of(quest);
                if (status == QuestStatus.ACTIVE) {
                    busy = true;
                    underWay.add(id);
                    waited.addAll(waitedFor(quest));
                    // a requirement added to the quest after the player took it is still to be done
                    waited.addAll(quest.dependencies());
                } else if (status == QuestStatus.OFFERED && next == null)
                    next = id;
            }
            if (!busy && next != null)
                missions.add(next);
            // a step under way that waits for other steps of the mission (a "quests" task: Three Keys waits for the
            // two keys), or that requires them, does not hold them back: they are offered with it, or the mission would never close
            for (String id : waited)
                if (steps.steps.contains(id) && statuses.of(book.quest(id)) == QuestStatus.OFFERED)
                    missions.add(id);
            // nor does a step hold back its own parts (requires "<it>@active"): Grist Mill wants flour, and A Turn of the
            // Crank, which opens the sale of the millstone, comes while it is under way
            for (String id : steps.steps)
                if (GiverOffers.partOfActive(book.quest(id), underWay) && statuses.of(book.quest(id)) == QuestStatus.OFFERED)
                    missions.add(id);
            for (List<String> group : steps.branches) {
                if (group.stream().anyMatch(id -> statuses.of(book.quest(id)) == QuestStatus.ACTIVE))
                    continue;
                for (String id : group)
                    if (statuses.of(book.quest(id)) == QuestStatus.OFFERED)
                        missions.add(id);
            }
            held.addAll(steps.steps);
            steps.branches.forEach(held::addAll);
        }
        // a quest of the story another player took and that waits for everybody is in front, as a mission
        for (String id : held) {
            Quest quest = book.quest(id);
            if (statuses.of(quest) == QuestStatus.OFFERED && GiverOffers.awaited(server, prog, player, quest))
                missions.add(id);
        }
        // the other ways of a choice whose one way is a mission are offered with it
        for (String id : List.copyOf(missions))
            for (String other : book.quest(id).excludes()) {
                Quest way = book.quest(other);
                if (way != null && statuses.of(way) == QuestStatus.OFFERED)
                    missions.add(other);
            }
        // the town's quests of a chapter a companion reached: open for everybody, and his story is the town's
        int town = Math.min(StoryProgress.reachedByAnyone(prog), count - 1);
        for (int chapter = reached + 1; chapter <= town; chapter++)
            for (String id : index.questsOf(chapter)) {
                Quest quest = book.quest(id);
                if (quest != null && Together.sharesProgress(server, quest) && statuses.of(quest) == QuestStatus.OFFERED)
                    missions.add(id);
            }
        held.removeAll(missions);
        return new View(true, true, Set.copyOf(missions), Set.copyOf(held), side);
    }

    /** The quests a quest's {@code quests} tasks wait for (an entry with {@code @active} too: taking it is the step). */
    private static List<String> waitedFor(Quest quest) {
        List<String> out = new ArrayList<>();
        for (Task task : quest.tasks())
            if (task.def() instanceof QuestsTask quests)
                for (String entry : quests.quests()) {
                    Requirement requirement = QuestsTask.entry(entry);
                    if (requirement != null)
                        out.add(requirement.questId());
                }
        return out;
    }

    /** The quests a mission's goals still need, requirements before what requires them, and the open branch groups. */
    private static final class Steps {
        final List<String> steps = new ArrayList<>();
        final List<List<String>> branches = new ArrayList<>();
    }

    /**
     * Visits a quest not settled: what it requires first (hard requirements, past chapters too), then each group of
     * branches with no branch completed (the branches themselves are a group, without those a choice closed; what they
     * require are steps), then itself.
     * A quest already visited for an earlier mission of the chapter stays with that one.
     */
    private static void visit(QuestBook book, QuestProgress prog, UUID player, String id, Set<String> seen, Steps out) {
        Quest quest = book.quest(id);
        if (quest == null || StoryProgress.settled(book, prog, player, id) || !seen.add(id))
            return;
        requirements(book, prog, player, quest, seen, out);
        out.steps.add(id);
    }

    private static void requirements(QuestBook book, QuestProgress prog, UUID player, Quest quest, Set<String> seen, Steps out) {
        for (String required : StoryIndex.hardRequirements(quest, TownChangeState::earnedBy))
            visit(book, prog, player, required, seen, out);
        for (List<String> group : StoryIndex.branches(quest)) {
            if (group.stream().anyMatch(branch -> StoryProgress.completed(prog, player, branch)))
                continue;
            List<String> open = new ArrayList<>();
            for (String branch : group) {
                Quest way = book.quest(branch);
                if (way == null || StoryProgress.settled(book, prog, player, branch) || !seen.add(branch))
                    continue;   // a way closed by a choice is not one of them
                requirements(book, prog, player, way, seen, out);
                open.add(branch);
            }
            if (!open.isEmpty())
                out.branches.add(List.copyOf(open));
        }
    }

    /** Each quest's status asked once. */
    private record Statuses(MinecraftServer server, QuestProgress prog, UUID player, @Nullable ServerPlayer entity,
                            Map<String, QuestStatus> known) {
        Statuses(MinecraftServer server, QuestProgress prog, UUID player, @Nullable ServerPlayer entity) {
            this(server, prog, player, entity, new HashMap<>());
        }

        QuestStatus of(Quest quest) {
            return known.computeIfAbsent(quest.id(), id -> QuestAvailability.status(server, prog, player, quest, entity));
        }
    }
}
