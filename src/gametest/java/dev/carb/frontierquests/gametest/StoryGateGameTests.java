package dev.carb.frontierquests.gametest;

import com.mojang.authlib.GameProfile;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.FrontierQuestsApi;
import dev.carb.frontierquests.api.event.ChapterOpenedEvent;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.progress.StoryProgress;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.story.Stories;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The chapter gate (fase 2 of the chapters, design/html/analisi-questline.html) over the quests of test_story_gate.json.
 * The story is global, so each story lives in a batch of its own (batches run one after the other), set before the
 * batch and taken away after it: no other test ever sees it.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class StoryGateGameTests {
    private static final String GATE = "frontier_quests_story_gate", TOWN = "frontier_quests_story_town",
            GROW = "frontier_quests_story_grow";
    private static final String G = "test_gate/", T = "test_gate_town/", W = "test_gate_grow/";
    private static final String NPC = "test_gate_npc", LATE = "test_gate_late_npc", TOWN_NPC = "test_gate_town_npc",
            GROW_NPC = "test_gate_grow_npc";

    /** The chapters opened, by player (a listener added once, it only records). */
    private static final Map<UUID, List<Integer>> OPENED = new ConcurrentHashMap<>();
    private static final AtomicBoolean LISTENING = new AtomicBoolean();

    private static Mission mission(String id, List<String> goals, List<String> includes) {
        return new Mission(id, id, goals, includes);
    }

    private static Mission mission(String id, String... goals) {
        return mission(id, List.of(goals), List.of());
    }

    private static Chapter chapter(String id, List<String> opens, Mission... missions) {
        return new Chapter(id, id, opens, List.of(missions));
    }

    /** Prologue (start, extra left behind), a fork with a choice, then a goal that waits for a branch of a far giver. */
    static final Story GATE_STORY = new Story(true, List.of(
            chapter("gate_start", List.of(NPC), mission("gate_m_start", List.of(G + "start"), List.of(G + "extra"))),
            chapter("gate_fork", List.of(), mission("gate_m_second", G + "second"), mission("gate_m_fork", G + "left", G + "right")),
            chapter("gate_either", List.of(LATE), mission("gate_m_either", G + "either"))));

    static final Story TOWN_STORY = new Story(true, List.of(
            chapter("town_first", List.of(TOWN_NPC), mission("town_m_first", T + "first")),
            chapter("town_second", List.of(), mission("town_m_second", List.of(T + "together"), List.of(T + "turn")))));

    static final Story GROW_V1 = new Story(true, List.of(
            chapter("grow_a", List.of(GROW_NPC), mission("grow_m_a", W + "one")),
            chapter("grow_b", List.of(), mission("grow_m_b", W + "three"))));

    @BeforeBatch(batch = GATE)
    public static void gateStory(ServerLevel level) {
        listen();
        Stories.set(GATE_STORY);
    }

    @AfterBatch(batch = GATE)
    public static void gateDone(ServerLevel level) {
        Stories.set(Story.EMPTY);
    }

    @BeforeBatch(batch = TOWN)
    public static void townStory(ServerLevel level) {
        Stories.set(TOWN_STORY);
    }

    @AfterBatch(batch = TOWN)
    public static void townDone(ServerLevel level) {
        Stories.set(Story.EMPTY);
    }

    @BeforeBatch(batch = GROW)
    public static void growStory(ServerLevel level) {
        Stories.set(GROW_V1);
    }

    @AfterBatch(batch = GROW)
    public static void growDone(ServerLevel level) {
        Stories.set(Story.EMPTY);
    }

    private static void listen() {
        if (LISTENING.compareAndSet(false, true))
            NeoForge.EVENT_BUS.addListener(ChapterOpenedEvent.class,
                    e -> OPENED.computeIfAbsent(e.getOwner(), k -> new CopyOnWriteArrayList<>()).add(e.getNumber()));
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
    }

    private static int chapter(ServerPlayer player) {
        return FrontierQuestsApi.get().chapter(player.server, player.getUUID());
    }

    private static void done(GameTestHelper helper, ServerPlayer player, String id) {
        helper.assertValueEqual(QuestStates.accept(player, id), AcceptResult.OK, "takes " + id);
        QuestStates.complete(player, id);
    }

    private static void status(GameTestHelper helper, ServerPlayer player, String id, QuestStatus expected, String why) {
        helper.assertValueEqual(QuestStates.status(player, id), expected, why + " (" + id + ")");
    }

    /** A quest of chapter 1 is closed in the prologue and offered once its goals are done; the chapter opened is told. */
    @GameTest(template = "empty", batch = GATE)
    public static void laterChapterOpensWhenGoalsAreDone(GameTestHelper helper) {
        ServerPlayer p = player(helper, "fq-gate-1");
        helper.assertValueEqual(chapter(p), 0, "a new player is in the prologue");
        status(helper, p, G + "start", QuestStatus.OFFERED, "the prologue's goal");
        status(helper, p, G + "second", QuestStatus.LOCKED, "a quest of the next chapter is closed");
        status(helper, p, G + "late_side", QuestStatus.LOCKED, "a giver opened by a later chapter offers nothing");
        status(helper, p, G + "far_side", QuestStatus.LOCKED, "a giver no chapter opens offers nothing");
        status(helper, p, G + "chapter_side", QuestStatus.LOCKED, "a side job of a later chapter, its giver open");
        done(helper, p, G + "start");
        helper.assertValueEqual(chapter(p), 1, "the goals done: the next chapter");
        helper.assertValueEqual(OPENED.get(p.getUUID()), List.of(1), "the opening is told once");
        status(helper, p, G + "second", QuestStatus.OFFERED, "the chapter's quest is offered");
        status(helper, p, G + "extra", QuestStatus.OFFERED, "a quest left behind in a chapter passed stays offered");
        status(helper, p, G + "chapter_side", QuestStatus.OFFERED, "the side job comes out with its chapter");
        helper.succeed();
    }

    /** The "chapter" field is read and checked: a side job is listed by its chapter, a chapter no story has is reported. */
    @GameTest(template = "empty", batch = GATE)
    public static void sideChapterIsIndexed(GameTestHelper helper) {
        var index = Quests.book().story();
        helper.assertValueEqual(index.sideChapterOf(G + "chapter_side"), 1, "let out by chapter 1");
        helper.assertTrue(index.sideQuestsOf(1).contains(G + "chapter_side"), "listed with its chapter");
        helper.assertValueEqual(index.sideChapterOf(G + "extra"), Story.NO_CHAPTER, "no field, no side chapter");
        var other = dev.carb.frontierquests.story.StoryIndex.build(TOWN_STORY, Quests.book(), change -> java.util.Optional.empty());
        helper.assertTrue(other.issues().stream().anyMatch(i -> i.where().equals(G + "chapter_side")
                && i.message().contains("no chapter of the story")), "a chapter id no story has is reported: " + other.issues());
        helper.succeed();
    }

    /** The other way of a choice counts as done; a quest taken as a mission stays one after the chapter changes. */
    @GameTest(template = "empty", batch = GATE)
    public static void otherWayOfAChoiceCountsAsDone(GameTestHelper helper) {
        ServerPlayer p = player(helper, "fq-gate-2");
        done(helper, p, G + "start");
        helper.assertValueEqual(QuestStates.accept(p, G + "second"), AcceptResult.OK, "takes the chapter's quest");
        helper.assertTrue(QuestStates.state(p, Quests.book().quest(G + "second")).mission(), "taken as a mission");
        done(helper, p, G + "left");
        helper.assertValueEqual(chapter(p), 1, "the second goal still open");
        QuestStates.complete(p, G + "second");
        helper.assertValueEqual(chapter(p), 2, "right was closed by the choice: the chapter is done");
        helper.assertTrue(QuestStates.state(p, Quests.book().quest(G + "second")).mission(), "still a mission afterwards");
        helper.assertTrue(StoryProgress.settled(Quests.book(), QuestProgress.get(p.server), p.getUUID(), G + "right"),
                "the way not taken is settled");
        status(helper, p, G + "late_side", QuestStatus.OFFERED, "the giver opened by chapter 2 offers now");
        helper.succeed();
    }

    /** A goal reached by a branch of requires_any: the branch's giver is opened by no chapter, the goal still needs it. */
    @GameTest(template = "empty", batch = GATE)
    public static void branchOfRequiresAnyStaysOpenForTheGoal(GameTestHelper helper) {
        ServerPlayer p = player(helper, "fq-gate-3");
        status(helper, p, G + "far_root", QuestStatus.LOCKED, "no chapter needs it yet");
        done(helper, p, G + "start");
        done(helper, p, G + "second");
        done(helper, p, G + "right");
        helper.assertValueEqual(chapter(p), 2, "at the chapter of the goal");
        status(helper, p, G + "either", QuestStatus.LOCKED, "no branch done yet");
        status(helper, p, G + "far_root", QuestStatus.OFFERED, "what a branch needs is open for the goal");
        status(helper, p, G + "branch_other", QuestStatus.OFFERED, "every branch is open while none is done");
        status(helper, p, G + "far_side", QuestStatus.LOCKED, "the rest of that giver stays closed");
        done(helper, p, G + "far_root");
        done(helper, p, G + "branch_far");
        done(helper, p, G + "either");
        helper.assertValueEqual(chapter(p), 3, "past the last chapter written");
        status(helper, p, G + "far_side", QuestStatus.LOCKED, "past the end, a giver no chapter opens stays closed");
        helper.assertValueEqual(OPENED.get(p.getUUID()), List.of(1, 2, 3), "each chapter told, the last one past the end");
        helper.succeed();
    }

    /** Two players at different chapters: a together and a one_at_a_time quest open for both once one of them got there. */
    @GameTest(template = "empty", batch = TOWN)
    public static void townQuestsFollowTheFurthestPlayer(GameTestHelper helper) {
        ServerPlayer a = player(helper, "fq-town-a"), b = player(helper, "fq-town-b");
        status(helper, b, T + "together", QuestStatus.LOCKED, "nobody reached its chapter");
        status(helper, b, T + "turn", QuestStatus.LOCKED, "nobody reached its chapter");
        done(helper, a, T + "first");
        helper.assertValueEqual(chapter(a), 1, "a moved on");
        helper.assertValueEqual(chapter(b), 0, "b did not");
        status(helper, b, T + "together", QuestStatus.OFFERED, "a together quest opens for b too");
        status(helper, b, T + "turn", QuestStatus.OFFERED, "one at a time, the same");
        helper.assertValueEqual(QuestStates.accept(b, T + "together"), AcceptResult.OK, "b takes it from the prologue");
        helper.assertValueEqual(chapter(b), 0, "taking it does not move b's chapter");
        helper.succeed();
    }

    /** The chapter is saved by id: it does not go down when a passed chapter gets a new goal, nor when one is put before it. */
    @GameTest(template = "empty", batch = GROW)
    public static void chapterNeverGoesDown(GameTestHelper helper) {
        ServerPlayer p = player(helper, "fq-grow");
        try {
            done(helper, p, W + "one");
            helper.assertValueEqual(chapter(p), 1, "the prologue done");
            Stories.set(new Story(true, List.of(
                    chapter("grow_a", List.of(GROW_NPC), mission("grow_m_a", W + "one", W + "two")),
                    chapter("grow_b", List.of(), mission("grow_m_b", W + "three")))));
            post(p);
            helper.assertValueEqual(chapter(p), 1, "a new goal in the prologue does not take the player back");
            status(helper, p, W + "two", QuestStatus.OFFERED, "the new goal is offered as a quest left behind");
            status(helper, p, W + "three", QuestStatus.OFFERED, "the chapter reached keeps going");
            Story inserted = new Story(true, List.of(
                    chapter("grow_a", List.of(GROW_NPC), mission("grow_m_a", W + "one", W + "two")),
                    chapter("grow_new", List.of(), mission("grow_m_new", W + "four")),
                    chapter("grow_b", List.of(), mission("grow_m_b", W + "three"))));
            Stories.set(inserted);
            post(p);
            helper.assertValueEqual(chapter(p), 2, "a chapter put before the one reached: the player stays in it");
            done(helper, p, W + "three");
            helper.assertValueEqual(chapter(p), 3, "past the last chapter");
            Stories.set(new Story(true, List.of(inserted.chapters().get(0), inserted.chapters().get(1), inserted.chapters().get(2),
                    chapter("grow_c", List.of(), mission("grow_m_c", W + "five")))));
            post(p);
            helper.assertValueEqual(chapter(p), 3, "a chapter written later: the player reaches it");
            status(helper, p, W + "five", QuestStatus.OFFERED, "its quest is offered");
            status(helper, p, W + "four", QuestStatus.OFFERED, "the chapter put in between is a chapter passed");
        } finally {
            Stories.set(GROW_V1);
        }
        helper.succeed();
    }

    /** What a login or a /reload does: every player brought to his chapter. */
    private static void post(ServerPlayer p) {
        StoryProgress.post(StoryProgress.advanceAll(p.server, QuestProgress.get(p.server)));
    }
}
