package dev.carb.frontierquests.api.quest;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.api.RewardDef;
import dev.carb.frontierquests.api.match.ItemSpec;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.api.task.QuestsTask;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.story.StoryIndex;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.Nullable;

/**
 * One quest, as written in {@code data/<ns>/frontier_quests/<line>.json}. Immutable.
 * <p>
 * {@code giverSpec} is the giver exactly as written (not set / explicit null / an id); {@code line} and
 * {@code giver} are filled in by the quest line that holds the quest (a quest without a giver of its own
 * takes the line's) and are not part of the JSON. Use {@link #giver()} and {@link #line()}.
 * {@code onAccept} are rewards given to the player who accepts (or is given) the quest, when it becomes ACTIVE; its items,
 * experience and loot tables once per run of the quest for each player (dropping it and taking it again gives them no more).
 * {@code together}: a shared quest: it goes ahead once every active player has taken it, and what is handed in counts for
 * all (a common delivery, or something the whole world waits for, like a restoration). The journal says it is done
 * all together.
 * {@code oneAtATime} ({@code one_at_a_time}): a quest of the town that one player does for everybody, one player at
 * a time. It is offered to every player; once one takes it, nobody else is offered it (nor has it waiting) until he
 * finishes or abandons it (a holder who is only offline keeps it). Deliveries and rewards are his alone. Done, it is
 * closed for everybody: a repeatable waits out its repeat from the last run of anyone, then is offered to all again; one
 * that does not repeat is never offered again. Its requirements and {@code excludes} count anybody's progress, as for a
 * {@code together} quest; the journal has no line for it. Not with {@code together}.
 * {@code event}: the quest is tied to a scheduled event of the world (the derby, the fair...) and must be taken before it:
 * its giver always offers it, outside the limit of one new main and one new side quest at a time.
 * {@code requiresAny}: requirements ({@code requires_any}, same syntax as {@code requires}) of which at least one must be met,
 * on top of {@code requires}: «this, and one of these». Empty means no such condition.
 * {@code excludes}: quests that close this one for a player once he has taken (or completed) any of them, for
 * alternative choices (sister quests list each other).
 * {@code variants}: other descriptions, each shown instead of the base one while its condition holds ({@link QuestVariant}).
 * {@code requiresChange}: town changes of the world ({@code requires_change}, ids such as {@code frontier:tunnel_no_2_stage_1})
 * that must all be placed ({@link dev.carb.frontierquests.api.TownChangeState}) before the quest is offered, on top of
 * {@code requires}: a quest done earns the change, which the mod that applies it may lay later (at sundown).
 * {@code acceptAt}: a block id ({@code accept_at}); the quest is then taken by using that block (the block's mod calls
 * {@link dev.carb.frontierquests.api.FrontierQuestsApi#acceptAt}) instead of from its giver's list, while its giver
 * still closes it, delivers and rewards (the day's parcels on the station agent's counter).
 * {@code showAllTasks} ({@code show_all_tasks}): a {@code sequence} quest whose journal shows every task from the start; by
 * default a sequence shows only the tasks reached, so that the next ones do not give away what the player is about to find
 * out. For lists in order with nothing to discover.
 * {@code fixed}: a quest the game hands over by itself, again at every new need: not offered,
 * silent, not abandonable, pinned for good ({@link PinMode}) until it closes.
 * {@code choiceLabel} ({@code choice_label}): for a quest of a {@link QuestChoice}, the short answer that takes it
 * ("" otherwise).
 * {@code markedMain}: the {@code main} field as written. The main road is {@link #main()}: with a whole story file the
 * file alone says it, and the field is refused by the validator.
 * {@code hidden}: an inner quest the player never sees: not offered, not in the journal nor on the HUD, no chat line
 * or toast; it comes from its
 * {@code start} and closes by its tasks.
 * {@code fact}: for a piece of a collection, the curiosity its keeper tells about it once it is on the shelf of the
 * Collections tab ("" when none; key {@code quest.<ns>.<id>.fact}).
 * {@code hint}: for a piece of a collection, where its keeper says to look for it, shown in the empty cell of the shelf while
 * the piece is missing.
 * The more precise steps are lines of the keeper's, asked about the piece (frontier's npc/Chatter#helpsWith).
 * {@code chapter}: for a quest outside the missions of the story, the id of the story chapter (story.json) before which
 * it is not offered to a player; for a quest
 * of the town ({@link #townQuest()}) the chapter reached by anybody counts. "" when the quest only follows its giver.
 * Quests already taken or done are never touched (StoryProgress#open only reads availability).
 * {@code find}: whether a quest with a {@code start} may stand among the finds of the journal; {@code "find": false}
 * for one that a character hands over after something happened.
 */
