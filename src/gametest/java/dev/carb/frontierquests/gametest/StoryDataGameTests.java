package dev.carb.frontierquests.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.QuestValidator;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.story.StoryIndex;
import dev.carb.frontierquests.story.StoryLoader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The story file and its chapters (phase 1 of the chapters, design/html/analisi-questline.html): the test story
 * src/gametest/resources/data/frontier_quests/frontier_story/test_story.json over the quests of test_story_quests.
 * The story is read and worked out on its own: the loader only takes a file named {@code story}, so the engine never
 * sees this one, and nothing a player sees changes.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class StoryDataGameTests {
    private static final String NPC = "test_story_npc";
    /** Nobody arrives: the arrival check needs a giver with a trigger. */
    private static final Function<String, Optional<ResourceLocation>> NO_ARRIVALS = giver -> Optional.empty();

    private static Story load(GameTestHelper helper) {
        ResourceLocation file = FrontierQuests.id(StoryLoader.DIRECTORY + "/test_story.json");
        try (Reader reader = helper.getLevel().getServer().getResourceManager().getResourceOrThrow(file).openAsReader()) {
            JsonElement json = JsonParser.parseReader(reader);
            List<ValidationIssue> issues = new ArrayList<>();
            Story story = StoryLoader.parse(FrontierQuests.id("test_story"), json, issues);
            helper.assertTrue(issues.isEmpty(), "the test story reads cleanly: " + issues);
            return story;
        } catch (IOException e) {
            throw new GameTestAssertException("test story missing: " + e.getMessage());
        }
    }

    private static List<ValidationIssue> errors(QuestBook book, StoryIndex index, Function<String, Optional<ResourceLocation>> arrivals) {
        return QuestValidator.storyIssues(book, index, null, arrivals).stream()
                .filter(i -> i.severity() == ValidationIssue.Severity.ERROR).toList();
    }

    private static void assertError(GameTestHelper helper, List<ValidationIssue> errors, String message) {
        helper.assertTrue(errors.stream().anyMatch(i -> i.message().contains(message)),
                "expected an error containing '" + message + "', got: " + errors);
    }

    private static Story story(Chapter... chapters) {
        return new Story(true, List.of(chapters));
    }

    private static Chapter chapter(String id, Mission... missions) {
        return new Chapter(id, id, List.of(), List.of(missions));
    }

    private static Mission mission(String id, String... goals) {
        return new Mission(id, id, List.of(goals), List.of());
    }

    /** The file reads, and each chapter holds what its missions name and what they need, never twice. */
    @GameTest(template = "empty")
    public static void storyLoadsAndWorksOutChapters(GameTestHelper helper) {
        Story story = load(helper);
        helper.assertValueEqual(story.chapters().size(), 2, "chapters");
        helper.assertTrue(story.partial(), "written in blocks");
        QuestBook book = Quests.book();
        StoryIndex index = StoryIndex.build(story, book, change -> Optional.empty());
        helper.assertValueEqual(index.chapterOf("test_story/second"), 0, "a goal is in its chapter");
        helper.assertValueEqual(index.chapterOf("test_story/first"), 0, "what a goal needs comes into its chapter");
        helper.assertValueEqual(index.missionOf("test_story/first").id(), "test_road", "... and into its mission");
        helper.assertValueEqual(index.chapterOf("test_story/third"), 1, "a later goal pulls what is still missing");
        helper.assertValueEqual(index.chapterOf("test_story/arrive"), 1, "includes belong to the mission");
        helper.assertValueEqual(index.chapterOf("test_story/side"), Story.NO_CHAPTER, "a branch of requires_any stays a side quest");
        helper.assertValueEqual(index.missionOf("test_story/right").id(), "test_fork", "both answers of a choice in one mission");
        helper.assertValueEqual(index.goalsOf(0), List.of("test_story/second", "test_story/left", "test_story/right"), "goals of chapter 0");
        helper.assertValueEqual(index.goalsOf(5), List.of(), "no goals beyond the last chapter");
        helper.assertValueEqual(index.opensAt(NPC), 0, "the giver opens in the first chapter");
        helper.assertValueEqual(index.opensAt("nobody"), Story.NO_CHAPTER, "a giver no chapter names");
        helper.assertValueEqual(index.questsOf(0).size(), 4, "quests in chapter 0");
        helper.assertTrue(errors(book, index, NO_ARRIVALS).isEmpty(), "the test story is valid: " + errors(book, index, NO_ARRIVALS));
        helper.succeed();
    }

    /** A quest of a chapter that needs a quest of a later chapter is refused. */
    @GameTest(template = "empty")
    public static void requirementInALaterChapterIsReported(GameTestHelper helper) {
        QuestBook book = Quests.book();
        StoryIndex index = StoryIndex.build(story(chapter("early", mission("early_m", "test_story/second")),
                chapter("late", mission("late_m", "test_story/first"))), book, change -> Optional.empty());
        assertError(helper, errors(book, index, NO_ARRIVALS), "requires 'test_story/first', which is in chapter 1");
        helper.succeed();
    }

    /** The answers of a choice split between two missions are refused. */
    @GameTest(template = "empty")
    public static void choiceSplitBetweenMissionsIsReported(GameTestHelper helper) {
        QuestBook book = Quests.book();
        StoryIndex index = StoryIndex.build(story(chapter("fork", mission("go_left", "test_story/left"),
                mission("go_right", "test_story/right"))), book, change -> Optional.empty());
        assertError(helper, errors(book, index, NO_ARRIVALS), "a choice stays in one mission");
        helper.succeed();
    }

    /** A goal that is no quest is refused; the rest of the chapter still works out. */
    @GameTest(template = "empty")
    public static void unknownGoalIsReported(GameTestHelper helper) {
        QuestBook book = Quests.book();
        StoryIndex index = StoryIndex.build(story(chapter("lost", mission("lost_m", "test_story/nope", "test_story/second"))),
                book, change -> Optional.empty());
        assertError(helper, errors(book, index, NO_ARRIVALS), "names unknown quest 'test_story/nope'");
        helper.assertValueEqual(index.chapterOf("test_story/first"), 0, "the known goal still pulls its requirement");
        helper.succeed();
    }

    /** A newcomer is opened by the chapter of its arrival; a partial story does not ask for every giver. */
    @GameTest(template = "empty")
    public static void arrivalOutsideTheOpeningChapterIsReported(GameTestHelper helper) {
        QuestBook book = Quests.book();
        Function<String, Optional<ResourceLocation>> mule = giver -> giver.equals("test_story_mule")
                ? Optional.of(FrontierQuests.id("test_story_arrives")) : Optional.empty();
        StoryIndex good = StoryIndex.build(load(helper), book, change -> Optional.empty());
        helper.assertTrue(errors(book, good, mule).isEmpty(), "arrival in the chapter that opens the giver: " + errors(book, good, mule));
        Story early = new Story(true, List.of(new Chapter("early", "early", List.of("test_story_mule"), List.of(mission("a", "test_story/first"))),
                new Chapter("later", "later", List.of(), List.of(new Mission("b", "b", List.of("test_story/arrive"), List.of())))));
        StoryIndex bad = StoryIndex.build(early, book, change -> Optional.empty());
        assertError(helper, errors(book, bad, mule), "the chapter of the arrival opens the giver");
        Story whole = new Story(false, early.chapters());
        assertError(helper, errors(book, StoryIndex.build(whole, book, change -> Optional.empty()), mule), "no chapter opens giver");
        helper.succeed();
    }

    /** A whole story file is the main road: main in a quest's JSON is an error there, not in a story written in blocks. */
    @GameTest(template = "empty")
    public static void mainInTheJsonIsRefusedByAWholeStory(GameTestHelper helper) {
        QuestBook book = Quests.book();
        helper.assertTrue(book.quest("test_farmer/seed_hunting").markedMain(), "a test quest with main");
        Function<String, Optional<ResourceLocation>> none = giver -> Optional.empty();
        Story partial = load(helper);
        StoryIndex inBlocks = StoryIndex.build(partial, book, change -> Optional.empty());
        helper.assertFalse(errors(book, inBlocks, none).stream().anyMatch(i -> i.message().contains("'main' in the JSON")),
                "main is allowed while the story is partial");
        StoryIndex whole = StoryIndex.build(new Story(false, partial.chapters()), book, change -> Optional.empty());
        assertError(helper, errors(book, whole, none), "'main' in the JSON");
        helper.succeed();
    }
}
