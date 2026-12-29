package dev.carb.frontierquests.quest;

import dev.carb.frontierquests.api.DeliveryTask;
import dev.carb.frontierquests.api.PooledDelivery;
import dev.carb.frontierquests.api.TownChangeState;
import dev.carb.frontierquests.api.ValidationContext;
import dev.carb.frontierquests.api.match.RegistryMatcher;
import dev.carb.frontierquests.runtime.Delivery;
import dev.carb.frontierquests.api.task.DeliverTask;
import dev.carb.frontierquests.api.task.ItemTask;
import dev.carb.frontierquests.api.task.JoinTask;
import dev.carb.frontierquests.api.task.KillTask;
import dev.carb.frontierquests.api.task.LocationTask;
import dev.carb.frontierquests.api.task.RequirementsTask;
import dev.carb.frontierquests.api.task.AdvancementTask;
import dev.carb.frontierquests.api.task.PlaceTask;
import dev.carb.frontierquests.api.task.StatTask;
import dev.carb.frontierquests.api.task.TalkTask;
import dev.carb.frontierquests.api.task.TriggerTask;
import dev.carb.frontierquests.api.task.UseBlockTask;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import dev.carb.frontierquests.api.GiverInfo;
import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.RewardDef;
import dev.carb.frontierquests.api.reward.TriggerReward;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.story.StoryIndex;
import java.util.Optional;
import java.util.function.Function;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestDrop;
import dev.carb.frontierquests.api.quest.QuestChoice;
import dev.carb.frontierquests.api.quest.QuestLine;
import dev.carb.frontierquests.api.quest.QuestVariant;
import dev.carb.frontierquests.api.quest.Requirement;
import dev.carb.frontierquests.api.quest.StartTrigger;
import dev.carb.frontierquests.api.quest.Task;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.api.quest.ValidationReport;

/**
 * Checks loaded quests for mistakes: duplicate ids, requirements and {@code quests} tasks that point nowhere,
 * dependency cycles, quests nobody could ever get or finish, unknown items, blocks and entities, chances out
 * of range. Pure function of the lines: it can run again later (with the registered givers) for
 * {@code /fq validate}.
 */
public final class QuestValidator {
    /** Longest hud text the pinned list shows without cutting (about 24 characters, with some slack). */
    private static final int MAX_HUD = 26;

    private QuestValidator() {}

    /**
     * {@code requires_change} ids that name no town change ({@link TownChangeState#known}).
     * Checked when {@code /fq validate} runs, not at load: the changes are another mod's data and may load after the
     * quests. An unknown change would keep the quest locked for ever.
     */
    public static List<ValidationIssue> changeIssues(Collection<Quest> quests) {
        List<ValidationIssue> out = new ArrayList<>();
        for (Quest quest : quests)
            for (ResourceLocation id : quest.requiresChange())
                if (!TownChangeState.known(id))
                    out.add(ValidationIssue.error(quest.id(), "requires_change names unknown town change '" + id
                            + "': nobody could ever get it"));
        return out;
    }

    /**
     * @param lines      every line that parsed, duplicates included
     * @param loadIssues what went wrong while parsing, kept in the report
     * @param knownGiver whether an id is a registered quest giver; null skips the check
     */
    public static ValidationReport validate(Collection<QuestLine> lines, List<ValidationIssue> loadIssues,
                                            @Nullable Predicate<String> knownGiver) {
        List<ValidationIssue> issues = new ArrayList<>(loadIssues);
        Map<String, Quest> byId = new LinkedHashMap<>();
        Map<String, ResourceLocation> lineOf = new HashMap<>();
        for (QuestLine line : lines)
            for (Quest quest : line.quests()) {
                ResourceLocation first = lineOf.putIfAbsent(quest.id(), line.id());
                if (first == null)
                    byId.put(quest.id(), quest);
                else
                    issues.add(ValidationIssue.error(quest.id(), "duplicate quest id: already defined in line " + first
                            + ", the copy in " + line.id() + " is ignored"));
            }
        for (Quest quest : byId.values())
            new Check(quest, byId, knownGiver, issues).run();
        checkChoices(lines, byId, issues);
        findCycles(byId, issues);
        return new ValidationReport(issues);
    }

