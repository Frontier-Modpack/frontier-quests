package dev.carb.frontierquests.gametest;

import com.mojang.authlib.GameProfile;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TownEvents;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.api.view.AlbumView;
import dev.carb.frontierquests.api.view.CollectionNotice;
import dev.carb.frontierquests.api.view.HappeningsView;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.net.JournalPackets;
import dev.carb.frontierquests.net.JournalSync;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.runtime.QuestRuntime;
import dev.carb.frontierquests.story.Stories;
import dev.carb.frontierquests.trade.Trade;
import dev.carb.frontierquests.trade.Trades;
import dev.carb.frontierquests.view.JournalView;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The events, the finds and the news of the collections in the journal, over the quests of
 * test_happenings.json and the collections of the Album tests.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class HappeningsGameTests {
    private static final String BATCH = "frontier_quests_happenings", NO_STORY = "frontier_quests_happenings_no_story";
    private static final String H = "test_hp/", LEAD = "test_hp_trade/lead";
    private static final String BOX = "collections/test_album_box", FOUND = "collections/test_album_found",
            OTHER = "collections/test_album_other", QUIET = "collections/test_album_quiet";
    /** A Wednesday: day 0 of the world is a Monday. */
    private static final long TODAY = 2;

    private static final Story STORY = new Story(true, List.of(new Chapter("hp_start", "hp_start", List.of("test_hp_npc", "test_hp_story"),
            List.of(new Mission("hp_m", "hp_m", List.of(H + "goal"), List.of())))));

    @BeforeBatch(batch = BATCH)
    public static void setUp(ServerLevel level) {
        Stories.set(STORY);
        Trades.set(List.of(new Trade("hp", "test", "hp", 0, "test_hp_npc", List.of("test_hp_trade/*"), List.of(), List.of(), List.of(), List.of(), List.of())));
    }

    @AfterBatch(batch = BATCH)
    public static void tearDown(ServerLevel level) {
        Trades.set(List.of());
        Stories.set(Story.EMPTY);
    }

    private static ServerPlayer player(GameTestHelper helper) {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fq-happenings"));
    }

    private static HappeningsView happenings(ServerPlayer p) {
        return JournalView.of(p).happenings();
    }

    private static HappeningsView.Event event(String id, long day) {
        return new HappeningsView.Event(id, Component.literal(id), day, Component.literal("the " + day + "th"));
    }

    /** The key of the part of the label that says when. */
    private static String when(HappeningsView.Event event) {
        return event.label(TODAY).getContents() instanceof TranslatableContents label && label.getArgs()[1] instanceof Component when
                && when.getContents() instanceof TranslatableContents contents ? contents.getKey() : "";
    }

    /** An event quest is an event while under way, a mission too (the journal then points to the story); an offer never is. */
    @GameTest(template = "empty", batch = BATCH)
    public static void eventQuestsUnderWay(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        helper.assertValueEqual(happenings(p).events(), List.of(), "only offered: nothing, the journal has no offers");
        helper.assertValueEqual(QuestStates.accept(p, H + "fair_work"), AcceptResult.OK, "takes the fair's work");
        helper.assertValueEqual(QuestStates.accept(p, H + "goal"), AcceptResult.OK, "takes the mission");
        helper.assertValueEqual(happenings(p).events(), List.of(H + "goal", H + "fair_work"), "both under way");
        QuestStates.complete(p, H + "fair_work");
        helper.assertValueEqual(happenings(p).events(), List.of(H + "goal"), "done: no longer an event");
        helper.assertValueEqual(happenings(p).finds(), List.of(), "an event is no find");
        helper.succeed();
    }

    /** The calendar: only what the town's mod tells of, by day, with the day in words; it crosses the wire and goes out only when it changes. */
    @GameTest(template = "empty", batch = BATCH)
    public static void calendarEventsKnownAndNot(GameTestHelper helper) {
        var previous = TownEvents.provider();
        try {
            ServerPlayer p = player(helper);
            TownEvents.provide(server -> List.of());
            helper.assertValueEqual(happenings(p).calendar(), List.of(), "an event nobody speaks of yet is not there");
            JournalSync.onLogin(p);
            JournalSync.flush(p, packet -> {});

            HappeningsView.Event derby = event("derby", TODAY + 11), fair = event("fair", TODAY + 3);
            TownEvents.provide(server -> List.of(derby, fair));
            helper.assertValueEqual(happenings(p).calendar(), List.of(fair, derby), "by day");
            List<JournalPackets.Sync> sent = new ArrayList<>();
            JournalSync.flush(p, sent::add);
            helper.assertTrue(sent.size() == 1 && sent.get(0).happenings().isPresent(), "told of: sent");
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
            JournalPackets.Sync.CODEC.encode(buf, sent.get(0));
            helper.assertValueEqual(JournalPackets.Sync.CODEC.decode(buf).happenings(), sent.get(0).happenings(), "codec round trip");
            helper.assertTrue(!JournalSync.flush(p, packet -> {}), "unchanged: not sent again");

            helper.assertValueEqual(when(event("e", TODAY)), "frontier_quests.gui.event.today", "today");
            helper.assertValueEqual(when(event("e", TODAY + 1)), "frontier_quests.gui.event.tomorrow", "tomorrow");
            helper.assertValueEqual(when(fair), "frontier_quests.gui.weekday.saturday", "within the week, its weekday");
            helper.assertValueEqual(when(derby), "frontier_quests.gui.event.date", "further off, the date too");
            helper.assertTrue(event("e", TODAY - 1).past(TODAY) && !event("e", TODAY).past(TODAY), "past only the day after");
        } finally {
            TownEvents.provide(previous);
        }
        helper.succeed();
    }

    /** What the player came upon, under way and done; the finds of a trade too; not what a character hands over. */
    @GameTest(template = "empty", batch = BATCH)
    public static void findsBeginByThemselves(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        for (String id : List.of(H + "token", H + "answer", LEAD))
            QuestStates.give(p, id);
        helper.assertValueEqual(happenings(p).finds(), List.of(H + "token", LEAD), "the token and the lead of a trade, not the answer");
        QuestStates.complete(p, H + "token");
        helper.assertValueEqual(happenings(p).finds(), List.of(H + "token", LEAD), "done: still a find, in the archive");
        helper.assertValueEqual(JournalView.of(p).trades().withQuest(LEAD).id(), "hp", "the trade knows its lead, to point to it");
        helper.succeed();
    }

    /** Without a story file the journal has neither part. */
    @GameTest(template = "empty", batch = NO_STORY)
    public static void nothingWithoutAStory(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        QuestStates.give(p, H + "token");
        helper.assertValueEqual(happenings(p), HappeningsView.NONE, "no story file");
        helper.succeed();
    }

    /** A collection: no line before it begins, one for a piece not looked at, none once looked at, one while it is full, none once shown. */
    @GameTest(template = "empty", batch = NO_STORY)
    public static void collectionsWithSomethingNew(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        helper.assertValueEqual(notices(p, Set.of()), List.of(), "not begun");
        QuestStates.give(p, BOX);
        QuestStates.give(p, FOUND);
        CollectionNotice fresh = notices(p, Set.of()).get(0);
        helper.assertTrue(fresh.page().id().equals(BOX) && !fresh.page().full(), "its page, not full");
        helper.assertTrue(fresh.pieces().contains(FOUND) && !fresh.pieces().contains(OTHER), "the piece found, not the missing one: " + fresh.pieces());
        Set<String> seen = Set.of(FOUND, OTHER, QUIET);
        helper.assertValueEqual(notices(p, seen), List.of(), "looked at");
        for (String piece : seen)
            QuestStates.complete(p, piece);
        QuestRuntime.tick(p.server, List.of(p), 20);
        List<CollectionNotice> full = notices(p, seen);
        helper.assertTrue(full.size() == 1 && full.get(0).page().full() && full.get(0).pieces().isEmpty(), "full: to show, though looked at");
        QuestStates.complete(p, BOX);
        helper.assertValueEqual(notices(p, Set.of()), List.of(), "shown");
        helper.succeed();
    }

    private static List<CollectionNotice> notices(ServerPlayer p, Set<String> seen) {
        JournalView view = JournalView.of(p);
        Map<String, QuestView> quests = new HashMap<>();
        view.quests().forEach(quest -> quests.put(quest.id(), quest));
        AlbumView box = new AlbumView(view.album().pages().stream().filter(page -> page.id().equals(BOX)).toList());
        return CollectionNotice.of(box, quests::get, seen);
    }
}
