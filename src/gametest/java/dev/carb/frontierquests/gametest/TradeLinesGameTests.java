package dev.carb.frontierquests.gametest;

import com.mojang.authlib.GameProfile;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.OfferLines;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.api.view.TradesView;
import dev.carb.frontierquests.api.view.TradesView.Kind;
import dev.carb.frontierquests.api.view.TradesView.Step;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.progress.SideLimit;
import dev.carb.frontierquests.progress.StoryProgress;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.story.Stories;
import dev.carb.frontierquests.trade.Trade;
import dev.carb.frontierquests.trade.TradeIndex;
import dev.carb.frontierquests.trade.Trades;
import dev.carb.frontierquests.view.JournalView;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The trades of the journal: the next step of each in its six cases, what never travels, and which
 * quest is of which trade. Over the quests of test_trades.json, with one job under way for each giver as in Frontier.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class TradeLinesGameTests {
    private static final String BATCH = "frontier_quests_trades";
    private static final String T = "test_tr_";

    private static final Story STORY = new Story(true, List.of(
            chapter("tr_start", T + "s/goal0", List.of(T + "s", T + "a", T + "b", T + "c", T + "d", T + "f", T + "g")),
            chapter("tr_next", T + "s/goal1", List.of(T + "later")),
            chapter("tr_third", T + "s/goal2", List.of())));

    private static Chapter chapter(String id, String goal, List<String> opens) {
        return new Chapter(id, id, opens, List.of(new Mission(id + "_m", id + "_m", List.of(goal), List.of())));
    }

    private static Trade trade(String id, String giver, List<String> quests, Trade.Grade... grades) {
        return new Trade(id, "test", id, 0, giver, quests, List.of(), List.of(), List.of(), List.of(), List.of(grades));
    }

    @BeforeBatch(batch = BATCH)
    public static void setUp(ServerLevel level) {
        OfferLines.setOnePerGiver(true);
        SideLimit.setPerGiver(1);
        Stories.set(STORY);
        Trades.set(List.of(
                trade("a", T + "a", List.of(T + "a/*"), new Trade.Grade("a_first", T + "a/one", "A First"), new Trade.Grade("a_last", T + "a/three", "A Last")),
                trade("b", T + "b", List.of(T + "b/*")), trade("c", T + "c", List.of(T + "c/*")), trade("d", T + "c", List.of(T + "d/*")),
                trade("f", T + "f", List.of(T + "f/*")), trade("g", T + "g", List.of(T + "g/*")), trade("h", T + "later", List.of(T + "h/*")),
                trade("i", T + "g", List.of(T + "i/*")), trade("j", T + "f", List.of(T + "j/*")),
                new Trade("k", "test", "k", 0, T + "later", List.of(T + "k/*", T + "y/load"), List.of(T + "y/account"),
                        List.of(), List.of(), List.of(), List.of()),
                trade("l", T + "f", List.of(T + "l/*")),
                trade("s", T + "s", List.of(T + "s/*"))));
    }

    @AfterBatch(batch = BATCH)
    public static void tearDown(ServerLevel level) {
        Trades.set(List.of());
        Stories.set(Story.EMPTY);
        OfferLines.setOnePerGiver(false);
        SideLimit.setPerGiver(0);
    }

    private static ServerPlayer player(GameTestHelper helper) {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fq-trades"));
    }

    private static void accept(GameTestHelper helper, ServerPlayer p, String id) {
        helper.assertValueEqual(QuestStates.accept(p, id), AcceptResult.OK, "takes " + id);
    }

    private static void done(GameTestHelper helper, ServerPlayer p, String id) {
        accept(helper, p, id);
        QuestStates.complete(p, id);
    }

    private static TradesView.Entry entry(ServerPlayer p, String trade) {
        return JournalView.of(p).trades().trades().stream().filter(t -> t.id().equals(trade)).findFirst().orElse(null);
    }

    private static void step(GameTestHelper helper, ServerPlayer p, String trade, Step expected, String why) {
        helper.assertValueEqual(entry(p, trade).step(), expected, "trade " + trade + ", " + why);
    }

    /** Offered: who to talk to. Under way: nothing to add. Then the story holds the next: its chapter, the first of the two. */
    @GameTest(template = "empty", batch = BATCH)
    public static void talkThenWorkThenWait(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        step(helper, p, "a", Step.talk(List.of(T + "a")), "on offer");
        helper.assertValueEqual(entry(p, "a").grade().number(), 0, "no grade yet");
        accept(helper, p, T + "a/one");
        step(helper, p, "a", Step.NONE, "under way");
        helper.assertValueEqual(entry(p, "a").quests(), List.of(T + "a/one"), "its quest of the journal");
        QuestStates.complete(p, T + "a/one");
        step(helper, p, "a", Step.waitFor(1), "the next in chapter 1, the last in chapter 2");
        TradesView.Grade grade = entry(p, "a").grade();
        helper.assertTrue(grade.number() == 1 && grade.of() == 2 && grade.key().equals("title.test.a_first"), "the first of two grades: " + grade);
        StoryProgress.set(p.server, p.getUUID(), 1);
        step(helper, p, "a", Step.talk(List.of(T + "a")), "the chapter came");
        helper.succeed();
    }

    /** A giver the player never met: no row for the trade, and with a quest of it no face of theirs. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aGiverNeverMetShowsNoFace(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        accept(helper, p, T + "a/one");
        Givers.metWhen((player, giver) -> !player.equals(p));
        try {
            helper.assertValueEqual(entry(p, "a").giver(), "", "the face of somebody never met");
            helper.assertTrue(JournalView.of(p).trades().trades().stream().noneMatch(t -> t.id().equals("b")), "a trade of somebody never met");
        } finally {
            Givers.metWhen((player, giver) -> true);
        }
        helper.assertValueEqual(entry(p, "a").giver(), T + "a", "met: their own face");
        helper.succeed();
    }

    /** The giver has another job of his under way: that one first, by its title, which the journal has. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aFullGiverSendsBackToHisJob(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        step(helper, p, "b", Step.talk(List.of(T + "b")), "one of his offers is in front");
        accept(helper, p, T + "x/b_job");
        helper.assertFalse(QuestStates.offeredNow(p, Quests.book().quest(T + "b/job")), "held by the limit");
        step(helper, p, "b", Step.finish(T + "x/b_job"), "held");
        QuestStates.complete(p, T + "x/b_job");
        step(helper, p, "b", Step.talk(List.of(T + "b")), "free again");
        helper.succeed();
    }

    /** A quest two steps behind the work of another trade: whoever offers the first step, then that quest. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theChainNamesWhoHasTheFirstStep(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        step(helper, p, "c", Step.talk(List.of(T + "d")), "the first step is another giver's");
        accept(helper, p, T + "x/c_first");
        step(helper, p, "c", Step.finish(T + "x/c_first"), "the first step is under way");
        QuestStates.complete(p, T + "x/c_first");
        step(helper, p, "c", Step.talk(List.of(T + "c")), "then its own giver");
        helper.succeed();
    }

    /** The quest itself is let out already, but what it needs comes two chapters on. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aRequirementsChapterCounts(GameTestHelper helper) {
        step(helper, player(helper), "d", Step.waitFor(2), "its requirement's chapter");
        helper.succeed();
    }

    /** An order taken from a book is nobody's offer, but who needs it done is sent to the keeper of that trade. */
    @GameTest(template = "empty", batch = BATCH)
    public static void anOrderIsAskedOfTheKeeperOfItsTrade(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        step(helper, p, "i", Step.DONE, "orders are no steps of their own trade");
        step(helper, p, "j", Step.talk(List.of(T + "g")), "the order it needs is in that trade's book");
        helper.succeed();
    }

    /**
     * A long account with the railroad does not show its trade, nor says that it is going on; with the
     * trade there, it stands in it, marked.
     */
    @GameTest(template = "empty", batch = BATCH)
    public static void anAccountSaysNothingOfItsTrade(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        accept(helper, p, T + "y/account");
        helper.assertTrue(entry(p, "k") == null, "an account alone does not show a trade");
        helper.assertTrue(JournalView.of(p).trades().withQuest(T + "y/account") == null, "so it stands with the other work");
        StoryProgress.set(p.server, p.getUUID(), 1);
        helper.assertValueEqual(entry(p, "k").freight(), List.of(T + "y/account"), "the trade is there, the account in it");
        step(helper, p, "k", Step.talk(List.of(T + "c")), "the account under way is no work of the trade");
        done(helper, p, T + "k/work");
        step(helper, p, "k", Step.DONE, "nor does it keep the trade from being done");
        helper.succeed();
    }

    /** A load of another hand named whole by a trade: who needs it done is sent to whoever gives it, not to the keeper. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aLoadIsAskedOfWhoGivesIt(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        step(helper, p, "l", Step.talk(List.of(T + "d")), "the load is taken from its own giver");
        accept(helper, p, T + "y/load");
        helper.assertValueEqual(entry(p, "k").freight(), List.of(), "a single load is a quest of the trade like the others");
        step(helper, p, "l", Step.finish(T + "y/load"), "then it is under way");
        helper.succeed();
    }

    /** Held by a find nobody offers: nothing for now, and no word on what it is. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aFindNobodyOffersIsNothingForNow(GameTestHelper helper) {
        step(helper, player(helper), "f", Step.NOTHING, "a find");
        helper.succeed();
    }

    /** The choice made: the other way and what follows it are no steps, nor is the daily job. */
    @GameTest(template = "empty", batch = BATCH)
    public static void doneWhenOnlyRepeatsAndClosedWaysRemain(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        step(helper, p, "g", Step.talk(List.of(T + "g")), "the choice");
        done(helper, p, T + "g/only");
        step(helper, p, "g", Step.DONE, "only the daily and the closed way are left");
        accept(helper, p, T + "g/daily");
        step(helper, p, "g", Step.DONE, "the daily under way changes nothing");
        helper.succeed();
    }

    /** A trade waits for the story to open its giver; a mission of the story is under way for its trade too. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aTradeShowsOnceItsGiverIsOpen(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        helper.assertTrue(entry(p, "h") == null, "its giver comes in chapter 1");
        accept(helper, p, T + "s/goal0");
        step(helper, p, "s", Step.NONE, "a mission under way");
        helper.assertValueEqual(entry(p, "s").quests(), List.of(T + "s/goal0"), "the journal finds the mission");
        QuestStates.complete(p, T + "s/goal0");
        step(helper, p, "h", Step.talk(List.of(T + "b")), "open, and somebody else has its first quest");
        helper.succeed();
    }

    /** Nothing sent names a quest not taken, and the packet comes back the same. */
    @GameTest(template = "empty", batch = BATCH)
    public static void noQuestNotTakenTravels(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        done(helper, p, T + "a/one");
        accept(helper, p, T + "x/b_job");
        TradesView view = JournalView.of(p).trades();
        for (Quest quest : Quests.book().quests())
            if (quest.id().startsWith(T) && !quest.id().equals(T + "a/one") && !quest.id().equals(T + "x/b_job"))
                helper.assertFalse(view.toString().contains(quest.id()) || view.toString().contains(quest.title()), "leaks " + quest.id());
        helper.assertTrue(view.trades().stream().allMatch(t -> t.step().kind() != Kind.FINISH || t.step().quest().equals(T + "x/b_job")),
                "the only quest named is under way");
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        TradesView.CODEC.encode(buf, view);
        helper.assertValueEqual(TradesView.CODEC.decode(buf), view, "there and back");
        helper.assertValueEqual(JournalView.of(p).trades(), view, "asked again, the same: nothing to send");
        helper.succeed();
    }

    /** One trade for each quest: a whole id wins over a prefix, and the mistakes are reported. */
    @GameTest(template = "empty", batch = BATCH)
    public static void everyQuestHasOneTrade(GameTestHelper helper) {
        Trade wide = trade("wide", T + "a", List.of(T + "a/*", T + "b/*")), narrow = trade("narrow", T + "b", List.of(T + "b/job"));
        TradeIndex good = TradeIndex.build(List.of(wide, narrow), Quests.book());
        helper.assertTrue(good.issues().isEmpty(), "no mistakes: " + good.issues());
        helper.assertValueEqual(good.tradeOf(T + "b/job"), narrow, "the whole id wins");
        helper.assertValueEqual(good.questsOf(wide).size(), 3, "the rest of the prefixes");

        Trade filtered = new Trade("filtered", "test", "filtered", 0, T + "c", List.of(T + "x/*"), List.of(), List.of(T + "d"), List.of(), List.of(), List.of());
        helper.assertValueEqual(TradeIndex.build(List.of(filtered), Quests.book()).questsOf(filtered).size(), 2, "only one giver's");

        List<ValidationIssue> issues = TradeIndex.build(List.of(wide,
                trade("twice", T + "a", List.of(T + "a/*", T + "nobody/*", T + "a/missing"), new Trade.Grade("g", T + "b/job", "G"))), Quests.book()).issues();
        for (String word : List.of("already belongs", "no quest answers", "unknown quest", "not a quest of the trade"))
            helper.assertTrue(issues.stream().anyMatch(issue -> issue.message().contains(word)), "reports '" + word + "': " + issues);
        helper.succeed();
    }
}