    /**
     * The choices of the lines: an id of its own, a title and a description, at least
     * two known quests of the same giver, each listing all the others in its {@code excludes} (taking one closes a quest
     * only through that quest's own list),
     * each with its answer ({@code choice_label}) and offered by that giver from its list, each in one choice only. A
     * {@code choice_label} outside any choice is never shown.
     */
    private static void checkChoices(Collection<QuestLine> lines, Map<String, Quest> byId, List<ValidationIssue> issues) {
        Map<String, String> choiceOf = new HashMap<>();
        Set<String> ids = new HashSet<>();
        for (QuestLine line : lines)
            for (QuestChoice choice : line.choices()) {
                String where = choice.id();
                if (byId.containsKey(choice.id()))
                    issues.add(ValidationIssue.error(where, "choice id is also a quest id"));
                if (!ids.add(choice.id()))
                    issues.add(ValidationIssue.error(where, "duplicate choice id"));
                if (choice.title().isBlank() || choice.description().isBlank())
                    issues.add(ValidationIssue.error(where, "a choice needs a title and a description"));
                if (choice.quests().size() < 2)
                    issues.add(ValidationIssue.error(where, "a choice needs at least two quests"));
                List<Quest> members = new ArrayList<>();
                for (String id : choice.quests()) {
                    Quest quest = byId.get(id);
                    if (quest == null) {
                        issues.add(ValidationIssue.error(where, "choice names unknown quest '" + id + "'"));
                        continue;
                    }
                    String other = choiceOf.putIfAbsent(id, choice.id());
                    if (other != null)
                        issues.add(ValidationIssue.error(where, "quest '" + id + "' is already in choice '" + other + "'"));
                    if (quest.choiceLabel().isBlank())
                        issues.add(ValidationIssue.error(where, "quest '" + id + "' has no choice_label: the answer that takes it"));
                    if (quest.giver().isEmpty() || quest.isRepeatable() || quest.event() || quest.acceptedAtBlock() || quest.hasStart())
                        issues.add(ValidationIssue.error(where, "quest '" + id
                                + "' is not a plain offer of a giver (no giver, repeat, event, accept_at or start)"));
                    members.add(quest);
                }
                for (int a = 0; a < members.size(); a++)
                    for (int b = a + 1; b < members.size(); b++) {
                        Quest first = members.get(a), second = members.get(b);
                        if (!first.giver().equals(second.giver()))
                            issues.add(ValidationIssue.error(where, "'" + first.id() + "' and '" + second.id()
                                    + "' have different givers: a choice is made with one giver"));
                        for (Quest[] pair : new Quest[][]{{first, second}, {second, first}})
                            if (!pair[0].excludes().contains(pair[1].id()))
                                issues.add(ValidationIssue.error(where, "'" + pair[0].id() + "' must exclude '" + pair[1].id()
                                        + "': taking that one has to close it"));
                    }
            }
        for (Quest quest : byId.values())
            if (!quest.choiceLabel().isBlank() && !choiceOf.containsKey(quest.id()))
                issues.add(ValidationIssue.warn(quest.id(), "choice_label without a choice that lists the quest: never shown"));
    }

