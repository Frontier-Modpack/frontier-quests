package dev.carb.frontierquests.gametest;

import com.mojang.authlib.GameProfile;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.OfferLines;
import dev.carb.frontierquests.api.event.ChapterOpenedEvent;
import dev.carb.frontierquests.api.event.QuestOfferedEvent;
import dev.carb.frontierquests.api.quest.AbandonResult;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.api.view.StoryView;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.progress.SideLimit;
import dev.carb.frontierquests.progress.StoryProgress;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.story.Stories;
import dev.carb.frontierquests.view.JournalView;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The journal of the story (fase 4 of the chapters, design/html/analisi-questline.html): the story part of the journal
 * view (chapter reached, missions, who has the next step, never a later chapter nor a step held back), dropping a quest
 * (a mission stays, a side quest goes even with {@code main}) and the toasts of a companion moved on by a choice of
 * the town. Over the quests of test_story_journal.json; each story lives in a batch of its own.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class StoryJournalGameTests {
    private static final String JOURNAL = "frontier_quests_story_journal", TOWN = "frontier_quests_story_journal_town";
    private static final String S = "test_sj/", T = "test_sj_town/";
    private static final String NPC = "test_sj_npc", TWO = "test_sj_two", TOWN_NPC = "test_sj_town_npc";

    private static final List<QuestOfferedEvent> OFFERED = new CopyOnWriteArrayList<>();
    private static final List<ChapterOpenedEvent> CHAPTERS = new CopyOnWriteArrayList<>();
    private static final AtomicBoolean LISTENING = new AtomicBoolean();

    /** Two missions (two steps then a goal; one quest of another giver), then a chapter of one. */
    static final Story JOURNAL_STORY = new Story(true, List.of(
            new Chapter("sj_start", "Start Here", List.of(NPC, TWO, "test_sj_side", "test_sj_side2"), List.of(
                    new Mission("sj_m1", "First Mission", List.of(S + "m1_goal"), List.of()),
                    new Mission("sj_m2", "Second Mission", List.of(S + "m2_goal"), List.of()))),
            new Chapter("sj_next", "The Secret Next", List.of(), List.of(
                    new Mission("sj_m_next", "Hidden Mission", List.of(S + "next_goal"), List.of())))));

    /** The town's choice closes the first chapter for everybody; the second has a quest of its own. */
    static final Story TOWN_STORY = new Story(true, List.of(
            new Chapter("sj_town_first", "sj_town_first", List.of(TOWN_NPC), List.of(
                    new Mission("sj_town_m_first", "sj_town_m_first", List.of(T + "path_b"), List.of(T + "path_a")))),
            new Chapter("sj_town_second", "sj_town_second", List.of(), List.of(
                    new Mission("sj_town_m_second", "sj_town_m_second", List.of(T + "after"), List.of())))));

    @BeforeBatch(batch = JOURNAL)
    public static void journalStory(ServerLevel level) {
        limits(true);
        Stories.set(JOURNAL_STORY);
        forgetEarlierRuns(level.getServer());
    }

    @AfterBatch(batch = JOURNAL)
    public static void journalDone(ServerLevel level) {
        Stories.set(Story.EMPTY);
        limits(false);
    }

    @BeforeBatch(batch = TOWN)
    public static void townStory(ServerLevel level) {
        if (LISTENING.compareAndSet(false, true)) {
            NeoForge.EVENT_BUS.addListener(QuestOfferedEvent.class, OFFERED::add);
            NeoForge.EVENT_BUS.addListener(ChapterOpenedEvent.class, CHAPTERS::add);
        }
        limits(true);
        Stories.set(TOWN_STORY);
        forgetEarlierRuns(level.getServer());
    }

    @AfterBatch(batch = TOWN)
    public static void townDone(ServerLevel level) {
        Stories.set(Story.EMPTY);
        limits(false);
    }

    /** The test world is kept between runs: forgets the test quests and chapters of the players of earlier runs. */
    private static void forgetEarlierRuns(MinecraftServer server) {
        QuestProgress prog = QuestProgress.get(server);
        List<String> ids = Quests.book().quests().stream().map(Quest::id)
                .filter(id -> id.startsWith(S) || id.startsWith(T)).toList();
        for (UUID owner : List.copyOf(prog.ownerIds())) {
            boolean had = false;
            for (String id : ids)
                had |= QuestStates.reset(server, owner, id);
            if (had)
                StoryProgress.set(server, owner, 0);
        }
    }

    /** The limits Frontier sets at startup: one side offer per giver, one side quest under way per giver. */
    private static void limits(boolean on) {
        OfferLines.setOnePerGiver(on);
        SideLimit.setPerGiver(on ? 1 : 0);
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
    }

    private static void accept(GameTestHelper helper, ServerPlayer p, String id) {
        helper.assertValueEqual(QuestStates.accept(p, id), AcceptResult.OK, "takes " + id);
    }

    private static void done(GameTestHelper helper, ServerPlayer p, String id) {
        accept(helper, p, id);
        QuestStates.complete(p, id);
    }

    private static QuestView page(ServerPlayer p, String id) {
        return JournalView.of(p).quests().stream().filter(v -> v.id().equals(id)).findFirst().orElseThrow();
    }

    /** The chapter reached and its missions; who has the next step, never the quest; nothing of the chapter after. */
    @GameTest(template = "empty", batch = JOURNAL)
    public static void journalShowsTheChapterReached(GameTestHelper helper) {
        ServerPlayer p = player(helper, "fq-sj-view");
        StoryView story = JournalView.of(p).story();
        helper.assertTrue(story.present() && !story.beyondWritten(), "a story part");
        helper.assertValueEqual(story.number(), 0, "the prologue");
        helper.assertValueEqual(story.chapter().key(), "story.frontier_quests.chapter.sj_start", "the chapter's key");
        helper.assertValueEqual(story.chapter().english(), "Start Here", "and its English");
        helper.assertValueEqual(story.parts().size(), 2, "two missions");
        StoryView.Part first = story.parts().get(0), second = story.parts().get(1);
        helper.assertValueEqual(first.title().key(), "story.frontier_quests.mission.sj_m1", "the first mission");
        helper.assertTrue(first.quests().isEmpty() && first.givers().equals(List.of(NPC)), "nothing under way: who has the next step");
        helper.assertTrue(second.givers().equals(List.of(TWO)), "the other mission's giver");
        helper.assertTrue(story.past().isEmpty(), "no chapter closed");
        helper.assertFalse(story.toString().contains("sj_next") || story.toString().contains("Secret")
                || story.toString().contains("Hidden"), "nothing of the next chapter");
        helper.assertFalse(story.toString().contains("m1_b"), "the step held back is not there");

        accept(helper, p, S + "m1_a");
        story = JournalView.of(p).story();
        helper.assertValueEqual(story.parts().get(0).quests(), List.of(S + "m1_a"), "the step under way in its mission");
        helper.assertTrue(story.parts().get(0).givers().isEmpty(), "no next step while one is under way");
        helper.assertTrue(page(p, S + "m1_a").dyn().mission(), "the page is a mission");

        QuestStates.complete(p, S + "m1_a");
        done(helper, p, S + "m1_b");
        done(helper, p, S + "m1_goal");
        story = JournalView.of(p).story();
        helper.assertTrue(story.parts().get(0).done(), "the first mission done");
        helper.assertTrue(story.parts().get(0).givers().isEmpty(), "no next step");
        helper.assertTrue(story.parts().get(0).quests().contains(S + "m1_goal"), "its quests done, to read again");
        done(helper, p, S + "m2_goal");
        story = JournalView.of(p).story();
        helper.assertValueEqual(story.number(), 1, "the next chapter reached");
        helper.assertValueEqual(story.chapter().key(), "story.frontier_quests.chapter.sj_next", "its title now");
        helper.assertValueEqual(story.past().size(), 1, "the prologue closed");
        StoryView.Past prologue = story.past().get(0);
        helper.assertValueEqual(prologue.title().key(), "story.frontier_quests.chapter.sj_start", "by its title");
        helper.assertValueEqual(prologue.missions().size(), 2, "with its two missions");
        StoryView.Part m1 = prologue.missions().get(0);
        helper.assertTrue(m1.done() && m1.title().key().equals("story.frontier_quests.mission.sj_m1"), "the first one, done");
        helper.assertTrue(m1.quests().containsAll(List.of(S + "m1_a", S + "m1_b", S + "m1_goal")), "with its quests completed, to read again");
        helper.succeed();
    }

    /** A mission cannot be dropped; a side quest can, one with main too. */
    @GameTest(template = "empty", batch = JOURNAL)
    public static void missionsStaySideQuestsGo(GameTestHelper helper) {
        ServerPlayer p = player(helper, "fq-sj-drop");
        accept(helper, p, S + "m1_a");
        helper.assertValueEqual(QuestStates.abandon(p, S + "m1_a"), AbandonResult.MAIN_QUEST, "a mission stays");
        accept(helper, p, S + "side_main");
        QuestView side = page(p, S + "side_main");
        helper.assertTrue(side.info().main() && !side.dyn().mission(), "main in the file, a side quest for the story");
        helper.assertTrue(side.info().abandonable(side.dyn()), "the journal offers to drop it");
        helper.assertFalse(page(p, S + "m1_a").info().abandonable(page(p, S + "m1_a").dyn()), "not the mission");
        helper.assertValueEqual(QuestStates.abandon(p, S + "side_main"), AbandonResult.OK, "a side quest with main goes");
        accept(helper, p, S + "side_plain");
        helper.assertValueEqual(QuestStates.abandon(p, S + "side_plain"), AbandonResult.OK, "a plain side quest goes");
        helper.assertFalse(JournalView.of(p).story().toString().contains("side_"), "side quests are not in the story part");
        helper.succeed();
    }

    /** A companion moved on by somebody else's choice of the town hears of the chapter and of its quests. */
    @GameTest(template = "empty", batch = TOWN)
    public static void companionMovedByTheTownGetsHisToasts(GameTestHelper helper) {
        ServerPlayer a = helper.makeMockServerPlayerInLevel(), b = helper.makeMockServerPlayerInLevel();
        OFFERED.clear();
        CHAPTERS.clear();
        done(helper, a, T + "path_a");
        helper.assertValueEqual(StoryProgress.reached(QuestProgress.get(b.server), b.getUUID()), 1, "the choice moved b on");
        helper.assertTrue(CHAPTERS.stream().anyMatch(e -> e.getOwner().equals(b.getUUID()) && e.getNumber() == 1),
                "b reached the chapter");
        helper.assertTrue(OFFERED.stream().anyMatch(e -> e.getOwner().equals(b.getUUID()) && e.getQuest().id().equals(T + "after")),
                "b is told of his chapter's quest");
        helper.assertValueEqual(OFFERED.stream().filter(e -> e.getOwner().equals(a.getUUID()) && e.getQuest().id().equals(T + "after"))
                .count(), 1L, "a is told once");
        helper.succeed();
    }
}
