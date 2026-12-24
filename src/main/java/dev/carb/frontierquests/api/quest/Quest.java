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

public record Quest(String id, String title, String subtitle, String description, List<QuestVariant> variants, String hud,
                    Optional<ItemSpec> icon,
                    Optional<Optional<String>> giverSpec, boolean markedMain, PinMode pin,
                    List<String> requires, RequiresMode requiresMode, List<String> requiresAny, List<String> excludes, boolean preview,
                    boolean together, boolean event, List<StartTrigger> start, List<QuestDrop> drops,
                    List<Task> tasks, TaskMode taskMode, boolean showAllTasks, List<RewardDef> onAccept, List<RewardDef> rewards, List<RewardDef> poolRewards,
                    Optional<Repeat> repeat, Optional<DeliverSpec> deliver, Optional<ResourceLocation> acceptAt,
                    List<ResourceLocation> requiresChange, String choiceLabel, boolean fixed, boolean hidden, boolean oneAtATime,
                    String fact, String hint, String chapter, boolean find, @Nullable ResourceLocation line, Optional<String> giver) {
    public Quest {
        List<Task> resolved = new ArrayList<>(tasks.size());
        for (Task task : tasks)
            resolved.add(task.inQuest(together, deliver));
        tasks = List.copyOf(resolved);
    }

    public boolean townQuest() {
        return together || oneAtATime;
    }

    public enum TaskMode implements StringRepresentable {
        ALL("all"), ANY("any"), SEQUENCE("sequence"),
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

    public static final Set<String> FIELDS = Set.of("id", "title", "subtitle", "description", "hud", "icon", "giver", "main",
            "pin", "requires", "requires_mode", "requires_any", "excludes", "preview", "together", "start", "drops", "tasks", "task_mode", "rewards",
            "repeat", "deliver", "on_accept", "variants", "accept_at", "event", "requires_change", "pool_rewards", "show_all_tasks", "choice_label", "fixed", "hidden",
            "one_at_a_time", "fact", "hint", "chapter", "find");

    private record Head(String id, String title, String subtitle, String description, String hud, Optional<ItemSpec> icon,
                        Optional<Optional<String>> giver, boolean main, PinMode pin, List<String> requires,
                        RequiresMode requiresMode, List<String> requiresAny, List<String> excludes, boolean preview,
                        boolean together, boolean event) {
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

    public Quest attach(ResourceLocation line, Optional<String> lineGiver) {
        return new Quest(id, title, subtitle, description, variants, hud, icon, giverSpec, markedMain, pin, requires, requiresMode, requiresAny, excludes, preview, together,
                event, start, drops, tasks, taskMode, showAllTasks, onAccept, rewards, poolRewards, repeat, deliver, acceptAt, requiresChange, choiceLabel, fixed, hidden, oneAtATime,
                fact, hint, chapter, find, line, giverSpec.orElse(lineGiver));
    }

    public ResourceLocation line() {
        if (line == null)
            throw new IllegalStateException("Quest " + id + " is not in a quest line");
        return line;
    }

    public boolean fixed() {
        return fixed;
    }

    public boolean main() {
        StoryIndex index = Quests.book().story();
        if (index.chapterCount() == 0 || index.story().partial())
            return markedMain;
        return index.chapterOf(id) != Story.NO_CHAPTER;
    }

    public boolean hidden() {
        return hidden;
    }

    public boolean hasStart() {
        return !start.isEmpty();
    }

    public boolean acceptedAtBlock() {
        return acceptAt.isPresent();
    }

    public boolean isRepeatable() {
        return repeat.isPresent();
    }

    public static final String COLLECTIONS_LINE = "collections";
    public static final String GUIDE_LINE = "guide";

    public boolean guide() {
        return line != null && GUIDE_LINE.equals(line.getPath());
    }

    public boolean collection() {
        return line != null && COLLECTIONS_LINE.equals(line.getPath());
    }

    public List<String> allRequirements() {
        if (requiresAny.isEmpty())
            return requires;
        List<String> all = new ArrayList<>(requires);
        all.addAll(requiresAny);
        return all;
    }

    public List<String> dependencies() {
        List<String> ids = new ArrayList<>();
        for (String requirement : allRequirements()) {
            try {
                Requirement parsed = Requirement.parse(requirement);
                if (!parsed.taken() && !ids.contains(parsed.questId()))
                    ids.add(parsed.questId());
            } catch (IllegalArgumentException ignored) {
            }
        }
        for (Task task : tasks)
            if (task.def() instanceof QuestsTask quests)
                for (String value : quests.quests()) {
                    Requirement entry = QuestsTask.entry(value);
                    if (entry != null && !entry.taken() && !ids.contains(entry.questId()))
                        ids.add(entry.questId());
                }
        return ids;
    }
}