    /**
     * The story's problems: what {@link StoryIndex} found while working
     * out the chapters (unknown quests, a quest in two chapters, a requirement in a later chapter), and
     * <ul>
     * <li>a {@code requires_any} (or {@code requires_mode: any}) of a quest in a chapter with no branch reachable by
     * then: a branch in that chapter or before, or a side quest whose giver is open by then;</li>
     * <li>the quests of one choice (a line's {@code choices}, or two quests that exclude each other) in two missions;</li>
     * <li>a giver opened by no chapter, unless the story is {@code partial} (written in blocks);</li>
     * <li>a quest with {@code main} in its JSON when the story is whole: the chapters are the main road ({@link
     * Quest#main()});</li>
     * <li>a giver who comes to town ({@link GiverInfo#arrivesOn}) opened by a chapter other than the one holding
     * its arrival.</li>
     * </ul>
     * Run when the server has started and by {@code /fq validate}, when the givers are registered.
     */
    public static List<ValidationIssue> storyIssues(QuestBook book, StoryIndex index, @Nullable Predicate<String> knownGiver,
                                                    Function<String, Optional<ResourceLocation>> arrivesOn) {
        List<ValidationIssue> issues = new ArrayList<>(index.issues());
        if (index.story().isEmpty())
            return issues;
        for (int c = 0; c < index.chapterCount(); c++)
            if (index.story().chapters().get(c).waitsForAll()
                    && index.questsOf(c).stream().map(book::quest).noneMatch(Quest::together))
                issues.add(ValidationIssue.warn("story chapter " + c, "'waits_for_all' does nothing: no quest of its missions is together"));
        for (int c = 0; c < index.chapterCount(); c++)
            for (String giver : index.story().chapters().get(c).opens())
                if (!book.givers().contains(giver) && !Givers.isExpected(giver)
                        && (knownGiver == null || !knownGiver.test(giver)))
                    issues.add(ValidationIssue.warn("story chapter " + c, "opens '" + giver + "', who gives no quest"));
        for (Quest quest : book.quests()) {
            int chapter = index.chapterOf(quest.id());
            if (chapter == Story.NO_CHAPTER)
                continue;
            for (List<String> branches : StoryIndex.branches(quest))
                if (branches.stream().noneMatch(id -> reachableBy(book, index, id, chapter)))
                    issues.add(ValidationIssue.error(quest.id(), "chapter " + chapter + ": none of " + branches
                            + " can be done by then (in this chapter or before, or a side quest of a giver already open)"));
        }
        List<List<String>> choices = new ArrayList<>();
        for (QuestChoice choice : book.choices())
            choices.add(choice.quests());
        for (Quest quest : book.quests())
            for (String other : quest.excludes()) {
                Quest excluded = book.quest(other);
                if (excluded != null && quest.id().compareTo(other) < 0 && excluded.excludes().contains(quest.id()))
                    choices.add(List.of(quest.id(), other));
            }
        for (List<String> choice : choices) {
            Set<String> missions = new java.util.TreeSet<>();
            for (String id : choice) {
                Mission mission = index.missionOf(id);
                if (mission != null)
                    missions.add(mission.id());
            }
            if (missions.size() > 1)
                issues.add(ValidationIssue.error(choice.get(0), "the quests of a choice " + choice
                        + " are in different missions " + missions + ": a choice stays in one mission"));
        }
        Set<String> givers = new java.util.TreeSet<>();
        for (Quest quest : book.quests())
            if (quest.giver().isPresent() && !quest.hidden() && !quest.fixed() && !quest.isRepeatable()
                    && !quest.acceptedAtBlock() && !quest.hasStart())
                givers.add(quest.giver().get());
        if (!index.story().partial()) {
            for (String giver : givers)
                if (index.opensAt(giver) == Story.NO_CHAPTER)
                    issues.add(ValidationIssue.error("story", "no chapter opens giver '" + giver + "'"));
            for (Quest quest : book.quests())
                if (quest.markedMain())
                    issues.add(ValidationIssue.error(quest.id(), "'main' in the JSON: with a whole story file the main"
                            + " road is the chapters, so put the quest in a mission instead"));
        }
        givers.addAll(index.openedGivers());
        for (String giver : givers) {
            Optional<ResourceLocation> trigger = arrivesOn.apply(giver);
            if (trigger.isEmpty())
                continue;
            Set<Integer> arrivals = new java.util.TreeSet<>();
            for (Quest quest : book.quests())
                if (gives(quest, trigger.get()) && index.chapterOf(quest.id()) != Story.NO_CHAPTER)
                    arrivals.add(index.chapterOf(quest.id()));
            int opens = index.opensAt(giver);
            if (opens != Story.NO_CHAPTER && !arrivals.contains(opens))
                issues.add(ValidationIssue.error("story chapter " + opens, "opens '" + giver + "', who arrives ("
                        + trigger.get() + ") " + (arrivals.isEmpty() ? "outside the story" : "in chapter " + arrivals)
                        + ": the chapter of the arrival opens the giver"));
            else if (opens == Story.NO_CHAPTER && !arrivals.isEmpty())
                issues.add(ValidationIssue.error("story", "'" + giver + "' arrives in chapter " + arrivals + " but no chapter opens them"));
        }
        return issues;
    }

    /** Who comes to town later, from the registered givers ({@link GiverInfo#arrivesOn}). */
    public static Function<String, Optional<ResourceLocation>> registeredArrivals() {
        return giver -> Givers.get(giver).flatMap(GiverInfo::arrivesOn);
    }

