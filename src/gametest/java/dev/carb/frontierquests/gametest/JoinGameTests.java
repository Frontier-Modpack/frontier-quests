package dev.carb.frontierquests.gametest;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.FrontierQuestsApi;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.ColonyMember;
import dev.carb.frontierquests.api.quest.CompleteResult;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.net.OfferedToasts;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.progress.StoryProgress;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.runtime.Colony;
import dev.carb.frontierquests.runtime.Joining;
import dev.carb.frontierquests.story.Stories;
import dev.carb.frontierquests.view.JournalView;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A shared quest a companion has under way is joined from the journal. Quests in test_join.json. */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class JoinGameTests {
    /** The batch of the other shared quests: players of other tests online would count as companions. */
    private static final String BATCH = "frontier_quests_together", STORY = "frontier_quests_join_story";
    private static final String J = "test_join/", SHARED = J + "shared", NPC = "test_join_npc";

    /** The quest to join comes a chapter after the one step of the first. */
    private static final Story JOIN_STORY = new Story(true, List.of(
            new Chapter("join_now", "Now", List.of(NPC), List.of(
                    new Mission("join_now_m", "Now", List.of(J + "step"), List.of()))),
            new Chapter("join_later", "Later", List.of(), List.of(
                    new Mission("join_later_m", "Later", List.of(J + "ahead"), List.of())))));

    @BeforeBatch(batch = STORY)
    public static void story(ServerLevel level) {
        TogetherGameTests.emptyColony(level);
        Stories.set(JOIN_STORY);
    }

    @AfterBatch(batch = STORY)
    public static void storyDone(ServerLevel level) {
        Stories.set(Story.EMPTY);
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void joinsOnceACompanionHasIt(GameTestHelper helper) {
        twoPlayers(helper, (a, b) -> {
            helper.assertTrue(!Joining.join(b, quest(SHARED)), "nobody has it yet");
            helper.assertTrue(view(b, SHARED) == null, "nothing to join in the journal");
            accept(helper, a, SHARED);
            QuestView offered = view(b, SHARED);
            helper.assertTrue(offered != null && offered.dyn().joinable(), "b's journal offers to join");
            helper.assertValueEqual(offered.dyn().takenBy().size(), 1, "one companion has it");
            helper.assertTrue(!offered.dyn().behind(), "no story, nobody is behind");
            FrontierQuestsApi api = FrontierQuestsApi.get();
            api.trigger(a, ResourceLocation.parse("test_rt:join_shared"));
            api.deliver(a, NPC, SHARED);
            helper.assertValueEqual(QuestStates.status(a, SHARED), QuestStatus.ACTIVE, "a waits for b");
            helper.assertTrue(Joining.join(b, quest(SHARED)), "b joins from afar");
            helper.assertValueEqual(QuestStates.status(b, SHARED), QuestStatus.ACTIVE, "b has it");
            helper.assertTrue(!view(b, SHARED).dyn().joinable(), "no longer one to join");
            api.deliver(a, NPC, SHARED);
            helper.assertValueEqual(QuestStates.status(a, SHARED), QuestStatus.COMPLETED, "a's quest is free");
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void choicesAndPersonalQuestsAreNotJoined(GameTestHelper helper) {
        twoPlayers(helper, (a, b) -> {
            accept(helper, a, J + "either");
            accept(helper, a, J + "personal");
            helper.assertTrue(!Joining.join(b, quest(J + "either")), "a choice is answered to the NPC");
            helper.assertTrue(!Joining.join(b, quest(J + "personal")), "a personal quest is taken from the NPC");
            helper.assertTrue(view(b, J + "either") == null && view(b, J + "personal") == null, "neither is in b's journal");
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void aCompletedQuestIsNotJoined(GameTestHelper helper) {
        twoPlayers(helper, (a, b) -> {
            accept(helper, a, SHARED);
            helper.assertValueEqual(QuestStates.complete(a, SHARED), CompleteResult.OK, "a is done with it");
            helper.assertTrue(!Joining.join(b, quest(SHARED)), "only a quest under way is joined");
            helper.assertTrue(view(b, SHARED) == null, "not in b's journal");
            helper.assertValueEqual(QuestStates.status(b, SHARED), QuestStatus.OFFERED, "still offered by the NPC");
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void goneOnceTheCompanionAbandons(GameTestHelper helper) {
        twoPlayers(helper, (a, b) -> {
            accept(helper, a, SHARED);
            helper.assertTrue(view(b, SHARED) != null, "to join");
            QuestStates.abandon(a, SHARED);
            helper.assertTrue(view(b, SHARED) == null, "gone with the companion's quest");
        });
    }

    /** The join toast takes the place of the "New quest" one, for its quest only. */
    @GameTest(template = "empty", batch = BATCH)
    public static void joinToastReplacesTheOfferedOne(GameTestHelper helper) {
        UUID player = UUID.randomUUID();
        List<String> told = new ArrayList<>();
        OfferedToasts.add(player, quest(SHARED));
        OfferedToasts.add(player, quest(J + "personal"));
        OfferedToasts.replace(player, quest(SHARED));
        OfferedToasts.drain((id, batch) -> {
            if (id.equals(player))
                batch.quests().forEach(quest -> told.add(quest.id()));
        });
        helper.assertValueEqual(told, List.of(J + "personal"), "the joined quest is left out");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = STORY)
    public static void tellsWhenThePlayerIsBehindInTheStory(GameTestHelper helper) {
        twoPlayers(helper, (a, b) -> {
            helper.assertValueEqual(QuestStates.complete(a, J + "step"), CompleteResult.OK, "a does the first chapter");
            helper.assertValueEqual(StoryProgress.reached(QuestProgress.get(a.server), a.getUUID()), 1, "a moved on");
            accept(helper, a, J + "ahead");
            QuestView offered = view(b, J + "ahead");
            helper.assertTrue(offered != null && offered.dyn().joinable(), "b can join");
            helper.assertTrue(offered.dyn().behind(), "b is told of being behind");
            helper.assertTrue(Joining.join(b, quest(J + "ahead")), "and joins all the same");
        });
    }

    /** Runs the test with two players online and nobody else on the roster, and succeeds. */
    private static void twoPlayers(GameTestHelper helper, BiConsumer<ServerPlayer, ServerPlayer> test) {
        ServerPlayer a = helper.makeMockServerPlayerInLevel();
        ServerPlayer b = helper.makeMockServerPlayerInLevel();
        forgetOthers(helper);
        try {
            test.accept(a, b);
        } finally {
            a.server.getPlayerList().remove(a);
            b.server.getPlayerList().remove(b);
        }
        helper.succeed();
    }

    private static void accept(GameTestHelper helper, ServerPlayer player, String quest) {
        helper.assertValueEqual(QuestStates.accept(player, quest), AcceptResult.OK, "takes " + quest);
    }

    private static Quest quest(String id) {
        return Quests.book().quest(id);
    }

    /** The quest's page in the player's journal, or null. */
    private static QuestView view(ServerPlayer player, String id) {
        return JournalView.of(player).quests().stream().filter(view -> view.id().equals(id)).findFirst().orElse(null);
    }

    /** The mock players of earlier tests stay on the roster, offline and seen just now: they would count as companions. */
    private static void forgetOthers(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        for (ColonyMember member : Colony.members(server))
            if (!member.online())
                Colony.remove(server, member.id());
    }
}
