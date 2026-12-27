package dev.carb.frontierquests.gametest;

import com.mojang.authlib.GameProfile;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.FrontierQuestsApi;
import dev.carb.frontierquests.api.OfferLines;
import dev.carb.frontierquests.api.event.QuestOfferedEvent;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.progress.SideLimit;
import dev.carb.frontierquests.progress.StoryProgress;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.runtime.QuestRuntime;
import dev.carb.frontierquests.story.Stories;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The offers of the story: the yellow missions, one side
 * offer per giver, at most one side quest under way per giver and none in all, the toast of the
 * town's quests for the companions. Over the quests of test_story_offers.json and test_story_offers_more.json (giver F
 * has a side quest in each line, so its line does not hold the other back); each story lives in a batch of its own,
 * with the limits Frontier turns on.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class StoryOfferGameTests {
    private static final String OFFERS = "frontier_quests_story_offers", TOWN = "frontier_quests_story_offers_town";
    private static final String S = "test_so/", T = "test_so_town/";
    private static final String NPC = "test_so_npc", A = "test_so_a", B = "test_so_b", C = "test_so_c", D = "test_so_d",
            E = "test_so_e", F = "test_so_f", G = "test_so_g";

    private static final List<QuestOfferedEvent> OFFERED = new CopyOnWriteArrayList<>();
    private static final AtomicBoolean LISTENING = new AtomicBoolean();

    private static Mission mission(String id, String... goals) {
        return new Mission(id, id, List.of(goals), List.of());
    }

    /** Three missions (two steps side by side, one quest, a goal behind two branches), then a chapter of one. */
    static final Story OFFER_STORY = new Story(true, List.of(
            new Chapter("so_start", "so_start", List.of(NPC, A, B, C, D, E, F, G),
                    List.of(mission("so_m1", S + "m1_goal"), mission("so_m2", S + "m2_goal"), mission("so_m3", S + "m3_goal"))),
            new Chapter("so_next", "so_next", List.of(), List.of(mission("so_m_next", S + "next_goal"),
                    mission("so_m_keys", S + "keys_goal", S + "key_1", S + "key_2"), mission("so_m_mill", S + "mill_goal")))));

    /** The town's story: a quest together in the second chapter, three givers of side quests. */
    static final Story TOWN_STORY = new Story(true, List.of(
            new Chapter("so_town_first", "so_town_first", List.of("test_so_town_npc", "test_so_town_s1", "test_so_town_s2",
                    "test_so_town_s3"), List.of(mission("so_town_m_first", T + "first"))),
            new Chapter("so_town_second", "so_town_second", List.of(),
                    List.of(new Mission("so_town_m_second", "so_town_m_second", List.of(T + "second"), List.of(T + "together"))))));

    @BeforeBatch(batch = OFFERS)
    public static void offerStory(ServerLevel level) {
        limits(true);
        Stories.set(OFFER_STORY);
        forgetEarlierRuns(level.getServer());
    }

    @AfterBatch(batch = OFFERS)
    public static void offerDone(ServerLevel level) {
        Stories.set(Story.EMPTY);
        limits(false);
    }

    @BeforeBatch(batch = TOWN)
    public static void townStory(ServerLevel level) {
        if (LISTENING.compareAndSet(false, true))
            NeoForge.EVENT_BUS.addListener(QuestOfferedEvent.class, OFFERED::add);
        limits(true);
        SideLimit.set(3);    // the engine's limit in all, which Frontier leaves off: a quest together goes past it too
        Stories.set(TOWN_STORY);
        forgetEarlierRuns(level.getServer());
    }

    @AfterBatch(batch = TOWN)
    public static void townDone(ServerLevel level) {
        Stories.set(Story.EMPTY);
        limits(false);
    }

    /**
     * The test world is kept between runs and its players are new each time: the players of an earlier run still hold a
     * quest done one at a time, or keep the town in the second chapter. Forgets their test quests and chapters.
     */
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

    /** The limits Frontier sets at startup: one side offer per giver, one side quest under way per giver, none in all. */
    private static void limits(boolean on) {
        OfferLines.setOnePerGiver(on);
        SideLimit.setPerGiver(on ? 1 : 0);
        SideLimit.set(0);
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
    }

    private static void accept(GameTestHelper helper, ServerPlayer p, String id, AcceptResult expected, String why) {
        helper.assertValueEqual(QuestStates.accept(p, id), expected, why + " (" + id + ")");
    }

    private static void done(GameTestHelper helper, ServerPlayer p, String id) {
        accept(helper, p, id, AcceptResult.OK, "takes");
        QuestStates.complete(p, id);
    }

    private static Set<String> shown(ServerPlayer p, String giver) {
        return QuestStates.offered(p, giver).stream().map(Quest::id).collect(Collectors.toSet());
    }

    private static boolean mission(ServerPlayer p, String id) {
        return QuestStates.isMission(p, Quests.book().quest(id));
    }

    /** One yellow per mission, the next step on offer, none while one is under way; the branches of requires_any too. */
    @GameTest(template = "empty", batch = OFFERS)
    public static void yellowIsOneStepPerMission(GameTestHelper helper) {
        ServerPlayer p = player(helper, "fq-so-yellow");
        helper.assertValueEqual(QuestStates.missionOffers(p), Set.of(S + "m1_a", S + "m2_goal", S + "br_x", S + "br_y"),
                "one step per mission, and every branch while none is done");
        helper.assertValueEqual(QuestStates.status(p, S + "m1_b"), QuestStatus.OFFERED, "the second step is open...");
        helper.assertFalse(shown(p, NPC).contains(S + "m1_b"), "... but waits for its turn");
        helper.assertFalse(QuestStates.reachableNow(p, Quests.book().quest(S + "m1_b")), "and cannot be taken from the giver");
        helper.assertTrue(shown(p, NPC).containsAll(Set.of(S + "m1_a", S + "m2_goal")), "two missions of one giver, both in front");
        helper.assertTrue(mission(p, S + "m1_a") && !mission(p, S + "m1_b"), "the yellow is the step in front");
        accept(helper, p, S + "m1_a", AcceptResult.OK, "takes the step");
        helper.assertTrue(QuestStates.state(p, Quests.book().quest(S + "m1_a")).mission(), "taken as a mission");
        helper.assertValueEqual(QuestStates.missionOffers(p), Set.of(S + "m2_goal", S + "br_x", S + "br_y"),
                "nothing new from a mission with a step under way");
        QuestStates.complete(p, S + "m1_a");
        helper.assertTrue(QuestStates.missionOffers(p).contains(S + "m1_b"), "the step done: the next one is yellow");
        done(helper, p, S + "br_y");
        helper.assertFalse(QuestStates.missionOffers(p).contains(S + "br_x"), "a branch done: the other is not yellow any more");
        helper.assertTrue(QuestStates.missionOffers(p).contains(S + "m3_goal"), "and the goal is");
        helper.succeed();
    }

    /**
     * The works of a mine wait their turn like any side quest until the claim is registered, by anybody; from then on they
     * are the giver's offer, before the others and also with one of his line under way.
     */
    @GameTest(template = "empty", batch = OFFERS)
    public static void theWorksOfAClaimGoFirst(GameTestHelper helper) {
        ServerPlayer p = player(helper, "fq-so-claim"), busy = player(helper, "fq-so-claim-busy");
        ResourceLocation claim = ResourceLocation.parse("frontier_quests:test_so/claim");
        QuestRuntime.setCounter(p.server, claim, 0);
        helper.assertValueEqual(shown(p, G), Set.of(S + "g1"), "no claim: the first of the book");
        accept(helper, busy, S + "g1", AcceptResult.OK, "a side quest of the same line");
        helper.assertTrue(shown(busy, G).isEmpty(), "it holds the rest of its line, the works too");
        QuestRuntime.setCounter(p.server, claim, 1);
        helper.assertValueEqual(shown(p, G), Set.of(S + "g_works"), "the claim registered: the works come forward, the others go back");
        helper.assertTrue(QuestStates.waiting(p, G).isEmpty(), "and the others are not shown behind them");
        helper.assertValueEqual(shown(busy, G), Set.of(S + "g_works"), "a quest of the line under way does not hold them");
        accept(helper, p, S + "g_works", AcceptResult.OK, "they can be taken");
        QuestRuntime.setCounter(p.server, claim, 0);
        helper.succeed();
    }

    /** A giver shows one side offer at a time; the next comes once it is done. Repeatables are not counted. */
    @GameTest(template = "empty", batch = OFFERS)
    public static void oneSideOfferPerGiver(GameTestHelper helper) {
        ServerPlayer p = player(helper, "fq-so-giver");
        Set<String> front = shown(p, A);
        helper.assertTrue(front.contains(S + "a_daily"), "the daily is always in front");
        helper.assertValueEqual(front.size(), 2, "one side offer besides the daily: " + front);
        helper.assertTrue(QuestStates.waiting(p, A).isEmpty(), "the other side offer does not wait behind: it is held");
        String first = front.contains(S + "a1") ? S + "a1" : S + "a2", other = first.equals(S + "a1") ? S + "a2" : S + "a1";
        helper.assertFalse(QuestStates.reachableNow(p, Quests.book().quest(other)), "the held one cannot be taken");
        done(helper, p, first);
        helper.assertTrue(shown(p, A).contains(other), "the first done: the other comes forward");
        helper.succeed();
    }

    /**
     * One side quest under way per giver, with no limit in all: side quests of four givers are taken together; the second
     * of a giver is held (no offer, no sign) and refused until the first is closed; dailies, parts, together quests and
     * missions go on.
     */
    @GameTest(template = "empty", batch = OFFERS)
    public static void oneSideQuestPerGiver(GameTestHelper helper) {
        ServerPlayer p = player(helper, "fq-so-cap");
        accept(helper, p, S + "b1", AcceptResult.OK, "a side quest of B");
        accept(helper, p, S + "c_turn", AcceptResult.OK, "one of C, done one at a time: it counts like the others");
        accept(helper, p, S + "d1", AcceptResult.OK, "one of D");
        String firstOfF = shown(p, F).contains(S + "f1") ? S + "f1" : S + "f2";
        String otherOfF = firstOfF.equals(S + "f1") ? S + "f2" : S + "f1";
        helper.assertValueEqual(shown(p, F), Set.of(firstOfF), "F shows one side offer at a time");
        accept(helper, p, firstOfF, AcceptResult.OK, "one of F, a fourth in all");
        helper.assertValueEqual(QuestStates.sideQuests(p), 4, "four side quests under way");
        helper.assertFalse(QuestStates.sideFull(p), "no limit in all");
        helper.assertValueEqual(QuestStates.sideQuests(p, F), 1, "one of F");
        helper.assertTrue(QuestStates.giverFull(p, F), "F is at its limit");
        helper.assertFalse(QuestStates.giverFull(p, A), "A is not");
        helper.assertTrue(shown(p, F).isEmpty(), "F's other quest, of another line, is held: no offer, no sign");
        helper.assertTrue(QuestStates.waiting(p, F).isEmpty(), "and it does not wait behind either");
        accept(helper, p, otherOfF, AcceptResult.SIDE_FULL, "a second side quest of F is refused");
        helper.assertTrue(shown(p, A).stream().anyMatch(id -> id.equals(S + "a1") || id.equals(S + "a2")),
                "the other givers keep offering theirs");
        accept(helper, p, S + "a1", AcceptResult.OK, "a fifth, of A");
        accept(helper, p, S + "a2", AcceptResult.SIDE_FULL, "a second of A is refused");
        accept(helper, p, S + "a_daily", AcceptResult.OK, "a daily is outside the limit");
        accept(helper, p, S + "b_part", AcceptResult.OK, "the part of a quest under way is outside the limit");
        accept(helper, p, S + "e_together", AcceptResult.OK, "a together quest waits for everybody: outside the limit");
        accept(helper, p, S + "e1", AcceptResult.OK, "and it does not hold its giver's side quest");
        accept(helper, p, S + "m2_goal", AcceptResult.OK, "a mission is outside the limit");
        helper.assertValueEqual(QuestStates.sideQuests(p), 6, "six side quests, one per giver");
        QuestStates.complete(p, firstOfF);
        helper.assertFalse(QuestStates.giverFull(p, F), "F's closed: room again with F");
        helper.assertValueEqual(shown(p, F), Set.of(otherOfF), "F's other side offer is back");
        accept(helper, p, otherOfF, AcceptResult.OK, "and it is taken");
        helper.succeed();
    }

    /** A step under way that has come to require another, after an update of the quests, does not keep that one from being offered. */
    @GameTest(template = "empty", batch = OFFERS)
    public static void aStepUnderWayLetsItsRequirementsOn(GameTestHelper helper) {
        ServerPlayer p = player(helper, "fq-so-late");
        QuestStates.give(p, S + "m1_goal", true);
        helper.assertValueEqual(QuestStates.status(p, S + "m1_goal"), QuestStatus.ACTIVE, "under way without the step before");
        helper.assertTrue(QuestStates.missionOffers(p).contains(S + "m1_a"), "the step before is offered with it");
        accept(helper, p, S + "m1_a", AcceptResult.OK, "and can be taken");
        helper.assertTrue(QuestStates.takeBack(p.server, p.getUUID(), S + "m1_goal"), "nothing done yet: it can be taken back");
        helper.assertValueEqual(QuestStates.status(p, S + "m1_goal"), QuestStatus.LOCKED, "and waits for what it requires");
        QuestStates.complete(p, S + "m1_a");
        done(helper, p, S + "m1_b");
        accept(helper, p, S + "m1_goal", AcceptResult.OK, "taken again in its turn");
        helper.assertFalse(QuestStates.takeBack(p.server, p.getUUID(), S + "m1_goal"), "all it requires is done: it stays");
        helper.succeed();
    }

    /** A quest taken as a mission stays out of the limit after the chapter changes; one left behind is a side quest. */
    @GameTest(template = "empty", batch = OFFERS)
    public static void missionStaysOutOfTheLimit(GameTestHelper helper) {
        ServerPlayer p = player(helper, "fq-so-kept");
        accept(helper, p, S + "m1_a", AcceptResult.OK, "takes a mission");
        helper.assertValueEqual(StoryProgress.set(p.server, p.getUUID(), 1), 1, "moved on to the next chapter by hand");
        helper.assertTrue(mission(p, S + "m1_a"), "still a mission in the next chapter");
        helper.assertValueEqual(QuestStates.sideQuests(p, NPC), 0, "the mission does not count");
        accept(helper, p, S + "m1_b", AcceptResult.OK, "a quest left behind, needed by no goal now...");
        helper.assertValueEqual(QuestStates.sideQuests(p, NPC), 1, "... is a side quest of its giver");
        accept(helper, p, S + "m2_goal", AcceptResult.SIDE_FULL, "so a second one left behind is refused");
        accept(helper, p, S + "next_goal", AcceptResult.OK, "the chapter's mission of the same giver is taken at the limit");
        helper.succeed();
    }

    /**
     * A step under way that waits for other steps of its mission with a quests task does not hold them back: they are
     * yellow with it.
     */
    @GameTest(template = "empty", batch = OFFERS)
    public static void aStepWaitingForOthersLetsThemOn(GameTestHelper helper) {
        ServerPlayer p = player(helper, "fq-so-keys");
        helper.assertValueEqual(StoryProgress.set(p.server, p.getUUID(), 1), 1, "in the chapter of the keys");
        Set<String> before = QuestStates.missionOffers(p);
        helper.assertTrue(before.contains(S + "keys_goal") && !before.contains(S + "key_1"), "the summary quest in front: " + before);
        accept(helper, p, S + "keys_goal", AcceptResult.OK, "takes the summary quest");
        helper.assertTrue(QuestStates.missionOffers(p).containsAll(Set.of(S + "key_1", S + "key_2")),
                "the two quests it waits for are yellow with it: " + QuestStates.missionOffers(p));
        done(helper, p, S + "key_1");
        done(helper, p, S + "key_2");
        helper.assertTrue(mission(p, S + "key_2"), "done as a mission");
        helper.succeed();
    }

    /**
     * A step under way does not hold back its own parts: what requires it with {@code @active} is yellow with it, while
     * the steps after it still wait (Grist Mill and A Turn of the Crank, which opens the sale of the millstone).
     */
    @GameTest(template = "empty", batch = OFFERS)
    public static void aStepUnderWayBringsItsParts(GameTestHelper helper) {
        ServerPlayer p = player(helper, "fq-so-parts");
        helper.assertValueEqual(StoryProgress.set(p.server, p.getUUID(), 1), 1, "in the chapter of the mill");
        Set<String> before = QuestStates.missionOffers(p);
        helper.assertTrue(before.contains(S + "mill") && !before.contains(S + "crank"), "the step first: " + before);
        accept(helper, p, S + "mill", AcceptResult.OK, "takes the step");
        Set<String> with = QuestStates.missionOffers(p);
        helper.assertTrue(with.contains(S + "crank") && !with.contains(S + "mill_goal"), "its part comes with it: " + with);
        done(helper, p, S + "crank");
        helper.assertTrue(mission(p, S + "crank"), "done as a mission");
        QuestStates.complete(p, S + "mill");
        helper.assertTrue(QuestStates.missionOffers(p).contains(S + "mill_goal"), "then the goal");
        helper.succeed();
    }

    /** A companion opens a chapter: its quests of the town are yellow for the others too, toasted, outside the limit. */
    @GameTest(template = "empty", batch = TOWN)
    public static void townQuestsOfACompanionsChapter(GameTestHelper helper) {
        ServerPlayer a = helper.makeMockServerPlayerInLevel(), b = helper.makeMockServerPlayerInLevel();
        accept(helper, b, T + "side_1", AcceptResult.OK, "b side 1");
        accept(helper, b, T + "side_2", AcceptResult.OK, "b side 2");
        accept(helper, b, T + "side_3", AcceptResult.OK, "b side 3");
        helper.assertTrue(QuestStates.sideFull(b), "b is at the limit");
        OFFERED.clear();
        done(helper, a, T + "first");
        helper.assertValueEqual(FrontierQuestsApi.get().chapter(a.server, a.getUUID()), 1, "a opened the second chapter");
        helper.assertValueEqual(FrontierQuestsApi.get().chapter(b.server, b.getUUID()), 0, "b did not");
        helper.assertTrue(OFFERED.stream().anyMatch(e -> e.getOwner().equals(b.getUUID()) && e.getQuest().id().equals(T + "together")),
                "b is told of the quest together");
        helper.assertTrue(mission(b, T + "together"), "for b it is a mission");
        helper.assertTrue(shown(b, "test_so_town_npc").contains(T + "together"), "in front at the limit");
        helper.assertFalse(shown(b, "test_so_town_npc").contains(T + "second"), "a's own mission is not b's");
        accept(helper, b, T + "together", AcceptResult.OK, "b takes it at the limit");
        helper.assertTrue(QuestStates.state(b, Quests.book().quest(T + "together")).mission(), "taken as a mission");
        helper.succeed();
    }
}