    /** Whether a quest can be done by {@code chapter}: in it or before, or a side quest whose giver is open (or never gated). */
    private static boolean reachableBy(QuestBook book, StoryIndex index, String id, int chapter) {
        Quest quest = book.quest(id);
        if (quest == null)
            return false;
        int at = index.chapterOf(id);
        if (at != Story.NO_CHAPTER)
            return at <= chapter;
        int opens = quest.giver().map(index::opensAt).orElse(Story.NO_CHAPTER);
        return opens == Story.NO_CHAPTER || opens <= chapter;
    }

    /** Whether the quest gives this trigger: as a reward, on accept, to the pool or from a step ({@code fires}). */
    private static boolean gives(Quest quest, ResourceLocation trigger) {
        for (List<RewardDef> list : List.of(quest.rewards(), quest.onAccept(), quest.poolRewards()))
            for (RewardDef reward : list)
                if (reward instanceof TriggerReward t && t.id().equals(trigger))
                    return true;
        for (Task task : quest.tasks())
            if (task.fires().filter(trigger::equals).isPresent())
                return true;
        return false;
    }

    private static void findCycles(Map<String, Quest> byId, List<ValidationIssue> issues) {
        Set<String> done = new HashSet<>();
        for (String start : byId.keySet()) {
            if (done.contains(start))
                continue;
            Deque<String> path = new ArrayDeque<>();
            Set<String> onPath = new HashSet<>();
            visit(start, byId, done, path, onPath, issues);
        }
    }

    private static void visit(String id, Map<String, Quest> byId, Set<String> done, Deque<String> path,
                              Set<String> onPath, List<ValidationIssue> issues) {
        path.addLast(id);
        onPath.add(id);
        for (String dep : byId.get(id).dependencies()) {
            if (!byId.containsKey(dep) || dep.equals(id))
                continue; // unknown ids are reported by the quest; a self reference too
            if (onPath.contains(dep)) {
                List<String> cycle = new ArrayList<>();
                boolean in = false;
                for (String p : path) {
                    in |= p.equals(dep);
                    if (in)
                        cycle.add(p);
                }
                cycle.add(dep);
                issues.add(ValidationIssue.error(dep, "dependency cycle: " + String.join(" -> ", cycle)));
            } else if (!done.contains(dep)) {
                visit(dep, byId, done, path, onPath, issues);
            }
        }
        path.removeLast();
        onPath.remove(id);
        done.add(id);
    }

    /** The checks of one quest; also the context the definitions report to. */
    private static final class Check implements ValidationContext {
        private final Quest quest;
        private final Map<String, Quest> byId;
        private final Predicate<String> knownGiver;
        private final List<ValidationIssue> issues;
        private String part = "";

        Check(Quest quest, Map<String, Quest> byId, Predicate<String> knownGiver, List<ValidationIssue> issues) {
            this.quest = quest;
            this.byId = byId;
            this.knownGiver = knownGiver;
            this.issues = issues;
        }

        /** The entries of {@code requires} or {@code requires_any} ({@code field}): well formed, known, not itself. */
        private void requirements(String field, List<String> ids) {
            for (String id : ids) {
                Requirement requirement;
                try {
                    requirement = Requirement.parse(id);
                } catch (IllegalArgumentException e) {
                    error("invalid requirement '" + id + "' in " + field);
                    continue;
                }
                Quest required = byId.get(requirement.questId());
                if (requirement.questId().equals(quest.id()))
                    error(field + " itself");
                else if (required == null)
                    error(field + " unknown quest '" + id + "'");
                else if (requirement.task() >= required.tasks().size())
                    error(field + " unknown task '" + id + "'");
            }
        }

        /** The quest ids of well-formed requirements (malformed ones are reported by {@link #requirements}). */
        private static Set<String> questIds(List<String> ids) {
            Set<String> out = new HashSet<>();
            for (String id : ids) {
                try {
                    out.add(Requirement.parse(id).questId());
                } catch (IllegalArgumentException ignored) {
                    // reported by requirements()
                }
            }
            return out;
        }

        void run() {
            checkAccess();
            checkRequirements();
            checkExclusions();
            checkHudLengths();
            checkAcceptAt();
            checkMarkupItems();
            checkVariants();
            checkStartTriggers();
            checkDrops();
            checkTasks();
            checkActions();
            checkRepeat();
        }

