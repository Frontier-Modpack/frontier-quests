package dev.carb.frontierquests.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.quest.QuestLine;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.api.quest.ValidationReport;
import dev.carb.frontierquests.api.testing.QuestTesting;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.StoryProgress;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.story.StoryIndex;
import dev.carb.frontierquests.story.StoryLoader;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What is read back from saved progress, and how it follows a story that changed since. */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public final class SavedStoryGameTests {
    private static final String BOAT = "saved/boat", BARN = "saved/barn";

    private SavedStoryGameTests() {}

    /**
     * A side quest that becomes a quest of the story gets the mission mark at the next login when it is under way and its
     * chapter is reached; a chapter after the player's leaves it side work, and a quest done keeps its mark.
     */
    @GameTest(template = "empty")
    public static void aSideQuestPromotedToTheStoryBecomesAMission(GameTestHelper h) {
        List<ValidationIssue> issues = new ArrayList<>();
        QuestLine line = QuestTesting.parseLine(FrontierQuests.id("saved"), JsonParser.parseString("""
                { "title": "Saved", "giver": "alden", "quests": [
                  { "id": "saved/one", "title": "One", "tasks": [ { "type": "checkmark" } ] },
                  { "id": "saved/two", "title": "Two", "tasks": [ { "type": "checkmark" } ] },
                  { "id": "saved/three", "title": "Three", "tasks": [ { "type": "checkmark" } ] },
                  { "id": "saved/boat", "title": "Boat", "tasks": [ { "type": "checkmark" } ] },
                  { "id": "saved/barn", "title": "Barn", "tasks": [ { "type": "checkmark" } ] } ] }
                """), JsonOps.INSTANCE, issues).orElseThrow();
        QuestBook book = new QuestBook(List.of(line), ValidationReport.EMPTY);
        StoryIndex before = story(book, issues, "", "", "");
        StoryIndex later = story(book, issues, "", "", BOAT);        // into a chapter not reached yet
        StoryIndex now = story(book, issues, BARN, BOAT, "");
        h.assertTrue(issues.isEmpty(), "read: " + issues);

        UUID id = UUID.randomUUID();
        QuestProgress progress = load(h, id, """
                { chapter: "second", schema: 8, quests: {
                  "saved/boat": { status: "active", progress: [L; 0L], completions: 0 },
                  "saved/barn": { status: "completed", progress: [L; 1L], completions: 1, claimed: 1b } } }""");
        h.assertValueEqual(StoryProgress.reached(now, progress, id), 1, "second chapter saved");
        h.assertFalse(StoryProgress.repairMissions(book, before, progress, id), "side quests stay side quests");
        h.assertFalse(StoryProgress.repairMissions(book, later, progress, id), "a chapter not reached: still side work");
        h.assertTrue(StoryProgress.repairMissions(book, now, progress, id), "promoted");
        h.assertTrue(progress.state(id, BOAT).mission() && progress.state(id, BOAT).isActive(), "a mission, still under way");
        h.assertFalse(progress.state(id, BARN).mission(), "done: the mark stays as it was");
        h.assertFalse(StoryProgress.repairMissions(book, now, progress, id), "nothing more to repair");
        h.assertTrue(StoryProgress.repairMissions(book, later, progress, id), "moved to a chapter not reached: the mark goes");
        h.assertFalse(progress.state(id, BOAT).mission(), "side work again");
        h.succeed();
    }

    /** The credits in saved progress come back as they were: rewards already paid, grades earned ahead, quests done before. */
    @GameTest(template = "empty")
    public static void savedCreditsAreKept(GameTestHelper h) {
        UUID id = UUID.randomUUID();
        QuestProgress progress = load(h, id, """
                { chapter: "second", schema: 8, done_before_story: ["saved/one"],
                  earned_ahead: { "saved/two": { "minecraft:leather_boots": 1 } }, quests: {
                  "saved/boat": { status: "active", progress: [L; 1L, 0L], completions: 0, gifts: 1L, mission: 1b,
                                  paid: { "minecraft:emerald": 2 } } } }""");
        h.assertFalse(progress.isDirty(), "reading changes nothing");
        CompoundTag saved = progress.save(new CompoundTag(), h.getLevel().registryAccess()).getCompound("owners").getCompound(id.toString());
        h.assertValueEqual(progress.state(id, BOAT).paidRewards().get("minecraft:emerald"), 2, "already paid");
        h.assertValueEqual(saved.getCompound("quests").getCompound(BOAT).getCompound("paid").getInt("minecraft:emerald"), 2, "saved again");
        h.assertValueEqual(saved.getCompound("earned_ahead").getCompound("saved/two").getInt("minecraft:leather_boots"), 1, "earned ahead");
        h.assertValueEqual(saved.getList("done_before_story", 8).getString(0), "saved/one", "done before the story");
        h.assertValueEqual(saved.getInt("schema"), 8, "shape of the data");
        h.succeed();
    }

    private static QuestProgress load(GameTestHelper h, UUID id, String owner) {
        try {
            CompoundTag owners = new CompoundTag(), tag = new CompoundTag();
            owners.put(id.toString(), TagParser.parseTag(owner));
            tag.put("owners", owners);
            return QuestProgress.load(tag, h.getLevel().registryAccess());
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Three chapters of one mission each; the names given are added to the mission of the first, second and third. */
    private static StoryIndex story(QuestBook book, List<ValidationIssue> issues, String... included) {
        var json = JsonParser.parseString("""
                { "partial": true, "chapters": [
                  { "id": "first", "title": "First", "opens": ["alden"], "missions": [ { "id": "a", "title": "A", "goals": ["saved/one"] } ] },
                  { "id": "second", "title": "Second", "missions": [ { "id": "b", "title": "B", "goals": ["saved/two"] } ] },
                  { "id": "third", "title": "Third", "missions": [ { "id": "c", "title": "C", "goals": ["saved/three"] } ] } ] }
                """).getAsJsonObject();
        for (int c = 0; c < included.length; c++) {
            if (included[c].isEmpty()) continue;
            JsonArray names = new JsonArray();
            names.add(included[c]);
            json.getAsJsonArray("chapters").get(c).getAsJsonObject().getAsJsonArray("missions").get(0).getAsJsonObject()
                    .add("includes", names);
        }
        return StoryIndex.build(StoryLoader.parse(FrontierQuests.id("story"), json, issues), book, change -> Optional.empty());
    }
}
