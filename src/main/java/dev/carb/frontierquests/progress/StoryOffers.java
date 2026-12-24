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

final class StoryOffers {
    record View(boolean story, boolean inStory, Set<String> missions, Set<String> held, Map<String, Integer> sideByGiver) {
        static final View NONE = new View(false, false, Set.of(), Set.of(), Map.of());

        int sideActive() {
            int n = 0;
            for (int each : sideByGiver.values())
                n += each;
            return n;
        }

        boolean giverFull(String giver) {
            int max = SideLimit.perGiver();
            return story && max > 0 && sideByGiver.getOrDefault(giver, 0) >= max;
        }

        boolean sideFull() {
            int max = SideLimit.max();
            return story && max > 0 && sideActive() >= max;
        }
    }

    private record Stamped(int tick, View view) {}

    private static final Map<UUID, Stamped> CACHE = new HashMap<>();

    private StoryOffers() {}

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
                } else if (status == QuestStatus.OFFERED && next == null)
                    next = id;
            }
            if (!busy && next != null)
                missions.add(next);
            for (String id : waited)
                if (steps.steps.contains(id) && statuses.of(book.quest(id)) == QuestStatus.OFFERED)
                    missions.add(id);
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
        for (String id : held) {
            Quest quest = book.quest(id);
            if (quest.together() && statuses.of(quest) == QuestStatus.OFFERED && GiverOffers.takenByAnother(prog, player, quest))
                missions.add(id);
        }
        for (String id : List.copyOf(missions))
            for (String other : book.quest(id).excludes()) {
                Quest way = book.quest(other);
                if (way != null && statuses.of(way) == QuestStatus.OFFERED)
                    missions.add(other);
            }
        int town = Math.min(StoryProgress.reachedByAnyone(prog), count - 1);
        for (int chapter = reached + 1; chapter <= town; chapter++)
            for (String id : index.questsOf(chapter)) {
                Quest quest = book.quest(id);
                if (quest != null && quest.townQuest() && statuses.of(quest) == QuestStatus.OFFERED)
                    missions.add(id);
            }
        held.removeAll(missions);
        return new View(true, true, Set.copyOf(missions), Set.copyOf(held), side);
    }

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

    private static final class Steps {
        final List<String> steps = new ArrayList<>();
        final List<List<String>> branches = new ArrayList<>();
    }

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
                    continue;
                requirements(book, prog, player, way, seen, out);
                open.add(branch);
            }
            if (!open.isEmpty())
                out.branches.add(List.copyOf(open));
        }
    }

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