        /** Somebody must be able to hand the quest out, and its icon must exist. */
        private void checkAccess() {
            if (quest.giver().isEmpty() && quest.start().isEmpty() && !quest.fixed())
                error("has no giver and no start trigger: nobody could ever get it (without an NPC, write \"giver\": \"journal\")");
            if (quest.hidden() && quest.giver().isPresent())
                error("is hidden but has a giver: nobody would see it to hand it in (write \"giver\": null)");
            if (quest.hidden() && quest.start().isEmpty())
                error("is hidden but has no start trigger: nobody could ever get it");
            if (quest.oneAtATime() && quest.together())
                error("is both one_at_a_time and together: one player does it, or everybody does");
            if (quest.oneAtATime() && (quest.giver().isEmpty() || quest.hasStart() || quest.fixed() || quest.hidden()))
                error("is one_at_a_time but no giver offers it: write a giver, without start, fixed or hidden");
            quest.giver().ifPresent(this::giver);
            quest.icon().ifPresent(icon -> {
                part = "icon";
                item(icon.id());
                part = "";
            });
        }

        private void checkRequirements() {
            requirements("requires", quest.requires());
            requirements("requires_any", quest.requiresAny());
            if (quest.requiresAny().size() == 1)
                warn("requires_any names a single quest: it belongs in requires");
            for (String id : quest.requiresAny())
                if (quest.requires().contains(id))
                    warn("requires_any repeats '" + id + "', already in requires");
        }

        /** Sister quests exclude each other: a choice, not a dependency (no cycle check). */
        private void checkExclusions() {
            Set<String> needed = new HashSet<>();
            if (quest.requiresMode() == Quest.RequiresMode.ALL)
                needed.addAll(questIds(quest.requires()));
            Set<String> anyOf = questIds(quest.requiresAny());
            for (String id : quest.excludes()) {
                if (id.equals(quest.id()))
                    error("excludes itself");
                else if (!byId.containsKey(id))
                    error("excludes unknown quest '" + id + "'");
                else if (needed.contains(id))
                    error("excludes '" + id + "', which it requires: nobody could ever get it");
            }
            if (!anyOf.isEmpty() && quest.excludes().containsAll(anyOf))
                error("excludes every quest of its requires_any: nobody could ever get it");
        }

        private void checkHudLengths() {
            if (quest.hud().length() > MAX_HUD)
                warn("hud is " + quest.hud().length() + " characters: the pinned list shows about 24");
            for (int i = 0; i < quest.tasks().size(); i++) {
                int index = i;
                quest.tasks().get(i).hud().filter(h -> h.length() > MAX_HUD)
                        .ifPresent(h -> warn("task " + index + " hud is " + h.length() + " characters: the pinned list shows about 24"));
            }
            for (int i = 0; i < quest.tasks().size(); i++) {
                var task = quest.tasks().get(i);
                if (task.secret() && task.hud().isEmpty() && task.title().isEmpty())
                    error("task " + i + " is secret but has no hud or title to show instead of its item");
            }
            if (quest.preview() && quest.giver().isEmpty())
                warn("is a preview but has no giver to show it under");
        }

        private void checkAcceptAt() {
            quest.acceptAt().ifPresent(block -> {
                part = "accept_at";
                if (!BuiltInRegistries.BLOCK.containsKey(block))
                    error("unknown block " + block);
                if (quest.hasStart())
                    error("is taken at a block and also given by a start trigger: keep one");
                if (quest.giver().isEmpty())
                    warn("is taken at a block but has no giver to close it and pay");
                part = "";
            });
        }

        private void checkStartTriggers() {
            // the Album: nobody offers a collection, it comes from its start
            if (quest.collection() && !quest.hasStart() && !quest.fixed() && !quest.hidden())
                warn("is in the collections line but has no start: nobody offers a collection, so it never begins");
            if (!quest.find() && !quest.hasStart())
                warn("says it is not a find, but has no start: only a quest that begins by itself can be one");
            for (int i = 0; i < quest.start().size(); i++) {
                StartTrigger trigger = quest.start().get(i);
                part = "start " + i + " (" + trigger.def().type().id() + ")";
                if (!(trigger.chance() >= 0 && trigger.chance() <= 1))
                    error("chance " + trigger.chance() + " is not between 0 and 1");
                if (!isStartType(trigger.def()))
                    error("unsupported start type: " + trigger.def().type().id());
                if (trigger.def() instanceof RequirementsTask) {
                    if (quest.requires().isEmpty() && quest.requiresAny().isEmpty() && quest.requiresChange().isEmpty())
                        error("starts when its requirements are met but has none: it would start for everybody at once (use join)");
                    if (trigger.chance() < 1)
                        warn("a requirements start is looked at again at every check: a chance below 1 only delays it");
                }
                trigger.def().validate(this);
            }
            part = "";
        }

