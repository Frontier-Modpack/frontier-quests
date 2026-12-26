package dev.carb.frontierquests.gametest;

import com.mojang.authlib.GameProfile;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.OfferLines;
import dev.carb.frontierquests.api.event.QuestOfferedEvent;
import dev.carb.frontierquests.progress.OfferLimit;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.CompleteResult;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.view.QuestViews;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The offers of a giver: of the new ones, one per place (the colour of
 * the mark; here the engine's own two, main road and the rest) is in front, the freshest, then the giver's own line;
 * the others wait behind, reachable in the talk; a quest under way holds only the new offers of its line; repeatables
 * and event quests are always in front, and so is a {@code together} quest another player already took. Since the
 * same day («Ordine, requisiti e ricompense»): an offer waiting more than a week goes before the fresher ones, the quests
 * of a choice are in front together, and the openings of the collections count like any other offer.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class OfferLimitGameTests {
    private static final String P = "test_offer_limit/", L = "test_offer_lent/", T = "test_offer_town/", C = "test_offer_choice/",
            GIVER = "test_offer_npc";
    private static final List<QuestOfferedEvent> OFFERED = new CopyOnWriteArrayList<>();

    static {
        NeoForge.EVENT_BUS.addListener(QuestOfferedEvent.class, OFFERED::add);
    }

    /** One offer as the pure rule reads it. */
    private record Offer(String id, boolean isNew, boolean always, boolean held, int slot, long day, boolean home, boolean choice) {
        Offer(String id, boolean isNew, boolean always, boolean held, int slot, long day, boolean home) {
            this(id, isNew, always, held, slot, day, home, false);
        }

        static Offer of(String id, int slot, long day, boolean home) {
            return new Offer(id, true, false, false, slot, day, home);
        }

        static Offer pick(String id, int slot, long day) {
            return new Offer(id, true, false, false, slot, day, false, true);
        }
    }

    private static final OfferLimit.Rules<Offer> RULES = new OfferLimit.Rules<>() {
        public boolean isNew(Offer o) { return o.isNew(); }
        public boolean alwaysShown(Offer o) { return o.always(); }
        public boolean held(Offer o) { return o.held(); }
        public boolean choice(Offer o) { return o.choice(); }
        public int slot(Offer o) { return o.slot(); }
        public long unlockDay(Offer o) { return o.day(); }
        public boolean homeLine(Offer o) { return o.home(); }
    };

    /** The pure rule: per place the freshest, then the own line, then the book; the rest waits, freshest first. */
    @GameTest(template = "empty")
    public static void freshestOfEachPlaceInFront(GameTestHelper helper) {
        List<Offer> offered = List.of(Offer.of("s1", 1, -1, true), Offer.of("m1", 0, -1, true), Offer.of("s2", 1, 5, false),
                new Offer("r1", false, false, false, 1, -1, true), Offer.of("b1", 2, 3, false), Offer.of("b2", 2, 3, true),
                new Offer("h1", true, false, true, 1, 9, true), new Offer("t1", true, true, false, 1, -1, false));
        OfferLimit.Split<Offer> split = OfferLimit.split(offered, RULES, 0);
        helper.assertValueEqual(split.shown().stream().map(Offer::id).toList(), List.of("m1", "s2", "r1", "b2", "t1"),
                "one per place (the freshest, the own line on the same day), the repeatable and the together quest, in order");
        helper.assertValueEqual(split.waiting().stream().map(Offer::id).toList(), List.of("b1", "s1"),
                "the others wait, freshest first; the held one is in neither list");
        List<Offer> one = List.of(Offer.of("s1", 1, -1, true), Offer.of("m1", 0, -1, true));
        helper.assertTrue(OfferLimit.split(one, RULES, 0).shown() == one, "nothing held or waiting: the same list");
        helper.succeed();
    }

    /**
     * An offer that has waited more than a week goes before the fresher ones of its place; among the stale ones, as
     * among the others, the freshest is in front.
     */
    @GameTest(template = "empty")
    public static void staleOfferGoesBeforeTheFresher(GameTestHelper helper) {
        List<Offer> offered = List.of(Offer.of("start", 1, -1, true), Offer.of("old", 1, 2, false), Offer.of("week", 1, 13, true),
                Offer.of("aged", 1, 11, false), Offer.of("fresh", 1, 18, true));
        OfferLimit.Split<Offer> today = OfferLimit.split(offered, RULES, 20);
        helper.assertValueEqual(today.shown().stream().map(Offer::id).toList(), List.of("aged"),
                "the freshest of the offers waiting more than seven days is in front of the fresh one");
        helper.assertValueEqual(today.waiting().stream().map(Offer::id).toList(), List.of("old", "start", "fresh", "week"),
                "behind: the other stale ones (the one from the start counts from day 0), then the fresh ones; seven days is not more than a week");
        OfferLimit.Split<Offer> early = OfferLimit.split(offered, RULES, 7);
        helper.assertValueEqual(early.shown().stream().map(Offer::id).toList(), List.of("fresh"), "nobody waited a week yet: the freshest");
        helper.assertTrue(OfferLimit.stale(-1, 8) && !OfferLimit.stale(-1, 7) && !OfferLimit.stale(13, 20) && OfferLimit.stale(12, 20),
                "more than seven days since the unlock, from day 0 without one");
        helper.succeed();
    }

    /** An urgent offer goes before one that has waited for weeks, which waits behind it; the other places are not touched. */
    @GameTest(template = "empty")
    public static void urgentOfferGoesBeforeAll(GameTestHelper helper) {
        List<Offer> offered = List.of(Offer.of("old", 1, 2, true), Offer.of("works", 1, 1, false), Offer.of("fresh", 1, 18, true),
                Offer.of("main", 0, 3, true));
        OfferLimit.Split<Offer> split = OfferLimit.split(offered, new OfferLimit.Rules<>() {
            public boolean isNew(Offer o) { return RULES.isNew(o); }
            public boolean alwaysShown(Offer o) { return RULES.alwaysShown(o); }
            public boolean held(Offer o) { return RULES.held(o); }
            public boolean choice(Offer o) { return RULES.choice(o); }
            public boolean urgent(Offer o) { return o.id().equals("works"); }
            public int slot(Offer o) { return RULES.slot(o); }
            public long unlockDay(Offer o) { return RULES.unlockDay(o); }
            public boolean homeLine(Offer o) { return RULES.homeLine(o); }
        }, 20);
        helper.assertValueEqual(split.shown().stream().map(Offer::id).toList(), List.of("works", "main"), "the urgent one in its place");
        helper.assertValueEqual(split.waiting().stream().map(Offer::id).toList(), List.of("old", "fresh"), "the others wait as before");
        helper.succeed();
    }

    /** The quests of a choice are in front together, outside the limit of their place; the place still has its own. */
    @GameTest(template = "empty")
    public static void choiceIsInFrontTogether(GameTestHelper helper) {
        List<Offer> offered = List.of(Offer.of("side", 1, 4, true), Offer.pick("left", 1, -1), Offer.of("older", 1, 1, true),
                Offer.pick("right", 1, -1), Offer.pick("main_pick", 0, 3), Offer.of("main", 0, 5, true));
        OfferLimit.Split<Offer> split = OfferLimit.split(offered, RULES, 0);
        helper.assertValueEqual(split.shown().stream().map(Offer::id).toList(), List.of("side", "left", "right", "main_pick", "main"),
                "every way of the choice in front, and one more offer per place");
        helper.assertValueEqual(split.waiting().stream().map(Offer::id).toList(), List.of("older"), "the rest waits");
        helper.succeed();
    }

    /**
     * In the book: two quests that exclude each other are in front together; the opening of a collection is never an
     * offer, in front or waiting (the Album: a page opens with its first piece).
     */
    @GameTest(template = "empty")
    public static void choicesAndCollectionOpeningsWithTheirGiver(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fq-choice"));
        String giver = "test_offer_choice_npc", opening = "collections/test_offer_opening";
        assertSame(helper, ids(QuestStates.offered(player, giver)), List.of(C + "plain_1", C + "pick_a", C + "pick_b"),
                "the first plain quest and both ways of the choice");
        helper.assertValueEqual(ids(QuestStates.waiting(player, giver)), List.of(C + "plain_2"),
                "the giver's own line waits; the opening of the collection is not there");
        helper.assertTrue(!QuestStates.offeredNow(player, q(opening)) && !QuestStates.reachableNow(player, q(opening))
                && QuestStates.accept(player, opening) != AcceptResult.OK, "nobody offers it, the talk cannot take it");
        helper.assertValueEqual(QuestStates.accept(player, C + "plain_1"), AcceptResult.OK, "accept plain 1");
        helper.assertTrue(QuestStates.offered(player, giver).isEmpty(),
                "plain 1 under way holds its line, the choice too; no opening comes forward");
        helper.assertValueEqual(QuestStates.complete(player, C + "plain_1"), CompleteResult.OK, "finish plain 1");
        helper.assertValueEqual(QuestStates.accept(player, C + "pick_b"), AcceptResult.OK, "choose B");
        helper.assertTrue(ids(QuestStates.offered(player, giver)).stream().noneMatch((C + "pick_a")::equals)
                && ids(QuestStates.waiting(player, giver)).stream().noneMatch((C + "pick_a")::equals), "the other way is closed");
        helper.succeed();
    }

    /**
     * Two lines of the same giver: one offer per place in front, the giver's own line before the lent one; a quest under
     * way holds only its line, so the lent line comes forward; a quest just unlocked goes in front of older ones.
     */
    @GameTest(template = "empty")
    public static void giverShowsOnePerPlaceAndTheRestWaits(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fq-offers"));
        assertSame(helper, ids(QuestStates.offered(player, GIVER)), List.of(P + "side_1", P + "main_1", P + "daily", P + "fair_day"),
                "first side and first main of the own line, the daily and the event quest");
        helper.assertValueEqual(ids(QuestStates.waiting(player, GIVER)), List.of(P + "side_2", P + "main_2", P + "side_3", L + "lent_side"),
                "the rest waits: the own line first, then the lent one");
        helper.assertValueEqual(viewIds(QuestViews.forGiver(player, GIVER)), List.of(P + "main_1", P + "side_1", P + "fair_day", P + "daily"),
                "the NPC window offers the same: main first, the repeatable last");
        helper.assertTrue(QuestStates.offeredNow(player, q(P + "side_1")) && !QuestStates.offeredNow(player, q(P + "side_2")),
                "side 2 is not in front");
        helper.assertTrue(QuestStates.reachableNow(player, q(P + "side_2")), "but the talk reaches it");

        OFFERED.clear();
        helper.assertValueEqual(QuestStates.accept(player, P + "side_1"), AcceptResult.OK, "accept side 1");
        assertSame(helper, ids(QuestStates.offered(player, GIVER)), List.of(L + "lent_side", P + "daily", P + "fair_day"),
                "side 1 under way holds its line, main 1 too; the lent line comes forward");
        helper.assertTrue(QuestStates.waiting(player, GIVER).isEmpty(), "nothing waits: the rest of the line is held");
        helper.assertTrue(!QuestStates.reachableNow(player, q(P + "side_2")), "a held offer cannot be taken");
        helper.assertTrue(announced(player, L + "lent_side") && !announced(player, P + "side_2"), "only the one in front is announced");

        helper.assertValueEqual(QuestStates.complete(player, P + "side_1"), CompleteResult.OK, "finish side 1");
        assertSame(helper, ids(QuestStates.offered(player, GIVER)), List.of(P + "main_1", P + "daily", P + "fair_day", L + "lent_fresh"),
                "the quest side 1 just unlocked is the freshest: in front of the older side quests");
        helper.assertValueEqual(ids(QuestStates.waiting(player, GIVER)), List.of(P + "side_2", P + "main_2", P + "side_3", L + "lent_side"),
                "the others wait");
        helper.assertTrue(announced(player, L + "lent_fresh"), "the fresh one is announced");

        helper.assertValueEqual(QuestStates.accept(player, P + "main_1"), AcceptResult.OK, "accept main 1");
        assertSame(helper, ids(QuestStates.offered(player, GIVER)), List.of(L + "lent_fresh", P + "daily", P + "fair_day"),
                "main 1 under way holds its line again");
        helper.assertValueEqual(ids(QuestStates.waiting(player, GIVER)), List.of(L + "lent_side"), "the lent line waits behind");
        helper.succeed();
    }

    /** A {@code together} quest another player took is in front for the others, outside the limit. */
    @GameTest(template = "empty")
    public static void togetherQuestTakenIsInFront(GameTestHelper helper) {
        ServerPlayer first = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fq-town-a"));
        ServerPlayer other = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fq-town-b"));
        String giver = "test_offer_town_npc";
        // the quest states outlive a run of the tests: nobody has taken the together quest yet
        var server = helper.getLevel().getServer();
        for (UUID owner : List.copyOf(QuestProgress.get(server).ownerIds()))
            QuestStates.reset(server, owner, T + "town_together");
        helper.assertValueEqual(ids(QuestStates.offered(other, giver)), List.of(T + "town_first"), "one side quest in front");
        helper.assertValueEqual(ids(QuestStates.waiting(other, giver)), List.of(T + "town_together"), "the together quest waits");
        helper.assertValueEqual(QuestStates.accept(first, T + "town_together"), AcceptResult.OK, "the first player takes it");
        helper.assertValueEqual(ids(QuestStates.offered(other, giver)), List.of(T + "town_first", T + "town_together"),
                "now it is in front for the other player too");
        helper.assertTrue(QuestStates.waiting(other, giver).isEmpty(), "nothing waits");
        helper.succeed();
    }

    /**
     * A quest offered as a part of one under way ({@code requires "<it>@active"}, like the letters of Special Delivery)
     * is not held back by it, while another new main quest of the same giver still waits.
     */
    @GameTest(template = "empty")
    public static void partsOfAQuestUnderWayAreOffered(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fq-parts"));
        String giver = "test_offer_parts_npc";
        helper.assertValueEqual(ids(QuestStates.offered(player, giver)), List.of(P + "round"), "first the round, one main at a time");
        helper.assertValueEqual(QuestStates.accept(player, P + "round"), AcceptResult.OK, "accept the round");
        helper.assertValueEqual(ids(QuestStates.offered(player, giver)), List.of(P + "round_part"),
                "its part is offered while it is under way; the other main quest waits");
        helper.assertTrue(QuestStates.offeredNow(player, q(P + "round_part")), "the part shows now");
        helper.succeed();
    }

    /**
     * One new offer per line, when the pack turns it on: the first of the line in the
     * book's order, a choice as one offer with all its ways, the others held (neither in front nor waiting) until it is
     * taken and done; the opening of a collection is never offered (the Album). A {@code together} quest another
     * player took comes
     * first in its line. The switch is set and put back inside this one synchronous body.
     */
    @GameTest(template = "empty")
    public static void onePerLineWhenTurnedOn(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fq-line"));
        ServerPlayer first = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fq-line-a"));
        ServerPlayer other = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fq-line-b"));
        String giver = "test_offer_choice_npc", opening = "collections/test_offer_opening", town = "test_offer_town_npc";
        var server = helper.getLevel().getServer();
        boolean was = OfferLines.onePerLine();
        OfferLines.setOnePerLine(true);
        try {
            helper.assertValueEqual(ids(QuestStates.offered(player, giver)), List.of(C + "plain_1"), "only the first of the line in front");
            helper.assertTrue(QuestStates.waiting(player, giver).isEmpty() && !QuestStates.offeredNow(player, q(opening)),
                    "the rest of the line is held; the opening of the collection is never offered");
            helper.assertTrue(!QuestStates.reachableNow(player, q(C + "plain_2")) && !QuestStates.reachableNow(player, q(C + "pick_a")),
                    "a held offer cannot be taken from the talk");
            helper.assertValueEqual(QuestStates.accept(player, C + "plain_1"), AcceptResult.OK, "accept plain 1");
            helper.assertValueEqual(QuestStates.complete(player, C + "plain_1"), CompleteResult.OK, "finish plain 1");
            assertSame(helper, ids(QuestStates.offered(player, giver)), List.of(C + "pick_a", C + "pick_b"),
                    "the choice is next in the book: both its ways, as one offer; plain 2 is held");
            helper.assertTrue(ids(QuestStates.waiting(player, giver)).isEmpty(), "nothing of the line waits behind");
            helper.assertValueEqual(QuestStates.accept(player, C + "pick_b"), AcceptResult.OK, "choose B");
            helper.assertValueEqual(QuestStates.complete(player, C + "pick_b"), CompleteResult.OK, "finish B");
            helper.assertTrue(ids(QuestStates.offered(player, giver)).contains(C + "plain_2"), "then plain 2 comes forward");

            for (UUID owner : List.copyOf(QuestProgress.get(server).ownerIds()))
                QuestStates.reset(server, owner, T + "town_together");
            helper.assertValueEqual(ids(QuestStates.offered(other, town)), List.of(T + "town_first"), "the first of the line");
            helper.assertTrue(QuestStates.waiting(other, town).isEmpty(), "the together quest of the same line is held");
            helper.assertValueEqual(QuestStates.accept(first, T + "town_together"), AcceptResult.OK, "another player takes it");
            helper.assertValueEqual(ids(QuestStates.offered(other, town)), List.of(T + "town_together"),
                    "the together quest the town is doing comes first in its line");
        } finally {
            OfferLines.setOnePerLine(was);
            for (UUID owner : List.copyOf(QuestProgress.get(server).ownerIds()))
                QuestStates.reset(server, owner, T + "town_together");
        }
        helper.succeed();
    }

    private static Quest q(String id) {
        return Quests.book().quest(id);
    }

    private static List<String> ids(List<Quest> quests) {
        return quests.stream().map(Quest::id).toList();
    }

    private static List<String> viewIds(List<QuestView> views) {
        return views.stream().map(QuestView::id).toList();
    }

    /** The same offers, in whatever order (the book's order of two lines depends on their file names). */
    private static void assertSame(GameTestHelper helper, List<String> actual, List<String> expected, String message) {
        helper.assertValueEqual(new java.util.TreeSet<>(actual), new java.util.TreeSet<>(expected), message);
        helper.assertValueEqual(actual.size(), expected.size(), message + " (no repeats)");
    }

    private static boolean announced(ServerPlayer player, String id) {
        return OFFERED.stream().anyMatch(e -> e.getOwner().equals(player.getUUID()) && e.getQuest().id().equals(id));
    }
}
