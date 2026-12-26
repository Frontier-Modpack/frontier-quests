package dev.carb.frontierquests.gametest;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.GiverInfo;
import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.quest.CompleteResult;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestLine;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.api.quest.ValidationReport;
import dev.carb.frontierquests.api.view.JournalGivers;
import dev.carb.frontierquests.api.view.OfferChoices;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.api.view.StoryView;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.GiverLoader;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.QuestLoader;
import dev.carb.frontierquests.quest.QuestValidator;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.quest.WorldChecks;
import dev.carb.frontierquests.runtime.JournalCounter;
import dev.carb.frontierquests.runtime.WorldActionTasks;
import dev.carb.frontierquests.story.Stories;
import dev.carb.frontierquests.story.StoryIndex;
import dev.carb.frontierquests.view.JournalView;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The givers with no NPC: added by a datapack, their
 * quests are offered, accepted and handed in on the journal; those of an NPC never are, whatever a client asks.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class JournalGiverGameTests {
    private static final String P = "test_journal_givers/", BOARD = "test_notice_board";

    /** A player to whom the givers of this test offer: the first quest is done, which nobody else ever gets. */
    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fq-desk"));
        QuestStates.give(player, P + "open", true);
        helper.assertValueEqual(QuestStates.complete(player, P + "open"), CompleteResult.OK, "the givers have something to offer");
        return player;
    }

    private static Quest quest(String id) {
        return Quests.book().quest(P + id);
    }

    private static List<String> offers(ServerPlayer player) {
        return JournalView.of(player).quests().stream().filter(view -> view.dyn().status() == QuestStatus.OFFERED)
                .map(QuestView::id).filter(id -> id.startsWith(P)).toList();
    }

    /** The built-in giver and the one of the datapack exist, and reach the client with the journal. */
    @GameTest(template = "empty")
    public static void datapackGiverIsKnown(GameTestHelper helper) {
        GiverInfo board = Givers.get(BOARD).orElseThrow();
        helper.assertTrue(board.inJournal() && board.displayName().getString().equals("The Notice Board"), "read from its file");
        helper.assertTrue(Givers.inJournal("journal"), "the built-in one needs no file");
        JournalGivers sent = JournalView.of(player(helper)).journalGivers();
        helper.assertTrue(sent.icons().get(BOARD).is(Items.OAK_SIGN) && sent.has("journal"), "the journal knows both");
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        JournalGivers.CODEC.encode(buf, sent);
        helper.assertTrue(sent.same(JournalGivers.CODEC.decode(buf)), "the same after the trip to the client");
        helper.succeed();
    }

    /** A mod's giver is never replaced by a file; a bad file is skipped and reported. */
    @GameTest(template = "empty")
    public static void fileNeverReplacesTheGiverOfAMod(GameTestHelper helper) {
        Givers.register(new GiverInfo() {
            @Override
            public String id() {
                return "test_giver_of_mod";
            }

            @Override
            public Component displayName() {
                return Component.literal("From a mod");
            }
        });
        List<ValidationIssue> issues = new ArrayList<>();
        List<GiverInfo> read = GiverLoader.read(Map.of(
                ResourceLocation.parse("test:test_giver_of_mod"), JsonParser.parseString("{ \"name\": \"Impostor\" }"),
                ResourceLocation.parse("test:good"), JsonParser.parseString("{ \"name\": \"Good\", \"colour\": 1 }"),
                ResourceLocation.parse("test:nameless"), JsonParser.parseString("{ }")),
                RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess()), issues);
        helper.assertValueEqual(read.stream().map(GiverInfo::id).toList(), List.of("good"), "only the good file is used");
        helper.assertValueEqual(issues.size(), 3, "the impostor, the typo and the missing name are told: " + issues);
        helper.assertTrue(!Givers.inJournal("test_giver_of_mod"), "the mod's giver stays the mod's");
        helper.succeed();
    }

    /** Offer, accept, a partial delivery, the rest: all from the journal. What is not available never shows. */
    @GameTest(template = "empty")
    public static void acceptAndDeliverOnTheJournal(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        List<String> offers = offers(player);
        helper.assertTrue(offers.contains(P + "bread") && offers.contains(P + "plain"), "the offers in front are in the journal: " + offers);
        helper.assertTrue(!offers.contains(P + "behind"), "one waiting behind another is not: " + offers);
        helper.assertTrue(!offers.contains(P + "hidden_behind_bread"), "nor one whose requirement is missing");

        helper.assertTrue(!JournalCounter.accept(player, quest("behind")), "a waiting offer cannot be taken");
        helper.assertTrue(!JournalCounter.deliver(player, quest("bread")), "nothing to hand in before accepting");
        helper.assertTrue(JournalCounter.accept(player, quest("bread")), "accepted on the journal");
        helper.assertTrue(!JournalCounter.accept(player, quest("bread")), "only once");
        helper.assertTrue(!JournalCounter.deliver(player, quest("bread")), "empty pockets hand in nothing");

        player.getInventory().add(new ItemStack(Items.BREAD, 2));
        helper.assertTrue(JournalCounter.deliver(player, quest("bread")), "two of three are taken");
        helper.assertValueEqual(QuestStates.status(player, P + "bread"), QuestStatus.ACTIVE, "one still missing");
        player.getInventory().add(new ItemStack(Items.BREAD, 2));
        helper.assertTrue(JournalCounter.deliver(player, quest("bread")), "the last one closes the quest");
        helper.assertValueEqual(QuestStates.status(player, P + "bread"), QuestStatus.COMPLETED, "handed in");
        helper.assertValueEqual(player.getInventory().countItem(Items.BREAD), 1, "no more than asked is taken");
        helper.assertValueEqual(player.getInventory().countItem(Items.EMERALD), 1, "with its reward");
        helper.succeed();
    }

    /** A quest with nothing to hand over is closed by the button too, once its tasks are done. */
    @GameTest(template = "empty")
    public static void questWithoutItemsIsCompletedOnTheJournal(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        helper.assertTrue(JournalCounter.accept(player, quest("plain")), "accepted");
        helper.assertTrue(!JournalCounter.deliver(player, quest("plain")), "not before its task is done");
        helper.assertTrue(!JournalView.of(player).journalGivers().ready().contains(P + "plain"), "the button is off");
        WorldActionTasks.checkmark(player, P + "plain", 0);
        helper.assertTrue(JournalView.of(player).journalGivers().ready().contains(P + "plain"), "the button is on");
        helper.assertTrue(JournalCounter.deliver(player, quest("plain")), "completed");
        helper.assertValueEqual(QuestStates.status(player, P + "plain"), QuestStatus.COMPLETED, "done");
        helper.succeed();
    }

    /** A quest of an NPC is not offered, taken nor handed in here; only the task meant for the journal is. */
    @GameTest(template = "empty")
    public static void questsOfAnNpcAreRefused(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        helper.assertTrue(!offers(player).contains(P + "of_npc"), "not offered in the journal");
        helper.assertTrue(!JournalCounter.accept(player, quest("of_npc")), "not accepted");
        QuestStates.accept(player, P + "of_npc");
        player.getInventory().add(new ItemStack(Items.APPLE));
        helper.assertTrue(!JournalCounter.deliver(player, quest("of_npc")), "not handed in");
        helper.assertValueEqual(player.getInventory().countItem(Items.APPLE), 1, "the apple stays in the pocket");

        QuestStates.accept(player, P + "part_for_board");
        player.getInventory().add(new ItemStack(Items.CARROT));
        player.getInventory().add(new ItemStack(Items.POTATO));
        helper.assertTrue(JournalCounter.deliver(player, quest("part_for_board")), "the part for the journal is taken");
        helper.assertTrue(player.getInventory().countItem(Items.CARROT) == 0 && player.getInventory().countItem(Items.POTATO) == 1,
                "the part of the NPC is not");
        helper.assertValueEqual(QuestStates.status(player, P + "part_for_board"), QuestStatus.ACTIVE, "only the NPC closes it");
        helper.succeed();
    }

    /** The answers of a choice reach the journal together; accepting one closes the other. */
    @GameTest(template = "empty")
    public static void choiceIsAnsweredOnTheJournal(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        List<OfferChoices.Group> groups = OfferChoices.groups(JournalView.of(player).quests());
        helper.assertTrue(groups.stream().anyMatch(group -> group.has(P + "left") && group.has(P + "right")), "both answers are there");
        helper.assertTrue(JournalCounter.accept(player, quest("left")), "an answer is taken");
        helper.assertTrue(!JournalCounter.accept(player, quest("right")), "the other one is closed");
        helper.succeed();
    }

    private static final String STORY = "frontier_quests_journal_story";

    /** Two missions of givers with no NPC, one of them a choice; no chapter opens anybody. */
    @BeforeBatch(batch = STORY)
    public static void setStory(ServerLevel level) {
        Stories.set(new Story(true, List.of(new Chapter("tj_start", "Start", List.of(), List.of(
                new Mission("tj_plain", "Plain Mission", List.of(P + "plain"), List.of()),
                new Mission("tj_choice", "Choice Mission", List.of(P + "left"), List.of(P + "right")))))));
    }

    @AfterBatch(batch = STORY)
    public static void clearStory(ServerLevel level) {
        Stories.set(Story.EMPTY);
    }

    /** An offer of the journal stands in its mission, as a page to open; nobody is named to talk to. */
    @GameTest(template = "empty", batch = STORY)
    public static void offerOfTheJournalStandsInItsMission(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        List<StoryView.Part> parts = JournalView.of(player).story().parts();
        helper.assertTrue(parts.get(0).quests().contains(P + "plain"), "the offer is in its mission: " + parts);
        helper.assertTrue(parts.get(1).quests().containsAll(List.of(P + "left", P + "right")), "both answers in theirs: " + parts);
        helper.assertTrue(parts.stream().allMatch(part -> part.givers().isEmpty()), "nobody to talk to: " + parts);
        helper.assertTrue(JournalCounter.accept(player, quest("plain")), "accepted from there");
        parts = JournalView.of(player).story().parts();
        helper.assertValueEqual(parts.get(0).quests().stream().filter((P + "plain")::equals).count(), 1L, "still there once, under way");
        helper.succeed();
    }

    /** With a story file the built-in journal is open from the start; every other giver still needs a chapter. */
    @GameTest(template = "empty")
    public static void storyOpensTheBuiltInJournal(GameTestHelper helper) {
        List<ValidationIssue> issues = new ArrayList<>();
        QuestLine line = QuestLoader.parseLine(ResourceLocation.parse("test:s"), JsonParser.parseString("""
                { "title": "S", "quests": [
                    { "id": "s/goal", "title": "G", "giver": "journal", "tasks": [ { "type": "checkmark" } ] },
                    { "id": "s/side", "title": "S", "giver": "journal", "tasks": [ { "type": "checkmark" } ] },
                    { "id": "s/board", "title": "B", "giver": "test_notice_board", "tasks": [ { "type": "checkmark" } ] } ] }
                """), RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess()), issues).orElseThrow();
        QuestBook book = new QuestBook(List.of(line), QuestValidator.validate(List.of(line), issues, null));
        Mission mission = new Mission("m", "M", List.of("s/goal"), List.of());
        StoryIndex index = StoryIndex.build(new Story(false, List.of(new Chapter("a", "A", List.of(), List.of(mission)))), book);
        String errors = QuestValidator.storyIssues(book, index, null, giver -> Optional.empty()).toString();
        helper.assertValueEqual(index.opensAt("journal"), 0, "open from the first chapter");
        helper.assertFalse(errors.contains("opens giver 'journal'"), "no error for it: " + errors);
        helper.assertTrue(errors.contains("no chapter opens giver 'test_notice_board'"), "the others need a chapter: " + errors);
        StoryIndex later = StoryIndex.build(new Story(false, List.of(new Chapter("a", "A", List.of(), List.of(mission)),
                new Chapter("b", "B", List.of("journal"), List.of()))), book);
        helper.assertValueEqual(later.opensAt("journal"), 1, "a chapter that opens it decides");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void validatorKnowsTheJournalAndTheNewTasks(GameTestHelper helper) {
        List<ValidationIssue> issues = new ArrayList<>();
        QuestLine line = QuestLoader.parseLine(ResourceLocation.parse("test:j"), JsonParser.parseString("""
                { "line": "j", "title": "J", "quests": [
                    { "id": "j/nobody", "title": "N", "tasks": [ { "type": "checkmark" } ] },
                    { "id": "j/talk", "title": "T", "giver": "journal", "tasks": [ { "type": "talk", "giver": "journal" } ] },
                    { "id": "j/fine", "title": "F", "giver": "journal", "tasks": [ { "type": "checkmark" } ] },
                    { "id": "j/lost", "title": "L", "giver": "journal",
                      "start": [ { "type": "dimension", "dimension": "test:nowhere" } ],
                      "tasks": [ { "type": "biome", "biome": "test:nowhere" }, { "type": "structure", "structure": "#test:nowhere" },
                                 { "type": "advancement", "advancement": "test:nowhere" }, { "type": "stat", "stat": "test:nowhere" } ] } ] }
                """), RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess()), issues).orElseThrow();
        ValidationReport report = QuestValidator.validate(List.of(line), issues, null);
        helper.assertTrue(report.has("j/nobody", "\"giver\": \"journal\""), "the way out is told: " + report.issues());
        helper.assertTrue(report.has("j/talk", "nobody to talk to"), "nobody can talk to the journal: " + report.issues());
        helper.assertTrue(report.issues().stream().noneMatch(issue -> issue.where().equals("j/fine")), "a quest of the journal is fine");
        helper.assertTrue(report.has("j/lost", "no such statistic"), "statistics are known at once: " + report.issues());
        String world = WorldChecks.issues(helper.getLevel().getServer(), line.quests()).toString();
        for (String what : List.of("biome", "structure", "advancement", "dimension"))
            helper.assertTrue(world.contains("unknown " + what), "unknown " + what + " is told: " + world);
        helper.succeed();
    }
}