        /** The task types that can start a quest. */
        private static boolean isStartType(Object def) {
            return def instanceof JoinTask || def instanceof TriggerTask || def instanceof KillTask
                    || def instanceof UseBlockTask || def instanceof LocationTask || def instanceof ItemTask
                    || def instanceof RequirementsTask || def instanceof PlaceTask || def instanceof AdvancementTask
                    || def instanceof StatTask;
        }

        private void checkDrops() {
            for (int i = 0; i < quest.drops().size(); i++) {
                QuestDrop drop = quest.drops().get(i);
                part = "drop " + i;
                if (!(drop.chance() >= 0 && drop.chance() <= 1))
                    error("chance " + drop.chance() + " is not between 0 and 1");
                ref(drop.entity());
                item(drop.item().id());
            }
            part = "";
        }

        private void checkTasks() {
            if (quest.tasks().isEmpty())
                error(quest.taskMode() == Quest.TaskMode.SEQUENCE
                        ? "is a sequence with no tasks" : "has no tasks: it could never be completed");
            if (quest.showAllTasks() && quest.taskMode() != Quest.TaskMode.SEQUENCE)
                warn("show_all_tasks only changes a sequence: the other quests show every task already");
            boolean delivers = false, toQuestGiver = false;   // a deliver task with its own giver needs none from the quest
            for (int i = 0; i < quest.tasks().size(); i++) {
                var def = quest.tasks().get(i).def();
                part = "task " + i + " (" + def.type().id() + ")";
                if (def.target() < 1)
                    error("has a target below 1");
                if (def instanceof RequirementsTask)
                    error("'requirements' is a start trigger, not a task: nothing would ever complete it");
                if (def instanceof TalkTask talk && Givers.inJournal(talk.giver()))
                    error("asks to talk to '" + talk.giver() + "', a giver of the journal: there is nobody to talk to");
                if (def instanceof DeliveryTask deliver) {
                    delivers = true;
                    toQuestGiver |= deliver.giver().isEmpty();
                }
                if (def instanceof ItemTask item && item.consume().isPresent() && quest.deliver().isEmpty())
                    warn("sets 'consume' but the quest has no 'deliver' field: the item is not handed over");
                if (def instanceof ItemTask item && item.usedUp()
                        && (quest.deliver().isPresent() || quest.taskMode() == Quest.TaskMode.ANY || i == quest.tasks().size() - 1))
                    warn("sets 'used_up' but no later task uses the items (or the quest is a delivery or 'any')");
                checkPooled(i);
                def.validate(this);
                quest.tasks().get(i).gives().ifPresent(g -> item(g.item().id()));
                quest.tasks().get(i).icon().ifPresent(icon -> item(icon.id()));
            }
            part = "";
            if (toQuestGiver && quest.giver().isEmpty())
                error("has a deliver task but no giver to deliver to (without an NPC, write \"giver\": \"journal\")");
            if (quest.deliver().isPresent() && !delivers)
                warn("sets 'deliver' but has no deliver task");
        }

        /** Shared (pooled) deliveries and their {@code per_colonist} scale. */
        private void checkPooled(int index) {
            Task task = quest.tasks().get(index);
            var def = task.def();
            if (task.pooled()) {
                if (!quest.together())
                    error("pooled requires a together quest");
                if (!(def instanceof DeliverTask || def instanceof ItemTask && quest.deliver().isPresent()))
                    error("pooled requires an item delivery task");
                if (!Delivery.consumes(quest, index))
                    error("pooled deliveries must consume items");
                // made_by_self is allowed: each player pours in only what his own hands made
                // the shared target grows with the colonists: a count written by hand would disagree with the counter
                if (task.perColonist() > 0 && task.title().filter(t -> !t.contains(dev.carb.frontierquests.api.text.Texts.COUNT)
                        && java.util.regex.Pattern.compile("(?<![\\w.])" + def.target() + "(?![\\w.])").matcher(t).find()).isPresent())
                    warn("title writes the count of a shared delivery by hand; use " + dev.carb.frontierquests.api.text.Texts.COUNT);
            }
            if (task.perColonistSetting().isPresent()
                    && (!task.pooled() || !Double.isFinite(task.perColonist()) || task.perColonist() < 0))
                error("per_colonist requires pooled and a finite nonnegative value");
        }

