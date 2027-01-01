package dev.carb.frontierquests.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.ConditionDef;
import dev.carb.frontierquests.api.QuestRegistries;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.TypeRegistry;
import dev.carb.frontierquests.condition.TagCondition;
import dev.carb.frontierquests.api.match.Area;
import dev.carb.frontierquests.api.match.ItemMatcher;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.api.quest.QuestLine;
import dev.carb.frontierquests.quest.QuestLoader;
import dev.carb.frontierquests.quest.QuestText;
import dev.carb.frontierquests.quest.QuestValidator;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.api.quest.ValidationReport;
import dev.carb.frontierquests.api.reward.ItemReward;
import dev.carb.frontierquests.api.task.EntityAtTask;
import dev.carb.frontierquests.api.task.JoinTask;
import dev.carb.frontierquests.api.task.KillTask;
import dev.carb.frontierquests.api.task.LocationTask;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The quest data model: the test datapack in src/gametest/resources/data/frontier_quests/frontier_quests/
 * (test_farmer, test_world: good; test_zbad, test_garbage, test_notobject: deliberately broken).
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class QuestDataGameTests {
    private static Quest quest(GameTestHelper helper, String id) {
        Quest quest = Quests.book().quest(id);
        if (quest == null)
            throw new GameTestAssertException("quest " + id + " did not load");
        return quest;
    }

    private static DynamicOps<JsonElement> ops(GameTestHelper helper) {
        return RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess());
    }

    private static void assertIssue(GameTestHelper helper, ValidationReport report, String where, String message) {
        helper.assertTrue(report.has(where, message), "expected an issue about '" + where + "' containing '" + message
                + "', report:\n" + String.join("\n", report.issues().stream().map(Object::toString).toList()));
    }

    /** The good lines load whole, the broken ones lose only what is broken. */
    @GameTest(template = "empty")
    public static void bookLoadsTestQuests(GameTestHelper helper) {
        QuestBook book = Quests.book();
        for (String line : List.of("test_farmer", "test_world", "test_zbad", "test_states"))
            helper.assertTrue(book.line(FrontierQuests.id(line)) != null, "line " + line + " loaded");
        helper.assertTrue(book.line(FrontierQuests.id("test_garbage")) == null, "a line without title is skipped");
        helper.assertTrue(book.line(FrontierQuests.id("test_notobject")) == null, "a file that is not an object is skipped");
        helper.assertValueEqual(book.line(FrontierQuests.id("test_farmer")).quests().size(), 6, "quests in test_farmer");
        helper.assertValueEqual(book.line(FrontierQuests.id("test_world")).quests().size(), 6, "quests in test_world");
        for (String id : List.of("test_zbad/ok_one", "test_zbad/cycle_a", "test_zbad/dangling", "test_zbad/orphan",
                "test_world/summary", "test_farmer/lore_note"))
            quest(helper, id);
        for (String id : List.of("test_zbad/bad_task", "test_garbage/lost", "Test Broken/Bad Id"))
            helper.assertTrue(book.quest(id) == null, id + " should have been skipped");
        // every quest of the test files of this folder: adding one there changes this number
        helper.assertValueEqual(book.lines().stream().filter(line -> line.id().getNamespace().equals(FrontierQuests.MODID))
                .mapToInt(line -> line.quests().size()).sum(), 414, "quests in the book, test fixtures included");
        helper.succeed();
    }

    /** Quests take the line's giver, unless they set their own, and an explicit null means nobody. */
    @GameTest(template = "empty")
    public static void giversAreInherited(GameTestHelper helper) {
        helper.assertValueEqual(quest(helper, "test_farmer/seed_hunting").giver(), Optional.of("test_farmer_npc"), "inherited giver");
        helper.assertTrue(quest(helper, "test_farmer/lore_note").giver().isEmpty(), "null = no giver");
        helper.assertTrue(quest(helper, "test_farmer/lore_note").giverSpec().equals(Optional.of(Optional.empty())),
                "the explicit null is remembered");
        helper.assertTrue(quest(helper, "test_farmer/seed_hunting").giverSpec().isEmpty(), "unset is remembered");
        helper.assertTrue(quest(helper, "test_world/drifters_letter").giver().isEmpty(), "no giver in a line without one");
        helper.assertValueEqual(quest(helper, "test_world/far_signal").giver(), Optional.of("test_conductor"), "own giver");
        helper.assertValueEqual(quest(helper, "test_zbad/ok_one").giver(), Optional.of("test_zbad_npc"), "line giver");
        helper.assertValueEqual(quest(helper, "test_zbad/ok_one").line(), FrontierQuests.id("test_zbad"), "line of a quest");
        helper.succeed();
    }

    /** Defaults and the less obvious fields. */
    @GameTest(template = "empty")
    public static void fieldsAndDefaults(GameTestHelper helper) {
        Quest seeds = quest(helper, "test_farmer/seed_hunting");
        helper.assertTrue(seeds.main() && seeds.taskMode() == Quest.TaskMode.ALL
                && seeds.pin() == Quest.PinMode.AUTO && !seeds.preview() && seeds.repeat().isEmpty(), "defaults");
        helper.assertTrue(seeds.deliver().orElseThrow().consume(), "deliver consume");
        helper.assertTrue(seeds.icon().orElseThrow().id().equals(ResourceLocation.withDefaultNamespace("wheat_seeds")),
                "icon given as a plain id");

        Quest weeds = quest(helper, "test_farmer/weeds");
        helper.assertTrue(weeds.requiresMode() == Quest.RequiresMode.ANY && weeds.preview() && weeds.pin() == Quest.PinMode.NEVER
                && weeds.requires().size() == 2, "requires/preview/pin");
        helper.assertTrue(weeds.together() && !seeds.together(), "together, false by default");
        helper.assertTrue(seeds.requiresAny().isEmpty(), "requires_any, empty by default");
        Quest brew = quest(helper, "test_requires_any/brew");
        helper.assertValueEqual(brew.requires(), List.of("test_requires_any/field"), "requires next to requires_any");
        helper.assertValueEqual(brew.requiresAny(), List.of("test_requires_any/keys", "test_requires_any/cheese"), "requires_any");
        helper.assertValueEqual(brew.dependencies(), List.of("test_requires_any/field", "test_requires_any/keys",
                "test_requires_any/cheese"), "requires_any quests are dependencies");
        helper.assertTrue(Quests.book().dependents("test_requires_any/cheese").contains(brew), "requires_any makes a dependent");

        helper.assertTrue(quest(helper, "test_farmer/daily_chore").repeat().orElseThrow().daily(), "daily repeat");
        helper.assertTrue(quest(helper, "test_farmer/daily_chore").taskMode() == Quest.TaskMode.ANY, "task mode any");
        var cooldown = quest(helper, "test_world/torn_map").repeat().orElseThrow();
        helper.assertValueEqual(cooldown.cooldownTicks().orElseThrow(), 72000L, "3d in ticks");
        helper.assertValueEqual(cooldown.max().orElseThrow(), 5, "max");
        helper.assertValueEqual(quest(helper, "test_world/builder").repeat().orElseThrow().cooldownTicks().orElseThrow(), 6000L, "6h in ticks");

        Quest letter = quest(helper, "test_world/drifters_letter");
        helper.assertTrue(letter.hasStart(), "quest with a start trigger");
        helper.assertValueEqual(letter.start().get(0).chance(), 0.002, "start chance");
        helper.assertTrue(letter.start().get(0).def() instanceof KillTask, "start is a kill task");
        helper.assertValueEqual(quest(helper, "test_farmer/lore_note").start().get(0).chance(), 1.0, "default chance");
        helper.assertTrue(quest(helper, "test_farmer/lore_note").start().get(0).def() instanceof JoinTask, "join start");

        LocationTask location = (LocationTask) letter.tasks().get(0).def();
        helper.assertTrue(location.radius() == 3 && location.dimension().location().toString().equals("minecraft:overworld")
                && location.pos().equals(new BlockPos(-412, 74, 630)), "location defaults");

        EntityAtTask train = (EntityAtTask) quest(helper, "test_world/train_arrival").tasks().get(0).def();
        helper.assertTrue(train.area().min().equals(new BlockPos(18, 69, -30)) && train.area().max().equals(new BlockPos(63, 75, -22)),
                "from/to are normalized");
        helper.assertValueEqual(train.conditions().size(), 2, "conditions");
        helper.assertTrue(train.conditions().get(1) instanceof TagCondition t && t.tag().equals("rider"), "namespaced condition id");
        EntityAtTask boat = (EntityAtTask) quest(helper, "test_world/train_arrival").tasks().get(1).def();
        helper.assertTrue(boat.area().equals(Area.around(new BlockPos(0, 64, 0), 5)), "pos + radius");
        helper.assertTrue(quest(helper, "test_world/train_arrival").tasks().get(1).title().isPresent(), "custom task title");

        Quest torn = quest(helper, "test_world/torn_map");
        helper.assertValueEqual(torn.drops().size(), 2, "drops");
        helper.assertTrue(torn.drops().get(0).entity().isTag() && torn.drops().get(0).count() == 1, "drop tag, default count");
        helper.assertValueEqual(torn.drops().get(1).count(), 2, "drop count");

        ItemReward pay = (ItemReward) quest(helper, "test_farmer/break_ground").rewards().get(0);
        ItemStack stack = pay.item().toStack(pay.count());
        helper.assertTrue(stack.is(Items.PAPER) && stack.has(DataComponents.CUSTOM_MODEL_DATA), "reward item with components");
        helper.succeed();
    }

    /** Reverse dependencies, giver groups and the start/drops lists. */
    @GameTest(template = "empty")
    public static void bookIndices(GameTestHelper helper) {
        QuestBook book = Quests.book();
        Set<String> dependents = new HashSet<>();
        book.dependents("test_farmer/seed_hunting").forEach(q -> dependents.add(q.id()));
        helper.assertTrue(dependents.equals(Set.of("test_farmer/break_ground", "test_farmer/weeds")), "dependents: " + dependents);
        Set<String> watchers = new HashSet<>();
        book.watchers("test_farmer/seed_hunting").forEach(q -> watchers.add(q.id()));
        helper.assertTrue(watchers.equals(Set.of("test_world/summary")), "watchers: " + watchers);
        helper.assertValueEqual(book.byGiver("test_conductor").size(), 5, "quests of test_conductor");
        helper.assertTrue(book.givers().contains("test_farmer_npc"), "givers");
        Set<String> starts = new HashSet<>();
        book.withStart().forEach(q -> starts.add(q.id()));
        helper.assertTrue(starts.containsAll(Set.of("test_farmer/lore_note", "test_world/drifters_letter")), "withStart: " + starts);
        helper.assertTrue(book.withDrops().stream().map(Quest::id).toList().contains("test_world/torn_map"), "withDrops");
        helper.assertTrue(book.quest("test_farmer/seed_hunting").dependencies().isEmpty(), "no dependencies");
        helper.assertValueEqual(book.quest("test_zbad/cycle_c").dependencies(), List.of("test_zbad/cycle_a"), "dependencies through a quests task");
        helper.succeed();
    }

    /** Encoding a line and decoding it again gives the same line; so does encoding that once more. */
    @GameTest(template = "empty")
    public static void codecRoundTrip(GameTestHelper helper) {
        DynamicOps<JsonElement> ops = ops(helper);
        for (String name : List.of("test_farmer", "test_world")) {
            ResourceLocation id = FrontierQuests.id(name);
            QuestLine line = Quests.book().line(id);
            var codec = QuestLine.codec(id);
            JsonElement json = codec.encodeStart(ops, line).getOrThrow(GameTestAssertException::new);
            QuestLine again = codec.parse(ops, json).getOrThrow(GameTestAssertException::new);
            helper.assertTrue(line.equals(again), name + " changed in a round trip");
            helper.assertTrue(codec.encodeStart(ops, again).getOrThrow(GameTestAssertException::new).equals(json), name + " JSON is not stable");
        }
        // the null giver survives a trip through JSON text
        QuestLine farmer = Quests.book().line(FrontierQuests.id("test_farmer"));
        JsonElement json = QuestLine.codec(farmer.id()).encodeStart(ops, farmer).getOrThrow(GameTestAssertException::new);
        JsonElement text = JsonParser.parseString(json.toString());
        helper.assertTrue(text.getAsJsonObject().get("quests").getAsJsonArray().asList().stream()
                .anyMatch(q -> q.getAsJsonObject().has("giver") && q.getAsJsonObject().get("giver").isJsonNull()), "explicit null giver is written");
        helper.succeed();
    }

    /** Every registered task, reward and condition type appears in the test data. */
    @GameTest(template = "empty")
    public static void everyTypeIsCovered(GameTestHelper helper) {
        Set<ResourceLocation> tasks = new HashSet<>();
        Set<ResourceLocation> rewards = new HashSet<>();
        Set<ResourceLocation> conditions = new HashSet<>();
        for (Quest q : Quests.book().quests()) {
            q.start().forEach(s -> tasks.add(s.def().type().id()));
            q.tasks().forEach(t -> {
                tasks.add(t.def().type().id());
                if (t.def() instanceof EntityAtTask e)
                    e.conditions().forEach(c -> conditions.add(c.type().id()));
            });
            q.rewards().forEach(r -> rewards.add(r.type().id()));
        }
        QuestRegistries.TASKS.all().forEach(t -> helper.assertTrue(tasks.contains(t.id()), "test data has no task of type " + t.id()));
        QuestRegistries.REWARDS.all().forEach(t -> helper.assertTrue(rewards.contains(t.id()), "test data has no reward of type " + t.id()));
        QuestRegistries.CONDITIONS.all().forEach(t -> helper.assertTrue(conditions.contains(t.id()), "test data has no condition of type " + t.id()));
        helper.assertValueEqual(QuestRegistries.TASKS.all().size(), 26, "task types");   // 21 with requirements (a start only), 26 with biome, structure, dimension, advancement and stat
        helper.assertValueEqual(QuestRegistries.REWARDS.all().size(), 7, "reward types");
        helper.succeed();
    }

    /** The validator finds what is wrong, names the quest, and the good quests have no issue. */
    @GameTest(template = "empty")
    public static void validatorFindsProblems(GameTestHelper helper) {
        ValidationReport report = Quests.book().report();
        assertIssue(helper, report, "test_zbad/cycle_a", "dependency cycle: test_zbad/cycle_a -> test_zbad/cycle_b -> test_zbad/cycle_c -> test_zbad/cycle_a");
        assertIssue(helper, report, "test_zbad/dangling", "requires unknown quest 'test_zbad/nope'");
        assertIssue(helper, report, "test_zbad/bad_excludes", "excludes itself");
        assertIssue(helper, report, "test_zbad/bad_excludes", "excludes unknown quest 'test_zbad/nope'");
        assertIssue(helper, report, "test_zbad/bad_excludes", "excludes 'test_zbad/ok_one', which it requires: nobody could ever get it");
        assertIssue(helper, report, "test_zbad/watcher", "points to unknown quest 'test_zbad/missing'");
        assertIssue(helper, report, "test_zbad/bad_chance", "chance 1.5 is not between 0 and 1");
        assertIssue(helper, report, "test_zbad/bad_chance", "chance -0.1 is not between 0 and 1");
        assertIssue(helper, report, "test_zbad/empty_tasks", "has no tasks");
        assertIssue(helper, report, "test_zbad/empty_sequence", "sequence with no tasks");
        assertIssue(helper, report, "test_zbad/orphan", "no giver and no start trigger");
        assertIssue(helper, report, "test_zbad/ghost_item", "unknown item 'test_zbad:ghost'");
        assertIssue(helper, report, "test_zbad/ghost_item", "unknown item 'test_zbad:ghost_reward'");
        assertIssue(helper, report, "test_zbad/typo", "unknown field 'requirs'");
        assertIssue(helper, report, "test_farmer/seed_hunting", "duplicate quest id");
        assertIssue(helper, report, "test_zbad.json quests[6] (test_zbad/bad_task)", "Unknown task type 'frontier_quests:no_such_task'");
        assertIssue(helper, report, "test_zbad.json quests[15] (Test Broken/Bad Id)", "Not a valid quest id");
        assertIssue(helper, report, "test_zbad/any_bad", "requires_any itself");
        assertIssue(helper, report, "test_zbad/any_bad", "requires_any unknown quest 'test_zbad/nope'");
        assertIssue(helper, report, "test_zbad/any_bad", "requires_any unknown task 'test_zbad/ok_one#3'");
        assertIssue(helper, report, "test_zbad/any_excluded", "excludes every quest of its requires_any");
        assertIssue(helper, report, "test_zbad/any_single", "requires_any names a single quest");
        assertIssue(helper, report, "test_zbad/any_single", "requires_any repeats 'test_zbad/ok_one'");
        assertIssue(helper, report, "test_zbad.json quests[19] (test_zbad/any_empty)", "requires_any is empty");
        helper.assertTrue(report.has("test_zbad/any_cycle_a", "dependency cycle") || report.has("test_zbad/any_cycle_b", "dependency cycle"),
                "a cycle through requires_any is a cycle too");
        assertIssue(helper, report, "test_garbage.json", "line skipped");
        assertIssue(helper, report, "test_notobject.json", "must contain a JSON object");
        // the lines written properly have nothing to report, except the duplicate that points at them (and the givers
        // that another test registers for good, which a rebuilt book then does not know)
        for (ValidationIssue issue : report.issues())
            if ((issue.where().startsWith("test_world/") || issue.where().startsWith("test_farmer/"))
                    && !issue.message().startsWith("duplicate") && !issue.message().contains("unknown giver"))
                throw new GameTestAssertException("unexpected issue in good data: " + issue);
        helper.assertTrue(!report.errors().isEmpty() && !report.warnings().isEmpty(), "errors and warnings are told apart");
        helper.succeed();
    }

    /** A broken quest is skipped without losing the quests next to it. */
    @GameTest(template = "empty")
    public static void brokenQuestDoesNotLoseTheRest(GameTestHelper helper) {
        List<ValidationIssue> issues = new ArrayList<>();
        JsonElement json = JsonParser.parseString("""
                { "title": "T", "giver": "g", "quests": [
                  { "id": "x/one", "title": "One", "tasks": [ { "type": "checkmark" } ] },
                  { "id": "x/two", "title": "Two", "tasks": [ { "type": "kill", "entity": "minecraft:zombie", "count": 0 } ] },
                  { "id": "x/three", "title": "Three", "tasks": [ { "type": "item" } ] },
                  { "id": "x/four", "title": "Four", "task_mode": "everyone" },
                  { "id": "x/five", "title": "Five", "repeat": { "cooldown": "soon" } },
                  { "id": "x/six", "title": "Six", "tasks": [ { "type": "checkmark" } ] } ] }
                """);
        QuestLine line = QuestLoader.parseLine(ResourceLocation.parse("test:x"), json, ops(helper), issues).orElseThrow();
        helper.assertValueEqual(line.quests().stream().map(Quest::id).toList(), List.of("x/one", "x/six"), "surviving quests");
        helper.assertValueEqual(issues.size(), 4, "one issue per broken quest: " + issues);
        helper.assertTrue(issues.get(0).where().contains("quests[1] (x/two)"), "position in the message: " + issues.get(0));
        helper.succeed();
    }

    /** Keys are quest.&lt;ns&gt;.&lt;line&gt;.&lt;quest&gt;.&lt;field&gt;, the English is the fallback. */
    @GameTest(template = "empty")
    public static void translationKeys(GameTestHelper helper) {
        Quest quest = quest(helper, "test_farmer/seed_hunting");
        helper.assertValueEqual(QuestText.titleKey(quest), "quest.frontier_quests.test_farmer.seed_hunting.title", "title key");
        helper.assertValueEqual(QuestText.subtitleKey(quest), "quest.frontier_quests.test_farmer.seed_hunting.subtitle", "subtitle key");
        helper.assertValueEqual(QuestText.descriptionKey(quest), "quest.frontier_quests.test_farmer.seed_hunting.description", "description key");
        helper.assertValueEqual(QuestText.taskKey(quest, 2), "quest.frontier_quests.test_farmer.seed_hunting.task.2", "task key");
        helper.assertValueEqual(QuestText.base(ResourceLocation.parse("frontier:a/b"), "c/d"), "quest.frontier.c.d", "slashes become dots");
        helper.assertValueEqual(QuestText.title(quest).getString(), "Seed Hunting", "fallback is the English");
        helper.assertTrue(QuestText.description(quest).getString().endsWith("Bring 100% of them."), "a percent sign survives: " + QuestText.description(quest).getString());
        helper.assertTrue(QuestText.description(quest).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                && tc.getKey().equals(QuestText.descriptionKey(quest)) && tc.getFallback() != null, "translatable with a fallback");
        helper.assertTrue(QuestText.task(quest, 0).isEmpty(), "no custom title, no task text");
        Quest titled = quest(helper, "test_farmer/break_ground");
        helper.assertValueEqual(QuestText.task(titled, 0).orElseThrow().getString(), "Two signed receipts", "custom task title");
        helper.assertTrue(QuestText.task(titled, 1).isEmpty(), "second task has no title");
        helper.assertValueEqual(QuestText.lineTitle(Quests.book().line(FrontierQuests.id("test_farmer"))).getString(), "Test Farmer", "line title");
        helper.succeed();
    }

    /** Item matchers: plain item, tag, and an item with components. */
    @GameTest(template = "empty")
    public static void itemMatchers(GameTestHelper helper) {
        DynamicOps<JsonElement> ops = ops(helper);
        ItemMatcher plain = ItemMatcher.CODEC.parse(ops, JsonParser.parseString("\"minecraft:paper\"")).getOrThrow(GameTestAssertException::new);
        ItemMatcher tag = ItemMatcher.CODEC.parse(ops, JsonParser.parseString("\"#minecraft:planks\"")).getOrThrow(GameTestAssertException::new);
        ItemMatcher named = ItemMatcher.CODEC.parse(ops, JsonParser.parseString(
                "{\"id\": \"minecraft:paper\", \"components\": {\"minecraft:custom_model_data\": 7}}")).getOrThrow(GameTestAssertException::new);
        ItemStack paper = new ItemStack(Items.PAPER);
        ItemStack receipt = new ItemStack(Items.PAPER);
        receipt.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(7));
        ItemStack other = new ItemStack(Items.PAPER);
        other.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(8));
        helper.assertTrue(plain.matches(paper) && plain.matches(receipt), "plain item matches any components");
        helper.assertTrue(!plain.matches(new ItemStack(Items.STICK)) && !plain.matches(ItemStack.EMPTY), "plain item rejects others");
        helper.assertTrue(tag.matches(new ItemStack(Items.OAK_PLANKS)) && !tag.matches(paper), "tag");
        helper.assertTrue(named.matches(receipt) && !named.matches(paper) && !named.matches(other), "components");
        helper.assertValueEqual(ItemMatcher.CODEC.encodeStart(ops, plain).getOrThrow(GameTestAssertException::new), JsonParser.parseString("\"minecraft:paper\""), "plain written as a string");
        helper.assertTrue(ItemMatcher.CODEC.parse(ops, JsonParser.parseString("\"minecraft:paper\"")).getOrThrow(GameTestAssertException::new).equals(plain), "equality");
        helper.assertTrue(ItemMatcher.CODEC.parse(ops, JsonParser.parseString("\"not an id!\"")).isError(), "bad id");
        helper.succeed();
    }

    /** Type registries: ids, short names, duplicates and freezing; and the real ones are frozen once the game has loaded. */
    @GameTest(template = "empty")
    public static void typeRegistries(GameTestHelper helper) {
        helper.assertTrue(QuestRegistries.TASKS.isFrozen() && QuestRegistries.REWARDS.isFrozen() && QuestRegistries.CONDITIONS.isFrozen(),
                "registries are frozen after loading");
        try {
            QuestRegistries.TASKS.register(JoinTask.TYPE);
            throw new GameTestAssertException("registering after freezing should fail");
        } catch (IllegalStateException expected) {
            // too late
        }

        TypeRegistry<TaskType<?>> own = new TypeRegistry<>("task", "mymod", TaskType::id);
        own.register(JoinTask.TYPE);
        try {
            own.register(JoinTask.TYPE);
            throw new GameTestAssertException("a duplicate should fail");
        } catch (IllegalStateException expected) {
            // duplicate
        }
        DynamicOps<JsonElement> ops = JsonOps.INSTANCE;
        helper.assertTrue(own.codec().parse(ops, JsonParser.parseString("\"frontier_quests:join\"")).isSuccess(), "full id");
        helper.assertTrue(own.codec().parse(ops, JsonParser.parseString("\"join\"")).isError(), "short names mean the registry's own namespace");
        helper.assertTrue(own.codec().parse(ops, JsonParser.parseString("\"nope\"")).error().orElseThrow().message().contains("Unknown task type 'mymod:nope'"), "unknown type message");
        helper.assertValueEqual(QuestRegistries.TASKS.codec().encodeStart(ops, JoinTask.TYPE).getOrThrow(GameTestAssertException::new),
                JsonParser.parseString("\"join\""), "own ids are written short");
        helper.assertValueEqual(QuestRegistries.CONDITIONS.codec().encodeStart(ops, TagCondition.TYPE).getOrThrow(GameTestAssertException::new),
                JsonParser.parseString("\"tag\""), "condition id");
        ConditionDef condition = ConditionDef.CODEC.parse(ops, JsonParser.parseString("{\"type\": \"tag\", \"tag\": \"x\"}")).getOrThrow(GameTestAssertException::new);
        var entity = EntityType.PIG.create(helper.getLevel());
        helper.assertTrue(!condition.test(entity), "no tag");
        entity.addTag("x");
        helper.assertTrue(condition.test(entity), "tag set");
        helper.succeed();
    }

    /** {@code days} and {@code hours} of a location task: Sunday morning only. Day 0 is a Monday, day time 0 is 6:00. */
    @GameTest(template = "empty")
    public static void locationDaysAndHours(GameTestHelper helper) {
        var ops = ops(helper);
        LocationTask sunday = LocationTask.TYPE.codec().codec().parse(ops, JsonParser.parseString(
                "{\"pos\": [0, 64, 0], \"days\": [\"sunday\"], \"hours\": {\"from\": \"8:00\", \"to\": \"12:00\"}}"))
                .getOrThrow(GameTestAssertException::new);
        long sun = 6 * 24000L;
        helper.assertTrue(dev.carb.frontierquests.api.match.WeekTime.weekday(sun).equals("sunday"), "day 6 is a Sunday");
        helper.assertTrue(dev.carb.frontierquests.api.match.WeekTime.holds(sunday.days(), sunday.hours(), sun + 2000), "Sunday 8:00");
        helper.assertTrue(dev.carb.frontierquests.api.match.WeekTime.holds(sunday.days(), sunday.hours(), sun + 5999), "Sunday before noon");
        helper.assertFalse(dev.carb.frontierquests.api.match.WeekTime.holds(sunday.days(), sunday.hours(), sun + 6000), "Sunday noon");
        helper.assertFalse(dev.carb.frontierquests.api.match.WeekTime.holds(sunday.days(), sunday.hours(), sun + 1000), "Sunday 7:00");
        helper.assertFalse(dev.carb.frontierquests.api.match.WeekTime.holds(sunday.days(), sunday.hours(), sun + 2000 - 24000), "Saturday 8:00");
        helper.assertFalse(dev.carb.frontierquests.api.match.WeekTime.holds(sunday.days(), sunday.hours(), sun + 2000 + 7 * 24000 - 24000), "next Saturday");
        helper.assertTrue(dev.carb.frontierquests.api.match.WeekTime.holds(sunday.days(), sunday.hours(), sun + 2000 + 7 * 24000), "next Sunday");
        var night = new dev.carb.frontierquests.api.match.WeekTime.Hours(22 * 60, 2 * 60);
        helper.assertTrue(night.holds(23 * 60) && night.holds(60) && !night.holds(3 * 60), "span past midnight");
        helper.assertTrue(LocationTask.TYPE.codec().codec().parse(ops, JsonParser.parseString(
                "{\"pos\": [0, 64, 0], \"days\": [\"sabbath\"]}")).error().isPresent(), "unknown weekday refused");
        LocationTask plain = LocationTask.TYPE.codec().codec().parse(ops, JsonParser.parseString("{\"pos\": [0, 64, 0]}"))
                .getOrThrow(GameTestAssertException::new);
        helper.assertTrue(plain.days().isEmpty() && plain.hours().isEmpty()
                && dev.carb.frontierquests.api.match.WeekTime.holds(plain.days(), plain.hours(), 12345), "no days, no hours: always");
        helper.succeed();
    }
}
