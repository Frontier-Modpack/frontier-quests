package dev.carb.frontierquests.gametest;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.FrontierQuestsApi;
import dev.carb.frontierquests.api.PlayMode;
import dev.carb.frontierquests.api.PooledDelivery;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.CompleteResult;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.api.testing.QuestTesting;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.runtime.Joining;
import dev.carb.frontierquests.runtime.WorldMode;
import dev.carb.frontierquests.story.Stories;
import dev.carb.frontierquests.view.JournalView;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The two modes of the world ({@link PlayMode}). Quests in test_modes.json. */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class PlayModeGameTests {
    /** The batch of the other shared quests: players of other tests online would be waited for. */
    private static final String BATCH = "frontier_quests_together", STORY = "frontier_quests_modes_story";
    private static final String M = "test_modes/", NPC = "test_modes_npc";
    private static final String LEFT = M + "left", LAST = M + "last", LAST_TOO = M + "last_too";

    /** The second chapter always waits for everybody. */
    private static final Story MODES_STORY = new Story(true, List.of(
            new Chapter("modes_first", "First", List.of(NPC), List.of(
                    new Mission("modes_first_m", "First", List.of(M + "first"), List.of()))),
            new Chapter("modes_last", "Last", List.of(), List.of(
                    new Mission("modes_last_m", "Last", List.of(LAST, LAST_TOO), List.of())), true)));

    @BeforeBatch(batch = STORY)
    public static void story(ServerLevel level) {
        TogetherGameTests.emptyColony(level);
        Stories.set(MODES_STORY);
    }

    @AfterBatch(batch = STORY)
    public static void storyDone(ServerLevel level) {
        Stories.set(Story.EMPTY);
    }

    // --- without a story ---

    @GameTest(template = "empty", batch = BATCH)
    public static void separatePlayersDoNotWait(GameTestHelper helper) {
        twoPlayers(helper, PlayMode.SEPARATE, (a, b) -> {
            accept(helper, a, LEFT);
            FrontierQuestsApi api = FrontierQuestsApi.get();
            helper.assertTrue(api.everybodyOnBoard(a.server, trigger(LEFT)), "the world may change without b");
            helper.assertTrue(api.onBoard(b, trigger(LEFT)), "b holds nobody back");
            helper.assertTrue(api.waitingFor(a.server, LEFT).isEmpty(), "nobody is waited for");
            finish(a, LEFT);
            status(helper, a, LEFT, QuestStatus.COMPLETED, "a does not wait for b");
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void requirementsAreThePlayersOwn(GameTestHelper helper) {
        twoPlayers(helper, PlayMode.TOGETHER, (a, b) -> {
            complete(helper, a, M + "step");
            status(helper, b, M + "next", QuestStatus.OFFERED, "together, a's step counts for b");
            FrontierQuestsApi.get().setPlayMode(a.server, PlayMode.SEPARATE);
            status(helper, a, M + "next", QuestStatus.OFFERED, "a did the step");
            status(helper, b, M + "next", QuestStatus.LOCKED, "b has to do the step too");
            helper.assertTrue(!Joining.join(b, quest(M + "next")), "nobody has it to join");
            accept(helper, a, M + "next");
            QuestView page = view(b, M + "next");
            helper.assertTrue(page != null && page.dyn().joinable(), "b's journal offers to join");
            helper.assertTrue(Joining.join(b, quest(M + "next")), "b joins from behind");
            status(helper, b, M + "next", QuestStatus.ACTIVE, "b has it");
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void aChoiceHoldsForTheWorld(GameTestHelper helper) {
        twoPlayers(helper, PlayMode.SEPARATE, (a, b) -> {
            accept(helper, a, LEFT);
            status(helper, b, M + "right", QuestStatus.LOCKED, "a chose for both");
            status(helper, b, LEFT, QuestStatus.OFFERED, "b may take what a chose");
        });
    }

    /** Only one player can do it: the others would never meet the requirement on their own. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aTurnOfOnePlayerCountsForAll(GameTestHelper helper) {
        twoPlayers(helper, PlayMode.SEPARATE, (a, b) -> {
            complete(helper, a, M + "turn");
            status(helper, b, M + "after_turn", QuestStatus.OFFERED, "a's turn counts for b");
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void deliveriesAskForOnePlayer(GameTestHelper helper) {
        String wheat = M + "wheat";
        twoPlayers(helper, PlayMode.SEPARATE, (a, b) -> {
            accept(helper, a, wheat);
            helper.assertValueEqual(PooledDelivery.target(a.server, quest(wheat), 0), 4L, "the count of one player");
            helper.assertTrue(Joining.join(b, quest(wheat)), "b joins");
            helper.assertValueEqual(PooledDelivery.target(a.server, quest(wheat), 0), 4L, "it does not grow");
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void changingTheModeUnderWay(GameTestHelper helper) {
        twoPlayers(helper, PlayMode.TOGETHER, (a, b) -> {
            FrontierQuestsApi api = FrontierQuestsApi.get();
            accept(helper, a, LEFT);
            finish(a, LEFT);
            status(helper, a, LEFT, QuestStatus.ACTIVE, "together, a waits for b");
            helper.assertValueEqual(api.waitingFor(a.server, LEFT).size(), 1, "b is missing");
            helper.assertTrue(!api.canGoAhead(a, LEFT) && !api.goAhead(a, LEFT), "together nobody goes ahead");
            api.setPlayMode(a.server, PlayMode.SEPARATE);
            helper.assertTrue(api.waitingFor(a.server, LEFT).isEmpty(), "nobody is missing any more");
            api.deliver(a, NPC, LEFT);
            status(helper, a, LEFT, QuestStatus.COMPLETED, "a's quest is free");
            accept(helper, a, LAST);
            api.setPlayMode(a.server, PlayMode.TOGETHER);
            status(helper, a, LEFT, QuestStatus.COMPLETED, "what is done stays done");
            helper.assertTrue(!api.everybodyOnBoard(a.server, trigger(LAST)), "what is under way waits again");
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void theModeIsSaved(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        WorldMode old = WorldMode.load(new CompoundTag(), registries);
        helper.assertValueEqual(old.mode(), PlayMode.TOGETHER, "a world without the data goes on together");
        helper.assertTrue(!old.chosen(), "and nobody chose yet");
        var server = helper.getLevel().getServer();
        QuestTesting.withPlayMode(server, PlayMode.SEPARATE, () -> {
            WorldMode read = WorldMode.load(WorldMode.get(server).save(new CompoundTag(), registries), registries);
            helper.assertValueEqual(read.mode(), PlayMode.SEPARATE, "the mode is read back");
            helper.assertTrue(read.chosen(), "and that it was chosen");
        });
        helper.succeed();
    }

    // --- with a chapter that always waits ---

    @GameTest(template = "empty", batch = STORY)
    public static void theChapterIsThePlayersOwn(GameTestHelper helper) {
        twoPlayers(helper, PlayMode.SEPARATE, (a, b) -> {
            complete(helper, a, M + "first");
            status(helper, a, LAST, QuestStatus.OFFERED, "a reached the chapter");
            status(helper, b, LAST, QuestStatus.LOCKED, "b did not");
            FrontierQuestsApi.get().setPlayMode(a.server, PlayMode.TOGETHER);
            status(helper, b, LAST, QuestStatus.OFFERED, "together, a's chapter counts for b");
        });
    }

    @GameTest(template = "empty", batch = STORY)
    public static void goesAheadOnceConfirmed(GameTestHelper helper) {
        twoPlayers(helper, PlayMode.SEPARATE, (a, b) -> {
            FrontierQuestsApi api = FrontierQuestsApi.get();
            complete(helper, a, M + "first");
            accept(helper, a, LAST);
            finish(a, LAST);
            status(helper, a, LAST, QuestStatus.ACTIVE, "this chapter waits for b");
            helper.assertTrue(view(a, LAST).dyn().canGoAhead(), "a's journal has the button");
            helper.assertTrue(!api.goAhead(b, LAST), "b does not have the quest");
            helper.assertTrue(!api.everybodyOnBoard(a.server, trigger(LAST)), "still waiting");

            helper.assertTrue(api.goAhead(a, LAST), "a goes ahead");
            helper.assertTrue(api.everybodyOnBoard(a.server, trigger(LAST)), "nobody is waited for");
            helper.assertTrue(!view(a, LAST).dyn().canGoAhead(), "nothing left to confirm");
            api.deliver(a, NPC, LAST);
            status(helper, a, LAST, QuestStatus.COMPLETED, "a's quest is free");
            accept(helper, a, LAST_TOO);
            helper.assertTrue(api.waitingFor(a.server, LAST_TOO).isEmpty(), "it holds for the whole chapter");

            var registries = helper.getLevel().registryAccess();
            CompoundTag saved = WorldMode.get(a.server).save(new CompoundTag(), registries);
            helper.assertValueEqual(WorldMode.load(saved, registries).save(new CompoundTag(), registries), saved,
                    "the choice is saved");
            api.setPlayMode(a.server, PlayMode.TOGETHER);
            api.setPlayMode(a.server, PlayMode.SEPARATE);
            helper.assertValueEqual(api.waitingFor(a.server, LAST_TOO).size(), 1, "after a time together it is asked again");
        });
    }

    // --- helpers ---

    /** Runs the test in this mode with two players online and nobody else on the roster, and succeeds. */
    private static void twoPlayers(GameTestHelper helper, PlayMode mode, BiConsumer<ServerPlayer, ServerPlayer> test) {
        TogetherGameTests.emptyColony(helper.getLevel());
        ServerPlayer a = helper.makeMockServerPlayerInLevel();
        ServerPlayer b = helper.makeMockServerPlayerInLevel();
        try {
            QuestTesting.withPlayMode(a.server, mode, () -> test.accept(a, b));
        } finally {
            for (ServerPlayer player : List.of(a, b)) {
                for (Quest quest : Quests.book().quests())
                    if (quest.id().startsWith(M))
                        QuestStates.reset(player.server, player.getUUID(), quest.id());   // a choice holds for the world
                player.server.getPlayerList().remove(player);
            }
        }
        helper.succeed();
    }

    /** Does the one task of the quest and hands it in. */
    private static void finish(ServerPlayer player, String quest) {
        FrontierQuestsApi.get().trigger(player, trigger(quest));
        FrontierQuestsApi.get().deliver(player, NPC, quest);
    }

    /** The trigger of a quest of test_modes.json. */
    private static ResourceLocation trigger(String quest) {
        return ResourceLocation.parse("test_rt:modes_" + quest.substring(M.length()));
    }

    private static void accept(GameTestHelper helper, ServerPlayer player, String quest) {
        helper.assertValueEqual(QuestStates.accept(player, quest), AcceptResult.OK, "takes " + quest);
    }

    private static void complete(GameTestHelper helper, ServerPlayer player, String quest) {
        accept(helper, player, quest);
        helper.assertValueEqual(QuestStates.complete(player, quest), CompleteResult.OK, "does " + quest);
    }

    private static void status(GameTestHelper helper, ServerPlayer player, String quest, QuestStatus expected, String why) {
        helper.assertValueEqual(QuestStates.status(player, quest), expected, why);
    }

    private static Quest quest(String id) {
        return Quests.book().quest(id);
    }

    /** The quest's page in the player's journal, or null. */
    private static QuestView view(ServerPlayer player, String id) {
        return JournalView.of(player).quests().stream().filter(view -> view.id().equals(id)).findFirst().orElse(null);
    }
}