        /** Actions on accept and rewards. */
        private void checkActions() {
            for (int i = 0; i < quest.onAccept().size(); i++) {
                var def = quest.onAccept().get(i);
                part = "on_accept " + i + " (" + def.type().id() + ")";
                def.validate(this);
            }
            for (int i = 0; i < quest.rewards().size(); i++) {
                var def = quest.rewards().get(i);
                part = "reward " + i + " (" + def.type().id() + ")";
                def.validate(this);
            }
            if (!quest.poolRewards().isEmpty() && !PooledDelivery.has(quest))
                error("pool_rewards requires a pooled delivery task");
            for (var reward : quest.poolRewards()) {
                part = "pool_rewards";
                reward.validate(this);
            }
            part = "";
        }

        private void checkRepeat() {
            quest.repeat().ifPresent(repeat -> {
                if (repeat.reset().isEmpty() && repeat.cooldownTicks().isEmpty() && repeat.max().isEmpty())
                    warn("repeat sets no reset, cooldown or max: it can be repeated without end");
                if (quest.hasStart())
                    warn("is repeatable but is given by a start trigger, which gives a quest only once");
            });
        }

        private static final Pattern VARIANT_ID = Pattern.compile("[a-z0-9_]+");

        /** Description variants: an id fit for a translation key and given once, a description, a valid condition. */
        private void checkVariants() {
            Set<String> ids = new HashSet<>();
            for (int i = 0; i < quest.variants().size(); i++) {
                QuestVariant variant = quest.variants().get(i);
                part = "variant " + i + " (" + variant.id() + ")";
                if (!VARIANT_ID.matcher(variant.id()).matches())
                    error("id must be lower case letters, digits and _ (it is part of the translation key)");
                else if (!ids.add(variant.id()))
                    error("duplicate variant id");
                if (variant.description().isBlank())
                    error("has no description");
                variant.when().validate(this::error);
                checkWhenQuests(variant.when());
            }
            part = "";
        }

        /** The quests a variant's condition names must exist, also inside an {@code all}. */
        private void checkWhenQuests(QuestVariant.When when) {
            if (when instanceof QuestVariant.QuestDone done)
                quest(done.questId());
            else if (when instanceof QuestVariant.AllOf all)
                all.all().forEach(this::checkWhenQuests);
        }

        private static final Pattern MARKUP_ITEM = Pattern.compile("<item:([a-z0-9_.-]+:[a-z0-9_./-]+)");

        /** An {@code <item>} of the markup naming no item loses its icon (or shows as raw text without {@code |words}); tags are not bound yet at load: not checked. */
        private void checkMarkupItems() {
            List<String> texts = new ArrayList<>(List.of(quest.title(), quest.subtitle(), quest.description(), quest.hud(), quest.fact(), quest.hint()));
            quest.variants().forEach(v -> texts.add(v.description()));
            for (Task task : quest.tasks()) {
                task.title().ifPresent(texts::add);
                task.hud().ifPresent(texts::add);
            }
            for (String text : texts) {
                Matcher m = MARKUP_ITEM.matcher(text);
                while (m.find()) {
                    ResourceLocation id = ResourceLocation.tryParse(m.group(1));
                    if (id == null || !BuiltInRegistries.ITEM.containsKey(id))
                        warn("text names unknown item '" + m.group(1) + "' (shown without its icon)");
                }
            }
        }

        @Override
        public void error(String message) {
            issues.add(ValidationIssue.error(quest.id(), prefix() + message));
        }

        @Override
        public void warn(String message) {
            issues.add(ValidationIssue.warn(quest.id(), prefix() + message));
        }

        private String prefix() {
            return part.isEmpty() ? "" : part + ": ";
        }

        @Override
        public void ref(RegistryMatcher<?> matcher) {
            if (!matcher.exists())
                warn("unknown " + matcher.registry().location().getPath() + " '" + matcher + "'");
        }

        @Override
        public void item(ResourceLocation id) {
            if (!BuiltInRegistries.ITEM.containsKey(id))
                warn("unknown item '" + id + "'");
        }

        @Override
        public void quest(String id) {
            if (!byId.containsKey(id))
                error("points to unknown quest '" + id + "'");
        }

        @Override
        public void giver(String id) {
            if (knownGiver != null && !knownGiver.test(id))
                warn("unknown giver '" + id + "'");
        }
    }
}