public record Quest(String id, String title, String subtitle, String description, List<QuestVariant> variants, String hud,
                    Optional<ItemSpec> icon,
                    Optional<Optional<String>> giverSpec, boolean markedMain, PinMode pin,
                    List<String> requires, RequiresMode requiresMode, List<String> requiresAny, List<String> excludes, boolean preview,
                    boolean together, boolean event, List<StartTrigger> start, List<QuestDrop> drops,
                    List<Task> tasks, TaskMode taskMode, boolean showAllTasks, List<RewardDef> onAccept, List<RewardDef> rewards, List<RewardDef> poolRewards,
                    Optional<Repeat> repeat, Optional<DeliverSpec> deliver, Optional<ResourceLocation> acceptAt,
                    List<ResourceLocation> requiresChange, String choiceLabel, boolean fixed, boolean hidden, boolean oneAtATime,
                    String fact, String hint, String chapter, boolean find, @Nullable ResourceLocation line, Optional<String> giver) {

    /** Resolves the shared deliveries of the tasks (see {@link Task#inQuest}): pooled by default in a together quest. */
    public Quest {
        List<Task> resolved = new ArrayList<>(tasks.size());
        for (Task task : tasks)
            resolved.add(task.inQuest(together, deliver));
        tasks = List.copyOf(resolved);
    }

    /**
     * Whether the quest belongs to the town rather than to one player ({@code together} or {@code one_at_a_time}): a
     * choice ({@code excludes}) made by anybody holds for everybody, and anybody's progress counts for its requirements
     * and its chapter. In a world where each player follows their own story ({@link
     * dev.carb.frontierquests.api.PlayMode#SEPARATE}) the requirements and the chapter of a {@code together} quest are the
     * player's own.
     */
    public boolean townQuest() {
        return together || oneAtATime;
    }

    /** How the tasks combine: all of them, any one, or one at a time in order. */
    public enum TaskMode implements StringRepresentable {
        ALL("all"), ANY("any"), SEQUENCE("sequence"),
        /** All the tasks in any order, the last one only after the others. */
        FINALE("finale");

        public static final Codec<TaskMode> CODEC = StringRepresentable.fromEnum(TaskMode::values);
        private final String id;

        TaskMode(String id) {
            this.id = id;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    /** How {@code requires} combine to offer the quest. */
    public enum RequiresMode implements StringRepresentable {
        ALL("all"), ANY("any");

        public static final Codec<RequiresMode> CODEC = StringRepresentable.fromEnum(RequiresMode::values);
        private final String id;

        RequiresMode(String id) {
            this.id = id;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    /** Whether an accepted quest is pinned to the HUD by itself. */
    public enum PinMode implements StringRepresentable {
        AUTO("auto"), NEVER("never");

        public static final Codec<PinMode> CODEC = StringRepresentable.fromEnum(PinMode::values);
        private final String id;

        PinMode(String id) {
            this.id = id;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    /** The JSON fields of a quest; anything else in the object is reported as a typo by the loader. */
    public static final Set<String> FIELDS = Set.of("id", "title", "subtitle", "description", "hud", "icon", "giver", "main",
            "pin", "requires", "requires_mode", "requires_any", "excludes", "preview", "together", "start", "drops", "tasks", "task_mode", "rewards",
            "repeat", "deliver", "on_accept", "variants", "accept_at", "event", "requires_change", "pool_rewards", "show_all_tasks", "choice_label", "fixed", "hidden",
            "one_at_a_time", "fact", "hint", "chapter", "find");

    // A record codec group holds 16 fields at most, a quest has more: three parts joined with mapPair.
    private record Head(String id, String title, String subtitle, String description, String hud, Optional<ItemSpec> icon,
                        Optional<Optional<String>> giver, boolean main, PinMode pin, List<String> requires,
                        RequiresMode requiresMode, List<String> requiresAny, List<String> excludes, boolean preview,
                        boolean together, boolean event) {
        /** {@code requires_any} written empty would close the quest for good: refused when the quest is read. */
        static final Codec<List<String>> REQUIRES_ANY_CODEC = Codec.STRING.listOf().validate(list -> list.isEmpty()
                ? DataResult.error(() -> "requires_any is empty: list at least one quest, or leave the field out")
                : DataResult.success(list));
        static final MapCodec<Head> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codecs.QUEST_ID_CODEC.fieldOf("id").forGetter(Head::id),
                Codec.STRING.fieldOf("title").forGetter(Head::title),
                Codec.STRING.optionalFieldOf("subtitle", "").forGetter(Head::subtitle),
                Codec.STRING.optionalFieldOf("description", "").forGetter(Head::description),
                Codec.STRING.optionalFieldOf("hud", "").forGetter(Head::hud),
                ItemSpec.CODEC.optionalFieldOf("icon").forGetter(Head::icon),
                Codecs.GIVER.forGetter(Head::giver),
                Codec.BOOL.optionalFieldOf("main", false).forGetter(Head::main),
                PinMode.CODEC.optionalFieldOf("pin", PinMode.AUTO).forGetter(Head::pin),
                Codec.STRING.listOf().optionalFieldOf("requires", List.of()).forGetter(Head::requires),
                RequiresMode.CODEC.optionalFieldOf("requires_mode", RequiresMode.ALL).forGetter(Head::requiresMode),
                REQUIRES_ANY_CODEC.optionalFieldOf("requires_any", List.of()).forGetter(Head::requiresAny),
                Codec.STRING.listOf().optionalFieldOf("excludes", List.of()).forGetter(Head::excludes),
                Codec.BOOL.optionalFieldOf("preview", false).forGetter(Head::preview),
                Codec.BOOL.optionalFieldOf("together", false).forGetter(Head::together),
                Codec.BOOL.optionalFieldOf("event", false).forGetter(Head::event)
        ).apply(i, Head::new));
    }

    private record Body(List<StartTrigger> start, List<QuestDrop> drops, List<Task> tasks,
                        TaskMode taskMode, List<RewardDef> onAccept, List<RewardDef> rewards, Optional<Repeat> repeat,
                        Optional<DeliverSpec> deliver, List<QuestVariant> variants, Optional<ResourceLocation> acceptAt,
                        List<ResourceLocation> requiresChange, List<RewardDef> poolRewards, boolean showAllTasks,
                        String choiceLabel, boolean fixed, boolean hidden) {
        static final MapCodec<Body> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                StartTrigger.CODEC.listOf().optionalFieldOf("start", List.of()).forGetter(Body::start),
                QuestDrop.CODEC.listOf().optionalFieldOf("drops", List.of()).forGetter(Body::drops),
                Task.CODEC.listOf().optionalFieldOf("tasks", List.of()).forGetter(Body::tasks),
                TaskMode.CODEC.optionalFieldOf("task_mode", TaskMode.ALL).forGetter(Body::taskMode),
                RewardDef.CODEC.listOf().optionalFieldOf("on_accept", List.of()).forGetter(Body::onAccept),
                RewardDef.CODEC.listOf().optionalFieldOf("rewards", List.of()).forGetter(Body::rewards),
                Repeat.CODEC.optionalFieldOf("repeat").forGetter(Body::repeat),
                DeliverSpec.CODEC.optionalFieldOf("deliver").forGetter(Body::deliver),
                QuestVariant.CODEC.listOf().optionalFieldOf("variants", List.of()).forGetter(Body::variants),
                ResourceLocation.CODEC.optionalFieldOf("accept_at").forGetter(Body::acceptAt),
                ResourceLocation.CODEC.listOf().optionalFieldOf("requires_change", List.of()).forGetter(Body::requiresChange),
                RewardDef.CODEC.listOf().optionalFieldOf("pool_rewards", List.of()).forGetter(Body::poolRewards),
                Codec.BOOL.optionalFieldOf("show_all_tasks", false).forGetter(Body::showAllTasks),
                Codec.STRING.optionalFieldOf("choice_label", "").forGetter(Body::choiceLabel),
                Codec.BOOL.optionalFieldOf("fixed", false).forGetter(Body::fixed),
                Codec.BOOL.optionalFieldOf("hidden", false).forGetter(Body::hidden)
        ).apply(i, Body::new));
    }

    private record Tail(boolean oneAtATime, String fact, String hint, String chapter, boolean find) {
        static final MapCodec<Tail> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.BOOL.optionalFieldOf("one_at_a_time", false).forGetter(Tail::oneAtATime),
                Codec.STRING.optionalFieldOf("fact", "").forGetter(Tail::fact),
                Codec.STRING.optionalFieldOf("hint", "").forGetter(Tail::hint),
                Codec.STRING.optionalFieldOf("chapter", "").forGetter(Tail::chapter),
                Codec.BOOL.optionalFieldOf("find", true).forGetter(Tail::find)
        ).apply(i, Tail::new));
    }

    /** The quest as written, not yet in a line ({@link #line()} is null until {@link #attach}). */
    public static final MapCodec<Quest> MAP_CODEC = Codec.mapPair(Codec.mapPair(Head.CODEC, Body.CODEC), Tail.CODEC).xmap(
            pair -> {
                Head h = pair.getFirst().getFirst();
                Body b = pair.getFirst().getSecond();
                Tail t = pair.getSecond();
                return new Quest(h.id, h.title, h.subtitle, h.description, b.variants, h.hud, h.icon, h.giver, h.main, h.pin, h.requires,
                        h.requiresMode, h.requiresAny, h.excludes, h.preview, h.together, h.event, b.start, b.drops, b.tasks, b.taskMode, b.showAllTasks, b.onAccept, b.rewards, b.poolRewards,
                        b.repeat, b.deliver, b.acceptAt, b.requiresChange, b.choiceLabel, b.fixed, b.hidden, t.oneAtATime, t.fact, t.hint, t.chapter, t.find, null, h.giver.flatMap(g -> g));
            },
            q -> Pair.of(Pair.of(
                    new Head(q.id, q.title, q.subtitle, q.description, q.hud, q.icon, q.giverSpec, q.markedMain, q.pin, q.requires,
                            q.requiresMode, q.requiresAny, q.excludes, q.preview, q.together, q.event),
                    new Body(q.start, q.drops, q.tasks, q.taskMode, q.onAccept, q.rewards, q.repeat, q.deliver, q.variants, q.acceptAt,
                            q.requiresChange, q.poolRewards, q.showAllTasks, q.choiceLabel, q.fixed, q.hidden)),
                    new Tail(q.oneAtATime, q.fact, q.hint, q.chapter, q.find)));

    public static final Codec<Quest> CODEC = MAP_CODEC.codec();

    /** This quest placed in a line: records the line and resolves the giver (its own, or the line's). */
    public Quest attach(ResourceLocation line, Optional<String> lineGiver) {
        return new Quest(id, title, subtitle, description, variants, hud, icon, giverSpec, markedMain, pin, requires, requiresMode, requiresAny, excludes, preview, together,
                event, start, drops, tasks, taskMode, showAllTasks, onAccept, rewards, poolRewards, repeat, deliver, acceptAt, requiresChange, choiceLabel, fixed, hidden, oneAtATime,
                fact, hint, chapter, find, line, giverSpec.orElse(lineGiver));
    }

    /** The quest line this quest belongs to. */
    public ResourceLocation line() {
        if (line == null)
            throw new IllegalStateException("Quest " + id + " is not in a quest line");
        return line;
    }

    /**
     * Whether the game hands this quest over by itself ({@code fixed}, {@code FrontierQuestsApi#give}), as many times as it
     * wants: never offered by a giver, no chat line or toast, no abandon, pinned to the top of the HUD for good until done.
     */
    public boolean fixed() {
        return fixed;
    }

    /**
     * Whether the quest is on the main road of the story (the yellow road, not abandoned, gold in the journal). With a
     * whole story file ({@code frontier_story}, not {@code partial}) the file alone says it: a quest of a chapter, that is
     * a goal or an include of a mission or a quest they ask for. Without a story, or with one still written in
     * blocks, the {@code main} field of the JSON.
     */
    public boolean main() {
        StoryIndex index = Quests.book().story();
        if (index.chapterCount() == 0 || index.story().partial())
            return markedMain;
        return index.chapterOf(id) != Story.NO_CHAPTER;
    }

    /** Whether the player never sees this quest ({@code hidden}): an inner step other quests and the code read. */
    public boolean hidden() {
        return hidden;
    }

    /** Whether events give this quest, already accepted ({@code start}). */
    public boolean hasStart() {
        return !start.isEmpty();
    }

    /** Whether the quest is taken by using a block ({@code accept_at}) rather than from its giver's list. */
    public boolean acceptedAtBlock() {
        return acceptAt.isPresent();
    }

    public boolean isRepeatable() {
        return repeat.isPresent();
    }

    /** The path of the line that holds the collections (gems, shells, photographs...): {@code frontier:collections}. */
    public static final String COLLECTIONS_LINE = "collections";
    public static final String GUIDE_LINE = "guide";

    /**
     * Whether the quest is part of the guide (its line is {@link #GUIDE_LINE}): the quests that explain the game, which
     * the journal keeps first, under Information, in the order of the file, also once read.
     */
    public boolean guide() {
        return line != null && GUIDE_LINE.equals(line.getPath());
    }

    /**
     * Whether the quest is part of a collection (its line is {@link #COLLECTIONS_LINE}): the journal keeps these in a
     * part of their own, they are not counted among the quests under way, and an NPC offers them without limit.
     */
    public boolean collection() {
        return line != null && COLLECTIONS_LINE.equals(line.getPath());
    }

    /** {@code requires} followed by {@code requires_any}: every requirement written, whatever the mode. */
    public List<String> allRequirements() {
        if (requiresAny.isEmpty())
            return requires;
        List<String> all = new ArrayList<>(requires);
        all.addAll(requiresAny);
        return all;
    }

    /**
     * The quests this one waits for: its requirements and the quests its {@code quests} tasks ask for. A requirement
     * that only needs the quest to be taken ({@code @active}) is no wait for it to finish, so it is not listed.
     */
    public List<String> dependencies() {
        List<String> ids = new ArrayList<>();
        for (String requirement : allRequirements()) {
            try {
                Requirement parsed = Requirement.parse(requirement);
                if (!parsed.taken() && !ids.contains(parsed.questId()))
                    ids.add(parsed.questId());
            } catch (IllegalArgumentException ignored) {
                // The validator reports malformed requirements.
            }
        }
        for (Task task : tasks)
            if (task.def() instanceof QuestsTask quests)
                for (String value : quests.quests()) {
                    Requirement entry = QuestsTask.entry(value);   // a quest only taken (@active) is no dependency, as in requires
                    if (entry != null && !entry.taken() && !ids.contains(entry.questId()))
                        ids.add(entry.questId());
                }
        return ids;
    }
}
